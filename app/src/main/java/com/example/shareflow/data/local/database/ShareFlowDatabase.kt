package com.example.shareflow.data.local.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.shareflow.data.local.database.dao.FavoriteFileDao
import com.example.shareflow.data.local.database.dao.IndexedFileDao
import com.example.shareflow.data.local.database.dao.MediaPlaybackDao
import com.example.shareflow.data.local.database.dao.MusicPlaylistDao
import com.example.shareflow.data.local.database.dao.StorageIndexMetadataDao
import com.example.shareflow.data.local.database.dao.StorageSnapshotDao
import com.example.shareflow.data.local.database.dao.TransferHistoryDao
import com.example.shareflow.data.local.database.dao.TransferSessionDao
import com.example.shareflow.data.local.database.dao.TrustedDeviceDao
import com.example.shareflow.data.local.database.dao.VaultConfigDao
import com.example.shareflow.data.local.database.dao.VaultItemDao
import com.example.shareflow.data.local.database.entity.FavoriteFileEntity
import com.example.shareflow.data.local.database.entity.IndexedFileEntity
import com.example.shareflow.data.local.database.entity.MediaPlaybackStateEntity
import com.example.shareflow.data.local.database.entity.MusicPlaylistEntity
import com.example.shareflow.data.local.database.entity.MusicPlaylistTrackEntity
import com.example.shareflow.data.local.database.entity.StorageIndexMetadataEntity
import com.example.shareflow.data.local.database.entity.StorageSnapshotEntity
import com.example.shareflow.data.local.database.entity.TransferComponentEntity
import com.example.shareflow.data.local.database.entity.TransferHistoryEntity
import com.example.shareflow.data.local.database.entity.TransferItemEntity
import com.example.shareflow.data.local.database.entity.TransferSessionEntity
import com.example.shareflow.data.local.database.entity.TrustedDeviceEntity
import com.example.shareflow.data.local.database.entity.VaultConfigEntity
import com.example.shareflow.data.local.database.entity.VaultItemEntity

/**
 * ShareFlow offline-first Room database.
 * Destructive migrations are intentionally disallowed to protect user history, trusted peers,
 * transfer recovery state, media resume/playlists, and encrypted vault metadata.
 */
@Database(
    entities = [
        TransferHistoryEntity::class,
        TransferComponentEntity::class,
        TrustedDeviceEntity::class,
        VaultItemEntity::class,
        TransferSessionEntity::class,
        TransferItemEntity::class,
        MediaPlaybackStateEntity::class,
        MusicPlaylistEntity::class,
        MusicPlaylistTrackEntity::class,
        VaultConfigEntity::class,
        FavoriteFileEntity::class,
        StorageSnapshotEntity::class,
        IndexedFileEntity::class,
        StorageIndexMetadataEntity::class
    ],
    version = 8,
    exportSchema = false
)
abstract class ShareFlowDatabase : RoomDatabase() {
    abstract fun transferHistoryDao(): TransferHistoryDao
    abstract fun trustedDeviceDao(): TrustedDeviceDao
    abstract fun vaultItemDao(): VaultItemDao
    abstract fun transferSessionDao(): TransferSessionDao
    abstract fun mediaPlaybackDao(): MediaPlaybackDao
    abstract fun musicPlaylistDao(): MusicPlaylistDao
    abstract fun vaultConfigDao(): VaultConfigDao
    abstract fun favoriteFileDao(): FavoriteFileDao
    abstract fun storageSnapshotDao(): StorageSnapshotDao
    abstract fun indexedFileDao(): IndexedFileDao
    abstract fun storageIndexMetadataDao(): StorageIndexMetadataDao

