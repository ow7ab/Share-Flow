package com.example.shareflow.ui.utilities

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.core.common.ShareFlowFormatters
import com.example.shareflow.core.designsystem.components.ConfirmationDialog
import com.example.shareflow.core.designsystem.components.EmptyState
import com.example.shareflow.core.designsystem.components.ErrorState
import com.example.shareflow.core.designsystem.components.LoadingState
import com.example.shareflow.core.designsystem.components.SFSnackbar
import com.example.shareflow.core.designsystem.components.ShareFlowChipDefaults
import com.example.shareflow.core.designsystem.components.ShareFlowTopBar
import com.example.shareflow.core.designsystem.theme.ShareFlowDesign
import com.example.shareflow.core.designsystem.theme.ShareFlowMonoStyle
import com.example.shareflow.core.di.LocalAppContainer
import com.example.shareflow.core.di.shareFlowViewModelFactory
import com.example.shareflow.domain.model.FileCategory
import com.example.shareflow.domain.model.LocalFileEntry
import com.example.shareflow.domain.repository.FileManagerRepository
import com.example.shareflow.ui.files.FileSharesheetHelper
import com.example.shareflow.utilities.UtilitiesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LargeFileThreshold(val bytes: Long) {
    ALL(0L),
    MB_10(10L * 1024L * 1024L),
    MB_50(50L * 1024L * 1024L),
    MB_100(100L * 1024L * 1024L)
}

enum class LargeFileSortOrder {
    SIZE_DESC,
    DATE_DESC,
    NAME_ASC
}

data class LargeFilesUiState(
    val isLoading: Boolean = true,
    val threshold: LargeFileThreshold = LargeFileThreshold.MB_10,
    val categoryFilter: FileCategory? = null,
    val sortOrder: LargeFileSortOrder = LargeFileSortOrder.SIZE_DESC,
    val files: List<LocalFileEntry> = emptyList(),
    val favoriteUris: Set<String> = emptySet(),
    val selectedUris: Set<String> = emptySet(),
    val errorMessage: String? = null
) {
    val isSelectionMode: Boolean get() = selectedUris.isNotEmpty()
    val selectedFiles: List<LocalFileEntry>
        get() = if (selectedUris.isEmpty()) emptyList() else files.filter { it.uriString in selectedUris }
    val selectedTotalBytes: Long
        get() = selectedFiles.sumOf { it.sizeBytes.coerceAtLeast(0L) }
    val allVisibleSelected: Boolean
        get() = files.isNotEmpty() && files.all { it.uriString in selectedUris }
}

