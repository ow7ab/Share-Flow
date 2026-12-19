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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.shareflow.core.designsystem.components.ShareFlowChipDefaults
import com.example.shareflow.core.designsystem.theme.ShareFlowDesign
import com.example.shareflow.core.designsystem.theme.ShareFlowMonoStyle

@Composable
fun SpreadsheetDocumentViewer(
    document: ParsedSpreadsheetDocument,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = ShareFlowDesign.spacing
    var selectedSheetIdx by remember(document) { mutableIntStateOf(0) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val horizontalScrollState = rememberScrollState()
    val activeSheet = document.sheets.getOrNull(selectedSheetIdx.coerceIn(0, (document.sheets.size - 1).coerceAtLeast(0)))

    val matchCount by remember(activeSheet, searchQuery) {
        derivedStateOf {
            val q = searchQuery.trim()
            if (q.isEmpty() || activeSheet == null) return@derivedStateOf 0
            activeSheet.rows.sumOf { row ->
                row.count { it.displayValue.contains(q, ignoreCase = true) }
            }
        }
    }

    val highlightBg = MaterialTheme.colorScheme.tertiaryContainer
    val highlightFg = MaterialTheme.colorScheme.onTertiaryContainer

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .testTag("spreadsheet_document_viewer")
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
                        text = stringResource(R.string.doc_viewer_spreadsheet_label),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(
                        onClick = { showSearch = !showSearch },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("spreadsheet_search_toggle_button")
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

                if (document.sheets.size > 1) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = spacing.sm, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("spreadsheet_sheet_tabs")
                    ) {
                        itemsIndexed(
                            items = document.sheets,
                            key = { idx, s -> "sheet_${idx}_${s.name}" }
                        ) { idx, sheet ->
                            val selected = idx == selectedSheetIdx
                            FilterChip(
                                selected = selected,
                                onClick = { selectedSheetIdx = idx },
                                label = {
                                    Text(
                                        text = sheet.name.ifBlank {
                                            stringResource(R.string.doc_viewer_sheet_label, idx + 1)
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                shape = ShareFlowDesign.shapes.chip,
                                colors = ShareFlowChipDefaults.filterChipColors(),
                                border = ShareFlowChipDefaults.filterChipBorder(selected = selected),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("spreadsheet_sheet_tab_$idx")
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = showSearch) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = spacing.sm, vertical = spacing.xs)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(stringResource(R.string.doc_viewer_search_hint)) },
                            singleLine = true,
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
                                .testTag("spreadsheet_search_input")
                        )
                        if (searchQuery.isNotBlank()) {
                            Text(
                                text = if (matchCount == 0) {
                                    stringResource(R.string.doc_viewer_search_no_matches)
                                } else {
                                    stringResource(R.string.doc_viewer_search_matches, matchCount)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        if (document.macrosIgnored) {
            DocumentSafetyBanner(
                text = stringResource(R.string.doc_viewer_macros_ignored_notice),
                modifier = Modifier.testTag("doc_viewer_macros_banner")
            )
        }
        if (document.truncated || activeSheet?.truncated == true) {
            DocumentSafetyBanner(text = stringResource(R.string.doc_viewer_truncated_notice))
        }

        if (activeSheet == null || activeSheet.rows.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.doc_viewer_empty_sheet),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            val colCount = activeSheet.columnCount.coerceAtLeast(1)
            val rowNumWidth = 44.dp
            val colWidth = 112.dp
            val headerBg = MaterialTheme.colorScheme.surfaceContainerHigh
            val cellBorder = MaterialTheme.colorScheme.outlineVariant
            val altRowBg = MaterialTheme.colorScheme.surfaceContainerLowest
            val rowBg = MaterialTheme.colorScheme.surface

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                // Frozen Column Letter Header Row (A, B, C...)
                Row(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        color = headerBg,
                        border = BorderStroke(0.5.dp, cellBorder),
                        modifier = Modifier
                            .width(rowNumWidth)
                            .height(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "#",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(horizontalScrollState)
                    ) {
                        for (c in 0 until colCount) {
                            Surface(
                                color = headerBg,
                                border = BorderStroke(0.5.dp, cellBorder),
                                modifier = Modifier
                                    .width(colWidth)
                                    .height(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = DocumentReaderEngine.columnIndexToLetters(c),
                                        style = ShareFlowMonoStyle.copy(
                                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Scrollable Data Rows with Frozen Row Numbers
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("spreadsheet_rows_list")
                ) {
                    itemsIndexed(
                        items = activeSheet.rows,
                        key = { rIdx, _ -> "r_${selectedSheetIdx}_$rIdx" }
                    ) { rIdx, row ->
                        val bg = if (rIdx % 2 == 1) altRowBg else rowBg
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Surface(
                                color = headerBg,
                                border = BorderStroke(0.5.dp, cellBorder),
                                modifier = Modifier
                                    .width(rowNumWidth)
                                    .height(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = (rIdx + 1).toString(),
                                        style = ShareFlowMonoStyle.copy(
                                            fontSize = MaterialTheme.typography.labelSmall.fontSize
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(horizontalScrollState)
                            ) {
                                for (c in 0 until colCount) {
                                    val cell = row.getOrNull(c) ?: SpreadsheetCell("")
                                    val isMatch = searchQuery.isNotBlank() &&
                                        cell.displayValue.contains(searchQuery.trim(), ignoreCase = true)
                                    Surface(
                                        color = if (isMatch) highlightBg else bg,
                                        border = BorderStroke(0.5.dp, cellBorder),
                                        modifier = Modifier
                                            .width(colWidth)
                                            .height(38.dp)
                                    ) {
                                        Box(
                                            contentAlignment = if (cell.isNumeric) {
                                                Alignment.CenterEnd
                                            } else {
                                                Alignment.CenterStart
                                            },
                                            modifier = Modifier.padding(horizontal = 8.dp)
                                        ) {
                                            Text(
                                                text = cell.displayValue,
                                                style = if (cell.isNumeric) {
                                                    ShareFlowMonoStyle.copy(
                                                        fontSize = MaterialTheme.typography.bodySmall.fontSize
                                                    )
                                                } else {
                                                    MaterialTheme.typography.bodySmall
                                                },
                                                color = if (isMatch) highlightFg else MaterialTheme.colorScheme.onSurface,
                                                textAlign = if (cell.isNumeric) TextAlign.End else TextAlign.Start,
                                                maxLines = 2,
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
    }
}
