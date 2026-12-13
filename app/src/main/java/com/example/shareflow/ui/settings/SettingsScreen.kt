package com.example.shareflow.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.shareflow.core.designsystem.components.ConfirmationDialog
import com.example.shareflow.core.designsystem.components.SFSnackbar
import com.example.shareflow.core.designsystem.components.SectionHeader
import com.example.shareflow.core.designsystem.theme.ShareFlowDesign
import com.example.shareflow.core.di.LocalAppContainer
import com.example.shareflow.core.di.shareFlowViewModelFactory
import com.example.shareflow.data.update.CloudUpdateManifest
import com.example.shareflow.domain.model.AccentColor
import com.example.shareflow.domain.model.AppLanguage
import com.example.shareflow.domain.model.DiscoveryVisibility
import com.example.shareflow.domain.model.FileOverwritePolicy
import com.example.shareflow.domain.model.HistoryRetentionPolicy
import com.example.shareflow.domain.model.PreferredConnectionMode
import com.example.shareflow.domain.model.ThemeMode
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    onOpenVault: (() -> Unit)? = null,
    onOpenUpdates: (() -> Unit)? = null,
    topBarClearance: Dp = 0.dp,
    bottomBarClearance: Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val factory = remember(container) {
        shareFlowViewModelFactory {
            SettingsViewModel(
                settingsRepository = container.settingsRepository,
                keystoreCipher = container.keystoreCipher,
                deviceIdentityManager = container.deviceIdentityManager,
                transferHistoryRepository = container.transferHistoryRepository,
                trustedDeviceRepository = container.trustedDeviceRepository,
                utilitiesRepository = container.utilitiesRepository,
                cloudUpdateManager = container.cloudUpdateManager,
                clock = container.clock,
                ioDispatcher = container.dispatchers.io
            )
        }
    }
    val viewModel: SettingsViewModel = viewModel(factory = factory)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val onInstallVerifiedCloudUpdate = remember(viewModel, container, context) {
        { apkPath: String ->
            viewModel.installVerifiedCloudUpdate(
                apkPath = apkPath,
                onNeedInstallPermission = {
                    val intent = container.permissionManager.createManageUnknownSourcesIntent()
                    runCatching { context.startActivity(intent) }
                }
            )
        }
    }

    SettingsContent(
        uiState = uiState,
        onDeviceNameDraftChange = viewModel::onDeviceNameDraftChange,
        onSaveDeviceName = viewModel::saveDeviceName,
        onPortDraftChange = viewModel::onPortDraftChange,
        onSavePort = viewModel::saveTransferPort,
        onThemeModeSelected = viewModel::onThemeModeSelected,
        onDynamicColorChanged = viewModel::onDynamicColorChanged,
        onAccentColorSelected = viewModel::onAccentColorSelected,
        onAppLanguageSelected = viewModel::onAppLanguageSelected,
        onPreferWifiDirectChanged = viewModel::onPreferWifiDirectChanged,
        onVerifySha256Changed = viewModel::onVerifySha256Changed,
        onAutoAcceptTrustedChanged = viewModel::onAutoAcceptTrustedChanged,
        onRequireVaultAuthChanged = viewModel::onRequireVaultAuthChanged,
        onResetToDefaults = viewModel::resetToDefaults,
        onFeedbackConsumed = viewModel::consumeFeedbackEvent,
        onDiscoveryVisibilitySelected = viewModel::onDiscoveryVisibilitySelected,
        onConnectionModeSelected = viewModel::onPreferredConnectionModeSelected,
        onBiometricPreferredChanged = viewModel::onBiometricUnlockPreferredChanged,
        onOpenVault = onOpenVault,
        onClearCache = viewModel::clearTemporaryCache,
        onClearHistory = viewModel::clearTransferHistory,
        onClearFavorites = viewModel::clearFavorites,
        onRevokeTrustedDevices = viewModel::revokeAllTrustedDevices,
        onCloudUpdateUrlDraftChange = viewModel::onCloudUpdateUrlDraftChange,
        onSaveCloudUpdateUrl = viewModel::saveCloudUpdateUrl,
        onCheckForCloudUpdates = viewModel::checkForCloudUpdates,
        onDownloadCloudUpdate = viewModel::downloadCloudUpdate,
        onPauseCloudUpdateDownload = viewModel::pauseCloudUpdateDownload,
        onCancelCloudUpdateDownload = viewModel::cancelCloudUpdateDownload,
        onOpenUpdates = onOpenUpdates,
        onInstallVerifiedCloudUpdate = onInstallVerifiedCloudUpdate,
        onAutoCheckUpdatesOnLaunchChanged = viewModel::onAutoCheckUpdatesOnLaunchChanged,
        onKeepScreenOnDuringTransferChanged = viewModel::onKeepScreenOnDuringTransferChanged,
        topBarClearance = topBarClearance,
        bottomBarClearance = bottomBarClearance,
        modifier = modifier
    )
}

