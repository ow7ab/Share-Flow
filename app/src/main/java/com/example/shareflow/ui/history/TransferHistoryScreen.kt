package com.example.shareflow.ui.history

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.example.shareflow.core.designsystem.components.ShareFlowInputDefaults
import com.example.shareflow.core.designsystem.theme.ShareFlowDesign
import com.example.shareflow.core.designsystem.theme.ShareFlowMonoStyle
import com.example.shareflow.core.di.LocalAppContainer
import com.example.shareflow.core.di.shareFlowViewModelFactory
import com.example.shareflow.domain.model.FileCategory
import com.example.shareflow.domain.model.ReceivedApkInfo
import com.example.shareflow.domain.model.ReceivedApkIntegrityStatus
import com.example.shareflow.domain.model.TransferDirection
import com.example.shareflow.domain.model.TransferRecord
import com.example.shareflow.domain.model.TransferStatus
import com.example.shareflow.domain.model.VaultLockState
import com.example.shareflow.network.transfer.ChunkProcessor
import com.example.shareflow.ui.files.FileSharesheetHelper
import com.example.shareflow.ui.viewer.CustomFileViewerDialog
import com.example.shareflow.ui.viewer.toViewerFileEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.Locale

@Composable
fun TransferHistoryScreen(
    onNavigateBack: (() -> Unit)? = null,
    onNavigateToSend: () -> Unit = {},
    onOpenVault: () -> Unit = {},
    onNavigateToSettings: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val shareChooserTitle = stringResource(R.string.files_share_chooser_title)
    var previewRecord by remember { mutableStateOf<TransferRecord?>(null) }

    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = remember(container) { container.settingsRepository.peekInitialSettings() }
    )
    val latestDeviceName by androidx.compose.runtime.rememberUpdatedState(settings.deviceName)
    val viewModelFactory = remember(container) {
        shareFlowViewModelFactory {
            HistoryViewModel(
                repository = container.transferHistoryRepository,
                localDeviceNameProvider = { latestDeviceName },
                activeSessionsFlow = container.transferManager.allSessions,
                connectionStateFlow = container.connectionRepository.connectionState
            )
        }
    }
    val viewModel: HistoryViewModel = viewModel(factory = viewModelFactory)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    previewRecord?.let { record ->
        val entry = remember(record) { record.toViewerFileEntry() }
        if (entry != null) {
            val isApk = entry.category == FileCategory.APKS || entry.displayName.endsWith(".apk", ignoreCase = true)
            CustomFileViewerDialog(
                file = entry,
                onSendWithShareFlow = {
                    previewRecord = null
                    container.localSessionController.addSelectedFiles(listOf(entry))
                    onNavigateToSend()
                },
                onShareExternal = { FileSharesheetHelper.shareFiles(context, listOf(entry), shareChooserTitle) },
                onOpenExternal = { FileSharesheetHelper.openExternally(context, entry) },
                onMoveToVaultSuccess = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                onOpenVaultSetup = {
                    previewRecord = null
                    onOpenVault()
                },
                onInstallApk = if (isApk) {
                    {
                        val parsed = runCatching { android.net.Uri.parse(entry.uriString) }.getOrNull()
                        val directFile = if (parsed?.scheme.equals("file", ignoreCase = true)) {
                            parsed?.path?.let { File(it) }
                        } else {
                            val root = ChunkProcessor.defaultReceiveRoot(context)
                            File(root, entry.displayName).takeIf { it.exists() && it.isFile }
                        }
                        if (directFile != null && directFile.exists()) {
                            scope.launch {
                                container.applicationInstallationManager.startInstallationFromFile(
                                    apkFile = directFile,
                                    expectedSha256 = record.sha256Checksum
                                )
                            }
                        } else {
                            FileSharesheetHelper.openExternally(context, entry)
                        }
                    }
                } else {
                    null
                },
                onDismiss = { previewRecord = null }
            )
        }
    }

    val shareUnavailableMsg = stringResource(R.string.history_share_unavailable)
    val exportCsvFailedMsg = stringResource(R.string.history_export_csv_failed)
    val retryUnavailableMsg = stringResource(R.string.history_retry_unavailable)
    val vaultLockedHint = stringResource(R.string.history_vault_locked_hint)
    val vaultSuccessFormat = stringResource(R.string.history_vault_batch_success_format)
    val vaultPartialFormat = stringResource(R.string.history_vault_batch_partial_format)
    var isMovingSelectionToVault by remember { mutableStateOf(false) }

    val installAppRecord: (TransferRecord) -> Unit = { record ->
        if (record.isCompleteInstallablePackage) {
            val baseUri = record.components.firstOrNull { it.isBaseApk }?.localUri ?: record.localUri
            val parsed = baseUri?.let { runCatching { android.net.Uri.parse(it) }.getOrNull() }
            val baseFile = when {
                parsed?.scheme.equals("file", ignoreCase = true) -> parsed?.path?.let { File(it) }
                !baseUri.isNullOrBlank() && !baseUri.startsWith("content://") -> File(baseUri)
                else -> null
            }
            if (baseFile != null && baseFile.exists()) {
                val componentPaths = record.components.mapNotNull { comp ->
                    val uri = comp.localUri ?: return@mapNotNull null
                    val p = runCatching { android.net.Uri.parse(uri) }.getOrNull()
                    val f = if (p?.scheme.equals("file", ignoreCase = true)) p?.path?.let { File(it) } else File(uri)
                    f?.takeIf { it.exists() && it.isFile }?.absolutePath
                }
                scope.launch {
                    if (record.isSplitAppPackage && componentPaths.size > 1) {
                        val info = ReceivedApkInfo(
                            id = record.id,
                            fileName = baseFile.name,
                            filePath = baseFile.absolutePath,
                            fileSizeBytes = record.fileSizeBytes,
                            packageName = record.packageName,
                            appLabel = record.resolvedDisplayName,
                            versionName = record.versionName,
                            versionCode = record.versionCode,
                            expectedSha256 = record.components.firstOrNull { it.isBaseApk }?.sha256Checksum ?: record.sha256Checksum,
                            actualSha256 = null,
                            integrityStatus = ReceivedApkIntegrityStatus.VERIFIED_INSTALLABLE,
                            statusDetail = "",
                            receivedAtEpochMillis = record.completedAtEpochMillis ?: record.startedAtEpochMillis,
                            peerDeviceName = record.peerDeviceName,
                            isSplitBundle = true,
                            splitBundleApkPaths = componentPaths
                        )
                        container.applicationInstallationManager.startInstallation(info)
                    } else {
                        container.applicationInstallationManager.startInstallationFromFile(
                            apkFile = baseFile,
                            expectedSha256 = record.sha256Checksum
                        )
                    }
                }
            }
        }
    }

    val moveRecordsToVault: (List<TransferRecord>) -> Unit = move@{ selectedRecords ->
        if (isMovingSelectionToVault) return@move
        val entries = selectedRecords.mapNotNull { it.toViewerFileEntry() }
        if (entries.isEmpty()) return@move
        scope.launch {
            val status = container.vaultManager.refreshStatus()
            if (status.lockState != VaultLockState.UNLOCKED) {
                snackbarHostState.showSnackbar(vaultLockedHint)
                onOpenVault()
                return@launch
            }
            isMovingSelectionToVault = true
            var successCount = 0
            try {
                withContext(Dispatchers.IO) {
                    entries.forEach { entry ->
                        val result = runCatching {
                            container.vaultManager.importFile(
                                displayName = entry.displayName,
                                mimeType = entry.mimeType.ifBlank { "application/octet-stream" }
                            ) {
                                openHistoryFileStream(context, entry.uriString)
                            }
                        }.getOrNull()
                        if (result is AppResult.Success) {
                            successCount++
                        }
                    }
                }
            } finally {
                isMovingSelectionToVault = false
            }
            viewModel.clearSelection()
            val msg = if (successCount == entries.size) {
                String.format(Locale.getDefault(), vaultSuccessFormat, successCount)
            } else {
                String.format(Locale.getDefault(), vaultPartialFormat, successCount, entries.size)
            }
            snackbarHostState.showSnackbar(msg)
        }
    }

    TransferHistoryContent(
        uiState = uiState,
        onClearHistory = viewModel::clearHistory,
        onDeleteRecord = viewModel::deleteRecord,
        onFilterSelected = viewModel::selectFilter,
        onFileTypeFilterSelected = viewModel::selectFileTypeFilter,
        onSortOrderSelected = viewModel::selectSortOrder,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onLoadMore = viewModel::loadNextPage,
        onDismissError = viewModel::dismissError,
        onPreviewRecord = { record ->
            if (!record.localUri.isNullOrBlank()) {
                previewRecord = record
            }
        },
        onEnterSelection = viewModel::enterSelectionWith,
        onToggleSelection = viewModel::toggleSelection,
        onSelectAll = viewModel::selectAllVisible,
        onClearSelection = viewModel::clearSelection,
        onDeleteSelected = viewModel::deleteSelectedRecords,
        onSendSelected = { selectedRecords ->
            val entries = selectedRecords.mapNotNull { it.toViewerFileEntry() }
            if (entries.isNotEmpty()) {
                container.localSessionController.addSelectedFiles(entries)
                viewModel.clearSelection()
                onNavigateToSend()
            }
        },
        onRetryFailedSelected = { failedRecords ->
            val entries = failedRecords.mapNotNull { it.toViewerFileEntry() }
            if (entries.isNotEmpty()) {
                container.localSessionController.addSelectedFiles(entries)
                viewModel.clearSelection()
                onNavigateToSend()
            } else {
                scope.launch { snackbarHostState.showSnackbar(retryUnavailableMsg) }
            }
        },
        onExportCsv = { recordsToExport ->
            val ok = TransferHistoryCsvExporter.exportAndShare(
                context = context,
                records = recordsToExport,
                chooserTitle = shareChooserTitle
            )
            if (!ok) {
                scope.launch { snackbarHostState.showSnackbar(exportCsvFailedMsg) }
            }
        },
        onShareSelected = { selectedRecords ->
            val entries = selectedRecords.mapNotNull { it.toViewerFileEntry() }
            if (entries.isEmpty() || !FileSharesheetHelper.shareFiles(context, entries, shareChooserTitle)) {
                scope.launch { snackbarHostState.showSnackbar(shareUnavailableMsg) }
            }
        },
        onMoveSelectedToVault = moveRecordsToVault,
        onInstallAppRecord = installAppRecord,
        onCancelActiveTransfer = { sessionId ->
            scope.launch {
                val res = container.transferManager.cancelTransfer(sessionId)
                if (res is AppResult.Failure) {
                    snackbarHostState.showSnackbar(res.error.message)
                }
            }
        },
        onPauseActiveTransfer = { sessionId ->
            scope.launch {
                val res = container.transferManager.pauseTransfer(sessionId)
                if (res is AppResult.Failure) {
                    snackbarHostState.showSnackbar(res.error.message)
                }
            }
        },
        onResumeActiveTransfer = { sessionId ->
            scope.launch {
                val res = container.transferManager.resumeTransfer(sessionId)
                if (res is AppResult.Failure) {
                    snackbarHostState.showSnackbar(res.error.message)
                }
            }
        },
        onRetryActiveTransfer = { sessionId ->
            scope.launch {
                val res = container.transferManager.retryTransfer(sessionId)
                if (res is AppResult.Failure) {
                    snackbarHostState.showSnackbar(res.error.message)
                }
            }
        },
        snackbarHostState = snackbarHostState,
        onNavigateBack = onNavigateBack,
        onNavigateToSettings = onNavigateToSettings,
        modifier = modifier
    )
}

