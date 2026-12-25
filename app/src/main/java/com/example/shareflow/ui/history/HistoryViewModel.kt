package com.example.shareflow.ui.history

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.data.apps.LogicalTransferGrouper
import com.example.shareflow.domain.model.ConnectionState
import com.example.shareflow.domain.model.TransferDirection
import com.example.shareflow.domain.model.TransferFileType
import com.example.shareflow.domain.model.TransferRecord
import com.example.shareflow.domain.model.TransferSession
import com.example.shareflow.domain.model.TransferState
import com.example.shareflow.domain.model.TransferStatus
import com.example.shareflow.domain.repository.TransferHistoryRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class HistoryFilter {
    ALL,
    COMPLETED,
    ACTIVE,
    CANCELLED,
    SENT,
    RECEIVED,
    FAILED
}

enum class HistoryFileTypeFilter {
    ALL,
    IMAGES,
    VIDEOS,
    DOCUMENTS,
    APPS,
    ARCHIVES
}

enum class HistorySortOrder {
    DATE_DESC,
    DATE_ASC,
    STATUS
}

@Immutable
data class ActiveTransferUiItem(
    val sessionId: String,
    val itemId: String,
    val displayName: String,
    val fileName: String,
    val mimeType: String,
    val fileType: TransferFileType,
    val direction: TransferDirection,
    val state: TransferState,
    val peerDeviceName: String,
    val bytesTransferred: Long,
    val totalBytes: Long,
    val progressFraction: Float,
    val speedBytesPerSec: Long,
    val estimatedRemainingSeconds: Long?,
    val fileCount: Int,
    val completedFileCount: Int,
    val isResumable: Boolean,
    val errorMessage: String?,
    val updatedAtEpochMillis: Long,
    val isApplicationPackage: Boolean,
    val packageName: String? = null,
    val iconCachePath: String? = null,
    val localUri: String? = null
) {
    val progressPercent: Int
        get() = (progressFraction * 100f).toInt().coerceIn(0, 100)
}