    companion object {
        const val DATABASE_NAME = "shareflow_local.db"

        /**
         * Safe non-destructive migration from v1 to v2 adding transfer_sessions and transfer_items
         * while preserving all existing transfer_history, trusted_devices, and vault_items rows.
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transfer_sessions` (
                        `session_id` TEXT NOT NULL,
                        `peer_device_id` TEXT NOT NULL,
                        `peer_display_name` TEXT NOT NULL,
                        `peer_public_key_fingerprint` TEXT,
                        `peer_connection_type` TEXT NOT NULL,
                        `direction` TEXT NOT NULL,
                        `state` TEXT NOT NULL,
                        `chunk_size_bytes` INTEGER NOT NULL,
                        `destination_root_path` TEXT,
                        `error_message` TEXT,
                        `is_resumable` INTEGER NOT NULL,
                        `created_at_epoch_millis` INTEGER NOT NULL,
                        `updated_at_epoch_millis` INTEGER NOT NULL,
                        `completed_at_epoch_millis` INTEGER,
                        PRIMARY KEY(`session_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transfer_sessions_state` ON `transfer_sessions` (`state`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transfer_sessions_updated_at_epoch_millis` ON `transfer_sessions` (`updated_at_epoch_millis`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transfer_sessions_peer_device_id` ON `transfer_sessions` (`peer_device_id`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transfer_items` (
                        `item_id` TEXT NOT NULL,
                        `session_id` TEXT NOT NULL,
                        `file_name` TEXT NOT NULL,
                        `relative_path` TEXT NOT NULL,
                        `mime_type` TEXT NOT NULL,
                        `file_type` TEXT NOT NULL,
                        `file_size_bytes` INTEGER NOT NULL,
                        `bytes_transferred` INTEGER NOT NULL,
                        `chunk_size_bytes` INTEGER NOT NULL,
                        `total_chunks` INTEGER NOT NULL,
                        `next_chunk_index` INTEGER NOT NULL,
                        `expected_sha256` TEXT NOT NULL,
                        `verified_sha256` TEXT,
                        `source_uri` TEXT,
                        `destination_uri` TEXT,
                        `temp_file_path` TEXT,
                        `state` TEXT NOT NULL,
                        `error_message` TEXT,
                        `is_recoverable` INTEGER NOT NULL,
                        `started_at_epoch_millis` INTEGER NOT NULL,
                        `completed_at_epoch_millis` INTEGER,
                        PRIMARY KEY(`item_id`),
                        FOREIGN KEY(`session_id`) REFERENCES `transfer_sessions`(`session_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transfer_items_session_id` ON `transfer_items` (`session_id`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transfer_items_state` ON `transfer_items` (`state`)"
                )
            }
        }

        /**
         * Safe non-destructive migration from v2 to v3:
         * - Adds media_playback_state, music_playlists, music_playlist_tracks, and vault_config tables.
         * - Extends vault_items with encrypted metadata & per-file DEK envelope columns without dropping any existing rows.
         */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `media_playback_state` (
                        `media_uri` TEXT NOT NULL,
                        `media_type` TEXT NOT NULL,
                        `position_ms` INTEGER NOT NULL,
                        `duration_ms` INTEGER NOT NULL,
                        `playback_speed` REAL NOT NULL,
                        `updated_at_epoch_millis` INTEGER NOT NULL,
                        PRIMARY KEY(`media_uri`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_media_playback_state_updated_at_epoch_millis` ON `media_playback_state` (`updated_at_epoch_millis`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `music_playlists` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `created_at_epoch_millis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_music_playlists_created_at_epoch_millis` ON `music_playlists` (`created_at_epoch_millis`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `music_playlist_tracks` (
                        `playlist_id` TEXT NOT NULL,
                        `track_uri` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `album` TEXT NOT NULL,
                        `duration_ms` INTEGER NOT NULL,
                        `sort_order` INTEGER NOT NULL,
                        PRIMARY KEY(`playlist_id`, `track_uri`),
                        FOREIGN KEY(`playlist_id`) REFERENCES `music_playlists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_music_playlist_tracks_playlist_id_sort_order` ON `music_playlist_tracks` (`playlist_id`, `sort_order`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `vault_config` (
                        `id` INTEGER NOT NULL,
                        `pin_salt_b64` TEXT NOT NULL,
                        `pin_verifier_b64` TEXT NOT NULL,
                        `pin_iterations` INTEGER NOT NULL,
                        `wrapped_vmk_pin_iv_b64` TEXT NOT NULL,
                        `wrapped_vmk_pin_ct_b64` TEXT NOT NULL,
                        `wrapped_vmk_keystore_iv_b64` TEXT,
                        `wrapped_vmk_keystore_ct_b64` TEXT,
                        `recovery_salt_b64` TEXT NOT NULL,
                        `wrapped_vmk_recovery_iv_b64` TEXT NOT NULL,
                        `wrapped_vmk_recovery_ct_b64` TEXT NOT NULL,
                        `biometric_enabled` INTEGER NOT NULL,
                        `auto_lock_timeout_seconds` INTEGER NOT NULL,
                        `failed_attempts` INTEGER NOT NULL,
                        `lockout_until_epoch_millis` INTEGER NOT NULL,
                        `keystore_key_alias` TEXT NOT NULL,
                        `created_at_epoch_millis` INTEGER NOT NULL,
                        `updated_at_epoch_millis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )

                // Preserve all existing vault_items rows by appending new envelope columns with safe defaults
                db.execSQL("ALTER TABLE `vault_items` ADD COLUMN `category` TEXT NOT NULL DEFAULT 'DOCUMENTS'")
                db.execSQL("ALTER TABLE `vault_items` ADD COLUMN `encrypted_metadata_b64` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `vault_items` ADD COLUMN `metadata_iv_b64` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `vault_items` ADD COLUMN `wrapped_dek_b64` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `vault_items` ADD COLUMN `dek_iv_b64` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `vault_items` ADD COLUMN `file_nonce_prefix_b64` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `vault_items` ADD COLUMN `encrypted_size_bytes` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `vault_items` ADD COLUMN `chunk_count` INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * Safe non-destructive migration from v3 to v4:
         * - Adds favorite_files and storage_snapshots tables for Favorites and Storage Analyzer trends.
         */
        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `favorite_files` (
                        `uri_string` TEXT NOT NULL,
                        `display_name` TEXT NOT NULL,
                        `mime_type` TEXT NOT NULL,
                        `size_bytes` INTEGER NOT NULL,
                        `category` TEXT NOT NULL,
                        `added_at_epoch_millis` INTEGER NOT NULL,
                        PRIMARY KEY(`uri_string`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_favorite_files_added_at_epoch_millis` ON `favorite_files` (`added_at_epoch_millis`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `storage_snapshots` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `captured_at_epoch_millis` INTEGER NOT NULL,
                        `total_bytes` INTEGER NOT NULL,
                        `used_bytes` INTEGER NOT NULL,
                        `available_bytes` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_storage_snapshots_captured_at_epoch_millis` ON `storage_snapshots` (`captured_at_epoch_millis`)"
                )
            }
        }

        /**
         * Safe non-destructive migration from v4 to v5:
         * - Extends `transfer_history` and `transfer_items` with logical application transfer & package metadata columns.
         * - Creates `transfer_components` child table with CASCADE foreign key to `transfer_history`.
         * - Adds compound query indexes for fast history filtering and pagination.
         * - Preserves 100% of existing historical records, sessions, trusted devices, vault items, and playlists.
         */
        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transfer_history` ADD COLUMN `logical_transfer_type` TEXT NOT NULL DEFAULT 'SINGLE_FILE'")
                db.execSQL("ALTER TABLE `transfer_history` ADD COLUMN `logical_group_id` TEXT")
                db.execSQL("ALTER TABLE `transfer_history` ADD COLUMN `package_name` TEXT")
                db.execSQL("ALTER TABLE `transfer_history` ADD COLUMN `app_name` TEXT")
                db.execSQL("ALTER TABLE `transfer_history` ADD COLUMN `version_name` TEXT")
                db.execSQL("ALTER TABLE `transfer_history` ADD COLUMN `version_code` INTEGER")
                db.execSQL("ALTER TABLE `transfer_history` ADD COLUMN `component_count` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `transfer_history` ADD COLUMN `completed_component_count` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `transfer_history` ADD COLUMN `icon_cache_path` TEXT")
                db.execSQL("ALTER TABLE `transfer_history` ADD COLUMN `average_speed_bytes_per_sec` INTEGER")

                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transfer_history_direction_started_at_epoch_millis` ON `transfer_history` (`direction`, `started_at_epoch_millis`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transfer_history_status_started_at_epoch_millis` ON `transfer_history` (`status`, `started_at_epoch_millis`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transfer_history_logical_group_id` ON `transfer_history` (`logical_group_id`)"
                )

                db.execSQL("ALTER TABLE `transfer_items` ADD COLUMN `logical_group_id` TEXT")
                db.execSQL("ALTER TABLE `transfer_items` ADD COLUMN `package_name` TEXT")
                db.execSQL("ALTER TABLE `transfer_items` ADD COLUMN `app_name` TEXT")
                db.execSQL("ALTER TABLE `transfer_items` ADD COLUMN `version_name` TEXT")
                db.execSQL("ALTER TABLE `transfer_items` ADD COLUMN `version_code` INTEGER")
                db.execSQL("ALTER TABLE `transfer_items` ADD COLUMN `is_base_apk` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `transfer_items` ADD COLUMN `split_name` TEXT")
                db.execSQL("ALTER TABLE `transfer_items` ADD COLUMN `expected_component_count` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `transfer_items` ADD COLUMN `icon_cache_path` TEXT")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transfer_items_session_id_logical_group_id` ON `transfer_items` (`session_id`, `logical_group_id`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transfer_components` (
                        `component_id` TEXT NOT NULL,
                        `parent_transfer_id` TEXT NOT NULL,
                        `session_id` TEXT NOT NULL,
                        `file_name` TEXT NOT NULL,
                        `relative_path` TEXT NOT NULL,
                        `file_size_bytes` INTEGER NOT NULL,
                        `bytes_transferred` INTEGER NOT NULL,
                        `sha256_checksum` TEXT,
                        `is_checksum_verified` INTEGER NOT NULL,
                        `is_base_apk` INTEGER NOT NULL,
                        `split_name` TEXT,
                        `local_uri` TEXT,
                        `status` TEXT NOT NULL,
                        PRIMARY KEY(`component_id`),
                        FOREIGN KEY(`parent_transfer_id`) REFERENCES `transfer_history`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transfer_components_parent_transfer_id` ON `transfer_components` (`parent_transfer_id`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transfer_components_session_id` ON `transfer_components` (`session_id`)"
                )
            }
        }

