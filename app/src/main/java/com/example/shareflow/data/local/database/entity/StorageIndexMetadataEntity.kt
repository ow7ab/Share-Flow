package com.example.shareflow.data.local.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Persistent per-volume indexing checkpoint and MediaStore generation metadata.
 * Survives process death and app restarts so ShareFlow NEVER repeats a full storage scan
 * unless explicitly requested or a storage volume's generation resets.
 */
@Entity(
    tableName = "storage_index_metadata",
    indices = [
        Index(
            name = "index_storage_index_metadata_source_type",
            value = ["source_type"]
        ),
        Index(
            name = "index_storage_index_metadata_scan_state",
            value = ["scan_state"]
        )
    ]
)
data class StorageIndexMetadataEntity(
    @PrimaryKey
    @ColumnInfo(name = "volume_id")
    val volumeId: String,
    @ColumnInfo(name = "source_type")
    val sourceType: String,
    @ColumnInfo(name = "root_path")
    val rootPath: String,
    @ColumnInfo(name = "initial_scan_completed")
    val initialScanCompleted: Boolean,
    @ColumnInfo(name = "scan_state")
    val scanState: String,
    @ColumnInfo(name = "last_generation")
    val lastGeneration: Long,
    @ColumnInfo(name = "last_checkpoint_path")
    val lastCheckpointPath: String?,
    @ColumnInfo(name = "last_sync_epoch_millis")
    val lastSyncEpochMillis: Long,
    @ColumnInfo(name = "last_completed_epoch_millis")
    val lastCompletedEpochMillis: Long?,
    @ColumnInfo(name = "indexed_count")
    val indexedCount: Int,
    @ColumnInfo(name = "last_error")
    val lastError: String? = null
) {
    companion object {
        const val SOURCE_SHARED_STORAGE = "SHARED_STORAGE"
        const val SOURCE_MEDIA_STORE = "MEDIA_STORE"

        const val STATE_IDLE = "IDLE"
        const val STATE_SCANNING = "SCANNING"
        const val STATE_READY = "READY"
        const val STATE_INTERRUPTED = "INTERRUPTED"
        const val STATE_FAILED = "FAILED"
        const val STATE_PERMISSION_REVOKED = "PERMISSION_REVOKED"
    }
}