private fun openHistoryFileStream(context: android.content.Context, uriString: String): java.io.InputStream {
    val uri = android.net.Uri.parse(uriString)
    return when {
        uri.scheme.equals("file", ignoreCase = true) -> {
            val path = uri.path ?: throw IOException("Invalid file URI path.")
            FileInputStream(File(path))
        }
        uri.scheme.equals("content", ignoreCase = true) -> {
            context.contentResolver.openInputStream(uri)
                ?: throw IOException("Unable to open content URI: $uriString")
        }
        else -> {
            FileInputStream(File(uriString))
        }
    }
}

@Composable
fun TransferHistoryContent(
    uiState: TransferHistoryUiState,
    onClearHistory: () -> Unit,
    onDeleteRecord: (String) -> Unit,
    onFilterSelected: (HistoryFilter) -> Unit = {},
    onFileTypeFilterSelected: (HistoryFileTypeFilter) -> Unit = {},
    onSortOrderSelected: (HistorySortOrder) -> Unit = {},
    onSearchQueryChange: (String) -> Unit = {},
    onLoadMore: () -> Unit = {},
    onDismissError: () -> Unit = {},
    onPreviewRecord: ((TransferRecord) -> Unit)? = null,
    onInstallAppRecord: ((TransferRecord) -> Unit)? = null,
    onEnterSelection: (String) -> Unit = {},
    onToggleSelection: (String) -> Unit = {},
    onSelectAll: () -> Unit = {},
    onClearSelection: () -> Unit = {},
    onDeleteSelected: () -> Unit = {},
    onSendSelected: ((List<TransferRecord>) -> Unit)? = null,
    onRetryFailedSelected: ((List<TransferRecord>) -> Unit)? = null,
    onExportCsv: ((List<TransferRecord>) -> Unit)? = null,
    onShareSelected: ((List<TransferRecord>) -> Unit)? = null,
    onMoveSelectedToVault: ((List<TransferRecord>) -> Unit)? = null,
    onCancelActiveTransfer: ((String) -> Unit)? = null,
    onPauseActiveTransfer: ((String) -> Unit)? = null,
    onResumeActiveTransfer: ((String) -> Unit)? = null,
    onRetryActiveTransfer: ((String) -> Unit)? = null,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onNavigateBack: (() -> Unit)? = null,
    onNavigateToSettings: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val spacing = ShareFlowDesign.spacing
    val locale = ShareFlowDesign.locale
    val haptic = LocalHapticFeedback.current
    var showClearDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteSelectedDialog by rememberSaveable { mutableStateOf(false) }
    var pendingDeleteRecord by remember { mutableStateOf<TransferRecord?>(null) }
    var detailsRecord by remember { mutableStateOf<TransferRecord?>(null) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val selectedRecords = remember(uiState.records, uiState.selectedIds) {
        if (uiState.selectedIds.isEmpty()) emptyList()
        else uiState.records.filter { it.id in uiState.selectedIds }
    }
    val sendableSelected = remember(selectedRecords) {
        selectedRecords.filter {
            it.status == TransferStatus.COMPLETED_VERIFIED && !it.localUri.isNullOrBlank()
        }
    }
    val retryableFailedSelected = remember(selectedRecords) {
        selectedRecords.filter {
            (it.status == TransferStatus.FAILED || it.status == TransferStatus.CANCELLED) &&
                !it.localUri.isNullOrBlank()
        }
    }
    val installableSelected = remember(selectedRecords) {
        selectedRecords.singleOrNull()?.takeIf {
            it.direction == TransferDirection.RECEIVED && it.isCompleteInstallablePackage
        }
    }
    val allVisibleSelected = uiState.records.isNotEmpty() &&
        uiState.records.all { it.id in uiState.selectedIds }

    val hasAnyRecords = uiState.hasAnyItems

    BackHandler(enabled = uiState.isSelectionMode) {
        onClearSelection()
    }

    if (showClearDialog) {
        ConfirmationDialog(
            title = stringResource(R.string.history_clear_dialog_title),
            body = stringResource(R.string.history_clear_files_safe_note),
            confirmLabel = stringResource(R.string.action_clear),
            onConfirm = {
                showClearDialog = false
                onClearHistory()
            },
            onDismiss = { showClearDialog = false },
            isDestructive = true,
            confirmTestTag = "history_confirm_clear_button"
        )
    }

    if (showDeleteSelectedDialog) {
        ConfirmationDialog(
            title = stringResource(R.string.history_delete_selected_title),
            body = stringResource(R.string.history_delete_selected_body, uiState.selectedIds.size),
            confirmLabel = stringResource(R.string.history_delete_selected_action),
            onConfirm = {
                showDeleteSelectedDialog = false
                onDeleteSelected()
            },
            onDismiss = { showDeleteSelectedDialog = false },
            isDestructive = true,
            confirmTestTag = "history_confirm_delete_selected_button"
        )
    }

    pendingDeleteRecord?.let { target ->
        ConfirmationDialog(
            title = stringResource(R.string.history_delete_single_title),
            body = stringResource(R.string.history_delete_single_body, target.resolvedDisplayName),
            confirmLabel = stringResource(R.string.history_delete_selected_action),
            onConfirm = {
                pendingDeleteRecord = null
                if (detailsRecord?.id == target.id) {
                    detailsRecord = null
                }
                onDeleteRecord(target.id)
            },
            onDismiss = { pendingDeleteRecord = null },
            isDestructive = true,
            confirmTestTag = "history_confirm_delete_single_button"
        )
    }

    detailsRecord?.let { record ->
        val canPreview = onPreviewRecord != null &&
            record.status == TransferStatus.COMPLETED_VERIFIED &&
            !record.localUri.isNullOrBlank()
        val isFailedOrCancelled = record.status == TransferStatus.FAILED || record.status == TransferStatus.CANCELLED
        HistoryRecordDetailsSheet(
            record = record,
            failureReason = uiState.failureReasonsBySessionId[record.sessionId],
            onDismiss = { detailsRecord = null },
            onPreview = if (canPreview) {
                {
                    detailsRecord = null
                    onPreviewRecord(record)
                }
            } else null,
            onSendAgainOrRetry = if (!record.localUri.isNullOrBlank()) {
                when {
                    isFailedOrCancelled && onRetryFailedSelected != null -> {
                        {
                            detailsRecord = null
                            onRetryFailedSelected(listOf(record))
                        }
                    }
                    !isFailedOrCancelled && onSendSelected != null -> {
                        {
                            detailsRecord = null
                            onSendSelected(listOf(record))
                        }
                    }
                    else -> null
                }
            } else null,
            onShare = if (onShareSelected != null && record.status == TransferStatus.COMPLETED_VERIFIED && !record.localUri.isNullOrBlank()) {
                {
                    detailsRecord = null
                    onShareSelected(listOf(record))
                }
            } else null,
            onMoveToVault = if (onMoveSelectedToVault != null && record.status == TransferStatus.COMPLETED_VERIFIED && !record.localUri.isNullOrBlank()) {
                {
                    detailsRecord = null
                    onMoveSelectedToVault(listOf(record))
                }
            } else null,
            onInstallApk = if (onInstallAppRecord != null && record.direction == TransferDirection.RECEIVED && record.isCompleteInstallablePackage) {
                {
                    detailsRecord = null
                    onInstallAppRecord(record)
                }
            } else null,
            onRequestDelete = { pendingDeleteRecord = record }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                SFSnackbar(snackbarData = data)
            }
        },
        topBar = {
            HistoryCompactTopBar(
                title = stringResource(R.string.history_title),
                hasAnyItems = hasAnyRecords,
                isSelectionMode = uiState.isSelectionMode,
                canExportCsv = uiState.records.isNotEmpty(),
                onNavigateBack = onNavigateBack?.let { back ->
                    { if (uiState.isSelectionMode) onClearSelection() else back() }
                },
                onExportCsv = onExportCsv?.let { export -> { export(uiState.records) } },
                onClearHistory = { showClearDialog = true },
                onNavigateToSettings = onNavigateToSettings
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (uiState.isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    LoadingState(modifier = Modifier.testTag("history_loading"))
                }
            } else {
                val listState = rememberLazyListState()
                val shouldLoadMore by remember(uiState.hasMore, uiState.records.size) {
                    derivedStateOf {
                        if (!uiState.hasMore || uiState.records.isEmpty()) return@derivedStateOf false
                        val lastVisibleIndex = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                        val totalItems = listState.layoutInfo.totalItemsCount
                        totalItems > 0 && lastVisibleIndex >= totalItems - 6
                    }
                }
                LaunchedEffect(shouldLoadMore, uiState.records.size) {
                    if (shouldLoadMore) {
                        onLoadMore()
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = spacing.maxContentWidth)
                        .testTag("history_list"),
                    contentPadding = PaddingValues(
                        horizontal = spacing.screenHorizontal,
                        vertical = spacing.sm
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (uiState.isSelectionMode) {
                        item(key = "history_selection_bar", contentType = "selection_bar") {
                            AnimatedVisibility(
                                visible = true,
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically()
                            ) {
                                HistorySelectionBar(
                                    selectedCount = uiState.selectedIds.size,
                                    allVisibleSelected = allVisibleSelected,
                                    canSend = onSendSelected != null && sendableSelected.isNotEmpty(),
                                    canShare = onShareSelected != null && sendableSelected.isNotEmpty(),
                                    canRetry = onRetryFailedSelected != null && retryableFailedSelected.isNotEmpty(),
                                    canVault = onMoveSelectedToVault != null && sendableSelected.isNotEmpty(),
                                    canInstall = installableSelected != null && onInstallAppRecord != null,
                                    onExitSelection = onClearSelection,
                                    onSelectAll = onSelectAll,
                                    onSend = { onSendSelected?.invoke(sendableSelected) },
                                    onShare = { onShareSelected?.invoke(sendableSelected) },
                                    onRetry = { onRetryFailedSelected?.invoke(retryableFailedSelected) },
                                    onVault = { onMoveSelectedToVault?.invoke(sendableSelected) },
                                    onInstall = { installableSelected?.let { onInstallAppRecord?.invoke(it) } },
                                    onDelete = { showDeleteSelectedDialog = true }
                                )
                            }
                        }
                    }

                    if (hasAnyRecords) {
                        // Compact rounded search bar
                        item(key = "history_search", contentType = "search") {
                            OutlinedTextField(
                                value = uiState.searchQuery,
                                onValueChange = onSearchQueryChange,
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.history_search_hint),
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Search,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                trailingIcon = if (uiState.searchQuery.isNotEmpty()) {
                                    {
                                        IconButton(
                                            onClick = { onSearchQueryChange("") },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .heightIn(min = 48.dp)
                                                .widthIn(min = 48.dp)
                                                .testTag("history_clear_search_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = stringResource(R.string.history_clear_search_cd),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                } else null,
                                shape = RoundedCornerShape(16.dp),
                                colors = ShareFlowInputDefaults.outlinedTextFieldColors(),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("history_search_input")
                            )
                        }

                        // Primary horizontal filter chips: الكل، مكتمل، قيد النقل، ملغي، إرسال، استقبال (+ فاشل)
                        item(key = "history_filters", contentType = "filters") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                HistoryFilter.entries.forEach { filter ->
                                    val labelRes = when (filter) {
                                        HistoryFilter.ALL -> R.string.history_filter_all
                                        HistoryFilter.COMPLETED -> R.string.history_filter_completed
                                        HistoryFilter.ACTIVE -> R.string.history_filter_active
                                        HistoryFilter.CANCELLED -> R.string.history_filter_cancelled
                                        HistoryFilter.SENT -> R.string.history_filter_sent
                                        HistoryFilter.RECEIVED -> R.string.history_filter_received
                                        HistoryFilter.FAILED -> R.string.history_filter_failed
                                    }
                                    val filterSelected = uiState.selectedFilter == filter
                                    FilterChip(
                                        selected = filterSelected,
                                        onClick = { onFilterSelected(filter) },
                                        label = {
                                            Text(
                                                text = stringResource(labelRes),
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        shape = ShareFlowDesign.shapes.chip,
                                        colors = ShareFlowChipDefaults.filterChipColors(),
                                        border = ShareFlowChipDefaults.filterChipBorder(selected = filterSelected),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .heightIn(min = 48.dp)
                                            .testTag("history_filter_${filter.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        // File type filter row (preserved cleanly & compactly)
                        item(key = "history_type_filters", contentType = "type_filters") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .testTag("history_type_filters"),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                HistoryFileTypeFilter.entries.forEach { typeFilter ->
                                    val labelRes = when (typeFilter) {
                                        HistoryFileTypeFilter.ALL -> R.string.history_type_all
                                        HistoryFileTypeFilter.IMAGES -> R.string.history_type_images
                                        HistoryFileTypeFilter.VIDEOS -> R.string.history_type_videos
                                        HistoryFileTypeFilter.DOCUMENTS -> R.string.history_type_documents
                                        HistoryFileTypeFilter.APPS -> R.string.history_type_apps
                                        HistoryFileTypeFilter.ARCHIVES -> R.string.history_type_archives
                                    }
                                    val typeSelected = uiState.selectedFileTypeFilter == typeFilter
                                    FilterChip(
                                        selected = typeSelected,
                                        onClick = { onFileTypeFilterSelected(typeFilter) },
                                        label = {
                                            Text(
                                                text = stringResource(labelRes),
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        shape = ShareFlowDesign.shapes.chip,
                                        colors = ShareFlowChipDefaults.filterChipColors(),
                                        border = ShareFlowChipDefaults.filterChipBorder(selected = typeSelected),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .heightIn(min = 48.dp)
                                            .testTag("history_type_filter_${typeFilter.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        // Compact summary + Sort + Select toggle row
                        item(key = "history_summary_and_sort", contentType = "summary") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.history_summary_format,
                                        uiState.records.size + uiState.activeTransfers.size,
                                        uiState.distinctSessionCount,
                                        ShareFlowFormatters.formatBytes(uiState.totalFilteredBytes, locale)
                                    ),
                                    style = ShareFlowMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("history_summary_text")
                                )

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box {
                                        TextButton(
                                            onClick = { sortMenuExpanded = true },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .heightIn(min = 48.dp)
                                                .testTag("history_sort_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.size(4.dp))
                                            Text(
                                                text = stringResource(
                                                    when (uiState.sortOrder) {
                                                        HistorySortOrder.DATE_DESC -> R.string.history_sort_date_desc
                                                        HistorySortOrder.DATE_ASC -> R.string.history_sort_date_asc
                                                        HistorySortOrder.STATUS -> R.string.history_sort_status
                                                    }
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = sortMenuExpanded,
                                            onDismissRequest = { sortMenuExpanded = false }
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.history_sort_date_desc)) },
                                                onClick = {
                                                    sortMenuExpanded = false
                                                    onSortOrderSelected(HistorySortOrder.DATE_DESC)
                                                },
                                                modifier = Modifier.testTag("history_sort_date_desc")
                                            )
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.history_sort_date_asc)) },
                                                onClick = {
                                                    sortMenuExpanded = false
                                                    onSortOrderSelected(HistorySortOrder.DATE_ASC)
                                                },
                                                modifier = Modifier.testTag("history_sort_date_asc")
                                            )
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.history_sort_status)) },
                                                onClick = {
                                                    sortMenuExpanded = false
                                                    onSortOrderSelected(HistorySortOrder.STATUS)
                                                },
                                                modifier = Modifier.testTag("history_sort_status")
                                            )
                                        }
                                    }

                                    if (!uiState.isSelectionMode && uiState.records.isNotEmpty()) {
                                        IconButton(
                                            onClick = onSelectAll,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .heightIn(min = 48.dp)
                                                .widthIn(min = 48.dp)
                                                .testTag("history_select_mode_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.SelectAll,
                                                contentDescription = stringResource(R.string.history_select_action),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (uiState.errorMessage != null) {
                        item(key = "history_error", contentType = "error") {
                            ErrorState(
                                message = uiState.errorMessage,
                                onRetry = onDismissError,
                                modifier = Modifier.testTag("history_error_state")
                            )
                        }
                    }

                    // Active transfers live section (only rendered when live active transfers exist)
                    if (uiState.activeTransfers.isNotEmpty()) {
                        item(key = "history_active_section_header", contentType = "section_header") {
                            Text(
                                text = stringResource(R.string.history_active_section_title),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        items(
                            items = uiState.activeTransfers,
                            key = { "active_${it.sessionId}" },
                            contentType = { "active_transfer" }
                        ) { active ->
                            HistoryActiveTransferCard(
                                item = active,
                                connectionState = uiState.connectionState,
                                onCancel = onCancelActiveTransfer?.let { cb -> { cb(active.sessionId) } },
                                onPause = onPauseActiveTransfer?.let { cb -> { cb(active.sessionId) } },
                                onResume = onResumeActiveTransfer?.let { cb -> { cb(active.sessionId) } },
                                onRetry = onRetryActiveTransfer?.let { cb -> { cb(active.sessionId) } }
                            )
                        }
                    }

                    if (uiState.records.isEmpty() && uiState.activeTransfers.isEmpty()) {
                        item(key = "history_empty", contentType = "empty") {
                            EmptyState(
                                icon = Icons.Filled.History,
                                title = stringResource(R.string.history_empty_title),
                                body = stringResource(R.string.history_empty_body),
                                modifier = Modifier.testTag("history_empty_state")
                            )
                        }
                    } else if (uiState.records.isNotEmpty()) {
                        if (uiState.activeTransfers.isNotEmpty()) {
                            item(key = "history_past_section_header", contentType = "section_header") {
                                Text(
                                    text = stringResource(R.string.history_past_section_title),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                        }

                        items(
                            items = uiState.records,
                            key = { it.id },
                            contentType = { "history_record" }
                        ) { record ->
                            val isSelected = record.id in uiState.selectedIds
                            val isFailedOrCancelled = record.status == TransferStatus.FAILED ||
                                record.status == TransferStatus.CANCELLED
                            val canPreview = onPreviewRecord != null &&
                                record.status == TransferStatus.COMPLETED_VERIFIED &&
                                !record.localUri.isNullOrBlank()
                            HistoryCompactRecordCard(
                                record = record,
                                failureReason = uiState.failureReasonsBySessionId[record.sessionId],
                                selectionMode = uiState.isSelectionMode,
                                selected = isSelected,
                                onClick = {
                                    if (uiState.isSelectionMode) {
                                        onToggleSelection(record.id)
                                    } else {
                                        detailsRecord = record
                                    }
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (uiState.isSelectionMode) {
                                        onToggleSelection(record.id)
                                    } else {
                                        onEnterSelection(record.id)
                                    }
                                },
                                onOpenDetails = { detailsRecord = record },
                                onPreview = if (canPreview) ({ onPreviewRecord(record) }) else null,
                                onSendAgainOrRetry = if (!record.localUri.isNullOrBlank()) {
                                    when {
                                        isFailedOrCancelled && onRetryFailedSelected != null -> {
                                            { onRetryFailedSelected(listOf(record)) }
                                        }
                                        !isFailedOrCancelled && onSendSelected != null -> {
                                            { onSendSelected(listOf(record)) }
                                        }
                                        else -> null
                                    }
                                } else null,
                                onShare = if (onShareSelected != null && record.status == TransferStatus.COMPLETED_VERIFIED && !record.localUri.isNullOrBlank()) {
                                    { onShareSelected(listOf(record)) }
                                } else null,
                                onInstallApk = if (onInstallAppRecord != null && record.direction == TransferDirection.RECEIVED && record.isCompleteInstallablePackage) {
                                    { onInstallAppRecord(record) }
                                } else null,
                                onEnterSelection = { onEnterSelection(record.id) },
                                onRequestDelete = { pendingDeleteRecord = record },
                                modifier = Modifier.testTag("history_record_${record.id}")
                            )
                        }

                        if (uiState.hasMore) {
                            item(key = "history_load_more", contentType = "load_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = spacing.sm),
                                    contentAlignment = Alignment.Center
                                ) {
                                    OutlinedButton(
                                        onClick = onLoadMore,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .heightIn(min = 48.dp)
                                            .testTag("history_load_more_button")
                                    ) {
                                        Text(text = stringResource(R.string.history_load_more_action))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistorySelectionBar(
    selectedCount: Int,
    allVisibleSelected: Boolean,
    canSend: Boolean,
    canShare: Boolean,
    canRetry: Boolean,
    canVault: Boolean,
    canInstall: Boolean,
    onExitSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onSend: () -> Unit,
    onShare: () -> Unit,
    onRetry: () -> Unit,
    onVault: () -> Unit,
    onInstall: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_selection_bar")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onExitSelection,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .widthIn(min = 48.dp)
                        .testTag("history_exit_selection_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.history_exit_selection_cd),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Text(
                    text = stringResource(R.string.history_selected_count_format, selectedCount),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("history_selected_count_text")
                )
                TextButton(
                    onClick = onSelectAll,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("history_select_all_button")
                ) {
                    Text(
                        text = stringResource(
                            if (allVisibleSelected) R.string.history_deselect_all_action
                            else R.string.history_select_all_action
                        ),
                        maxLines = 1
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (canSend) {
                    IconButton(
                        onClick = onSend,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .widthIn(min = 48.dp)
                            .testTag("history_send_selected_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.history_send_selected_action),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (canShare) {
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .widthIn(min = 48.dp)
                            .testTag("history_share_selected_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = stringResource(R.string.history_share_selected_action),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                if (canRetry) {
                    IconButton(
                        onClick = onRetry,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .widthIn(min = 48.dp)
                            .testTag("history_retry_selected_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.history_retry_failed_action),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (canVault) {
                    IconButton(
                        onClick = onVault,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .widthIn(min = 48.dp)
                            .testTag("history_vault_selected_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = stringResource(R.string.history_vault_selected_action),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                if (canInstall) {
                    IconButton(
                        onClick = onInstall,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .widthIn(min = 48.dp)
                            .testTag("history_install_selected_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.InstallMobile,
                            contentDescription = stringResource(R.string.history_install_selected_action),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .widthIn(min = 48.dp)
                        .testTag("history_delete_selected_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = stringResource(R.string.history_delete_selected_action),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}
