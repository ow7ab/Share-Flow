package com.example.shareflow.ui.media

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.domain.model.MediaImageItem
import com.example.shareflow.media.MediaCenterRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class GallerySortOrder {
    NEWEST_FIRST,
    OLDEST_FIRST,
    LARGEST_FIRST,
    NAME_ASC
}

data class ImageGalleryUiState(
    val isLoading: Boolean = true,
    val allImages: List<MediaImageItem> = emptyList(),
    val selectedAlbum: String? = null,
    val sortOrder: GallerySortOrder = GallerySortOrder.NEWEST_FIRST,
    val selectedUris: Set<String> = emptySet(),
    val viewerIndex: Int? = null,
    val showMetadataSheet: Boolean = false,
    val isHydratingMetadata: Boolean = false,
    val pendingDeleteImage: MediaImageItem? = null,
    val pendingDeleteBatchCount: Int = 0,
    val errorMessage: String? = null,
    val statusMessage: String? = null
) {
    val isSelectionMode: Boolean
        get() = selectedUris.isNotEmpty()

    val albums: List<Pair<String, Int>>
        get() = allImages
            .groupingBy { it.albumName }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }

    val visibleImages: List<MediaImageItem>
        get() {
            val filtered = if (selectedAlbum == null) {
                allImages
            } else {
                allImages.filter { it.albumName == selectedAlbum }
            }
            return when (sortOrder) {
                GallerySortOrder.NEWEST_FIRST -> filtered.sortedByDescending { it.dateModifiedEpochMillis }
                GallerySortOrder.OLDEST_FIRST -> filtered.sortedBy { it.dateModifiedEpochMillis }
                GallerySortOrder.LARGEST_FIRST -> filtered.sortedByDescending { it.sizeBytes }
                GallerySortOrder.NAME_ASC -> filtered.sortedBy { it.displayName.lowercase() }
            }
        }

    val currentViewerImage: MediaImageItem?
        get() = viewerIndex?.let { visibleImages.getOrNull(it) }

    val selectedImages: List<MediaImageItem>
        get() = if (selectedUris.isEmpty()) emptyList() else allImages.filter { it.uriString in selectedUris }
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class ImageGalleryViewModel(
    private val mediaCenterRepository: MediaCenterRepository
) : ViewModel() {

    private val pickedUris = linkedSetOf<String>()
    private val _uiState = MutableStateFlow(ImageGalleryUiState())
    val uiState: StateFlow<ImageGalleryUiState> = _uiState.asStateFlow()

    private var refreshJob: Job? = null
    private var detailsJob: Job? = null
    private var observerJob: Job? = null

    val pagedVisibleImages: Flow<PagingData<MediaImageItem>> = _uiState
        .map { state -> Triple(state.allImages, state.selectedAlbum, state.sortOrder) }
        .distinctUntilChanged()
        .flatMapLatest {
            mediaCenterRepository.createImagePagerFlow(
                itemsProvider = { _uiState.value.visibleImages }
            )
        }
        .cachedIn(viewModelScope)

    init {
        refresh()
        observeMediaChanges()
    }

    private fun observeMediaChanges() {
        observerJob?.cancel()
        observerJob = viewModelScope.launch {
            mediaCenterRepository.observeMediaStoreChanges()
                .debounce(MEDIA_OBSERVER_DEBOUNCE_MS)
                .collect {
                    if (!_uiState.value.isLoading && !_uiState.value.isSelectionMode) {
                        refresh(silent = true)
                    }
                }
        }
    }

    fun refresh(silent: Boolean = false) {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            }
            when (val res = mediaCenterRepository.loadImages(extraUris = pickedUris.toList())) {
                is AppResult.Success -> {
                    _uiState.update { state ->
                        val nextSelectedAlbum = state.selectedAlbum?.takeIf { album ->
                            res.data.any { it.albumName == album }
                        }
                        val validUris = res.data.mapTo(HashSet()) { it.uriString }
                        val nextSelected = state.selectedUris.filterTo(LinkedHashSet()) { it in validUris }
                        val nextViewerIdx = state.viewerIndex?.let { idx ->
                            val maxSize = if (nextSelectedAlbum == null) {
                                res.data.size
                            } else {
                                res.data.count { it.albumName == nextSelectedAlbum }
                            }
                            if (maxSize == 0) null else idx.coerceIn(0, maxSize - 1)
                        }
                        state.copy(
                            isLoading = false,
                            allImages = res.data,
                            selectedAlbum = nextSelectedAlbum,
                            selectedUris = nextSelected,
                            viewerIndex = nextViewerIdx,
                            errorMessage = null
                        )
                    }
                }
                is AppResult.Failure -> {
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = res.error.message)
                    }
                }
            }
        }
    }

    fun addPickedUris(uris: List<String>) {
        if (uris.isEmpty()) return
        pickedUris.addAll(uris.filter { it.isNotBlank() })
        refresh()
    }

    fun selectAlbum(album: String?) {
        _uiState.update {
            it.copy(
                selectedAlbum = album,
                viewerIndex = null,
                showMetadataSheet = false
            )
        }
    }

    fun setSortOrder(order: GallerySortOrder) {
        _uiState.update {
            it.copy(
                sortOrder = order,
                viewerIndex = null,
                showMetadataSheet = false
            )
        }
    }

    fun toggleSelection(uriString: String) {
        _uiState.update { state ->
            val updated = if (uriString in state.selectedUris) {
                state.selectedUris - uriString
            } else {
                state.selectedUris + uriString
            }
            state.copy(selectedUris = updated)
        }
    }

    fun selectAllVisible() {
        val visibleUris = _uiState.value.visibleImages.mapTo(LinkedHashSet()) { it.uriString }
        _uiState.update { it.copy(selectedUris = visibleUris) }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedUris = emptySet(), pendingDeleteBatchCount = 0) }
    }

    fun openViewer(index: Int) {
        val visible = _uiState.value.visibleImages
        if (index !in visible.indices) return
        _uiState.update { it.copy(viewerIndex = index, showMetadataSheet = false) }
        hydrateImageIfNeeded(visible[index])
    }

    fun updateViewerPage(index: Int) {
        val visible = _uiState.value.visibleImages
        if (index in visible.indices) {
            _uiState.update { it.copy(viewerIndex = index) }
            if (_uiState.value.showMetadataSheet) {
                hydrateImageIfNeeded(visible[index])
            }
        }
    }

    fun closeViewer() {
        detailsJob?.cancel()
        _uiState.update {
            it.copy(
                viewerIndex = null,
                showMetadataSheet = false,
                isHydratingMetadata = false
            )
        }
    }

    fun toggleMetadataSheet(show: Boolean) {
        _uiState.update { it.copy(showMetadataSheet = show) }
        if (show) {
            _uiState.value.currentViewerImage?.let(::hydrateImageIfNeeded)
        }
    }

    private fun hydrateImageIfNeeded(image: MediaImageItem) {
        if (image.cameraModel != null && image.widthPx > 0 && image.heightPx > 0) return
        detailsJob?.cancel()
        detailsJob = viewModelScope.launch {
            _uiState.update { it.copy(isHydratingMetadata = true) }
            val hydrated = runCatching {
                mediaCenterRepository.hydrateImageDetails(image)
            }.getOrDefault(image)
            _uiState.update { state ->
                val updatedList = state.allImages.map { existing ->
                    if (existing.uriString == hydrated.uriString) hydrated else existing
                }
                state.copy(allImages = updatedList, isHydratingMetadata = false)
            }
        }
    }

    fun requestDelete(image: MediaImageItem) {
        _uiState.update { it.copy(pendingDeleteImage = image, pendingDeleteBatchCount = 0) }
    }

    fun requestDeleteSelected() {
        val selected = _uiState.value.selectedImages
        if (selected.isEmpty()) return
        if (selected.size == 1) {
            requestDelete(selected.first())
        } else {
            _uiState.update {
                it.copy(pendingDeleteImage = selected.first(), pendingDeleteBatchCount = selected.size)
            }
        }
    }

    fun dismissDelete() {
        _uiState.update { it.copy(pendingDeleteImage = null, pendingDeleteBatchCount = 0) }
    }

    fun confirmDelete() {
        val stateSnapshot = _uiState.value
        val targets = if (stateSnapshot.pendingDeleteBatchCount > 1 && stateSnapshot.selectedImages.isNotEmpty()) {
            stateSnapshot.selectedImages
        } else {
            listOfNotNull(stateSnapshot.pendingDeleteImage)
        }
        if (targets.isEmpty()) return
        _uiState.update { it.copy(pendingDeleteImage = null, pendingDeleteBatchCount = 0) }

        viewModelScope.launch {
            var deletedCount = 0
            val deletedUris = HashSet<String>()
            var lastFailure: String? = null
            for (target in targets) {
                when (val res = mediaCenterRepository.deleteMediaUri(target.uriString)) {
                    is AppResult.Success -> {
                        if (res.data.succeededCount > 0) {
                            deletedCount++
                            deletedUris.add(target.uriString)
                            pickedUris.remove(target.uriString)
                        } else {
                            lastFailure = res.data.failures.firstOrNull()?.reason
                                ?: "Provider declined deletion for ${target.displayName}"
                        }
                    }
                    is AppResult.Failure -> {
                        lastFailure = res.error.message
                    }
                }
            }
            _uiState.update { state ->
                val remaining = state.allImages.filterNot { it.uriString in deletedUris }
                val nextVisible = if (state.selectedAlbum == null) {
                    remaining
                } else {
                    remaining.filter { it.albumName == state.selectedAlbum }
                }
                val nextViewerIdx = state.viewerIndex?.let { idx ->
                    if (nextVisible.isEmpty()) null else idx.coerceAtMost(nextVisible.lastIndex)
                }
                val nextSelected = state.selectedUris.filterNotTo(LinkedHashSet()) { it in deletedUris }
                val msg = when {
                    targets.size == 1 && deletedCount == 1 -> "Deleted ${targets.first().displayName}"
                    deletedCount > 0 && lastFailure == null -> "Deleted $deletedCount photos"
                    deletedCount > 0 -> "Deleted $deletedCount of ${targets.size} photos"
                    else -> lastFailure ?: "Could not delete selected photo(s)"
                }
                state.copy(
                    allImages = remaining,
                    selectedUris = nextSelected,
                    viewerIndex = nextViewerIdx,
                    showMetadataSheet = false,
                    statusMessage = msg
                )
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        refreshJob?.cancel()
        detailsJob?.cancel()
        observerJob?.cancel()
    }

    companion object {
        private const val MEDIA_OBSERVER_DEBOUNCE_MS = 500L
    }
}
