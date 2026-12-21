package com.example.shareflow.ui.files

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.example.shareflow.core.common.AppError
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.data.files.FileListPagingSource
import com.example.shareflow.data.files.FileSortAndFilter
import com.example.shareflow.domain.model.AllFilesAccessStatus
import com.example.shareflow.domain.model.DirectoryBreadcrumb
import com.example.shareflow.domain.model.FileCategory
import com.example.shareflow.domain.model.FileSortField
import com.example.shareflow.domain.model.FileSortSpec
import com.example.shareflow.domain.model.GrantedDirectory
import com.example.shareflow.domain.model.LocalFileEntry
import com.example.shareflow.domain.model.SharedStorageIndexState
import com.example.shareflow.domain.model.SortDirection
import com.example.shareflow.domain.model.StorageSummary
import com.example.shareflow.domain.repository.FileManagerRepository
import com.example.shareflow.domain.repository.StorageAnalyzerRepository
import com.example.shareflow.network.LocalSessionController
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class FileBrowseMode {
    OVERVIEW,
    CATEGORY,
    DIRECTORY
}

enum class FileViewLayout {
    LIST,
    GRID
}

enum class PendingTransferOperation {
    COPY,
    MOVE
}

@Immutable
data class CategoryCountSummary(
    val count: Int = 0,
    val totalBytes: Long = 0L
)