        /**
         * Safe non-destructive migration from v5 to v6:
         * - Adds composite keyset pagination indexes and lookup indexes on `transfer_history`
         *   (`started_at_epoch_millis + id`, `direction + started_at_epoch_millis + id`,
         *   `status + started_at_epoch_millis + id`, `file_type + started_at_epoch_millis`,
         *   `peer_device_id + started_at_epoch_millis`, `completed_at_epoch_millis`,
         *   `file_name`, `package_name`) to accelerate long, paginated history queries.
         * - Preserves 100% of existing rows across all tables.
         */
        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transfer_history_started_at_epoch_millis_id` ON `transfer_history` (`started_at_epoch_millis`, `id`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transfer_history_direction_started_at_epoch_millis_id` ON `transfer_history` (`direction`, `started_at_epoch_millis`, `id`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transfer_history_status_started_at_epoch_millis_id` ON `transfer_history` (`status`, `started_at_epoch_millis`, `id`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transfer_history_file_type_started_at_epoch_millis` ON `transfer_history` (`file_type`, `started_at_epoch_millis`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transfer_history_peer_device_id_started_at_epoch_millis` ON `transfer_history` (`peer_device_id`, `started_at_epoch_millis`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transfer_history_completed_at_epoch_millis` ON `transfer_history` (`completed_at_epoch_millis`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transfer_history_file_name` ON `transfer_history` (`file_name`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transfer_history_package_name` ON `transfer_history` (`package_name`)"
                )
            }
        }