class LargeFilesViewModel(
    private val utilitiesRepository: UtilitiesRepository,
    private val fileManagerRepository: FileManagerRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(LargeFilesUiState())
    val uiState: StateFlow<LargeFilesUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            utilitiesRepository.observeFavoriteUris().collectLatest { uris ->
                _uiState.update { it.copy(favoriteUris = uris) }
            }
        }
        refresh()
    }

    fun setThreshold(threshold: LargeFileThreshold) {
        _uiState.update { it.copy(threshold = threshold, selectedUris = emptySet()) }
        refresh()
    }

    fun setCategory(category: FileCategory?) {
        _uiState.update { it.copy(categoryFilter = category, selectedUris = emptySet()) }
        refresh()
    }

    fun setSortOrder(sortOrder: LargeFileSortOrder) {
        _uiState.update { state ->
            state.copy(
                sortOrder = sortOrder,
                files = sortEntries(state.files, sortOrder)
            )
        }
    }

    private fun sortEntries(entries: List<LocalFileEntry>, sortOrder: LargeFileSortOrder): List<LocalFileEntry> {
        return when (sortOrder) {
            LargeFileSortOrder.SIZE_DESC -> entries.sortedByDescending { it.sizeBytes }
            LargeFileSortOrder.DATE_DESC -> entries.sortedByDescending { it.lastModifiedEpochMillis }
            LargeFileSortOrder.NAME_ASC -> entries.sortedBy { it.displayName.lowercase() }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val state = _uiState.value
            val loaded = sortEntries(
                utilitiesRepository.loadLargeFiles(
                    minSizeBytes = state.threshold.bytes,
                    categoryFilter = state.categoryFilter
                ),
                state.sortOrder
            )
            val validUris = loaded.mapTo(HashSet(loaded.size)) { it.uriString }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    files = loaded,
                    selectedUris = it.selectedUris.intersect(validUris)
                )
            }
        }
    }

    fun toggleFavorite(entry: LocalFileEntry) {
        viewModelScope.launch {
            utilitiesRepository.toggleFavorite(entry)
        }
    }

    fun enterSelectionWith(uriString: String) {
        _uiState.update { it.copy(selectedUris = it.selectedUris + uriString) }
    }

    fun toggleSelection(uriString: String) {
        _uiState.update { state ->
            val next = if (uriString in state.selectedUris) {
                state.selectedUris - uriString
            } else {
                state.selectedUris + uriString
            }
            state.copy(selectedUris = next)
        }
    }

    fun selectAllVisible() {
        _uiState.update { state ->
            if (state.files.isEmpty()) return@update state
            val allSelected = state.files.all { it.uriString in state.selectedUris }
            val next = if (allSelected) {
                emptySet()
            } else {
                state.files.mapTo(LinkedHashSet(state.files.size)) { it.uriString }
            }
            state.copy(selectedUris = next)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedUris = emptySet()) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun deleteFileConfirmed(entry: LocalFileEntry) {
        deleteFilesConfirmed(listOf(entry))
    }

    fun deleteFilesConfirmed(entries: List<LocalFileEntry>) {
        if (entries.isEmpty()) return
        viewModelScope.launch {
            when (val res = fileManagerRepository.deleteFiles(entries.map { it.uriString })) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(selectedUris = emptySet()) }
                    refresh()
                }
                is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.message) }
            }
        }
    }
}

