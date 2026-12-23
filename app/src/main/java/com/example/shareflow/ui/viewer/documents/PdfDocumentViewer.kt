package com.example.shareflow.ui.viewer.documents

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.shareflow.core.designsystem.theme.ShareFlowDesign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun PdfDocumentViewer(
    uriString: String,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onOpenExternal: (() -> Unit)?,
    modifier: Modifier = Modifier,
    applyBottomNavInset: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val spacing = ShareFlowDesign.spacing

    var session by remember(uriString) { mutableStateOf<SafePdfDocumentSession?>(null) }
    var isLoading by remember(uriString) { mutableStateOf(true) }
    var hasError by remember(uriString) { mutableStateOf(false) }

    var showSearch by remember(uriString) { mutableStateOf(false) }
    var searchQuery by remember(uriString) { mutableStateOf("") }
    var activeMatchIndex by remember(uriString) { mutableStateOf(0) }
    var showJumpDialog by remember(uriString) { mutableStateOf(false) }
    var jumpInput by remember(uriString) { mutableStateOf("") }

    var zoomScale by remember(uriString) { mutableFloatStateOf(1f) }
    var panOffset by remember(uriString) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var controlsVisible by remember(uriString) { mutableStateOf(true) }
    var nightReadingMode by remember(uriString) { mutableStateOf(false) }
    var rotationDegrees by remember(uriString) { mutableIntStateOf(0) }
    var resumedFromPage by remember(uriString) { mutableIntStateOf(0) }
    var didRestoreLastPage by remember(uriString) { mutableStateOf(false) }
    var isDraggingScrollbar by remember { mutableStateOf(false) }
    var scrollbarTargetPage by remember { mutableIntStateOf(0) }
    var bookmarks by remember(uriString) {
        mutableStateOf(PdfReaderPreferences.getBookmarks(context, uriString))
    }
    var showBookmarksDialog by remember(uriString) { mutableStateOf(false) }
    var showThumbnailsStrip by remember(uriString) { mutableStateOf(false) }
    var isSharingPage by remember(uriString) { mutableStateOf(false) }

    val printUnavailableText = stringResource(R.string.pdf_print_unavailable)
    val sharePageFailedText = stringResource(R.string.pdf_share_page_failed)
    val shareChooserTitle = stringResource(R.string.files_share_chooser_title)
    val nightInvertFilter = remember(nightReadingMode) {
        if (nightReadingMode) {
            ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        -0.90f, 0f, 0f, 0f, 230f,
                        0f, -0.90f, 0f, 0f, 230f,
                        0f, 0f, -0.90f, 0f, 230f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        } else {
            null
        }
    }

    LaunchedEffect(uriString) {
        isLoading = true
        hasError = false
        session?.close()
        session = null
        try {
            val opened = DocumentReaderEngine.openPdfSession(context, uriString)
            if (opened == null || opened.pageCount <= 0) {
                opened?.close()
                hasError = true
            } else {
                session = opened
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Throwable) {
            hasError = true
        } finally {
            isLoading = false
        }
    }

    DisposableEffect(session) {
        val current = session
        onDispose { current?.close() }
    }

    val activeSession = session
    val pageCount = activeSession?.pageCount ?: 0
    val currentPageIndex by remember {
        derivedStateOf { listState.firstVisibleItemIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0)) }
    }

    // Restore last-read page once when a document finishes opening
    LaunchedEffect(activeSession, uriString) {
        if (activeSession != null && !didRestoreLastPage && activeSession.pageCount > 1) {
            didRestoreLastPage = true
            val savedPage = PdfReaderPreferences.getLastPage(context, uriString)
                .coerceIn(0, activeSession.pageCount - 1)
            if (savedPage > 0) {
                listState.scrollToItem(savedPage)
                resumedFromPage = savedPage + 1
            }
        }
    }

    // Auto-hide the resumed-page hint pill after 3 seconds
    LaunchedEffect(resumedFromPage) {
        if (resumedFromPage > 0) {
            delay(3_000L)
            resumedFromPage = 0
        }
    }

    // Persist reading progress smoothly as the user scrolls
    LaunchedEffect(uriString, currentPageIndex, pageCount, didRestoreLastPage) {
        if (pageCount > 1 && didRestoreLastPage) {
            delay(350L)
            PdfReaderPreferences.saveLastPage(context, uriString, currentPageIndex)
        }
    }

    val searchMatches by remember(activeSession, searchQuery) {
        derivedStateOf {
            val q = searchQuery.trim()
            if (q.isEmpty() || activeSession == null) return@derivedStateOf emptyList()
            activeSession.searchablePageTexts.mapIndexedNotNull { idx, text ->
                if (text.contains(q, ignoreCase = true)) idx else null
            }
        }
    }

    LaunchedEffect(searchQuery, searchMatches) {
        activeMatchIndex = 0
        val firstMatchPage = searchMatches.firstOrNull()
        if (firstMatchPage != null && pageCount > 0) {
            listState.animateScrollToItem(firstMatchPage.coerceIn(0, pageCount - 1))
        }
    }

    fun clampOffset(raw: Offset, targetScale: Float): Offset {
        if (targetScale <= 1f || containerSize.width == 0 || containerSize.height == 0) {
            return Offset.Zero
        }
        val maxX = ((targetScale - 1f) * containerSize.width) / 2f
        val maxY = ((targetScale - 1f) * containerSize.height) / 2f
        return Offset(raw.x.coerceIn(-maxX, maxX), raw.y.coerceIn(-maxY, maxY))
    }

    val isDark = ShareFlowDesign.glass.isDark || nightReadingMode
    val canvasColor = if (isDark) Color(0xFF121317) else MaterialTheme.colorScheme.surfaceContainer
    val readingProgress by animateFloatAsState(
        targetValue = if (pageCount > 0) (currentPageIndex + 1f) / pageCount.toFloat() else 0f,
        label = "pdf_reading_progress"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(canvasColor)
            .testTag("pdf_document_viewer")
    ) {
        // Modern compact header bar with hairline reading progress bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 1.dp,
            shadowElevation = if (isDark) 0.dp else 1.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.sm, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.9f else 0.72f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.doc_viewer_pdf_label),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    if (pageCount > 0) {
                        Text(
                            text = "${(readingProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    if (zoomScale > 1.05f) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable {
                                    zoomScale = 1f
                                    panOffset = Offset.Zero
                                }
                                .testTag("pdf_zoom_reset_button")
                        ) {
                            Text(
                                text = "${(zoomScale * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isBookmarked = currentPageIndex in bookmarks
                        IconButton(
                            onClick = {
                                bookmarks = PdfReaderPreferences.toggleBookmark(context, uriString, currentPageIndex)
                            },
                            enabled = pageCount > 0,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("pdf_bookmark_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (isBookmarked) DocViewerBookmarkFilledIcon else DocViewerBookmarkOutlineIcon,
                                contentDescription = stringResource(
                                    if (isBookmarked) R.string.pdf_bookmark_remove_cd else R.string.pdf_bookmark_add_cd
                                ),
                                tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (bookmarks.isNotEmpty()) {
                            IconButton(
                                onClick = { showBookmarksDialog = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("pdf_bookmarks_list_button")
                            ) {
                                Text(
                                    text = "${bookmarks.size}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        if (pageCount > 1) {
                            IconButton(
                                onClick = { showThumbnailsStrip = !showThumbnailsStrip },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("pdf_thumbnails_toggle_button")
                            ) {
                                Icon(
                                    imageVector = DocViewerThumbnailsIcon,
                                    contentDescription = stringResource(R.string.pdf_thumbnails_cd),
                                    tint = if (showThumbnailsStrip) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                val sess = activeSession ?: return@IconButton
                                if (isSharingPage) return@IconButton
                                isSharingPage = true
                                scope.launch {
                                    try {
                                        val ok = withContext(Dispatchers.IO) {
                                            val bmp = sess.renderPage(currentPageIndex, 1080)
                                                ?: return@withContext false
                                            PdfPageShareHelper.sharePageBitmap(
                                                context = context,
                                                bitmap = bmp,
                                                pageNumberOneBased = currentPageIndex + 1,
                                                chooserTitle = shareChooserTitle
                                            )
                                        }
                                        if (!ok) {
                                            Toast.makeText(context, sharePageFailedText, Toast.LENGTH_SHORT).show()
                                        }
                                    } finally {
                                        isSharingPage = false
                                    }
                                }
                            },
                            enabled = pageCount > 0 && !isSharingPage,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("pdf_share_page_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = stringResource(R.string.pdf_share_page_cd),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = { nightReadingMode = !nightReadingMode },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("pdf_night_mode_button")
                        ) {
                            Icon(
                                imageVector = DocViewerNightModeIcon,
                                contentDescription = stringResource(R.string.pdf_night_mode_cd),
                                tint = if (nightReadingMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = { rotationDegrees = (rotationDegrees + 90) % 360 },
                            enabled = pageCount > 0,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("pdf_rotate_button")
                        ) {
                            Icon(
                                imageVector = DocViewerRotateIcon,
                                contentDescription = stringResource(R.string.pdf_rotate_cd),
                                tint = if (rotationDegrees != 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = {
                                val ok = PdfPrintHelper.printPdf(
                                    context = context,
                                    uriString = uriString,
                                    jobName = "ShareFlow_PDF"
                                )
                                if (!ok) {
                                    Toast.makeText(context, printUnavailableText, Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = pageCount > 0,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("pdf_print_button")
                        ) {
                            Icon(
                                imageVector = DocViewerPrintIcon,
                                contentDescription = stringResource(R.string.pdf_print_cd),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = { showSearch = !showSearch },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("pdf_search_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (showSearch) Icons.Filled.Close else Icons.Filled.Search,
                                contentDescription = stringResource(R.string.doc_viewer_search_button),
                                tint = if (showSearch) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = onToggleFullscreen,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("doc_viewer_fullscreen_button")
                        ) {
                            Icon(
                                imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                contentDescription = stringResource(R.string.doc_viewer_fullscreen),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = showSearch) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = spacing.sm, end = spacing.sm, bottom = spacing.xs)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(stringResource(R.string.doc_viewer_search_hint)) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                focusedBorderColor = MaterialTheme.colorScheme.primary
                            ),
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = stringResource(R.string.doc_viewer_close_search)
                                        )
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pdf_search_input")
                        )
                        val infoText = when {
                            activeSession == null || activeSession.searchablePageTexts.isEmpty() ->
                                stringResource(R.string.doc_viewer_pdf_search_unavailable)
                            searchQuery.isBlank() -> null
                            searchMatches.isEmpty() ->
                                stringResource(R.string.doc_viewer_search_no_matches)
                            else -> stringResource(R.string.doc_viewer_search_matches, searchMatches.size)
                        }
                        infoText?.let {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp, start = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (searchMatches.isNotEmpty()) {
                                        "$it (${activeMatchIndex + 1}/${searchMatches.size})"
                                    } else {
                                        it
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                if (searchMatches.size > 1) {
                                    IconButton(
                                        onClick = {
                                            val prevIdx = if (activeMatchIndex - 1 < 0) searchMatches.lastIndex else activeMatchIndex - 1
                                            activeMatchIndex = prevIdx
                                            scope.launch {
                                                listState.animateScrollToItem(searchMatches[prevIdx].coerceIn(0, (pageCount - 1).coerceAtLeast(0)))
                                            }
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("pdf_search_prev_match")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                            contentDescription = stringResource(R.string.doc_viewer_prev_match)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val nextIdx = (activeMatchIndex + 1) % searchMatches.size
                                            activeMatchIndex = nextIdx
                                            scope.launch {
                                                listState.animateScrollToItem(searchMatches[nextIdx].coerceIn(0, (pageCount - 1).coerceAtLeast(0)))
                                            }
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("pdf_search_next_match")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = stringResource(R.string.doc_viewer_next_match)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Hairline reading progress indicator
                if (pageCount > 0) {
                    LinearProgressIndicator(
                        progress = { readingProgress },
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                    )
                }
            }
        }

        // Body canvas + floating glass bottom pill dock
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { containerSize = it }
                .pointerInput(pageCount) {
                    detectTapGestures(
                        onTap = { controlsVisible = !controlsVisible },
                        onDoubleTap = {
                            if (zoomScale > 1.2f) {
                                zoomScale = 1f
                                panOffset = Offset.Zero
                            } else {
                                zoomScale = 2.25f
                            }
                        }
                    )
                }
                .pointerInput(pageCount) {
                    // Only consume pointer events when pinching (2+ fingers) or zoomed in,
                    // keeping vertical LazyColumn scrolling and flinging smooth at 1x zoom.
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val pointerCount = event.changes.count { it.pressed }
                            val isZooming = pointerCount >= 2
                            val isPanningWhileZoomed = zoomScale > 1.05f && pointerCount >= 1
                            if (isZooming || isPanningWhileZoomed) {
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val next = (zoomScale * zoomChange).coerceIn(1f, 4f)
                                zoomScale = next
                                panOffset = if (next > 1.02f) {
                                    clampOffset(panOffset + panChange, next)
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
            when {
                isLoading -> DocumentLoadingSkeleton()
                hasError || activeSession == null -> DocumentErrorState(
                    message = stringResource(R.string.doc_viewer_error_corrupt),
                    onOpenExternal = onOpenExternal
                )
                else -> {
                    val density = LocalDensity.current
                    val targetWidthPx = remember(containerSize.width, density) {
                        val fallback = with(density) { 360.dp.roundToPx() }
                        (if (containerSize.width > 0) containerSize.width else fallback).coerceIn(480, 1440)
                    }

                    // Prefetch adjacent pages into the LRU cache for smoother scrolling
                    LaunchedEffect(activeSession, currentPageIndex, targetWidthPx) {
                        if (currentPageIndex + 1 < pageCount) {
                            activeSession.prefetchPage(currentPageIndex + 1, targetWidthPx)
                        }
                        if (currentPageIndex - 1 >= 0) {
                            activeSession.prefetchPage(currentPageIndex - 1, targetWidthPx)
                        }
                    }

                    LazyColumn(
                        state = listState,
                        userScrollEnabled = zoomScale <= 1.05f,
                        contentPadding = PaddingValues(
                            start = 14.dp,
                            end = if (pageCount >= 4) 22.dp else 14.dp,
                            top = 14.dp,
                            bottom = if (pageCount > 0) 84.dp else 16.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = zoomScale
                                scaleY = zoomScale
                                translationX = panOffset.x
                                translationY = panOffset.y
                            }
                            .testTag("pdf_pages_list")
                    ) {
                        items(count = pageCount, key = { it }) { pageIdx ->
                            PdfPageCard(
                                session = activeSession,
                                pageIndex = pageIdx,
                                targetWidthPx = targetWidthPx,
                                rotationDegrees = rotationDegrees,
                                colorFilter = nightInvertFilter,
                                isNightMode = nightReadingMode
                            )
                        }
                    }

                    // Interactive fast vertical scrollbar for multi-page documents (4+ pages)
                    if (pageCount >= 4) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight()
                                .padding(top = 16.dp, bottom = 84.dp, end = 4.dp)
                                .width(28.dp)
                                .testTag("pdf_fast_scrollbar")
                        ) {
                            val trackHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
                            val thumbHeightDp = 42.dp
                            val thumbHeightPx = with(density) { thumbHeightDp.toPx() }
                            val usableTrackPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
                            val fraction = if (isDraggingScrollbar) {
                                scrollbarTargetPage.toFloat() / (pageCount - 1).coerceAtLeast(1)
                            } else {
                                currentPageIndex.toFloat() / (pageCount - 1).coerceAtLeast(1)
                            }.coerceIn(0f, 1f)
                            val thumbOffsetY = (fraction * usableTrackPx).roundToInt()

                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .width(4.dp)
                                    .align(Alignment.CenterEnd)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                            )
                            Surface(
                                shape = CircleShape,
                                color = if (isDraggingScrollbar) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                                },
                                shadowElevation = if (isDraggingScrollbar) 4.dp else 1.dp,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset { IntOffset(0, thumbOffsetY) }
                                    .width(if (isDraggingScrollbar) 10.dp else 7.dp)
                                    .height(thumbHeightDp)
                                    .pointerInput(pageCount, usableTrackPx) {
                                        detectVerticalDragGestures(
                                            onDragStart = { offset ->
                                                isDraggingScrollbar = true
                                                val target = ((thumbOffsetY + offset.y) / usableTrackPx)
                                                    .coerceIn(0f, 1f)
                                                val page = (target * (pageCount - 1)).roundToInt()
                                                scrollbarTargetPage = page
                                                scope.launch { listState.scrollToItem(page) }
                                            },
                                            onDragEnd = { isDraggingScrollbar = false },
                                            onDragCancel = { isDraggingScrollbar = false },
                                            onVerticalDrag = { change, dragAmount ->
                                                change.consume()
                                                val nextFraction = ((scrollbarTargetPage.toFloat() /
                                                    (pageCount - 1).coerceAtLeast(1)) +
                                                    (dragAmount / usableTrackPx)).coerceIn(0f, 1f)
                                                val page = (nextFraction * (pageCount - 1)).roundToInt()
                                                if (page != scrollbarTargetPage) {
                                                    scrollbarTargetPage = page
                                                    scope.launch { listState.scrollToItem(page) }
                                                }
                                            }
                                        )
                                    }
                            ) {}
                        }

                        // Floating page tooltip while dragging scrollbar
                        if (isDraggingScrollbar) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.inverseSurface,
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 36.dp)
                            ) {
                                Text(
                                    text = "${scrollbarTargetPage + 1} / $pageCount",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.inverseOnSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    // Subtle "Resumed from page X" banner
                    androidx.compose.animation.AnimatedVisibility(
                        visible = resumedFromPage > 0,
                        enter = fadeIn() + slideInVertically { -it / 2 },
                        exit = fadeOut() + slideOutVertically { -it / 2 },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.inverseSurface,
                            shadowElevation = 4.dp,
                            modifier = Modifier.testTag("pdf_resumed_banner")
                        ) {
                            Text(
                                text = stringResource(R.string.pdf_resumed_page_format, resumedFromPage),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.inverseOnSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // Optional page thumbnails strip for fast visual jumping
            androidx.compose.animation.AnimatedVisibility(
                visible = showThumbnailsStrip && controlsVisible && activeSession != null && pageCount > 1,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .then(if (applyBottomNavInset) Modifier.navigationBarsPadding() else Modifier)
                    .padding(bottom = 72.dp, start = 12.dp, end = 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.96f),
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("pdf_thumbnails_strip")
                    ) {
                        items(count = pageCount, key = { it }) { pageIdx ->
                            val isCurrent = pageIdx == currentPageIndex
                            val isSaved = pageIdx in bookmarks
                            var thumb by remember(activeSession, pageIdx) { mutableStateOf<Bitmap?>(null) }
                            LaunchedEffect(activeSession, pageIdx) {
                                val sess = activeSession ?: return@LaunchedEffect
                                thumb = withContext(Dispatchers.IO) {
                                    sess.renderPage(pageIdx, 160)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    width = if (isCurrent) 2.dp else 1.dp,
                                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                color = Color.White,
                                modifier = Modifier
                                    .width(52.dp)
                                    .height(68.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        scope.launch { listState.animateScrollToItem(pageIdx) }
                                    }
                                    .testTag("pdf_thumb_$pageIdx")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    thumb?.let { bmp ->
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "${pageIdx + 1}",
                                            contentScale = ContentScale.Crop,
                                            colorFilter = nightInvertFilter,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (isSaved) MaterialTheme.colorScheme.primary else Color(0xAA121317),
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = 3.dp)
                                    ) {
                                        Text(
                                            text = "${pageIdx + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Floating bottom pill navigation & zoom dock
            androidx.compose.animation.AnimatedVisibility(
                visible = controlsVisible && !isLoading && !hasError && pageCount > 0,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .then(if (applyBottomNavInset) Modifier.navigationBarsPadding() else Modifier)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = if (isDark) Color(0xE620222A) else MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.96f),
                    shadowElevation = 6.dp,
                    border = BorderStroke(
                        0.75.dp,
                        if (isDark) Color.White.copy(alpha = 0.14f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val prev = (currentPageIndex - 1).coerceAtLeast(0)
                                scope.launch { listState.animateScrollToItem(prev) }
                            },
                            enabled = currentPageIndex > 0,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("pdf_prev_page_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.doc_viewer_prev_page)
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.9f else 0.78f),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable {
                                    jumpInput = (currentPageIndex + 1).toString()
                                    showJumpDialog = true
                                }
                                .testTag("pdf_page_counter_chip")
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.doc_viewer_page_counter,
                                    currentPageIndex + 1,
                                    pageCount
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                val next = (currentPageIndex + 1).coerceAtMost(pageCount - 1)
                                scope.launch { listState.animateScrollToItem(next) }
                            },
                            enabled = currentPageIndex < pageCount - 1,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("pdf_next_page_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.doc_viewer_next_page)
                            )
                        }

                        VerticalDivider(
                            modifier = Modifier
                                .height(22.dp)
                                .padding(horizontal = 2.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                        )

                        IconButton(
                            onClick = {
                                val next = (zoomScale - 0.5f).coerceAtLeast(1f)
                                zoomScale = next
                                panOffset = clampOffset(panOffset, next)
                            },
                            enabled = zoomScale > 1f,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("pdf_zoom_out_button")
                        ) {
                            Icon(
                                imageVector = DocViewerMinusIcon,
                                contentDescription = stringResource(R.string.doc_viewer_zoom_out)
                            )
                        }
                        IconButton(
                            onClick = {
                                zoomScale = (zoomScale + 0.5f).coerceAtMost(4f)
                            },
                            enabled = zoomScale < 4f,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("pdf_zoom_in_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = stringResource(R.string.doc_viewer_zoom_in)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showBookmarksDialog) {
        val sortedBookmarks = remember(bookmarks) { bookmarks.sorted() }
        AlertDialog(
            onDismissRequest = { showBookmarksDialog = false },
            title = { Text(stringResource(R.string.pdf_bookmarks_dialog_title)) },
            text = {
                if (sortedBookmarks.isEmpty()) {
                    Text(stringResource(R.string.pdf_bookmarks_empty))
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        sortedBookmarks.forEach { pageIdx ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        showBookmarksDialog = false
                                        scope.launch {
                                            listState.animateScrollToItem(pageIdx.coerceIn(0, (pageCount - 1).coerceAtLeast(0)))
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.pdf_bookmark_page_item_format, pageIdx + 1),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                IconButton(
                                    onClick = {
                                        bookmarks = PdfReaderPreferences.toggleBookmark(context, uriString, pageIdx)
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.pdf_bookmark_remove_cd)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBookmarksDialog = false }) {
                    Text(stringResource(R.string.action_close))
                }
            },
            modifier = Modifier.testTag("pdf_bookmarks_dialog")
        )
    }

    if (showJumpDialog && pageCount > 0) {
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            title = { Text(stringResource(R.string.doc_viewer_jump_page)) },
            text = {
                OutlinedTextField(
                    value = jumpInput,
                    onValueChange = { raw -> jumpInput = raw.filter(Char::isDigit).take(5) },
                    label = { Text("1 – $pageCount") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = KeyboardActions(
                        onGo = {
                            val page = jumpInput.toIntOrNull()
                            if (page != null && page in 1..pageCount) {
                                showJumpDialog = false
                                scope.launch { listState.scrollToItem(page - 1) }
                            }
                        }
                    ),
                    modifier = Modifier.testTag("pdf_jump_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val page = jumpInput.toIntOrNull()
                        if (page != null && page in 1..pageCount) {
                            showJumpDialog = false
                            scope.launch { listState.scrollToItem(page - 1) }
                        }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(stringResource(R.string.doc_viewer_jump_page))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showJumpDialog = false },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }
}

@Composable
private fun PdfPageCard(
    session: SafePdfDocumentSession,
    pageIndex: Int,
    targetWidthPx: Int,
    rotationDegrees: Int = 0,
    colorFilter: ColorFilter? = null,
    isNightMode: Boolean = false
) {
    var bitmap by remember(session, pageIndex, targetWidthPx) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(session, pageIndex, targetWidthPx) {
        bitmap = session.renderPage(pageIndex, targetWidthPx)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isNightMode) Color(0xFF1A1B1E) else Color.White,
        shadowElevation = 4.dp,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pdf_page_$pageIndex")
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            val bmp = bitmap
            if (bmp != null && !bmp.isRecycled) {
                val aspect = if (bmp.height > 0) bmp.width.toFloat() / bmp.height.toFloat() else 0.707f
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = stringResource(R.string.doc_viewer_page_counter, pageIndex + 1, session.pageCount),
                    contentScale = ContentScale.FillWidth,
                    colorFilter = colorFilter,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(aspect)
                        .graphicsLayer {
                            rotationZ = rotationDegrees.toFloat()
                        }
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.707f)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                }
            }

            if (session.pageCount > 1) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.42f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                ) {
                    Text(
                        text = "${pageIndex + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun DocumentLoadingSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp)
            .testTag("doc_viewer_loading"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(strokeWidth = 2.5.dp)
        Text(
            text = stringResource(R.string.doc_viewer_loading),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        repeat(5) { idx ->
            val widthFrac = if (idx % 2 == 0) 1f else 0.76f
            Box(
                modifier = Modifier
                    .fillMaxWidth(widthFrac)
                    .height(14.dp)
                    .background(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(6.dp)
                    )
            )
        }
    }
}

@Composable
internal fun DocumentErrorState(
    message: String,
    onOpenExternal: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp)
            .testTag("doc_viewer_error"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(44.dp)
        )
        Text(
            text = stringResource(R.string.doc_viewer_error_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (onOpenExternal != null) {
            Button(
                onClick = onOpenExternal,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("doc_viewer_open_external_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.doc_viewer_open_externally))
            }
        }
    }
}

internal val DocViewerMinusIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "DocViewerMinus",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).path(fill = SolidColor(Color.Black)) {
        moveTo(19f, 13f)
        horizontalLineTo(5f)
        verticalLineTo(11f)
        horizontalLineTo(19f)
        close()
    }.build()
}

internal val DocViewerNightModeIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "DocViewerNightMode",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).path(fill = SolidColor(Color.Black)) {
        moveTo(12f, 3f)
        curveTo(7.03f, 3f, 3f, 7.03f, 3f, 12f)
        reflectiveCurveTo(7.03f, 21f, 12f, 21f)
        reflectiveCurveTo(21f, 16.97f, 21f, 12f)
        curveTo(21f, 11.54f, 20.96f, 11.08f, 20.9f, 10.64f)
        curveTo(19.92f, 12.01f, 18.32f, 12.9f, 16.5f, 12.9f)
        curveTo(13.52f, 12.9f, 11.1f, 10.48f, 11.1f, 7.5f)
        curveTo(11.1f, 5.68f, 11.99f, 4.08f, 13.36f, 3.1f)
        curveTo(12.92f, 3.04f, 12.46f, 3f, 12f, 3f)
        close()
    }.build()
}

internal val DocViewerRotateIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "DocViewerRotate",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).path(fill = SolidColor(Color.Black)) {
        moveTo(15.55f, 5.55f)
        lineTo(11f, 1f)
        verticalLineTo(4.07f)
        curveTo(7.06f, 4.56f, 4f, 7.92f, 4f, 12f)
        reflectiveCurveTo(7.05f, 19.44f, 11f, 19.93f)
        verticalLineTo(17.91f)
        curveTo(8.16f, 17.43f, 6f, 14.97f, 6f, 12f)
        reflectiveCurveTo(8.16f, 6.57f, 11f, 6.09f)
        verticalLineTo(10f)
        lineTo(15.55f, 5.55f)
        close()
        moveTo(19.93f, 11f)
        curveTo(19.76f, 9.61f, 19.21f, 8.3f, 18.39f, 7.21f)
        lineTo(16.96f, 8.64f)
        curveTo(17.43f, 9.33f, 17.75f, 10.14f, 17.91f, 11f)
        horizontalLineTo(19.93f)
        close()
        moveTo(13f, 17.9f)
        verticalLineTo(19.92f)
        curveTo(14.39f, 19.75f, 15.7f, 19.2f, 16.79f, 18.38f)
        lineTo(15.36f, 16.95f)
        curveTo(14.67f, 17.42f, 13.86f, 17.74f, 13f, 17.9f)
        close()
        moveTo(16.96f, 15.36f)
        lineTo(18.39f, 16.79f)
        curveTo(19.21f, 15.7f, 19.76f, 14.39f, 19.93f, 13f)
        horizontalLineTo(17.91f)
        curveTo(17.75f, 13.86f, 17.43f, 14.67f, 16.96f, 15.36f)
        close()
    }.build()
}

internal val DocViewerPrintIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "DocViewerPrint",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).path(fill = SolidColor(Color.Black)) {
        moveTo(19f, 8f)
        horizontalLineTo(5f)
        curveTo(3.34f, 8f, 2f, 9.34f, 2f, 11f)
        verticalLineTo(17f)
        horizontalLineTo(6f)
        verticalLineTo(21f)
        horizontalLineTo(18f)
        verticalLineTo(17f)
        horizontalLineTo(22f)
        verticalLineTo(11f)
        curveTo(22f, 9.34f, 20.66f, 8f, 19f, 8f)
        close()
        moveTo(16f, 19f)
        horizontalLineTo(8f)
        verticalLineTo(14f)
        horizontalLineTo(16f)
        verticalLineTo(19f)
        close()
        moveTo(19f, 12f)
        curveTo(18.45f, 12f, 18f, 11.55f, 18f, 11f)
        reflectiveCurveTo(18.45f, 10f, 19f, 10f)
        reflectiveCurveTo(20f, 10.45f, 20f, 11f)
        reflectiveCurveTo(19.55f, 12f, 19f, 12f)
        close()
        moveTo(18f, 3f)
        horizontalLineTo(6f)
        verticalLineTo(7f)
        horizontalLineTo(18f)
        verticalLineTo(3f)
        close()
    }.build()
}

internal val DocViewerBookmarkFilledIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "DocViewerBookmarkFilled",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).path(fill = SolidColor(Color.Black)) {
        moveTo(17f, 3f)
        horizontalLineTo(7f)
        curveTo(5.9f, 3f, 5f, 3.9f, 5f, 5f)
        verticalLineTo(21f)
        lineTo(12f, 18f)
        lineTo(19f, 21f)
        verticalLineTo(5f)
        curveTo(19f, 3.9f, 18.1f, 3f, 17f, 3f)
        close()
    }.build()
}

internal val DocViewerBookmarkOutlineIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "DocViewerBookmarkOutline",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).path(fill = SolidColor(Color.Black)) {
        moveTo(17f, 3f)
        horizontalLineTo(7f)
        curveTo(5.9f, 3f, 5f, 3.9f, 5f, 5f)
        verticalLineTo(21f)
        lineTo(12f, 18f)
        lineTo(19f, 21f)
        verticalLineTo(5f)
        curveTo(19f, 3.9f, 18.1f, 3f, 17f, 3f)
        close()
        moveTo(17f, 18f)
        lineTo(12f, 15.82f)
        lineTo(7f, 18f)
        verticalLineTo(5f)
        horizontalLineTo(17f)
        verticalLineTo(18f)
        close()
    }.build()
}

internal val DocViewerThumbnailsIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "DocViewerThumbnails",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).path(fill = SolidColor(Color.Black)) {
        moveTo(4f, 5f)
        horizontalLineTo(9f)
        verticalLineTo(14f)
        horizontalLineTo(4f)
        close()
        moveTo(11f, 5f)
        horizontalLineTo(16f)
        verticalLineTo(14f)
        horizontalLineTo(11f)
        close()
        moveTo(18f, 5f)
        horizontalLineTo(21f)
        verticalLineTo(14f)
        horizontalLineTo(18f)
        close()
        moveTo(4f, 17f)
        horizontalLineTo(21f)
        verticalLineTo(19f)
        horizontalLineTo(4f)
        close()
    }.build()
}