@Immutable
data class FileManagerUiState(
    val browseMode: FileBrowseMode = FileBrowseMode.OVERVIEW,
    val activeCategory: FileCategory? = null,
    val overviewCategoryFilter: FileCategory? = null,
    val breadcrumbs: List<DirectoryBreadcrumb> = emptyList(),
    val currentDirectoryWritable: Boolean = false,
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val sortSpec: FileSortSpec = FileSortSpec(),
    val viewLayout: FileViewLayout = FileViewLayout.LIST,
    val selectedUris: Set<String> = emptySet(),
    val visibleEntriesCount: Int = 0,
    val selectedTotalBytes: Long = 0L,
    val isLoading: Boolean = false,
    val isOperationBusy: Boolean = false,
    val isPermissionRevoked: Boolean = false,
    val errorMessage: String? = null,
    val storageSummary: StorageSummary? = null,
    val grantedDirectories: List<GrantedDirectory> = emptyList(),
    val categorySummaries: Map<FileCategory, CategoryCountSummary> = emptyMap(),
    val detailsTarget: LocalFileEntry? = null,
    val detailsSha256: String? = null,
    val isComputingSha256: Boolean = false,
    val previewTarget: LocalFileEntry? = null,
    val previewTextContent: String? = null,
    val isPreviewLoading: Boolean = false,
    val renameTarget: LocalFileEntry? = null,
    val showCreateFolderDialog: Boolean = false,
    val showSortSheet: Boolean = false,
    val showDeleteConfirm: Boolean = false,
    val deleteTargets: List<LocalFileEntry> = emptyList(),
    val pendingTransferOperation: PendingTransferOperation? = null,
    val pendingTransferTargets: List<LocalFileEntry> = emptyList(),
    val feedbackMessage: String? = null,
    val sharedStorageState: SharedStorageIndexState = SharedStorageIndexState()
) {
    val isSelectionMode: Boolean get() = selectedUris.isNotEmpty()
    val currentDirectoryUri: String? get() = breadcrumbs.lastOrNull()?.uriString
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class FileManagerViewModel(
    private val fileManagerRepository: FileManagerRepository,
    private val storageAnalyzerRepository: StorageAnalyzerRepository,
    private val sessionController: LocalSessionController,
    initialCategory: FileCategory? = null,
    private val pageSize: Int = PAGE_SIZE,
    private val prefetchDistance: Int = PREFETCH_DISTANCE,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        FileManagerUiState(
            browseMode = if (initialCategory != null) FileBrowseMode.CATEGORY else FileBrowseMode.OVERVIEW,
            activeCategory = initialCategory,
            viewLayout = if (initialCategory == FileCategory.IMAGES || initialCategory == FileCategory.VIDEOS) {
                FileViewLayout.GRID
            } else {
                FileViewLayout.LIST
            }
        )
    )
    val uiState: StateFlow<FileManagerUiState> = _uiState.asStateFlow()

    private val allAccessibleEntries = MutableStateFlow<List<LocalFileEntry>>(emptyList())
    private val directoryEntries = MutableStateFlow<List<LocalFileEntry>>(emptyList())
    private var activeRefreshJob: Job? = null
    private var activeVisibleCountJob: Job? = null

    @Volatile
    private var lastDirectSyncCompletedAtMs: Long = 0L

    /**
     * Strictly minimal filter parameters that should trigger a new [Pager].
     * Unrelated UI state changes (selection toggles, dialogs, snackbar messages, storageSummary)
     * NEVER recreate the Pager or disrupt scroll position.
     */
    private data class PagingFilterParams(
        val browseMode: FileBrowseMode,
        val effectiveCategory: FileCategory?,
        val searchQuery: String,
        val sortSpec: FileSortSpec
    )

    private data class PagingQueryKey(
        val entries: List<LocalFileEntry>,
        val query: String,
        val category: FileCategory?,
        val sortSpec: FileSortSpec,
        val sharedAccessRevision: Long
    )

    private val pagingFilterFlow: Flow<PagingFilterParams> = _uiState
        .map { state ->
            val effectiveCategory = when (state.browseMode) {
                FileBrowseMode.CATEGORY -> state.activeCategory
                FileBrowseMode.OVERVIEW -> state.overviewCategoryFilter
                FileBrowseMode.DIRECTORY -> null
            }
            PagingFilterParams(
                browseMode = state.browseMode,
                effectiveCategory = effectiveCategory,
                searchQuery = state.searchQuery,
                sortSpec = state.sortSpec
            )
        }
        .distinctUntilChanged()
        .debounce { params ->
            if (params.searchQuery.isBlank()) 0L else SEARCH_DEBOUNCE_MS
        }

    private val sharedAccessRevisionFlow: Flow<Long> = _uiState
        .map { state ->
            val s = state.sharedStorageState
            (s.permissionStatus.ordinal * 1_000_000L) +
                (s.indexedCount * 31L) +
                s.lastChangedCount
        }
        .distinctUntilChanged()

    val pagedFiles: Flow<PagingData<LocalFileEntry>> = combine(
        pagingFilterFlow,
        allAccessibleEntries,
        directoryEntries,
        sharedAccessRevisionFlow
    ) { filter, accessible, dirEntries, revision ->
        val raw = when (filter.browseMode) {
            FileBrowseMode.DIRECTORY -> dirEntries
            FileBrowseMode.CATEGORY, FileBrowseMode.OVERVIEW -> accessible
        }
        PagingQueryKey(
            entries = raw,
            query = filter.searchQuery,
            category = filter.effectiveCategory,
            sortSpec = filter.sortSpec,
            sharedAccessRevision = revision
        )
    }.distinctUntilChanged().flatMapLatest { key ->
        Pager(
            config = PagingConfig(
                pageSize = pageSize.coerceAtLeast(16),
                initialLoadSize = pageSize.coerceAtLeast(24),
                prefetchDistance = prefetchDistance.coerceAtLeast(4),
                enablePlaceholders = false
            ),
            pagingSourceFactory = {
                val filter = _uiState.value
                val useIndexedSql = filter.browseMode != FileBrowseMode.DIRECTORY &&
                    sessionController.recentFiles.value.isEmpty()
                if (useIndexedSql) {
                    fileManagerRepository.createIndexedPagingSource(
                        category = key.category,
                        searchQuery = key.query,
                        sortSpec = key.sortSpec
                    ) ?: FileListPagingSource(
                        loadAllEntries = { key.entries },
                        query = key.query,
                        categoryFilter = key.category,
                        sortSpec = key.sortSpec
                    )
                } else {
                    FileListPagingSource(
                        loadAllEntries = { key.entries },
                        query = key.query,
                        categoryFilter = key.category,
                        sortSpec = key.sortSpec
                    )
                }
            }
        ).flow
    }.cachedIn(viewModelScope)

    init {
        val warmEntries = seedFromWarmCache()
        observeSharedStorageState()
        observeStorageSummary()
        observeGrantedDirectories()
        observeSessionRecentFiles()
        observeStorageChanges()
        hydrateAndLoadCachedThenSync(hasWarmEntries = warmEntries.isNotEmpty())
    }

    private fun hydrateAndLoadCachedThenSync(hasWarmEntries: Boolean) {
        viewModelScope.launch {
            if (!hasWarmEntries) {
                // 1. Hydrate persistent Room checkpoints & immediately display any cached entries
                val hydrated = fileManagerRepository.hydratePersistentIndex()
                val persistedSnapshot = fileManagerRepository.loadPersistedIndexSnapshot()
                if (persistedSnapshot.isNotEmpty()) {
                    allAccessibleEntries.value = persistedSnapshot
                    updateCategoryAndVisibleCounts(persistedSnapshot)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            sharedStorageState = hydrated
                        )
                    }
                } else {
                    _uiState.update { it.copy(sharedStorageState = hydrated) }
                }
            }

            val hasCachedNow = allAccessibleEntries.value.isNotEmpty()
            if (hasCachedNow) {
                // 2. Refresh storage summary & run incremental background diff WITHOUT a redundant pre-sync full read.
                launch { storageAnalyzerRepository.refreshStorageSummary() }
                val changed = fileManagerRepository.syncIncrementalInBackground(forceFullRescan = false)
                lastDirectSyncCompletedAtMs = System.currentTimeMillis()
                if (changed) {
                    refreshCurrentView(silent = true)
                } else {
                    // Refresh SQL category summaries silently if not yet populated from warm cache
                    if (_uiState.value.categorySummaries.isEmpty()) {
                        refreshCurrentView(silent = true)
                    }
                }
            } else {
                // First launch with empty Room cache: perform initial load & progressive indexing.
                refreshCurrentView(silent = false)
            }
        }
    }

    private fun observeSharedStorageState() {
        viewModelScope.launch {
            var previousStatus: AllFilesAccessStatus? = null
            fileManagerRepository.observeSharedStorageState().collect { sharedState ->
                val wasFullAccess = previousStatus == AllFilesAccessStatus.GRANTED
                previousStatus = sharedState.permissionStatus
                _uiState.update { state ->
                    state.copy(sharedStorageState = sharedState)
                }
                if (wasFullAccess && !sharedState.isFullAccessActive) {
                    val curUri = _uiState.value.currentDirectoryUri
                    if (_uiState.value.browseMode == FileBrowseMode.DIRECTORY &&
                        curUri?.startsWith("file://") == true
                    ) {
                        directoryEntries.value = emptyList()
                        exitToOverview()
                    }
                    refreshCurrentView(silent = true)
                }
            }
        }
    }

    fun onAppResumed() {
        viewModelScope.launch {
            val changed = fileManagerRepository.recheckAllFilesAccessAndSync(forceRescan = false)
            if (changed) {
                refreshCurrentView(silent = true)
            }
        }
    }

    fun rescanSharedStorage(forceFullRescan: Boolean = false) {
        viewModelScope.launch {
            val hasCached = allAccessibleEntries.value.isNotEmpty()
            _uiState.update { it.copy(isLoading = !hasCached, errorMessage = null) }
            fileManagerRepository.syncIncrementalInBackground(forceFullRescan = forceFullRescan)
            lastDirectSyncCompletedAtMs = System.currentTimeMillis()
            scanAccessibleMediaInternal()
        }
    }

    fun openSharedStorageRoot(fallbackLabel: String = "Device Storage") {
        val rootUri = fileManagerRepository.getSharedStorageRootUris().firstOrNull() ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    browseMode = FileBrowseMode.DIRECTORY,
                    activeCategory = null,
                    breadcrumbs = listOf(DirectoryBreadcrumb(rootUri, fallbackLabel)),
                    currentDirectoryWritable = true,
                    selectedUris = emptySet(),
                    isLoading = true,
                    errorMessage = null,
                    isPermissionRevoked = false
                )
            }
            loadDirectoryInternal(rootUri)
        }
    }

    private fun seedFromWarmCache(): List<LocalFileEntry> {
        val cached = fileManagerRepository.getCachedMediaSnapshot().orEmpty()
        val recent = sessionController.recentFiles.value
        if (cached.isEmpty() && recent.isEmpty()) return emptyList()
        val merged = LinkedHashMap<String, LocalFileEntry>(cached.size + recent.size)
        for (entry in recent) merged[entry.uriString] = entry
        for (entry in cached) merged[entry.uriString] = entry
        val list = ArrayList(merged.values)
        allAccessibleEntries.value = list
        updateCategoryAndVisibleCounts(list)
        return list
    }

    private fun observeStorageSummary() {
        viewModelScope.launch {
            storageAnalyzerRepository.observeStorageSummary().collect { result ->
                val summary = (result as? AppResult.Success)?.data
                _uiState.update { it.copy(storageSummary = summary) }
            }
        }
    }

    private fun observeGrantedDirectories() {
        viewModelScope.launch {
            fileManagerRepository.observeGrantedDirectories().collect { dirs ->
                _uiState.update { state ->
                    val currentRoot = state.breadcrumbs.firstOrNull()?.uriString
                    val matchingDir = dirs.firstOrNull { it.treeUriString == currentRoot }
                    state.copy(
                        grantedDirectories = dirs,
                        currentDirectoryWritable = matchingDir?.canWrite ?: state.currentDirectoryWritable
                    )
                }
            }
        }
    }

    private fun observeSessionRecentFiles() {
        viewModelScope.launch {
            sessionController.recentFiles.collect { picked ->
                if (picked.isNotEmpty()) {
                    mergeIntoAccessibleIndex(picked)
                }
            }
        }
    }

    private fun observeStorageChanges() {
        viewModelScope.launch {
            // Debounce rapid MediaStore ContentObserver bursts into a single calm background sync
            fileManagerRepository.observeStorageChanges()
                .debounce(STORAGE_CHANGE_DEBOUNCE_MS)
                .collect {
                    val elapsed = System.currentTimeMillis() - lastDirectSyncCompletedAtMs
                    if (elapsed in 0 until SELF_SYNC_SUPPRESS_WINDOW_MS) {
                        return@collect
                    }
                    refreshCurrentView(silent = true)
                }
        }
    }

    fun setOverviewCategoryFilter(category: FileCategory?) {
        _uiState.update { state ->
            val next = if (state.overviewCategoryFilter == category) null else category
            val nextLayout = if (next == FileCategory.IMAGES || next == FileCategory.VIDEOS) {
                FileViewLayout.GRID
            } else {
                state.viewLayout
            }
            state.copy(
                overviewCategoryFilter = next,
                viewLayout = nextLayout
            )
        }
        updateVisibleCountForCurrentMode()
    }

    fun refreshCurrentView(silent: Boolean = false) {
        activeRefreshJob?.cancel()
        activeRefreshJob = viewModelScope.launch {
            val state = _uiState.value
            if (!silent) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null, isPermissionRevoked = false) }
            }

            // Refresh storage stats in parallel so StatFs never delays file display
            launch { storageAnalyzerRepository.refreshStorageSummary() }

            when (state.browseMode) {
                FileBrowseMode.DIRECTORY -> {
                    val targetUri = state.currentDirectoryUri
                    if (targetUri != null) {
                        loadDirectoryInternal(targetUri)
                    } else {
                        _uiState.update { it.copy(isLoading = false) }
                    }
                }

                FileBrowseMode.CATEGORY, FileBrowseMode.OVERVIEW -> {
                    scanAccessibleMediaInternal()
                }
            }
        }
    }

    fun scanAccessibleMedia() {
        viewModelScope.launch {
            val hasCached = allAccessibleEntries.value.isNotEmpty()
            _uiState.update { it.copy(isLoading = !hasCached, errorMessage = null, isPermissionRevoked = false) }
            // Prefer incremental sync without prematurely firing notifyStorageChanged() (which caused duplicate scans).
            fileManagerRepository.syncIncrementalInBackground(forceFullRescan = false)
            lastDirectSyncCompletedAtMs = System.currentTimeMillis()
            val count = scanAccessibleMediaInternal()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    feedbackMessage = "Scanned $count accessible media file(s)"
                )
            }
        }
    }

    private suspend fun scanAccessibleMediaInternal(): Int {
        val recent = sessionController.recentFiles.value
        val mediaResult = fileManagerRepository.scanAccessibleMedia()
        var mediaError: AppError? = null
        val mediaList = when (mediaResult) {
            is AppResult.Success -> mediaResult.data
            is AppResult.Failure -> {
                mediaError = mediaResult.error
                emptyList()
            }
        }

        val indexedSqlSummary = fileManagerRepository.queryIndexedCategorySummary()
        val (combinedList, summaries) = withContext(defaultDispatcher) {
            val combined: List<LocalFileEntry> = if (recent.isEmpty()) {
                mediaList
            } else {
                val merged = LinkedHashMap<String, LocalFileEntry>(recent.size + mediaList.size)
                for (item in recent) merged[item.uriString] = item
                for (item in mediaList) merged[item.uriString] = item
                ArrayList(merged.values)
            }
            val computed = if (indexedSqlSummary != null && indexedSqlSummary.values.any { it.itemCount > 0 }) {
                FileCategory.entries.associateWith { cat ->
                    val sqlUsage = indexedSqlSummary[cat]
                    val memFallback = computeCategorySummaries(combined)[cat]
                    if (sqlUsage != null && sqlUsage.itemCount >= (memFallback?.count ?: 0)) {
                        CategoryCountSummary(count = sqlUsage.itemCount, totalBytes = sqlUsage.bytesUsed)
                    } else {
                        memFallback ?: CategoryCountSummary()
                    }
                }
            } else {
                computeCategorySummaries(combined)
            }
            combined to computed
        }

        allAccessibleEntries.value = combinedList
        val currentState = _uiState.value
        val activeCategory = when (currentState.browseMode) {
            FileBrowseMode.CATEGORY -> currentState.activeCategory
            FileBrowseMode.OVERVIEW -> currentState.overviewCategoryFilter
            FileBrowseMode.DIRECTORY -> null
        }
        val visibleCount = withContext(defaultDispatcher) {
            FileSortAndFilter.countMatches(
                entries = currentPoolEntries(),
                query = currentState.searchQuery,
                categoryFilter = activeCategory
            )
        }

        val resolvedError = mediaError
        _uiState.update { state ->
            val shouldShowError = combinedList.isEmpty() && resolvedError != null
            state.copy(
                categorySummaries = summaries,
                visibleEntriesCount = visibleCount,
                isLoading = false,
                errorMessage = if (shouldShowError) resolvedError.message else null,
                isPermissionRevoked = shouldShowError && resolvedError is AppError.PermissionDenied
            )
        }
        return combinedList.size
    }

    fun onDirectoryPicked(treeUriString: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, isPermissionRevoked = false) }
            when (val reg = fileManagerRepository.registerGrantedDirectory(treeUriString)) {
                is AppResult.Success -> {
                    val dir = reg.data
                    _uiState.update {
                        it.copy(
                            browseMode = FileBrowseMode.DIRECTORY,
                            activeCategory = null,
                            breadcrumbs = listOf(DirectoryBreadcrumb(dir.treeUriString, dir.displayName)),
                            currentDirectoryWritable = dir.canWrite,
                            selectedUris = emptySet(),
                            feedbackMessage = "Folder access granted: ${dir.displayName}"
                        )
                    }
                    loadDirectoryInternal(dir.treeUriString)
                }

                is AppResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isPermissionRevoked = reg.error is AppError.PermissionDenied,
                            errorMessage = reg.error.message
                        )
                    }
                }
            }
        }
    }

    fun openGrantedDirectory(directory: GrantedDirectory) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    browseMode = FileBrowseMode.DIRECTORY,
                    activeCategory = null,
                    breadcrumbs = listOf(DirectoryBreadcrumb(directory.treeUriString, directory.displayName)),
                    currentDirectoryWritable = directory.canWrite,
                    selectedUris = emptySet(),
                    isLoading = true,
                    errorMessage = null,
                    isPermissionRevoked = !directory.isAccessible
                )
            }
            loadDirectoryInternal(directory.treeUriString)
        }
    }

    fun removeGrantedDirectory(treeUriString: String) {
        viewModelScope.launch {
            fileManagerRepository.releaseGrantedDirectory(treeUriString)
            if (_uiState.value.breadcrumbs.firstOrNull()?.uriString == treeUriString) {
                exitToOverview()
            }
        }
    }

    fun openSubfolder(folder: LocalFileEntry) {
        if (!folder.isDirectory) return
        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    browseMode = FileBrowseMode.DIRECTORY,
                    breadcrumbs = state.breadcrumbs + DirectoryBreadcrumb(folder.uriString, folder.displayName),
                    currentDirectoryWritable = folder.capabilities.canWrite || state.currentDirectoryWritable,
                    selectedUris = emptySet(),
                    isLoading = true,
                    errorMessage = null,
                    isPermissionRevoked = false
                )
            }
            loadDirectoryInternal(folder.uriString)
        }
    }

    fun navigateToBreadcrumb(index: Int) {
        val current = _uiState.value.breadcrumbs
        if (index !in current.indices) return
        val trimmed = current.take(index + 1)
        val target = trimmed.last()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    breadcrumbs = trimmed,
                    selectedUris = emptySet(),
                    isLoading = true,
                    errorMessage = null,
                    isPermissionRevoked = false
                )
            }
            loadDirectoryInternal(target.uriString)
        }
    }

    fun navigateUpDirectory(): Boolean {
        val state = _uiState.value
        if (state.browseMode != FileBrowseMode.DIRECTORY) return false
        return if (state.breadcrumbs.size > 1) {
            navigateToBreadcrumb(state.breadcrumbs.lastIndex - 1)
            true
        } else {
            exitToOverview()
            true
        }
    }

    fun exitToOverview() {
        _uiState.update {
            it.copy(
                browseMode = FileBrowseMode.OVERVIEW,
                activeCategory = null,
                breadcrumbs = emptyList(),
                selectedUris = emptySet(),
                errorMessage = null,
                isPermissionRevoked = false
            )
        }
        updateVisibleCountForCurrentMode()
    }

    fun openCategory(category: FileCategory) {
        _uiState.update {
            it.copy(
                browseMode = FileBrowseMode.CATEGORY,
                activeCategory = category,
                breadcrumbs = emptyList(),
                selectedUris = emptySet(),
                errorMessage = null,
                isPermissionRevoked = false
            )
        }
        updateVisibleCountForCurrentMode()
    }

    private suspend fun loadDirectoryInternal(directoryUriString: String) {
        when (val result = fileManagerRepository.listDirectory(directoryUriString)) {
            is AppResult.Success -> {
                directoryEntries.value = result.data
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = null,
                        isPermissionRevoked = false
                    )
                }
                updateVisibleCountForCurrentMode()
            }

            is AppResult.Failure -> {
                directoryEntries.value = emptyList()
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isPermissionRevoked = result.error is AppError.PermissionDenied,
                        errorMessage = result.error.message,
                        visibleEntriesCount = 0
                    )
                }
            }
        }
    }

    fun onFilesPicked(entries: List<LocalFileEntry>) {
        if (entries.isEmpty()) return
        sessionController.recordRecentFiles(entries)
        mergeIntoAccessibleIndex(entries)
    }

    private fun mergeIntoAccessibleIndex(entries: List<LocalFileEntry>) {
        val current = allAccessibleEntries.value
        val merged = LinkedHashMap<String, LocalFileEntry>(entries.size + current.size)
        for (entry in entries) merged[entry.uriString] = entry
        for (entry in current) merged.putIfAbsent(entry.uriString, entry)
        val updated = ArrayList(merged.values)
        allAccessibleEntries.value = updated
        updateCategoryAndVisibleCounts(updated)
    }

    // --- Search, Sort, View Layout ---

    fun setSearchActive(active: Boolean) {
        _uiState.update {
            it.copy(
                isSearchActive = active,
                searchQuery = if (active) it.searchQuery else ""
            )
        }
        scheduleVisibleCountUpdate()
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        scheduleVisibleCountUpdate()
    }

    fun toggleViewLayout() {
        _uiState.update {
            val next = if (it.viewLayout == FileViewLayout.LIST) FileViewLayout.GRID else FileViewLayout.LIST
            it.copy(viewLayout = next)
        }
    }

    fun openSortSheet(show: Boolean) {
        _uiState.update { it.copy(showSortSheet = show) }
    }

    fun updateSort(field: FileSortField, direction: SortDirection) {
        _uiState.update {
            it.copy(
                sortSpec = it.sortSpec.copy(field = field, direction = direction),
                showSortSheet = false
            )
        }
    }

    // --- Multi-Selection ---

    fun toggleSelection(uriString: String) {
        _uiState.update { state ->
            val updated = if (uriString in state.selectedUris) {
                state.selectedUris - uriString
            } else {
                state.selectedUris + uriString
            }
            state.copy(
                selectedUris = updated,
                selectedTotalBytes = computeSelectedBytes(updated)
            )
        }
    }

    fun selectAllVisible() {
        val visible = currentFilteredEntries()
        val allUris = visible.mapTo(LinkedHashSet()) { it.uriString }
        _uiState.update {
            it.copy(
                selectedUris = allUris,
                selectedTotalBytes = computeSelectedBytes(allUris)
            )
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedUris = emptySet(), selectedTotalBytes = 0L) }
    }

    fun getSelectedEntries(): List<LocalFileEntry> {
        val selected = _uiState.value.selectedUris
        if (selected.isEmpty()) return emptyList()
        return currentPoolEntries().filter { it.uriString in selected }
    }

    fun queueSelectedForShareFlowSend(): List<LocalFileEntry> {
        val selected = getSelectedEntries().filterNot { it.isDirectory }
        if (selected.isNotEmpty()) {
            sessionController.addSelectedFiles(selected)
            clearSelection()
        }
        return selected
    }

    fun queueSingleForShareFlowSend(entry: LocalFileEntry) {
        if (!entry.isDirectory) {
            sessionController.addSelectedFiles(listOf(entry))
        }
    }

    // --- Details & Preview ---

    fun openDetails(entry: LocalFileEntry) {
        _uiState.update {
            it.copy(
                detailsTarget = entry,
                detailsSha256 = null,
                isComputingSha256 = false
            )
        }
    }

    fun closeDetails() {
        _uiState.update { it.copy(detailsTarget = null, detailsSha256 = null, isComputingSha256 = false) }
    }

    fun computeDetailsSha256() {
        val target = _uiState.value.detailsTarget ?: return
        if (target.isDirectory || _uiState.value.isComputingSha256) return
        viewModelScope.launch {
            _uiState.update { it.copy(isComputingSha256 = true) }
            when (val res = fileManagerRepository.computeSha256(target.uriString)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(isComputingSha256 = false, detailsSha256 = res.data)
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(isComputingSha256 = false, feedbackMessage = res.error.message)
                }
            }
        }
    }

    fun openPreview(entry: LocalFileEntry) {
        if (entry.isDirectory) return
        _uiState.update {
            it.copy(
                previewTarget = entry,
                previewTextContent = null,
                isPreviewLoading = false
            )
        }
        if (com.example.shareflow.core.common.SafDocumentInspector.isPreviewableText(
                entry.mimeType,
                entry.displayName
            )
        ) {
            viewModelScope.launch {
                _uiState.update { it.copy(isPreviewLoading = true) }
                when (val res = fileManagerRepository.readTextPreview(entry.uriString)) {
                    is AppResult.Success -> _uiState.update {
                        it.copy(isPreviewLoading = false, previewTextContent = res.data)
                    }
                    is AppResult.Failure -> _uiState.update {
                        it.copy(isPreviewLoading = false, feedbackMessage = res.error.message)
                    }
                }
            }
        }
    }

    fun closePreview() {
        _uiState.update { it.copy(previewTarget = null, previewTextContent = null, isPreviewLoading = false) }
    }

    // --- File Operations: Create Folder, Rename, Copy, Move, Delete ---

    fun openCreateFolderDialog(show: Boolean) {
        _uiState.update { it.copy(showCreateFolderDialog = show) }
    }

    fun createFolder(folderName: String) {
        val parentUri = _uiState.value.currentDirectoryUri ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isOperationBusy = true, showCreateFolderDialog = false) }
            when (val res = fileManagerRepository.createFolder(parentUri, folderName)) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(isOperationBusy = false, feedbackMessage = "Folder created") }
                    loadDirectoryInternal(parentUri)
                }
                is AppResult.Failure -> {
                    _uiState.update { it.copy(isOperationBusy = false, feedbackMessage = res.error.message) }
                }
            }
        }
    }

    fun openRenameDialog(entry: LocalFileEntry?) {
        _uiState.update { it.copy(renameTarget = entry) }
    }

    fun renameFile(entry: LocalFileEntry, newName: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isOperationBusy = true, renameTarget = null) }
            when (val res = fileManagerRepository.renameFile(entry.uriString, newName)) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(isOperationBusy = false, feedbackMessage = "Renamed successfully") }
                    refreshCurrentView(silent = true)
                }
                is AppResult.Failure -> {
                    _uiState.update { it.copy(isOperationBusy = false, feedbackMessage = res.error.message) }
                }
            }
        }
    }

    fun requestDelete(entries: List<LocalFileEntry>) {
        if (entries.isEmpty()) return
        _uiState.update { it.copy(showDeleteConfirm = true, deleteTargets = entries) }
    }

    fun dismissDeleteConfirm() {
        _uiState.update { it.copy(showDeleteConfirm = false, deleteTargets = emptyList()) }
    }

    fun confirmDelete() {
        val targets = _uiState.value.deleteTargets
        if (targets.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(showDeleteConfirm = false, deleteTargets = emptyList(), isOperationBusy = true) }
            val uris = targets.map { it.uriString }
            when (val res = fileManagerRepository.deleteFiles(uris)) {
                is AppResult.Success -> {
                    val op = res.data
                    val deletedSet = op.succeededUris.toSet()
                    allAccessibleEntries.update { list -> list.filterNot { it.uriString in deletedSet } }
                    directoryEntries.update { list -> list.filterNot { it.uriString in deletedSet } }
                    clearSelection()
                    val msg = if (op.failedCount > 0) {
                        "${op.succeededCount} deleted, ${op.failedCount} failed"
                    } else {
                        "Deleted ${op.succeededCount} item(s)"
                    }
                    _uiState.update { it.copy(isOperationBusy = false, feedbackMessage = msg) }
                    refreshCurrentView(silent = true)
                }
                is AppResult.Failure -> {
                    _uiState.update { it.copy(isOperationBusy = false, feedbackMessage = res.error.message) }
                }
            }
        }
    }

    fun startTransferOperation(operation: PendingTransferOperation, targets: List<LocalFileEntry>) {
        if (targets.isEmpty()) return
        _uiState.update {
            it.copy(
                pendingTransferOperation = operation,
                pendingTransferTargets = targets
            )
        }
    }

    fun cancelTransferOperation() {
        _uiState.update {
            it.copy(
                pendingTransferOperation = null,
                pendingTransferTargets = emptyList()
            )
        }
    }

    fun executeTransferToDirectory(targetDirectoryUriString: String) {
        val op = _uiState.value.pendingTransferOperation ?: return
        val targets = _uiState.value.pendingTransferTargets
        if (targets.isEmpty()) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    pendingTransferOperation = null,
                    pendingTransferTargets = emptyList(),
                    isOperationBusy = true
                )
            }
            val uris = targets.map { it.uriString }
            val result = when (op) {
                PendingTransferOperation.COPY -> fileManagerRepository.copyFiles(uris, targetDirectoryUriString)
                PendingTransferOperation.MOVE -> fileManagerRepository.moveFiles(uris, targetDirectoryUriString)
            }
            when (result) {
                is AppResult.Success -> {
                    val summary = result.data
                    clearSelection()
                    val verb = if (op == PendingTransferOperation.COPY) "Copied" else "Moved"
                    val msg = if (summary.failedCount > 0) {
                        "$verb ${summary.succeededCount}, ${summary.failedCount} failed"
                    } else {
                        "$verb ${summary.succeededCount} file(s)"
                    }
                    _uiState.update { it.copy(isOperationBusy = false, feedbackMessage = msg) }
                    refreshCurrentView(silent = true)
                }
                is AppResult.Failure -> {
                    _uiState.update { it.copy(isOperationBusy = false, feedbackMessage = result.error.message) }
                }
            }
        }
    }

    fun showFeedback(message: String) {
        _uiState.update { it.copy(feedbackMessage = message) }
    }

    fun consumeFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    private fun currentPoolEntries(): List<LocalFileEntry> = when (_uiState.value.browseMode) {
        FileBrowseMode.DIRECTORY -> directoryEntries.value
        FileBrowseMode.CATEGORY, FileBrowseMode.OVERVIEW -> allAccessibleEntries.value
    }

    private fun currentFilteredEntries(): List<LocalFileEntry> {
        val state = _uiState.value
        val category = when (state.browseMode) {
            FileBrowseMode.CATEGORY -> state.activeCategory
            FileBrowseMode.OVERVIEW -> state.overviewCategoryFilter
            FileBrowseMode.DIRECTORY -> null
        }
        return FileSortAndFilter.apply(
            entries = currentPoolEntries(),
            query = state.searchQuery,
            categoryFilter = category,
            sortSpec = state.sortSpec
        )
    }

    private fun scheduleVisibleCountUpdate() {
        activeVisibleCountJob?.cancel()
        val state = _uiState.value
        val pool = currentPoolEntries()
        val category = when (state.browseMode) {
            FileBrowseMode.CATEGORY -> state.activeCategory
            FileBrowseMode.OVERVIEW -> state.overviewCategoryFilter
            FileBrowseMode.DIRECTORY -> null
        }
        val query = state.searchQuery
        if (pool.size <= SYNC_COUNT_THRESHOLD) {
            val count = FileSortAndFilter.countMatches(
                entries = pool,
                query = query,
                categoryFilter = category
            )
            _uiState.update { it.copy(visibleEntriesCount = count) }
            return
        }
        activeVisibleCountJob = viewModelScope.launch {
            val count = withContext(defaultDispatcher) {
                FileSortAndFilter.countMatches(
                    entries = pool,
                    query = query,
                    categoryFilter = category
                )
            }
            _uiState.update { it.copy(visibleEntriesCount = count) }
        }
    }

    private fun updateVisibleCountForCurrentMode() {
        activeVisibleCountJob?.cancel()
        val state = _uiState.value
        val category = when (state.browseMode) {
            FileBrowseMode.CATEGORY -> state.activeCategory
            FileBrowseMode.OVERVIEW -> state.overviewCategoryFilter
            FileBrowseMode.DIRECTORY -> null
        }
        val count = FileSortAndFilter.countMatches(
            entries = currentPoolEntries(),
            query = state.searchQuery,
            categoryFilter = category
        )
        _uiState.update { it.copy(visibleEntriesCount = count) }
    }

    private fun computeCategorySummaries(entries: List<LocalFileEntry>): Map<FileCategory, CategoryCountSummary> {
        val categories = FileCategory.entries
        val counts = IntArray(categories.size)
        val bytes = LongArray(categories.size)
        val downloadsOrdinal = FileCategory.DOWNLOADS.ordinal

        for (i in entries.indices) {
            val entry = entries[i]
            if (entry.isDirectory) continue
            val ord = entry.category.ordinal
            counts[ord]++
            bytes[ord] += entry.sizeBytes
            if (entry.isDownload && ord != downloadsOrdinal) {
                counts[downloadsOrdinal]++
                bytes[downloadsOrdinal] += entry.sizeBytes
            }
        }

        val summaries = LinkedHashMap<FileCategory, CategoryCountSummary>(categories.size)
        for (cat in categories) {
            val ord = cat.ordinal
            summaries[cat] = CategoryCountSummary(
                count = counts[ord],
                totalBytes = bytes[ord]
            )
        }
        return summaries
    }

    private fun updateCategoryAndVisibleCounts(entries: List<LocalFileEntry>) {
        val summaries = computeCategorySummaries(entries)

        val state = _uiState.value
        val activeCategory = when (state.browseMode) {
            FileBrowseMode.CATEGORY -> state.activeCategory
            FileBrowseMode.OVERVIEW -> state.overviewCategoryFilter
            FileBrowseMode.DIRECTORY -> null
        }
        val visibleCount = FileSortAndFilter.countMatches(
            entries = currentPoolEntries(),
            query = state.searchQuery,
            categoryFilter = activeCategory
        )
        _uiState.update {
            it.copy(
                categorySummaries = summaries,
                visibleEntriesCount = visibleCount
            )
        }
    }

    private fun computeSelectedBytes(uris: Set<String>): Long =
        currentPoolEntries()
            .asSequence()
            .filter { it.uriString in uris && !it.isDirectory }
            .sumOf { it.sizeBytes }

    companion object {
        const val PAGE_SIZE = 60
        const val PREFETCH_DISTANCE = 20
        const val STORAGE_CHANGE_DEBOUNCE_MS = 450L
        const val SEARCH_DEBOUNCE_MS = 120L
        private const val SELF_SYNC_SUPPRESS_WINDOW_MS = 1_200L
        private const val SYNC_COUNT_THRESHOLD = 500
    }
}
