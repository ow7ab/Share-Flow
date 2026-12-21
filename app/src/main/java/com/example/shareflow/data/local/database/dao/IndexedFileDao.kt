package com.example.shareflow.data.local.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery
import com.example.shareflow.data.local.database.entity.IndexedFileEntity
import com.example.shareflow.domain.model.FileCategory
import com.example.shareflow.domain.model.FileSortField
import com.example.shareflow.domain.model.FileSortSpec
import com.example.shareflow.domain.model.SortDirection
import kotlinx.coroutines.flow.Flow

data class IndexedFileFingerprint(
    @ColumnInfo(name = "canonical_path")
    val canonicalPath: String,
    @ColumnInfo(name = "size_bytes")
    val sizeBytes: Long,
    @ColumnInfo(name = "last_modified_epoch_millis")
    val lastModifiedEpochMillis: Long,
    @ColumnInfo(name = "category")
    val category: String,
    @ColumnInfo(name = "is_download")
    val isDownload: Boolean,
    @ColumnInfo(name = "volume_id")
    val volumeId: String = "primary",
    @ColumnInfo(name = "mediastore_generation")
    val mediaStoreGeneration: Long = 0L
)

data class CategoryAggregateProjection(
    @ColumnInfo(name = "category")
    val category: String,
    @ColumnInfo(name = "item_count")
    val itemCount: Int,
    @ColumnInfo(name = "total_bytes")
    val totalBytes: Long
)

data class DownloadsAggregateProjection(
    @ColumnInfo(name = "item_count")
    val itemCount: Int,
    @ColumnInfo(name = "total_bytes")
    val totalBytes: Long
)

@Dao
interface IndexedFileDao {

    @Query(
        "SELECT canonical_path, size_bytes, last_modified_epoch_millis, category, is_download, volume_id, mediastore_generation " +
            "FROM indexed_files"
    )
    suspend fun getAllFingerprints(): List<IndexedFileFingerprint>

    @Query(
        "SELECT canonical_path, size_bytes, last_modified_epoch_millis, category, is_download, volume_id, mediastore_generation " +
            "FROM indexed_files WHERE volume_id = :volumeId AND source_type = :sourceType"
    )
    suspend fun getFingerprintsByVolume(
        volumeId: String,
        sourceType: String
    ): List<IndexedFileFingerprint>

    @Query(
        "SELECT canonical_path FROM indexed_files WHERE volume_id = :volumeId AND source_type = :sourceType"
    )
    suspend fun getCanonicalPathsByVolume(
        volumeId: String,
        sourceType: String
    ): List<String>

    @Query("SELECT COUNT(*) FROM indexed_files WHERE can_read = 1")
    suspend fun countAll(): Int

    @Query("SELECT COUNT(*) FROM indexed_files WHERE can_read = 1 AND source_type = :sourceType")
    suspend fun countBySourceType(sourceType: String): Int

    @Query("SELECT COUNT(*) FROM indexed_files WHERE can_read = 1 AND volume_id = :volumeId AND source_type = :sourceType")
    suspend fun countByVolume(volumeId: String, sourceType: String): Int

    @Query("SELECT COUNT(*) FROM indexed_files WHERE can_read = 1")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM indexed_files WHERE can_read = 1 AND source_type = :sourceType")
    fun observeCountBySourceType(sourceType: String): Flow<Int>

    @Upsert
    suspend fun upsertAll(entries: List<IndexedFileEntity>)

    @Query("DELETE FROM indexed_files WHERE canonical_path IN (:paths)")
    suspend fun deleteByCanonicalPaths(paths: List<String>)

    @Query("DELETE FROM indexed_files WHERE volume_id = :volumeId AND source_type = :sourceType AND canonical_path IN (:paths)")
    suspend fun deleteByVolumeAndPaths(volumeId: String, sourceType: String, paths: List<String>)

    @Query("DELETE FROM indexed_files WHERE canonical_path = :canonicalPath OR uri_string = :uriString")
    suspend fun deleteByPathOrUri(canonicalPath: String, uriString: String)

    @Query("DELETE FROM indexed_files WHERE source_type = :sourceType")
    suspend fun deleteBySourceType(sourceType: String)

    @Query("DELETE FROM indexed_files WHERE volume_id = :volumeId AND source_type = :sourceType")
    suspend fun deleteByVolume(volumeId: String, sourceType: String)

