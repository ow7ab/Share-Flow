package com.example.shareflow.data.local.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.shareflow.domain.model.FileCapabilities
import com.example.shareflow.domain.model.FileCategory
import com.example.shareflow.domain.model.FileSource
import com.example.shareflow.domain.model.LocalFileEntry

/**
 * Room entity storing incrementally indexed shared-storage file metadata.
 * Indexed across category, downloads, parent directory, display name, size, and modified timestamp
 * so paginated browsing and searching stay fast even across tens of thousands of files.
 */
@Entity(
    tableName = "indexed_files",
    indices = [
        Index(
            name = "index_indexed_files_category_last_modified",
            value = ["category", "last_modified_epoch_millis"]
        ),
        Index(
            name = "index_indexed_files_is_download_last_modified",
            value = ["is_download", "last_modified_epoch_millis"]
        ),
        Index(
            name = "index_indexed_files_parent_path_display_name",
            value = ["parent_path", "display_name"]
        ),
        Index(
            name = "index_indexed_files_display_name",
            value = ["display_name"]
        ),
        Index(
            name = "index_indexed_files_size_bytes",
            value = ["size_bytes"]
        ),
        Index(
            name = "index_indexed_files_last_modified_epoch_millis",
            value = ["last_modified_epoch_millis"]
        ),
        Index(
            name = "index_indexed_files_uri_string",
            value = ["uri_string"]
        ),
        Index(
            name = "index_indexed_files_volume_id_source_type",
            value = ["volume_id", "source_type"]
        ),
        Index(
            name = "index_indexed_files_source_type_last_modified",
            value = ["source_type", "last_modified_epoch_millis"]
        )
    ]
)
data class IndexedFileEntity(
    @PrimaryKey
    @ColumnInfo(name = "canonical_path")
    val canonicalPath: String,
    @ColumnInfo(name = "uri_string")
    val uriString: String,
    @ColumnInfo(name = "display_name")
    val displayName: String,
    @ColumnInfo(name = "mime_type")
    val mimeType: String,
    @ColumnInfo(name = "size_bytes")
    val sizeBytes: Long,
    @ColumnInfo(name = "last_modified_epoch_millis")
    val lastModifiedEpochMillis: Long,
    @ColumnInfo(name = "category")
    val category: String,
    @ColumnInfo(name = "is_directory")
    val isDirectory: Boolean,
    @ColumnInfo(name = "parent_path")
    val parentPath: String,
    @ColumnInfo(name = "root_path")
    val rootPath: String,
    @ColumnInfo(name = "is_download")
    val isDownload: Boolean,
    @ColumnInfo(name = "can_read")
    val canRead: Boolean,
    @ColumnInfo(name = "can_write")
    val canWrite: Boolean,
    @ColumnInfo(name = "indexed_at_epoch_millis")
    val indexedAtEpochMillis: Long,
    @ColumnInfo(name = "volume_id", defaultValue = "'primary'")
    val volumeId: String = DEFAULT_VOLUME_ID,
    @ColumnInfo(name = "date_added_epoch_millis", defaultValue = "0")
    val dateAddedEpochMillis: Long = 0L,
    @ColumnInfo(name = "source_type", defaultValue = "'SHARED_STORAGE'")
    val sourceType: String = StorageIndexMetadataEntity.SOURCE_SHARED_STORAGE,
    @ColumnInfo(name = "mediastore_generation", defaultValue = "0")
    val mediaStoreGeneration: Long = 0L,
    @ColumnInfo(name = "thumbnail_cache_ref")
    val thumbnailCacheRef: String? = null
) {
    fun toDomainModel(): LocalFileEntry {
        val parsedCategory = runCatching { FileCategory.valueOf(category) }
            .getOrDefault(FileCategory.OTHER)
        val parsedSource = when (sourceType) {
            StorageIndexMetadataEntity.SOURCE_MEDIA_STORE -> FileSource.MEDIA_STORE
            else -> FileSource.SHARED_STORAGE
        }
        val parentUri = when {
            parentPath.isBlank() -> null
            parentPath.startsWith("content://") || parentPath.startsWith("file://") -> parentPath
            else -> "file://$parentPath"
        }
        val isMediaStore = parsedSource == FileSource.MEDIA_STORE
        return LocalFileEntry(
            uriString = uriString,
            displayName = displayName,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            lastModifiedEpochMillis = lastModifiedEpochMillis,
            category = parsedCategory,
            isDirectory = isDirectory,
            parentUriString = parentUri,
            source = parsedSource,
            capabilities = FileCapabilities(
                canRead = canRead,
                canWrite = canWrite,
                canRename = if (isMediaStore) false else canWrite,
                canDelete = if (isMediaStore) true else canWrite,
                canCreateChildren = isDirectory && canWrite
            ),
            isAccessible = canRead,
            isDownload = isDownload
        )
    }

    companion object {
        const val DEFAULT_VOLUME_ID = "primary"
    }
}
