package com.example.shareflow.data.files

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.webkit.MimeTypeMap
import com.example.shareflow.core.common.AppError
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.core.common.Clock
import com.example.shareflow.core.common.DispatcherProvider
import com.example.shareflow.core.common.SafDocumentInspector
import com.example.shareflow.core.permissions.PermissionManager
import com.example.shareflow.data.local.database.dao.IndexedFileDao
import com.example.shareflow.data.local.database.dao.IndexedFileFingerprint
import com.example.shareflow.data.local.database.entity.IndexedFileEntity
import com.example.shareflow.data.repository.AndroidAppSharingRepository
import com.example.shareflow.domain.model.AllFilesAccessStatus
import com.example.shareflow.domain.model.SharedStorageIndexState
import com.example.shareflow.domain.model.SharedStorageScanPhase
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Incremental background scanner & indexer for shared Android storage once
 * [PermissionManager.isAllFilesAccessGranted] (`Environment.isExternalStorageManager()`) is enabled.
 *
 * Security & correctness invariants:
 * - Never attempts to grant or bypass All Files Access settings.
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
    private val storageRootsProvider: (() -> List<File>)? = null
) {
    private val appContext = context.applicationContext
    private val scanMutex = Mutex()

    @Volatile
    private var wasGrantedInSession = false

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
     * Rechecks [PermissionManager.isAllFilesAccessGranted].
     * - If newly granted or ready without a completed scan, runs an incremental sync.
     * - If revoked, immediately stops and clears broad shared-storage index entries.
     * Returns true if the effective index or permission status changed.
     */
    suspend fun recheckPermissionAndSync(forceRescan: Boolean = false): Boolean =
        withContext(dispatchers.io) {
            if (!permissionManager.isAllFilesAccessSupported()) {
                val hadRows = indexedFileDao.countAll() > 0
                if (hadRows) {
                    indexedFileDao.clearAll()
                }
                val prev = _state.value
                _state.value = SharedStorageIndexState(
                    permissionStatus = AllFilesAccessStatus.NOT_APPLICABLE_LEGACY,
                    phase = SharedStorageScanPhase.IDLE
                )
                return@withContext hadRows || prev.permissionStatus != AllFilesAccessStatus.NOT_APPLICABLE_LEGACY
            }

            if (!permissionManager.isAllFilesAccessGranted()) {
                val revoked = handleRevocationOrMissing()
                return@withContext revoked
            }

            val prev = _state.value
            val needsScan = forceRescan ||
                prev.permissionStatus != AllFilesAccessStatus.GRANTED ||
                prev.phase != SharedStorageScanPhase.READY ||
                prev.lastCompletedAtEpochMillis == null

            if (needsScan) {
                val result = sync(forceFullRescan = forceRescan)
                return@withContext result is AppResult.Success ||
                    prev.permissionStatus != _state.value.permissionStatus
            }
            false
        }

    suspend fun sync(forceFullRescan: Boolean = false): AppResult<SharedStorageIndexState> =
        withContext(dispatchers.io) {
            scanMutex.withLock {
                if (!permissionManager.isAllFilesAccessSupported()) {
                    if (indexedFileDao.countAll() > 0) {
                        indexedFileDao.clearAll()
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
                val existingFingerprints = if (forceFullRescan) {
                    emptyMap()
                } else {
                    indexedFileDao.getAllFingerprints().associateBy { it.canonicalPath }
                }

                _state.value = _state.value.copy(
                    permissionStatus = AllFilesAccessStatus.GRANTED,
                    phase = SharedStorageScanPhase.SCANNING,
                    rootPaths = roots.map { it.path },
                    errorMessage = null
                )

                val scanOutcome = performIncrementalWalk(
                    roots = roots,
                    existingFingerprints = existingFingerprints,
                    forceFullRescan = forceFullRescan
                )

                when (scanOutcome) {
                    is WalkResult.AbortedRevoked -> {
                        handleRevocationOrMissing(forceRevoked = true)
                        AppResult.Failure(
                            AppError.PermissionDenied(
                                "All Files Access permission was revoked during storage indexing."
                            )
                        )
                    }

                    is WalkResult.Failed -> {
                        val currentCount = indexedFileDao.countAll()
                        _state.value = _state.value.copy(
                            permissionStatus = AllFilesAccessStatus.GRANTED,
                            phase = SharedStorageScanPhase.FAILED,
                            indexedCount = currentCount,
                            errorMessage = scanOutcome.error.message
                        )
                        AppResult.Failure(scanOutcome.error)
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

                        if (forceFullRescan) {
                            indexedFileDao.clearAll()
                            if (scanOutcome.upserts.isNotEmpty()) {
                                indexedFileDao.applyIncrementalDiff(
                                    upserts = scanOutcome.upserts,
                                    deletePaths = emptyList()
                                )
                            }
                        } else if (scanOutcome.upserts.isNotEmpty() || scanOutcome.deletePaths.isNotEmpty()) {
                            indexedFileDao.applyIncrementalDiff(
                                upserts = scanOutcome.upserts,
                                deletePaths = scanOutcome.deletePaths
                            )
                        }

                        val totalCount = indexedFileDao.countAll()
                        val completedAt = clock.nowEpochMillis()
                        val readyState = SharedStorageIndexState(
                            permissionStatus = AllFilesAccessStatus.GRANTED,
                            phase = SharedStorageScanPhase.READY,
                            indexedCount = totalCount,
                            scannedFilesThisPass = scanOutcome.scannedFilesCount,
                            updatedFilesThisPass = scanOutcome.upserts.size,
                            removedFilesThisPass = scanOutcome.deletePaths.size,
                            skippedInaccessibleDirs = scanOutcome.skippedInaccessibleDirs,
                            skippedSymlinkLoops = scanOutcome.skippedSymlinkLoops,
                            duplicateEntriesSkipped = scanOutcome.duplicateEntriesSkipped,
                            lastCompletedAtEpochMillis = completedAt,
                            rootPaths = roots.map { it.path },
                            errorMessage = null
                        )
                        _state.value = readyState
                        AppResult.Success(readyState)
                    }
                }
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
        val existingCount = indexedFileDao.countAll()
        val wasActiveBefore = forceRevoked ||
            wasGrantedInSession ||
            existingCount > 0 ||
            _state.value.permissionStatus == AllFilesAccessStatus.GRANTED ||
            _state.value.permissionStatus == AllFilesAccessStatus.REVOKED

        if (existingCount > 0) {
            indexedFileDao.clearAll()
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
            rootPaths = emptyList()
        )
        return existingCount > 0 ||
            prev.permissionStatus != status ||
            prev.phase != phase
    }

    private sealed interface WalkResult {
        data object AbortedRevoked : WalkResult
        data class Failed(val error: AppError) : WalkResult
        data class Completed(
            val scannedFilesCount: Int,
            val upserts: List<IndexedFileEntity>,
            val deletePaths: List<String>,
            val skippedInaccessibleDirs: Int,
            val skippedSymlinkLoops: Int,
            val duplicateEntriesSkipped: Int
        ) : WalkResult
    }

    private suspend fun performIncrementalWalk(
        roots: List<File>,
        existingFingerprints: Map<String, IndexedFileFingerprint>,
        forceFullRescan: Boolean
    ): WalkResult {
        val visitedDirs = HashSet<String>(256)
        val seenCanonicalFiles = HashSet<String>(existingFingerprints.size.coerceAtLeast(256))
        val unseenPaths = existingFingerprints.keys.toMutableSet()
        val upserts = ArrayList<IndexedFileEntity>(256)

        var scannedFiles = 0
        var skippedInaccessibleDirs = 0
        var skippedSymlinkLoops = 0
        var duplicateEntriesSkipped = 0
        val indexedAt = clock.nowEpochMillis()

        val dirStack = ArrayDeque<Pair<File, String>>(roots.size.coerceAtLeast(8))
        for (root in roots) {
            val rootCanonical = runCatching { root.canonicalPath }.getOrNull() ?: continue
            if (visitedDirs.add(rootCanonical)) {
                dirStack.addLast(root to rootCanonical)
            }
        }

        return try {
            while (dirStack.isNotEmpty()) {
                currentCoroutineContext().ensureActive()

                val (dir, rootCanonical) = dirStack.removeLast()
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
                        // Skip symlinks to external directories to prevent cross-tree traversal cycles.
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
                        dirStack.addLast(childCanonical to rootCanonical)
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
                            prev.isDownload == isDownload

                        if (!unchanged) {
                            upserts.add(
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
                                    indexedAtEpochMillis = indexedAt
                                )
                            )
                        }
                    }
                }
            }

            WalkResult.Completed(
                scannedFilesCount = scannedFiles,
                upserts = upserts,
                deletePaths = unseenPaths.toList(),
                skippedInaccessibleDirs = skippedInaccessibleDirs,
                skippedSymlinkLoops = skippedSymlinkLoops,
                duplicateEntriesSkipped = duplicateEntriesSkipped
            )
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (se: SecurityException) {
            WalkResult.Failed(AppError.PermissionDenied("Shared storage permission error", se))
        } catch (t: Throwable) {
            WalkResult.Failed(AppError.Storage("Failed to scan shared storage", t))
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
        private const val PERMISSION_CHECK_INTERVAL = 128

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
