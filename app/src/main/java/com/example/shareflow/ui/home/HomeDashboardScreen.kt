package com.example.shareflow.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.shareflow.core.common.ShareFlowBrandLogoImage
import com.example.shareflow.core.common.ShareFlowFormatters
import com.example.shareflow.core.designsystem.components.LoadingState
import com.example.shareflow.core.designsystem.components.SFGlassCard
import com.example.shareflow.core.designsystem.components.SFSectionHeader
import com.example.shareflow.core.designsystem.components.StatusPill
import com.example.shareflow.core.designsystem.components.StorageIndicator
import com.example.shareflow.core.designsystem.theme.ShareFlowBrandGradients
import com.example.shareflow.core.designsystem.theme.ShareFlowDesign
import com.example.shareflow.core.designsystem.theme.ShareFlowMarpleColors
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.core.di.LocalAppContainer
import com.example.shareflow.core.di.shareFlowViewModelFactory
import com.example.shareflow.data.invite.InvitePackageInfo
import com.example.shareflow.data.invite.InviteShareFlowLaunchResult
import com.example.shareflow.data.invite.ShareFlowInviteHelper
import com.example.shareflow.domain.model.ConnectionState
import com.example.shareflow.domain.model.LocalFileEntry
import com.example.shareflow.navigation.ShareFlowRoutes
import com.example.shareflow.network.DeviceNetworkStatus
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HomeDashboardScreen(
    onNavigateToRoute: (String) -> Unit,
    topBarClearance: Dp = 0.dp,
    bottomBarClearance: Dp = 0.dp,
    activeTransferCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val container = LocalAppContainer.current
    val factory = remember(container) {
        shareFlowViewModelFactory {
            HomeViewModel(
                settingsRepository = container.settingsRepository,
                transferHistoryRepositoryProvider = { container.transferHistoryRepository },
                trustedDeviceRepositoryProvider = { container.trustedDeviceRepository },
                storageAnalyzerRepository = container.storageAnalyzerRepository,
                sessionController = container.localSessionController,
                ioDispatcher = container.dispatchers.io,
                discoveryRepository = null,
                connectionRepository = null
            )
        }
    }
    val viewModel: HomeViewModel = viewModel(factory = factory)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var showInviteSheet by remember { mutableStateOf(false) }
    var invitePackageInfo by remember { mutableStateOf<InvitePackageInfo?>(null) }
    var activeInviteOption by remember { mutableStateOf<InviteOption?>(null) }
    var inviteStatusMessage by remember { mutableStateOf<String?>(null) }
    var inviteIsError by remember { mutableStateOf(false) }

    val onSelectRecentFile = remember(viewModel, onNavigateToRoute) {
        { file: LocalFileEntry ->
            viewModel.selectFileForSend(file)
            onNavigateToRoute(ShareFlowRoutes.SEND)
        }
    }
    val onOpenWifiPanel = remember(container, context) {
        {
            val panelIntent = container.permissionManager.createWifiPanelIntent()
            runCatching { context.startActivity(panelIntent) }
                .onFailure {
                    runCatching { context.startActivity(container.permissionManager.createWifiSettingsIntent()) }
                }
            Unit
        }
    }
    val onInviteClick = remember(context, container) {
        {
            inviteStatusMessage = null
            inviteIsError = false
            activeInviteOption = null
            showInviteSheet = true
            if (invitePackageInfo == null) {
                scope.launch {
                    invitePackageInfo = withContext(container.dispatchers.io) {
                        ShareFlowInviteHelper.resolveSelfPackageInfo(context)
                    }
                }
            }
            Unit
        }
    }

    HomeDashboardContent(
        uiState = uiState,
        onNavigateToRoute = onNavigateToRoute,
        onSelectRecentFile = onSelectRecentFile,
        onOpenWifiPanel = onOpenWifiPanel,
        onInviteClick = onInviteClick,
        activeTransferCount = activeTransferCount,
        topBarClearance = topBarClearance,
        bottomBarClearance = bottomBarClearance,
        modifier = modifier
    )

    if (showInviteSheet) {
        val preparingApkMsg = stringResource(R.string.invite_preparing_apk)
        val resolvingLinkMsg = stringResource(R.string.invite_resolving_link)
        val chooserTitle = stringResource(R.string.invite_share_chooser_title)
        val apkErrorMsg = stringResource(R.string.invite_feedback_error_apk)
        val noHandlerMsg = stringResource(R.string.invite_feedback_error_no_handler)
        val quickShareFallbackMsg = stringResource(R.string.invite_feedback_quick_share_fallback)
        val bluetoothFallbackMsg = stringResource(R.string.invite_feedback_bluetooth_fallback)
        val splitBundleNoteMsg = stringResource(R.string.invite_feedback_split_bundle_note)
        val linkFallbackMsg = stringResource(R.string.invite_feedback_link_fallback)
        val linkReadyMsg = stringResource(R.string.invite_feedback_link_ready)
        val startedShareFlowMsg = stringResource(R.string.invite_feedback_started_shareflow)
        val queuedShareFlowMsg = stringResource(R.string.invite_feedback_queued_shareflow)

        InviteShareSheet(
            packageInfo = invitePackageInfo,
            activeOption = activeInviteOption,
            statusMessage = inviteStatusMessage,
            isErrorMessage = inviteIsError,
            onDismissRequest = {
                if (activeInviteOption == null) {
                    showInviteSheet = false
                }
            },
            onSelectOption = { option ->
                if (activeInviteOption != null) return@InviteShareSheet
                activeInviteOption = option
                inviteIsError = false
                scope.launch {
                    try {
                        when (option) {
                            InviteOption.SHAREFLOW -> {
                                inviteStatusMessage = preparingApkMsg
                                val result = ShareFlowInviteHelper.shareViaShareFlow(
                                    context = context,
                                    appSharingRepository = container.appSharingRepository,
                                    localSessionController = container.localSessionController,
                                    transferManager = container.transferManager,
                                    connectionRepository = container.connectionRepository,
                                    ioDispatcher = container.dispatchers.io
                                )
                                when (result) {
                                    is InviteShareFlowLaunchResult.StartedLiveTransfer -> {
                                        inviteStatusMessage = startedShareFlowMsg
                                        showInviteSheet = false
                                        onNavigateToRoute(result.route)
                                    }
                                    is InviteShareFlowLaunchResult.QueuedForTransfer -> {
                                        inviteStatusMessage = queuedShareFlowMsg
                                        showInviteSheet = false
                                        onNavigateToRoute(result.route)
                                    }
                                    is InviteShareFlowLaunchResult.Failure -> {
                                        inviteIsError = true
                                        inviteStatusMessage = result.message.ifBlank { apkErrorMsg }
                                    }
                                }
                            }

                            InviteOption.QUICK_SHARE, InviteOption.BLUETOOTH -> {
                                inviteStatusMessage = preparingApkMsg
                                when (val preparedRes = ShareFlowInviteHelper.prepareExternalSharePackage(
                                    context = context,
                                    appSharingRepository = container.appSharingRepository,
                                    checksumVerifier = container.checksumVerifier,
                                    ioDispatcher = container.dispatchers.io
                                )) {
                                    is AppResult.Failure -> {
                                        inviteIsError = true
                                        inviteStatusMessage = preparedRes.error.message.ifBlank { apkErrorMsg }
                                    }
                                    is AppResult.Success -> {
                                        val prepared = preparedRes.data
                                        invitePackageInfo = prepared.info
                                        val intentResult = if (option == InviteOption.QUICK_SHARE) {
                                            ShareFlowInviteHelper.buildQuickShareIntent(
                                                context = context,
                                                prepared = prepared,
                                                chooserTitle = chooserTitle
                                            )
                                        } else {
                                            ShareFlowInviteHelper.buildBluetoothShareIntent(
                                                context = context,
                                                prepared = prepared,
                                                chooserTitle = chooserTitle
                                            )
                                        }
                                        val launched = runCatching {
                                            context.startActivity(intentResult.intent)
                                        }.isSuccess
                                        if (launched) {
                                            val noteParts = buildList {
                                                if (intentResult.usedChooserFallback) {
                                                    add(
                                                        if (option == InviteOption.QUICK_SHARE) quickShareFallbackMsg
                                                        else bluetoothFallbackMsg
                                                    )
                                                }
                                                if (prepared.isBundleArchive) {
                                                    add(splitBundleNoteMsg)
                                                }
                                            }
                                            inviteStatusMessage = noteParts.joinToString(" ").ifBlank { null }
                                            if (!prepared.isBundleArchive) {
                                                showInviteSheet = false
                                            }
                                        } else {
                                            inviteIsError = true
                                            inviteStatusMessage = noHandlerMsg
                                        }
                                    }
                                }
                            }

                            InviteOption.DOWNLOAD_LINK -> {
                                inviteStatusMessage = resolvingLinkMsg
                                val link = withContext(container.dispatchers.io) {
                                    ShareFlowInviteHelper.resolveLatestDownloadLink(
                                        updateManager = container.updateManager
                                    )
                                }
                                val message = if (!link.versionName.isNullOrBlank()) {
                                    context.getString(
                                        R.string.invite_download_share_message,
                                        link.versionName,
                                        link.url
                                    )
                                } else {
                                    context.getString(
                                        R.string.invite_download_share_message_latest,
                                        link.url
                                    )
                                }
                                val shareIntent = ShareFlowInviteHelper.buildDownloadLinkShareIntent(
                                    message = message,
                                    chooserTitle = chooserTitle
                                )
                                val launched = runCatching {
                                    context.startActivity(shareIntent)
                                }.isSuccess
                                if (launched) {
                                    inviteStatusMessage = if (link.isLiveResolved) linkReadyMsg else linkFallbackMsg
                                    if (link.isLiveResolved) {
                                        showInviteSheet = false
                                    }
                                } else {
                                    inviteIsError = true
                                    inviteStatusMessage = noHandlerMsg
                                }
                            }
                        }
                    } finally {
                        activeInviteOption = null
                    }
                }
            }
        )
    }
}

