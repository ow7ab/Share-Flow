package com.example.shareflow.ui.viewer.documents

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.shareflow.core.designsystem.theme.ShareFlowDesign
import kotlinx.coroutines.launch

@Composable
fun WordDocumentViewer(
    document: ParsedWordDocument,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val spacing = ShareFlowDesign.spacing

    var textScale by remember { mutableFloatStateOf(1f) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var activeMatchIdx by remember { mutableIntStateOf(0) }

    val matchingBlockIndices by remember(document, searchQuery) {
        derivedStateOf {
            val q = searchQuery.trim()
            if (q.isEmpty()) return@derivedStateOf emptyList()
            document.searchableTexts.mapIndexedNotNull { idx, txt ->
                if (txt.contains(q, ignoreCase = true)) idx else null
            }
        }
    }

    val highlightBg = MaterialTheme.colorScheme.tertiaryContainer
    val highlightFg = MaterialTheme.colorScheme.onTertiaryContainer

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .testTag("word_document_viewer")
    ) {
        // Toolbar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 1.dp,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.sm, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.doc_viewer_word_label),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(
                        onClick = { textScale = (textScale - 0.15f).coerceAtLeast(0.8f) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("word_zoom_out_button")
                    ) {
                        Icon(DocViewerMinusIcon, contentDescription = stringResource(R.string.doc_viewer_zoom_out))
                    }
                    Text(
                        text = "${(textScale * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(
                        onClick = { textScale = (textScale + 0.15f).coerceAtMost(2.0f) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("word_zoom_in_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.doc_viewer_zoom_in))
                    }
                    IconButton(
                        onClick = { showSearch = !showSearch },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("word_search_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (showSearch) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = stringResource(R.string.doc_viewer_search_button)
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
                            contentDescription = stringResource(R.string.doc_viewer_fullscreen)
                        )
                    }
                }

                AnimatedVisibility(visible = showSearch) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = spacing.sm, vertical = spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = {
                                searchQuery = it
                                activeMatchIdx = 0
                            },
                            placeholder = { Text(stringResource(R.string.doc_viewer_search_hint)) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("word_search_input")
                        )
                        if (matchingBlockIndices.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    val prev = (activeMatchIdx - 1 + matchingBlockIndices.size) % matchingBlockIndices.size
                                    activeMatchIdx = prev
                                    scope.launch { listState.animateScrollToItem(matchingBlockIndices[prev]) }
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(R.string.doc_viewer_prev_match))
                            }
                            IconButton(
                                onClick = {
                                    val next = (activeMatchIdx + 1) % matchingBlockIndices.size
                                    activeMatchIdx = next
                                    scope.launch { listState.animateScrollToItem(matchingBlockIndices[next]) }
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.doc_viewer_next_match))
                            }
                        }
                    }
                }

                if (showSearch && searchQuery.isNotBlank()) {
                    Text(
                        text = if (matchingBlockIndices.isEmpty()) {
                            stringResource(R.string.doc_viewer_search_no_matches)
                        } else {
                            stringResource(R.string.doc_viewer_search_matches, matchingBlockIndices.size)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 12.dp, bottom = 6.dp)
                    )
                }
            }
        }

        if (document.macrosIgnored) {
            DocumentSafetyBanner(
                text = stringResource(R.string.doc_viewer_macros_ignored_notice),
                modifier = Modifier.testTag("doc_viewer_macros_banner")
            )
        }
        if (document.truncated) {
            DocumentSafetyBanner(
                text = stringResource(R.string.doc_viewer_truncated_notice)
            )
        }

        if (document.blocks.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.doc_viewer_empty_document),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            SelectionContainer(modifier = Modifier.weight(1f)) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("word_blocks_list")
                ) {
                    itemsIndexed(
                        items = document.blocks,
                        key = { idx, _ -> "blk_$idx" }
                    ) { _, block ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            when (block) {
                                is WordBlock.Heading -> {
                                    val baseSp = when (block.level) {
                                        1 -> 22f
                                        2 -> 19f
                                        3 -> 17f
                                        else -> 15.5f
                                    }
                                    Text(
                                        text = buildHighlightedText(
                                            raw = block.text,
                                            query = searchQuery,
                                            highlightBg = highlightBg,
                                            highlightFg = highlightFg
                                        ),
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontSize = (baseSp * textScale).sp,
                                            lineHeight = (baseSp * 1.3f * textScale).sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }

                                is WordBlock.Paragraph -> {
                                    val annotated = remember(block.runs, searchQuery, highlightBg, highlightFg) {
                                        buildStyledRuns(block.runs, searchQuery, highlightBg, highlightFg)
                                    }
                                    Row(
                                        modifier = Modifier.padding(
                                            start = if (block.isListItem) 20.dp else 12.dp,
                                            end = 12.dp,
                                            top = 4.dp,
                                            bottom = 4.dp
                                        )
                                    ) {
                                        if (block.isListItem) {
                                            Text(
                                                text = block.listMarker ?: "•",
                                                fontSize = (15f * textScale).sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(end = 8.dp)
                                            )
                                        }
                                        Text(
                                            text = annotated,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontSize = (15f * textScale).sp,
                                                lineHeight = (22f * textScale).sp
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }

                                is WordBlock.Table -> {
                                    WordTableBlock(
                                        rows = block.rows,
                                        textScale = textScale,
                                        searchQuery = searchQuery,
                                        highlightBg = highlightBg,
                                        highlightFg = highlightFg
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
private fun WordTableBlock(
    rows: List<List<String>>,
    textScale: Float,
    searchQuery: String,
    highlightBg: Color,
    highlightFg: Color
) {
    val maxCols = rows.maxOfOrNull { it.size } ?: 0
    if (maxCols == 0) return

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(8.dp)
    ) {
        Column(
            modifier = Modifier.background(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(6.dp)
            )
        ) {
            rows.forEachIndexed { rIdx, row ->
                val isHeader = rIdx == 0
                Row(
                    modifier = Modifier.background(
                        if (isHeader) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                        else if (rIdx % 2 == 1) MaterialTheme.colorScheme.surfaceContainerLowest
                        else MaterialTheme.colorScheme.surface
                    )
                ) {
                    for (cIdx in 0 until maxCols) {
                        val cellText = row.getOrNull(cIdx).orEmpty()
                        Surface(
                            color = Color.Transparent,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.widthIn(min = 96.dp, max = 220.dp)
                        ) {
                            Text(
                                text = buildHighlightedText(
                                    raw = cellText,
                                    query = searchQuery,
                                    highlightBg = highlightBg,
                                    highlightFg = highlightFg
                                ),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = (13f * textScale).sp,
                                    fontWeight = if (isHeader) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DocumentSafetyBanner(
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

private fun buildStyledRuns(
    runs: List<WordRun>,
    query: String,
    highlightBg: Color,
    highlightFg: Color
): AnnotatedString = buildAnnotatedString {
    val q = query.trim()
    for (run in runs) {
        val start = length
        append(run.text)
        if (run.bold || run.italic) {
            addStyle(
                style = SpanStyle(
                    fontWeight = if (run.bold) FontWeight.Bold else null,
                    fontStyle = if (run.italic) FontStyle.Italic else null
                ),
                start = start,
                end = length
            )
        }
    }
    if (q.isNotEmpty()) {
        val full = toString()
        var idx = full.indexOf(q, ignoreCase = true)
        while (idx >= 0) {
            addStyle(
                style = SpanStyle(background = highlightBg, color = highlightFg),
                start = idx,
                end = idx + q.length
            )
            idx = full.indexOf(q, startIndex = idx + q.length, ignoreCase = true)
        }
    }
}

internal fun buildHighlightedText(
    raw: String,
    query: String,
    highlightBg: Color,
    highlightFg: Color
): AnnotatedString = buildAnnotatedString {
    append(raw)
    val q = query.trim()
    if (q.isNotEmpty()) {
        var idx = raw.indexOf(q, ignoreCase = true)
        while (idx >= 0) {
            addStyle(
                style = SpanStyle(background = highlightBg, color = highlightFg),
                start = idx,
                end = idx + q.length
            )
            idx = raw.indexOf(q, startIndex = idx + q.length, ignoreCase = true)
        }
    }
}
