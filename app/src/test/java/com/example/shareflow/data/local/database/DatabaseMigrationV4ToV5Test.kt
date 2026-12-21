package com.example.shareflow.data.local.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.shareflow.core.common.DefaultDispatcherProvider
import com.example.shareflow.data.local.database.entity.TransferComponentEntity
import com.example.shareflow.data.local.database.entity.TransferHistoryEntity
import com.example.shareflow.data.repository.TransferHistoryRepositoryImpl
import com.example.shareflow.domain.model.LogicalTransferType
import com.example.shareflow.domain.model.TransferDirection
import com.example.shareflow.domain.model.TransferFileType
import com.example.shareflow.domain.model.TransferStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DatabaseMigrationV4ToV5Test {

    @Test
    fun `non-destructive MIGRATION_4_5 preserves all v4 data, adds parent-child transfer_components FK CASCADE, and creates performance indexes`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "shareflow_v4_to_v5_test_${System.nanoTime()}.db"
        context.deleteDatabase(dbName)

        // Bootstrap an authentic v4 SQLite database by initializing v1 and running MIGRATION_1_2 .. MIGRATION_3_4
        val v4Config = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(4) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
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

                    // Seed authentic existing user data on v4
                    db.execSQL(
                        """
                        INSERT INTO `transfer_history` VALUES (
                            'v4-rec-1', 'v4-sess-1', 'vacation.mp4', 'video/mp4', 'VIDEO',
                            50000000, 50000000, 'RECEIVED', 'COMPLETED_VERIFIED', 'peer-4', 'Pixel 9',
                            'file:///sdcard/vacation.mp4', '${"d".repeat(64)}', 1, 1750000000000, 1750000020000
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO `trusted_devices` VALUES (
                            'peer-4', 'Pixel 9', 'PHONE', 'WIFI_DIRECT', '${"e".repeat(64)}', 1750000020000
                        )
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(
                    db: androidx.sqlite.db.SupportSQLiteDatabase,
                    oldVersion: Int,
                    newVersion: Int
                ) = Unit
            })
            .build()
        val v4Helper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(v4Config)
        v4Helper.writableDatabase.close()
        v4Helper.close()

        val migratedDb = Room.databaseBuilder(context, ShareFlowDatabase::class.java, dbName)
            .addMigrations(
                ShareFlowDatabase.MIGRATION_4_5,
                ShareFlowDatabase.MIGRATION_5_6,
                ShareFlowDatabase.MIGRATION_6_7,
                ShareFlowDatabase.MIGRATION_7_8
            )
            .allowMainThreadQueries()
            .build()

        try {
            val historyRepo = TransferHistoryRepositoryImpl(
                migratedDb.transferHistoryDao(),
                DefaultDispatcherProvider()
            )
            val preserved = historyRepo.observeAllRecords().first()
            assertEquals(1, preserved.size)
            assertEquals("vacation.mp4", preserved.single().fileName)
            assertEquals(LogicalTransferType.SINGLE_FILE, preserved.single().logicalTransferType)
            assertEquals(1, preserved.single().componentCount)

            val trusted = migratedDb.trustedDeviceDao().findById("peer-4")
            assertNotNull(trusted)
            assertEquals("Pixel 9", trusted!!.displayName)

            // Verify v5 & v6 indexes exist on SQLite
            val indexNames = buildSet {
                migratedDb.openHelper.readableDatabase.query("PRAGMA index_list(`transfer_history`)").use { cursor ->
                    while (cursor.moveToNext()) {
                        add(cursor.getString(1))
                    }
                }
            }
            assertTrue(indexNames.contains("index_transfer_history_direction_started_at_epoch_millis"))
            assertTrue(indexNames.contains("index_transfer_history_status_started_at_epoch_millis"))
            assertTrue(indexNames.contains("index_transfer_history_logical_group_id"))
            assertTrue(indexNames.contains("index_transfer_history_started_at_epoch_millis_id"))
            assertTrue(indexNames.contains("index_transfer_history_direction_started_at_epoch_millis_id"))
            assertTrue(indexNames.contains("index_transfer_history_status_started_at_epoch_millis_id"))
            assertTrue(indexNames.contains("index_transfer_history_file_type_started_at_epoch_millis"))
            assertTrue(indexNames.contains("index_transfer_history_peer_device_id_started_at_epoch_millis"))
            assertTrue(indexNames.contains("index_transfer_history_completed_at_epoch_millis"))
            assertTrue(indexNames.contains("index_transfer_history_file_name"))
            assertTrue(indexNames.contains("index_transfer_history_package_name"))

            // Verify parent-child FK CASCADE deletion on transfer_components
            val parent = TransferHistoryEntity(
                id = "grp_s5_app1",
                sessionId = "s5",
                fileName = "DemoApp",
                mimeType = "application/vnd.android.package-archive",
                fileType = TransferFileType.APK.name,
                fileSizeBytes = 10_000L,
                bytesTransferred = 10_000L,
                direction = TransferDirection.RECEIVED.name,
                status = TransferStatus.COMPLETED_VERIFIED.name,
                peerDeviceId = "peer-4",
                peerDeviceName = "Pixel 9",
                localUri = "file:///tmp/base.apk",
                sha256Checksum = "a".repeat(64),
                isChecksumVerified = true,
                startedAtEpochMillis = 1750000030000L,
                completedAtEpochMillis = 1750000040000L,
                logicalTransferType = LogicalTransferType.APPLICATION_PACKAGE.name,
                logicalGroupId = "app1",
                packageName = "com.example.demo",
                appName = "DemoApp",
                versionName = "1.0",
                versionCode = 1L,
                componentCount = 2,
                completedComponentCount = 2
            )
            val children = listOf(
                TransferComponentEntity("c1", "grp_s5_app1", "s5", "base.apk", "Demo_split_apk", 6_000L, 6_000L, "a".repeat(64), true, true, null, "file:///tmp/base.apk", TransferStatus.COMPLETED_VERIFIED.name),
                TransferComponentEntity("c2", "grp_s5_app1", "s5", "split_config.arm64_v8a.apk", "Demo_split_apk", 4_000L, 4_000L, "b".repeat(64), true, false, "config.arm64_v8a", "file:///tmp/split.apk", TransferStatus.COMPLETED_VERIFIED.name)
            )
            migratedDb.transferHistoryDao().upsertWithComponents(parent, children)

            val loaded = migratedDb.transferHistoryDao().getPageWithComponents(limit = 10, offset = 0)
            val appRow = loaded.first { it.history.id == "grp_s5_app1" }
            assertEquals(2, appRow.components.size)

            // Deleting parent must CASCADE delete its child components without affecting v4-rec-1
            migratedDb.transferHistoryDao().deleteById("grp_s5_app1")
            val remaining = migratedDb.transferHistoryDao().getPageWithComponents(limit = 10, offset = 0)
            assertEquals(1, remaining.size)
            assertEquals("v4-rec-1", remaining.single().history.id)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
