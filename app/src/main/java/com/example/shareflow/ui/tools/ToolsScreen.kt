package com.example.shareflow.ui.tools

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.core.common.ShareFlowFormatters
import com.example.shareflow.core.designsystem.components.ErrorState
import com.example.shareflow.core.designsystem.components.MetricStatCard
import com.example.shareflow.core.designsystem.components.PrimaryActionButton
import com.example.shareflow.core.designsystem.components.SFGlassCard
import com.example.shareflow.core.designsystem.components.SecondaryActionButton
import com.example.shareflow.core.designsystem.components.ShareFlowSignatureProgressBar
import com.example.shareflow.core.designsystem.components.ShareFlowTopBar
import com.example.shareflow.core.designsystem.components.StorageIndicator
import com.example.shareflow.core.designsystem.theme.ShareFlowDesign
import com.example.shareflow.core.designsystem.theme.ShareFlowMonoStyle
import com.example.shareflow.core.di.LocalAppContainer
import com.example.shareflow.domain.model.FileCategory
import com.example.shareflow.domain.model.FileSource
import com.example.shareflow.domain.model.LocalFileEntry
import com.example.shareflow.domain.model.StorageAnalysisReport
import com.example.shareflow.domain.model.StorageSummary
import com.example.shareflow.navigation.ShareFlowRoutes
import com.example.shareflow.ui.viewer.CustomFileViewerDialog
import com.example.shareflow.ui.viewer.ExternalPdfIntentHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ToolsScreen(
    onNavigateToRoute: (String) -> Unit,
    topBarClearance: androidx.compose.ui.unit.Dp = 0.dp,
    bottomBarClearance: androidx.compose.ui.unit.Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    val spacing = ShareFlowDesign.spacing
    val context = LocalContext.current
    val locale = ShareFlowDesign.locale
    val scope = rememberCoroutineScope()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategoryName by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedCategory = remember(selectedCategoryName) {
        selectedCategoryName?.let { name ->
            ToolCategory.entries.firstOrNull { it.name == name }
        }
    }

    var selectedPdfUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedPdfDisplayName by rememberSaveable { mutableStateOf("Document.pdf") }
    var selectedPdfSizeBytes by rememberSaveable { mutableLongStateOf(0L) }
    var selectedPdfModifiedMillis by rememberSaveable { mutableLongStateOf(0L) }

    val selectedPdfEntry = remember(
        selectedPdfUriString,
        selectedPdfDisplayName,
        selectedPdfSizeBytes,
        selectedPdfModifiedMillis
    ) {
        selectedPdfUriString?.let { uriStr ->
            LocalFileEntry(
                uriString = uriStr,
                displayName = selectedPdfDisplayName,
                mimeType = "application/pdf",
                sizeBytes = selectedPdfSizeBytes,
                lastModifiedEpochMillis = selectedPdfModifiedMillis,
                category = FileCategory.DOCUMENTS,
                isDirectory = false,
                source = FileSource.SAF_DOCUMENT
            )
        }
    }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val (displayName, sizeBytes) = withContext(Dispatchers.IO) {
                val resolvedName = ExternalPdfIntentHelper.resolveDisplayName(context, uri)
                var resolvedSize = 0L
                if (uri.scheme == "content") {
                    runCatching {
                        context.contentResolver.query(
                            uri,
                            arrayOf(OpenableColumns.SIZE),
                            null,
                            null,
                            null
                        )?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                                    resolvedSize = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                                }
                            }
                        }
                    }
                }
                resolvedName to resolvedSize
            }
            selectedPdfDisplayName = displayName
            selectedPdfSizeBytes = sizeBytes
            selectedPdfModifiedMillis = System.currentTimeMillis()
            selectedPdfUriString = uri.toString()
        }
    }

    val allTools = ShareFlowToolsCatalog.items
    val normalizedQuery = remember(searchQuery) { searchQuery.trim().lowercase() }

    val filteredTools = remember(normalizedQuery, selectedCategory, locale, allTools) {
        allTools.filter { tool ->
            val categoryMatch = selectedCategory == null || tool.category == selectedCategory
            if (!categoryMatch) return@filter false
            if (normalizedQuery.isEmpty()) return@filter true

            val title = context.getString(tool.titleRes).lowercase()
            val description = context.getString(tool.descriptionRes).lowercase()
            val categoryTitle = context.getString(tool.category.titleRes).lowercase()
            title.contains(normalizedQuery) ||
                description.contains(normalizedQuery) ||
                categoryTitle.contains(normalizedQuery) ||
                tool.searchKeywords.lowercase().contains(normalizedQuery)
        }
    }

    val groupedTools = remember(filteredTools) {
        ToolCategory.entries.mapNotNull { category ->
            val categoryItems = filteredTools.filter { it.category == category }
            if (categoryItems.isEmpty()) null else category to categoryItems
        }
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val columnCount = if (maxWidth >= 600.dp) 3 else 2
        val maxGridWidth = if (columnCount >= 3) 840.dp else spacing.maxContentWidth

        LazyVerticalGrid(
            columns = GridCells.Fixed(columnCount),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = maxGridWidth)
                .testTag("tools_screen_list"),
            contentPadding = PaddingValues(
                start = spacing.screenHorizontal,
                end = spacing.screenHorizontal,
                top = topBarClearance + spacing.md,
                bottom = spacing.md + bottomBarClearance
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(
                key = "tools_header",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "header"
            ) {
                ToolsHeaderSection(
                    visibleCount = filteredTools.size,
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    selectedCategory = selectedCategory,
                    onSelectCategory = { category -> selectedCategoryName = category?.name }
                )
            }

            if (groupedTools.isEmpty()) {
                item(
                    key = "tools_empty_search",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "empty"
                ) {
                    ToolsSearchEmptyState(
                        onClearSearch = {
                            searchQuery = ""
                            selectedCategoryName = null
                        }
                    )
                }
            } else {
                groupedTools.forEach { (category, categoryItems) ->
                    item(
                        key = "tools_category_${category.name}",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "category_header"
                    ) {
                        ToolsCategoryHeader(
                            title = stringResource(category.titleRes),
                            count = categoryItems.size
                        )
                    }

                    items(
                        items = categoryItems,
                        key = { it.id },
                        contentType = { "tool_card" }
                    ) { tool ->
                        ToolGridCard(
                            item = tool,
                            onClick = {
                                if (tool.route == ShareFlowToolsCatalog.ACTION_OPEN_PDF_PICKER) {
                                    runCatching { pdfPickerLauncher.launch(arrayOf("application/pdf")) }
                                } else {
                                    onNavigateToRoute(tool.route)
                                }
                            }
                        )
                    }
                }
            }

            item(
                key = "tools_bottom_spacer",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "spacer"
            ) {
                Spacer(
                    modifier = Modifier
                        .height(spacing.md)
                        .testTag("tools_bottom_spacer")
                )
            }
        }
    }

    selectedPdfEntry?.let { entry ->
        val pdfUri = remember(entry.uriString) { Uri.parse(entry.uriString) }
        CustomFileViewerDialog(
            file = entry,
            onSendWithShareFlow = {
                selectedPdfUriString = null
                onNavigateToRoute(ShareFlowRoutes.SEND)
            },
            onShareExternal = {
                ExternalPdfIntentHelper.sharePdf(context, pdfUri, entry.displayName)
            },
            onOpenExternal = {
                ExternalPdfIntentHelper.openInExternalApp(context, pdfUri)
            },
            onDismiss = { selectedPdfUriString = null }
        )
    }
}

