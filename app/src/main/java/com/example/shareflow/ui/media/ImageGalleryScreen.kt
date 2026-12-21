package com.example.shareflow.ui.media

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material.icons.filled.ZoomOutMap
import java.util.Locale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.shareflow.core.common.ShareFlowFormatters
import com.example.shareflow.core.common.rememberPreviewImageRequest
import com.example.shareflow.core.common.rememberThumbnailImageRequest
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
import com.example.shareflow.domain.model.MediaImageItem
import com.example.shareflow.ui.viewer.CustomFileViewerDialog
import com.example.shareflow.ui.viewer.toViewerFileEntry
import kotlinx.coroutines.launch

private val GALLERY_BOTTOM_SCRIM_BRUSH = Brush.verticalGradient(
    colors = listOf(
        Color.Transparent,
        Color.Black.copy(alpha = 0.66f)
    )
)

private val GALLERY_VIEWER_TOP_SCRIM = Brush.verticalGradient(
    colors = listOf(
        Color.Black.copy(alpha = 0.78f),
        Color.Black.copy(alpha = 0.35f),
        Color.Transparent
    )
)

private val GALLERY_VIEWER_BOTTOM_SCRIM = Brush.verticalGradient(
    colors = listOf(
        Color.Transparent,
        Color.Black.copy(alpha = 0.55f),
        Color.Black.copy(alpha = 0.85f)
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageGalleryScreen(
    onNavigateBack: () -> Unit,
    onNavigateToSend: () -> Unit = {},
    onOpenVault: () -> Unit = {},
    modifier: Modifier = Modifier,
    providedViewModel: ImageGalleryViewModel? = null
) {
    val container = LocalAppContainer.current
    val viewModel: ImageGalleryViewModel = providedViewModel
        ?: androidx.lifecycle.viewmodel.compose.viewModel(
            factory = shareFlowViewModelFactory {
                ImageGalleryViewModel(container.mediaCenterRepository)
            }
        )
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val spacing = ShareFlowDesign.spacing
    val locale = ShareFlowDesign.locale
    var vaultInspectImage by remember { mutableStateOf<MediaImageItem?>(null) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addPickedUris(uris.map { it.toString() })
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    fun shareImage(image: MediaImageItem) {
        val shareIntent = container.mediaCenterRepository.createShareImageIntent(image)
        if (shareIntent != null) {
            runCatching {
                context.startActivity(
                    Intent.createChooser(shareIntent, context.getString(R.string.media_gallery_share))
                )
            }
        }
    }

    fun sendImages(images: List<MediaImageItem>) {
        if (images.isEmpty()) return
        container.localSessionController.addSelectedFiles(images.map { it.toViewerFileEntry() })
        viewModel.clearSelection()
        viewModel.closeViewer()
        onNavigateToSend()
    }

    vaultInspectImage?.let { img ->
        val entry = remember(img) { img.toViewerFileEntry() }
        CustomFileViewerDialog(
            file = entry,
            onSendWithShareFlow = {
                vaultInspectImage = null
                viewModel.closeViewer()
                container.localSessionController.addSelectedFiles(listOf(entry))
                onNavigateToSend()
            },
            onShareExternal = { shareImage(img) },
            onMoveToVaultSuccess = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
            onOpenVaultSetup = {
                vaultInspectImage = null
                viewModel.closeViewer()
                onOpenVault()
            },
            onDismiss = { vaultInspectImage = null }
        )
    }

    val viewerIdx = uiState.viewerIndex
    val isViewerOpen = viewerIdx != null && uiState.visibleImages.isNotEmpty()

    if (uiState.isSelectionMode && !isViewerOpen) {
        BackHandler { viewModel.clearSelection() }
    }

    AnimatedContent(
        targetState = isViewerOpen,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "gallery_viewer_transition",
        modifier = modifier.fillMaxSize()
    ) { showFullscreen ->
        if (showFullscreen && viewerIdx != null && uiState.visibleImages.isNotEmpty()) {
            BackHandler { viewModel.closeViewer() }
            FullScreenImageViewer(
                images = uiState.visibleImages,
                initialIndex = viewerIdx,
                showMetadata = uiState.showMetadataSheet,
                onPageChanged = viewModel::updateViewerPage,
                onClose = viewModel::closeViewer,
                onToggleMetadata = viewModel::toggleMetadataSheet,
                onShare = ::shareImage,
                onSendWithShareFlow = { image -> sendImages(listOf(image)) },
                onMoveToVault = { image -> vaultInspectImage = image },
                onRequestDelete = viewModel::requestDelete
            )
        } else {
            Scaffold(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("image_gallery_screen"),
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        SFSnackbar(snackbarData = data)
                    }
                },
                topBar = {
                    if (uiState.isSelectionMode) {
                        ShareFlowTopBar(
                            title = stringResource(
                                R.string.media_gallery_selected_count,
                                uiState.selectedUris.size
                            ),
                            onNavigateBack = viewModel::clearSelection,
                            actions = {
                                IconButton(
                                    onClick = viewModel::selectAllVisible,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("gallery_select_all_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SelectAll,
                                        contentDescription = stringResource(R.string.media_gallery_select_all)
                                    )
                                }
                                IconButton(
                                    onClick = { sendImages(uiState.selectedImages) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("gallery_selection_send_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = stringResource(R.string.files_action_send)
                                    )
                                }
                                IconButton(
                                    onClick = viewModel::requestDeleteSelected,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("gallery_selection_delete_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = stringResource(R.string.action_delete),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                                IconButton(
                                    onClick = viewModel::clearSelection,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("gallery_selection_close_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.media_gallery_clear_selection)
                                    )
                                }
                            }
                        )
                    } else {
                        ShareFlowTopBar(
                            title = stringResource(R.string.media_gallery_title),
                            onNavigateBack = onNavigateBack,
                            actions = {
                                Box {
                                    IconButton(
                                        onClick = { sortMenuExpanded = true },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("gallery_sort_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Sort,
                                            contentDescription = stringResource(R.string.media_gallery_sort)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = sortMenuExpanded,
                                        onDismissRequest = { sortMenuExpanded = false }
                                    ) {
                                        SortMenuItem(
                                            label = stringResource(R.string.media_gallery_sort_newest),
                                            selected = uiState.sortOrder == GallerySortOrder.NEWEST_FIRST,
                                            testTag = "gallery_sort_newest",
                                            onClick = {
                                                sortMenuExpanded = false
                                                viewModel.setSortOrder(GallerySortOrder.NEWEST_FIRST)
                                            }
                                        )
                                        SortMenuItem(
                                            label = stringResource(R.string.media_gallery_sort_oldest),
                                            selected = uiState.sortOrder == GallerySortOrder.OLDEST_FIRST,
                                            testTag = "gallery_sort_oldest",
                                            onClick = {
                                                sortMenuExpanded = false
                                                viewModel.setSortOrder(GallerySortOrder.OLDEST_FIRST)
                                            }
                                        )
                                        SortMenuItem(
                                            label = stringResource(R.string.media_gallery_sort_largest),
                                            selected = uiState.sortOrder == GallerySortOrder.LARGEST_FIRST,
                                            testTag = "gallery_sort_largest",
                                            onClick = {
                                                sortMenuExpanded = false
                                                viewModel.setSortOrder(GallerySortOrder.LARGEST_FIRST)
                                            }
                                        )
                                        SortMenuItem(
                                            label = stringResource(R.string.media_gallery_sort_name),
                                            selected = uiState.sortOrder == GallerySortOrder.NAME_ASC,
                                            testTag = "gallery_sort_name",
                                            onClick = {
                                                sortMenuExpanded = false
                                                viewModel.setSortOrder(GallerySortOrder.NAME_ASC)
                                            }
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("gallery_add_photos_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AddPhotoAlternate,
                                        contentDescription = stringResource(R.string.media_gallery_pick_photos)
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.refresh() },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("gallery_refresh_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = stringResource(R.string.action_refresh)
                                    )
                                }
                            }
                        )
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (uiState.albums.isNotEmpty()) {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gallery_album_chips"),
                            contentPadding = PaddingValues(
                                horizontal = spacing.screenHorizontal,
                                vertical = spacing.xs
                            ),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            item(key = "album_all") {
                                FilterChip(
                                    selected = uiState.selectedAlbum == null,
                                    onClick = { viewModel.selectAlbum(null) },
                                    label = {
                                        Text(
                                            text = stringResource(
                                                R.string.media_gallery_all_photos,
                                                uiState.allImages.size
                                            )
                                        )
                                    },
                                    shape = ShareFlowDesign.shapes.chip,
                                    colors = ShareFlowChipDefaults.filterChipColors(),
                                    border = ShareFlowChipDefaults.filterChipBorder(
                                        selected = uiState.selectedAlbum == null
                                    ),
                                    modifier = Modifier.testTag("gallery_album_chip_all")
                                )
                            }
                            items(uiState.albums, key = { it.first }) { (albumName, count) ->
                                val albumSelected = uiState.selectedAlbum == albumName
                                FilterChip(
                                    selected = albumSelected,
                                    onClick = { viewModel.selectAlbum(albumName) },
                                    label = { Text(text = "$albumName ($count)") },
                                    shape = ShareFlowDesign.shapes.chip,
                                    colors = ShareFlowChipDefaults.filterChipColors(),
                                    border = ShareFlowChipDefaults.filterChipBorder(selected = albumSelected),
                                    modifier = Modifier.testTag(
                                        "gallery_album_chip_${albumName.lowercase().replace(' ', '_')}"
                                    )
                                )
                            }
                        }
                    }

                    when {
                        uiState.isLoading -> {
                            LoadingState(
                                message = stringResource(R.string.media_gallery_loading),
                                modifier = Modifier.testTag("gallery_loading")
                            )
                        }
                        uiState.errorMessage != null -> {
                            Box(modifier = Modifier.padding(spacing.screenHorizontal)) {
                                ErrorState(
                                    message = uiState.errorMessage.orEmpty(),
                                    onRetry = { viewModel.refresh() },
                                    modifier = Modifier.testTag("gallery_error")
                                )
                            }
                        }
                        uiState.visibleImages.isEmpty() -> {
                            Box(modifier = Modifier.padding(spacing.screenHorizontal)) {
                                EmptyState(
                                    icon = Icons.Filled.PhotoLibrary,
                                    title = stringResource(R.string.media_gallery_empty_title),
                                    body = stringResource(R.string.media_gallery_empty_body),
                                    actionLabel = stringResource(R.string.media_gallery_pick_photos),
                                    onAction = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.testTag("gallery_empty_state")
                                )
                            }
                        }
                        else -> {
                            val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 112.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("gallery_image_grid"),
                                contentPadding = PaddingValues(
                                    start = spacing.sm,
                                    top = spacing.xs,
                                    end = spacing.sm,
                                    bottom = spacing.md + navBarBottom
                                ),
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                verticalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                itemsIndexed(
                                    items = uiState.visibleImages,
                                    key = { _, img -> img.uriString }
                                ) { index, image ->
                                    val formattedSize = remember(image.sizeBytes, locale) {
                                        ShareFlowFormatters.formatBytes(image.sizeBytes, locale)
                                    }
                                    val isSelected = image.uriString in uiState.selectedUris
                                    val onTileClick = remember(index, image.uriString, uiState.isSelectionMode) {
                                        {
                                            if (uiState.isSelectionMode) {
                                                viewModel.toggleSelection(image.uriString)
                                            } else {
                                                viewModel.openViewer(index)
                                            }
                                        }
                                    }
                                    val onTileLongClick = remember(image.uriString) {
                                        { viewModel.toggleSelection(image.uriString) }
                                    }
                                    val onTileDetails = remember(index) {
                                        {
                                            viewModel.openViewer(index)
                                            viewModel.toggleMetadataSheet(true)
                                        }
                                    }
                                    val onTileShare = remember(image.uriString) { { shareImage(image) } }
                                    val onTileSend = remember(image.uriString) {
                                        { sendImages(listOf(image)) }
                                    }
                                    val onTileMoveToVault = remember(image.uriString) { { vaultInspectImage = image } }
                                    val onTileDelete = remember(image.uriString) { { viewModel.requestDelete(image) } }
                                    GalleryGridTile(
                                        image = image,
                                        index = index,
                                        formattedSize = formattedSize,
                                        isSelectionMode = uiState.isSelectionMode,
                                        isSelected = isSelected,
                                        onClick = onTileClick,
                                        onLongClick = onTileLongClick,
                                        onDetails = onTileDetails,
                                        onShare = onTileShare,
                                        onSend = onTileSend,
                                        onMoveToVault = onTileMoveToVault,
                                        onDelete = onTileDelete,
                                        modifier = Modifier.testTag("gallery_grid_item_$index")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    uiState.pendingDeleteImage?.let { pending ->
        val isBatch = uiState.pendingDeleteBatchCount > 1
        ConfirmationDialog(
            title = if (isBatch) {
                stringResource(R.string.media_gallery_delete_batch_title, uiState.pendingDeleteBatchCount)
            } else {
                stringResource(R.string.media_gallery_delete_title)
            },
            body = if (isBatch) {
                stringResource(R.string.media_gallery_delete_batch_body)
            } else {
                stringResource(R.string.media_gallery_delete_body, pending.displayName)
            },
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = viewModel::confirmDelete,
            onDismiss = viewModel::dismissDelete,
            isDestructive = true,
            confirmTestTag = "gallery_confirm_delete_button",
            dismissTestTag = "gallery_cancel_delete_button"
        )
    }

    if (uiState.showMetadataSheet) {
        uiState.currentViewerImage?.let { img ->
            ImageMetadataDialog(
                image = img,
                formattedSize = ShareFlowFormatters.formatBytes(img.sizeBytes, locale),
                formattedDate = if (img.dateModifiedEpochMillis > 0L) {
                    ShareFlowFormatters.formatTimestamp(img.dateModifiedEpochMillis, locale)
                } else {
                    null
                },
                isHydrating = uiState.isHydratingMetadata,
                onDismiss = { viewModel.toggleMetadataSheet(false) }
            )
        }
    }
}

@Composable
private fun SortMenuItem(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = {
            Text(
                text = label,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        },
        trailingIcon = if (selected) {
            {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        } else null,
        onClick = onClick,
        modifier = Modifier.testTag(testTag)
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GalleryGridTile(
    image: MediaImageItem,
    index: Int,
    formattedSize: String,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDetails: () -> Unit,
    onShare: () -> Unit,
    onSend: () -> Unit,
    onMoveToVault: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val thumbnailRequest = rememberThumbnailImageRequest(
        uriString = image.uriString,
        targetSizePx = ShareFlowDesign.performanceProfile.gridThumbnailMaxPx,
        isVideo = false,
        lastModifiedEpochMillis = image.dateModifiedEpochMillis
    )
    val cardShape = RoundedCornerShape(16.dp)
    val imageScale by animateFloatAsState(
        targetValue = if (isSelected) 0.90f else 1f,
        label = "gallery_tile_scale"
    )
    Surface(
        modifier = modifier
            .aspectRatio(0.9f)
            .clip(cardShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = if (isSelected) 4.dp else 1.dp,
        border = BorderStroke(
            width = if (isSelected) 2.5.dp else 0.75.dp,
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            }
        )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // 1. Full-bleed edge-to-edge downsampled thumbnail
            AsyncImage(
                model = thumbnailRequest,
                contentDescription = stringResource(R.string.files_category_images),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = imageScale
                        scaleY = imageScale
                    }
            )

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                )
            }

            // 2. Subtle frosted pill displaying ONLY file size (never file name on grid cards)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(GALLERY_BOTTOM_SCRIM_BRUSH)
                    .padding(horizontal = 7.dp, vertical = 7.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.42f),
                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.18f)),
                    modifier = Modifier.align(Alignment.BottomStart)
                ) {
                    Text(
                        text = formattedSize,
                        style = ShareFlowMonoStyle.copy(
                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                            .testTag("gallery_tile_size_$index")
                    )
                }
            }

            // 3. Top-start selection indicator in multi-select mode
            if (isSelectionMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color.Black.copy(alpha = 0.45f)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSelected) {
                            Icons.Filled.CheckCircle
                        } else {
                            Icons.Filled.RadioButtonUnchecked
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                // Top-end overflow menu button when browsing normally
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                ) {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("gallery_tile_action_$index")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.44f))
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.files_cd_more_options),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.files_action_preview)) },
                            leadingIcon = { Icon(Icons.Filled.Visibility, contentDescription = null) },
                            onClick = { menuExpanded = false; onClick() }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.files_action_details)) },
                            leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                            onClick = { menuExpanded = false; onDetails() }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.files_action_share)) },
                            leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                            onClick = { menuExpanded = false; onShare() }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.files_action_send)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null) },
                            onClick = { menuExpanded = false; onSend() }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.viewer_action_move_to_vault)) },
                            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                            onClick = { menuExpanded = false; onMoveToVault() }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete)) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = { menuExpanded = false; onDelete() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FullScreenImageViewer(
    images: List<MediaImageItem>,
    initialIndex: Int,
    showMetadata: Boolean,
    onPageChanged: (Int) -> Unit,
    onClose: () -> Unit,
    onToggleMetadata: (Boolean) -> Unit,
    onShare: (MediaImageItem) -> Unit,
    onSendWithShareFlow: (MediaImageItem) -> Unit,
    onMoveToVault: (MediaImageItem) -> Unit,
    onRequestDelete: (MediaImageItem) -> Unit
) {
    if (images.isEmpty()) return
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, images.lastIndex),
        pageCount = { images.size }
    )
    val filmstripState = rememberLazyListState()
    var chromeVisible by remember { mutableStateOf(true) }
    var isCurrentPageZoomed by remember { mutableStateOf(false) }

    LaunchedEffect(pagerState.currentPage, images.size) {
        isCurrentPageZoomed = false
        val safePage = pagerState.currentPage.coerceIn(0, images.lastIndex)
        onPageChanged(safePage)
        if (images.size > 1) {
            filmstripState.animateScrollToItem(safePage)
        }
    }

    val activeImage = images.getOrNull(pagerState.currentPage.coerceIn(0, images.lastIndex))

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("gallery_fullscreen_viewer")
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !isCurrentPageZoomed,
            pageSpacing = 12.dp,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val item = images[page]
            ZoomableImagePage(
                image = item,
                isCurrentPage = page == pagerState.currentPage,
                onSingleTap = { chromeVisible = !chromeVisible },
                onZoomChanged = { zoomed ->
                    if (page == pagerState.currentPage) {
                        isCurrentPageZoomed = zoomed
                    }
                }
            )
        }

        // Top floating overlay bar with real status bar + display cutout insets
        AnimatedVisibility(
            visible = chromeVisible,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GALLERY_VIEWER_TOP_SCRIM)
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("gallery_viewer_close_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = activeImage?.displayName.orEmpty(),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1} / ${images.size}",
                            style = ShareFlowMonoStyle.copy(
                                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                fontWeight = FontWeight.Medium
                            ),
                            color = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                if (activeImage != null) {
                    IconButton(
                        onClick = { onToggleMetadata(!showMetadata) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("gallery_viewer_info_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                                .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = stringResource(R.string.media_gallery_metadata),
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = { onShare(activeImage) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("gallery_viewer_share_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                                .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = stringResource(R.string.media_gallery_share),
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = { onRequestDelete(activeImage) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("gallery_viewer_delete_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                                .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }

        // Bottom floating glass filmstrip + action dock
        AnimatedVisibility(
            visible = chromeVisible && activeImage != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GALLERY_VIEWER_BOTTOM_SCRIM)
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xCC141418),
                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (images.size > 1) {
                            LazyRow(
                                state = filmstripState,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("gallery_viewer_filmstrip")
                            ) {
                                itemsIndexed(
                                    items = images,
                                    key = { _, img -> "strip_${img.uriString}" }
                                ) { idx, img ->
                                    val active = idx == pagerState.currentPage
                                    val stripReq = rememberThumbnailImageRequest(
                                        uriString = img.uriString,
                                        targetSizePx = 128,
                                        isVideo = false,
                                        lastModifiedEpochMillis = img.dateModifiedEpochMillis
                                    )
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(if (active) 48.dp else 40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .border(
                                                width = if (active) 2.dp else 0.75.dp,
                                                color = if (active) Color.White else Color.White.copy(alpha = 0.25f),
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            .clickable {
                                                scope.launch { pagerState.animateScrollToPage(idx) }
                                            }
                                    ) {
                                        AsyncImage(
                                            model = stripReq,
                                            contentDescription = stringResource(R.string.files_category_images),
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }

                        if (activeImage != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilledTonalButton(
                                    onClick = { onMoveToVault(activeImage) },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("gallery_viewer_vault_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.viewer_action_move_to_vault),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Button(
                                    onClick = { onSendWithShareFlow(activeImage) },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("gallery_viewer_send_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.viewer_action_send_shareflow),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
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
private fun ZoomableImagePage(
    image: MediaImageItem,
    isCurrentPage: Boolean,
    onSingleTap: () -> Unit,
    onZoomChanged: (Boolean) -> Unit
) {
    val maxPreviewPx = ShareFlowDesign.performanceProfile.previewMaxSizePx
    val previewRequest = rememberPreviewImageRequest(
        uriString = image.uriString,
        maxSizePx = maxPreviewPx
    )
    var scale by remember(image.uriString) { mutableFloatStateOf(1f) }
    var offset by remember(image.uriString) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(scale, isCurrentPage) {
        if (isCurrentPage) {
            onZoomChanged(scale > 1.05f)
        }
    }
    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage && scale != 1f) {
            scale = 1f
            offset = Offset.Zero
        }
    }

    fun clampOffset(raw: Offset, targetScale: Float): Offset {
        if (targetScale <= 1f || containerSize.width == 0 || containerSize.height == 0) {
            return Offset.Zero
        }
        val maxX = ((targetScale - 1f) * containerSize.width) / 2f
        val maxY = ((targetScale - 1f) * containerSize.height) / 2f
        return Offset(
            x = raw.x.coerceIn(-maxX, maxX),
            y = raw.y.coerceIn(-maxY, maxY)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(image.uriString) {
                detectTapGestures(
                    onTap = { onSingleTap() },
                    onDoubleTap = {
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                            offset = Offset.Zero
                        }
                    }
                )
            }
            .pointerInput(image.uriString) {
                // Only consume touch events when pinching (2+ pointers) or already zoomed in.
                // When at 1x with a single finger, leave events unconsumed so HorizontalPager
                // smoothly swipes left/right between previous and next images.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.count { it.pressed }
                        val isZooming = pointerCount >= 2
                        val isPanningWhileZoomed = scale > 1.05f && pointerCount >= 1
                        if (isZooming || isPanningWhileZoomed) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val nextScale = (scale * zoomChange).coerceIn(1f, 5f)
                            scale = nextScale
                            offset = if (nextScale > 1.02f) {
                                clampOffset(offset + panChange, nextScale)
                            } else {
                                Offset.Zero
                            }
                            if (isZooming || panChange != Offset.Zero) {
                                event.changes.forEach { change ->
                                    if (change.pressed) {
                                        change.consume()
                                    }
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = previewRequest,
            contentDescription = image.displayName,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
        )

        if (scale > 1.05f) {
            Surface(
                onClick = {
                    scale = 1f
                    offset = Offset.Zero
                },
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.62f),
                border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.25f)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 68.dp, end = 16.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("gallery_reset_zoom_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ZoomOutMap,
                        contentDescription = stringResource(R.string.viewer_action_reset_zoom),
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = String.format(Locale.US, "%.1fx", scale),
                        style = ShareFlowMonoStyle.copy(
                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun ImageMetadataDialog(
    image: MediaImageItem,
    formattedSize: String,
    formattedDate: String?,
    isHydrating: Boolean,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ShareFlowDesign.shapes.dialog,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = ShareFlowDesign.elevation.modal,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("gallery_metadata_dialog"),
        title = { Text(text = stringResource(R.string.media_gallery_metadata)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MetadataLine(stringResource(R.string.media_meta_name), image.displayName)
                MetadataLine(stringResource(R.string.media_meta_album), image.albumName)
                MetadataLine(stringResource(R.string.media_meta_mime), image.mimeType)
                MetadataLine(stringResource(R.string.media_meta_size), formattedSize)
                formattedDate?.let {
                    MetadataLine(stringResource(R.string.media_meta_date), it)
                }
                if (image.widthPx > 0 && image.heightPx > 0) {
                    MetadataLine(
                        stringResource(R.string.media_meta_resolution),
                        "${image.widthPx} × ${image.heightPx}"
                    )
                }
                image.cameraModel?.let {
                    MetadataLine(stringResource(R.string.media_meta_camera), it)
                }
                image.orientationLabel?.let {
                    MetadataLine(stringResource(R.string.media_meta_orientation), it)
                }
                if (isHydrating) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = stringResource(R.string.media_meta_loading_exif),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("gallery_metadata_close_button")
            ) {
                Text(text = stringResource(R.string.action_close))
            }
        }
    )
}

@Composable
private fun MetadataLine(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
