package com.example.shareflow.data.repository

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.paging.PagingSource
import com.example.shareflow.core.common.AppError
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.core.common.Clock
import com.example.shareflow.core.common.DispatcherProvider
import com.example.shareflow.core.common.SafDocumentInspector
import com.example.shareflow.core.common.SystemClock
import com.example.shareflow.core.permissions.PermissionManager
import com.example.shareflow.core.security.ChecksumVerifier
import com.example.shareflow.data.files.MediaStoreScanner
import com.example.shareflow.data.files.RoomIndexedFilePagingSource
import com.example.shareflow.data.files.SafStorageEngine
import com.example.shareflow.data.files.SharedStorageScanner
import com.example.shareflow.data.local.database.dao.IndexedFileDao
import com.example.shareflow.data.local.database.dao.StorageIndexMetadataDao
import com.example.shareflow.data.local.database.entity.IndexedFileEntity
import com.example.shareflow.data.local.database.entity.StorageIndexMetadataEntity
import com.example.shareflow.data.repository.AndroidAppSharingRepository
import com.example.shareflow.domain.model.AllFilesAccessStatus
import com.example.shareflow.domain.model.FileCapabilities
import com.example.shareflow.domain.model.FileCategory
import com.example.shareflow.domain.model.FileNameValidator
import com.example.shareflow.domain.model.FileOperationFailure
import com.example.shareflow.domain.model.FileOperationResult
import com.example.shareflow.domain.model.FileSortSpec
import com.example.shareflow.domain.model.FileSource
import com.example.shareflow.domain.model.GrantedDirectory
import com.example.shareflow.domain.model.LocalFileEntry
import com.example.shareflow.domain.model.SharedStorageIndexState
import com.example.shareflow.domain.model.SharedStorageScanPhase
import com.example.shareflow.domain.model.StorageCategoryUsage
import com.example.shareflow.domain.repository.FileManagerRepository
import com.example.shareflow.network.transfer.ChunkProcessor
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Unified local file manager repository supporting:
 * - Android 11+ Full Shared-Storage automatic incremental indexing (`MANAGE_EXTERNAL_STORAGE` when user-granted)
 * - Scoped SAF (`ACTION_OPEN_DOCUMENT_TREE`), MediaStore, and ShareFlowReceived fallback across Android 7–17.
 */
