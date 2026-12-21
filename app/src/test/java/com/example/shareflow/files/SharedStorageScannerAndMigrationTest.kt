package com.example.shareflow.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.paging.PagingSource
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.core.common.Clock
import com.example.shareflow.core.designsystem.theme.ShareFlowTheme
import com.example.shareflow.core.di.DefaultAppContainer
import com.example.shareflow.core.di.LocalAppContainer
import com.example.shareflow.core.permissions.PermissionManager
import com.example.shareflow.core.permissions.ShareFlowPermissionFeature
import com.example.shareflow.core.security.Sha256ChecksumVerifier
import com.example.shareflow.data.files.SharedStorageScanner
import com.example.shareflow.data.local.database.ShareFlowDatabase
import com.example.shareflow.data.repository.AndroidFileManagerRepository
import com.example.shareflow.data.repository.TransferHistoryRepositoryImpl
import com.example.shareflow.domain.model.AllFilesAccessStatus
import com.example.shareflow.domain.model.FileCategory
import com.example.shareflow.domain.model.FileSortField
import com.example.shareflow.domain.model.FileSortSpec
import com.example.shareflow.domain.model.LocalFileEntry
import com.example.shareflow.domain.model.SharedStorageScanPhase
import com.example.shareflow.domain.model.SortDirection
import com.example.shareflow.domain.model.StorageSummary
import com.example.shareflow.domain.repository.StorageAnalyzerRepository
import com.example.shareflow.network.LocalSessionController
import com.example.shareflow.testutil.TestDispatcherProvider
import com.example.shareflow.ui.files.FileManagerHost
import com.example.shareflow.ui.files.FileManagerViewModel
import java.io.File
import java.nio.file.Files
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SharedStorageScannerAndMigrationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: ShareFlowDatabase
    private lateinit var storageRoot: File
    private lateinit var receiveRoot: File
    private var allFilesGranted: Boolean = true
    private var clockMs: Long = 1_780_000_000_000L

    private val testClock = object : Clock {
        override fun nowEpochMillis(): Long = clockMs
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ShareFlowDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val testBase = File(context.cacheDir, "shared_storage_test_${UUID.randomUUID()}").apply { mkdirs() }
        storageRoot = File(testBase, "emulated_0").apply { mkdirs() }
        receiveRoot = File(testBase, "receive_root").apply { mkdirs() }
        allFilesGranted = true
        clockMs = 1_780_000_000_000L
    }

    @After
    fun tearDown() {
        db.close()
        storageRoot.parentFile?.deleteRecursively()
    }

    private fun newPermissionManager(sdkInt: Int = Build.VERSION_CODES.UPSIDE_DOWN_CAKE): PermissionManager =
        PermissionManager(
            context = context,
            sdkInt = sdkInt,
            permissionChecker = { false },
            canInstallPackagesChecker = { true },
            externalStorageManagerChecker = { allFilesGranted }
        )

    private fun newStorageRepo(): StorageAnalyzerRepository = object : StorageAnalyzerRepository {
        private val summary = StorageSummary(
            totalBytes = 64_000_000_000L,
            availableBytes = 32_000_000_000L,
            usedBytes = 32_000_000_000L,
            breakdown = emptyList()
        )
        override fun observeStorageSummary(): Flow<AppResult<StorageSummary>> = flowOf(AppResult.Success(summary))
        override suspend fun refreshStorageSummary(): AppResult<StorageSummary> = AppResult.Success(summary)
    }

    private fun seedRealisticSharedStorage() {
        File(storageRoot, "DCIM/Camera").apply { mkdirs() }
            .resolve("sunset.jpg").writeBytes(ByteArray(320) { 1 })
        File(storageRoot, "Movies").apply { mkdirs() }
            .resolve("trip.mp4").writeBytes(ByteArray(640) { 2 })
        File(storageRoot, "Music").apply { mkdirs() }
            .resolve("song.mp3").writeBytes(ByteArray(240) { 3 })
        File(storageRoot, "Documents").apply { mkdirs() }
            .resolve("100%_off_coupon.pdf").writeBytes(ByteArray(180) { 4 })
        File(storageRoot, "Documents").apply { mkdirs() }
            .resolve("1000off.pdf").writeBytes(ByteArray(150) { 4 })
        File(storageRoot, "Apps").apply { mkdirs() }
            .resolve("sample_build.apk").writeBytes(ByteArray(500) { 5 })
        File(storageRoot, "Archives").apply { mkdirs() }
            .resolve("backup.zip").writeBytes(ByteArray(420) { 6 })
        File(storageRoot, "Download").apply { mkdirs() }
            .resolve("manual_download.bin").writeBytes(ByteArray(110) { 7 })
        File(storageRoot, "ShareKaro/files").apply { mkdirs() }
            .resolve("shared_from_sharekaro.dat").writeBytes(ByteArray(260) { 8 })
        File(storageRoot, "Android/media/com.whatsapp/Media").apply { mkdirs() }
            .resolve("wa_photo.png").writeBytes(ByteArray(210) { 9 })

        // Protected / hidden directories & files that MUST be skipped
        File(storageRoot, "Android/data/com.secret/files").apply { mkdirs() }
            .resolve("private_token.txt").writeText("secret")
        File(storageRoot, "Android/obb/com.game").apply { mkdirs() }
            .resolve("main.obb").writeBytes(ByteArray(100))
        File(storageRoot, "Android/sandbox/app").apply { mkdirs() }
            .resolve("sandbox.txt").writeText("sandbox")
        File(storageRoot, ".android_secure").apply { mkdirs() }
            .resolve("asec.dat").writeBytes(ByteArray(50))
        File(storageRoot, "LOST.DIR").apply { mkdirs() }
            .resolve("lost_chunk").writeBytes(ByteArray(50))
        File(storageRoot, ".shareflow_staging").apply { mkdirs() }
            .resolve("part_1.tmp").writeBytes(ByteArray(50))
        File(storageRoot, ".Trash").apply { mkdirs() }
            .resolve("trashed.jpg").writeBytes(ByteArray(50))
        File(storageRoot, "Documents").resolve(".hidden_notes.txt").writeText("hidden")
    }

    @Test
    fun `migration v6 to v7 preserves existing data and creates indexed_files table and indexes`() = runBlocking {
        val dbName = "migration_v6_v7_test_${UUID.randomUUID()}.db"
        val v6Config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(6) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `transfer_history` (
                            `id` TEXT NOT NULL,
                            `session_id` TEXT NOT NULL,
                            `file_name` TEXT NOT NULL,
                            `mime_type` TEXT NOT NULL,
                            `file_type` TEXT NOT NULL,
                            `file_size_bytes` INTEGER NOT NULL,
                            `bytes_transferred` INTEGER NOT NULL,
                            `direction` TEXT NOT NULL,
                            `status` TEXT NOT NULL,
                            `peer_device_id` TEXT NOT NULL,
                            `peer_device_name` TEXT NOT NULL,
                            `local_uri` TEXT,
                            `sha256_checksum` TEXT,
                            `is_checksum_verified` INTEGER NOT NULL,
                            `started_at_epoch_millis` INTEGER NOT NULL,
                            `completed_at_epoch_millis` INTEGER,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfer_history_started_at_epoch_millis` ON `transfer_history` (`started_at_epoch_millis`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfer_history_session_id` ON `transfer_history` (`session_id`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfer_history_direction` ON `transfer_history` (`direction`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `trusted_devices` (
                            `device_id` TEXT NOT NULL,
                            `display_name` TEXT NOT NULL,
                            `device_type` TEXT NOT NULL,
                            `connection_type` TEXT NOT NULL,
                            `public_key_fingerprint` TEXT,
                            `last_seen_epoch_millis` INTEGER NOT NULL,
                            PRIMARY KEY(`device_id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_trusted_devices_last_seen_epoch_millis` ON `trusted_devices` (`last_seen_epoch_millis`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `vault_items` (
                            `id` TEXT NOT NULL,
                            `display_name` TEXT NOT NULL,
                            `encrypted_file_name` TEXT NOT NULL,
                            `original_mime_type` TEXT NOT NULL,
                            `original_size_bytes` INTEGER NOT NULL,
                            `sha256_checksum` TEXT NOT NULL,
                            `key_alias` TEXT NOT NULL,
                            `created_at_epoch_millis` INTEGER NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_vault_items_created_at_epoch_millis` ON `vault_items` (`created_at_epoch_millis`)")

                    ShareFlowDatabase.MIGRATION_1_2.migrate(db)
                    ShareFlowDatabase.MIGRATION_2_3.migrate(db)
                    ShareFlowDatabase.MIGRATION_3_4.migrate(db)
                    ShareFlowDatabase.MIGRATION_4_5.migrate(db)
                    ShareFlowDatabase.MIGRATION_5_6.migrate(db)

                    db.execSQL(
                        """
                        INSERT INTO `transfer_history` (
                            `id`, `session_id`, `file_name`, `mime_type`, `file_type`,
                            `file_size_bytes`, `bytes_transferred`, `direction`, `status`,
                            `peer_device_id`, `peer_device_name`, `local_uri`, `sha256_checksum`,
                            `is_checksum_verified`, `started_at_epoch_millis`, `completed_at_epoch_millis`,
                            `logical_transfer_type`, `logical_group_id`, `package_name`, `app_name`,
                            `version_name`, `version_code`, `component_count`, `completed_component_count`,
                            `icon_cache_path`, `average_speed_bytes_per_sec`
                        ) VALUES (
                            'v6-rec-1', 'v6-sess-1', 'sharekaro_pack.zip', 'application/zip', 'ARCHIVE',
                            8192, 8192, 'RECEIVED', 'COMPLETED_VERIFIED',
                            'peer-v6', 'Pixel 9 Pro', 'file:///storage/emulated/0/Download/sharekaro_pack.zip', '${"a".repeat(64)}',
                            1, 1770000000000, 1770000005000,
                            'SINGLE_FILE', NULL, NULL, NULL, NULL, NULL, 1, 1, NULL, 4096000
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO `trusted_devices` VALUES (
                            'peer-v6', 'Pixel 9 Pro', 'PHONE', 'WIFI_DIRECT', '${"b".repeat(64)}', 1770000005000
                        )
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(v6Config)
        helper.writableDatabase.close()
        helper.close()

        val migratedDb = Room.databaseBuilder(context, ShareFlowDatabase::class.java, dbName)
            .addMigrations(
                ShareFlowDatabase.MIGRATION_6_7,
                ShareFlowDatabase.MIGRATION_7_8
            )
            .allowMainThreadQueries()
            .build()

        try {
            val historyRepo = TransferHistoryRepositoryImpl(
                migratedDb.transferHistoryDao(),
                TestDispatcherProvider(Dispatchers.Unconfined)
            )
            val rows = historyRepo.observeAllRecords().first()
            assertEquals(1, rows.size)
            assertEquals("sharekaro_pack.zip", rows.single().fileName)

            val peer = migratedDb.trustedDeviceDao().findById("peer-v6")
            assertEquals("Pixel 9 Pro", peer?.displayName)

            val indexNames = buildSet {
                migratedDb.openHelper.readableDatabase.query("PRAGMA index_list(`indexed_files`)").use { cursor ->
                    while (cursor.moveToNext()) {
                        add(cursor.getString(1))
                    }
                }
            }
            assertTrue(indexNames.contains("index_indexed_files_category_last_modified"))
            assertTrue(indexNames.contains("index_indexed_files_is_download_last_modified"))
            assertTrue(indexNames.contains("index_indexed_files_parent_path_display_name"))
            assertTrue(indexNames.contains("index_indexed_files_display_name"))
            assertTrue(indexNames.contains("index_indexed_files_size_bytes"))
            assertTrue(indexNames.contains("index_indexed_files_last_modified_epoch_millis"))
            assertTrue(indexNames.contains("index_indexed_files_uri_string"))
            assertEquals(0, migratedDb.indexedFileDao().countAll())
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `PermissionManager evaluates All Files Access across API levels and builds proper Settings intents`() {
        allFilesGranted = false
        val api34Missing = newPermissionManager(sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        assertTrue(api34Missing.isAllFilesAccessSupported())
        assertFalse(api34Missing.isAllFilesAccessGranted())
        assertTrue(api34Missing.requiredRuntimePermissions(ShareFlowPermissionFeature.ALL_FILES_ACCESS).isEmpty())

        val missingStatus = api34Missing.evaluateFeature(ShareFlowPermissionFeature.ALL_FILES_ACCESS)
        assertTrue(missingStatus.requiresAllFilesAccessSetting)
        assertFalse(missingStatus.isReady)

        val appIntent = api34Missing.createManageAllFilesAccessIntent()
        assertEquals(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, appIntent.action)
        assertEquals(Uri.fromParts("package", context.packageName, null), appIntent.data)

        val fallbackIntent = api34Missing.createManageAllFilesAccessFallbackIntent()
        assertEquals(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION, fallbackIntent.action)

        allFilesGranted = true
        val grantedStatus = api34Missing.evaluateFeature(ShareFlowPermissionFeature.ALL_FILES_ACCESS)
        assertFalse(grantedStatus.requiresAllFilesAccessSetting)
        assertTrue(grantedStatus.isReady)

        // Android 10 (API 29) does not use MANAGE_EXTERNAL_STORAGE
        allFilesGranted = false
        val api29Manager = newPermissionManager(sdkInt = Build.VERSION_CODES.Q)
        assertFalse(api29Manager.isAllFilesAccessSupported())
        assertFalse(api29Manager.isAllFilesAccessGranted())
        val legacyStatus = api29Manager.evaluateFeature(ShareFlowPermissionFeature.ALL_FILES_ACCESS)
        assertFalse(legacyStatus.requiresAllFilesAccessSetting)
        assertTrue(legacyStatus.isReady)
        assertEquals(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).action, api29Manager.createManageAllFilesAccessIntent().action)
    }

    @Test
    fun `SharedStorageScanner indexes categories, skips protected dirs and symlink loops, diffs incrementally, and clears on revocation`() =
        runBlocking {
            seedRealisticSharedStorage()

            // Create a cyclic symlink inside shared storage if host FS supports symlinks
            val loopLink = File(storageRoot, "Documents/loop_to_root")
            runCatching {
                Files.createSymbolicLink(loopLink.toPath(), storageRoot.toPath())
            }

            val scanner = SharedStorageScanner(
                context = context,
                permissionManager = newPermissionManager(),
                indexedFileDao = db.indexedFileDao(),
                dispatchers = TestDispatcherProvider(Dispatchers.Unconfined),
                clock = testClock,
                storageRootsProvider = { listOf(storageRoot, storageRoot) } // deliberate duplicate root
            )

            // 1. Initial sync
            val firstSync = scanner.sync(forceFullRescan = false)
            assertTrue(firstSync is AppResult.Success)
            val firstState = (firstSync as AppResult.Success).data
            assertEquals(AllFilesAccessStatus.GRANTED, firstState.permissionStatus)
            assertEquals(SharedStorageScanPhase.READY, firstState.phase)
            assertEquals(10, firstState.indexedCount)
            assertEquals(10, firstState.updatedFilesThisPass)
            assertEquals(0, firstState.removedFilesThisPass)

            val indexedRows = db.indexedFileDao().getAllAccessibleFiles(100)
            val names = indexedRows.map { it.displayName }.toSet()
            assertTrue("sunset.jpg" in names)
            assertTrue("trip.mp4" in names)
            assertTrue("song.mp3" in names)
            assertTrue("100%_off_coupon.pdf" in names)
            assertTrue("sample_build.apk" in names)
            assertTrue("backup.zip" in names)
            assertTrue("manual_download.bin" in names)
            assertTrue("shared_from_sharekaro.dat" in names)
            assertTrue("wa_photo.png" in names)

            // Protected & hidden files must NEVER appear
            assertFalse("private_token.txt" in names)
            assertFalse("main.obb" in names)
            assertFalse("sandbox.txt" in names)
            assertFalse("asec.dat" in names)
            assertFalse("lost_chunk" in names)
            assertFalse("part_1.tmp" in names)
            assertFalse("trashed.jpg" in names)
            assertFalse(".hidden_notes.txt" in names)

            val downloadRow = indexedRows.first { it.displayName == "manual_download.bin" }
            assertTrue(downloadRow.isDownload)
            assertEquals(FileCategory.OTHER.name, downloadRow.category)
            assertEquals(
                listOf("manual_download.bin"),
                db.indexedFileDao().getDownloadFiles(100).map { it.displayName }
            )

            // 2. Unchanged second pass -> 0 updates, 0 deletes
            clockMs += 5_000L
            val unchangedSync = scanner.sync(forceFullRescan = false)
            assertTrue(unchangedSync is AppResult.Success)
            val unchangedState = (unchangedSync as AppResult.Success).data
            assertEquals(10, unchangedState.indexedCount)
            assertEquals(0, unchangedState.updatedFilesThisPass)
            assertEquals(0, unchangedState.removedFilesThisPass)

            // 3. Incremental changes: add 1, modify 1, delete 1
            clockMs += 5_000L
            File(storageRoot, "ShareKaro/new_item.pdf").apply { parentFile?.mkdirs() }
                .writeBytes(ByteArray(300))
            val modifiedApk = File(storageRoot, "Apps/sample_build.apk")
            modifiedApk.appendBytes(ByteArray(128))
            modifiedApk.setLastModified(clockMs)
            File(storageRoot, "Music/song.mp3").delete()

            val diffSync = scanner.sync(forceFullRescan = false)
            assertTrue(diffSync is AppResult.Success)
            val diffState = (diffSync as AppResult.Success).data
            assertEquals(10, diffState.indexedCount)
            assertEquals(2, diffState.updatedFilesThisPass)
            assertEquals(1, diffState.removedFilesThisPass)
            assertFalse(db.indexedFileDao().getAllAccessibleFiles(100).any { it.displayName == "song.mp3" })
            assertTrue(db.indexedFileDao().getAllAccessibleFiles(100).any { it.displayName == "new_item.pdf" })

            // 4. Permission revocation must clear broad index and enter REVOKED state cleanly
            allFilesGranted = false
            val revokedChanged = scanner.recheckPermissionAndSync()
            assertTrue(revokedChanged)
            assertEquals(AllFilesAccessStatus.REVOKED, scanner.state.value.permissionStatus)
            assertEquals(SharedStorageScanPhase.PERMISSION_REVOKED, scanner.state.value.phase)
            assertEquals(0, scanner.state.value.indexedCount)
            assertEquals(0, db.indexedFileDao().countAll())
        }

    @Test
    fun `AndroidFileManagerRepository supports SQL Paging, wildcard search escaping, SQL summaries, and safe file CRUD`() =
        runBlocking {
            seedRealisticSharedStorage()

            val repo = AndroidFileManagerRepository(
                context = context,
                checksumVerifier = Sha256ChecksumVerifier(),
                dispatchers = TestDispatcherProvider(Dispatchers.Unconfined),
                receiveRootProvider = { receiveRoot },
                indexedFileDao = db.indexedFileDao(),
                permissionManager = newPermissionManager(),
                clock = testClock,
                sharedRootsProvider = { listOf(storageRoot) }
            )

            assertTrue(repo.syncSharedStorage(forceFullRescan = false) is AppResult.Success)

            // SQL category summary
            val summary = repo.queryIndexedCategorySummary()
            assertNotNull(summary)
            assertEquals(2, summary!![FileCategory.IMAGES]?.itemCount) // sunset.jpg + wa_photo.png
            assertEquals(2, summary[FileCategory.DOCUMENTS]?.itemCount)
            assertEquals(1, summary[FileCategory.DOWNLOADS]?.itemCount)

            // SQL Paging with LIKE wildcard characters (% and _) must not act as wildcards
            val searchPaging = repo.createIndexedPagingSource(
                category = null,
                searchQuery = "100%_off",
                sortSpec = FileSortSpec(FileSortField.NAME, SortDirection.ASCENDING, foldersFirst = true)
            )
            assertNotNull(searchPaging)
            val searchLoad = searchPaging!!.load(PagingSource.LoadParams.Refresh(key = 0, loadSize = 20, placeholdersEnabled = false))
            assertTrue(searchLoad is PagingSource.LoadResult.Page)
            val searchItems = (searchLoad as PagingSource.LoadResult.Page).data
            assertEquals(listOf("100%_off_coupon.pdf"), searchItems.map { it.displayName })

            // Shared storage directory browsing & write operations
            val docsUri = Uri.fromFile(File(storageRoot, "Documents")).toString()
            val dirListing = repo.listDirectory(docsUri)
            assertTrue(dirListing is AppResult.Success)
            val createdFolder = repo.createFolder(docsUri, "Contracts")
            assertTrue(createdFolder is AppResult.Success)
            val renamed = repo.renameFile(
                Uri.fromFile(File(storageRoot, "Documents/1000off.pdf")).toString(),
                "discount_note.pdf"
            )
            assertTrue(renamed is AppResult.Success)
            val deleted = repo.deleteFiles(
                listOf((renamed as AppResult.Success).data.uriString)
            )
            assertTrue(deleted is AppResult.Success)
            assertEquals(1, (deleted as AppResult.Success).data.succeededCount)
            assertFalse(File(storageRoot, "Documents/discount_note.pdf").exists())

            // Protected Android/data access must stay denied even with MANAGE_EXTERNAL_STORAGE granted
            val protectedUri = Uri.fromFile(File(storageRoot, "Android/data/com.secret/files")).toString()
            val protectedList = repo.listDirectory(protectedUri)
            assertTrue(protectedList is AppResult.Failure)
        }

    @Test
    fun `DefaultAppContainer preserves lazy database init and Files UI reacts to resume grant and revocation`() =
        runTest {
            val testDispatcher = StandardTestDispatcher(testScheduler)
            Dispatchers.setMain(testDispatcher)
            try {
                // Verify cold-start lazy Room initialization
                val lazyContainer = DefaultAppContainer(context)
                assertFalse(
                    "DefaultAppContainer must keep Room uninitialized at cold start",
                    lazyContainer.isDatabaseInitialized
                )

                // Render FileManagerHost while permission starts MISSING, then grant & resume, then revoke & resume
                allFilesGranted = false
                seedRealisticSharedStorage()

                val repo = AndroidFileManagerRepository(
                    context = context,
                    checksumVerifier = Sha256ChecksumVerifier(),
                    dispatchers = TestDispatcherProvider(testDispatcher),
                    receiveRootProvider = { receiveRoot },
                    indexedFileDao = db.indexedFileDao(),
                    permissionManager = newPermissionManager(),
                    clock = testClock,
                    sharedRootsProvider = { listOf(storageRoot) }
                )
                val viewModel = FileManagerViewModel(
                    fileManagerRepository = repo,
                    storageAnalyzerRepository = newStorageRepo(),
                    sessionController = LocalSessionController(context, TestDispatcherProvider(testDispatcher)),
                    defaultDispatcher = testDispatcher
                )
                advanceUntilIdle()

                composeTestRule.setContent {
                    CompositionLocalProvider(LocalAppContainer provides lazyContainer) {
                        ShareFlowTheme {
                            FileManagerHost(
                                viewModel = viewModel,
                                fixedCategory = null,
                                onOpenCategoryRoute = {},
                                onNavigateBack = null,
                                onNavigateToSend = {},
                                onNavigateToStorageAnalyzer = {}
                            )
                        }
                    }
                }
                composeTestRule.waitForIdle()

                composeTestRule.onNodeWithTag("files_screen_list")
                    .performScrollToNode(hasTestTag("files_all_files_access_card"))
                composeTestRule.onNodeWithTag("files_all_files_access_card").assertIsDisplayed()
                composeTestRule.onNodeWithTag("files_screen_list")
                    .performScrollToNode(hasTestTag("files_all_files_grant_button"))
                composeTestRule.onNodeWithTag("files_all_files_grant_button").assertIsDisplayed()

                // Grant permission & simulate ON_RESUME
                allFilesGranted = true
                viewModel.onAppResumed()
                advanceUntilIdle()
                composeTestRule.waitForIdle()

                composeTestRule.onNodeWithTag("files_screen_list")
                    .performScrollToNode(hasTestTag("files_all_files_active_card"))
                composeTestRule.onNodeWithTag("files_all_files_active_card").assertIsDisplayed()
                composeTestRule.onNodeWithTag("files_screen_list")
                    .performScrollToNode(hasTestTag("files_browse_shared_storage_button"))
                composeTestRule.onNodeWithTag("files_browse_shared_storage_button").assertIsDisplayed()

                // Revoke permission & simulate ON_RESUME -> displays revoked card & SAF fallback CTA
                allFilesGranted = false
                viewModel.onAppResumed()
                advanceUntilIdle()
                composeTestRule.waitForIdle()
                composeTestRule.waitUntil(timeoutMillis = 5_000) {
                    testScheduler.advanceUntilIdle()
                    viewModel.uiState.value.sharedStorageState.permissionStatus == AllFilesAccessStatus.REVOKED &&
                        composeTestRule.onAllNodesWithTag("files_all_files_revoked_card", useUnmergedTree = true)
                            .fetchSemanticsNodes().isNotEmpty()
                }

                composeTestRule.onNodeWithTag("files_screen_list")
                    .performScrollToIndex(0)
                composeTestRule.onNodeWithTag("files_screen_list")
                    .performScrollToNode(hasTestTag("files_all_files_revoked_card"))
                composeTestRule.onNodeWithTag("files_all_files_revoked_card").assertIsDisplayed()
                composeTestRule.onNodeWithTag("files_screen_list")
                    .performScrollToNode(hasTestTag("files_persistent_access_button"))
                composeTestRule.onNodeWithTag("files_persistent_access_button").assertIsDisplayed()
                assertEquals(0, db.indexedFileDao().countAll())
                assertTrue(
                    composeTestRule.onAllNodesWithTag("files_all_files_active_card", useUnmergedTree = true)
                        .fetchSemanticsNodes().isEmpty()
                )
            } finally {
                Dispatchers.resetMain()
            }
        }
}
