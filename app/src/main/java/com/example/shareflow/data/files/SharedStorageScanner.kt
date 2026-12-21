package com.example.shareflow.data.files

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.example.shareflow.core.common.AppError
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.core.common.Clock
import com.example.shareflow.core.common.DispatcherProvider
import com.example.shareflow.core.common.SafDocumentInspector
import com.example.shareflow.core.permissions.PermissionManager
import com.example.shareflow.data.local.database.dao.IndexedFileDao
import com.example.shareflow.data.local.database.dao.IndexedFileFingerprint
import com.example.shareflow.data.local.database.dao.StorageIndexMetadataDao
import com.example.shareflow.data.local.database.entity.IndexedFileEntity
import com.example.shareflow.data.local.database.entity.StorageIndexMetadataEntity
import com.example.shareflow.data.repository.AndroidAppSharingRepository
import com.example.shareflow.domain.model.AllFilesAccessStatus
import com.example.shareflow.domain.model.SharedStorageIndexState
import com.example.shareflow.domain.model.SharedStorageScanPhase
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Persistent, multi-volume incremental scanner & indexer for shared Android storage once
 * [PermissionManager.isAllFilesAccessGranted] (`Environment.isExternalStorageManager()`) is enabled.
 *
 * Persistence & reliability invariants:
 * - Persists per-volume indexing checkpoints, `initial_scan_completed`, and MediaStore generation
 *   numbers in Room (`storage_index_metadata`) so app restarts NEVER trigger another full scan.
 * - Flushes newly discovered entries progressively in batches during the initial scan so the UI
 *   displays files immediately and interrupted scans resume safely without losing work.
 * - Scopes diffs strictly per mounted `volume_id`, so temporarily unmounted removable storage
 *   volumes preserve their cached entries instead of being wiped.
 * - Never clears the existing index before a replacement scan finishes and permission is re-verified.
 * - Strictly excludes `Android/data`, `Android/obb`, `Android/sandbox`, `.android_secure`,
 *   `LOST.DIR`, `.shareflow_staging`, and dot-prefixed hidden/trash/thumbnail directories.
 * - Detects and avoids symbolic-link cycles and canonical path duplicates.
 * - Aborts immediately and clears broad shared-storage index entries if permission is revoked.
 */
