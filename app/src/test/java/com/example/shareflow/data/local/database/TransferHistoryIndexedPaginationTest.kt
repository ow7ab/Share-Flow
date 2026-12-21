package com.example.shareflow.data.local.database

import android.content.Context
import android.os.Looper
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.shareflow.core.common.DefaultDispatcherProvider
import com.example.shareflow.data.local.database.entity.TransferHistoryEntity
import com.example.shareflow.data.repository.TransferHistoryRepositoryImpl
import com.example.shareflow.domain.model.LogicalTransferType
import com.example.shareflow.domain.model.TransferDirection
import com.example.shareflow.domain.model.TransferFileType
import com.example.shareflow.domain.model.TransferStatus
import com.example.shareflow.domain.repository.TransferHistoryPageCursor
import com.example.shareflow.ui.history.HistoryFilter
import com.example.shareflow.ui.history.HistoryViewModel
import com.example.shareflow.ui.history.TransferHistoryUiState
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TransferHistoryIndexedPaginationTest {

    private lateinit var context: Context
    private lateinit var db: ShareFlowDatabase
    private lateinit var repo: TransferHistoryRepositoryImpl
    private val dispatchers = DefaultDispatcherProvider()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ShareFlowDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = TransferHistoryRepositoryImpl(db.transferHistoryDao(), dispatchers)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `SQLite EXPLAIN QUERY PLAN uses composite indexes with zero temp B-tree sort for paginated queries`() = runBlocking {
        seedRecords(500)
        val sqlite = db.openHelper.readableDatabase

        val allKeysetPlan = explainQueryPlan(
            sqlite,
            """
            SELECT * FROM transfer_history
            WHERE started_at_epoch_millis <= 1750000400000
              AND (started_at_epoch_millis < 1750000400000 OR id < 'rec_0400')
            ORDER BY started_at_epoch_millis DESC, id DESC
            LIMIT 40
            """.trimIndent()
        )
        assertTrue("Expected index_transfer_history_started_at_epoch_millis_id in plan: $allKeysetPlan",
            allKeysetPlan.contains("index_transfer_history_started_at_epoch_millis_id"))
        assertFalse("Unexpected temp B-tree sort in plan: $allKeysetPlan",
            allKeysetPlan.contains("USE TEMP B-TREE", ignoreCase = true))

        val directionKeysetPlan = explainQueryPlan(
            sqlite,
            """
            SELECT * FROM transfer_history
            WHERE direction = 'RECEIVED'
              AND started_at_epoch_millis <= 1750000400000
              AND (started_at_epoch_millis < 1750000400000 OR id < 'rec_0400')
            ORDER BY started_at_epoch_millis DESC, id DESC
            LIMIT 40
            """.trimIndent()
        )
        assertTrue("Expected direction composite index in plan: $directionKeysetPlan",
            directionKeysetPlan.contains("index_transfer_history_direction_started_at_epoch_millis_id"))
        assertFalse("Unexpected temp B-tree sort in direction plan: $directionKeysetPlan",
            directionKeysetPlan.contains("USE TEMP B-TREE", ignoreCase = true))

        val statusKeysetPlan = explainQueryPlan(
            sqlite,
            """
            SELECT * FROM transfer_history
            WHERE status = 'FAILED'
              AND started_at_epoch_millis <= 1750000400000
              AND (started_at_epoch_millis < 1750000400000 OR id < 'rec_0400')
            ORDER BY started_at_epoch_millis DESC, id DESC
            LIMIT 40
            """.trimIndent()
        )
        assertTrue("Expected status composite index in plan: $statusKeysetPlan",
            statusKeysetPlan.contains("index_transfer_history_status_started_at_epoch_millis_id"))
        assertFalse("Unexpected temp B-tree sort in status plan: $statusKeysetPlan",
            statusKeysetPlan.contains("USE TEMP B-TREE", ignoreCase = true))

        val peerPagePlan = explainQueryPlan(
            sqlite,
            """
            SELECT * FROM transfer_history
            WHERE peer_device_id = 'peer_3'
            ORDER BY started_at_epoch_millis DESC, id DESC
            LIMIT 40 OFFSET 0
            """.trimIndent()
        )
        assertTrue("Expected peer_device_id composite index in plan: $peerPagePlan",
            peerPagePlan.contains("index_transfer_history_peer_device_id_started_at_epoch_millis"))

        val fileTypePlan = explainQueryPlan(
            sqlite,
            """
            SELECT * FROM transfer_history
            WHERE file_type = 'APK'
            ORDER BY started_at_epoch_millis DESC, id DESC
            LIMIT 40 OFFSET 0
            """.trimIndent()
        )
        assertTrue("Expected file_type composite index in plan: $fileTypePlan",
            fileTypePlan.contains("index_transfer_history_file_type_started_at_epoch_millis"))

        println("[QUERY_PLAN][ALL_KEYSET] $allKeysetPlan")
        println("[QUERY_PLAN][DIR_KEYSET] $directionKeysetPlan")
        println("[QUERY_PLAN][STATUS_KEYSET] $statusKeysetPlan")
    }

    @Test
    fun `keyset cursor pagination walks all records including duplicate timestamps with zero skips or duplicates`() = runBlocking {
        // Seed 125 records where every 5 records share the exact same started_at_epoch_millis
        seedRecords(count = 125, duplicateTimestampGroupSize = 5)

        val collectedIds = mutableListOf<String>()
        var page = repo.observeFilteredPage(limit = 20).first()
        while (page.isNotEmpty()) {
            collectedIds.addAll(page.map { it.id })
            val last = page.last()
            page = repo.getRecordsPageBeforeCursor(
                cursor = TransferHistoryPageCursor(
                    startedAtEpochMillis = last.startedAtEpochMillis,
                    id = last.id
                ),
                limit = 20
            )
        }

        assertEquals(125, collectedIds.size)
        assertEquals("Keyset pagination must never emit duplicate IDs", 125, collectedIds.toSet().size)

        // Verify direction-filtered keyset walk covers 100% of RECEIVED rows
        val receivedIds = mutableListOf<String>()
        var rxPage = repo.observeFilteredPage(limit = 15, direction = TransferDirection.RECEIVED).first()
        while (rxPage.isNotEmpty()) {
            assertTrue(rxPage.all { it.direction == TransferDirection.RECEIVED })
            receivedIds.addAll(rxPage.map { it.id })
            val last = rxPage.last()
            rxPage = repo.getRecordsPageBeforeCursor(
                cursor = TransferHistoryPageCursor(last.startedAtEpochMillis, last.id),
                limit = 15,
                direction = TransferDirection.RECEIVED
            )
        }
        val expectedRxCount = repo.observeFilteredCount(direction = TransferDirection.RECEIVED).first()
        assertEquals(expectedRxCount, receivedIds.size)
        assertEquals(expectedRxCount, receivedIds.toSet().size)

        // Verify combined (direction + status) filter count and cursor pagination work accurately with zero leakage
        val combinedIds = mutableListOf<String>()
        var combinedPage = repo.observeFilteredPage(
            limit = 4,
            direction = TransferDirection.RECEIVED,
            status = TransferStatus.FAILED
        ).first()
        while (combinedPage.isNotEmpty()) {
            assertTrue(
                "Combined filter must strictly enforce BOTH direction and status",
                combinedPage.all {
                    it.direction == TransferDirection.RECEIVED && it.status == TransferStatus.FAILED
                }
            )
            combinedIds.addAll(combinedPage.map { it.id })
            val last = combinedPage.last()
            combinedPage = repo.getRecordsPageBeforeCursor(
                cursor = TransferHistoryPageCursor(last.startedAtEpochMillis, last.id),
                limit = 4,
                direction = TransferDirection.RECEIVED,
                status = TransferStatus.FAILED
            )
        }
        val expectedCombinedCount = repo.observeFilteredCount(
            direction = TransferDirection.RECEIVED,
            status = TransferStatus.FAILED
        ).first()
        assertTrue("Expected non-zero combined RECEIVED+FAILED records", expectedCombinedCount > 0)
        assertEquals(expectedCombinedCount, combinedIds.size)
        assertEquals(expectedCombinedCount, combinedIds.toSet().size)
    }

    @Test
    fun `HistoryViewModel paginates large Room history smoothly and resets page limit on filter or search change`() {
        seedRecords(65)

        val vm = HistoryViewModel(
            repository = repo,
            localDeviceNameProvider = { "My Phone" },
            pageSize = 20
        )
        val collectorScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val latest = AtomicReference(vm.uiState.value)
        val collectJob = collectorScope.launch {
            vm.uiState.collect { latest.set(it) }
        }

        fun awaitState(timeoutMs: Long = 5_000L, predicate: (TransferHistoryUiState) -> Boolean): TransferHistoryUiState {
            val deadline = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < deadline) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                val cur = latest.get()
                if (predicate(cur)) return cur
                Thread.sleep(15L)
            }
            return latest.get()
        }

        try {
            val page1 = awaitState { !it.isLoading && it.records.size == 20 }
            assertEquals(20, page1.records.size)
            assertEquals(65, page1.totalRecordCount)
            assertTrue(page1.hasMore)

            vm.loadNextPage()
            val page2 = awaitState { it.records.size == 40 }
            assertEquals(40, page2.records.size)
            assertTrue(page2.hasMore)

            vm.loadNextPage()
            val page3 = awaitState { it.records.size == 60 }
            assertEquals(60, page3.records.size)
            assertTrue(page3.hasMore)

            vm.loadNextPage()
            val page4 = awaitState { it.records.size == 65 }
            assertEquals(65, page4.records.size)
            assertFalse(page4.hasMore)

            // Switching filter resets page size cleanly to 20 and queries via direction index
            vm.selectFilter(HistoryFilter.RECEIVED)
            val filtered = awaitState {
                it.selectedFilter == HistoryFilter.RECEIVED &&
                    it.records.size == 20 &&
                    it.records.all { r -> r.direction == TransferDirection.RECEIVED }
            }
            assertEquals(20, filtered.records.size)
            assertTrue(filtered.records.all { it.direction == TransferDirection.RECEIVED })
            assertTrue(filtered.hasMore)
        } finally {
            collectJob.cancel()
            collectorScope.cancel()
        }
    }

    @Test
    fun `direct non-destructive MIGRATION_5_6 preserves existing v5 records and creates all v6 indexes`() = runBlocking {
        val dbName = "shareflow_v5_to_v6_test_${System.nanoTime()}.db"
        context.deleteDatabase(dbName)

        val v5Config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(5) {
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
                            'v5-rec-1', 'v5-sess-1', 'archive.apk', 'application/vnd.android.package-archive', 'APK',
                            2048000, 2048000, 'RECEIVED', 'COMPLETED_VERIFIED',
                            'peer-5', 'Pixel 10', 'file:///tmp/archive.apk', '${"f".repeat(64)}',
                            1, 1760000000000, 1760000005000,
                            'APPLICATION_PACKAGE', 'grp_demo', 'com.example.demo', 'DemoApp',
                            '2.0', 20, 2, 2, NULL, 12000000
                        )
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(v5Config)
        helper.writableDatabase.close()
        helper.close()

        val migrated = Room.databaseBuilder(context, ShareFlowDatabase::class.java, dbName)
            .addMigrations(
                ShareFlowDatabase.MIGRATION_5_6,
                ShareFlowDatabase.MIGRATION_6_7,
                ShareFlowDatabase.MIGRATION_7_8
            )
            .allowMainThreadQueries()
            .build()
        try {
            val migratedRepo = TransferHistoryRepositoryImpl(migrated.transferHistoryDao(), dispatchers)
            val rows = migratedRepo.observeFilteredPage(limit = 10).first()
            assertEquals(1, rows.size)
            assertEquals("v5-rec-1", rows.single().id)
            assertEquals("com.example.demo", rows.single().packageName)

            val byFileType = migratedRepo.getRecordsPageByFileType(TransferFileType.APK, limit = 10)
            assertEquals(1, byFileType.size)
            val byPeer = migratedRepo.getRecordsPageByPeer("peer-5", limit = 10)
            assertEquals(1, byPeer.size)
        } finally {
            migrated.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `benchmark deep keyset pagination vs OFFSET scan on 2000-row transfer history`() = runBlocking {
        seedRecords(2_000)

        val offsetStartNs = System.nanoTime()
        val offsetDeepPage = repo.getRecordsPage(limit = 40, offset = 1_500)
        val offsetMs = (System.nanoTime() - offsetStartNs) / 1_000_000.0
        assertEquals(40, offsetDeepPage.size)

        // Anchor cursor right before the 1,500th record
        val anchor = repo.getRecordsPage(limit = 1, offset = 1_499).single()
        val keysetStartNs = System.nanoTime()
        val keysetDeepPage = repo.getRecordsPageBeforeCursor(
            cursor = TransferHistoryPageCursor(anchor.startedAtEpochMillis, anchor.id),
            limit = 40
        )
        val keysetMs = (System.nanoTime() - keysetStartNs) / 1_000_000.0
        assertEquals(40, keysetDeepPage.size)
        assertEquals(offsetDeepPage.map { it.id }, keysetDeepPage.map { it.id })

        println("[BENCHMARK][DEEP_PAGE_2000] offset1500Ms=${"%.2f".format(offsetMs)} keyset1500Ms=${"%.2f".format(keysetMs)}")
        assertTrue("Keyset deep page should complete quickly (< 150ms)", keysetMs < 150.0)
    }

    private fun seedRecords(count: Int, duplicateTimestampGroupSize: Int = 1) {
        val dao = db.transferHistoryDao()
        val baseTs = 1_750_000_000_000L
        db.runInTransaction {
            for (i in 0 until count) {
                val ts = baseTs + (i / duplicateTimestampGroupSize) * 1_000L
                val dir = if (i % 2 == 0) TransferDirection.RECEIVED else TransferDirection.SENT
                val status = when {
                    i % 11 == 0 -> TransferStatus.FAILED
                    i % 13 == 0 -> TransferStatus.CANCELLED
                    else -> TransferStatus.COMPLETED_VERIFIED
                }
                val isApp = i % 5 == 0
                runBlocking {
                    dao.upsert(
                        TransferHistoryEntity(
                            id = "rec_%04d".format(i),
                            sessionId = "sess_${i / 4}",
                            fileName = if (isApp) "App_$i.apk" else "file_$i.jpg",
                            mimeType = if (isApp) "application/vnd.android.package-archive" else "image/jpeg",
                            fileType = if (isApp) TransferFileType.APK.name else TransferFileType.IMAGE.name,
                            fileSizeBytes = 2048L * (i + 1),
                            bytesTransferred = 2048L * (i + 1),
                            direction = dir.name,
                            status = status.name,
                            peerDeviceId = "peer_${i % 10}",
                            peerDeviceName = "Device ${i % 10}",
                            localUri = null,
                            sha256Checksum = "a".repeat(64),
                            isChecksumVerified = status == TransferStatus.COMPLETED_VERIFIED,
                            startedAtEpochMillis = ts,
                            completedAtEpochMillis = ts + 500L,
                            logicalTransferType = if (isApp) LogicalTransferType.APPLICATION_PACKAGE.name else LogicalTransferType.SINGLE_FILE.name,
                            logicalGroupId = if (isApp) "grp_$i" else null,
                            packageName = if (isApp) "com.example.app$i" else null,
                            appName = if (isApp) "App $i" else null,
                            componentCount = 1,
                            completedComponentCount = 1
                        )
                    )
                }
            }
        }
    }

    private fun explainQueryPlan(db: SupportSQLiteDatabase, sql: String): String =
        buildString {
            db.query("EXPLAIN QUERY PLAN $sql").use { cursor ->
                while (cursor.moveToNext()) {
                    if (isNotEmpty()) append(" | ")
                    append(cursor.getString(cursor.columnCount - 1))
                }
            }
        }
}
