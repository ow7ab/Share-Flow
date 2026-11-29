package com.example.shareflow.domain.repository

import com.example.shareflow.core.common.AppResult
import com.example.shareflow.domain.model.TransferDirection
import com.example.shareflow.domain.model.TransferFileType
import com.example.shareflow.domain.model.TransferRecord
import com.example.shareflow.domain.model.TransferStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Deterministic keyset pagination cursor pointing to the last loaded [TransferRecord].
 * Enables O(log N) indexed seeks without linear SQL `OFFSET` scans on large histories.
 */
data class TransferHistoryPageCursor(
    val startedAtEpochMillis: Long,
    val id: String
)

/**
 * Contract for persistent Room-backed transfer history records.
 */
interface TransferHistoryRepository {
    fun observeAllRecords(): Flow<List<TransferRecord>>

    fun observeRecentRecords(limit: Int): Flow<List<TransferRecord>> =
        observeAllRecords().map { records -> records.take(limit.coerceAtLeast(0)) }

    fun observeRecordsByDirection(direction: TransferDirection): Flow<List<TransferRecord>>

    fun observeTotalCount(): Flow<Int>

    fun observeFilteredPage(
        limit: Int,
        direction: TransferDirection? = null,
        status: TransferStatus? = null,
        searchQuery: String = ""
    ): Flow<List<TransferRecord>> = observeAllRecords().map { records ->
        val trimmed = searchQuery.trim()
        records.asSequence()
            .filter { direction == null || it.direction == direction }
            .filter { status == null || it.status == status }
            .filter { record ->
                trimmed.isEmpty() ||
                    record.resolvedDisplayName.contains(trimmed, ignoreCase = true) ||
                    record.fileName.contains(trimmed, ignoreCase = true) ||
                    (record.packageName?.contains(trimmed, ignoreCase = true) == true) ||
                    record.peerDeviceName.contains(trimmed, ignoreCase = true) ||
                    record.sessionId.contains(trimmed, ignoreCase = true)
            }
            .take(limit.coerceAtLeast(0))
            .toList()
    }

    fun observeFilteredCount(
        direction: TransferDirection? = null,
        status: TransferStatus? = null
    ): Flow<Int> = observeAllRecords().map { records ->
        records.count {
            (direction == null || it.direction == direction) &&
                (status == null || it.status == status)
        }
    }

    suspend fun getRecordsPage(limit: Int, offset: Int): List<TransferRecord> =
        observeAllRecords().first().drop(offset.coerceAtLeast(0)).take(limit.coerceAtLeast(0))

    suspend fun getRecordsPageBeforeCursor(
        cursor: TransferHistoryPageCursor,
        limit: Int,
        direction: TransferDirection? = null,
        status: TransferStatus? = null
    ): List<TransferRecord> = observeAllRecords().first()
        .asSequence()
        .filter { direction == null || it.direction == direction }
        .filter { status == null || it.status == status }
        .filter {
            it.startedAtEpochMillis < cursor.startedAtEpochMillis ||
                (it.startedAtEpochMillis == cursor.startedAtEpochMillis && it.id < cursor.id)
        }
        .take(limit.coerceAtLeast(0))
        .toList()

    suspend fun getRecordsPageByPeer(
        peerDeviceId: String,
        limit: Int,
        offset: Int = 0
    ): List<TransferRecord> = observeAllRecords().first()
        .filter { it.peerDeviceId == peerDeviceId }
        .drop(offset.coerceAtLeast(0))
        .take(limit.coerceAtLeast(0))

    suspend fun getRecordsPageByFileType(
        fileType: TransferFileType,
        limit: Int,
        offset: Int = 0
    ): List<TransferRecord> = observeAllRecords().first()
        .filter { it.fileType == fileType }
        .drop(offset.coerceAtLeast(0))
        .take(limit.coerceAtLeast(0))

    suspend fun upsertRecord(record: TransferRecord): AppResult<Unit>
    suspend fun deleteRecordById(recordId: String): AppResult<Unit>
    suspend fun pruneRecordsOlderThan(cutoffEpochMillis: Long): AppResult<Int> = AppResult.Success(0)
    suspend fun clearAllRecords(): AppResult<Unit>
}