    @Query("DELETE FROM indexed_files")
    suspend fun clearAll()

    @Query("UPDATE indexed_files SET thumbnail_cache_ref = :thumbnailRef WHERE canonical_path = :canonicalPath")
    suspend fun updateThumbnailCacheRef(canonicalPath: String, thumbnailRef: String?)

    @Transaction
    suspend fun applyProgressiveBatch(upserts: List<IndexedFileEntity>) {
        if (upserts.isNotEmpty()) {
            upserts.chunked(UPSERT_BATCH_SIZE).forEach { batch ->
                upsertAll(batch)
            }
        }
    }

    @Transaction
    suspend fun applyIncrementalDiff(
        upserts: List<IndexedFileEntity>,
        deletePaths: List<String>
    ) {
        if (deletePaths.isNotEmpty()) {
            deletePaths.chunked(SQLITE_BIND_BATCH_SIZE).forEach { batch ->
                deleteByCanonicalPaths(batch)
            }
        }
        if (upserts.isNotEmpty()) {
            upserts.chunked(UPSERT_BATCH_SIZE).forEach { batch ->
                upsertAll(batch)
            }
        }
    }

    @Transaction
    suspend fun applyVolumeIncrementalDiff(
        volumeId: String,
        sourceType: String,
        upserts: List<IndexedFileEntity>,
        deletePaths: List<String>
    ) {
        if (deletePaths.isNotEmpty()) {
            deletePaths.chunked(SQLITE_BIND_BATCH_SIZE).forEach { batch ->
                deleteByVolumeAndPaths(volumeId, sourceType, batch)
            }
        }
        if (upserts.isNotEmpty()) {
            upserts.chunked(UPSERT_BATCH_SIZE).forEach { batch ->
                upsertAll(batch)
            }
        }
    }

    @Query(
        "SELECT * FROM indexed_files WHERE can_read = 1 " +
            "ORDER BY last_modified_epoch_millis DESC LIMIT :limit"
    )
    suspend fun getAllAccessibleFiles(limit: Int = 10_000): List<IndexedFileEntity>

    @Query(
        "SELECT * FROM indexed_files WHERE can_read = 1 AND source_type = :sourceType " +
            "ORDER BY last_modified_epoch_millis DESC LIMIT :limit"
    )
    suspend fun getAccessibleFilesBySource(
        sourceType: String,
        limit: Int = 10_000
    ): List<IndexedFileEntity>

    @Query(
        "SELECT * FROM indexed_files WHERE can_read = 1 AND category = :category " +
            "ORDER BY last_modified_epoch_millis DESC LIMIT :limit"
    )
    suspend fun getFilesByCategory(category: String, limit: Int = 10_000): List<IndexedFileEntity>

    @Query(
        "SELECT * FROM indexed_files WHERE can_read = 1 AND source_type = :sourceType AND category = :category " +
            "ORDER BY last_modified_epoch_millis DESC LIMIT :limit"
    )
    suspend fun getFilesBySourceAndCategory(
        sourceType: String,
        category: String,
        limit: Int = 10_000
    ): List<IndexedFileEntity>

    @Query(
        "SELECT * FROM indexed_files " +
            "WHERE can_read = 1 AND (is_download = 1 OR category = 'DOWNLOADS') " +
            "ORDER BY last_modified_epoch_millis DESC LIMIT :limit"
    )
    suspend fun getDownloadFiles(limit: Int = 10_000): List<IndexedFileEntity>

    @Query(
        "SELECT * FROM indexed_files " +
            "WHERE can_read = 1 AND source_type = :sourceType AND (is_download = 1 OR category = 'DOWNLOADS') " +
            "ORDER BY last_modified_epoch_millis DESC LIMIT :limit"
    )
    suspend fun getDownloadFilesBySource(
        sourceType: String,
        limit: Int = 10_000
    ): List<IndexedFileEntity>

    @Query(
        "SELECT category, COUNT(*) AS item_count, COALESCE(SUM(size_bytes), 0) AS total_bytes " +
            "FROM indexed_files WHERE can_read = 1 AND is_directory = 0 GROUP BY category"
    )
    suspend fun getCategoryAggregates(): List<CategoryAggregateProjection>

    @Query(
        "SELECT category, COUNT(*) AS item_count, COALESCE(SUM(size_bytes), 0) AS total_bytes " +
            "FROM indexed_files WHERE can_read = 1 AND is_directory = 0 AND source_type = :sourceType " +
            "GROUP BY category"
    )
    suspend fun getCategoryAggregatesBySource(sourceType: String): List<CategoryAggregateProjection>