class AndroidFileManagerRepository(
    context: Context,
    private val checksumVerifier: ChecksumVerifier,
    private val dispatchers: DispatcherProvider,
    private val receiveRootProvider: () -> File = { ChunkProcessor.defaultReceiveRoot(context.applicationContext) },
    private val indexedFileDao: IndexedFileDao? = null,
    private val permissionManager: PermissionManager = PermissionManager(context.applicationContext),
    private val clock: Clock = SystemClock(),
    private val sharedRootsProvider: (() -> List<File>)? = null,
    private val storageIndexMetadataDao: StorageIndexMetadataDao? = null
) : FileManagerRepository {

    private val appContext = context.applicationContext
    private val mediaStoreScanner = MediaStoreScanner(appContext.contentResolver)
    private val safEngine = SafStorageEngine(appContext, checksumVerifier)
    private val sharedStorageScanner: SharedStorageScanner? = indexedFileDao?.let { dao ->
        SharedStorageScanner(
            context = appContext,
            permissionManager = permissionManager,
            indexedFileDao = dao,
            dispatchers = dispatchers,
            clock = clock,
            storageRootsProvider = sharedRootsProvider,
            metadataDao = storageIndexMetadataDao
        )
    }

    @Volatile
    private var hasPersistedMediaStoreCache: Boolean = false

    private val mutationEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    // Populated asynchronously on IO dispatcher — never runs DocumentFile I/O on Main Thread at DI init.
    private val grantedDirectoriesState = MutableStateFlow<List<GrantedDirectory>>(emptyList())

    private data class DirectoryCacheEntry(
        val entries: List<LocalFileEntry>,
        val timestampMs: Long
    )

    @Volatile
    private var cachedMediaIndex: List<LocalFileEntry>? = null

    @Volatile
    private var cachedMediaIndexTimestampMs: Long = 0L

    private val directoryCache = ConcurrentHashMap<String, DirectoryCacheEntry>()
    private val scanMutex = Mutex()

    override fun observeSharedStorageState(): Flow<SharedStorageIndexState> =
        sharedStorageScanner?.state ?: MutableStateFlow(getSharedStorageState()).asStateFlow()

    override fun getSharedStorageState(): SharedStorageIndexState {
        sharedStorageScanner?.let { return it.state.value }
        val status = when {
            !permissionManager.isAllFilesAccessSupported() -> AllFilesAccessStatus.NOT_APPLICABLE_LEGACY
            permissionManager.isAllFilesAccessGranted() -> AllFilesAccessStatus.GRANTED
            else -> AllFilesAccessStatus.MISSING
        }
        return SharedStorageIndexState(
            permissionStatus = status,
            phase = when (status) {
                AllFilesAccessStatus.GRANTED -> SharedStorageScanPhase.IDLE
                AllFilesAccessStatus.MISSING -> SharedStorageScanPhase.PERMISSION_REQUIRED
                AllFilesAccessStatus.REVOKED -> SharedStorageScanPhase.PERMISSION_REVOKED
                AllFilesAccessStatus.NOT_APPLICABLE_LEGACY -> SharedStorageScanPhase.IDLE
            }
        )
    }

    override suspend fun syncSharedStorage(forceFullRescan: Boolean): AppResult<SharedStorageIndexState> {
        val scanner = sharedStorageScanner ?: return AppResult.Success(getSharedStorageState())
        val result = scanner.sync(forceFullRescan = forceFullRescan)
        if (result is AppResult.Success) {
            if (forceFullRescan || result.data.updatedFilesThisPass > 0 || result.data.removedFilesThisPass > 0) {
                invalidateMediaCache()
                mutationEvents.tryEmit(Unit)
            }
        }
        return result
    }

    override suspend fun recheckAllFilesAccessAndSync(forceRescan: Boolean): Boolean {
        val scanner = sharedStorageScanner ?: return false
        val changed = scanner.recheckPermissionAndSync(forceRescan = forceRescan)
        if (changed) {
            invalidateMediaCache()
            mutationEvents.tryEmit(Unit)
        }
        return changed
    }

    override suspend fun hydratePersistentIndex(): SharedStorageIndexState = withContext(dispatchers.io) {
        val scanner = sharedStorageScanner
        val sharedState = scanner?.hydrateFromDatabase() ?: getSharedStorageState()
        val dao = indexedFileDao
        if (dao != null && !permissionManager.isAllFilesAccessGranted()) {
            val msCount = dao.countBySourceType(StorageIndexMetadataEntity.SOURCE_MEDIA_STORE)
            hasPersistedMediaStoreCache = msCount > 0
            if (msCount > 0) {
                val msMeta = storageIndexMetadataDao?.getBySourceType(StorageIndexMetadataEntity.SOURCE_MEDIA_STORE).orEmpty()
                val latestCompleted = msMeta.mapNotNull { it.lastCompletedEpochMillis }.maxOrNull()
                return@withContext sharedState.copy(
                    indexedCount = msCount,
                    isInitialScanCompleted = msMeta.any { it.initialScanCompleted } || latestCompleted != null,
                    lastCompletedAtEpochMillis = latestCompleted ?: sharedState.lastCompletedAtEpochMillis
                )
            }
        }
        sharedState
    }

    override suspend fun loadPersistedIndexSnapshot(): List<LocalFileEntry> = withContext(dispatchers.io) {
        val dao = indexedFileDao ?: return@withContext emptyList()
        sharedStorageScanner?.hydrateFromDatabase()
        val activeSource = activeIndexSourceType()
        val persistedRows = dao.getAccessibleFilesBySource(activeSource, MAX_MEMORY_INDEX_ITEMS)
            .map { it.toDomainModel() }
        if (activeSource == StorageIndexMetadataEntity.SOURCE_MEDIA_STORE) {
            hasPersistedMediaStoreCache = persistedRows.isNotEmpty()
        }
        if (persistedRows.isEmpty()) return@withContext emptyList()
        val received = scanReceivedDirectoryEntries()
        val merged = mergeDeduplicatedEntries(primary = persistedRows, secondary = received)
        cachedMediaIndex = merged
        cachedMediaIndexTimestampMs = System.currentTimeMillis()
        merged
    }

    override suspend fun syncIncrementalInBackground(forceFullRescan: Boolean): Boolean =
        withContext(dispatchers.io) {
            val scanner = sharedStorageScanner
            if (scanner != null && permissionManager.isAllFilesAccessGranted()) {
                val changed = scanner.recheckPermissionAndSync(forceRescan = forceFullRescan)
                if (changed || forceFullRescan) {
                    invalidateMediaCache()
                    mutationEvents.tryEmit(Unit)
                }
                return@withContext changed
            }

            if (scanner != null) {
                // Ensure revoked All Files Access clears broad index even when running background sync.
                val revokedChanged = scanner.recheckPermissionAndSync(forceRescan = false)
                if (revokedChanged) {
                    invalidateMediaCache()
                    mutationEvents.tryEmit(Unit)
                }
            }

            val dao = indexedFileDao ?: return@withContext false
            val metaDao = storageIndexMetadataDao ?: return@withContext false
            val outcome = scanMutex.withLock {
                mediaStoreScanner.syncIncrementalToDatabase(
                    context = appContext,
                    indexedFileDao = dao,
                    metadataDao = metaDao,
                    ioDispatcher = dispatchers.io,
                    clock = clock,
                    forceFullRescan = forceFullRescan
                )
            }
            hasPersistedMediaStoreCache = outcome.totalIndexedCount > 0
            val changed = outcome.changedCount > 0
            if (changed || forceFullRescan) {
                invalidateMediaCache()
                mutationEvents.tryEmit(Unit)
            }
            changed
        }

    private fun activeIndexSourceType(): String = if (permissionManager.isAllFilesAccessGranted()) {
        StorageIndexMetadataEntity.SOURCE_SHARED_STORAGE
    } else {
        StorageIndexMetadataEntity.SOURCE_MEDIA_STORE
    }

    override fun getSharedStorageRootUris(): List<String> {
        if (!permissionManager.isAllFilesAccessGranted()) return emptyList()
        val scanner = sharedStorageScanner ?: return emptyList()
        return scanner.resolveAccessibleRoots().map { Uri.fromFile(it).toString() }
    }

    override fun createIndexedPagingSource(
        category: FileCategory?,
        searchQuery: String,
        sortSpec: FileSortSpec
    ): PagingSource<Int, LocalFileEntry>? {
        val dao = indexedFileDao ?: return null
        val useShared = permissionManager.isAllFilesAccessGranted()
        if (!useShared && !hasPersistedMediaStoreCache) {
            return null
        }
        val sourceType = if (useShared) {
            StorageIndexMetadataEntity.SOURCE_SHARED_STORAGE
        } else {
            StorageIndexMetadataEntity.SOURCE_MEDIA_STORE
        }
        return RoomIndexedFilePagingSource(
            indexedFileDao = dao,
            ioDispatcher = dispatchers.io,
            category = category,
            searchQuery = searchQuery,
            sortSpec = sortSpec,
            sourceType = sourceType
        )
    }

    override suspend fun queryIndexedCategorySummary(): Map<FileCategory, StorageCategoryUsage>? =
        withContext(dispatchers.io) {
            val dao = indexedFileDao ?: return@withContext null
            val scanner = sharedStorageScanner
            val isShared = permissionManager.isAllFilesAccessGranted()
            if (isShared) {
                if (scanner != null) {
                    scanner.hydrateFromDatabase()
                    if (!scanner.hasCompletedInitialScan()) {
                        scanner.recheckPermissionAndSync()
                    }
                }
                if (!permissionManager.isAllFilesAccessGranted()) return@withContext null
            } else if (!hasPersistedMediaStoreCache) {
                val msCount = dao.countBySourceType(StorageIndexMetadataEntity.SOURCE_MEDIA_STORE)
                if (msCount <= 0) return@withContext null
                hasPersistedMediaStoreCache = true
            }

            val sourceType = activeIndexSourceType()
            val categoryMap = LinkedHashMap<FileCategory, StorageCategoryUsage>()
            dao.getCategoryAggregatesBySource(sourceType).forEach { row ->
                val cat = runCatching { FileCategory.valueOf(row.category) }.getOrNull() ?: return@forEach
                categoryMap[cat] = StorageCategoryUsage(
                    category = cat,
                    bytesUsed = row.totalBytes,
                    itemCount = row.itemCount
                )
            }
            val downloads = dao.getDownloadsAggregateBySource(sourceType)
            if (downloads.itemCount > 0 || !categoryMap.containsKey(FileCategory.DOWNLOADS)) {
                categoryMap[FileCategory.DOWNLOADS] = StorageCategoryUsage(
                    category = FileCategory.DOWNLOADS,
                    bytesUsed = downloads.totalBytes,
                    itemCount = downloads.itemCount
                )
            }
            categoryMap
        }

    override fun getCachedMediaSnapshot(): List<LocalFileEntry>? {
        val cached = cachedMediaIndex ?: return null
        val ageMs = System.currentTimeMillis() - cachedMediaIndexTimestampMs
        return if (ageMs in 0 until MEDIA_CACHE_TTL_MS) cached else null
    }

    private fun invalidateMediaCache() {
        cachedMediaIndex = null
        cachedMediaIndexTimestampMs = 0L
        directoryCache.clear()
    }

    override fun observeStorageChanges(): Flow<Unit> = merge(
        mediaStoreScanner.observeChanges(),
        mutationEvents
    )

    override fun notifyStorageChanged() {
        invalidateMediaCache()
        mutationEvents.tryEmit(Unit)
    }

    override fun observeGrantedDirectories(): Flow<List<GrantedDirectory>> =
        grantedDirectoriesState.asStateFlow()

    override suspend fun registerGrantedDirectory(treeUriString: String): AppResult<GrantedDirectory> =
        withContext(dispatchers.io) {
            val result = safEngine.registerGrantedDirectory(treeUriString)
            refreshGrantedDirectories()
            if (result is AppResult.Success) {
                invalidateMediaCache()
                mutationEvents.tryEmit(Unit)
            }
            result
        }

    override suspend fun releaseGrantedDirectory(treeUriString: String): AppResult<Unit> =
        withContext(dispatchers.io) {
            val result = safEngine.releaseGrantedDirectory(treeUriString)
            refreshGrantedDirectories()
            invalidateMediaCache()
            mutationEvents.tryEmit(Unit)
            result
        }

    override suspend fun scanAccessibleMedia(): AppResult<List<LocalFileEntry>> =
        withContext(dispatchers.io) {
            val scanner = sharedStorageScanner
            scanner?.hydrateFromDatabase()

            val now = System.currentTimeMillis()
            val fastCached = cachedMediaIndex
            if (fastCached != null && (now - cachedMediaIndexTimestampMs) in 0 until MEDIA_CACHE_TTL_MS) {
                return@withContext AppResult.Success(fastCached)
            }

            scanMutex.withLock {
                val lockedNow = System.currentTimeMillis()
                val cached = cachedMediaIndex
                if (cached != null && (lockedNow - cachedMediaIndexTimestampMs) in 0 until MEDIA_CACHE_TTL_MS) {
                    return@withLock AppResult.Success(cached)
                }

                refreshGrantedDirectories()

                if (indexedFileDao != null && permissionManager.isAllFilesAccessGranted()) {
                    // Only run an inline initial scan when Room has no completed shared-storage index yet.
                    if (scanner != null && !scanner.hasCompletedInitialScan()) {
                        scanner.recheckPermissionAndSync()
                    }
                    val (indexedEntries, receivedEntries, safEntries) = coroutineScope {
                        val indexedDeferred = async(dispatchers.io) {
                            indexedFileDao.getAccessibleFilesBySource(
                                StorageIndexMetadataEntity.SOURCE_SHARED_STORAGE,
                                MAX_MEMORY_INDEX_ITEMS
                            ).map { it.toDomainModel() }
                        }
                        val receivedDeferred = async(dispatchers.io) {
                            scanReceivedDirectoryEntries()
                        }
                        val safDeferred = async(dispatchers.io) {
                            scanGrantedSafDirectoriesRecursiveParallel()
                        }
                        Triple(
                            indexedDeferred.await(),
                            receivedDeferred.await(),
                            safDeferred.await()
                        )
                    }
                    val merged = mergeDeduplicatedEntries(
                        primary = indexedEntries,
                        secondary = if (safEntries.isEmpty()) receivedEntries else receivedEntries + safEntries
                    )
                    cachedMediaIndex = merged
                    cachedMediaIndexTimestampMs = System.currentTimeMillis()
                    return@withLock AppResult.Success(merged)
                }

                // Scoped Storage / MediaStore persistent path: reuse Room index immediately if populated.
                if (indexedFileDao != null && storageIndexMetadataDao != null) {
                    val existingMsCount = indexedFileDao.countBySourceType(
                        StorageIndexMetadataEntity.SOURCE_MEDIA_STORE
                    )
                    if (existingMsCount > 0) {
                        hasPersistedMediaStoreCache = true
                        val (msRows, receivedEntries, safEntries) = coroutineScope {
                            val msDeferred = async(dispatchers.io) {
                                indexedFileDao.getAccessibleFilesBySource(
                                    StorageIndexMetadataEntity.SOURCE_MEDIA_STORE,
                                    MAX_MEMORY_INDEX_ITEMS
                                ).map { it.toDomainModel() }
                            }
                            val receivedDeferred = async(dispatchers.io) {
                                scanReceivedDirectoryEntries()
                            }
                            val safDeferred = async(dispatchers.io) {
                                scanGrantedSafDirectoriesRecursiveParallel()
                            }
                            Triple(msDeferred.await(), receivedDeferred.await(), safDeferred.await())
                        }
                        val merged = mergeDeduplicatedEntries(
                            primary = msRows,
                            secondary = if (safEntries.isEmpty()) receivedEntries else receivedEntries + safEntries
                        )
                        cachedMediaIndex = merged
                        cachedMediaIndexTimestampMs = System.currentTimeMillis()
                        return@withLock AppResult.Success(merged)
                    }

                    val syncOutcome = mediaStoreScanner.syncIncrementalToDatabase(
                        context = appContext,
                        indexedFileDao = indexedFileDao,
                        metadataDao = storageIndexMetadataDao,
                        ioDispatcher = dispatchers.io,
                        clock = clock,
                        forceFullRescan = false
                    )
                    hasPersistedMediaStoreCache = syncOutcome.totalIndexedCount > 0
                    val msRows = indexedFileDao.getAccessibleFilesBySource(
                        StorageIndexMetadataEntity.SOURCE_MEDIA_STORE,
                        MAX_MEMORY_INDEX_ITEMS
                    ).map { it.toDomainModel() }
                    val receivedEntries = scanReceivedDirectoryEntries()
                    val safEntries = scanGrantedSafDirectoriesRecursiveParallel()
                    val merged = mergeDeduplicatedEntries(
                        primary = msRows,
                        secondary = if (safEntries.isEmpty()) receivedEntries else receivedEntries + safEntries
                    )
                    if (merged.isEmpty() && syncOutcome.permissionDenied && grantedDirectoriesState.value.isEmpty()) {
                        return@withLock AppResult.Failure(
                            AppError.PermissionDenied(
                                "MediaStore access is currently restricted. Use Photo Picker or select a folder via SAF."
                            )
                        )
                    }
                    cachedMediaIndex = merged
                    cachedMediaIndexTimestampMs = System.currentTimeMillis()
                    return@withLock AppResult.Success(merged)
                }

                val (mediaResult, receivedEntries, safEntries) = coroutineScope {
                    val mediaDeferred = async(dispatchers.io) {
                        mediaStoreScanner.scanAccessibleMediaParallel(dispatchers.io)
                    }
                    val receivedDeferred = async(dispatchers.io) {
                        scanReceivedDirectoryEntries()
                    }
                    val safDeferred = async(dispatchers.io) {
                        scanGrantedSafDirectoriesRecursiveParallel()
                    }
                    Triple(
                        mediaDeferred.await(),
                        receivedDeferred.await(),
                        safDeferred.await()
                    )
                }

                val mediaEntries = (mediaResult as? AppResult.Success)?.data.orEmpty()
                val merged = mergeDeduplicatedEntries(
                    primary = mediaEntries,
                    secondary = if (safEntries.isEmpty()) receivedEntries else receivedEntries + safEntries
                )
                if (merged.isEmpty() && mediaResult is AppResult.Failure && grantedDirectoriesState.value.isEmpty()) {
                    mediaResult
                } else {
                    cachedMediaIndex = merged
                    cachedMediaIndexTimestampMs = System.currentTimeMillis()
                    AppResult.Success(merged)
                }
            }
        }

    override suspend fun listDirectory(treeUriString: String): AppResult<List<LocalFileEntry>> =
        withContext(dispatchers.io) {
            val now = System.currentTimeMillis()
            val cached = directoryCache[treeUriString]
            if (cached != null && (now - cached.timestampMs) in 0 until DIRECTORY_CACHE_TTL_MS) {
                return@withContext AppResult.Success(cached.entries)
            }

            if (treeUriString.startsWith("file://")) {
                val localDir = resolveAllowedLocalDirectory(treeUriString)
                    ?: return@withContext AppResult.Failure(
                        AppError.PermissionDenied("Directory requires All Files Access or is restricted.")
                    )
                val entries = listLocalDirectoryChildren(localDir)
                directoryCache[treeUriString] = DirectoryCacheEntry(
                    entries = entries,
                    timestampMs = System.currentTimeMillis()
                )
                return@withContext AppResult.Success(entries)
            }

            val result = safEngine.listDirectory(treeUriString)
            when (result) {
                is AppResult.Success -> {
                    directoryCache[treeUriString] = DirectoryCacheEntry(
                        entries = result.data,
                        timestampMs = System.currentTimeMillis()
                    )
                }
                is AppResult.Failure -> {
                    directoryCache.remove(treeUriString)
                    refreshGrantedDirectories()
                }
            }
            result
        }

    override suspend fun inspectFile(documentUriString: String): AppResult<LocalFileEntry> =
        withContext(dispatchers.io) {
            resolveManagedLocalFile(documentUriString)?.let { localFile ->
                return@withContext AppResult.Success(localFileToEntry(localFile))
            }
            safEngine.inspectFile(documentUriString)
        }

    override suspend fun queryByCategory(category: FileCategory): AppResult<List<LocalFileEntry>> =
        withContext(dispatchers.io) {
            if (indexedFileDao != null && permissionManager.isAllFilesAccessGranted()) {
                val scanner = sharedStorageScanner
                if (scanner != null) {
                    scanner.hydrateFromDatabase()
                    if (!scanner.hasCompletedInitialScan()) {
                        scanner.recheckPermissionAndSync()
                    }
                }
                if (permissionManager.isAllFilesAccessGranted()) {
                    val indexed = if (category == FileCategory.DOWNLOADS) {
                        indexedFileDao.getDownloadFilesBySource(
                            StorageIndexMetadataEntity.SOURCE_SHARED_STORAGE,
                            MAX_MEMORY_INDEX_ITEMS
                        )
                    } else {
                        indexedFileDao.getFilesBySourceAndCategory(
                            StorageIndexMetadataEntity.SOURCE_SHARED_STORAGE,
                            category.name,
                            MAX_MEMORY_INDEX_ITEMS
                        )
                    }.map { it.toDomainModel() }
                    val received = scanReceivedDirectoryEntries().filter {
                        !it.isDirectory && it.matchesCategory(category)
                    }
                    return@withContext AppResult.Success(
                        mergeDeduplicatedEntries(primary = indexed, secondary = received)
                    )
                }
            }

            when (val mediaResult = scanAccessibleMedia()) {
                is AppResult.Success -> {
                    val filtered = mediaResult.data.filter { !it.isDirectory && it.matchesCategory(category) }
                    AppResult.Success(filtered)
                }
                is AppResult.Failure -> mediaResult
            }
        }

    override suspend fun createFolder(
        parentDirectoryUriString: String,
        folderName: String
    ): AppResult<LocalFileEntry> = withContext(dispatchers.io) {
        if (parentDirectoryUriString.startsWith("file://")) {
            val sanitized = FileNameValidator.sanitize(folderName)
            if (!FileNameValidator.isValid(sanitized)) {
                return@withContext AppResult.Failure(AppError.Validation("Invalid folder name."))
            }
            val parentDir = resolveAllowedLocalDirectory(parentDirectoryUriString)
                ?: return@withContext AppResult.Failure(
                    AppError.PermissionDenied("All Files Access is required to create folders here.")
                )
            val candidate = File(parentDir, sanitized).canonicalFile
            if (candidate.parentFile != parentDir) {
                return@withContext AppResult.Failure(AppError.Security("Unsafe folder path blocked."))
            }
            if (candidate.exists()) {
                return@withContext AppResult.Failure(AppError.Validation("Folder already exists."))
            }
            return@withContext if (candidate.mkdir()) {
                invalidateMediaCache()
                mutationEvents.tryEmit(Unit)
                AppResult.Success(localDirectoryToEntry(candidate, parentDirectoryUriString))
            } else {
                AppResult.Failure(AppError.Storage("Unable to create folder."))
            }
        }

        val result = safEngine.createFolder(parentDirectoryUriString, folderName)
        if (result is AppResult.Success) {
            invalidateMediaCache()
            mutationEvents.tryEmit(Unit)
        }
        result
    }

    override suspend fun renameFile(
        documentUriString: String,
        newName: String
    ): AppResult<LocalFileEntry> = withContext(dispatchers.io) {
        resolveManagedLocalFile(documentUriString)?.let { localFile ->
            if (!FileNameValidator.isValid(newName)) {
                return@withContext AppResult.Failure(AppError.Validation("Invalid file name."))
            }
            val parent = localFile.parentFile?.canonicalFile
                ?: return@withContext AppResult.Failure(AppError.Storage("Parent directory unavailable."))
            val target = File(parent, newName.trim()).canonicalFile
            if (target.parentFile != parent) {
                return@withContext AppResult.Failure(AppError.Security("Unsafe destination file name blocked."))
            }
            if (target.exists()) {
                return@withContext AppResult.Failure(AppError.Validation("A file with that name already exists."))
            }
            val oldPath = localFile.canonicalPath
            return@withContext if (localFile.renameTo(target)) {
                val entry = localFileToEntry(target)
                indexedFileDao?.let { dao ->
                    dao.deleteByPathOrUri(oldPath, documentUriString)
                    resolveRootForLocalFile(target)?.let { root ->
                        dao.upsertAll(listOf(localFileToIndexedEntity(target, root)))
                    }
                }
                invalidateMediaCache()
                mutationEvents.tryEmit(Unit)
                AppResult.Success(entry)
            } else {
                AppResult.Failure(AppError.Storage("Unable to rename file."))
            }
        }
        val result = safEngine.renameFile(documentUriString, newName)
        if (result is AppResult.Success) {
            invalidateMediaCache()
            mutationEvents.tryEmit(Unit)
        }
        result
    }

    override suspend fun copyFiles(
        sourceUris: List<String>,
        targetDirectoryUriString: String
    ): AppResult<FileOperationResult> = withContext(dispatchers.io) {
        if (targetDirectoryUriString.startsWith("file://")) {
            val targetDir = resolveAllowedLocalDirectory(targetDirectoryUriString)
                ?: return@withContext AppResult.Failure(
                    AppError.PermissionDenied("Destination folder requires All Files Access or is restricted.")
                )
            val result = copyIntoLocalDirectory(sourceUris, targetDir)
            if (result.succeededCount > 0) {
                invalidateMediaCache()
                mutationEvents.tryEmit(Unit)
            }
            return@withContext AppResult.Success(result)
        }

        val result = safEngine.copyFiles(sourceUris, targetDirectoryUriString)
        if (result is AppResult.Success && result.data.succeededCount > 0) {
            invalidateMediaCache()
            mutationEvents.tryEmit(Unit)
        }
        result
    }

    override suspend fun moveFiles(
        sourceUris: List<String>,
        targetDirectoryUriString: String
    ): AppResult<FileOperationResult> = withContext(dispatchers.io) {
        if (targetDirectoryUriString.startsWith("file://")) {
            val targetDir = resolveAllowedLocalDirectory(targetDirectoryUriString)
                ?: return@withContext AppResult.Failure(
                    AppError.PermissionDenied("Destination folder requires All Files Access or is restricted.")
                )
            // Copy first, then delete each copied source only if its copy succeeded
            val copiedSourcePairs = copyIntoLocalDirectoryWithSources(sourceUris, targetDir)
            val finalSucceeded = mutableListOf<String>()
            val finalFailures = copiedSourcePairs.failures.toMutableList()
            for ((srcUri, destUri) in copiedSourcePairs.copiedPairs) {
                val localSource = resolveManagedLocalFile(srcUri)
                val deleted = if (localSource != null) {
                    val canonical = localSource.canonicalPath
                    val ok = !localSource.exists() || localSource.delete()
                    if (ok) {
                        indexedFileDao?.deleteByPathOrUri(canonical, srcUri)
                    }
                    ok
                } else {
                    deleteFiles(listOf(srcUri)).let { res ->
                        res is AppResult.Success && res.data.succeededCount > 0
                    }
                }
                if (deleted) {
                    finalSucceeded.add(destUri)
                } else {
                    finalFailures.add(
                        FileOperationFailure(
                            uriString = srcUri,
                            displayName = null,
                            reason = "Copied to destination, but could not remove source file."
                        )
                    )
                }
            }
            if (finalSucceeded.isNotEmpty()) {
                invalidateMediaCache()
                mutationEvents.tryEmit(Unit)
            }
            return@withContext AppResult.Success(
                FileOperationResult(succeededUris = finalSucceeded, failures = finalFailures)
            )
        }

        // Target is SAF: handle local file:// sources cleanly so SafStorageEngine only handles SAF deletes
        val succeeded = mutableListOf<String>()
        val failures = mutableListOf<FileOperationFailure>()
        val safSources = mutableListOf<String>()

        for (src in sourceUris) {
            val localFile = resolveManagedLocalFile(src)
            if (localFile != null) {
                when (val copyRes = safEngine.copyFiles(listOf(src), targetDirectoryUriString)) {
                    is AppResult.Failure -> {
                        failures.add(
                            FileOperationFailure(
                                uriString = src,
                                displayName = localFile.name,
                                reason = copyRes.error.message
                            )
                        )
                    }
                    is AppResult.Success -> {
                        val copiedDest = copyRes.data.succeededUris.firstOrNull()
                        if (copiedDest != null) {
                            val oldCanonical = localFile.canonicalPath
                            if (!localFile.exists() || localFile.delete()) {
                                indexedFileDao?.deleteByPathOrUri(oldCanonical, src)
                                succeeded.add(copiedDest)
                            } else {
                                failures.add(
                                    FileOperationFailure(
                                        uriString = src,
                                        displayName = localFile.name,
                                        reason = "Copied to destination, but could not delete local source."
                                    )
                                )
                            }
                        } else {
                            failures.addAll(copyRes.data.failures)
                        }
                    }
                }
            } else {
                safSources.add(src)
            }
        }

        if (safSources.isNotEmpty()) {
            when (val safRes = safEngine.moveFiles(safSources, targetDirectoryUriString)) {
                is AppResult.Success -> {
                    succeeded.addAll(safRes.data.succeededUris)
                    failures.addAll(safRes.data.failures)
                }
                is AppResult.Failure -> {
                    safSources.forEach { target ->
                        failures.add(
                            FileOperationFailure(
                                uriString = target,
                                displayName = null,
                                reason = safRes.error.message
                            )
                        )
                    }
                }
            }
        }

        if (succeeded.isNotEmpty()) {
            invalidateMediaCache()
            mutationEvents.tryEmit(Unit)
        }
        AppResult.Success(FileOperationResult(succeededUris = succeeded, failures = failures))
    }

    override suspend fun deleteFiles(
        documentUris: List<String>
    ): AppResult<FileOperationResult> = withContext(dispatchers.io) {
        val localTargets = mutableListOf<Pair<String, File>>()
        val safTargets = mutableListOf<String>()
        for (uriStr in documentUris) {
            val local = resolveManagedLocalFile(uriStr)
            if (local != null) {
                localTargets.add(uriStr to local)
            } else {
                safTargets.add(uriStr)
            }
        }

        val succeeded = mutableListOf<String>()
        val failures = mutableListOf<FileOperationFailure>()

        for ((uriStr, file) in localTargets) {
            val canonicalPath = runCatching { file.canonicalPath }.getOrNull()
            if (!file.exists() || file.delete()) {
                succeeded.add(uriStr)
                if (canonicalPath != null) {
                    indexedFileDao?.deleteByPathOrUri(canonicalPath, uriStr)
                }
            } else {
                failures.add(
                    FileOperationFailure(
                        uriString = uriStr,
                        displayName = file.name,
                        reason = "Unable to delete ${file.name}"
                    )
                )
            }
        }

        if (safTargets.isNotEmpty()) {
            when (val safRes = safEngine.deleteFiles(safTargets)) {
                is AppResult.Success -> {
                    succeeded.addAll(safRes.data.succeededUris)
                    failures.addAll(safRes.data.failures)
                }
                is AppResult.Failure -> {
                    safTargets.forEach { target ->
                        failures.add(
                            FileOperationFailure(
                                uriString = target,
                                displayName = null,
                                reason = safRes.error.message
                            )
                        )
                    }
                }
            }
        }

        if (succeeded.isNotEmpty()) {
            invalidateMediaCache()
            mutationEvents.tryEmit(Unit)
        }
        AppResult.Success(
            FileOperationResult(
                succeededUris = succeeded,
                failures = failures
            )
        )
    }

    override suspend fun readTextPreview(
        documentUriString: String,
        maxBytes: Int
    ): AppResult<String> = withContext(dispatchers.io) {
        resolveManagedLocalFile(documentUriString)?.let { localFile ->
            return@withContext runCatching {
                FileInputStream(localFile).use { input ->
                    val buffer = ByteArray(maxBytes.coerceAtLeast(1024))
                    val read = input.read(buffer)
                    if (read <= 0) "" else String(buffer, 0, read, Charsets.UTF_8)
                }
            }.fold(
                onSuccess = { AppResult.Success(it) },
                onFailure = { AppResult.Failure(AppError.Storage("Unable to read text preview", it)) }
            )
        }
        safEngine.readTextPreview(documentUriString, maxBytes)
    }

    override suspend fun computeSha256(documentUriString: String): AppResult<String> =
        withContext(dispatchers.io) {
            resolveManagedLocalFile(documentUriString)?.let { localFile ->
                return@withContext runCatching {
                    FileInputStream(localFile).use { input ->
                        checksumVerifier.computeSha256(input)
                    }
                }.getOrElse { AppResult.Failure(AppError.Storage("Unable to compute SHA-256", it)) }
            }
            safEngine.computeSha256(documentUriString)
        }

    private data class LocalCopyWithSourcesResult(
        val copiedPairs: List<Pair<String, String>>,
        val failures: List<FileOperationFailure>
    )

    private suspend fun copyIntoLocalDirectory(
        sourceUris: List<String>,
        targetDir: File
    ): FileOperationResult {
        val outcome = copyIntoLocalDirectoryWithSources(sourceUris, targetDir)
        return FileOperationResult(
            succeededUris = outcome.copiedPairs.map { it.second },
            failures = outcome.failures
        )
    }

    private suspend fun copyIntoLocalDirectoryWithSources(
        sourceUris: List<String>,
        targetDir: File
    ): LocalCopyWithSourcesResult {
        val copiedPairs = mutableListOf<Pair<String, String>>()
        val failures = mutableListOf<FileOperationFailure>()
        val targetRoot = resolveRootForLocalFile(targetDir)

        for (srcUriStr in sourceUris) {
            val uri = runCatching { Uri.parse(srcUriStr) }.getOrNull()
            if (uri == null) {
                failures.add(FileOperationFailure(srcUriStr, null, "Invalid source URI"))
                continue
            }
            val metaName = resolveDisplayNameForCopy(uri, srcUriStr)
            val safeName = if (FileNameValidator.isValid(metaName)) metaName else "copied_file_${System.currentTimeMillis()}"
            var destFile = File(targetDir, safeName)
            var counter = 1
            while (destFile.exists()) {
                val base = safeName.substringBeforeLast('.', safeName)
                val ext = safeName.substringAfterLast('.', "")
                val suffixName = if (ext.isNotEmpty() && base != safeName) "${base}_$counter.$ext" else "${safeName}_$counter"
                destFile = File(targetDir, suffixName)
                counter++
            }

            val copyAttempt = runCatching {
                val inputStream = if (uri.scheme == "file") {
                    val srcFile = resolveManagedLocalFile(srcUriStr)
                        ?: throw SecurityException("Source file access blocked")
                    FileInputStream(srcFile)
                } else {
                    appContext.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("Cannot open source stream")
                }
                inputStream.use { input ->
                    FileOutputStream(destFile).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                        }
                    }
                }
                destFile.canonicalFile
            }

            copyAttempt.onSuccess { canonicalDest ->
                val destUriStr = Uri.fromFile(canonicalDest).toString()
                copiedPairs.add(srcUriStr to destUriStr)
                if (targetRoot != null) {
                    indexedFileDao?.upsertAll(listOf(localFileToIndexedEntity(canonicalDest, targetRoot)))
                }
            }.onFailure { err ->
                runCatching { if (destFile.exists()) destFile.delete() }
                failures.add(
                    FileOperationFailure(
                        uriString = srcUriStr,
                        displayName = safeName,
                        reason = err.message ?: "Copy failed"
                    )
                )
            }
        }
        return LocalCopyWithSourcesResult(copiedPairs = copiedPairs, failures = failures)
    }

    private fun resolveDisplayNameForCopy(uri: Uri, raw: String): String {
        if (uri.scheme == "file") {
            return File(uri.path.orEmpty()).name.ifBlank { "file" }
        }
        return SafDocumentInspector.inspectUri(appContext, uri)?.displayName
            ?: raw.substringAfterLast('/').ifBlank { "file" }
    }

    private fun listLocalDirectoryChildren(dir: File): List<LocalFileEntry> {
        val parentUriString = Uri.fromFile(dir).toString()
        val rootCanonical = resolveRootForLocalFile(dir)?.path ?: dir.path
        val children = runCatching { dir.listFiles() }.getOrNull().orEmpty()
        return children.mapNotNull { child ->
            val name = child.name
            if (name.isBlank() || name.startsWith(".")) return@mapNotNull null
            if (child.isDirectory) {
                val canonical = runCatching { child.canonicalFile }.getOrNull() ?: return@mapNotNull null
                if (SharedStorageScanner.isProtectedOrIgnoredDirectory(canonical, rootCanonical)) {
                    return@mapNotNull null
                }
                if (!canonical.canRead()) return@mapNotNull null
                localDirectoryToEntry(canonical, parentUriString)
            } else if (child.isFile) {
                if (name.endsWith(".sfpart", ignoreCase = true) ||
                    name.equals(AndroidAppSharingRepository.BUNDLE_MANIFEST_FILE_NAME, ignoreCase = true)
                ) {
                    return@mapNotNull null
                }
                val canonical = runCatching { child.canonicalFile }.getOrNull() ?: return@mapNotNull null
                if (!canonical.canRead()) return@mapNotNull null
                localFileToEntry(canonical, isSharedRoot = true, rootCanonicalPath = rootCanonical)
            } else {
                null
            }
        }.sortedWith(
            compareByDescending<LocalFileEntry> { it.isDirectory }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.displayName }
        )
    }

    private fun scanReceivedDirectoryEntries(): List<LocalFileEntry> {
        val receiveRoot = receiveRootProvider()
        if (!receiveRoot.exists() || !receiveRoot.isDirectory) return emptyList()

        return runCatching {
            receiveRoot.walkTopDown()
                .maxDepth(3)
                .onEnter { dir -> !dir.name.equals(".shareflow_staging", ignoreCase = true) }
                .filter { file ->
                    if (!file.isFile || file.length() <= 0L) return@filter false
                    val path = file.absolutePath
                    if (path.contains(".shareflow_staging")) return@filter false
                    if (file.name.equals(AndroidAppSharingRepository.BUNDLE_MANIFEST_FILE_NAME, ignoreCase = true)) {
                        return@filter false
                    }
                    // Inside a split APK bundle folder, show only base.apk rather than confusing config splits
                    val parentHasManifest = file.parentFile?.let {
                        File(it, AndroidAppSharingRepository.BUNDLE_MANIFEST_FILE_NAME).exists()
                    } == true
                    if (parentHasManifest && file.extension.equals("apk", ignoreCase = true) &&
                        !file.name.equals("base.apk", ignoreCase = true)
                    ) {
                        return@filter false
                    }
                    true
                }
                .map { localFileToEntry(it) }
                .sortedByDescending { it.lastModifiedEpochMillis }
                .toList()
        }.getOrDefault(emptyList())
    }

    private fun localDirectoryToEntry(dir: File, parentUriString: String?): LocalFileEntry {
        val canWrite = runCatching { dir.canWrite() }.getOrDefault(false)
        return LocalFileEntry(
            uriString = Uri.fromFile(dir).toString(),
            displayName = dir.name.ifBlank { dir.path },
            mimeType = "vnd.android.document/directory",
            sizeBytes = 0L,
            lastModifiedEpochMillis = runCatching { dir.lastModified() }.getOrDefault(0L),
            category = FileCategory.OTHER,
            isDirectory = true,
            parentUriString = parentUriString,
            source = FileSource.SHARED_STORAGE,
            capabilities = FileCapabilities(
                canRead = runCatching { dir.canRead() }.getOrDefault(true),
                canWrite = canWrite,
                canRename = canWrite,
                canDelete = canWrite,
                canCreateChildren = canWrite
            ),
            isAccessible = true,
            isDownload = false
        )
    }

    private fun localFileToEntry(
        file: File,
        isSharedRoot: Boolean = false,
        rootCanonicalPath: String? = null
    ): LocalFileEntry {
        val mime = SharedStorageScanner.resolveMimeType(file.name)
        val category = SafDocumentInspector.classifyCategory(mime, file.name)
        val isUnderReceiveRoot = isInsideReceiveRoot(file)
        val uriString = if (!isSharedRoot && isUnderReceiveRoot) {
            runCatching {
                FileProvider.getUriForFile(
                    appContext,
                    "${appContext.packageName}.fileprovider",
                    file
                ).toString()
            }.getOrElse {
                Uri.fromFile(file).toString()
            }
        } else {
            Uri.fromFile(file).toString()
        }

        val isDownload = if (rootCanonicalPath != null) {
            SharedStorageScanner.isInsideDownloadsPath(file.path, rootCanonicalPath) || isUnderReceiveRoot
        } else {
            isUnderReceiveRoot
        }
        val canWrite = runCatching { file.canWrite() }.getOrDefault(false)
        return LocalFileEntry(
            uriString = uriString,
            displayName = file.name,
            mimeType = mime,
            sizeBytes = runCatching { file.length() }.getOrDefault(0L),
            lastModifiedEpochMillis = runCatching { file.lastModified() }.getOrDefault(0L),
            category = category,
            isDirectory = false,
            parentUriString = file.parentFile?.let { Uri.fromFile(it).toString() },
            source = if (isUnderReceiveRoot && !isSharedRoot) FileSource.MEDIA_STORE else FileSource.SHARED_STORAGE,
            capabilities = FileCapabilities(
                canRead = runCatching { file.canRead() }.getOrDefault(true),
                canWrite = canWrite,
                canDelete = canWrite,
                canRename = canWrite,
                canCreateChildren = false
            ),
            isAccessible = file.exists() && runCatching { file.canRead() }.getOrDefault(false),
            isDownload = isDownload
        )
    }

    private fun localFileToIndexedEntity(file: File, root: File): IndexedFileEntity {
        val canonical = file.canonicalFile
        val rootPath = root.canonicalPath
        val mime = SharedStorageScanner.resolveMimeType(canonical.name)
        val category = SafDocumentInspector.classifyCategory(mime, canonical.name)
        val modified = canonical.lastModified().coerceAtLeast(0L)
        return IndexedFileEntity(
            canonicalPath = canonical.path,
            uriString = Uri.fromFile(canonical).toString(),
            displayName = canonical.name,
            mimeType = mime,
            sizeBytes = canonical.length().coerceAtLeast(0L),
            lastModifiedEpochMillis = modified,
            category = category.name,
            isDirectory = false,
            parentPath = canonical.parentFile?.path.orEmpty(),
            rootPath = rootPath,
            isDownload = SharedStorageScanner.isInsideDownloadsPath(canonical.path, rootPath),
            canRead = canonical.canRead(),
            canWrite = canonical.canWrite(),
            indexedAtEpochMillis = clock.nowEpochMillis(),
            volumeId = sharedStorageScanner?.resolveVolumeId(root) ?: IndexedFileEntity.DEFAULT_VOLUME_ID,
            dateAddedEpochMillis = modified,
            sourceType = StorageIndexMetadataEntity.SOURCE_SHARED_STORAGE
        )
    }

    private suspend fun scanGrantedSafDirectoriesRecursiveParallel(): List<LocalFileEntry> {
        val granted = grantedDirectoriesState.value.filter { it.isAccessible }
        if (granted.isEmpty()) return emptyList()
        if (granted.size == 1) {
            val listed = safEngine.listDirectoryRecursive(
                treeUriString = granted[0].treeUriString,
                maxDepth = SafStorageEngine.DEFAULT_RECURSIVE_MAX_DEPTH,
                maxEntries = SafStorageEngine.DEFAULT_RECURSIVE_MAX_ENTRIES
            )
            return (listed as? AppResult.Success)?.data.orEmpty()
        }
        val perDirCap = (SafStorageEngine.DEFAULT_RECURSIVE_MAX_ENTRIES / granted.size).coerceAtLeast(250)
        return coroutineScope {
            granted.map { dir ->
                async(dispatchers.io) {
                    val listed = safEngine.listDirectoryRecursive(
                        treeUriString = dir.treeUriString,
                        maxDepth = SafStorageEngine.DEFAULT_RECURSIVE_MAX_DEPTH,
                        maxEntries = perDirCap
                    )
                    (listed as? AppResult.Success)?.data.orEmpty()
                }
            }.awaitAll().flatten().take(SafStorageEngine.DEFAULT_RECURSIVE_MAX_ENTRIES)
        }
    }

    private fun mergeDeduplicatedEntries(
        primary: List<LocalFileEntry>,
        secondary: List<LocalFileEntry>
    ): List<LocalFileEntry> {
        val byUri = LinkedHashMap<String, LocalFileEntry>(primary.size + secondary.size)
        val seenSignatures = HashSet<String>(primary.size + secondary.size)

        for (entry in primary) {
            if (byUri.putIfAbsent(entry.uriString, entry) == null) {
                seenSignatures.add(dedupeSignature(entry))
            }
        }
        for (entry in secondary) {
            val sig = dedupeSignature(entry)
            if (sig !in seenSignatures && !byUri.containsKey(entry.uriString)) {
                byUri[entry.uriString] = entry
                seenSignatures.add(sig)
            }
        }
        return byUri.values.sortedByDescending { it.lastModifiedEpochMillis }
    }

    private fun dedupeSignature(entry: LocalFileEntry): String =
        "${entry.displayName.trim().lowercase()}|${entry.sizeBytes}"

    private fun isInsideReceiveRoot(file: File): Boolean {
        val receiveRoot = runCatching { receiveRootProvider().canonicalFile }.getOrNull() ?: return false
        val rootPrefix = receiveRoot.path.trimEnd(File.separatorChar) + File.separator
        val canonicalPath = runCatching { file.canonicalPath }.getOrNull() ?: return false
        return canonicalPath == receiveRoot.path || canonicalPath.startsWith(rootPrefix)
    }

    private fun resolveRootForLocalFile(file: File): File? {
        val canonicalPath = runCatching { file.canonicalPath }.getOrNull() ?: return null
        val roots = sharedStorageScanner?.resolveAccessibleRoots().orEmpty()
        for (root in roots) {
            val prefix = root.path.trimEnd(File.separatorChar) + File.separator
            if (canonicalPath == root.path || canonicalPath.startsWith(prefix)) {
                return root
            }
        }
        return null
    }

    private fun resolveAllowedLocalDirectory(uriString: String): File? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        if (uri.scheme != "file") return null
        val path = uri.path ?: return null
        val canonical = runCatching { File(path).canonicalFile }.getOrNull() ?: return null
        if (!canonical.exists() || !canonical.isDirectory || !canonical.canRead()) return null

        if (isInsideReceiveRoot(canonical)) {
            return canonical
        }

        if (!permissionManager.isAllFilesAccessGranted()) return null
        val root = resolveRootForLocalFile(canonical) ?: return null
        if (SharedStorageScanner.isProtectedOrIgnoredDirectory(canonical, root.path)) {
            return null
        }
        return canonical
    }

    private fun resolveManagedLocalFile(uriString: String): File? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        val receiveRoot = runCatching { receiveRootProvider().canonicalFile }.getOrNull()

        val candidate = when {
            uri.scheme == "file" -> uri.path?.let { File(it) }
            uri.scheme == "content" && uri.authority == "${appContext.packageName}.fileprovider" -> {
                val segments = uri.pathSegments.orEmpty()
                if (receiveRoot != null &&
                    segments.size >= 2 &&
                    (segments[0] == "shareflow_received_external" || segments[0] == "shareflow_received_internal")
                ) {
                    val rel = segments.drop(1).joinToString(File.separator)
                    File(receiveRoot, rel)
                } else {
                    null
                }
            }
            else -> null
        } ?: return null

        val canonical = runCatching { candidate.canonicalFile }.getOrNull() ?: return null
        if (!canonical.exists() || !canonical.isFile) return null

        if (receiveRoot != null) {
            val rootPrefix = receiveRoot.path.trimEnd(File.separatorChar) + File.separator
            if (canonical.path.startsWith(rootPrefix)) {
                return canonical
            }
        }

        if (!permissionManager.isAllFilesAccessGranted()) return null
        val sharedRoot = resolveRootForLocalFile(canonical) ?: return null
        val parentDir = canonical.parentFile ?: return null
        if (SharedStorageScanner.isProtectedOrIgnoredDirectory(parentDir, sharedRoot.path)) {
            return null
        }
        return canonical
    }

    private fun refreshGrantedDirectories() {
        grantedDirectoriesState.value = safEngine.listGrantedDirectories()
    }

    companion object {
        private const val MEDIA_CACHE_TTL_MS = 15_000L
        private const val DIRECTORY_CACHE_TTL_MS = 10_000L
        private const val MAX_MEMORY_INDEX_ITEMS = 5_000
    }
}
