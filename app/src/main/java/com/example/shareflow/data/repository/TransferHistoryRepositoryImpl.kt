package com.example.shareflow.data.repository

import com.example.shareflow.core.common.AppError
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.core.common.DispatcherProvider
import com.example.shareflow.data.local.database.dao.TransferHistoryDao
import com.example.shareflow.data.local.database.entity.toDomain
import com.example.shareflow.data.local.database.entity.toEntity
import com.example.shareflow.domain.model.TransferDirection
import com.example.shareflow.domain.model.TransferFileType
import com.example.shareflow.domain.model.TransferRecord
import com.example.shareflow.domain.model.TransferStatus
import com.example.shareflow.domain.repository.TransferHistoryPageCursor
import com.example.shareflow.domain.repository.TransferHistoryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class TransferHistoryRepositoryImpl(
    private val dao: TransferHistoryDao,
    private val dispatchers: DispatcherProvider
) : TransferHistoryRepository {

    override fun observeAllRecords(): Flow<List<TransferRecord>> =
        dao.observeAllWithComponents().map { entities -> entities.map { it.toDomain() } }

    override fun observeRecentRecords(limit: Int): Flow<List<TransferRecord>> =
        dao.observeRecentWithComponents(limit.coerceAtLeast(0)).map { entities -> entities.map { it.toDomain() } }

    override fun observeRecordsByDirection(direction: TransferDirection): Flow<List<TransferRecord>> =
        dao.observeByDirectionWithComponents(direction.name).map { entities -> entities.map { it.toDomain() } }

    override fun observeTotalCount(): Flow<Int> = dao.observeCount()

    override fun observeFilteredPage(
        limit: Int,
        direction: TransferDirection?,
        status: TransferStatus?,
        searchQuery: String
    ): Flow<List<TransferRecord>> {
        val safeLimit = limit.coerceAtLeast(0)
        val trimmedQuery = searchQuery.trim()
        val sourceFlow = when {
            trimmedQuery.isNotEmpty() -> dao.observeSearchPageWithComponents(
                queryPattern = "%${escapeLikeWildcards(trimmedQuery)}%",
                direction = direction?.name,
                status = status?.name,
                limit = safeLimit
            )
            direction != null && status == null -> dao.observeRecentByDirectionWithComponents(
                direction = direction.name,
                limit = safeLimit
            )
            status != null && direction == null -> dao.observeRecentByStatusWithComponents(
                status = status.name,
                limit = safeLimit
            )
            direction == null && status == null -> dao.observeRecentWithComponents(safeLimit)
            else -> dao.observeSearchPageWithComponents(
                queryPattern = "%",
                direction = direction?.name,
                status = status?.name,
                limit = safeLimit
            )
        }
        return sourceFlow.map { entities -> entities.map { it.toDomain() } }
    }

    override fun observeFilteredCount(
        direction: TransferDirection?,
        status: TransferStatus?
    ): Flow<Int> = when {
        direction != null && status == null -> dao.observeCountByDirection(direction.name)
        status != null && direction == null -> dao.observeCountByStatus(status.name)
        direction != null && status != null -> dao.observeCountFiltered(direction.name, status.name)
        else -> dao.observeCount()
    }

    override suspend fun getRecordsPage(limit: Int, offset: Int): List<TransferRecord> =
        withContext(dispatchers.io) {
            runCatching {
                dao.getPageWithComponents(
                    limit = limit.coerceAtLeast(0),
                    offset = offset.coerceAtLeast(0)
                ).map { it.toDomain() }
            }.onFailure { if (it is CancellationException) throw it }
                .getOrDefault(emptyList())
        }

    override suspend fun getRecordsPageBeforeCursor(
        cursor: TransferHistoryPageCursor,
        limit: Int,
        direction: TransferDirection?,
        status: TransferStatus?
    ): List<TransferRecord> = withContext(dispatchers.io) {
        val safeLimit = limit.coerceAtLeast(0)
        if (safeLimit == 0) return@withContext emptyList()
        runCatching {
            val rows = when {
                direction != null && status == null -> dao.getPageByDirectionBeforeCursorWithComponents(
                    direction = direction.name,
                    cursorTimestamp = cursor.startedAtEpochMillis,
                    cursorId = cursor.id,
                    limit = safeLimit
                )
                status != null && direction == null -> dao.getPageByStatusBeforeCursorWithComponents(
                    status = status.name,
                    cursorTimestamp = cursor.startedAtEpochMillis,
                    cursorId = cursor.id,
                    limit = safeLimit
                )
                direction != null && status != null -> dao.getPageFilteredBeforeCursorWithComponents(
                    direction = direction.name,
                    status = status.name,
                    cursorTimestamp = cursor.startedAtEpochMillis,
                    cursorId = cursor.id,
                    limit = safeLimit
                )
                else -> dao.getPageBeforeCursorWithComponents(
                    cursorTimestamp = cursor.startedAtEpochMillis,
                    cursorId = cursor.id,
                    limit = safeLimit
                )
            }
            rows.map { it.toDomain() }
        }.onFailure { if (it is CancellationException) throw it }
            .getOrDefault(emptyList())
    }

    override suspend fun getRecordsPageByPeer(
        peerDeviceId: String,
        limit: Int,
        offset: Int
    ): List<TransferRecord> = withContext(dispatchers.io) {
        runCatching {
            dao.getPageByPeerWithComponents(
                peerDeviceId = peerDeviceId,
                limit = limit.coerceAtLeast(0),
                offset = offset.coerceAtLeast(0)
            ).map { it.toDomain() }
        }.onFailure { if (it is CancellationException) throw it }
            .getOrDefault(emptyList())
    }

    override suspend fun getRecordsPageByFileType(
        fileType: TransferFileType,
        limit: Int,
        offset: Int
    ): List<TransferRecord> = withContext(dispatchers.io) {
        runCatching {
            dao.getPageByFileTypeWithComponents(
                fileType = fileType.name,
                limit = limit.coerceAtLeast(0),
                offset = offset.coerceAtLeast(0)
            ).map { it.toDomain() }
        }.onFailure { if (it is CancellationException) throw it }
            .getOrDefault(emptyList())
    }

    private fun escapeLikeWildcards(raw: String): String = raw
        .replace("\\", "\\\\")
        .replace("%", "\\%")
        .replace("_", "\\_")

    override suspend fun upsertRecord(record: TransferRecord): AppResult<Unit> =
        withContext(dispatchers.io) {
            runCatching {
                if (record.components.isNotEmpty()) {
                    dao.upsertWithComponents(
                        entity = record.toEntity(),
                        components = record.components.map { it.toEntity() }
                    )
                } else {
                    dao.upsert(record.toEntity())
                }
            }.onFailure { if (it is CancellationException) throw it }
                .fold(
                    onSuccess = { AppResult.Success(Unit) },
                    onFailure = { AppResult.Failure(AppError.Storage("Failed to save transfer record", it)) }
                )
        }

    override suspend fun deleteRecordById(recordId: String): AppResult<Unit> =
        withContext(dispatchers.io) {
            runCatching {
                dao.deleteById(recordId)
            }.onFailure { if (it is CancellationException) throw it }
                .fold(
                    onSuccess = { AppResult.Success(Unit) },
                    onFailure = { AppResult.Failure(AppError.Storage("Failed to delete transfer record", it)) }
                )
        }

    override suspend fun pruneRecordsOlderThan(cutoffEpochMillis: Long): AppResult<Int> =
        withContext(dispatchers.io) {
            runCatching {
                dao.deleteOlderThan(cutoffEpochMillis)
            }.onFailure { if (it is CancellationException) throw it }
                .fold(
                    onSuccess = { AppResult.Success(it) },
                    onFailure = { AppResult.Failure(AppError.Storage("Failed to prune expired transfer history", it)) }
                )
        }

    override suspend fun clearAllRecords(): AppResult<Unit> =
        withContext(dispatchers.io) {
            runCatching {
                dao.deleteAll()
            }.onFailure { if (it is CancellationException) throw it }
                .fold(
                    onSuccess = { AppResult.Success(Unit) },
                    onFailure = { AppResult.Failure(AppError.Storage("Failed to clear transfer history", it)) }
                )
        }
}