    @Query(
        "SELECT COUNT(*) AS item_count, COALESCE(SUM(size_bytes), 0) AS total_bytes " +
            "FROM indexed_files WHERE can_read = 1 AND is_directory = 0 " +
            "AND (is_download = 1 OR category = 'DOWNLOADS')"
    )
    suspend fun getDownloadsAggregate(): DownloadsAggregateProjection

    @Query(
        "SELECT COUNT(*) AS item_count, COALESCE(SUM(size_bytes), 0) AS total_bytes " +
            "FROM indexed_files WHERE can_read = 1 AND is_directory = 0 AND source_type = :sourceType " +
            "AND (is_download = 1 OR category = 'DOWNLOADS')"
    )
    suspend fun getDownloadsAggregateBySource(sourceType: String): DownloadsAggregateProjection

    @RawQuery(observedEntities = [IndexedFileEntity::class])
    suspend fun queryPagedRaw(query: SupportSQLiteQuery): List<IndexedFileEntity>

    @RawQuery(observedEntities = [IndexedFileEntity::class])
    suspend fun countMatchingRaw(query: SupportSQLiteQuery): Int

    companion object {
        private const val SQLITE_BIND_BATCH_SIZE = 450
        private const val UPSERT_BATCH_SIZE = 250

        fun buildPagedQuery(
            category: FileCategory?,
            searchQuery: String,
            sortSpec: FileSortSpec,
            limit: Int,
            offset: Int,
            sourceType: String? = null
        ): SimpleSQLiteQuery {
            val args = mutableListOf<Any>()
            val where = buildWhereClause(category, searchQuery, sourceType, args)
            val orderBy = buildOrderByClause(sortSpec)
            val sql = "SELECT * FROM indexed_files WHERE $where ORDER BY $orderBy LIMIT ? OFFSET ?"
            args += limit
            args += offset
            return SimpleSQLiteQuery(sql, args.toTypedArray())
        }

        fun buildCountQuery(
            category: FileCategory?,
            searchQuery: String,
            sourceType: String? = null
        ): SimpleSQLiteQuery {
            val args = mutableListOf<Any>()
            val where = buildWhereClause(category, searchQuery, sourceType, args)
            return SimpleSQLiteQuery("SELECT COUNT(*) FROM indexed_files WHERE $where", args.toTypedArray())
        }

        private fun buildWhereClause(
            category: FileCategory?,
            searchQuery: String,
            sourceType: String?,
            args: MutableList<Any>
        ): String {
            val clauses = mutableListOf("can_read = 1")
            if (!sourceType.isNullOrBlank()) {
                clauses += "source_type = ?"
                args += sourceType
            }
            when (category) {
                null -> Unit
                FileCategory.DOWNLOADS -> clauses += "(is_download = 1 OR category = 'DOWNLOADS')"
                else -> {
                    clauses += "category = ?"
                    args += category.name
                }
            }
            val trimmed = searchQuery.trim()
            if (trimmed.isNotEmpty()) {
                val escaped = trimmed
                    .replace("\\", "\\\\")
                    .replace("%", "\\%")
                    .replace("_", "\\_")
                val pattern = "%$escaped%"
                clauses += "(display_name LIKE ? ESCAPE '\\' OR mime_type LIKE ? ESCAPE '\\')"
                args += pattern
                args += pattern
            }
            return clauses.joinToString(" AND ")
        }

        private fun buildOrderByClause(sortSpec: FileSortSpec): String {
            val dir = if (sortSpec.direction == SortDirection.ASCENDING) "ASC" else "DESC"
            val primary = when (sortSpec.field) {
                FileSortField.NAME -> "display_name COLLATE NOCASE $dir"
                FileSortField.DATE_MODIFIED -> "last_modified_epoch_millis $dir, display_name COLLATE NOCASE ASC"
                FileSortField.SIZE -> "size_bytes $dir, display_name COLLATE NOCASE ASC"
                FileSortField.TYPE -> "category $dir, mime_type $dir, display_name COLLATE NOCASE ASC"
            }
            return if (sortSpec.foldersFirst) {
                "is_directory DESC, $primary, canonical_path ASC"
            } else {
                "$primary, canonical_path ASC"
            }
        }
    }
}