        /**
         * Safe non-destructive migration from v6 to v7:
         * - Creates `indexed_files` table and composite query indexes for incremental
         *   shared-storage discovery and paginated File Manager browsing.
         * - Preserves 100% of existing rows across all tables.
         */
        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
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
                    "CREATE INDEX IF NOT EXISTS `index_indexed_files_category_last_modified` ON `indexed_files` (`category`, `last_modified_epoch_millis`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_indexed_files_is_download_last_modified` ON `indexed_files` (`is_download`, `last_modified_epoch_millis`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_indexed_files_parent_path_display_name` ON `indexed_files` (`parent_path`, `display_name`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_indexed_files_display_name` ON `indexed_files` (`display_name`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_indexed_files_size_bytes` ON `indexed_files` (`size_bytes`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_indexed_files_last_modified_epoch_millis` ON `indexed_files` (`last_modified_epoch_millis`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_indexed_files_uri_string` ON `indexed_files` (`uri_string`)"
                )
            }
        }

        /**
         * Safe non-destructive migration from v7 to v8:
         * - Extends `indexed_files` with volume_id, date_added_epoch_millis, source_type,
         *   mediastore_generation, and thumbnail_cache_ref columns (preserving 100% of existing rows).
         * - Creates `storage_index_metadata` table for persistent per-volume checkpoints,
         *   initial-scan completion state, and MediaStore generation numbers.
         */
        val MIGRATION_7_8: Migration = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `indexed_files` ADD COLUMN `volume_id` TEXT NOT NULL DEFAULT 'primary'")
                db.execSQL("ALTER TABLE `indexed_files` ADD COLUMN `date_added_epoch_millis` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `indexed_files` ADD COLUMN `source_type` TEXT NOT NULL DEFAULT 'SHARED_STORAGE'")
                db.execSQL("ALTER TABLE `indexed_files` ADD COLUMN `mediastore_generation` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `indexed_files` ADD COLUMN `thumbnail_cache_ref` TEXT")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_indexed_files_volume_id_source_type` ON `indexed_files` (`volume_id`, `source_type`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_indexed_files_source_type_last_modified` ON `indexed_files` (`source_type`, `last_modified_epoch_millis`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `storage_index_metadata` (
                        `volume_id` TEXT NOT NULL,
                        `source_type` TEXT NOT NULL,
                        `root_path` TEXT NOT NULL,
                        `initial_scan_completed` INTEGER NOT NULL,
                        `scan_state` TEXT NOT NULL,
                        `last_generation` INTEGER NOT NULL,
                        `last_checkpoint_path` TEXT,
                        `last_sync_epoch_millis` INTEGER NOT NULL,
                        `last_completed_epoch_millis` INTEGER,
                        `indexed_count` INTEGER NOT NULL,
                        `last_error` TEXT,
                        PRIMARY KEY(`volume_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_storage_index_metadata_source_type` ON `storage_index_metadata` (`source_type`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_storage_index_metadata_scan_state` ON `storage_index_metadata` (`scan_state`)"
                )
            }
        }

        fun create(context: Context): ShareFlowDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                ShareFlowDatabase::class.java,
                DATABASE_NAME
            )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8
                )
                .build()
    }
}