@Composable
fun SettingsContent(
    uiState: SettingsUiState,
    onDeviceNameDraftChange: (String) -> Unit,
    onSaveDeviceName: () -> Unit,
    onPortDraftChange: (String) -> Unit,
    onSavePort: () -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onDynamicColorChanged: (Boolean) -> Unit,
    onAccentColorSelected: (AccentColor) -> Unit,
    onAppLanguageSelected: (AppLanguage) -> Unit,
    onPreferWifiDirectChanged: (Boolean) -> Unit,
    onVerifySha256Changed: (Boolean) -> Unit,
    onAutoAcceptTrustedChanged: (Boolean) -> Unit,
    onRequireVaultAuthChanged: (Boolean) -> Unit,
    onResetToDefaults: () -> Unit,
    onFeedbackConsumed: () -> Unit,
    onPickReceiveFolder: () -> Unit = {},
    onResetReceiveFolder: () -> Unit = {},
    onMaxConcurrentSelected: (Int) -> Unit = {},
    onOverwritePolicySelected: (FileOverwritePolicy) -> Unit = {},
    onNotificationsChanged: (Boolean) -> Unit = {},
    onHistoryRetentionSelected: (HistoryRetentionPolicy) -> Unit = {},
    onPruneExpiredHistory: () -> Unit = {},
    onDiscoveryVisibilitySelected: (DiscoveryVisibility) -> Unit = {},
    onConnectionModeSelected: (PreferredConnectionMode) -> Unit = {},
    onBiometricPreferredChanged: (Boolean) -> Unit = {},
    onOpenVault: (() -> Unit)? = null,
    onClearCache: () -> Unit = {},
    onClearHistory: () -> Unit = {},
    onClearFavorites: () -> Unit = {},
    onRevokeTrustedDevices: () -> Unit = {},
    onCloudUpdateUrlDraftChange: (String) -> Unit = {},
    onSaveCloudUpdateUrl: () -> Unit = {},
    onCheckForCloudUpdates: () -> Unit = {},
    onDownloadCloudUpdate: (CloudUpdateManifest) -> Unit = {},
    onPauseCloudUpdateDownload: () -> Unit = {},
    onCancelCloudUpdateDownload: () -> Unit = {},
    onOpenUpdates: (() -> Unit)? = null,
    onInstallVerifiedCloudUpdate: (String) -> Unit = {},
    onAutoCheckUpdatesOnLaunchChanged: (Boolean) -> Unit = {},
    onKeepScreenOnDuringTransferChanged: (Boolean) -> Unit = {},
    topBarClearance: Dp = 0.dp,
    bottomBarClearance: Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val spacing = ShareFlowDesign.spacing
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var showResetDialog by rememberSaveable { mutableStateOf(false) }

    val deviceNameSavedText = stringResource(R.string.settings_device_name_saved)
    val portSavedText = stringResource(R.string.settings_port_saved)
    val resetDoneText = stringResource(R.string.settings_reset_done)
    val folderSavedText = stringResource(R.string.settings_feedback_folder_saved)
    val cacheClearedText = stringResource(R.string.settings_feedback_cache_cleared)
    val historyClearedText = stringResource(R.string.settings_feedback_history_cleared)
    val historyPrunedText = stringResource(R.string.settings_feedback_history_pruned)
    val favoritesClearedText = stringResource(R.string.settings_feedback_favorites_cleared)
    val trustedRevokedText = stringResource(R.string.settings_feedback_trusted_revoked)
    val updateUrlSavedText = stringResource(R.string.settings_feedback_update_url_saved)
    val updateInstallPermText = stringResource(R.string.settings_feedback_update_install_perm)
    val updateInstallFailedText = stringResource(R.string.settings_feedback_update_install_failed)

    val lifecycleOwner = LocalLifecycleOwner.current
    var permissionRefreshTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionRefreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val hasNearbyPerm = remember(context, permissionRefreshTick) {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.NEARBY_WIFI_DEVICES
        } else {
            Manifest.permission.ACCESS_FINE_LOCATION
        }
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }
    val hasCameraPerm = remember(context, permissionRefreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
    }
    val hasNotificationsPerm = remember(context, permissionRefreshTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
    val hasContactsPerm = remember(context, permissionRefreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
    }

    val onOpenSystemPermissions = remember(context) {
        {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
            Unit
        }
    }
    val onRequestReset = remember { { showResetDialog = true } }
    val onContactFeedback = remember(coroutineScope, snackbarHostState) {
        { message: String ->
            coroutineScope.launch {
                snackbarHostState.showSnackbar(message)
            }
            Unit
        }
    }

    LaunchedEffect(uiState.feedbackEvent) {
        val message = when (uiState.feedbackEvent) {
            SettingsFeedbackType.DEVICE_NAME_SAVED -> deviceNameSavedText
            SettingsFeedbackType.PORT_SAVED -> portSavedText
            SettingsFeedbackType.RESET_DONE -> resetDoneText
            SettingsFeedbackType.FOLDER_SAVED -> folderSavedText
            SettingsFeedbackType.CACHE_CLEARED -> cacheClearedText
            SettingsFeedbackType.HISTORY_CLEARED -> historyClearedText
            SettingsFeedbackType.HISTORY_PRUNED -> historyPrunedText
            SettingsFeedbackType.FAVORITES_CLEARED -> favoritesClearedText
            SettingsFeedbackType.TRUSTED_REVOKED -> trustedRevokedText
            SettingsFeedbackType.UPDATE_URL_SAVED -> updateUrlSavedText
            SettingsFeedbackType.UPDATE_INSTALL_PERMISSION_REQUIRED -> updateInstallPermText
            SettingsFeedbackType.UPDATE_INSTALL_LAUNCH_FAILED -> updateInstallFailedText
            null -> null
        }
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onFeedbackConsumed()
        }
    }

    if (showResetDialog) {
        ConfirmationDialog(
            title = stringResource(R.string.settings_reset_dialog_title),
            body = stringResource(R.string.settings_reset_dialog_body),
            confirmLabel = stringResource(R.string.action_reset),
            onConfirm = {
                showResetDialog = false
                onResetToDefaults()
            },
            onDismiss = { showResetDialog = false },
            isDestructive = true,
            confirmTestTag = "settings_confirm_reset_button"
        )
    }

    val listContentPadding = remember(spacing, topBarClearance, bottomBarClearance) {
        PaddingValues(
            start = spacing.screenHorizontal,
            end = spacing.screenHorizontal,
            top = topBarClearance + spacing.md,
            bottom = spacing.md + bottomBarClearance
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = bottomBarClearance),
                snackbar = { data -> SFSnackbar(snackbarData = data) }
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
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = spacing.maxContentWidth)
                    .testTag("settings_list"),
                contentPadding = listContentPadding,
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                item(key = "settings_title", contentType = "header") {
                    SectionHeader(title = stringResource(R.string.settings_title))
                }

                // 1. Unified Language, Appearance & Device Info Card
                item(key = "section_general_device", contentType = "general_device") {
                    GeneralDeviceSettingsCard(
                        appLanguage = uiState.settings.appLanguage,
                        onAppLanguageSelected = onAppLanguageSelected,
                        themeMode = uiState.settings.themeMode,
                        onThemeModeSelected = onThemeModeSelected,
                        deviceNameDraft = uiState.deviceNameDraft,
                        persistedDeviceName = uiState.settings.deviceName,
                        deviceNameError = uiState.deviceNameError,
                        isSaving = uiState.isSaving,
                        onDeviceNameDraftChange = onDeviceNameDraftChange,
                        onSaveDeviceName = onSaveDeviceName,
                        keepScreenOnDuringTransfer = uiState.settings.keepScreenOnDuringTransfer,
                        onKeepScreenOnDuringTransferChanged = onKeepScreenOnDuringTransferChanged
                    )
                }

                // 2. Permissions Status Section
                item(key = "section_permissions", contentType = "permissions") {
                    PermissionsSettingsSection(
                        hasNearbyPerm = hasNearbyPerm,
                        hasCameraPerm = hasCameraPerm,
                        hasNotificationsPerm = hasNotificationsPerm,
                        hasContactsPerm = hasContactsPerm,
                        onOpenSystemPermissions = onOpenSystemPermissions
                    )
                }

                // 3. About Section, App Update & Reset Action
                item(key = "section_about", contentType = "about") {
                    AboutSettingsSection(
                        onAppUpdate = onOpenUpdates ?: onCheckForCloudUpdates,
                        onRequestReset = onRequestReset
                    )
                }

                // 4. Personal Contact & Social Media Section
                item(key = "section_contact_me", contentType = "contact_me") {
                    ContactMeSettingsSection(onShowFeedback = onContactFeedback)
                }

                item(key = "settings_bottom_spacer", contentType = "spacer") {
                    Spacer(modifier = Modifier.height(spacing.md))
                }
            }
        }
    }
}