class SharedStorageScanner(
    private val context: Context,
    private val permissionManager: PermissionManager,
    private val indexedFileDao: IndexedFileDao,
    private val dispatchers: DispatcherProvider,
    private val clock: Clock,
    private val storageRootsProvider: (() -> List<File>)? = null,
    private val metadataDao: StorageIndexMetadataDao? = null,
    private val volumeIdProvider: ((File) -> String)? = null,
    private val generationProvider: ((String) -> Long)? = null
) {
    private val appContext = context.applicationContext
    private val scanMutex = Mutex()
    private val hydrateMutex = Mutex()

    @Volatile
    private var wasGrantedInSession = false

    @Volatile
    private var hydratedFromDb = false

    private val _state = MutableStateFlow(initialStateSnapshot())
    val state: StateFlow<SharedStorageIndexState> = _state.asStateFlow()

    private fun initialStateSnapshot(): SharedStorageIndexState {
        val status = when {
            !permissionManager.isAllFilesAccessSupported() -> AllFilesAccessStatus.NOT_APPLICABLE_LEGACY
            permissionManager.isAllFilesAccessGranted() -> {
                wasGrantedInSession = true
                AllFilesAccessStatus.GRANTED
            }
            else -> AllFilesAccessStatus.MISSING
        }
        val phase = when (status) {
            AllFilesAccessStatus.NOT_APPLICABLE_LEGACY -> SharedStorageScanPhase.IDLE
            AllFilesAccessStatus.MISSING -> SharedStorageScanPhase.PERMISSION_REQUIRED
            AllFilesAccessStatus.GRANTED -> SharedStorageScanPhase.IDLE
            AllFilesAccessStatus.REVOKED -> SharedStorageScanPhase.PERMISSION_REVOKED
        }
        return SharedStorageIndexState(
            permissionStatus = status,
            phase = phase
        )
    }

    /**
     * Hydrates in-memory state from persistent Room metadata (`storage_index_metadata` + `indexed_files`)
     * so subsequent launches immediately know whether initial indexing already completed without
     * touching the filesystem.
     */
    suspend fun hydrateFromDatabase(): SharedStorageIndexState = withContext(dispatchers.io) {
        if (hydratedFromDb) return@withContext _state.value
        hydrateMutex.withLock {
            if (hydratedFromDb) return@withLock _state.value
            val currentStatus = evaluatePermissionStatus()
            if (currentStatus == AllFilesAccessStatus.NOT_APPLICABLE_LEGACY) {
                hydratedFromDb = true
                val next = SharedStorageIndexState(
                    permissionStatus = AllFilesAccessStatus.NOT_APPLICABLE_LEGACY,
                    phase = SharedStorageScanPhase.IDLE
                )
                _state.value = next
                return@withLock next
            }
            if (currentStatus != AllFilesAccessStatus.GRANTED) {
                val persistedRows = indexedFileDao.countBySourceType(SOURCE_SHARED)
                val persistedMeta = metadataDao?.getBySourceType(SOURCE_SHARED).orEmpty()
                if (persistedRows > 0 || persistedMeta.isNotEmpty()) {
                    // Permission was revoked while the app was closed — purge broad index safely.
                    indexedFileDao.deleteBySourceType(SOURCE_SHARED)
                    metadataDao?.deleteBySourceType(SOURCE_SHARED)
                    wasGrantedInSession = false
                    val revokedState = SharedStorageIndexState(
                        permissionStatus = AllFilesAccessStatus.REVOKED,
                        phase = SharedStorageScanPhase.PERMISSION_REVOKED,
                        indexedCount = 0
                    )
                    _state.value = revokedState
                    hydratedFromDb = true
                    return@withLock revokedState
                }
                hydratedFromDb = true
                return@withLock _state.value
            }

            wasGrantedInSession = true
            val metaRows = metadataDao?.getBySourceType(SOURCE_SHARED).orEmpty()
            val indexedCount = indexedFileDao.countBySourceType(SOURCE_SHARED)
            val allCompleted = metaRows.isNotEmpty() && metaRows.all { it.initialScanCompleted }
            val anyCompleted = metaRows.any { it.initialScanCompleted }
            val hasInterrupted = metaRows.any {
                it.scanState == StorageIndexMetadataEntity.STATE_INTERRUPTED ||
                    it.scanState == StorageIndexMetadataEntity.STATE_SCANNING
            }
            val latestCompletedAt = metaRows.mapNotNull { it.lastCompletedEpochMillis }.maxOrNull()
            val latestSyncAt = metaRows.maxOfOrNull { it.lastSyncEpochMillis }
            val rootPaths = metaRows.map { it.rootPath }.filter { it.isNotBlank() }.distinct()

            val hydratedPhase = when {
                (allCompleted || (anyCompleted && !hasInterrupted)) -> SharedStorageScanPhase.READY
                hasInterrupted && indexedCount > 0 -> SharedStorageScanPhase.IDLE
                indexedCount > 0 && latestCompletedAt != null -> SharedStorageScanPhase.READY
                else -> SharedStorageScanPhase.IDLE
            }

            val hydratedState = SharedStorageIndexState(
                permissionStatus = AllFilesAccessStatus.GRANTED,
                phase = hydratedPhase,
                indexedCount = indexedCount,
                lastCompletedAtEpochMillis = latestCompletedAt,
                lastSyncAtEpochMillis = latestSyncAt,
                rootPaths = rootPaths,
                isInitialScanCompleted = allCompleted || (anyCompleted && !hasInterrupted) || (indexedCount > 0 && latestCompletedAt != null)
            )
            _state.value = hydratedState
            hydratedFromDb = true
            hydratedState
        }
    }

    /**
     * Rechecks [PermissionManager.isAllFilesAccessGranted] and syncs incrementally when needed.
     * - Hydrates persistent checkpoint state from Room first so app restarts NEVER re-trigger a full scan.
     * - If newly granted, interrupted, or not yet initially scanned, performs a progressive sync.
     * - If already completed, performs a lightweight background incremental diff (or skips if unchanged).
     * - If revoked, immediately stops and clears broad shared-storage index entries.
     * Returns true if the effective index or permission status changed.
     */
    suspend fun recheckPermissionAndSync(
        forceRescan: Boolean = false,
        skipIfCompletedRecently: Boolean = false
    ): Boolean = withContext(dispatchers.io) {
        hydrateFromDatabase()

        if (!permissionManager.isAllFilesAccessSupported()) {
            val hadRows = indexedFileDao.countBySourceType(SOURCE_SHARED) > 0
            if (hadRows) {
                indexedFileDao.deleteBySourceType(SOURCE_SHARED)
                metadataDao?.deleteBySourceType(SOURCE_SHARED)
            }
            val prev = _state.value
            _state.value = SharedStorageIndexState(
                permissionStatus = AllFilesAccessStatus.NOT_APPLICABLE_LEGACY,
                phase = SharedStorageScanPhase.IDLE
            )
            return@withContext hadRows || prev.permissionStatus != AllFilesAccessStatus.NOT_APPLICABLE_LEGACY
        }

        if (!permissionManager.isAllFilesAccessGranted()) {
            return@withContext handleRevocationOrMissing()
        }

        val prev = _state.value
        val alreadyCompleted = prev.isInitialScanCompleted &&
            prev.phase == SharedStorageScanPhase.READY &&
            prev.lastCompletedAtEpochMillis != null

        if (!forceRescan && alreadyCompleted && skipIfCompletedRecently) {
            return@withContext false
        }

        val result = sync(forceFullRescan = forceRescan)
        return@withContext when (result) {
            is AppResult.Success -> {
                val next = result.data
                next.updatedFilesThisPass > 0 ||
                    next.removedFilesThisPass > 0 ||
                    prev.permissionStatus != next.permissionStatus ||
                    prev.phase != next.phase
            }
            is AppResult.Failure -> prev.permissionStatus != _state.value.permissionStatus
        }
    }

    /**
     * Checks whether the persisted Room database already has a completed initial shared-storage scan.
     */
    suspend fun hasCompletedInitialScan(): Boolean = withContext(dispatchers.io) {
        hydrateFromDatabase()
        _state.value.isInitialScanCompleted
    }

    /**
     * Executes a single-flight volume-scoped incremental (or atomic full replacement) scan.
     * Multiple simultaneous callers serialize cleanly via [scanMutex] and never run duplicate scans.
     */
    suspend fun sync(forceFullRescan: Boolean = false): AppResult<SharedStorageIndexState> =
        withContext(dispatchers.io) {
            hydrateFromDatabase()
            scanMutex.withLock {
                if (!permissionManager.isAllFilesAccessSupported()) {
                    if (indexedFileDao.countBySourceType(SOURCE_SHARED) > 0) {
                        indexedFileDao.deleteBySourceType(SOURCE_SHARED)
                        metadataDao?.deleteBySourceType(SOURCE_SHARED)
                    }
                    val next = SharedStorageIndexState(
                        permissionStatus = AllFilesAccessStatus.NOT_APPLICABLE_LEGACY,
                        phase = SharedStorageScanPhase.IDLE
                    )
                    _state.value = next
                    return@withLock AppResult.Failure(
                        AppError.NotSupported("All Files Access requires Android 11 or newer.")
                    )
                }

                if (!permissionManager.isAllFilesAccessGranted()) {
                    handleRevocationOrMissing()
                    return@withLock AppResult.Failure(
                        AppError.PermissionDenied(
                            "All Files Access permission is required to scan shared storage."
                        )
                    )
                }

                wasGrantedInSession = true
                val roots = resolveAccessibleRoots()
                val priorState = _state.value
                val isBackgroundUpdate = !forceFullRescan &&
                    priorState.isInitialScanCompleted &&
                    priorState.indexedCount > 0

                _state.value = priorState.copy(
                    permissionStatus = AllFilesAccessStatus.GRANTED,
                    phase = if (isBackgroundUpdate) SharedStorageScanPhase.READY else SharedStorageScanPhase.SCANNING,
                    isBackgroundSyncing = true,
                    rootPaths = roots.map { it.path },
                    errorMessage = null
                )

                var totalScannedFiles = 0
                var totalUpserts = 0
                var totalRemoved = 0
                var totalSkippedDirs = 0
                var totalSkippedSymlinks = 0
                var totalDuplicatesSkipped = 0
                var anyVolumeCompleted = false
                val now = clock.nowEpochMillis()

                for (root in roots) {
                    currentCoroutineContext().ensureActive()
                    val rootCanonical = runCatching { root.canonicalPath }.getOrNull() ?: continue
                    val volumeId = resolveVolumeId(root)
                    val existingMeta = metadataDao?.getByVolumeId(volumeId)
                    val initialDoneForVolume = existingMeta?.initialScanCompleted == true
                    val currentGeneration = readVolumeGeneration(volumeId)

                    // For incremental runs, load fingerprints strictly for this volume so
                    // temporarily unmounted SD cards preserve their cached records untouched.
                    val existingFingerprints = if (forceFullRescan) {
                        indexedFileDao.getFingerprintsByVolume(volumeId, SOURCE_SHARED)
                            .associateBy { it.canonicalPath }
                    } else {
                        indexedFileDao.getFingerprintsByVolume(volumeId, SOURCE_SHARED)
                            .associateBy { it.canonicalPath }
                    }

                    // Persist SCANNING checkpoint so process death can detect & safely resume.
                    metadataDao?.upsert(
                        StorageIndexMetadataEntity(
                            volumeId = volumeId,
                            sourceType = SOURCE_SHARED,
                            rootPath = rootCanonical,
                            initialScanCompleted = initialDoneForVolume,
                            scanState = StorageIndexMetadataEntity.STATE_SCANNING,
                            lastGeneration = existingMeta?.lastGeneration ?: currentGeneration,
                            lastCheckpointPath = existingMeta?.lastCheckpointPath ?: rootCanonical,
                            lastSyncEpochMillis = now,
                            lastCompletedEpochMillis = existingMeta?.lastCompletedEpochMillis,
                            indexedCount = existingFingerprints.size,
                            lastError = null
                        )
                    )

                    val walkOutcome = try {
                        performVolumeIncrementalWalk(
                            root = root,
                            rootCanonical = rootCanonical,
                            volumeId = volumeId,
                            generation = currentGeneration,
                            existingFingerprints = existingFingerprints,
                            forceFullRescan = forceFullRescan,
                            progressiveFlush = !forceFullRescan && !initialDoneForVolume
                        )
                    } catch (ce: CancellationException) {
                        withContext(NonCancellable) {
                            val partialCount = indexedFileDao.countByVolume(volumeId, SOURCE_SHARED)
                            metadataDao?.upsert(
                                StorageIndexMetadataEntity(
                                    volumeId = volumeId,
                                    sourceType = SOURCE_SHARED,
                                    rootPath = rootCanonical,
                                    initialScanCompleted = initialDoneForVolume,
                                    scanState = StorageIndexMetadataEntity.STATE_INTERRUPTED,
                                    lastGeneration = existingMeta?.lastGeneration ?: currentGeneration,
                                    lastCheckpointPath = rootCanonical,
                                    lastSyncEpochMillis = clock.nowEpochMillis(),
                                    lastCompletedEpochMillis = existingMeta?.lastCompletedEpochMillis,
                                    indexedCount = partialCount,
                                    lastError = "Scan interrupted; will resume on next sync."
                                )
                            )
                            _state.value = _state.value.copy(
                                isBackgroundSyncing = false,
                                indexedCount = indexedFileDao.countBySourceType(SOURCE_SHARED)
                            )
                        }
                        throw ce
                    }

                    when (walkOutcome) {
                        is WalkResult.AbortedRevoked -> {
                            handleRevocationOrMissing(forceRevoked = true)
                            return@withLock AppResult.Failure(
                                AppError.PermissionDenied(
                                    "All Files Access permission was revoked during storage indexing."
                                )
                            )
                        }

                        is WalkResult.Failed -> {
                            val currentCount = indexedFileDao.countByVolume(volumeId, SOURCE_SHARED)
                            metadataDao?.upsert(
                                StorageIndexMetadataEntity(
                                    volumeId = volumeId,
                                    sourceType = SOURCE_SHARED,
                                    rootPath = rootCanonical,
                                    initialScanCompleted = initialDoneForVolume,
                                    scanState = StorageIndexMetadataEntity.STATE_FAILED,
                                    lastGeneration = existingMeta?.lastGeneration ?: currentGeneration,
                                    lastCheckpointPath = walkOutcome.lastCheckpointPath,
                                    lastSyncEpochMillis = clock.nowEpochMillis(),
                                    lastCompletedEpochMillis = existingMeta?.lastCompletedEpochMillis,
                                    indexedCount = currentCount,
                                    lastError = walkOutcome.error.message
                                )
                            )
                            val totalCount = indexedFileDao.countBySourceType(SOURCE_SHARED)
                            _state.value = _state.value.copy(
                                permissionStatus = AllFilesAccessStatus.GRANTED,
                                phase = if (totalCount > 0 && priorState.isInitialScanCompleted) {
                                    SharedStorageScanPhase.READY
                                } else {
                                    SharedStorageScanPhase.FAILED
                                },
                                isBackgroundSyncing = false,
                                indexedCount = totalCount,
                                errorMessage = walkOutcome.error.message
                            )
                            return@withLock AppResult.Failure(walkOutcome.error)
                        }

                        is WalkResult.Completed -> {
                            // Re-verify permission immediately before committing SQLite diff.
                            if (!permissionManager.isAllFilesAccessGranted()) {
                                handleRevocationOrMissing(forceRevoked = true)
                                return@withLock AppResult.Failure(
                                    AppError.PermissionDenied(
                                        "All Files Access permission was revoked before index commit."
                                    )
                                )
                            }

                            // Atomic transactional commit — NEVER wipes existing rows before replacement completes.
                            if (walkOutcome.pendingUpserts.isNotEmpty() || walkOutcome.deletePaths.isNotEmpty()) {
                                indexedFileDao.applyVolumeIncrementalDiff(
                                    volumeId = volumeId,
                                    sourceType = SOURCE_SHARED,
                                    upserts = walkOutcome.pendingUpserts,
                                    deletePaths = walkOutcome.deletePaths
                                )
                            }

                            val volumeCount = indexedFileDao.countByVolume(volumeId, SOURCE_SHARED)
                            val completedAt = clock.nowEpochMillis()
                            metadataDao?.upsert(
                                StorageIndexMetadataEntity(
                                    volumeId = volumeId,
                                    sourceType = SOURCE_SHARED,
                                    rootPath = rootCanonical,
                                    initialScanCompleted = true,
                                    scanState = StorageIndexMetadataEntity.STATE_READY,
                                    lastGeneration = currentGeneration,
                                    lastCheckpointPath = null,
                                    lastSyncEpochMillis = completedAt,
                                    lastCompletedEpochMillis = completedAt,
                                    indexedCount = volumeCount,
                                    lastError = null
                                )
                            )

                            anyVolumeCompleted = true
                            totalScannedFiles += walkOutcome.scannedFilesCount
                            totalUpserts += walkOutcome.totalUpdatedCount
                            totalRemoved += walkOutcome.deletePaths.size
                            totalSkippedDirs += walkOutcome.skippedInaccessibleDirs
                            totalSkippedSymlinks += walkOutcome.skippedSymlinkLoops
                            totalDuplicatesSkipped += walkOutcome.duplicateEntriesSkipped
                        }
                    }
                }

                val totalCount = indexedFileDao.countBySourceType(SOURCE_SHARED)
                val completedAt = clock.nowEpochMillis()
                val allMetaCompleted = metadataDao?.getBySourceType(SOURCE_SHARED)
                    ?.let { rows -> rows.isNotEmpty() && rows.all { it.initialScanCompleted } }
                    ?: anyVolumeCompleted

                val readyState = SharedStorageIndexState(
                    permissionStatus = AllFilesAccessStatus.GRANTED,
                    phase = SharedStorageScanPhase.READY,
                    indexedCount = totalCount,
                    scannedFilesThisPass = totalScannedFiles,
                    updatedFilesThisPass = totalUpserts,
                    removedFilesThisPass = totalRemoved,
                    skippedInaccessibleDirs = totalSkippedDirs,
                    skippedSymlinkLoops = totalSkippedSymlinks,
                    duplicateEntriesSkipped = totalDuplicatesSkipped,
                    lastCompletedAtEpochMillis = completedAt,
                    lastSyncAtEpochMillis = completedAt,
                    rootPaths = roots.map { it.path },
                    errorMessage = null,
                    isInitialScanCompleted = allMetaCompleted || anyVolumeCompleted || roots.isEmpty(),
                    isBackgroundSyncing = false,
                    lastChangedCount = totalUpserts + totalRemoved
                )
                _state.value = readyState
                AppResult.Success(readyState)
            }
        }

    fun resolveAccessibleRoots(): List<File> {
        val rawRoots = storageRootsProvider?.invoke() ?: discoverAndroidSharedStorageRoots()
        val deduped = LinkedHashMap<String, File>()
        for (candidate in rawRoots) {
            val canonical = runCatching { candidate.canonicalFile }.getOrNull() ?: continue
            if (canonical.exists() && canonical.isDirectory && canonical.canRead()) {
                deduped.putIfAbsent(canonical.path, canonical)
            }
        }
        return deduped.values.toList()
    }

    fun resolveVolumeId(root: File): String {
        volumeIdProvider?.let { provider ->
            val provided = runCatching { provider(root) }.getOrNull()
            if (!provided.isNullOrBlank()) return provided
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val storageManager = appContext.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
            val volume = runCatching { storageManager?.getStorageVolume(root) }.getOrNull()
            if (volume != null) {
                return if (volume.isPrimary) {
                    IndexedFileEntity.DEFAULT_VOLUME_ID
                } else {
                    volume.uuid?.lowercase()?.takeIf { it.isNotBlank() } ?: root.canonicalPath
                }
            }
        }
        val primaryDir = runCatching { Environment.getExternalStorageDirectory().canonicalFile }.getOrNull()
        val canonical = runCatching { root.canonicalFile }.getOrNull() ?: root
        return if (primaryDir != null && canonical == primaryDir) {
            IndexedFileEntity.DEFAULT_VOLUME_ID
        } else {
            canonical.path
        }
    }

    private fun readVolumeGeneration(volumeId: String): Long {
        generationProvider?.let { provider ->
            return runCatching { provider(volumeId) }.getOrDefault(0L)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val msVolumeName = if (volumeId == IndexedFileEntity.DEFAULT_VOLUME_ID) {
                MediaStore.VOLUME_EXTERNAL_PRIMARY
            } else {
                volumeId
            }
            return runCatching { MediaStore.getGeneration(appContext, msVolumeName) }.getOrDefault(0L)
        }
        return 0L
    }

    private fun evaluatePermissionStatus(): AllFilesAccessStatus = when {
        !permissionManager.isAllFilesAccessSupported() -> AllFilesAccessStatus.NOT_APPLICABLE_LEGACY
        permissionManager.isAllFilesAccessGranted() -> AllFilesAccessStatus.GRANTED
        else -> AllFilesAccessStatus.MISSING
    }

    @Suppress("DEPRECATION")
    private fun discoverAndroidSharedStorageRoots(): List<File> {
        val candidates = ArrayList<File>()
        runCatching { Environment.getExternalStorageDirectory() }.getOrNull()?.let {
            candidates.add(it)
        }
        val storageManager = appContext.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
        if (storageManager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { storageManager.storageVolumes }.getOrNull().orEmpty().forEach { volume ->
                if (volume.state == Environment.MEDIA_MOUNTED || volume.state == Environment.MEDIA_MOUNTED_READ_ONLY) {
                    volume.directory?.let { candidates.add(it) }
                }
            }
        }
        return candidates
    }

    private suspend fun handleRevocationOrMissing(forceRevoked: Boolean = false): Boolean {
        val existingCount = indexedFileDao.countBySourceType(SOURCE_SHARED)
        val hasMeta = metadataDao?.getBySourceType(SOURCE_SHARED)?.isNotEmpty() == true
        val wasActiveBefore = forceRevoked ||
            wasGrantedInSession ||
            existingCount > 0 ||
            hasMeta ||
            _state.value.permissionStatus == AllFilesAccessStatus.GRANTED ||
            _state.value.permissionStatus == AllFilesAccessStatus.REVOKED

        if (existingCount > 0) {
            indexedFileDao.deleteBySourceType(SOURCE_SHARED)
        }
        if (hasMeta) {
            metadataDao?.deleteBySourceType(SOURCE_SHARED)
        }
        wasGrantedInSession = false

        val status = if (wasActiveBefore) AllFilesAccessStatus.REVOKED else AllFilesAccessStatus.MISSING
        val phase = if (wasActiveBefore) {
            SharedStorageScanPhase.PERMISSION_REVOKED
        } else {
            SharedStorageScanPhase.PERMISSION_REQUIRED
        }

        val prev = _state.value
        _state.value = SharedStorageIndexState(
            permissionStatus = status,
            phase = phase,
            indexedCount = 0,
            rootPaths = emptyList(),
            isInitialScanCompleted = false,
            isBackgroundSyncing = false
        )
        return existingCount > 0 ||
            hasMeta ||
            prev.permissionStatus != status ||
            prev.phase != phase
    }

    private sealed interface WalkResult {
        data object AbortedRevoked : WalkResult
        data class Failed(val error: AppError, val lastCheckpointPath: String?) : WalkResult
        data class Completed(
            val scannedFilesCount: Int,
            val pendingUpserts: List<IndexedFileEntity>,
            val totalUpdatedCount: Int,
            val deletePaths: List<String>,
            val skippedInaccessibleDirs: Int,
            val skippedSymlinkLoops: Int,
            val duplicateEntriesSkipped: Int
        ) : WalkResult
    }

    private suspend fun performVolumeIncrementalWalk(
        root: File,
        rootCanonical: String,
        volumeId: String,
        generation: Long,
        existingFingerprints: Map<String, IndexedFileFingerprint>,
        forceFullRescan: Boolean,
        progressiveFlush: Boolean
    ): WalkResult {
        val visitedDirs = HashSet<String>(256)
        val seenCanonicalFiles = HashSet<String>(existingFingerprints.size.coerceAtLeast(256))
        val unseenPaths = existingFingerprints.keys.toMutableSet()
        val pendingUpserts = ArrayList<IndexedFileEntity>(PROGRESSIVE_BATCH_SIZE)

        var scannedFiles = 0
        var totalUpdated = 0
        var skippedInaccessibleDirs = 0
        var skippedSymlinkLoops = 0
        var duplicateEntriesSkipped = 0
        var lastDirPath: String? = rootCanonical
        val indexedAt = clock.nowEpochMillis()

        val dirStack = ArrayDeque<File>(32)
        if (visitedDirs.add(rootCanonical)) {
            dirStack.addLast(root)
        }

        return try {
            while (dirStack.isNotEmpty()) {
                currentCoroutineContext().ensureActive()

                val dir = dirStack.removeLast()
                lastDirPath = dir.path
                if (!dir.exists() || !dir.isDirectory || !dir.canRead()) {
                    skippedInaccessibleDirs++
                    continue
                }

                val children = try {
                    dir.listFiles()
                } catch (_: SecurityException) {
                    skippedInaccessibleDirs++
                    null
                } catch (_: Throwable) {
                    skippedInaccessibleDirs++
                    null
                }

                if (children == null) {
                    skippedInaccessibleDirs++
                    continue
                }

                for (child in children) {
                    scannedFiles++
                    if (scannedFiles % PERMISSION_CHECK_INTERVAL == 0) {
                        currentCoroutineContext().ensureActive()
                        if (!permissionManager.isAllFilesAccessGranted()) {
                            return WalkResult.AbortedRevoked
                        }
                    }

                    val name = child.name
                    if (name.isBlank()) continue

                    if (isSymbolicLink(child)) {
                        val symlinkTargetCanonical = runCatching { child.canonicalPath }.getOrNull()
                        if (symlinkTargetCanonical == null ||
                            symlinkTargetCanonical in visitedDirs ||
                            symlinkTargetCanonical in seenCanonicalFiles
                        ) {
                            skippedSymlinkLoops++
                            continue
                        }
                        if (child.isDirectory) {
                            skippedSymlinkLoops++
                            continue
                        }
                    }

                    if (child.isDirectory) {
                        val childCanonical = runCatching { child.canonicalFile }.getOrNull()
                        if (childCanonical == null) {
                            skippedInaccessibleDirs++
                            continue
                        }
                        if (isProtectedOrIgnoredDirectory(childCanonical, rootCanonical)) {
                            continue
                        }
                        if (!childCanonical.canRead()) {
                            skippedInaccessibleDirs++
                            continue
                        }
                        if (!visitedDirs.add(childCanonical.path)) {
                            skippedSymlinkLoops++
                            continue
                        }
                        dirStack.addLast(childCanonical)
                    } else if (child.isFile) {
                        if (shouldSkipFile(child)) continue

                        val canonicalFile = runCatching { child.canonicalFile }.getOrNull() ?: continue
                        val canonicalPath = canonicalFile.path
                        if (!seenCanonicalFiles.add(canonicalPath)) {
                            duplicateEntriesSkipped++
                            continue
                        }
                        if (!canonicalFile.canRead()) {
                            skippedInaccessibleDirs++
                            continue
                        }

                        unseenPaths.remove(canonicalPath)

                        val sizeBytes = runCatching { canonicalFile.length() }.getOrDefault(0L).coerceAtLeast(0L)
                        val modifiedMs = runCatching { canonicalFile.lastModified() }.getOrDefault(0L).coerceAtLeast(0L)
                        val mimeType = resolveMimeType(canonicalFile.name)
                        val category = SafDocumentInspector.classifyCategory(mimeType, canonicalFile.name)
                        val isDownload = isInsideDownloadsPath(canonicalPath, rootCanonical)

                        val prev = existingFingerprints[canonicalPath]
                        val unchanged = !forceFullRescan &&
                            prev != null &&
                            prev.sizeBytes == sizeBytes &&
                            prev.lastModifiedEpochMillis == modifiedMs &&
                            prev.category == category.name &&
                            prev.isDownload == isDownload &&
                            prev.volumeId == volumeId

                        if (!unchanged) {
                            pendingUpserts.add(
                                IndexedFileEntity(
                                    canonicalPath = canonicalPath,
                                    uriString = Uri.fromFile(canonicalFile).toString(),
                                    displayName = canonicalFile.name,
                                    mimeType = mimeType,
                                    sizeBytes = sizeBytes,
                                    lastModifiedEpochMillis = modifiedMs,
                                    category = category.name,
                                    isDirectory = false,
                                    parentPath = canonicalFile.parentFile?.path.orEmpty(),
                                    rootPath = rootCanonical,
                                    isDownload = isDownload,
                                    canRead = true,
                                    canWrite = runCatching { canonicalFile.canWrite() }.getOrDefault(false),
                                    indexedAtEpochMillis = indexedAt,
                                    volumeId = volumeId,
                                    dateAddedEpochMillis = modifiedMs,
                                    sourceType = SOURCE_SHARED,
                                    mediaStoreGeneration = generation
                                )
                            )
                            totalUpdated++

                            // Progressive batch flush during initial scan so UI shows discovered files right away
                            // and interrupted scans preserve all already-indexed rows.
                            if (progressiveFlush && pendingUpserts.size >= PROGRESSIVE_BATCH_SIZE) {
                                if (!permissionManager.isAllFilesAccessGranted()) {
                                    return WalkResult.AbortedRevoked
                                }
                                indexedFileDao.applyProgressiveBatch(pendingUpserts.toList())
                                pendingUpserts.clear()
                                val partialCount = indexedFileDao.countByVolume(volumeId, SOURCE_SHARED)
                                metadataDao?.upsert(
                                    StorageIndexMetadataEntity(
                                        volumeId = volumeId,
                                        sourceType = SOURCE_SHARED,
                                        rootPath = rootCanonical,
                                        initialScanCompleted = false,
                                        scanState = StorageIndexMetadataEntity.STATE_SCANNING,
                                        lastGeneration = generation,
                                        lastCheckpointPath = lastDirPath,
                                        lastSyncEpochMillis = clock.nowEpochMillis(),
                                        lastCompletedEpochMillis = null,
                                        indexedCount = partialCount,
                                        lastError = null
                                    )
                                )
                                _state.value = _state.value.copy(
                                    indexedCount = indexedFileDao.countBySourceType(SOURCE_SHARED),
                                    scannedFilesThisPass = scannedFiles,
                                    updatedFilesThisPass = totalUpdated
                                )
                            }
                        }
                    }
                }
            }

            WalkResult.Completed(
                scannedFilesCount = scannedFiles,
                pendingUpserts = pendingUpserts,
                totalUpdatedCount = totalUpdated,
                deletePaths = unseenPaths.toList(),
                skippedInaccessibleDirs = skippedInaccessibleDirs,
                skippedSymlinkLoops = skippedSymlinkLoops,
                duplicateEntriesSkipped = duplicateEntriesSkipped
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (se: SecurityException) {
            WalkResult.Failed(AppError.PermissionDenied("Shared storage permission error", se), lastDirPath)
        } catch (t: Throwable) {
            WalkResult.Failed(AppError.Storage("Failed to scan shared storage", t), lastDirPath)
        }
    }

    private fun shouldSkipFile(file: File): Boolean {
        val name = file.name
        if (name.startsWith(".")) return true
        if (name.endsWith(".sfpart", ignoreCase = true)) return true
        if (name.equals(AndroidAppSharingRepository.BUNDLE_MANIFEST_FILE_NAME, ignoreCase = true)) {
            return true
        }
        return false
    }

    private fun isSymbolicLink(file: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return runCatching { Files.isSymbolicLink(file.toPath()) }.getOrDefault(false)
        }
        val parentCanonical = file.parentFile?.canonicalFile ?: return false
        val expected = File(parentCanonical, file.name)
        return runCatching { expected.canonicalFile != expected.absoluteFile }.getOrDefault(false)
    }

    companion object {
        const val SOURCE_SHARED = StorageIndexMetadataEntity.SOURCE_SHARED_STORAGE
        private const val PERMISSION_CHECK_INTERVAL = 128
        private const val PROGRESSIVE_BATCH_SIZE = 100

        private val BLOCKED_TOP_LEVEL_DIRS = setOf(
            ".android_secure",
            "lost.dir",
            ".shareflow_staging"
        )

        private val BLOCKED_ANDROID_SUBDIRS = setOf(
            "data",
            "obb",
            "sandbox",
            "obj",
            ".android_secure"
        )

        fun isProtectedOrIgnoredDirectory(dir: File, rootCanonicalPath: String): Boolean {
            val name = dir.name
            if (name.startsWith(".")) return true
            val lowerName = name.lowercase()
            if (lowerName in BLOCKED_TOP_LEVEL_DIRS) return true

            val rootPrefix = rootCanonicalPath.trimEnd(File.separatorChar)
            val dirPath = dir.path
            val relative = if (dirPath.startsWith(rootPrefix)) {
                dirPath.removePrefix(rootPrefix).trimStart(File.separatorChar)
            } else {
                dirPath.trimStart(File.separatorChar)
            }
            if (relative.isEmpty()) return false

            val segments = relative.split(File.separatorChar).filter { it.isNotEmpty() }
            if (segments.any { it.startsWith(".") }) return true
            if (segments.size >= 2 && segments[0].equals("Android", ignoreCase = true)) {
                val sub = segments[1].lowercase()
                if (sub in BLOCKED_ANDROID_SUBDIRS) return true
            }
            return false
        }

        fun isInsideDownloadsPath(canonicalPath: String, rootCanonicalPath: String): Boolean {
            val rootPrefix = rootCanonicalPath.trimEnd(File.separatorChar)
            val relative = canonicalPath.removePrefix(rootPrefix).trimStart(File.separatorChar)
            val firstSegment = relative.substringBefore(File.separatorChar).lowercase()
            return firstSegment == "download" || firstSegment == "downloads"
        }

        fun resolveMimeType(fileName: String): String {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            if (ext.isEmpty()) return "application/octet-stream"
            val fromSystem = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            if (!fromSystem.isNullOrBlank()) return fromSystem
            return when (ext) {
                "apk", "apks", "xapk", "apkm" -> AndroidAppSharingRepository.APK_MIME_TYPE
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "webp" -> "image/webp"
                "gif" -> "image/gif"
                "heic", "heif" -> "image/heic"
                "mp4", "m4v" -> "video/mp4"
                "mkv" -> "video/x-matroska"
                "webm" -> "video/webm"
                "mov" -> "video/quicktime"
                "avi" -> "video/x-msvideo"
                "mp3" -> "audio/mpeg"
                "m4a", "aac" -> "audio/mp4"
                "wav" -> "audio/wav"
                "flac" -> "audio/flac"
                "ogg", "opus" -> "audio/ogg"
                "pdf" -> "application/pdf"
                "zip" -> "application/zip"
                "rar" -> "application/x-rar-compressed"
                "7z" -> "application/x-7z-compressed"
                "tar" -> "application/x-tar"
                "gz", "tgz" -> "application/gzip"
                "txt", "log", "md", "csv" -> "text/plain"
                "json" -> "application/json"
                "xml" -> "application/xml"
                else -> "application/octet-stream"
            }
        }
    }
}