@Composable
fun StorageAnalyzerScreen(
    onNavigateBack: () -> Unit,
    onOpenLargeFiles: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val container = LocalAppContainer.current
    val storageResult by container.storageAnalyzerRepository
        .observeStorageSummary()
        .collectAsStateWithLifecycle(
            initialValue = AppResult.Success(StorageSummary(0L, 0L, 0L, emptyList()))
        )
    val scope = rememberCoroutineScope()
    var isRefreshing by rememberSaveable { mutableStateOf(false) }
    var analysisReport by remember { mutableStateOf<StorageAnalysisReport?>(null) }

    val spacing = ShareFlowDesign.spacing
    val locale = ShareFlowDesign.locale
    val semantic = ShareFlowDesign.semanticColors

    fun refresh() {
        if (isRefreshing) return
        scope.launch {
            isRefreshing = true
            when (val res = container.utilitiesRepository.analyzeStorage()) {
                is AppResult.Success -> analysisReport = res.data
                is AppResult.Failure -> Unit
            }
            isRefreshing = false
        }
    }

    LaunchedEffect(Unit) {
        when (val res = container.utilitiesRepository.analyzeStorage()) {
            is AppResult.Success -> analysisReport = res.data
            is AppResult.Failure -> Unit
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        topBar = {
            ShareFlowTopBar(
                title = stringResource(R.string.storage_analyzer_title),
                onNavigateBack = onNavigateBack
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
                    .testTag("storage_analyzer_screen"),
                contentPadding = PaddingValues(
                    horizontal = spacing.screenHorizontal,
                    vertical = spacing.md
                ),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                when (val result = storageResult) {
                    is AppResult.Failure -> {
                        item(key = "storage_error") {
                            ErrorState(
                                message = result.error.message,
                                onRetry = ::refresh,
                                modifier = Modifier.testTag("storage_analyzer_error")
                            )
                        }
                    }

                    is AppResult.Success -> {
                        val summary = analysisReport?.summary ?: result.data
                        item(key = "storage_indicator") {
                            StorageIndicator(
                                usedBytes = summary.usedBytes,
                                totalBytes = summary.totalBytes,
                                modifier = Modifier.testTag("storage_analyzer_indicator")
                            )
                        }

                        item(key = "storage_metrics") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                MetricStatCard(
                                    label = stringResource(R.string.storage_analyzer_total),
                                    value = ShareFlowFormatters.formatBytes(summary.totalBytes, locale),
                                    icon = Icons.Outlined.Storage,
                                    testTag = "storage_metric_total",
                                    modifier = Modifier.weight(1f)
                                )
                                MetricStatCard(
                                    label = stringResource(R.string.storage_analyzer_used),
                                    value = ShareFlowFormatters.formatBytes(summary.usedBytes, locale),
                                    icon = Icons.Outlined.DataUsage,
                                    testTag = "storage_metric_used",
                                    modifier = Modifier.weight(1f)
                                )
                                MetricStatCard(
                                    label = stringResource(R.string.storage_analyzer_available),
                                    value = ShareFlowFormatters.formatBytes(summary.availableBytes, locale),
                                    icon = Icons.Outlined.SdStorage,
                                    testTag = "storage_metric_available",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        item(key = "storage_refresh_action") {
                            PrimaryActionButton(
                                text = stringResource(R.string.storage_analyzer_refresh),
                                onClick = ::refresh,
                                isLoading = isRefreshing,
                                leadingIcon = Icons.Outlined.Refresh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("storage_analyzer_refresh_button")
                            )
                        }

                        // Accessible Media Categories Breakdown
                        item(key = "storage_categories_card") {
                            SFGlassCard(
                                contentPadding = PaddingValues(spacing.cardPadding),
                                modifier = Modifier.testTag("storage_categories_card")
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(spacing.sm)
                                ) {
                                    Text(
                                        text = stringResource(R.string.storage_analyzer_categories_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    val categories = summary.breakdown
                                    if (categories.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.storage_analyzer_categories_empty),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        val maxBytes = categories.maxOf { it.bytesUsed }.coerceAtLeast(1L)
                                        categories.forEach { usage ->
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = "${usage.category.name} (${
                                                            stringResource(R.string.storage_analyzer_item_count_format, usage.itemCount)
                                                        })",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = ShareFlowFormatters.formatBytes(usage.bytesUsed, locale),
                                                        style = ShareFlowMonoStyle,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                                ShareFlowSignatureProgressBar(
                                                    progress = (usage.bytesUsed.toFloat() / maxBytes.toFloat()).coerceIn(0f, 1f),
                                                    modifier = Modifier.fillMaxWidth(),
                                                    height = 6.dp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Large Files Summary
                        analysisReport?.let { report ->
                            item(key = "storage_large_files_card") {
                                SFGlassCard(
                                    contentPadding = PaddingValues(spacing.cardPadding),
                                    modifier = Modifier.testTag("storage_large_files_card")
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                                    ) {
                                        Text(
                                            text = stringResource(
                                                R.string.storage_analyzer_large_files_title,
                                                report.largeFiles.size
                                            ),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        report.largeFiles.take(5).forEach { file ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = file.displayName,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    text = ShareFlowFormatters.formatBytes(file.sizeBytes, locale),
                                                    style = ShareFlowMonoStyle,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        if (onOpenLargeFiles != null) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            SecondaryActionButton(
                                                text = stringResource(R.string.storage_analyzer_view_all_large),
                                                onClick = onOpenLargeFiles,
                                                outlined = true,
                                                leadingIcon = Icons.Outlined.SdStorage,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("storage_open_large_files_button")
                                            )
                                        }
                                    }
                                }
                            }

                            // Storage Trends Card
                            item(key = "storage_trends_card") {
                                SFGlassCard(
                                    contentPadding = PaddingValues(spacing.cardPadding),
                                    modifier = Modifier.testTag("storage_trends_card")
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Timeline,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.storage_analyzer_trends_title),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Text(
                                            text = stringResource(
                                                R.string.storage_analyzer_trends_subtitle,
                                                report.trends.size
                                            ),
                                            style = ShareFlowMonoStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        val delta = report.trendDeltaBytes
                                        val deltaText = when {
                                            delta == null -> stringResource(R.string.storage_analyzer_trend_first)
                                            delta > 0L -> stringResource(
                                                R.string.storage_analyzer_trend_delta_up,
                                                ShareFlowFormatters.formatBytes(delta, locale)
                                            )
                                            delta < 0L -> stringResource(
                                                R.string.storage_analyzer_trend_delta_down,
                                                ShareFlowFormatters.formatBytes(-delta, locale)
                                            )
                                            else -> stringResource(R.string.storage_analyzer_trend_delta_flat)
                                        }
                                        Text(
                                            text = deltaText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (report.trends.isNotEmpty()) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                            report.trends.take(5).forEach { point ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = ShareFlowFormatters.formatTimestamp(point.capturedAtEpochMillis, locale),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        text = ShareFlowFormatters.formatBytes(point.usedBytes, locale),
                                                        style = ShareFlowMonoStyle,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "storage_privacy_note") {
                            SFGlassCard(
                                contentPadding = PaddingValues(spacing.md),
                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.VerifiedUser,
                                        contentDescription = null,
                                        tint = semantic.verifiedBadge,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.storage_analyzer_note),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
