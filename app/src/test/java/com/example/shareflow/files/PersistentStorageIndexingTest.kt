package com.example.shareflow.files

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Build
import android.os.Looper
import android.provider.MediaStore
import androidx.lifecycle.ViewModelStore
import androidx.paging.PagingSource
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.core.common.Clock
import com.example.shareflow.core.permissions.PermissionManager
import com.example.shareflow.core.security.Sha256ChecksumVerifier
import com.example.shareflow.data.files.MediaStoreScanner
import com.example.shareflow.data.files.SharedStorageScanner
import com.example.shareflow.data.local.database.ShareFlowDatabase
import com.example.shareflow.data.local.database.entity.IndexedFileEntity
import com.example.shareflow.data.local.database.entity.StorageIndexMetadataEntity
import com.example.shareflow.data.repository.AndroidFileManagerRepository
import com.example.shareflow.domain.model.AllFilesAccessStatus
import com.example.shareflow.domain.model.FileSortField
import com.example.shareflow.domain.model.FileSortSpec
import com.example.shareflow.domain.model.SharedStorageScanPhase
import com.example.shareflow.domain.model.SortDirection
import com.example.shareflow.domain.model.StorageSummary
import com.example.shareflow.domain.repository.StorageAnalyzerRepository
import com.example.shareflow.network.LocalSessionController
import com.example.shareflow.testutil.TestDispatcherProvider
import com.example.shareflow.ui.files.FileManagerViewModel
import java.io.File
import java.util.UUID
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PersistentStorageIndexingTest {

    private lateinit var context: Context
    private lateinit var db: ShareFlowDatabase
    private lateinit var testBase: File
    private lateinit var primaryRoot: File
    private lateinit var sdRoot: File
    private lateinit var receiveRoot: File
    private var allFilesGranted: Boolean = true
    private var clockMs: Long = 1_790_000_000_000L

    private val testClock = object : Clock {
        override fun nowEpochMillis(): Long = clockMs
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val directExecutor = Executor { runnable -> runnable.run() }
        db = Room.inMemoryDatabaseBuilder(context, ShareFlowDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(directExecutor)
            .setTransactionExecutor(directExecutor)
            .build()
        testBase = File(context.cacheDir, "persistent_idx_test_${UUID.randomUUID()}").apply { mkdirs() }
        primaryRoot = File(testBase, "primary").apply { mkdirs() }
        sdRoot = File(testBase, "sd_1234").apply { mkdirs() }
        receiveRoot = File(testBase, "received").apply { mkdirs() }
        allFilesGranted = true
        clockMs = 1_790_000_000_000L
    }

    @After
    fun tearDown() {
        db.close()
        testBase.deleteRecursively()
    }

    private fun permissionManager() = PermissionManager(
        context = context,
        sdkInt = Build.VERSION_CODES.R,
        permissionChecker = { false },
        canInstallPackagesChecker = { true },
        externalStorageManagerChecker = { allFilesGranted }
    )

    private fun newScanner(
        rootsProvider: () -> List<File> = { listOf(primaryRoot) },
        volumeIdProvider: ((File) -> String)? = { root ->
            when (root.canonicalFile) {
                sdRoot.canonicalFile -> "sd-1234"
                else -> IndexedFileEntity.DEFAULT_VOLUME_ID
            }
        },
        generationProvider: ((String) -> Long)? = { 10L }
    ) = SharedStorageScanner(
        context = context,
        permissionManager = permissionManager(),
        indexedFileDao = db.indexedFileDao(),
        dispatchers = TestDispatcherProvider(Dispatchers.Unconfined),
        clock = testClock,
        storageRootsProvider = rootsProvider,
        metadataDao = db.storageIndexMetadataDao(),
        volumeIdProvider = volumeIdProvider,
        generationProvider = generationProvider
    )

    private fun newRepository(
        rootsProvider: () -> List<File> = { listOf(primaryRoot) }
    ) = AndroidFileManagerRepository(
        context = context,
        checksumVerifier = Sha256ChecksumVerifier(),
        dispatchers = TestDispatcherProvider(Dispatchers.Unconfined),
        receiveRootProvider = { receiveRoot },
        indexedFileDao = db.indexedFileDao(),
        permissionManager = permissionManager(),
        clock = testClock,
        sharedRootsProvider = rootsProvider,
        storageIndexMetadataDao = db.storageIndexMetadataDao()
    )

    private fun writeFile(root: File, relativePath: String, content: String = "hello"): File {
        val file = File(root, relativePath)
        file.parentFile?.mkdirs()
        file.writeText(content)
        return file
    }

    private fun fakeStorageAnalyzer() = object : StorageAnalyzerRepository {
        private val summary = StorageSummary(
            totalBytes = 100_000_000L,
            usedBytes = 25_000_000L,
            availableBytes = 75_000_000L,
            breakdown = emptyList()
        )
        override fun observeStorageSummary(): Flow<AppResult<StorageSummary>> = flowOf(AppResult.Success(summary))
        override suspend fun refreshStorageSummary(): AppResult<StorageSummary> = AppResult.Success(summary)
    }

    @Test
    fun `initial scan persists metadata checkpoint and completed flag`() = runBlocking {
        writeFile(primaryRoot, "DCIM/photo_1.jpg", "img-1")
        writeFile(primaryRoot, "Documents/report.pdf", "pdf-1")
        writeFile(primaryRoot, "Download/setup.apk", "apk-1")

        val scanner = newScanner()
        assertFalse(scanner.hasCompletedInitialScan())

        val result = scanner.sync(forceFullRescan = false)
        assertTrue(result is AppResult.Success)
        val state = (result as AppResult.Success).data
        assertEquals(SharedStorageScanPhase.READY, state.phase)
        assertTrue(state.isInitialScanCompleted)
        assertEquals(3, state.indexedCount)

        val meta = db.storageIndexMetadataDao().getByVolumeId(IndexedFileEntity.DEFAULT_VOLUME_ID)
        assertNotNull(meta)
        assertTrue(meta!!.initialScanCompleted)
        assertEquals(StorageIndexMetadataEntity.STATE_READY, meta.scanState)
        assertEquals(3, meta.indexedCount)
        assertEquals(10L, meta.lastGeneration)
        assertNotNull(meta.lastCompletedEpochMillis)
    }

    @Test
    fun `restart hydrates READY state immediately and skips redundant full scan`() = runBlocking {
        writeFile(primaryRoot, "DCIM/a.jpg", "aaa")
        writeFile(primaryRoot, "Documents/b.txt", "bbb")

        val firstLaunchScanner = newScanner()
        val firstSync = firstLaunchScanner.sync()
        assertTrue(firstSync is AppResult.Success)
        val firstIndexedAt = clockMs

        // Simulate app restart with brand-new scanner & repository over the same Room DB
        clockMs += 60_000L
        val restartedScanner = newScanner()
        val hydrated = restartedScanner.hydrateFromDatabase()
        assertEquals(SharedStorageScanPhase.READY, hydrated.phase)
        assertTrue(hydrated.isInitialScanCompleted)
        assertEquals(2, hydrated.indexedCount)
        assertEquals(firstIndexedAt, hydrated.lastCompletedAtEpochMillis)

        // Calling recheckPermissionAndSync(skipIfCompletedRecently = true) skips completely
        val skippedChanged = restartedScanner.recheckPermissionAndSync(
            forceRescan = false,
            skipIfCompletedRecently = true
        )
        assertFalse(skippedChanged)

        // Running background incremental check rewrites 0 unchanged rows
        val repo = newRepository()
        val snapshot = repo.loadPersistedIndexSnapshot()
        assertEquals(2, snapshot.size)
        val rowsAfterRestart = db.indexedFileDao().getAllAccessibleFiles()
        assertTrue(rowsAfterRestart.all { it.indexedAtEpochMillis == firstIndexedAt })
    }

    @Test
    fun `FileManagerViewModel displays cached Room rows immediately without loading spinner`() = runTest {
        writeFile(primaryRoot, "DCIM/cached_photo.jpg", "photo-bytes")
        writeFile(primaryRoot, "Documents/cached_doc.pdf", "pdf-bytes")

        val firstRepo = newRepository()
        assertTrue(firstRepo.syncSharedStorage() is AppResult.Success)

        val testDispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(testDispatcher)
        val viewModelStore = ViewModelStore()
        try {
            val restartedRepo = newRepository()
            val vm = FileManagerViewModel(
                fileManagerRepository = restartedRepo,
                storageAnalyzerRepository = fakeStorageAnalyzer(),
                sessionController = LocalSessionController(context, TestDispatcherProvider(testDispatcher)),
                defaultDispatcher = testDispatcher
            )
            viewModelStore.put("file_manager_vm", vm)
            advanceUntilIdle()
            shadowOf(Looper.getMainLooper()).idle()

            assertFalse(vm.uiState.value.isLoading)
            assertTrue(vm.uiState.value.sharedStorageState.isInitialScanCompleted)
            assertEquals(2, vm.uiState.value.visibleEntriesCount)
        } finally {
            viewModelStore.clear()
            shadowOf(Looper.getMainLooper()).idle()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `incremental scan handles add modify and delete without rewriting unchanged rows`() = runBlocking {
        val unchanged = writeFile(primaryRoot, "Documents/unchanged.txt", "stable")
        val modified = writeFile(primaryRoot, "Documents/modified.txt", "v1")
        val deleted = writeFile(primaryRoot, "Documents/deleted.txt", "gone")

        val scanner = newScanner()
        assertTrue(scanner.sync() is AppResult.Success)
        val initialTs = clockMs

        // Advance clock and mutate storage: add 1, modify 1, delete 1
        clockMs += 30_000L
        val added = writeFile(primaryRoot, "Documents/added.txt", "new-file")
        modified.writeText("version-two-longer-payload")
        modified.setLastModified(clockMs)
        assertTrue(deleted.delete())

        val second = scanner.sync()
        assertTrue(second is AppResult.Success)
        val state = (second as AppResult.Success).data
        assertEquals(2, state.updatedFilesThisPass) // added + modified only
        assertEquals(1, state.removedFilesThisPass)
        assertEquals(3, state.indexedCount)

        val rowsByPath = db.indexedFileDao().getAllAccessibleFiles().associateBy { it.canonicalPath }
        assertEquals(initialTs, rowsByPath[unchanged.canonicalPath]?.indexedAtEpochMillis)
        assertEquals(clockMs, rowsByPath[modified.canonicalPath]?.indexedAtEpochMillis)
        assertEquals(clockMs, rowsByPath[added.canonicalPath]?.indexedAtEpochMillis)
        assertFalse(rowsByPath.containsKey(deleted.canonicalPath))
    }

    @Test
    fun `interrupted scan preserves partial rows and resumes cleanly`() = runBlocking {
        val existing = writeFile(primaryRoot, "Documents/already_saved.txt", "saved")
        val pending = writeFile(primaryRoot, "Documents/pending_after_resume.txt", "later")

        // Simulate a crashed mid-scan checkpoint with partial row in Room
        db.indexedFileDao().upsertAll(
            listOf(
                IndexedFileEntity(
                    canonicalPath = existing.canonicalPath,
                    uriString = Uri.fromFile(existing).toString(),
                    displayName = existing.name,
                    mimeType = "text/plain",
                    sizeBytes = existing.length(),
                    lastModifiedEpochMillis = existing.lastModified(),
                    category = "DOCUMENTS",
                    isDirectory = false,
                    parentPath = existing.parentFile!!.path,
                    rootPath = primaryRoot.canonicalPath,
                    isDownload = false,
                    canRead = true,
                    canWrite = true,
                    indexedAtEpochMillis = clockMs,
                    volumeId = IndexedFileEntity.DEFAULT_VOLUME_ID,
                    sourceType = StorageIndexMetadataEntity.SOURCE_SHARED_STORAGE
                )
            )
        )
        db.storageIndexMetadataDao().upsert(
            StorageIndexMetadataEntity(
                volumeId = IndexedFileEntity.DEFAULT_VOLUME_ID,
                sourceType = StorageIndexMetadataEntity.SOURCE_SHARED_STORAGE,
                rootPath = primaryRoot.canonicalPath,
                initialScanCompleted = false,
                scanState = StorageIndexMetadataEntity.STATE_INTERRUPTED,
                lastGeneration = 5L,
                lastCheckpointPath = existing.parentFile!!.path,
                lastSyncEpochMillis = clockMs,
                lastCompletedEpochMillis = null,
                indexedCount = 1,
                lastError = "Interrupted"
            )
        )

        val scanner = newScanner()
        assertFalse(scanner.hasCompletedInitialScan())
        val resumed = scanner.sync()
        assertTrue(resumed is AppResult.Success)
        val state = (resumed as AppResult.Success).data
        assertTrue(state.isInitialScanCompleted)
        assertEquals(2, state.indexedCount)
        assertEquals(1, state.updatedFilesThisPass) // Only pending file needed upserting
        assertTrue(db.indexedFileDao().getAllAccessibleFiles().any { it.canonicalPath == pending.canonicalPath })
        assertEquals(
            StorageIndexMetadataEntity.STATE_READY,
            db.storageIndexMetadataDao().getByVolumeId(IndexedFileEntity.DEFAULT_VOLUME_ID)?.scanState
        )
    }

    @Test
    fun `concurrent sync calls and duplicate roots never create duplicate index entries`() = runBlocking {
        writeFile(primaryRoot, "DCIM/dup_check.jpg", "xyz")
        val scanner = newScanner(rootsProvider = { listOf(primaryRoot, primaryRoot.canonicalFile) })

        val outcomes = coroutineScope {
            (1..4).map { async { scanner.sync() } }.awaitAll()
        }
        assertTrue(outcomes.all { it is AppResult.Success })
        assertEquals(1, db.indexedFileDao().countBySourceType(StorageIndexMetadataEntity.SOURCE_SHARED_STORAGE))
    }

    @Test
    fun `multi-volume indexing preserves unmounted removable storage entries`() = runBlocking {
        writeFile(primaryRoot, "Documents/internal.txt", "internal")
        val sdFile = writeFile(sdRoot, "Movies/sd_clip.mp4", "video-bytes")

        var mountSd = true
        val scanner = newScanner(
            rootsProvider = { if (mountSd) listOf(primaryRoot, sdRoot) else listOf(primaryRoot) }
        )

        val bothMounted = scanner.sync()
        assertTrue(bothMounted is AppResult.Success)
        assertEquals(2, db.indexedFileDao().countBySourceType(StorageIndexMetadataEntity.SOURCE_SHARED_STORAGE))
        assertEquals(1, db.indexedFileDao().countByVolume("primary", StorageIndexMetadataEntity.SOURCE_SHARED_STORAGE))
        assertEquals(1, db.indexedFileDao().countByVolume("sd-1234", StorageIndexMetadataEntity.SOURCE_SHARED_STORAGE))

        // Unmount SD card and resync primary only -> sd-1234 entries & checkpoint MUST stay intact
        mountSd = false
        val primaryOnly = scanner.sync()
        assertTrue(primaryOnly is AppResult.Success)
        assertEquals(1, db.indexedFileDao().countByVolume("primary", StorageIndexMetadataEntity.SOURCE_SHARED_STORAGE))
        assertEquals(1, db.indexedFileDao().countByVolume("sd-1234", StorageIndexMetadataEntity.SOURCE_SHARED_STORAGE))
        assertTrue(db.indexedFileDao().getAllAccessibleFiles().any { it.canonicalPath == sdFile.canonicalPath })
        assertNotNull(db.storageIndexMetadataDao().getByVolumeId("sd-1234"))
    }

    @Test
    fun `permission revocation clears only SHARED_STORAGE and preserves MEDIA_STORE rows`() = runBlocking {
        writeFile(primaryRoot, "Documents/private.txt", "secret")
        // Seed a MediaStore-sourced row
        db.indexedFileDao().upsertAll(
            listOf(
                IndexedFileEntity(
                    canonicalPath = "content://media/external_primary/images/media/42",
                    uriString = "content://media/external_primary/images/media/42",
                    displayName = "ms_photo.jpg",
                    mimeType = "image/jpeg",
                    sizeBytes = 1024L,
                    lastModifiedEpochMillis = clockMs,
                    category = "IMAGES",
                    isDirectory = false,
                    parentPath = "content://media/external_primary/images/media",
                    rootPath = "content://media/external_primary/images/media",
                    isDownload = false,
                    canRead = true,
                    canWrite = false,
                    indexedAtEpochMillis = clockMs,
                    volumeId = "mediastore:external_primary",
                    sourceType = StorageIndexMetadataEntity.SOURCE_MEDIA_STORE
                )
            )
        )

        val scanner = newScanner()
        assertTrue(scanner.sync() is AppResult.Success)
        assertEquals(1, db.indexedFileDao().countBySourceType(StorageIndexMetadataEntity.SOURCE_SHARED_STORAGE))
        assertEquals(1, db.indexedFileDao().countBySourceType(StorageIndexMetadataEntity.SOURCE_MEDIA_STORE))

        // Revoke All Files Access -> clears SHARED_STORAGE only
        allFilesGranted = false
        val changed = scanner.recheckPermissionAndSync()
        assertTrue(changed)
        assertEquals(AllFilesAccessStatus.REVOKED, scanner.state.value.permissionStatus)
        assertEquals(0, db.indexedFileDao().countBySourceType(StorageIndexMetadataEntity.SOURCE_SHARED_STORAGE))
        assertEquals(1, db.indexedFileDao().countBySourceType(StorageIndexMetadataEntity.SOURCE_MEDIA_STORE))

        // Restore permission -> re-indexes cleanly
        allFilesGranted = true
        val restored = scanner.recheckPermissionAndSync()
        assertTrue(restored)
        assertEquals(AllFilesAccessStatus.GRANTED, scanner.state.value.permissionStatus)
        assertEquals(1, db.indexedFileDao().countBySourceType(StorageIndexMetadataEntity.SOURCE_SHARED_STORAGE))
    }

    @Test
    fun `MediaStoreScanner generation tracking skips unchanged delta-queries bumps handles rollback and protects partial failures`() = runBlocking {
        val provider = FakeMediaContentProvider()
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media", provider)

        var currentGen = 10L
        val msScanner = MediaStoreScanner(
            contentResolver = context.contentResolver,
            generationProvider = { currentGen },
            volumeNamesProvider = { setOf(MediaStore.VOLUME_EXTERNAL_PRIMARY) },
            sdkIntProvider = { Build.VERSION_CODES.R }
        )

        provider.images = mutableListOf(
            FakeRow(1L, "one.jpg", "image/jpeg", 100L, 1000L, 1000L, 5L),
            FakeRow(2L, "two.jpg", "image/jpeg", 200L, 1001L, 1001L, 10L)
        )
        provider.downloads = mutableListOf(
            FakeRow(10L, "doc.pdf", "application/pdf", 500L, 1002L, 1002L, 8L)
        )

        // 1. Initial sync indexes all 3 items at generation 10
        val init = msScanner.syncIncrementalToDatabase(
            context = context,
            indexedFileDao = db.indexedFileDao(),
            metadataDao = db.storageIndexMetadataDao(),
            ioDispatcher = Dispatchers.Unconfined,
            clock = testClock
        )
        assertEquals(3, init.addedOrUpdatedCount)
        assertEquals(3, init.totalIndexedCount)
        assertTrue(init.usedGenerationTracking)

        // 2. Unchanged generation -> skipped with ZERO row queries
        provider.queryCount.set(0)
        val skipped = msScanner.syncIncrementalToDatabase(
            context = context,
            indexedFileDao = db.indexedFileDao(),
            metadataDao = db.storageIndexMetadataDao(),
            ioDispatcher = Dispatchers.Unconfined,
            clock = testClock
        )
        assertEquals(1, skipped.skippedUnchangedVolumes)
        assertEquals(0, skipped.changedCount)
        assertEquals(0, provider.queryCount.get())

        // 3. Bumped generation: add id=3 (gen=12), delete id=1 -> delta reads only id=3 + removes id=1
        currentGen = 12L
        provider.images.removeAll { it.id == 1L }
        provider.images.add(FakeRow(3L, "three.jpg", "image/jpeg", 300L, 1003L, 1003L, 12L))
        val delta = msScanner.syncIncrementalToDatabase(
            context = context,
            indexedFileDao = db.indexedFileDao(),
            metadataDao = db.storageIndexMetadataDao(),
            ioDispatcher = Dispatchers.Unconfined,
            clock = testClock
        )
        assertEquals(1, delta.addedOrUpdatedCount)
        assertEquals(1, delta.removedCount)
        assertEquals(3, delta.totalIndexedCount)

        // 4. Partial collection failure (Downloads throws) MUST preserve doc.pdf and NOT advance lastGeneration
        currentGen = 15L
        provider.failDownloads = true
        val partialFail = msScanner.syncIncrementalToDatabase(
            context = context,
            indexedFileDao = db.indexedFileDao(),
            metadataDao = db.storageIndexMetadataDao(),
            ioDispatcher = Dispatchers.Unconfined,
            clock = testClock
        )
        assertEquals(3, partialFail.totalIndexedCount)
        assertEquals(0, partialFail.removedCount)
        val metaAfterPartialFail = db.storageIndexMetadataDao().getByVolumeId("mediastore:${MediaStore.VOLUME_EXTERNAL_PRIMARY}")
        assertEquals(12L, metaAfterPartialFail?.lastGeneration)
        assertEquals(StorageIndexMetadataEntity.STATE_FAILED, metaAfterPartialFail?.scanState)
        provider.failDownloads = false

        // 5. Generation rollback (< lastGeneration) safely re-indexes
        currentGen = 2L
        val rollback = msScanner.syncIncrementalToDatabase(
            context = context,
            indexedFileDao = db.indexedFileDao(),
            metadataDao = db.storageIndexMetadataDao(),
            ioDispatcher = Dispatchers.Unconfined,
            clock = testClock
        )
        assertEquals(3, rollback.totalIndexedCount)
        assertEquals(
            2L,
            db.storageIndexMetadataDao().getByVolumeId("mediastore:${MediaStore.VOLUME_EXTERNAL_PRIMARY}")?.lastGeneration
        )
    }

    @Test
    fun `MediaStoreScanner API 24 fallback diffs by DATE_MODIFIED and SIZE without generation column`() = runBlocking {
        val provider = FakeMediaContentProvider()
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media", provider)
        provider.images = mutableListOf(
            FakeRow(100L, "legacy_a.jpg", "image/jpeg", 100L, 1000L, 1000L, 0L),
            FakeRow(101L, "legacy_b.jpg", "image/jpeg", 200L, 1000L, 1000L, 0L)
        )

        val legacyScanner = MediaStoreScanner(
            contentResolver = context.contentResolver,
            generationProvider = null,
            volumeNamesProvider = { setOf(MediaStore.VOLUME_EXTERNAL_PRIMARY) },
            sdkIntProvider = { Build.VERSION_CODES.P }
        )

        val pass1 = legacyScanner.syncIncrementalToDatabase(
            context = context,
            indexedFileDao = db.indexedFileDao(),
            metadataDao = db.storageIndexMetadataDao(),
            ioDispatcher = Dispatchers.Unconfined,
            clock = testClock
        )
        assertFalse(pass1.usedGenerationTracking)
        assertEquals(2, pass1.addedOrUpdatedCount)

        // Modify legacy_b, delete legacy_a, leave unchanged? Here add legacy_c and keep legacy_b modified
        provider.images = mutableListOf(
            FakeRow(101L, "legacy_b.jpg", "image/jpeg", 250L, 1000L, 2000L, 0L),
            FakeRow(102L, "legacy_c.jpg", "image/jpeg", 300L, 1000L, 2000L, 0L)
        )
        val pass2 = legacyScanner.syncIncrementalToDatabase(
            context = context,
            indexedFileDao = db.indexedFileDao(),
            metadataDao = db.storageIndexMetadataDao(),
            ioDispatcher = Dispatchers.Unconfined,
            clock = testClock
        )
        assertEquals(2, pass2.addedOrUpdatedCount)
        assertEquals(1, pass2.removedCount)
        assertEquals(2, pass2.totalIndexedCount)
    }

    @Test
    fun `large collection indexes progressively and paginates with bounded SQL pages`() = runBlocking {
        val totalFiles = 650
        for (i in 0 until totalFiles) {
            writeFile(primaryRoot, "Bulk/file_${i.toString().padStart(4, '0')}.txt", "payload-$i")
        }

        val scanner = newScanner()
        val initialStart = System.nanoTime()
        val firstRun = scanner.sync()
        val initialMs = (System.nanoTime() - initialStart) / 1_000_000.0
        assertTrue(firstRun is AppResult.Success)
        assertEquals(totalFiles, (firstRun as AppResult.Success).data.indexedCount)

        val restartStart = System.nanoTime()
        val restarted = newScanner()
        val hydrated = restarted.hydrateFromDatabase()
        val restartHydrateMs = (System.nanoTime() - restartStart) / 1_000_000.0
        assertEquals(totalFiles, hydrated.indexedCount)
        assertTrue(hydrated.isInitialScanCompleted)

        val incStart = System.nanoTime()
        val secondRun = restarted.sync()
        val incrementalMs = (System.nanoTime() - incStart) / 1_000_000.0
        check(secondRun is AppResult.Success) { "Expected AppResult.Success but got $secondRun" }
        assertEquals(0, secondRun.data.updatedFilesThisPass)
        assertEquals(0, secondRun.data.removedFilesThisPass)

        println("BENCHMARK_INDEXING files=$totalFiles initialMs=%.2f restartHydrateMs=%.2f unchangedIncrementalMs=%.2f".format(initialMs, restartHydrateMs, incrementalMs))

        val repo = newRepository()
        val paging = repo.createIndexedPagingSource(
            category = null,
            searchQuery = "",
            sortSpec = FileSortSpec(FileSortField.NAME, SortDirection.ASCENDING)
        )!!
        val page = paging.load(
            PagingSource.LoadParams.Refresh(key = 0, loadSize = 50, placeholdersEnabled = false)
        ) as PagingSource.LoadResult.Page
        assertEquals(50, page.data.size)
        assertEquals(50, page.nextKey)
    }

    @Test
    fun `MIGRATION_7_8 preserves existing indexed_files rows with defaults and creates metadata table`() = runBlocking {
        val dbName = "migration_7_8_${UUID.randomUUID()}.db"
        val v7Config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(7) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `indexed_files` (
                            `canonical_path` TEXT NOT NULL,
                            `uri_string` TEXT NOT NULL,
                            `display_name` TEXT NOT NULL,
                            `mime_type` TEXT NOT NULL,
                            `size_bytes` INTEGER NOT NULL,
                            `last_modified_epoch_millis` INTEGER NOT NULL,
                            `category` TEXT NOT NULL,
                            `is_directory` INTEGER NOT NULL,
                            `parent_path` TEXT NOT NULL,
                            `root_path` TEXT NOT NULL,
                            `is_download` INTEGER NOT NULL,
                            `can_read` INTEGER NOT NULL,
                            `can_write` INTEGER NOT NULL,
                            `indexed_at_epoch_millis` INTEGER NOT NULL,
                            PRIMARY KEY(`canonical_path`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO `indexed_files` VALUES (
                            '/storage/emulated/0/DCIM/old.jpg',
                            'file:///storage/emulated/0/DCIM/old.jpg',
                            'old.jpg', 'image/jpeg', 2048, 1770000000000,
                            'IMAGES', 0, '/storage/emulated/0/DCIM', '/storage/emulated/0',
                            0, 1, 1, 1770000000000
                        )
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(v7Config)
        helper.writableDatabase.close()
        helper.close()

        // Execute MIGRATION_7_8 directly over the v7 schema and verify rows + defaults + metadata table
        val migrateConfig = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(8) {
                override fun onCreate(db: SupportSQLiteDatabase) = Unit
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                    ShareFlowDatabase.MIGRATION_7_8.migrate(db)
                }
            })
            .build()
        val migratedHelper = FrameworkSQLiteOpenHelperFactory().create(migrateConfig)
        try {
            val sqlDb = migratedHelper.writableDatabase
            sqlDb.query("SELECT volume_id, source_type, date_added_epoch_millis, mediastore_generation FROM indexed_files WHERE display_name = 'old.jpg'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("primary", cursor.getString(0))
                assertEquals("SHARED_STORAGE", cursor.getString(1))
                assertEquals(0L, cursor.getLong(2))
                assertEquals(0L, cursor.getLong(3))
            }
            sqlDb.query("SELECT COUNT(*) FROM storage_index_metadata").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
        } finally {
            migratedHelper.close()
            context.deleteDatabase(dbName)
        }
    }

    data class FakeRow(
        val id: Long,
        val name: String,
        val mime: String,
        val size: Long,
        val dateAddedSec: Long,
        val dateModifiedSec: Long,
        val generation: Long
    )

    class FakeMediaContentProvider : ContentProvider() {
        var images: MutableList<FakeRow> = mutableListOf()
        var videos: MutableList<FakeRow> = mutableListOf()
        var audio: MutableList<FakeRow> = mutableListOf()
        var downloads: MutableList<FakeRow> = mutableListOf()
        var failDownloads: Boolean = false
        val queryCount = AtomicInteger(0)

        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor {
            queryCount.incrementAndGet()
            val path = uri.toString()
            val rows = when {
                path.contains("/downloads") -> {
                    if (failDownloads) throw RuntimeException("Downloads provider temporarily unavailable")
                    downloads
                }
                path.contains("/images/") -> images
                path.contains("/video/") -> videos
                path.contains("/audio/") -> audio
                else -> emptyList()
            }
            val minGen = if (selection?.contains("generation_modified") == true) {
                selectionArgs?.firstOrNull()?.toLongOrNull()
            } else {
                null
            }
            val cols = projection ?: arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.MIME_TYPE,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_ADDED,
                MediaStore.MediaColumns.DATE_MODIFIED,
                MediaStore.MediaColumns.GENERATION_MODIFIED
            )
            val cursor = MatrixCursor(cols)
            for (row in rows) {
                if (minGen != null && row.generation <= minGen) continue
                val values = Array<Any?>(cols.size) { idx ->
                    when (cols[idx]) {
                        MediaStore.MediaColumns._ID -> row.id
                        MediaStore.MediaColumns.DISPLAY_NAME -> row.name
                        MediaStore.MediaColumns.MIME_TYPE -> row.mime
                        MediaStore.MediaColumns.SIZE -> row.size
                        MediaStore.MediaColumns.DATE_ADDED -> row.dateAddedSec
                        MediaStore.MediaColumns.DATE_MODIFIED -> row.dateModifiedSec
                        MediaStore.MediaColumns.GENERATION_MODIFIED -> row.generation
                        else -> null
                    }
                }
                cursor.addRow(values)
            }
            return cursor
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }
}