@Immutable
data class TransferHistoryUiState(
    val isLoading: Boolean = true,
    val allRecords: List<TransferRecord> = emptyList(),
    val records: List<TransferRecord> = emptyList(),
    val activeTransfers: List<ActiveTransferUiItem> = emptyList(),
    val failureReasonsBySessionId: Map<String, String> = emptyMap(),
    val connectionState: ConnectionState = ConnectionState.Idle,
    val selectedFilter: HistoryFilter = HistoryFilter.ALL,
    val selectedFileTypeFilter: HistoryFileTypeFilter = HistoryFileTypeFilter.ALL,
    val sortOrder: HistorySortOrder = HistorySortOrder.DATE_DESC,
    val searchQuery: String = "",
    val sessionFileCounts: Map<String, Int> = emptyMap(),
    val totalFilteredBytes: Long = 0L,
    val distinctSessionCount: Int = 0,
    val totalRecordCount: Int = 0,
    val hasMore: Boolean = false,
    val localDeviceName: String = "This Device",
    val selectedIds: Set<String> = emptySet(),
    val errorMessage: String? = null
) {
    val isSelectionMode: Boolean get() = selectedIds.isNotEmpty()
    val hasAnyItems: Boolean
        get() = totalRecordCount > 0 || allRecords.isNotEmpty() || records.isNotEmpty() || activeTransfers.isNotEmpty()
}

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    private val repository: TransferHistoryRepository,
    private val pageSize: Int = DEFAULT_PAGE_SIZE,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val activeSessionsFlow: Flow<List<TransferSession>>? = null,
    private val connectionStateFlow: Flow<ConnectionState>? = null,
    private val localDeviceNameProvider: () -> String = { "This Device" }
) : ViewModel() {

    private data class QueryParams(
        val filter: HistoryFilter,
        val query: String,
        val limit: Int
    )

    private data class UiControlParams(
        val fileTypeFilter: HistoryFileTypeFilter,
        val sortOrder: HistorySortOrder,
        val selectedIds: Set<String>,
        val errorMessage: String?
    )

    private val filterState = MutableStateFlow(HistoryFilter.ALL)
    private val fileTypeFilterState = MutableStateFlow(HistoryFileTypeFilter.ALL)
    private val sortOrderState = MutableStateFlow(HistorySortOrder.DATE_DESC)
    private val queryState = MutableStateFlow("")
    private val pageLimitState = MutableStateFlow(pageSize.coerceAtLeast(1))
    private val selectedIdsState = MutableStateFlow<Set<String>>(emptySet())
    private val errorState = MutableStateFlow<String?>(null)

    private val queryParams = combine(
        filterState,
        queryState,
        pageLimitState
    ) { filter, query, limit ->
        QueryParams(filter = filter, query = query, limit = limit)
    }

    private val uiControls = combine(
        fileTypeFilterState,
        sortOrderState,
        selectedIdsState,
        errorState
    ) { fileType, sortOrder, selectedIds, error ->
        UiControlParams(
            fileTypeFilter = fileType,
            sortOrder = sortOrder,
            selectedIds = selectedIds,
            errorMessage = error
        )
    }

    private val pagedRecordsFlow = queryParams
        .distinctUntilChanged()
        .flatMapLatest { params ->
            val direction = when (params.filter) {
                HistoryFilter.SENT -> TransferDirection.SENT
                HistoryFilter.RECEIVED -> TransferDirection.RECEIVED
                else -> null
            }
            val status = when (params.filter) {
                HistoryFilter.COMPLETED -> TransferStatus.COMPLETED_VERIFIED
                HistoryFilter.FAILED -> TransferStatus.FAILED
                HistoryFilter.CANCELLED -> TransferStatus.CANCELLED
                else -> null
            }
            // Request limit + 1 via indexed SQL query and carry params atomically with rows
            // so filter/query switches never combine new params with stale previous emissions.
            repository.observeFilteredPage(
                limit = params.limit + 1,
                direction = direction,
                status = status,
                searchQuery = params.query
            ).map { fetched -> params to fetched }
        }

    private val liveSessionsStream: Flow<List<TransferSession>> =
        activeSessionsFlow ?: flowOf(emptyList())

    private val connectionStream: Flow<ConnectionState> =
        connectionStateFlow ?: flowOf(ConnectionState.Idle)

    val uiState: StateFlow<TransferHistoryUiState> = combine(
        pagedRecordsFlow,
        repository.observeTotalCount(),
        liveSessionsStream,
        connectionStream,
        uiControls
    ) { (params, fetchedRaw), totalCount, sessions, connectionState, controls ->
        val hasMore = fetchedRaw.size > params.limit
        val pageSlice = if (hasMore) fetchedRaw.take(params.limit) else fetchedRaw
        val unifiedAll = LogicalTransferGrouper.unifyHistoryRecordsForDisplay(pageSlice)

        val failureReasons = buildFailureReasonsMap(sessions)
        val persistedSessionIdsWithTerminal = unifiedAll
            .asSequence()
            .filter {
                it.status == TransferStatus.COMPLETED_VERIFIED ||
                    it.status == TransferStatus.FAILED ||
                    it.status == TransferStatus.CANCELLED
            }
            .mapTo(HashSet()) { it.sessionId }

        val activeItems = buildVisibleActiveTransfers(
            sessions = sessions,
            persistedTerminalSessionIds = persistedSessionIdsWithTerminal,
            filter = params.filter,
            fileTypeFilter = controls.fileTypeFilter,
            searchQuery = params.query
        )
        val activeSessionIds = activeItems.mapTo(HashSet()) { it.sessionId }

        // Strictly avoid duplicating active sessions or showing non-active items in ACTIVE filter
        val statusFiltered = unifiedAll.filter { record ->
            when (params.filter) {
                HistoryFilter.ACTIVE -> {
                    val isPersistedActive = record.status == TransferStatus.QUEUED ||
                        record.status == TransferStatus.IN_PROGRESS ||
                        record.status == TransferStatus.VERIFYING
                    isPersistedActive && record.sessionId !in activeSessionIds
                }
                else -> {
                    val isSuppressedByLive = (record.status == TransferStatus.QUEUED ||
                        record.status == TransferStatus.IN_PROGRESS ||
                        record.status == TransferStatus.VERIFYING) &&
                        record.sessionId in activeSessionIds
                    !isSuppressedByLive
                }
            }
        }

        val typeFiltered = applyFileTypeFilter(statusFiltered, controls.fileTypeFilter)
        val sortedRecords = applySortOrder(typeFiltered, controls.sortOrder)

        val sessionCounts = sortedRecords.groupingBy { it.sessionId }.eachCount()
        val visibleIds = sortedRecords.mapTo(HashSet(sortedRecords.size)) { it.id }
        val activeSelectedIds = if (controls.selectedIds.isEmpty()) {
            emptySet()
        } else {
            controls.selectedIds.filterTo(LinkedHashSet()) { it in visibleIds }
        }

        val filteredBytes = sortedRecords.sumOf { it.fileSizeBytes.coerceAtLeast(0L) } +
            activeItems.sumOf { it.totalBytes.coerceAtLeast(0L) }
        val distinctSessions = buildSet(sortedRecords.size + activeItems.size) {
            sortedRecords.forEach { add(it.sessionId) }
            activeItems.forEach { add(it.sessionId) }
        }.size

        TransferHistoryUiState(
            isLoading = false,
            allRecords = unifiedAll,
            records = sortedRecords,
            activeTransfers = activeItems,
            failureReasonsBySessionId = failureReasons,
            connectionState = connectionState,
            selectedFilter = params.filter,
            selectedFileTypeFilter = controls.fileTypeFilter,
            sortOrder = controls.sortOrder,
            searchQuery = params.query,
            sessionFileCounts = sessionCounts,
            totalFilteredBytes = filteredBytes,
            distinctSessionCount = distinctSessions,
            totalRecordCount = totalCount,
            hasMore = hasMore,
            localDeviceName = localDeviceNameProvider(),
            selectedIds = activeSelectedIds,
            errorMessage = controls.errorMessage
        )
    }.distinctUntilChanged().flowOn(defaultDispatcher).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = TransferHistoryUiState(isLoading = true)
    )

    private fun buildFailureReasonsMap(sessions: List<TransferSession>): Map<String, String> {
        if (sessions.isEmpty()) return emptyMap()
        val reasons = LinkedHashMap<String, String>()
        sessions.forEach { session ->
            val reason = session.errorMessage?.takeIf { it.isNotBlank() }
                ?: session.transferItems.firstNotNullOfOrNull { it.errorMessage?.takeIf { msg -> msg.isNotBlank() } }
            if (reason != null) {
                reasons[session.sessionId] = reason
            }
        }
        return reasons
    }

    private fun buildVisibleActiveTransfers(
        sessions: List<TransferSession>,
        persistedTerminalSessionIds: Set<String>,
        filter: HistoryFilter,
        fileTypeFilter: HistoryFileTypeFilter,
        searchQuery: String
    ): List<ActiveTransferUiItem> {
        if (sessions.isEmpty() || filter == HistoryFilter.COMPLETED || filter == HistoryFilter.CANCELLED) {
            return emptyList()
        }
        val trimmedQuery = searchQuery.trim()
        return sessions
            .asSequence()
            .filter { session ->
                // Never show completed live sessions; Room owns persisted completed entries.
                if (session.state == TransferState.COMPLETED) return@filter false
                // Only keep active sessions (or recoverable failed sessions not yet persisted).
                val showAsActive = session.state.isActive ||
                    (session.state == TransferState.FAILED && session.isResumable && session.sessionId !in persistedTerminalSessionIds)
                if (!showAsActive) return@filter false
                if (filter == HistoryFilter.FAILED && session.state != TransferState.FAILED) return@filter false
                if (filter == HistoryFilter.SENT && session.direction != TransferDirection.SENT) return@filter false
                if (filter == HistoryFilter.RECEIVED && session.direction != TransferDirection.RECEIVED) return@filter false
                if (filter == HistoryFilter.ACTIVE && !session.state.isActive) return@filter false
                true
            }
            .map { session ->
                val primary = session.activeItem
                val fileName = primary?.fileName ?: session.items.firstOrNull()?.fileName ?: session.sessionId
                val displayName = primary?.appName?.takeIf { it.isNotBlank() }
                    ?: session.items.firstOrNull()?.resolvedDisplayName
                    ?: fileName
                val mimeType = primary?.mimeType ?: session.items.firstOrNull()?.mimeType ?: "application/octet-stream"
                val fileType = primary?.fileType ?: session.items.firstOrNull()?.fileType ?: TransferFileType.OTHER
                val isApp = primary?.let {
                    it.fileType == TransferFileType.APK ||
                        !it.packageName.isNullOrBlank() ||
                        it.mimeType.equals("application/vnd.android.package-archive", ignoreCase = true) ||
                        it.fileName.endsWith(".apk", ignoreCase = true)
                } ?: false
                val itemError = session.errorMessage?.takeIf { it.isNotBlank() }
                    ?: primary?.errorMessage?.takeIf { it.isNotBlank() }
                ActiveTransferUiItem(
                    sessionId = session.sessionId,
                    itemId = primary?.itemId ?: session.sessionId,
                    displayName = displayName,
                    fileName = fileName,
                    mimeType = mimeType,
                    fileType = fileType,
                    direction = session.direction,
                    state = session.state,
                    peerDeviceName = session.peer.displayName,
                    bytesTransferred = session.transferredBytes,
                    totalBytes = session.totalBytes,
                    progressFraction = session.progressFraction,
                    speedBytesPerSec = session.currentSpeedBytesPerSec,
                    estimatedRemainingSeconds = session.estimatedRemainingSeconds,
                    fileCount = session.totalFileCount.coerceAtLeast(1),
                    completedFileCount = session.completedFileCount,
                    isResumable = session.isResumable,
                    errorMessage = itemError,
                    updatedAtEpochMillis = session.updatedAtEpochMillis,
                    isApplicationPackage = isApp,
                    packageName = primary?.packageName,
                    iconCachePath = primary?.iconCachePath,
                    localUri = primary?.destinationUri ?: primary?.sourceUri
                )
            }
            .filter { item ->
                val matchesQuery = trimmedQuery.isEmpty() ||
                    item.displayName.contains(trimmedQuery, ignoreCase = true) ||
                    item.fileName.contains(trimmedQuery, ignoreCase = true) ||
                    (item.packageName?.contains(trimmedQuery, ignoreCase = true) == true) ||
                    item.peerDeviceName.contains(trimmedQuery, ignoreCase = true) ||
                    item.sessionId.contains(trimmedQuery, ignoreCase = true)
                val matchesType = when (fileTypeFilter) {
                    HistoryFileTypeFilter.ALL -> true
                    HistoryFileTypeFilter.IMAGES -> item.fileType == TransferFileType.IMAGE ||
                        item.mimeType.startsWith("image/", ignoreCase = true)
                    HistoryFileTypeFilter.VIDEOS -> item.fileType == TransferFileType.VIDEO ||
                        item.mimeType.startsWith("video/", ignoreCase = true)
                    HistoryFileTypeFilter.DOCUMENTS -> item.fileType == TransferFileType.DOCUMENT ||
                        item.mimeType.contains("pdf", ignoreCase = true) ||
                        item.mimeType.startsWith("text/", ignoreCase = true)
                    HistoryFileTypeFilter.APPS -> item.isApplicationPackage
                    HistoryFileTypeFilter.ARCHIVES -> item.fileType == TransferFileType.ARCHIVE ||
                        item.fileName.endsWith(".zip", ignoreCase = true) ||
                        item.fileName.endsWith(".rar", ignoreCase = true) ||
                        item.fileName.endsWith(".7z", ignoreCase = true)
                }
                matchesQuery && matchesType
            }
            .distinctBy { it.sessionId }
            .sortedByDescending { it.updatedAtEpochMillis }
            .toList()
    }

    private fun applyFileTypeFilter(
        records: List<TransferRecord>,
        fileTypeFilter: HistoryFileTypeFilter
    ): List<TransferRecord> = when (fileTypeFilter) {
        HistoryFileTypeFilter.ALL -> records
        HistoryFileTypeFilter.IMAGES -> records.filter {
            it.fileType == TransferFileType.IMAGE ||
                it.mimeType.startsWith("image/", ignoreCase = true)
        }
        HistoryFileTypeFilter.VIDEOS -> records.filter {
            it.fileType == TransferFileType.VIDEO ||
                it.mimeType.startsWith("video/", ignoreCase = true)
        }
        HistoryFileTypeFilter.DOCUMENTS -> records.filter {
            it.fileType == TransferFileType.DOCUMENT ||
                it.mimeType.contains("pdf", ignoreCase = true) ||
                it.mimeType.startsWith("text/", ignoreCase = true)
        }
        HistoryFileTypeFilter.APPS -> records.filter { it.isApplicationPackage }
        HistoryFileTypeFilter.ARCHIVES -> records.filter {
            it.fileType == TransferFileType.ARCHIVE ||
                it.fileName.endsWith(".zip", ignoreCase = true) ||
                it.fileName.endsWith(".rar", ignoreCase = true) ||
                it.fileName.endsWith(".7z", ignoreCase = true)
        }
    }

    private fun applySortOrder(
        records: List<TransferRecord>,
        sortOrder: HistorySortOrder
    ): List<TransferRecord> = when (sortOrder) {
        HistorySortOrder.DATE_DESC -> records.sortedByDescending {
            it.completedAtEpochMillis ?: it.startedAtEpochMillis
        }
        HistorySortOrder.DATE_ASC -> records.sortedBy {
            it.completedAtEpochMillis ?: it.startedAtEpochMillis
        }
        HistorySortOrder.STATUS -> records.sortedWith(
            compareBy<TransferRecord> { statusSortPriority(it.status) }
                .thenByDescending { it.completedAtEpochMillis ?: it.startedAtEpochMillis }
        )
    }

    private fun statusSortPriority(status: TransferStatus): Int = when (status) {
        TransferStatus.IN_PROGRESS -> 0
        TransferStatus.VERIFYING -> 1
        TransferStatus.QUEUED -> 2
        TransferStatus.FAILED -> 3
        TransferStatus.CANCELLED -> 4
        TransferStatus.COMPLETED_VERIFIED -> 5
    }

    fun selectFilter(filter: HistoryFilter) {
        if (filterState.value != filter) {
            pageLimitState.value = pageSize.coerceAtLeast(1)
            filterState.value = filter
        }
    }

    fun selectFileTypeFilter(fileTypeFilter: HistoryFileTypeFilter) {
        if (fileTypeFilterState.value != fileTypeFilter) {
            fileTypeFilterState.value = fileTypeFilter
            selectedIdsState.value = emptySet()
        }
    }

    fun selectSortOrder(sortOrder: HistorySortOrder) {
        if (sortOrderState.value != sortOrder) {
            sortOrderState.value = sortOrder
        }
    }

    fun onSearchQueryChange(query: String) {
        if (queryState.value != query) {
            pageLimitState.value = pageSize.coerceAtLeast(1)
            queryState.value = query
        }
    }

    fun loadNextPage() {
        val current = uiState.value
        if (!current.hasMore) return
        val step = pageSize.coerceAtLeast(1)
        pageLimitState.value = (pageLimitState.value + step).coerceAtMost(MAX_LOADED_ITEMS)
    }

    fun enterSelectionWith(recordId: String) {
        if (recordId.isBlank()) return
        selectedIdsState.value = selectedIdsState.value + recordId
    }

    fun toggleSelection(recordId: String) {
        if (recordId.isBlank()) return
        val current = selectedIdsState.value
        selectedIdsState.value = if (recordId in current) current - recordId else current + recordId
    }

    fun selectAllVisible() {
        val visibleIds = uiState.value.records.mapTo(LinkedHashSet()) { it.id }
        if (visibleIds.isEmpty()) {
            selectedIdsState.value = emptySet()
            return
        }
        val current = selectedIdsState.value
        selectedIdsState.value = if (visibleIds.all { it in current }) {
            emptySet()
        } else {
            visibleIds
        }
    }

    fun clearSelection() {
        if (selectedIdsState.value.isNotEmpty()) {
            selectedIdsState.value = emptySet()
        }
    }

    fun deleteSelectedRecords() {
        val targetIds = uiState.value.selectedIds.toList()
        if (targetIds.isEmpty()) return
        val snapshot = uiState.value.allRecords
        selectedIdsState.value = emptySet()
        viewModelScope.launch {
            var firstError: String? = null
            targetIds.forEach { recordId ->
                val matching = snapshot.firstOrNull { it.id == recordId }
                val result = repository.deleteRecordById(recordId)
                if (result is AppResult.Failure && firstError == null) {
                    firstError = result.error.message
                }
                if (matching != null && !matching.id.startsWith("grp_") && matching.components.size > 1) {
                    matching.components.forEach { comp ->
                        if (comp.componentId != recordId) {
                            repository.deleteRecordById(comp.componentId)
                        }
                    }
                }
            }
            errorState.value = firstError
        }
    }

    fun deleteRecord(recordId: String) {
        selectedIdsState.value = selectedIdsState.value - recordId
        viewModelScope.launch {
            val matching = uiState.value.allRecords.firstOrNull { it.id == recordId }
            val result = repository.deleteRecordById(recordId)
            // If this was a legacy pre-v5 flat split bundle consolidated at read time, also remove sibling rows
            if (matching != null && !matching.id.startsWith("grp_") && matching.components.size > 1) {
                matching.components.forEach { comp ->
                    if (comp.componentId != recordId) {
                        repository.deleteRecordById(comp.componentId)
                    }
                }
            }
            when (result) {
                is AppResult.Success -> errorState.value = null
                is AppResult.Failure -> errorState.value = result.error.message
            }
        }
    }

    /**
     * Clears persisted history log records ONLY — never deletes actual user files on storage.
     */
    fun clearHistory() {
        selectedIdsState.value = emptySet()
        viewModelScope.launch {
            when (val result = repository.clearAllRecords()) {
                is AppResult.Success -> {
                    pageLimitState.value = pageSize.coerceAtLeast(1)
                    errorState.value = null
                }
                is AppResult.Failure -> errorState.value = result.error.message
            }
        }
    }

    fun dismissError() {
        errorState.value = null
    }

    companion object {
        const val DEFAULT_PAGE_SIZE: Int = 40
        private const val MAX_LOADED_ITEMS: Int = 10_000
    }
}
