package com.example.shareflow.ui.files

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.example.R
import com.example.shareflow.core.common.SafDocumentInspector
import com.example.shareflow.core.designsystem.components.ConfirmationDialog
import com.example.shareflow.core.designsystem.components.EmptyState
import com.example.shareflow.core.designsystem.components.ErrorState
import com.example.shareflow.core.designsystem.components.LoadingState
import com.example.shareflow.core.designsystem.components.PermissionExplanationDialog
import com.example.shareflow.core.designsystem.components.PrimaryActionButton
import com.example.shareflow.core.designsystem.components.SecondaryActionButton
import com.example.shareflow.core.designsystem.components.SectionHeader
import com.example.shareflow.core.designsystem.components.ShareFlowSignatureProgressBar
import com.example.shareflow.core.designsystem.components.ShareFlowTopBar
import com.example.shareflow.core.designsystem.components.StatusPill
import com.example.shareflow.core.designsystem.components.StorageIndicator
import com.example.shareflow.core.designsystem.theme.ShareFlowDesign
import com.example.shareflow.core.di.LocalAppContainer
import com.example.shareflow.core.di.shareFlowViewModelFactory
import com.example.shareflow.core.permissions.PermissionManager
import com.example.shareflow.domain.model.AllFilesAccessStatus
import com.example.shareflow.domain.model.FileCategory
import com.example.shareflow.domain.model.FileSource
import com.example.shareflow.domain.model.GrantedDirectory
import com.example.shareflow.domain.model.LocalFileEntry
import com.example.shareflow.domain.model.SharedStorageIndexState
import com.example.shareflow.domain.model.SharedStorageScanPhase
import com.example.shareflow.ui.viewer.CustomFileViewerDialog
import kotlinx.coroutines.launch

import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.ui.graphics.Color
import com.example.shareflow.core.common.ShareFlowFormatters
import com.example.shareflow.core.designsystem.components.SFSnackbar
import com.example.shareflow.navigation.ShareFlowRoutes

/**
 * All 8 required ShareFlow File Manager categories.
 */
enum class FilesHubCategory(
    @param:StringRes val titleRes: Int,
    val icon: ImageVector,
    val domainCategory: FileCategory
) {
    IMAGES(R.string.files_category_images, Icons.Outlined.Image, FileCategory.IMAGES),
    VIDEOS(R.string.files_category_videos, Icons.Outlined.VideoFile, FileCategory.VIDEOS),
    AUDIO(R.string.files_category_audio, Icons.Outlined.AudioFile, FileCategory.AUDIO),
    DOCUMENTS(R.string.files_category_documents, Icons.Outlined.Description, FileCategory.DOCUMENTS),
    ARCHIVES(R.string.files_category_archives, Icons.Outlined.Archive, FileCategory.ARCHIVES),
    APK_FILES(R.string.files_category_apks, Icons.Outlined.Android, FileCategory.APKS),
    DOWNLOADS(R.string.files_category_downloads, Icons.Outlined.Download, FileCategory.DOWNLOADS),
    OTHER_FILES(R.string.files_category_other, Icons.AutoMirrored.Outlined.InsertDriveFile, FileCategory.OTHER)
}

@Composable
fun FilesScreen(
    onOpenCategory: (FilesHubCategory) -> Unit,
    onNavigateToRoute: (String) -> Unit = {},
    onNavigateToSend: () -> Unit = {},
    onNavigateToStorageAnalyzer: () -> Unit = {},
    onOpenVault: () -> Unit = {},
    bottomBarClearance: androidx.compose.ui.unit.Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    val container = LocalAppContainer.current
    val factory = remember(container) {
        val perf = container.devicePerformanceProfile
        shareFlowViewModelFactory {
            FileManagerViewModel(
                fileManagerRepository = container.fileManagerRepository,
                storageAnalyzerRepository = container.storageAnalyzerRepository,
                sessionController = container.localSessionController,
                initialCategory = null,
                pageSize = perf.pagingPageSize,
                prefetchDistance = perf.pagingPrefetchDistance
            )
        }
    }
    val viewModel: FileManagerViewModel = viewModel(
        key = "file_manager_main",
        factory = factory
    )

    FileManagerHost(
        viewModel = viewModel,
        fixedCategory = null,
        onOpenCategoryRoute = onOpenCategory,
        onNavigateToRoute = onNavigateToRoute,
        onNavigateBack = null,
        onNavigateToSend = onNavigateToSend,
        onNavigateToStorageAnalyzer = onNavigateToStorageAnalyzer,
        onOpenVault = onOpenVault,
        permissionManager = container.permissionManager,
        onInstallApkFile = { file -> container.applicationInstallationManager.startInstallationFromFile(file) },
        bottomBarClearance = bottomBarClearance,
        modifier = modifier
    )
}

@Composable
fun FileCategoryDetailScreen(
    category: FilesHubCategory,
    onNavigateBack: () -> Unit,
    onNavigateToSend: () -> Unit,
    onOpenVault: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val container = LocalAppContainer.current
    val factory = remember(container, category) {
        val perf = container.devicePerformanceProfile
        shareFlowViewModelFactory {
            FileManagerViewModel(
                fileManagerRepository = container.fileManagerRepository,
                storageAnalyzerRepository = container.storageAnalyzerRepository,
                sessionController = container.localSessionController,
                initialCategory = category.domainCategory,
                pageSize = perf.pagingPageSize,
                prefetchDistance = perf.pagingPrefetchDistance
            )
        }
    }
    val viewModel: FileManagerViewModel = viewModel(
        key = "file_manager_category_${category.name}",
        factory = factory
    )

    FileManagerHost(
        viewModel = viewModel,
        fixedCategory = category,
        onOpenCategoryRoute = {},
        onNavigateBack = onNavigateBack,
        onNavigateToSend = onNavigateToSend,
        onNavigateToStorageAnalyzer = {},
        onOpenVault = onOpenVault,
        permissionManager = container.permissionManager,
        onInstallApkFile = { file -> container.applicationInstallationManager.startInstallationFromFile(file) },
        modifier = modifier
    )
}

