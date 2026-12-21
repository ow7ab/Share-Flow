package com.example.shareflow.data.local.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.example.shareflow.data.local.database.entity.StorageIndexMetadataEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StorageIndexMetadataDao {

    @Query("SELECT * FROM storage_index_metadata ORDER BY volume_id ASC")
    fun observeAll(): Flow<List<StorageIndexMetadataEntity>>

    @Query("SELECT * FROM storage_index_metadata ORDER BY volume_id ASC")
    suspend fun getAll(): List<StorageIndexMetadataEntity>

    @Query("SELECT * FROM storage_index_metadata WHERE volume_id = :volumeId LIMIT 1")
    suspend fun getByVolumeId(volumeId: String): StorageIndexMetadataEntity?

    @Query("SELECT * FROM storage_index_metadata WHERE source_type = :sourceType ORDER BY volume_id ASC")
    suspend fun getBySourceType(sourceType: String): List<StorageIndexMetadataEntity>

    @Query("SELECT * FROM storage_index_metadata WHERE source_type = :sourceType ORDER BY volume_id ASC")
    fun observeBySourceType(sourceType: String): Flow<List<StorageIndexMetadataEntity>>

    @Upsert
    suspend fun upsert(entity: StorageIndexMetadataEntity)

    @Upsert
    suspend fun upsertAll(entities: List<StorageIndexMetadataEntity>)

    @Query("DELETE FROM storage_index_metadata WHERE volume_id = :volumeId")
    suspend fun deleteByVolumeId(volumeId: String)

    @Query("DELETE FROM storage_index_metadata WHERE source_type = :sourceType")
    suspend fun deleteBySourceType(sourceType: String)

    @Query("DELETE FROM storage_index_metadata")
    suspend fun clearAll()
}
