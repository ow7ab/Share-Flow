package com.example.shareflow.ui.history

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.data.apps.LogicalTransferGrouper
import com.example.shareflow.domain.model.TransferDirection
import com.example.shareflow.domain.model.TransferRecord
import com.example.shareflow.domain.model.TransferStatus
import com.example.shareflow.domain.repository.TransferHistoryRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class HistoryFilter {
    ALL,
    SENT,
    RECEIVED,
    FAILED,
    CANCELLED
}

enum class HistoryFileTypeFilter {
    ALL,
    IMAGES,
    VIDEOS,
    DOCUMENTS,
    APPS,
    ARCHIVES
}

@Immutable
data class TransferHistoryUiState(
    val isLoading: Boolean = true,
    val allRecords: List<TransferRecord> = emptyList(),
    val records: List<TransferRecord> = emptyList(),
    val selectedFilter: HistoryFilter = HistoryFilter.ALL,
    val selectedFileTypeFilter: HistoryFileTypeFilter = HistoryFileTypeFilter.ALL,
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
}

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    private val repository: TransferHistoryRepository,
    private val pageSize: Int = DEFAULT_PAGE_SIZE,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val localDeviceNameProvider: () -> String = { "This Device" }
) : ViewModel() {

    private data class QueryParams(
        val filter: HistoryFilter,
        val query: String,
        val limit: Int
    )

    private val filterState = MutableStateFlow(HistoryFilter.ALL)
    private val fileTypeFilterState = MutableStateFlow(HistoryFileTypeFilter.ALL)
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

    private val pagedRecordsFlow = queryParams
        .distinctUntilChanged()
        .flatMapLatest { params ->
            val direction = when (params.filter) {
                HistoryFilter.SENT -> TransferDirection.SENT
                HistoryFilter.RECEIVED -> TransferDirection.RECEIVED
                else -> null
            }
            val status = when (params.filter) {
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

    val uiState: StateFlow<TransferHistoryUiState> = combine(
        pagedRecordsFlow,
        repository.observeTotalCount(),
        fileTypeFilterState,
        selectedIdsState,
        errorState
    ) { (params, fetchedRaw), totalCount, fileTypeFilter, rawSelectedIds, error ->
        val hasMore = fetchedRaw.size > params.limit
        val pageSlice = if (hasMore) fetchedRaw.take(params.limit) else fetchedRaw
        val unifiedAll = LogicalTransferGrouper.unifyHistoryRecordsForDisplay(pageSlice)
        val unified = when (fileTypeFilter) {
            HistoryFileTypeFilter.ALL -> unifiedAll
            HistoryFileTypeFilter.IMAGES -> unifiedAll.filter {
                it.fileType == com.example.shareflow.domain.model.TransferFileType.IMAGE ||
                    it.mimeType.startsWith("image/", ignoreCase = true)
            }
            HistoryFileTypeFilter.VIDEOS -> unifiedAll.filter {
                it.fileType == com.example.shareflow.domain.model.TransferFileType.VIDEO ||
                    it.mimeType.startsWith("video/", ignoreCase = true)
            }
            HistoryFileTypeFilter.DOCUMENTS -> unifiedAll.filter {
                it.fileType == com.example.shareflow.domain.model.TransferFileType.DOCUMENT ||
                    it.mimeType.contains("pdf", ignoreCase = true) ||
                    it.mimeType.startsWith("text/", ignoreCase = true)
            }
            HistoryFileTypeFilter.APPS -> unifiedAll.filter { it.isApplicationPackage }
            HistoryFileTypeFilter.ARCHIVES -> unifiedAll.filter {
                it.fileType == com.example.shareflow.domain.model.TransferFileType.ARCHIVE ||
                    it.fileName.endsWith(".zip", ignoreCase = true) ||
                    it.fileName.endsWith(".rar", ignoreCase = true) ||
                    it.fileName.endsWith(".7z", ignoreCase = true)
            }
        }
        val sessionCounts = unified.groupingBy { it.sessionId }.eachCount()
        val visibleIds = unified.mapTo(HashSet(unified.size)) { it.id }
        val activeSelectedIds = if (rawSelectedIds.isEmpty()) {
            emptySet()
        } else {
            rawSelectedIds.filterTo(LinkedHashSet()) { it in visibleIds }
        }

        TransferHistoryUiState(
            isLoading = false,
            allRecords = unifiedAll,
            records = unified,
            selectedFilter = params.filter,
            selectedFileTypeFilter = fileTypeFilter,
            searchQuery = params.query,
            sessionFileCounts = sessionCounts,
            totalFilteredBytes = unified.sumOf { it.fileSizeBytes.coerceAtLeast(0L) },
            distinctSessionCount = unified.map { it.sessionId }.distinct().size,
            totalRecordCount = totalCount,
            hasMore = hasMore,
            localDeviceName = localDeviceNameProvider(),
            selectedIds = activeSelectedIds,
            errorMessage = error
        )
    }.distinctUntilChanged().flowOn(defaultDispatcher).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = TransferHistoryUiState(isLoading = true)
    )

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