@Composable
internal fun FileManagerHost(
    viewModel: FileManagerViewModel,
    fixedCategory: FilesHubCategory?,
    onOpenCategoryRoute: (FilesHubCategory) -> Unit = {},
    onNavigateBack: (() -> Unit)?,
    onNavigateToSend: () -> Unit,
    onNavigateToStorageAnalyzer: () -> Unit,
    onNavigateToRoute: (String) -> Unit = {},
    onOpenVault: () -> Unit = {},
    permissionManager: PermissionManager? = null,
    onInstallApkFile: (suspend (java.io.File) -> Unit)? = null,
    bottomBarClearance: androidx.compose.ui.unit.Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resolvedPermissionManager = permissionManager ?: remember(context) {
        PermissionManager(context.applicationContext)
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pagedFiles = viewModel.pagedFiles.collectAsLazyPagingItems()
    val snackbarHostState = remember { SnackbarHostState() }
    var showFolderPermissionInfo by rememberSaveable { mutableStateOf(false) }
    var showAllFilesPermissionInfo by rememberSaveable { mutableStateOf(false) }

    val shareChooserTitle = stringResource(R.string.files_share_chooser_title)
    val shareErrorText = stringResource(R.string.files_feedback_share_error)
    val settingsOpenErrorText = stringResource(R.string.files_all_files_settings_open_error)
    val deviceStorageLabel = stringResource(R.string.files_source_shared_storage)

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun launchAllFilesAccessSettings() {
        val launched = resolvedPermissionManager.launchManageAllFilesAccessSettings(context)
        if (!launched) {
            viewModel.showFeedback(settingsOpenErrorText)
        }
    }

    val safTreePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.onDirectoryPicked(treeUri.toString())
        }
    }

    val targetDirTreePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.onDirectoryPicked(treeUri.toString())
            viewModel.executeTransferToDirectory(treeUri.toString())
        }
    }

    val safDocsPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val inspected = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    SafDocumentInspector.inspectUris(context, uris, FileSource.SAF_DOCUMENT)
                }
                viewModel.onFilesPicked(inspected)
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val inspected = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    SafDocumentInspector.inspectUris(context, uris, FileSource.PHOTO_PICKER)
                }
                viewModel.onFilesPicked(inspected)
            }
        }
    }

    BackHandler(enabled = uiState.isSelectionMode || (fixedCategory == null && uiState.browseMode == FileBrowseMode.DIRECTORY)) {
        when {
            uiState.isSelectionMode -> viewModel.clearSelection()
            fixedCategory == null && uiState.browseMode == FileBrowseMode.DIRECTORY -> viewModel.navigateUpDirectory()
        }
    }

    LaunchedEffect(uiState.feedbackMessage) {
        val msg = uiState.feedbackMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeFeedback()
        }
    }

    fun triggerShare(entries: List<LocalFileEntry>) {
        val ok = FileSharesheetHelper.shareFiles(context, entries, shareChooserTitle)
        if (!ok) {
            viewModel.showFeedback(shareErrorText)
        }
    }

    // Dialogs & Sheets
    if (showAllFilesPermissionInfo) {
        PermissionExplanationDialog(
            title = stringResource(R.string.perm_all_files_title),
            rationale = stringResource(R.string.perm_all_files_body),
            onGrantClick = {
                showAllFilesPermissionInfo = false
                launchAllFilesAccessSettings()
            },
            onDismiss = { showAllFilesPermissionInfo = false }
        )
    }

    if (showFolderPermissionInfo) {
        PermissionExplanationDialog(
            title = stringResource(R.string.files_permission_dialog_title),
            rationale = stringResource(R.string.files_permission_dialog_body),
            onGrantClick = {
                showFolderPermissionInfo = false
                safTreePicker.launch(null)
            },
            onDismiss = { showFolderPermissionInfo = false }
        )
    }

    if (uiState.showSortSheet) {
        SortOptionsSheet(
            currentSpec = uiState.sortSpec,
            onSelectSort = viewModel::updateSort,
            onDismiss = { viewModel.openSortSheet(false) }
        )
    }

    if (uiState.showCreateFolderDialog) {
        CreateFolderDialog(
            onConfirm = viewModel::createFolder,
            onDismiss = { viewModel.openCreateFolderDialog(false) }
        )
    }

    uiState.renameTarget?.let { target ->
        RenameFileDialog(
            initialName = target.displayName,
            onConfirm = { newName -> viewModel.renameFile(target, newName) },
            onDismiss = { viewModel.openRenameDialog(null) }
        )
    }

    if (uiState.showDeleteConfirm) {
        ConfirmationDialog(
            title = stringResource(R.string.files_delete_title, uiState.deleteTargets.size.toString()),
            body = stringResource(R.string.files_delete_body),
            confirmLabel = stringResource(R.string.files_action_delete),
            onConfirm = viewModel::confirmDelete,
            onDismiss = viewModel::dismissDeleteConfirm,
            isDestructive = true,
            confirmTestTag = "files_delete_confirm_button"
        )
    }

    uiState.pendingTransferOperation?.let { op ->
        TargetDirectoryPickerDialog(
            operation = op,
            writableDirectories = uiState.grantedDirectories.filter { it.isAccessible && it.canWrite },
            onSelectDirectory = viewModel::executeTransferToDirectory,
            onPickNewDirectory = { targetDirTreePicker.launch(null) },
            onDismiss = viewModel::cancelTransferOperation
        )
    }

    uiState.detailsTarget?.let { detailsFile ->
        FileDetailsSheet(
            file = detailsFile,
            sha256 = uiState.detailsSha256,
            isComputingSha256 = uiState.isComputingSha256,
            onComputeSha256 = viewModel::computeDetailsSha256,
            onDismiss = viewModel::closeDetails
        )
    }

    uiState.previewTarget?.let { previewFile ->
        val isApkFile = previewFile.category == FileCategory.APKS ||
            previewFile.displayName.endsWith(".apk", ignoreCase = true)
        val siblingImages = remember(pagedFiles.itemSnapshotList.items, previewFile.uriString) {
            if (previewFile.category == FileCategory.IMAGES ||
                previewFile.mimeType.startsWith("image/", ignoreCase = true)
            ) {
                pagedFiles.itemSnapshotList.items.filter {
                    it.category == FileCategory.IMAGES ||
                        it.mimeType.startsWith("image/", ignoreCase = true)
                }
            } else {
                emptyList()
            }
        }
        var activePreviewFile by remember(previewFile.uriString) { mutableStateOf(previewFile) }
        CustomFileViewerDialog(
            file = previewFile,
            textPreview = uiState.previewTextContent,
            isLoadingText = uiState.isPreviewLoading,
            siblingImages = siblingImages,
            onActiveFileChanged = { activePreviewFile = it },
            onSendWithShareFlow = {
                viewModel.closePreview()
                viewModel.queueSingleForShareFlowSend(activePreviewFile)
                onNavigateToSend()
            },
            onShareExternal = { triggerShare(listOf(activePreviewFile)) },
            onOpenExternal = { FileSharesheetHelper.openExternally(context, activePreviewFile) },
            onMoveToVaultSuccess = { message -> viewModel.showFeedback(message) },
            onOpenVaultSetup = {
                viewModel.closePreview()
                onOpenVault()
            },
            onInstallApk = if (isApkFile) {
                {
                    val parsedUri = runCatching { android.net.Uri.parse(previewFile.uriString) }.getOrNull()
                    val directFile = if (parsedUri?.scheme.equals("file", ignoreCase = true)) {
                        parsedUri?.path?.let { java.io.File(it) }
                    } else {
                        val root = com.example.shareflow.network.transfer.ChunkProcessor.defaultReceiveRoot(context)
                        java.io.File(root, previewFile.displayName).takeIf { it.exists() && it.isFile }
                    }
                    if (directFile != null && directFile.exists() && onInstallApkFile != null) {
                        scope.launch {
                            onInstallApkFile(directFile)
                        }
                    } else {
                        FileSharesheetHelper.openExternally(context, previewFile)
                    }
                }
            } else {
                null
            },
            onDismiss = viewModel::closePreview
        )
    }

    val screenTitle = when {
        fixedCategory != null -> stringResource(fixedCategory.titleRes)
        uiState.browseMode == FileBrowseMode.DIRECTORY ->
            uiState.breadcrumbs.lastOrNull()?.displayName ?: stringResource(R.string.files_title)
        else -> stringResource(R.string.files_title)
    }

    val topBackAction: (() -> Unit)? = when {
        onNavigateBack != null -> onNavigateBack
        uiState.browseMode == FileBrowseMode.DIRECTORY -> ({ viewModel.navigateUpDirectory() })
        else -> null
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = bottomBarClearance),
                snackbar = { data -> SFSnackbar(snackbarData = data) }
            )
        },
        topBar = {
            if (uiState.isSelectionMode) {
                FileSelectionActionBar(
                    selectedCount = uiState.selectedUris.size,
                    selectedBytes = uiState.selectedTotalBytes,
                    onClose = viewModel::clearSelection,
                    onSelectAll = viewModel::selectAllVisible,
                    onShare = { triggerShare(viewModel.getSelectedEntries()) },
                    onSend = {
                        if (viewModel.queueSelectedForShareFlowSend().isNotEmpty()) {
                            onNavigateToSend()
                        }
                    },
                    onCopy = {
                        viewModel.startTransferOperation(
                            PendingTransferOperation.COPY,
                            viewModel.getSelectedEntries()
                        )
                    },
                    onMove = {
                        viewModel.startTransferOperation(
                            PendingTransferOperation.MOVE,
                            viewModel.getSelectedEntries()
                        )
                    },
                    onDelete = { viewModel.requestDelete(viewModel.getSelectedEntries()) }
                )
            } else {
                ShareFlowTopBar(
                    title = screenTitle,
                    onNavigateBack = topBackAction,
                    actions = {
                        IconButton(
                            onClick = { viewModel.setSearchActive(!uiState.isSearchActive) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("files_search_toggle")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = stringResource(R.string.files_cd_search)
                            )
                        }
                        IconButton(
                            onClick = { viewModel.openSortSheet(true) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("files_sort_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = stringResource(R.string.files_cd_sort)
                            )
                        }
                        IconButton(
                            onClick = viewModel::toggleViewLayout,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("files_layout_toggle")
                        ) {
                            Icon(
                                imageVector = if (uiState.viewLayout == FileViewLayout.LIST) {
                                    Icons.Filled.GridView
                                } else {
                                    Icons.AutoMirrored.Filled.ViewList
                                },
                                contentDescription = stringResource(
                                    if (uiState.viewLayout == FileViewLayout.LIST) {
                                        R.string.files_cd_view_grid
                                    } else {
                                        R.string.files_cd_view_list
                                    }
                                )
                            )
                        }
                    }
                )
            }
        },
        floatingActionButton = {
            if (uiState.browseMode == FileBrowseMode.DIRECTORY && uiState.currentDirectoryWritable) {
                FloatingActionButton(
                    onClick = { viewModel.openCreateFolderDialog(true) },
                    modifier = Modifier
                        .padding(bottom = bottomBarClearance)
                        .testTag("files_create_folder_fab")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CreateNewFolder,
                        contentDescription = stringResource(R.string.files_action_create_folder)
                    )
                }
            }
        }
    ) { innerPadding ->
        FileManagerBody(
            uiState = uiState,
            pagedFiles = pagedFiles,
            fixedCategory = fixedCategory,
            bottomBarClearance = bottomBarClearance,
            onSearchQueryChange = viewModel::onSearchQueryChange,
            onClearSearch = { viewModel.setSearchActive(false) },
            onSelectFolder = { showFolderPermissionInfo = true },
            onPickFiles = {
                safDocsPicker.launch(
                    SafDocumentInspector.mimeTypesForCategory(fixedCategory?.domainCategory)
                )
            },
            onPickMedia = {
                photoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                )
            },
            onScanMedia = viewModel::scanAccessibleMedia,
            onNavigateToRoute = onNavigateToRoute,
            onSelectOverviewCategory = viewModel::setOverviewCategoryFilter,
            onOpenCategoryRoute = onOpenCategoryRoute,
            onOpenGrantedDirectory = viewModel::openGrantedDirectory,
            onRequestAllFilesAccess = { showAllFilesPermissionInfo = true },
            onBrowseSharedStorage = { viewModel.openSharedStorageRoot(deviceStorageLabel) },
            onRescanSharedStorage = { viewModel.rescanSharedStorage() },
            onNavigateBreadcrumb = viewModel::navigateToBreadcrumb,
            onNavigateToStorageAnalyzer = onNavigateToStorageAnalyzer,
            onItemClick = { entry ->
                when {
                    uiState.isSelectionMode -> viewModel.toggleSelection(entry.uriString)
                    entry.isDirectory -> viewModel.openSubfolder(entry)
                    else -> viewModel.openPreview(entry)
                }
            },
            onItemLongClick = { entry -> viewModel.toggleSelection(entry.uriString) },
            onToggleSelect = { entry -> viewModel.toggleSelection(entry.uriString) },
            onPreview = viewModel::openPreview,
            onDetails = viewModel::openDetails,
            onRename = { viewModel.openRenameDialog(it) },
            onCopy = { viewModel.startTransferOperation(PendingTransferOperation.COPY, listOf(it)) },
            onMove = { viewModel.startTransferOperation(PendingTransferOperation.MOVE, listOf(it)) },
            onShare = { triggerShare(listOf(it)) },
            onSend = {
                viewModel.queueSingleForShareFlowSend(it)
                onNavigateToSend()
            },
            onDelete = { viewModel.requestDelete(listOf(it)) },
            onRetry = { viewModel.refreshCurrentView() },
            onRegrantFolder = { safTreePicker.launch(null) },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        )
    }
}

