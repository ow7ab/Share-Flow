package com.example.shareflow.data.local.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.shareflow.data.local.database.entity.TransferComponentEntity
import com.example.shareflow.data.local.database.entity.TransferHistoryEntity
import com.example.shareflow.data.local.database.entity.TransferHistoryWithComponents
import com.example.shareflow.data.local.database.entity.TrustedDeviceEntity
import com.example.shareflow.data.local.database.entity.VaultItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TransferHistoryDao {
    @Query("SELECT * FROM transfer_history ORDER BY started_at_epoch_millis DESC, id DESC")
    fun observeAll(): Flow<List<TransferHistoryEntity>>

    @Transaction
    @Query("SELECT * FROM transfer_history ORDER BY started_at_epoch_millis DESC, id DESC")
    fun observeAllWithComponents(): Flow<List<TransferHistoryWithComponents>>

    @Query("SELECT * FROM transfer_history ORDER BY started_at_epoch_millis DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<TransferHistoryEntity>>

    @Transaction
    @Query("SELECT * FROM transfer_history ORDER BY started_at_epoch_millis DESC, id DESC LIMIT :limit")
    fun observeRecentWithComponents(limit: Int): Flow<List<TransferHistoryWithComponents>>

    @Transaction
    @Query("SELECT * FROM transfer_history ORDER BY started_at_epoch_millis DESC, id DESC LIMIT :limit OFFSET :offset")
    suspend fun getPageWithComponents(limit: Int, offset: Int): List<TransferHistoryWithComponents>

    /**
     * O(log N) keyset-paginated query backed by `index_transfer_history_started_at_epoch_millis_id`.
     * Compatible with SQLite 3.9+ (Android API 24+).
     */
    @Transaction
    @Query(
        """
        SELECT * FROM transfer_history
        WHERE started_at_epoch_millis <= :cursorTimestamp
          AND (started_at_epoch_millis < :cursorTimestamp OR id < :cursorId)
        ORDER BY started_at_epoch_millis DESC, id DESC
        LIMIT :limit
        """
    )
    suspend fun getPageBeforeCursorWithComponents(
        cursorTimestamp: Long,
        cursorId: String,
        limit: Int
    ): List<TransferHistoryWithComponents>

    @Query("SELECT * FROM transfer_history WHERE direction = :direction ORDER BY started_at_epoch_millis DESC, id DESC")
    fun observeByDirection(direction: String): Flow<List<TransferHistoryEntity>>

    @Transaction
    @Query("SELECT * FROM transfer_history WHERE direction = :direction ORDER BY started_at_epoch_millis DESC, id DESC")
    fun observeByDirectionWithComponents(direction: String): Flow<List<TransferHistoryWithComponents>>

    @Transaction
    @Query("SELECT * FROM transfer_history WHERE direction = :direction ORDER BY started_at_epoch_millis DESC, id DESC LIMIT :limit")
    fun observeRecentByDirectionWithComponents(
        direction: String,
        limit: Int
    ): Flow<List<TransferHistoryWithComponents>>

    @Transaction
    @Query(
        """
        SELECT * FROM transfer_history
        WHERE direction = :direction
          AND started_at_epoch_millis <= :cursorTimestamp
          AND (started_at_epoch_millis < :cursorTimestamp OR id < :cursorId)
        ORDER BY started_at_epoch_millis DESC, id DESC
        LIMIT :limit
        """
    )
    suspend fun getPageByDirectionBeforeCursorWithComponents(
        direction: String,
        cursorTimestamp: Long,
        cursorId: String,
        limit: Int
    ): List<TransferHistoryWithComponents>

    @Transaction
    @Query("SELECT * FROM transfer_history WHERE status = :status ORDER BY started_at_epoch_millis DESC, id DESC LIMIT :limit")
    fun observeRecentByStatusWithComponents(
        status: String,
        limit: Int
    ): Flow<List<TransferHistoryWithComponents>>

    @Transaction
    @Query(
        """
        SELECT * FROM transfer_history
        WHERE status = :status
          AND started_at_epoch_millis <= :cursorTimestamp
          AND (started_at_epoch_millis < :cursorTimestamp OR id < :cursorId)
        ORDER BY started_at_epoch_millis DESC, id DESC
        LIMIT :limit
        """
    )
    suspend fun getPageByStatusBeforeCursorWithComponents(
        status: String,
        cursorTimestamp: Long,
        cursorId: String,
        limit: Int
    ): List<TransferHistoryWithComponents>

    @Transaction
    @Query(
        """
        SELECT * FROM transfer_history
        WHERE (:direction IS NULL OR direction = :direction)
          AND (:status IS NULL OR status = :status)
          AND (
              file_name LIKE :queryPattern ESCAPE '\'
              OR COALESCE(app_name, '') LIKE :queryPattern ESCAPE '\'
              OR COALESCE(package_name, '') LIKE :queryPattern ESCAPE '\'
              OR peer_device_name LIKE :queryPattern ESCAPE '\'
              OR session_id LIKE :queryPattern ESCAPE '\'
          )
        ORDER BY started_at_epoch_millis DESC, id DESC
        LIMIT :limit
        """
    )
    fun observeSearchPageWithComponents(
        queryPattern: String,
        direction: String?,
        status: String?,
        limit: Int
    ): Flow<List<TransferHistoryWithComponents>>

    @Transaction
    @Query("SELECT * FROM transfer_history WHERE peer_device_id = :peerDeviceId ORDER BY started_at_epoch_millis DESC, id DESC LIMIT :limit OFFSET :offset")
    suspend fun getPageByPeerWithComponents(
        peerDeviceId: String,
        limit: Int,
        offset: Int
    ): List<TransferHistoryWithComponents>

    @Transaction
    @Query("SELECT * FROM transfer_history WHERE file_type = :fileType ORDER BY started_at_epoch_millis DESC, id DESC LIMIT :limit OFFSET :offset")
    suspend fun getPageByFileTypeWithComponents(
        fileType: String,
        limit: Int,
        offset: Int
    ): List<TransferHistoryWithComponents>

    @Transaction
    @Query(
        """
        SELECT * FROM transfer_history
        WHERE (:direction IS NULL OR direction = :direction)
          AND (:status IS NULL OR status = :status)
          AND started_at_epoch_millis <= :cursorTimestamp
          AND (started_at_epoch_millis < :cursorTimestamp OR id < :cursorId)
        ORDER BY started_at_epoch_millis DESC, id DESC
        LIMIT :limit
        """
    )
    suspend fun getPageFilteredBeforeCursorWithComponents(
        direction: String?,
        status: String?,
        cursorTimestamp: Long,
        cursorId: String,
        limit: Int
    ): List<TransferHistoryWithComponents>

    @Query("SELECT COUNT(*) FROM transfer_history")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM transfer_history WHERE direction = :direction")
    fun observeCountByDirection(direction: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM transfer_history WHERE status = :status")
    fun observeCountByStatus(status: String): Flow<Int>

    @Query(
        """
        SELECT COUNT(*) FROM transfer_history
        WHERE (:direction IS NULL OR direction = :direction)
          AND (:status IS NULL OR status = :status)
        """
    )
    fun observeCountFiltered(direction: String?, status: String?): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TransferHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertComponents(components: List<TransferComponentEntity>)

    @Transaction
    suspend fun upsertWithComponents(
        entity: TransferHistoryEntity,
        components: List<TransferComponentEntity>
    ) {
        upsert(entity)
        if (components.isNotEmpty()) {
            upsertComponents(components)
        }
    }

    @Query("DELETE FROM transfer_history WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM transfer_history WHERE started_at_epoch_millis < :cutoffEpochMillis")
    suspend fun deleteOlderThan(cutoffEpochMillis: Long): Int

    @Query("DELETE FROM transfer_history")
    suspend fun deleteAll()
}

@Dao
interface TrustedDeviceDao {
    @Query("SELECT * FROM trusted_devices ORDER BY last_seen_epoch_millis DESC")
    fun observeAll(): Flow<List<TrustedDeviceEntity>>

    @Query("SELECT COUNT(*) FROM trusted_devices")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM trusted_devices WHERE device_id = :deviceId LIMIT 1")
    suspend fun findById(deviceId: String): TrustedDeviceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TrustedDeviceEntity)

    @Query("DELETE FROM trusted_devices WHERE device_id = :deviceId")
    suspend fun deleteById(deviceId: String)

    @Query("DELETE FROM trusted_devices")
    suspend fun deleteAll()
}

@Dao
interface VaultItemDao {
    @Query("SELECT * FROM vault_items ORDER BY created_at_epoch_millis DESC")
    fun observeAll(): Flow<List<VaultItemEntity>>

    @Query("SELECT * FROM vault_items WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): VaultItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: VaultItemEntity)

    @Query("DELETE FROM vault_items WHERE id = :id")
    suspend fun deleteById(id: String)
}