@Composable
fun LargeFilesScreen(
    onNavigateBack: () -> Unit,
    onNavigateToSend: () -> Unit,
    modifier: Modifier = Modifier
) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val locale = ShareFlowDesign.locale
    val shareChooserTitle = stringResource(R.string.files_share_chooser_title)
    val shareUnavailableMsg = stringResource(R.string.large_files_share_unavailable)
    val locationUnavailableFmt = stringResource(R.string.large_files_open_location_unavailable_format)
    val locationUnknownMsg = stringResource(R.string.large_files_open_location_unknown)

    val viewModel: LargeFilesViewModel = viewModel(
        factory = shareFlowViewModelFactory {
            LargeFilesViewModel(
                utilitiesRepository = container.utilitiesRepository,
                fileManagerRepository = container.fileManagerRepository
            )
        }
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val openOriginalLocation: (LocalFileEntry) -> Unit = { entry ->
        val result = FileSharesheetHelper.openFileLocation(context, entry)
        if (!result.opened) {
            val msg = if (!result.displayPath.isNullOrBlank()) {
                String.format(locale, locationUnavailableFmt, result.displayPath)
            } else {
                locationUnknownMsg
            }
            scope.launch { snackbarHostState.showSnackbar(msg) }
        }
    }

    LargeFilesContent(
        uiState = uiState,
        onNavigateBack = onNavigateBack,
        onThresholdSelected = viewModel::setThreshold,
        onCategorySelected = viewModel::setCategory,
        onSortOrderSelected = viewModel::setSortOrder,
        onToggleFavorite = viewModel::toggleFavorite,
        onSendFiles = { entries ->
            if (entries.isNotEmpty()) {
                container.localSessionController.addSelectedFiles(entries)
                viewModel.clearSelection()
                onNavigateToSend()
            }
        },
        onShareSelected = { entries ->
            if (entries.isEmpty() || !FileSharesheetHelper.shareFiles(context, entries, shareChooserTitle)) {
                scope.launch { snackbarHostState.showSnackbar(shareUnavailableMsg) }
            }
        },
        onOpenFileLocation = openOriginalLocation,
        onDeleteFiles = viewModel::deleteFilesConfirmed,
        onEnterSelection = viewModel::enterSelectionWith,
        onToggleSelection = viewModel::toggleSelection,
        onSelectAll = viewModel::selectAllVisible,
        onClearSelection = viewModel::clearSelection,
        onDismissError = viewModel::dismissError,
        snackbarHostState = snackbarHostState,
        modifier = modifier
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LargeFilesContent(
    uiState: LargeFilesUiState,
    onNavigateBack: () -> Unit,
    onThresholdSelected: (LargeFileThreshold) -> Unit = {},
    onCategorySelected: (FileCategory?) -> Unit = {},
    onSortOrderSelected: (LargeFileSortOrder) -> Unit = {},
    onToggleFavorite: (LocalFileEntry) -> Unit = {},
    onSendFiles: (List<LocalFileEntry>) -> Unit = {},
    onShareSelected: (List<LocalFileEntry>) -> Unit = {},
    onOpenFileLocation: (LocalFileEntry) -> Unit = {},
    onDeleteFiles: (List<LocalFileEntry>) -> Unit = {},
    onEnterSelection: (String) -> Unit = {},
    onToggleSelection: (String) -> Unit = {},
    onSelectAll: () -> Unit = {},
    onClearSelection: () -> Unit = {},
    onDismissError: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    modifier: Modifier = Modifier
) {
    val spacing = ShareFlowDesign.spacing
    val locale = ShareFlowDesign.locale
    val haptic = LocalHapticFeedback.current
    var pendingDeleteSingle by remember { mutableStateOf<LocalFileEntry?>(null) }
    var showDeleteSelectedDialog by rememberSaveable { mutableStateOf(false) }

    val selectedFiles = remember(uiState.files, uiState.selectedUris) {
        if (uiState.selectedUris.isEmpty()) emptyList()
        else uiState.files.filter { it.uriString in uiState.selectedUris }
    }
    val selectedTotalBytes = remember(selectedFiles) {
        selectedFiles.sumOf { it.sizeBytes.coerceAtLeast(0L) }
    }
    val singleSelectedFile = selectedFiles.singleOrNull()

    BackHandler(enabled = uiState.isSelectionMode) {
        onClearSelection()
    }

    pendingDeleteSingle?.let { target ->
        ConfirmationDialog(
            title = stringResource(R.string.large_files_delete_confirm_title),
            body = stringResource(
                R.string.large_files_delete_confirm_body,
                target.displayName,
                ShareFlowFormatters.formatBytes(target.sizeBytes, locale)
            ),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = {
                pendingDeleteSingle = null
                onDeleteFiles(listOf(target))
            },
            onDismiss = { pendingDeleteSingle = null },
            isDestructive = true,
            confirmTestTag = "large_files_confirm_delete_button"
        )
    }

    if (showDeleteSelectedDialog && selectedFiles.isNotEmpty()) {
        ConfirmationDialog(
            title = stringResource(R.string.large_files_delete_selected_title),
            body = stringResource(
                R.string.large_files_delete_selected_body,
                selectedFiles.size,
                ShareFlowFormatters.formatBytes(selectedTotalBytes, locale)
            ),
            confirmLabel = stringResource(R.string.large_files_delete_selected_action),
            onConfirm = {
                showDeleteSelectedDialog = false
                onDeleteFiles(selectedFiles)
            },
            onDismiss = { showDeleteSelectedDialog = false },
            isDestructive = true,
            confirmTestTag = "large_files_confirm_delete_selected_button"
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                SFSnackbar(snackbarData = data)
            }
        },
        topBar = {
            ShareFlowTopBar(
                title = stringResource(R.string.large_files_title),
                onNavigateBack = {
                    if (uiState.isSelectionMode) onClearSelection() else onNavigateBack()
                },
                actions = {
                    if (uiState.files.isNotEmpty() && !uiState.isSelectionMode) {
                        TextButton(
                            onClick = onSelectAll,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("large_files_select_mode_button")
                        ) {
                            Text(text = stringResource(R.string.large_files_select_action))
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = spacing.maxContentWidth)
                    .testTag("large_files_screen"),
                contentPadding = PaddingValues(
                    horizontal = spacing.screenHorizontal,
                    vertical = spacing.md
                ),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                if (uiState.isSelectionMode) {
                    item(key = "large_files_selection_bar", contentType = "selection_bar") {
                        Surface(
                            shape = ShareFlowDesign.shapes.card,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("large_files_selection_bar")
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    IconButton(
                                        onClick = onClearSelection,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("large_files_exit_selection_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = stringResource(R.string.large_files_exit_selection_cd),
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    Text(
                                        text = stringResource(
                                            R.string.large_files_selected_count_size_format,
                                            selectedFiles.size,
                                            ShareFlowFormatters.formatBytes(selectedTotalBytes, locale)
                                        ),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("large_files_selected_count_text")
                                    )
                                    TextButton(
                                        onClick = onSelectAll,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("large_files_select_all_button")
                                    ) {
                                        Text(
                                            text = stringResource(
                                                if (uiState.allVisibleSelected) {
                                                    R.string.large_files_deselect_all_action
                                                } else {
                                                    R.string.large_files_select_all_action
                                                }
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (selectedFiles.isNotEmpty()) {
                                        IconButton(
                                            onClick = { onSendFiles(selectedFiles) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("large_files_send_selected_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Send,
                                                contentDescription = stringResource(R.string.large_files_send_action),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(
                                            onClick = { onShareSelected(selectedFiles) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("large_files_share_selected_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Share,
                                                contentDescription = stringResource(R.string.large_files_share_selected_action),
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                    if (singleSelectedFile != null) {
                                        IconButton(
                                            onClick = { onOpenFileLocation(singleSelectedFile) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("large_files_open_location_selected_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.FolderOpen,
                                                contentDescription = stringResource(R.string.large_files_open_location_action),
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { showDeleteSelectedDialog = true },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("large_files_delete_selected_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = stringResource(R.string.large_files_delete_selected_action),
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "large_thresholds") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        LargeFileThreshold.entries.forEach { threshold ->
                            val labelRes = when (threshold) {
                                LargeFileThreshold.ALL -> R.string.large_files_threshold_all
                                LargeFileThreshold.MB_10 -> R.string.large_files_threshold_10mb
                                LargeFileThreshold.MB_50 -> R.string.large_files_threshold_50mb
                                LargeFileThreshold.MB_100 -> R.string.large_files_threshold_100mb
                            }
                            FilterChip(
                                selected = uiState.threshold == threshold,
                                onClick = { onThresholdSelected(threshold) },
                                label = { Text(stringResource(labelRes)) },
                                shape = ShareFlowDesign.shapes.chip,
                                colors = ShareFlowChipDefaults.filterChipColors(),
                                border = ShareFlowChipDefaults.filterChipBorder(
                                    selected = uiState.threshold == threshold
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("large_threshold_${threshold.name.lowercase()}")
                            )
                        }
                    }
                }

                item(key = "large_categories") {
                    val categoryOptions = listOf(
                        null to R.string.large_files_cat_all,
                        FileCategory.IMAGES to R.string.large_files_cat_images,
                        FileCategory.VIDEOS to R.string.large_files_cat_videos,
                        FileCategory.DOCUMENTS to R.string.large_files_cat_documents,
                        FileCategory.AUDIO to R.string.large_files_cat_audio,
                        FileCategory.APKS to R.string.large_files_cat_apks,
                        FileCategory.ARCHIVES to R.string.large_files_cat_archives
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("large_category_filters"),
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        categoryOptions.forEach { (category, labelRes) ->
                            val selected = uiState.categoryFilter == category
                            val tagKey = category?.name?.lowercase() ?: "all"
                            FilterChip(
                                selected = selected,
                                onClick = { onCategorySelected(category) },
                                label = { Text(stringResource(labelRes), maxLines = 1) },
                                shape = ShareFlowDesign.shapes.chip,
                                colors = ShareFlowChipDefaults.filterChipColors(),
                                border = ShareFlowChipDefaults.filterChipBorder(selected = selected),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("large_category_$tagKey")
                            )
                        }
                    }
                }

                item(key = "large_sort_options") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("large_sort_filters"),
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        LargeFileSortOrder.entries.forEach { order ->
                            val labelRes = when (order) {
                                LargeFileSortOrder.SIZE_DESC -> R.string.large_files_sort_size
                                LargeFileSortOrder.DATE_DESC -> R.string.large_files_sort_date
                                LargeFileSortOrder.NAME_ASC -> R.string.large_files_sort_name
                            }
                            val selected = uiState.sortOrder == order
                            FilterChip(
                                selected = selected,
                                onClick = { onSortOrderSelected(order) },
                                label = { Text(stringResource(labelRes), maxLines = 1) },
                                shape = ShareFlowDesign.shapes.chip,
                                colors = ShareFlowChipDefaults.filterChipColors(),
                                border = ShareFlowChipDefaults.filterChipBorder(selected = selected),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("large_sort_${order.name.lowercase()}")
                            )
                        }
                    }
                }

                if (uiState.errorMessage != null) {
                    item(key = "large_error") {
                        ErrorState(
                            message = uiState.errorMessage,
                            onRetry = onDismissError,
                            modifier = Modifier.testTag("large_files_error_state")
                        )
                    }
                }

                when {
                    uiState.isLoading -> {
                        item(key = "large_loading") { LoadingState() }
                    }
                    uiState.files.isEmpty() -> {
                        item(key = "large_empty") {
                            EmptyState(
                                icon = Icons.Filled.SdStorage,
                                title = stringResource(R.string.large_files_empty_title),
                                body = stringResource(R.string.large_files_empty_body),
                                modifier = Modifier.testTag("large_files_empty_state")
                            )
                        }
                    }
                    else -> {
                        itemsIndexed(
                            items = uiState.files,
                            key = { _, entry -> entry.uriString }
                        ) { index, entry ->
                            val isFav = entry.uriString in uiState.favoriteUris
                            val isSelected = entry.uriString in uiState.selectedUris
                            Surface(
                                shape = ShareFlowDesign.shapes.card,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                shadowElevation = ShareFlowDesign.elevation.card,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(ShareFlowDesign.shapes.card)
                                    .combinedClickable(
                                        onClick = {
                                            if (uiState.isSelectionMode) {
                                                onToggleSelection(entry.uriString)
                                            }
                                        },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            if (uiState.isSelectionMode) {
                                                onToggleSelection(entry.uriString)
                                            } else {
                                                onEnterSelection(entry.uriString)
                                            }
                                        }
                                    )
                                    .testTag("large_file_card_$index")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            start = spacing.sm,
                                            end = spacing.sm,
                                            top = spacing.sm,
                                            bottom = if (uiState.isSelectionMode) spacing.sm else 2.dp
                                        )
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                    ) {
                                        if (uiState.isSelectionMode) {
                                            Checkbox(
                                                checked = isSelected,
                                                onCheckedChange = { onToggleSelection(entry.uriString) },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("large_file_checkbox_$index")
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            val itemContext = LocalContext.current
                                            val folderHint = remember(entry.uriString, entry.parentUriString) {
                                                FileSharesheetHelper.resolveOriginalLocationDisplayPath(itemContext, entry)
                                            }
                                            Text(
                                                text = entry.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${ShareFlowFormatters.formatBytes(entry.sizeBytes, locale)} • ${entry.category.name}",
                                                style = ShareFlowMonoStyle,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            if (!folderHint.isNullOrBlank()) {
                                                Text(
                                                    text = stringResource(R.string.large_files_location_label, folderHint),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.testTag("large_file_location_hint_$index")
                                                )
                                            }
                                        }
                                    }

                                    if (!uiState.isSelectionMode) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            IconButton(
                                                onClick = { onOpenFileLocation(entry) },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("large_file_open_location_$index")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.FolderOpen,
                                                    contentDescription = stringResource(R.string.large_files_open_location_action),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            IconButton(
                                                onClick = { onToggleFavorite(entry) },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("large_file_favorite_$index")
                                            ) {
                                                Icon(
                                                    imageVector = if (isFav) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                                    contentDescription = stringResource(R.string.favorites_toggle_cd),
                                                    tint = if (isFav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            IconButton(
                                                onClick = { onSendFiles(listOf(entry)) },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("large_file_send_$index")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                                    contentDescription = stringResource(R.string.large_files_send_action),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            IconButton(
                                                onClick = { pendingDeleteSingle = entry },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("large_file_delete_$index")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Delete,
                                                    contentDescription = stringResource(R.string.action_delete),
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "large_bottom_spacer") {
                    Spacer(modifier = Modifier.height(spacing.md))
                }
            }
        }
    }
}
