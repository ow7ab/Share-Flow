package com.example.shareflow.ui.viewer.documents

import android.graphics.Bitmap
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.shareflow.core.designsystem.theme.ShareFlowDesign
import kotlinx.coroutines.launch

@Composable
fun PdfDocumentViewer(
    uriString: String,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onOpenExternal: (() -> Unit)?,
    modifier: Modifier = Modifier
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

    val isDark = ShareFlowDesign.glass.isDark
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
                    LazyColumn(
                        state = listState,
                        userScrollEnabled = zoomScale <= 1.05f,
                        contentPadding = PaddingValues(
                            start = 14.dp,
                            end = 14.dp,
                            top = 14.dp,
                            bottom = if (pageCount > 0) 92.dp else 16.dp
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
                                targetWidthPx = targetWidthPx
                            )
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
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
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
    targetWidthPx: Int
) {
    var bitmap by remember(session, pageIndex, targetWidthPx) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(session, pageIndex, targetWidthPx) {
        bitmap = session.renderPage(pageIndex, targetWidthPx)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(aspect)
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