@Composable
fun HomeDashboardContent(
    uiState: HomeUiState,
    onNavigateToRoute: (String) -> Unit,
    onSelectRecentFile: (LocalFileEntry) -> Unit = {},
    onOpenWifiPanel: () -> Unit = {},
    onInviteClick: () -> Unit = {},
    activeTransferCount: Int = 0,
    topBarClearance: Dp = 0.dp,
    bottomBarClearance: Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    val spacing = ShareFlowDesign.spacing

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        when (uiState) {
            HomeUiState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    LoadingState(modifier = Modifier.testTag("home_loading_indicator"))
                }
            }

            is HomeUiState.Ready -> {
                var wifiPromptDismissed by remember { mutableStateOf(false) }
                val wifiIsAvailable = uiState.networkStatus.isWifiEnabled || uiState.networkStatus.isWifiConnected
                LaunchedEffect(wifiIsAvailable) {
                    if (wifiIsAvailable) {
                        wifiPromptDismissed = false
                    }
                }
                val showWifiOffPrompt = uiState.networkStatus.hasCheckedInitialState &&
                    !wifiIsAvailable &&
                    !wifiPromptDismissed

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = spacing.maxContentWidth)
                        .testTag("home_dashboard_list"),
                    contentPadding = PaddingValues(
                        start = spacing.screenHorizontal,
                        end = spacing.screenHorizontal,
                        top = topBarClearance + spacing.sm,
                        bottom = bottomBarClearance + spacing.lg
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // 1. Minimal One UI + Liquid Glass Brand Header + Invite Button
                    item(key = "compact_header", contentType = "header") {
                        CompactHomeHeaderRow(
                            onInviteClick = onInviteClick
                        )
                    }

                    // 1b. Smart Wi-Fi Off Prompt (Android 10+ official Settings Panel / API < 29 fallback)
                    if (showWifiOffPrompt) {
                        item(key = "wifi_off_prompt_banner", contentType = "wifi_prompt") {
                            WifiOffStartupPromptCard(
                                onEnableWifi = onOpenWifiPanel,
                                onDismiss = { wifiPromptDismissed = true }
                            )
                        }
                    }

                    // 2. Signature Liquid Glass Hero Action Tiles: Send (Ruby) & Receive (Coral)
                    item(key = "primary_actions", contentType = "hero_actions") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                PrimaryActionTile(
                                    title = stringResource(R.string.home_action_send),
                                    subtitle = stringResource(R.string.home_action_send_sub),
                                    icon = Icons.AutoMirrored.Outlined.Send,
                                    gradientStops = ShareFlowBrandGradients.SendHeroStops,
                                    spotShadowColor = ShareFlowMarpleColors.Ruby.copy(alpha = 0.34f),
                                    contentColor = Color.White,
                                    testTag = "home_send_button",
                                    onClick = { onNavigateToRoute(ShareFlowRoutes.SEND) },
                                    modifier = Modifier.weight(1f)
                                )
                                PrimaryActionTile(
                                    title = stringResource(R.string.home_action_receive),
                                    subtitle = stringResource(R.string.home_action_receive_sub),
                                    icon = Icons.Outlined.CloudDownload,
                                    gradientStops = ShareFlowBrandGradients.ReceiveHeroStops,
                                    spotShadowColor = ShareFlowMarpleColors.Coral.copy(alpha = 0.30f),
                                    contentColor = Color.White,
                                    testTag = "home_receive_button",
                                    onClick = { onNavigateToRoute(ShareFlowRoutes.RECEIVE) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // 3. Active Transfers Live Glass Banner (real active transfer count only)
                    if (activeTransferCount > 0) {
                        item(key = "active_transfers_banner", contentType = "active_transfer_banner") {
                            SFGlassCard(
                                onClick = { onNavigateToRoute(ShareFlowRoutes.TRANSFER_PROGRESS) },
                                selected = true,
                                elevated = true,
                                contentPadding = PaddingValues(spacing.cardPadding),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_active_transfers_banner")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                ) {
                                    val isDarkTheme = ShareFlowDesign.glass.isDark
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(ShareFlowDesign.shapes.iconContainer)
                                            .then(
                                                if (isDarkTheme) {
                                                    Modifier.background(ShareFlowMarpleColors.Ruby)
                                                } else {
                                                    Modifier.background(ShareFlowBrandGradients.primaryButtonGradient())
                                                }
                                            )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.SwapVert,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.transfer_progress_title),
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = stringResource(R.string.transfer_open_progress_action),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusPill(
                                        label = ShareFlowFormatters.formatCount(activeTransferCount, ShareFlowDesign.locale),
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }
                    }

                    // 4. Storage Overview Section
                    item(key = "storage_overview", contentType = "storage_overview") {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(spacing.xs),
                            modifier = Modifier.testTag("home_section_storage")
                        ) {
                            SFSectionHeader(
                                title = stringResource(R.string.home_section_storage),
                                actionLabel = stringResource(R.string.home_view_all),
                                onActionClick = { onNavigateToRoute(ShareFlowRoutes.STORAGE_ANALYZER) },
                                actionTestTag = "home_storage_view_all",
                                modifier = Modifier.testTag("home_storage_header")
                            )
                            val summary = uiState.storageSummary
                            StorageIndicator(
                                usedBytes = summary?.usedBytes ?: 0L,
                                totalBytes = summary?.totalBytes ?: 0L,
                                title = stringResource(R.string.module_storage_analyzer_title),
                                modifier = Modifier
                                    .clip(ShareFlowDesign.shapes.card)
                                    .clickable { onNavigateToRoute(ShareFlowRoutes.STORAGE_ANALYZER) }
                                    .testTag("home_storage_card")
                            )
                        }
                    }

                    // 7. Quick Tools Section
                    item(key = "quick_tools", contentType = "quick_tools") {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(spacing.sm),
                            modifier = Modifier.testTag("home_section_quick_tools")
                        ) {
                            SFSectionHeader(
                                title = stringResource(R.string.home_section_quick_tools),
                                actionLabel = stringResource(R.string.home_view_all),
                                onActionClick = { onNavigateToRoute(ShareFlowRoutes.TOOLS_HUB) },
                                actionTestTag = "home_quick_tools_view_all",
                                modifier = Modifier.testTag("home_quick_tools_header")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                            ) {
                                QuickToolTile(
                                    title = stringResource(R.string.module_private_vault_title),
                                    icon = Icons.Outlined.Lock,
                                    onClick = { onNavigateToRoute(ShareFlowRoutes.PRIVATE_VAULT) },
                                    testTag = "home_quick_tool_vault",
                                    modifier = Modifier.weight(1f)
                                )
                                QuickToolTile(
                                    title = stringResource(R.string.module_storage_analyzer_title),
                                    icon = Icons.Outlined.Storage,
                                    onClick = { onNavigateToRoute(ShareFlowRoutes.STORAGE_ANALYZER) },
                                    testTag = "home_quick_tool_storage",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                            ) {
                                QuickToolTile(
                                    title = stringResource(R.string.module_file_compression_title),
                                    icon = Icons.Outlined.Archive,
                                    onClick = { onNavigateToRoute(ShareFlowRoutes.COMPRESSION) },
                                    testTag = "home_quick_tool_compression",
                                    modifier = Modifier.weight(1f)
                                )
                                QuickToolTile(
                                    title = stringResource(R.string.module_transfer_history_title),
                                    icon = Icons.Outlined.History,
                                    onClick = { onNavigateToRoute(ShareFlowRoutes.TRANSFER_HISTORY) },
                                    testTag = "home_quick_tool_history",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    item(key = "bottom_spacer", contentType = "spacer") {
                        Spacer(modifier = Modifier.height(spacing.sm))
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactHomeHeaderRow(
    onInviteClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val glass = ShareFlowDesign.glass

    val headerBorderStroke = remember(glass) {
        if (glass.isDark) {
            BorderStroke(width = 1.dp, color = glass.borderMiddle)
        } else {
            BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(listOf(glass.borderTop, glass.borderBottom))
            )
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(end = 8.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(glass.cardElevatedBackground)
                    .border(
                        border = headerBorderStroke,
                        shape = RoundedCornerShape(13.dp)
                    )
            ) {
                ShareFlowBrandLogoImage(
                    drawableResId = R.drawable.ic_shareflow_foreground_art,
                    contentDescription = stringResource(R.string.cd_app_logo),
                    targetSize = 34.dp,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("home_brand_logo")
                )
            }
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("home_brand_title")
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .heightIn(min = 48.dp)
                .widthIn(min = 48.dp)
                .clip(CircleShape)
                .clickable(
                    role = Role.Button,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = false, radius = 24.dp),
                    onClick = onInviteClick
                )
                .testTag("home_invite_button")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (glass.isDark) {
                            ShareFlowMarpleColors.Ruby.copy(alpha = 0.24f)
                        } else {
                            ShareFlowMarpleColors.Ruby.copy(alpha = 0.11f)
                        }
                    )
                    .border(
                        border = BorderStroke(
                            width = 1.dp,
                            color = ShareFlowMarpleColors.Ruby.copy(alpha = if (glass.isDark) 0.45f else 0.28f)
                        ),
                        shape = CircleShape
                    )
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = stringResource(R.string.home_invite_button_cd),
                    tint = if (glass.isDark) ShareFlowMarpleColors.Coral else ShareFlowMarpleColors.Ruby,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.home_invite_button),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (glass.isDark) ShareFlowMarpleColors.Coral else ShareFlowMarpleColors.Ruby,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun PrimaryActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    gradientStops: List<Color>,
    spotShadowColor: Color,
    contentColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tileShape = remember { RoundedCornerShape(28.dp) }
    val motion = ShareFlowDesign.motion
    val reducedMotion = ShareFlowDesign.reducedMotion
    val performanceProfile = ShareFlowDesign.performanceProfile
    val glass = ShareFlowDesign.glass
    val allowPressScale = !reducedMotion && performanceProfile.allowPressScaleMicroAnimations

    val interactionSource = remember { MutableInteractionSource() }
    val scaleModifier = if (allowPressScale) {
        val isPressed by interactionSource.collectIsPressedAsState()
        val scaleState = animateFloatAsState(
            targetValue = if (isPressed) motion.pressScale else 1f,
            animationSpec = motion.buttonSpring(),
            label = "home_hero_tile_scale_$testTag"
        )
        Modifier.graphicsLayer {
            val scale = scaleState.value
            scaleX = scale
            scaleY = scale
        }
    } else {
        Modifier
    }

    val solidDarkTileColor = gradientStops.firstOrNull() ?: ShareFlowMarpleColors.Ruby
    val tileBrush = remember(gradientStops, glass.isDark) {
        if (glass.isDark) null else Brush.linearGradient(colors = gradientStops)
    }
    val tileBorder = remember(glass.isDark, solidDarkTileColor) {
        if (glass.isDark) {
            BorderStroke(width = 1.dp, color = solidDarkTileColor)
        } else {
            BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.45f),
                        ShareFlowMarpleColors.Cream.copy(alpha = 0.16f)
                    )
                )
            )
        }
    }

    Box(
        modifier = modifier
            .height(144.dp)
            .then(scaleModifier)
            .shadow(
                elevation = 10.dp,
                shape = tileShape,
                clip = false,
                ambientColor = glass.ambientShadow,
                spotColor = spotShadowColor
            )
            .clip(tileShape)
            .then(
                if (tileBrush != null) {
                    Modifier.background(brush = tileBrush)
                } else {
                    Modifier.background(color = solidDarkTileColor)
                }
            )
            .border(
                border = tileBorder,
                shape = tileShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = Color.White),
                role = Role.Button,
                onClick = onClick
            )
            .testTag(testTag)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.18f))
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.30f),
                        shape = RoundedCornerShape(16.dp)
                    )
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = contentColor,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold
                ),
                color = contentColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.88f),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickToolTile(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val spacing = ShareFlowDesign.spacing
    SFGlassCard(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = spacing.sm),
        modifier = modifier
            .height(74.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(ShareFlowDesign.shapes.iconContainer)
                    .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.82f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun WifiOffStartupPromptCard(
    onEnableWifi: () -> Unit,
    onDismiss: () -> Unit
) {
    val spacing = ShareFlowDesign.spacing
    val semantic = ShareFlowDesign.semanticColors
    SFGlassCard(
        elevated = true,
        contentPadding = PaddingValues(spacing.cardPadding),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_wifi_off_banner")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(ShareFlowDesign.shapes.iconContainer)
                        .background(semantic.warningContainer)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WifiOff,
                        contentDescription = null,
                        tint = semantic.warningAccent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.wifi_prompt_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.wifi_prompt_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("home_wifi_dismiss_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.wifi_prompt_dismiss_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            com.example.shareflow.core.designsystem.components.SFPrimaryButton(
                text = stringResource(R.string.wifi_prompt_enable_action),
                onClick = onEnableWifi,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_wifi_enable_button")
            )
        }
    }
}