@Composable
private fun FileManagerBody(
    uiState: FileManagerUiState,
    pagedFiles: LazyPagingItems<LocalFileEntry>,
    fixedCategory: FilesHubCategory?,
    bottomBarClearance: androidx.compose.ui.unit.Dp = 0.dp,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSelectFolder: () -> Unit,
    onPickFiles: () -> Unit,
    onPickMedia: () -> Unit,
    onScanMedia: () -> Unit,
    onNavigateToRoute: (String) -> Unit,
    onSelectOverviewCategory: (FileCategory?) -> Unit,
    onOpenCategoryRoute: (FilesHubCategory) -> Unit,
    onOpenGrantedDirectory: (GrantedDirectory) -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onBrowseSharedStorage: () -> Unit,
    onRescanSharedStorage: () -> Unit,
    onNavigateBreadcrumb: (Int) -> Unit,
    onNavigateToStorageAnalyzer: () -> Unit,
    onItemClick: (LocalFileEntry) -> Unit,
    onItemLongClick: (LocalFileEntry) -> Unit,
    onToggleSelect: (LocalFileEntry) -> Unit,
    onPreview: (LocalFileEntry) -> Unit,
    onDetails: (LocalFileEntry) -> Unit,
    onRename: (LocalFileEntry) -> Unit,
    onCopy: (LocalFileEntry) -> Unit,
    onMove: (LocalFileEntry) -> Unit,
    onShare: (LocalFileEntry) -> Unit,
    onSend: (LocalFileEntry) -> Unit,
    onDelete: (LocalFileEntry) -> Unit,
    onRetry: () -> Unit,
    onRegrantFolder: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = ShareFlowDesign.spacing
    val listTag = if (fixedCategory != null) {
        "files_category_detail_${fixedCategory.name.lowercase()}"
    } else {
        "files_screen_list"
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (uiState.isOperationBusy) {
            ShareFlowSignatureProgressBar(modifier = Modifier.fillMaxWidth())
        }

        if (uiState.isSearchActive) {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text(stringResource(R.string.files_search_placeholder)) },
                shape = ShareFlowDesign.shapes.input,
                colors = com.example.shareflow.core.designsystem.components.ShareFlowInputDefaults.outlinedTextFieldColors(),
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    IconButton(
                        onClick = onClearSearch,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.files_cd_clear_search)
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = spacing.maxContentWidth)
                    .padding(horizontal = spacing.screenHorizontal, vertical = spacing.xs)
                    .testTag("files_search_input")
            )
        }

        if (uiState.browseMode == FileBrowseMode.DIRECTORY && uiState.breadcrumbs.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = spacing.screenHorizontal),
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = spacing.maxContentWidth)
                    .testTag("files_breadcrumbs_bar")
            ) {
                itemsIndexed(uiState.breadcrumbs) { idx, crumb ->
                    AssistChip(
                        onClick = { onNavigateBreadcrumb(idx) },
                        label = { Text(crumb.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = if (idx == 0) {
                            { Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        shape = ShareFlowDesign.shapes.chip,
                        colors = com.example.shareflow.core.designsystem.components.ShareFlowChipDefaults.assistChipColors(supportingPeach = idx == 0),
                        border = com.example.shareflow.core.designsystem.components.ShareFlowChipDefaults.assistChipBorder(supportingPeach = idx == 0)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            if (uiState.sharedStorageState.isBackgroundSyncing && pagedFiles.itemCount > 0) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .testTag("files_background_sync_indicator")
                )
            }
            if (uiState.viewLayout == FileViewLayout.GRID) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = spacing.maxContentWidth)
                        .testTag(listTag),
                    contentPadding = PaddingValues(
                        start = spacing.screenHorizontal,
                        end = spacing.screenHorizontal,
                        top = spacing.md,
                        bottom = spacing.md + bottomBarClearance
                    ),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    if (fixedCategory == null && uiState.browseMode == FileBrowseMode.OVERVIEW) {
                        overviewHeaderGridItems(
                            uiState = uiState,
                            onSelectFolder = onSelectFolder,
                            onPickFiles = onPickFiles,
                            onPickMedia = onPickMedia,
                            onScanMedia = onScanMedia,
                            onNavigateToRoute = onNavigateToRoute,
                            onSelectOverviewCategory = onSelectOverviewCategory,
                            onOpenCategoryRoute = onOpenCategoryRoute,
                            onOpenGrantedDirectory = onOpenGrantedDirectory,
                            onRequestAllFilesAccess = onRequestAllFilesAccess,
                            onBrowseSharedStorage = onBrowseSharedStorage,
                            onRescanSharedStorage = onRescanSharedStorage,
                            onNavigateToStorageAnalyzer = onNavigateToStorageAnalyzer
                        )
                    } else if (fixedCategory != null) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "grid_cat_actions") {
                            CategoryToolbarActions(
                                onPickFiles = onPickFiles,
                                onPickMedia = onPickMedia,
                                onScanMedia = onScanMedia
                            )
                        }
                    }

                    if (uiState.isPermissionRevoked) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "grid_revoked") {
                            RevokedPermissionCard(onRegrant = onRegrantFolder)
                        }
                    } else if (uiState.errorMessage != null) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "grid_error") {
                            ErrorState(message = uiState.errorMessage, onRetry = onRetry)
                        }
                    } else if (uiState.isLoading && pagedFiles.itemCount == 0) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "grid_loading") {
                            LoadingState()
                        }
                    } else if (pagedFiles.itemCount == 0) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "grid_empty") {
                            FilesEmptyPlaceholder(uiState = uiState, fixedCategory = fixedCategory)
                        }
                    } else {
                        items(
                            count = pagedFiles.itemCount,
                            key = { idx -> pagedFiles.peek(idx)?.uriString ?: "grid_$idx" },
                            contentType = { idx ->
                                if (pagedFiles.peek(idx)?.isVisualMedia() == true) "media_grid" else "file_grid"
                            }
                        ) { index ->
                            val item = pagedFiles[index]
                            if (item != null) {
                                FileManagerGridTile(
                                    file = item,
                                    isSelectionMode = uiState.isSelectionMode,
                                    isSelected = item.uriString in uiState.selectedUris,
                                    onClick = { onItemClick(item) },
                                    onLongClick = { onItemLongClick(item) },
                                    onToggleSelect = { onToggleSelect(item) },
                                    onPreview = { onPreview(item) },
                                    onDetails = { onDetails(item) },
                                    onRename = { onRename(item) },
                                    onCopy = { onCopy(item) },
                                    onMove = { onMove(item) },
                                    onShare = { onShare(item) },
                                    onSend = { onSend(item) },
                                    onDelete = { onDelete(item) },
                                    modifier = Modifier.testTag("files_grid_item_${item.displayName}")
                                )
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = spacing.maxContentWidth)
                        .testTag(listTag),
                    contentPadding = PaddingValues(
                        start = spacing.screenHorizontal,
                        end = spacing.screenHorizontal,
                        top = spacing.md,
                        bottom = spacing.md + bottomBarClearance
                    ),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    if (fixedCategory == null && uiState.browseMode == FileBrowseMode.OVERVIEW) {
                        overviewHeaderListItems(
                            uiState = uiState,
                            onSelectFolder = onSelectFolder,
                            onPickFiles = onPickFiles,
                            onPickMedia = onPickMedia,
                            onScanMedia = onScanMedia,
                            onNavigateToRoute = onNavigateToRoute,
                            onSelectOverviewCategory = onSelectOverviewCategory,
                            onOpenCategoryRoute = onOpenCategoryRoute,
                            onOpenGrantedDirectory = onOpenGrantedDirectory,
                            onRequestAllFilesAccess = onRequestAllFilesAccess,
                            onBrowseSharedStorage = onBrowseSharedStorage,
                            onRescanSharedStorage = onRescanSharedStorage,
                            onNavigateToStorageAnalyzer = onNavigateToStorageAnalyzer
                        )
                    } else if (fixedCategory != null) {
                        item(key = "cat_actions") {
                            CategoryToolbarActions(
                                onPickFiles = onPickFiles,
                                onPickMedia = onPickMedia,
                                onScanMedia = onScanMedia
                            )
                        }
                    }

                    if (uiState.isPermissionRevoked) {
                        item(key = "list_revoked") {
                            RevokedPermissionCard(onRegrant = onRegrantFolder)
                        }
                    } else if (uiState.errorMessage != null) {
                        item(key = "list_error") {
                            ErrorState(message = uiState.errorMessage, onRetry = onRetry)
                        }
                    } else if (uiState.isLoading && pagedFiles.itemCount == 0) {
                        item(key = "list_loading") {
                            LoadingState()
                        }
                    } else if (pagedFiles.itemCount == 0) {
                        item(key = "list_empty") {
                            FilesEmptyPlaceholder(uiState = uiState, fixedCategory = fixedCategory)
                        }
                    } else {
                        items(
                            count = pagedFiles.itemCount,
                            key = { idx -> pagedFiles.peek(idx)?.uriString ?: "list_$idx" },
                            contentType = { "file_row" }
                        ) { index ->
                            val item = pagedFiles[index]
                            if (item != null) {
                                FileManagerListRow(
                                    file = item,
                                    isSelectionMode = uiState.isSelectionMode,
                                    isSelected = item.uriString in uiState.selectedUris,
                                    onClick = { onItemClick(item) },
                                    onLongClick = { onItemLongClick(item) },
                                    onToggleSelect = { onToggleSelect(item) },
                                    onPreview = { onPreview(item) },
                                    onDetails = { onDetails(item) },
                                    onRename = { onRename(item) },
                                    onCopy = { onCopy(item) },
                                    onMove = { onMove(item) },
                                    onShare = { onShare(item) },
                                    onSend = { onSend(item) },
                                    onDelete = { onDelete(item) },
                                    modifier = Modifier.testTag("files_list_item_${item.displayName}")
                                )
                            }
                        }
                    }

                    item(key = "files_bottom_spacer") {
                        Spacer(modifier = Modifier.height(spacing.lg))
                    }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.overviewHeaderListItems(
    uiState: FileManagerUiState,
    onSelectFolder: () -> Unit,
    onPickFiles: () -> Unit,
    onPickMedia: () -> Unit,
    onScanMedia: () -> Unit,
    onNavigateToRoute: (String) -> Unit,
    onSelectOverviewCategory: (FileCategory?) -> Unit,
    onOpenCategoryRoute: (FilesHubCategory) -> Unit,
    onOpenGrantedDirectory: (GrantedDirectory) -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onBrowseSharedStorage: () -> Unit,
    onRescanSharedStorage: () -> Unit,
    onNavigateToStorageAnalyzer: () -> Unit
) {
    item(key = "overview_media_players") {
        OverviewMediaPlayersSection(
            summaries = uiState.categorySummaries,
            onNavigateToRoute = onNavigateToRoute
        )
    }

    item(key = "overview_storage") {
        val summary = uiState.storageSummary
        StorageIndicator(
            usedBytes = summary?.usedBytes ?: 0L,
            totalBytes = summary?.totalBytes ?: 0L,
            title = stringResource(R.string.home_section_storage),
            modifier = Modifier
                .clip(ShareFlowDesign.shapes.card)
                .clickable(onClick = onNavigateToStorageAnalyzer)
                .testTag("files_storage_indicator")
        )
    }

    item(key = "overview_actions") {
        OverviewQuickActionsRow(
            onSelectFolder = onSelectFolder,
            onScanMedia = onScanMedia,
            onPickMedia = onPickMedia,
            onPickFiles = onPickFiles
        )
    }

    item(key = "overview_directories") {
        OverviewDirectoriesSection(
            grantedDirectories = uiState.grantedDirectories,
            sharedStorageState = uiState.sharedStorageState,
            onSelectFolder = onSelectFolder,
            onOpenGrantedDirectory = onOpenGrantedDirectory,
            onRequestAllFilesAccess = onRequestAllFilesAccess,
            onBrowseSharedStorage = onBrowseSharedStorage,
            onRescanSharedStorage = onRescanSharedStorage
        )
    }

    item(key = "overview_accessible_header") {
        OverviewAccessibleFilesHeader(
            visibleEntriesCount = uiState.visibleEntriesCount,
            overviewCategoryFilter = uiState.overviewCategoryFilter,
            onOpenCategoryRoute = onOpenCategoryRoute
        )
    }

    item(key = "overview_inline_category_chips") {
        OverviewInlineCategoryFilterBar(
            selectedCategory = uiState.overviewCategoryFilter,
            onSelectCategory = onSelectOverviewCategory
        )
    }
}

private fun androidx.compose.foundation.lazy.grid.LazyGridScope.overviewHeaderGridItems(
    uiState: FileManagerUiState,
    onSelectFolder: () -> Unit,
    onPickFiles: () -> Unit,
    onPickMedia: () -> Unit,
    onScanMedia: () -> Unit,
    onNavigateToRoute: (String) -> Unit,
    onSelectOverviewCategory: (FileCategory?) -> Unit,
    onOpenCategoryRoute: (FilesHubCategory) -> Unit,
    onOpenGrantedDirectory: (GrantedDirectory) -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onBrowseSharedStorage: () -> Unit,
    onRescanSharedStorage: () -> Unit,
    onNavigateToStorageAnalyzer: () -> Unit
) {
    item(span = { GridItemSpan(maxLineSpan) }, key = "grid_overview_media_players") {
        OverviewMediaPlayersSection(
            summaries = uiState.categorySummaries,
            onNavigateToRoute = onNavigateToRoute
        )
    }

    item(span = { GridItemSpan(maxLineSpan) }, key = "grid_overview_storage") {
        val summary = uiState.storageSummary
        StorageIndicator(
            usedBytes = summary?.usedBytes ?: 0L,
            totalBytes = summary?.totalBytes ?: 0L,
            title = stringResource(R.string.home_section_storage),
            modifier = Modifier
                .clip(ShareFlowDesign.shapes.card)
                .clickable(onClick = onNavigateToStorageAnalyzer)
                .testTag("files_storage_indicator")
        )
    }

    item(span = { GridItemSpan(maxLineSpan) }, key = "grid_overview_actions") {
        OverviewQuickActionsRow(
            onSelectFolder = onSelectFolder,
            onScanMedia = onScanMedia,
            onPickMedia = onPickMedia,
            onPickFiles = onPickFiles
        )
    }

    item(span = { GridItemSpan(maxLineSpan) }, key = "grid_overview_directories") {
        OverviewDirectoriesSection(
            grantedDirectories = uiState.grantedDirectories,
            sharedStorageState = uiState.sharedStorageState,
            onSelectFolder = onSelectFolder,
            onOpenGrantedDirectory = onOpenGrantedDirectory,
            onRequestAllFilesAccess = onRequestAllFilesAccess,
            onBrowseSharedStorage = onBrowseSharedStorage,
            onRescanSharedStorage = onRescanSharedStorage
        )
    }

    item(span = { GridItemSpan(maxLineSpan) }, key = "grid_overview_accessible_header") {
        OverviewAccessibleFilesHeader(
            visibleEntriesCount = uiState.visibleEntriesCount,
            overviewCategoryFilter = uiState.overviewCategoryFilter,
            onOpenCategoryRoute = onOpenCategoryRoute
        )
    }

    item(span = { GridItemSpan(maxLineSpan) }, key = "grid_overview_inline_category_chips") {
        OverviewInlineCategoryFilterBar(
            selectedCategory = uiState.overviewCategoryFilter,
            onSelectCategory = onSelectOverviewCategory
        )
    }
}

@Composable
private fun OverviewAccessibleFilesHeader(
    visibleEntriesCount: Int,
    overviewCategoryFilter: FileCategory?,
    onOpenCategoryRoute: (FilesHubCategory) -> Unit
) {
    val activeHubCategory = remember(overviewCategoryFilter) {
        overviewCategoryFilter?.let { active ->
            FilesHubCategory.entries.firstOrNull { it.domainCategory == active }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        SectionHeader(
            title = stringResource(R.string.files_section_accessible),
            modifier = Modifier.weight(1f)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (visibleEntriesCount > 0) {
                StatusPill(
                    label = stringResource(R.string.files_auto_indexed_count_format, visibleEntriesCount),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            if (activeHubCategory != null) {
                IconButton(
                    onClick = { onOpenCategoryRoute(activeHubCategory) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("files_open_filtered_category_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = stringResource(R.string.files_cd_open_category_detail),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun OverviewMediaPlayersSection(
    summaries: Map<FileCategory, CategoryCountSummary>,
    onNavigateToRoute: (String) -> Unit
) {
    val spacing = ShareFlowDesign.spacing
    val locale = ShareFlowDesign.locale
    Column(
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("files_unified_media_players")
    ) {
        SectionHeader(title = stringResource(R.string.files_section_media_studio))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            UnifiedMediaPlayerTile(
                title = stringResource(R.string.media_photos_title),
                count = summaries[FileCategory.IMAGES]?.count ?: 0,
                icon = Icons.Outlined.PhotoLibrary,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                locale = locale,
                onClick = { onNavigateToRoute(ShareFlowRoutes.IMAGE_GALLERY) },
                testTag = "media_card_photos",
                modifier = Modifier.weight(1f)
            )
            UnifiedMediaPlayerTile(
                title = stringResource(R.string.media_videos_title),
                count = summaries[FileCategory.VIDEOS]?.count ?: 0,
                icon = Icons.Outlined.PlayCircle,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                locale = locale,
                onClick = { onNavigateToRoute(ShareFlowRoutes.VIDEO_PLAYER) },
                testTag = "media_card_videos",
                modifier = Modifier.weight(1f)
            )
            UnifiedMediaPlayerTile(
                title = stringResource(R.string.media_music_title),
                count = summaries[FileCategory.AUDIO]?.count ?: 0,
                icon = Icons.Outlined.LibraryMusic,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                locale = locale,
                onClick = { onNavigateToRoute(ShareFlowRoutes.MUSIC_PLAYER) },
                testTag = "media_card_music",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun UnifiedMediaPlayerTile(
    title: String,
    count: Int,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    locale: java.util.Locale,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val spacing = ShareFlowDesign.spacing
    val formattedCount = remember(count, locale) {
        ShareFlowFormatters.formatCount(count, locale)
    }
    com.example.shareflow.core.designsystem.components.SFGlassCard(
        shape = ShareFlowDesign.shapes.card,
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = spacing.sm, vertical = spacing.sm),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = containerColor,
                contentColor = contentColor,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formattedCount,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun OverviewInlineCategoryFilterBar(
    selectedCategory: FileCategory?,
    onSelectCategory: (FileCategory?) -> Unit
) {
    val spacing = ShareFlowDesign.spacing
    val fileOnlyCategories = remember {
        FilesHubCategory.entries.filterNot {
            it == FilesHubCategory.IMAGES ||
                it == FilesHubCategory.VIDEOS ||
                it == FilesHubCategory.AUDIO
        }
    }
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("files_inline_category_filters")
    ) {
        item(key = "filter_all") {
            androidx.compose.material3.FilterChip(
                selected = selectedCategory == null,
                onClick = { onSelectCategory(null) },
                label = {
                    Text(
                        text = stringResource(R.string.files_filter_all),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                shape = ShareFlowDesign.shapes.chip,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("files_filter_chip_all")
            )
        }
        items(fileOnlyCategories, key = { "filter_${it.name}" }) { hubCat ->
            val selected = selectedCategory == hubCat.domainCategory
            androidx.compose.material3.FilterChip(
                selected = selected,
                onClick = { onSelectCategory(hubCat.domainCategory) },
                leadingIcon = {
                    Icon(
                        imageVector = hubCat.icon,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = {
                    Text(
                        text = stringResource(hubCat.titleRes),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                shape = ShareFlowDesign.shapes.chip,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("files_filter_chip_${hubCat.name.lowercase()}")
            )
        }
    }
}

@Composable
private fun OverviewQuickActionsRow(
    onSelectFolder: () -> Unit,
    onScanMedia: () -> Unit,
    onPickMedia: () -> Unit,
    onPickFiles: () -> Unit
) {
    val spacing = ShareFlowDesign.spacing
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        modifier = Modifier.fillMaxWidth()
    ) {
        item(key = "act_folder") {
            AssistChip(
                onClick = onSelectFolder,
                label = { Text(stringResource(R.string.files_browse_folder_action)) },
                leadingIcon = { Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp)) },
                shape = ShareFlowDesign.shapes.chip,
                colors = com.example.shareflow.core.designsystem.components.ShareFlowChipDefaults.assistChipColors(supportingPeach = true),
                border = com.example.shareflow.core.designsystem.components.ShareFlowChipDefaults.assistChipBorder(supportingPeach = true),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("files_select_folder_button")
            )
        }
        item(key = "act_scan") {
            AssistChip(
                onClick = onScanMedia,
                label = { Text(stringResource(R.string.files_scan_media_action)) },
                leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp)) },
                shape = ShareFlowDesign.shapes.chip,
                colors = com.example.shareflow.core.designsystem.components.ShareFlowChipDefaults.assistChipColors(),
                border = com.example.shareflow.core.designsystem.components.ShareFlowChipDefaults.assistChipBorder(),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("files_scan_media_button")
            )
        }
        item(key = "act_media") {
            AssistChip(
                onClick = onPickMedia,
                label = { Text(stringResource(R.string.files_pick_media_action)) },
                leadingIcon = { Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp)) },
                shape = ShareFlowDesign.shapes.chip,
                colors = com.example.shareflow.core.designsystem.components.ShareFlowChipDefaults.assistChipColors(),
                border = com.example.shareflow.core.designsystem.components.ShareFlowChipDefaults.assistChipBorder(),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("files_pick_media_button")
            )
        }
        item(key = "act_saf") {
            AssistChip(
                onClick = onPickFiles,
                label = { Text(stringResource(R.string.files_pick_saf_action)) },
                leadingIcon = { Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp)) },
                shape = ShareFlowDesign.shapes.chip,
                colors = com.example.shareflow.core.designsystem.components.ShareFlowChipDefaults.assistChipColors(),
                border = com.example.shareflow.core.designsystem.components.ShareFlowChipDefaults.assistChipBorder(),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("files_pick_saf_button")
            )
        }
    }
}

@Composable
private fun OverviewDirectoriesSection(
    grantedDirectories: List<GrantedDirectory>,
    sharedStorageState: SharedStorageIndexState,
    onSelectFolder: () -> Unit,
    onOpenGrantedDirectory: (GrantedDirectory) -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onBrowseSharedStorage: () -> Unit,
    onRescanSharedStorage: () -> Unit
) {
    val spacing = ShareFlowDesign.spacing
    val locale = ShareFlowDesign.locale
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        SectionHeader(title = stringResource(R.string.files_section_directories))

        when (sharedStorageState.permissionStatus) {
            AllFilesAccessStatus.GRANTED -> {
                com.example.shareflow.core.designsystem.components.SFGlassCard(
                    contentPadding = PaddingValues(spacing.md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("files_all_files_active_card")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FolderOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(
                                    if (sharedStorageState.phase == SharedStorageScanPhase.SCANNING) {
                                        R.string.files_all_files_scanning_title
                                    } else {
                                        R.string.files_all_files_active_title
                                    }
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (sharedStorageState.phase == SharedStorageScanPhase.SCANNING) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                text = stringResource(
                                    R.string.files_all_files_scanning_body,
                                    ShareFlowFormatters.formatCount(sharedStorageState.scannedFilesThisPass, locale),
                                    ShareFlowFormatters.formatCount(sharedStorageState.updatedFilesThisPass, locale)
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            val skippedSummary = ShareFlowFormatters.formatCount(
                                sharedStorageState.rootPaths.size.coerceAtLeast(1),
                                locale
                            )
                            Text(
                                text = stringResource(
                                    R.string.files_all_files_ready_body,
                                    ShareFlowFormatters.formatCount(sharedStorageState.indexedCount, locale),
                                    skippedSummary
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            com.example.shareflow.core.designsystem.components.PrimaryActionButton(
                                text = stringResource(R.string.files_all_files_browse_storage),
                                onClick = onBrowseSharedStorage,
                                leadingIcon = Icons.Filled.FolderOpen,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("files_browse_shared_storage_button")
                            )
                            SecondaryActionButton(
                                text = stringResource(R.string.files_all_files_rescan_action),
                                onClick = onRescanSharedStorage,
                                outlined = true,
                                leadingIcon = Icons.Filled.Refresh,
                                modifier = Modifier.testTag("files_rescan_storage_button")
                            )
                        }
                    }
                }
            }

            AllFilesAccessStatus.MISSING, AllFilesAccessStatus.REVOKED -> {
                val isRevoked = sharedStorageState.permissionStatus == AllFilesAccessStatus.REVOKED
                com.example.shareflow.core.designsystem.components.SFGlassCard(
                    contentPadding = PaddingValues(spacing.md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(
                            if (isRevoked) "files_all_files_revoked_card" else "files_all_files_access_card"
                        )
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            Icon(
                                imageVector = if (isRevoked) Icons.Filled.WarningAmber else Icons.Filled.FolderOpen,
                                contentDescription = null,
                                tint = if (isRevoked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(
                                    if (isRevoked) R.string.files_all_files_revoked_title
                                    else R.string.files_all_files_prompt_title
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = stringResource(
                                if (isRevoked) R.string.files_all_files_revoked_body
                                else R.string.files_all_files_prompt_body
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("files_directories_empty_hint")
                        )
                        com.example.shareflow.core.designsystem.components.PrimaryActionButton(
                            text = stringResource(R.string.files_all_files_grant_action),
                            onClick = onRequestAllFilesAccess,
                            leadingIcon = Icons.Filled.FolderOpen,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("files_all_files_grant_button")
                        )
                        SecondaryActionButton(
                            text = stringResource(R.string.files_all_files_fallback_action),
                            onClick = onSelectFolder,
                            outlined = true,
                            leadingIcon = Icons.Filled.FolderOpen,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("files_persistent_access_button")
                        )
                    }
                }
            }

            AllFilesAccessStatus.NOT_APPLICABLE_LEGACY -> {
                if (grantedDirectories.isEmpty()) {
                    com.example.shareflow.core.designsystem.components.SFGlassCard(
                        contentPadding = PaddingValues(spacing.md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("files_persistent_access_card")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(R.string.files_persistent_access_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = stringResource(R.string.files_persistent_access_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("files_directories_empty_hint")
                            )
                            com.example.shareflow.core.designsystem.components.PrimaryActionButton(
                                text = stringResource(R.string.files_persistent_access_action),
                                onClick = onSelectFolder,
                                leadingIcon = Icons.Filled.FolderOpen,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("files_persistent_access_button")
                            )
                        }
                    }
                }
            }
        }

        if (grantedDirectories.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(grantedDirectories, key = { it.treeUriString }) { dir ->
                    Surface(
                        onClick = { onOpenGrantedDirectory(dir) },
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.testTag("files_granted_dir_${dir.displayName}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = dir.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!dir.isAccessible) {
                                StatusPill(
                                    label = stringResource(R.string.files_inaccessible_badge),
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                                )
                            } else if (!dir.canWrite) {
                                StatusPill(
                                    label = stringResource(R.string.files_readonly_badge),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryToolbarActions(
    onPickFiles: () -> Unit,
    onPickMedia: () -> Unit,
    onScanMedia: () -> Unit
) {
    val spacing = ShareFlowDesign.spacing
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        modifier = Modifier.fillMaxWidth()
    ) {
        item(key = "cat_pick_saf") {
            AssistChip(
                onClick = onPickFiles,
                label = { Text(stringResource(R.string.files_pick_saf_action)) },
                leadingIcon = { Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp)) },
                shape = ShareFlowDesign.shapes.chip,
                colors = com.example.shareflow.core.designsystem.components.ShareFlowChipDefaults.assistChipColors(supportingPeach = true),
                border = com.example.shareflow.core.designsystem.components.ShareFlowChipDefaults.assistChipBorder(supportingPeach = true),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("files_category_pick_button")
            )
        }
        item(key = "cat_pick_media") {
            AssistChip(
                onClick = onPickMedia,
                label = { Text(stringResource(R.string.files_pick_media_action)) },
                leadingIcon = { Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp)) },
                shape = ShareFlowDesign.shapes.chip,
                colors = com.example.shareflow.core.designsystem.components.ShareFlowChipDefaults.assistChipColors(),
                border = com.example.shareflow.core.designsystem.components.ShareFlowChipDefaults.assistChipBorder(),
                modifier = Modifier.minimumInteractiveComponentSize()
            )
        }
        item(key = "cat_scan") {
            AssistChip(
                onClick = onScanMedia,
                label = { Text(stringResource(R.string.files_scan_media_action)) },
                leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp)) },
                shape = ShareFlowDesign.shapes.chip,
                colors = com.example.shareflow.core.designsystem.components.ShareFlowChipDefaults.assistChipColors(),
                border = com.example.shareflow.core.designsystem.components.ShareFlowChipDefaults.assistChipBorder(),
                modifier = Modifier.minimumInteractiveComponentSize()
            )
        }
    }
}

@Composable
private fun RevokedPermissionCard(onRegrant: () -> Unit) {
    val spacing = ShareFlowDesign.spacing
    Surface(
        shape = ShareFlowDesign.shapes.card,
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("files_permission_revoked_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
                Text(
                    text = stringResource(R.string.files_permission_revoked_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = stringResource(R.string.files_permission_revoked_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SecondaryActionButton(
                text = stringResource(R.string.files_action_regrant),
                onClick = onRegrant,
                leadingIcon = Icons.Filled.FolderOpen,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("files_regrant_button")
            )
        }
    }
}

@Composable
private fun FilesEmptyPlaceholder(
    uiState: FileManagerUiState,
    fixedCategory: FilesHubCategory?
) {
    if (uiState.browseMode == FileBrowseMode.DIRECTORY) {
        EmptyState(
            icon = Icons.Filled.FolderOpen,
            title = stringResource(R.string.files_directory_empty_title),
            body = stringResource(R.string.files_directory_empty_body),
            modifier = Modifier.testTag("files_directory_empty")
        )
    } else {
        val label = fixedCategory?.let { stringResource(it.titleRes) }
            ?: stringResource(R.string.files_title)
        EmptyState(
            icon = fixedCategory?.icon ?: Icons.Filled.FolderOpen,
            title = stringResource(R.string.files_category_empty_title, label),
            body = stringResource(R.string.files_category_empty_body),
            modifier = Modifier.testTag("files_category_empty")
        )
    }
}
