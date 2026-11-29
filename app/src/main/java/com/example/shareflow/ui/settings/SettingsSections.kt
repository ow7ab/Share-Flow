package com.example.shareflow.ui.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.BuildConfig
import com.example.R
import com.example.shareflow.core.common.ShareFlowFormatters
import com.example.shareflow.core.designsystem.components.PrimaryActionButton
import com.example.shareflow.core.designsystem.components.SFGlassCard
import com.example.shareflow.core.designsystem.components.SecondaryActionButton
import com.example.shareflow.core.designsystem.components.ShareFlowInputDefaults
import com.example.shareflow.core.designsystem.components.StatusPill
import com.example.shareflow.core.designsystem.theme.ShareFlowDesign
import com.example.shareflow.core.designsystem.theme.ShareFlowMarpleColors
import com.example.shareflow.core.designsystem.theme.ShareFlowMonoStyle
import com.example.shareflow.core.designsystem.theme.swatchColor
import com.example.shareflow.data.update.GitHubReleasesParser
import com.example.shareflow.domain.model.AccentColor
import com.example.shareflow.domain.model.AppLanguage
import com.example.shareflow.domain.model.DiscoveryVisibility
import com.example.shareflow.domain.model.FileOverwritePolicy
import com.example.shareflow.domain.model.HistoryRetentionPolicy
import com.example.shareflow.domain.model.PreferredConnectionMode
import com.example.shareflow.domain.model.ThemeMode

@Composable
internal fun AppearanceSettingsSection(
    themeMode: ThemeMode,
    accentColor: AccentColor,
    useDynamicColor: Boolean,
    isDark: Boolean,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onAccentColorSelected: (AccentColor) -> Unit,
    onDynamicColorChanged: (Boolean) -> Unit
) {
    val spacing = ShareFlowDesign.spacing
    val onSelectSystem = remember(onThemeModeSelected) { { onThemeModeSelected(ThemeMode.SYSTEM) } }
    val onSelectLight = remember(onThemeModeSelected) { { onThemeModeSelected(ThemeMode.LIGHT) } }
    val onSelectDark = remember(onThemeModeSelected) { { onThemeModeSelected(ThemeMode.DARK) } }

    SettingsGroupCard(
        title = stringResource(R.string.settings_section_appearance),
        testTag = "settings_section_appearance"
    ) {
        Text(
            text = stringResource(R.string.settings_theme_label),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            SettingsOptionChip(
                label = stringResource(R.string.settings_theme_system),
                selected = themeMode == ThemeMode.SYSTEM,
                onClick = onSelectSystem,
                testTag = "settings_theme_system_chip",
                modifier = Modifier.weight(1f)
            )
            SettingsOptionChip(
                label = stringResource(R.string.settings_theme_light),
                selected = themeMode == ThemeMode.LIGHT,
                onClick = onSelectLight,
                testTag = "settings_theme_light_chip",
                modifier = Modifier.weight(1f)
            )
            SettingsOptionChip(
                label = stringResource(R.string.settings_theme_dark),
                selected = themeMode == ThemeMode.DARK,
                onClick = onSelectDark,
                testTag = "settings_theme_dark_chip",
                modifier = Modifier.weight(1f)
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = stringResource(R.string.settings_accent_color_label),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AccentColor.entries.forEach { accent ->
                AccentColorSwatch(
                    accent = accent,
                    color = accent.swatchColor(isDark),
                    selected = accentColor == accent,
                    enabled = !useDynamicColor,
                    onClick = remember(onAccentColorSelected, accent) { { onAccentColorSelected(accent) } }
                )
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingsToggleRow(
                title = stringResource(R.string.settings_dynamic_color_title),
                description = stringResource(R.string.settings_dynamic_color_desc),
                checked = useDynamicColor,
                onCheckedChange = onDynamicColorChanged,
                testTag = "settings_dynamic_color_switch"
            )
        }
    }
}

@Composable
internal fun LanguageSettingsSection(
    appLanguage: AppLanguage,
    onAppLanguageSelected: (AppLanguage) -> Unit
) {
    val spacing = ShareFlowDesign.spacing
    val onSelectSystem = remember(onAppLanguageSelected) { { onAppLanguageSelected(AppLanguage.SYSTEM) } }
    val onSelectEnglish = remember(onAppLanguageSelected) { { onAppLanguageSelected(AppLanguage.ENGLISH) } }
    val onSelectArabic = remember(onAppLanguageSelected) { { onAppLanguageSelected(AppLanguage.ARABIC) } }

    SettingsGroupCard(
        title = stringResource(R.string.settings_section_language),
        testTag = "settings_section_language"
    ) {
        Text(
            text = stringResource(R.string.settings_language_label),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            SettingsOptionChip(
                label = stringResource(R.string.settings_language_system),
                selected = appLanguage == AppLanguage.SYSTEM,
                onClick = onSelectSystem,
                testTag = "settings_language_system_chip",
                modifier = Modifier.weight(1f)
            )
            SettingsOptionChip(
                label = stringResource(R.string.settings_language_english),
                selected = appLanguage == AppLanguage.ENGLISH,
                onClick = onSelectEnglish,
                testTag = "settings_language_english_chip",
                modifier = Modifier.weight(1f)
            )
            SettingsOptionChip(
                label = stringResource(R.string.settings_language_arabic),
                selected = appLanguage == AppLanguage.ARABIC,
                onClick = onSelectArabic,
                testTag = "settings_language_arabic_chip",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
internal fun DeviceIdentitySettingsSection(
    deviceNameDraft: String,
    persistedDeviceName: String,
    deviceNameError: Boolean,
    isSaving: Boolean,
    shortDeviceId: String?,
    formattedFingerprint: String?,
    deviceModelLabel: String,
    androidVersionLabel: String,
    preferredConnectionMode: PreferredConnectionMode,
    discoveryVisibility: DiscoveryVisibility,
    onDeviceNameDraftChange: (String) -> Unit,
    onSaveDeviceName: () -> Unit,
    onConnectionModeSelected: (PreferredConnectionMode) -> Unit,
    onDiscoveryVisibilitySelected: (DiscoveryVisibility) -> Unit
) {
    val spacing = ShareFlowDesign.spacing
    val inputColors = ShareFlowInputDefaults.outlinedTextFieldColors()

    SettingsGroupCard(
        title = stringResource(R.string.settings_section_identity),
        testTag = "settings_section_device_info"
    ) {
        OutlinedTextField(
            value = deviceNameDraft,
            onValueChange = onDeviceNameDraftChange,
            label = { Text(stringResource(R.string.settings_device_name_label)) },
            placeholder = { Text(stringResource(R.string.settings_device_name_placeholder)) },
            shape = ShareFlowDesign.shapes.input,
            colors = inputColors,
            isError = deviceNameError,
            supportingText = if (deviceNameError) {
                { Text(stringResource(R.string.settings_device_name_error)) }
            } else null,
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_device_name_input")
        )
        PrimaryActionButton(
            text = stringResource(R.string.settings_save_action),
            onClick = onSaveDeviceName,
            enabled = deviceNameDraft != persistedDeviceName,
            isLoading = isSaving,
            leadingIcon = Icons.Filled.Save,
            modifier = Modifier
                .align(Alignment.End)
                .testTag("settings_save_device_name_button")
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        if (shortDeviceId != null && formattedFingerprint != null) {
            SettingsInfoRow(
                label = stringResource(R.string.settings_device_id_label),
                value = shortDeviceId
            )
            SettingsInfoRow(
                label = stringResource(R.string.settings_device_fingerprint_label),
                value = formattedFingerprint
            )
        }
        SettingsInfoRow(
            label = stringResource(R.string.settings_device_model_label),
            value = deviceModelLabel
        )
        SettingsInfoRow(
            label = stringResource(R.string.settings_device_android_label),
            value = androidVersionLabel
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = stringResource(R.string.settings_connection_mode_label),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            PreferredConnectionMode.entries.forEach { mode ->
                val labelRes = when (mode) {
                    PreferredConnectionMode.AUTO -> R.string.settings_conn_auto
                    PreferredConnectionMode.WIFI_DIRECT -> R.string.settings_conn_wifi_direct
                    PreferredConnectionMode.LOCAL_WIFI -> R.string.settings_conn_local_wifi
                    PreferredConnectionMode.HOTSPOT -> R.string.settings_conn_hotspot
                }
                SettingsOptionChip(
                    label = stringResource(labelRes),
                    selected = preferredConnectionMode == mode,
                    onClick = remember(onConnectionModeSelected, mode) { { onConnectionModeSelected(mode) } },
                    testTag = "settings_conn_${mode.name.lowercase()}"
                )
            }
        }

        Text(
            text = stringResource(R.string.settings_discovery_visibility_label),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            DiscoveryVisibility.entries.forEach { vis ->
                val labelRes = when (vis) {
                    DiscoveryVisibility.EVERYONE_NEARBY -> R.string.settings_vis_everyone
                    DiscoveryVisibility.TRUSTED_ONLY -> R.string.settings_vis_trusted
                    DiscoveryVisibility.HIDDEN -> R.string.settings_vis_hidden
                }
                SettingsOptionChip(
                    label = stringResource(labelRes),
                    selected = discoveryVisibility == vis,
                    onClick = remember(onDiscoveryVisibilitySelected, vis) { { onDiscoveryVisibilitySelected(vis) } },
                    testTag = "settings_visibility_${vis.name.lowercase()}"
                )
            }
        }
    }
}

@Composable
internal fun TransferSettingsSection(
    defaultSaveDirectoryUri: String?,
    portDraft: String,
    persistedTransferPort: Int,
    portError: Boolean,
    isSaving: Boolean,
    maxConcurrentTransfers: Int,
    fileOverwritePolicy: FileOverwritePolicy,
    preferWifiDirect: Boolean,
    verifySha256AfterTransfer: Boolean,
    autoAcceptTrustedDevices: Boolean,
    transferNotificationsEnabled: Boolean,
    historyRetentionPolicy: HistoryRetentionPolicy,
    onPickReceiveFolder: () -> Unit,
    onResetReceiveFolder: () -> Unit,
    onPortDraftChange: (String) -> Unit,
    onSavePort: () -> Unit,
    onMaxConcurrentSelected: (Int) -> Unit,
    onOverwritePolicySelected: (FileOverwritePolicy) -> Unit,
    onPreferWifiDirectChanged: (Boolean) -> Unit,
    onVerifySha256Changed: (Boolean) -> Unit,
    onAutoAcceptTrustedChanged: (Boolean) -> Unit,
    onNotificationsChanged: (Boolean) -> Unit,
    onHistoryRetentionSelected: (HistoryRetentionPolicy) -> Unit,
    onPruneExpiredHistory: () -> Unit
) {
    val spacing = ShareFlowDesign.spacing
    val inputColors = ShareFlowInputDefaults.outlinedTextFieldColors()

    SettingsGroupCard(
        title = stringResource(R.string.settings_section_transfer),
        testTag = "settings_section_transfer"
    ) {
        Text(
            text = stringResource(R.string.settings_receive_folder_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = defaultSaveDirectoryUri ?: stringResource(R.string.settings_receive_folder_default),
            style = ShareFlowMonoStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("settings_receive_folder_value")
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            SecondaryActionButton(
                text = stringResource(R.string.settings_receive_folder_pick),
                onClick = onPickReceiveFolder,
                outlined = true,
                leadingIcon = Icons.Filled.FolderOpen,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_pick_receive_folder_button")
            )
            if (defaultSaveDirectoryUri != null) {
                TextButton(
                    onClick = onResetReceiveFolder,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(stringResource(R.string.settings_receive_folder_reset))
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            OutlinedTextField(
                value = portDraft,
                onValueChange = onPortDraftChange,
                label = { Text(stringResource(R.string.settings_port_label)) },
                shape = ShareFlowDesign.shapes.input,
                colors = inputColors,
                isError = portError,
                supportingText = if (portError) {
                    { Text(stringResource(R.string.settings_port_error)) }
                } else null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_port_input")
            )
            PrimaryActionButton(
                text = stringResource(R.string.settings_save_action),
                onClick = onSavePort,
                enabled = !isSaving && portDraft != persistedTransferPort.toString(),
                modifier = Modifier
                    .padding(top = 6.dp)
                    .testTag("settings_save_port_button")
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = stringResource(R.string.settings_concurrent_transfers_label),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            for (count in 1..4) {
                SettingsOptionChip(
                    label = count.toString(),
                    selected = maxConcurrentTransfers == count,
                    onClick = remember(onMaxConcurrentSelected, count) { { onMaxConcurrentSelected(count) } },
                    testTag = "settings_concurrent_$count",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = stringResource(R.string.settings_overwrite_policy_label),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            FileOverwritePolicy.entries.forEach { policy ->
                val labelRes = when (policy) {
                    FileOverwritePolicy.KEEP_BOTH_RENAME -> R.string.settings_overwrite_keep_both
                    FileOverwritePolicy.SKIP_EXISTING -> R.string.settings_overwrite_skip
                    FileOverwritePolicy.OVERWRITE_WITH_CONFIRMATION -> R.string.settings_overwrite_confirm
                }
                SettingsOptionChip(
                    label = stringResource(labelRes),
                    selected = fileOverwritePolicy == policy,
                    onClick = remember(onOverwritePolicySelected, policy) { { onOverwritePolicySelected(policy) } },
                    testTag = "settings_overwrite_${policy.name.lowercase()}"
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SettingsToggleRow(
            title = stringResource(R.string.settings_wifi_direct_title),
            description = stringResource(R.string.settings_wifi_direct_desc),
            checked = preferWifiDirect,
            onCheckedChange = onPreferWifiDirectChanged,
            testTag = "settings_wifi_direct_switch"
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SettingsToggleRow(
            title = stringResource(R.string.settings_sha256_title),
            description = stringResource(R.string.settings_sha256_desc),
            checked = verifySha256AfterTransfer,
            onCheckedChange = onVerifySha256Changed,
            testTag = "settings_sha256_switch"
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SettingsToggleRow(
            title = stringResource(R.string.settings_auto_accept_title),
            description = stringResource(R.string.settings_auto_accept_desc),
            checked = autoAcceptTrustedDevices,
            onCheckedChange = onAutoAcceptTrustedChanged,
            testTag = "settings_auto_accept_switch"
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SettingsToggleRow(
            title = stringResource(R.string.settings_notifications_title),
            description = stringResource(R.string.settings_notifications_desc),
            checked = transferNotificationsEnabled,
            onCheckedChange = onNotificationsChanged,
            testTag = "settings_notifications_switch"
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = stringResource(R.string.settings_history_retention_label),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            HistoryRetentionPolicy.entries.forEach { policy ->
                val labelRes = when (policy) {
                    HistoryRetentionPolicy.DAYS_7 -> R.string.settings_retention_7d
                    HistoryRetentionPolicy.DAYS_30 -> R.string.settings_retention_30d
                    HistoryRetentionPolicy.DAYS_90 -> R.string.settings_retention_90d
                    HistoryRetentionPolicy.KEEP_FOREVER -> R.string.settings_retention_forever
                }
                SettingsOptionChip(
                    label = stringResource(labelRes),
                    selected = historyRetentionPolicy == policy,
                    onClick = remember(onHistoryRetentionSelected, policy) { { onHistoryRetentionSelected(policy) } },
                    testTag = "settings_retention_${policy.name.lowercase()}"
                )
            }
        }
        if (historyRetentionPolicy.days != null) {
            SecondaryActionButton(
                text = stringResource(R.string.settings_prune_history_action),
                onClick = onPruneExpiredHistory,
                outlined = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_prune_history_button")
            )
        }
    }
}

@Composable
internal fun PrivacyVaultSettingsSection(
    requireVaultAuthentication: Boolean,
    biometricUnlockPreferred: Boolean,
    isKeystoreAvailable: Boolean,
    onOpenVault: (() -> Unit)?,
    onRequireVaultAuthChanged: (Boolean) -> Unit,
    onBiometricPreferredChanged: (Boolean) -> Unit
) {
    val spacing = ShareFlowDesign.spacing
    val semantic = ShareFlowDesign.semanticColors

    SettingsGroupCard(
        title = stringResource(R.string.settings_section_security),
        testTag = "settings_section_privacy"
    ) {
        if (onOpenVault != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_open_vault_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.settings_open_vault_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SecondaryActionButton(
                    text = stringResource(R.string.settings_open_vault_action),
                    onClick = onOpenVault,
                    outlined = true,
                    leadingIcon = Icons.Filled.Lock,
                    modifier = Modifier.testTag("settings_open_vault_button")
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        SettingsToggleRow(
            title = stringResource(R.string.settings_vault_pin_title),
            description = stringResource(R.string.settings_vault_pin_desc),
            checked = requireVaultAuthentication,
            onCheckedChange = onRequireVaultAuthChanged,
            testTag = "settings_vault_auth_switch"
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SettingsToggleRow(
            title = stringResource(R.string.settings_biometric_title),
            description = stringResource(R.string.settings_biometric_desc),
            checked = biometricUnlockPreferred,
            onCheckedChange = onBiometricPreferredChanged,
            testTag = "settings_biometric_switch"
        )
        if (isKeystoreAvailable) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                Icon(
                    imageVector = Icons.Filled.Key,
                    contentDescription = null,
                    tint = semantic.verifiedBadge,
                    modifier = Modifier.size(18.dp)
                )
                StatusPill(
                    label = stringResource(R.string.settings_keystore_status),
                    containerColor = semantic.verifiedContainer,
                    contentColor = semantic.verifiedBadge
                )
            }
        }
    }
}

@Composable
internal fun PermissionsSettingsSection(
    hasNearbyPerm: Boolean,
    hasCameraPerm: Boolean,
    hasNotificationsPerm: Boolean,
    hasContactsPerm: Boolean,
    onOpenSystemPermissions: () -> Unit
) {
    SettingsGroupCard(
        title = stringResource(R.string.settings_section_permissions),
        testTag = "settings_section_permissions"
    ) {
        Text(
            text = stringResource(R.string.settings_permissions_summary),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        PermissionStatusRow(
            label = stringResource(R.string.settings_perm_nearby_label),
            granted = hasNearbyPerm
        )
        PermissionStatusRow(
            label = stringResource(R.string.settings_perm_camera_label),
            granted = hasCameraPerm
        )
        PermissionStatusRow(
            label = stringResource(R.string.settings_perm_notifications_label),
            granted = hasNotificationsPerm
        )
        PermissionStatusRow(
            label = stringResource(R.string.settings_perm_contacts_label),
            granted = hasContactsPerm
        )
        SecondaryActionButton(
            text = stringResource(R.string.settings_permissions_system_action),
            onClick = onOpenSystemPermissions,
            outlined = false,
            leadingIcon = Icons.Filled.AdminPanelSettings,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_open_permissions_button")
        )
    }
}

@Composable
internal fun LocalDataSettingsSection(
    temporaryCacheBytes: Long,
    trustedDeviceCount: Int,
    onClearCache: () -> Unit,
    onRequestClearHistory: () -> Unit,
    onRequestClearFavorites: () -> Unit,
    onRequestRevokeTrusted: () -> Unit
) {
    val locale = ShareFlowDesign.locale
    val formattedCacheSize = remember(temporaryCacheBytes, locale) {
        ShareFlowFormatters.formatBytes(temporaryCacheBytes, locale)
    }

    SettingsGroupCard(
        title = stringResource(R.string.settings_section_local_data),
        testTag = "settings_section_local_data"
    ) {
        SecondaryActionButton(
            text = stringResource(R.string.settings_clear_cache_action, formattedCacheSize),
            onClick = onClearCache,
            outlined = true,
            leadingIcon = Icons.Filled.CleaningServices,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_clear_cache_button")
        )
        SecondaryActionButton(
            text = stringResource(R.string.settings_clear_history_action),
            onClick = onRequestClearHistory,
            outlined = true,
            leadingIcon = Icons.Filled.DeleteSweep,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_clear_history_button")
        )
        SecondaryActionButton(
            text = stringResource(R.string.settings_clear_favorites_action),
            onClick = onRequestClearFavorites,
            outlined = true,
            leadingIcon = Icons.Filled.DeleteSweep,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_clear_favorites_button")
        )
        SecondaryActionButton(
            text = stringResource(R.string.settings_revoke_trusted_action, trustedDeviceCount),
            onClick = onRequestRevokeTrusted,
            outlined = true,
            isDestructive = true,
            leadingIcon = Icons.Filled.Security,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_revoke_trusted_button")
        )
    }
}

@Composable
internal fun AboutSettingsSection(
    onRequestReset: () -> Unit
) {
    val spacing = ShareFlowDesign.spacing
    val context = LocalContext.current
    val density = LocalDensity.current
    val logoSizePx = remember(density) { with(density) { 48.dp.roundToPx() }.coerceAtLeast(48) }
    // Decode & downsample the 512x512 WebP app icon asynchronously off the Main Thread via Coil
    val logoRequest = remember(context, logoSizePx) {
        ImageRequest.Builder(context)
            .data(R.drawable.ic_shareflow_foreground_art)
            .size(logoSizePx)
            .crossfade(false)
            .build()
    }

    SettingsGroupCard(
        title = stringResource(R.string.settings_section_about),
        testTag = "settings_section_about"
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            AsyncImage(
                model = logoRequest,
                contentDescription = stringResource(R.string.cd_app_logo),
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(48.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (GitHubReleasesParser.isUnifiedNumericVersion(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)) {
                        stringResource(
                            R.string.settings_about_version_unified_format,
                            BuildConfig.VERSION_NAME
                        )
                    } else {
                        stringResource(
                            R.string.settings_about_version_format,
                            BuildConfig.VERSION_NAME,
                            BuildConfig.VERSION_CODE.toString()
                        )
                    },
                    style = ShareFlowMonoStyle,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Text(
            text = stringResource(R.string.settings_about_architecture),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SecondaryActionButton(
            text = stringResource(R.string.settings_reset_action),
            onClick = onRequestReset,
            outlined = true,
            isDestructive = true,
            leadingIcon = Icons.Filled.RestartAlt,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_reset_button")
        )
    }
}

@Composable
internal fun PermissionStatusRow(
    label: String,
    granted: Boolean
) {
    val semantic = ShareFlowDesign.semanticColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        StatusPill(
            label = stringResource(
                if (granted) R.string.settings_perm_granted else R.string.settings_perm_not_granted
            ),
            containerColor = if (granted) semantic.verifiedContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = if (granted) semantic.verifiedBadge else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun SettingsInfoRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = ShareFlowMonoStyle,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun AccentColorSwatch(
    accent: AccentColor,
    color: Color,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val accentName = stringResource(
        when (accent) {
            AccentColor.COBALT -> R.string.settings_accent_cobalt
            AccentColor.CYAN -> R.string.settings_accent_cyan
            AccentColor.EMERALD -> R.string.settings_accent_emerald
            AccentColor.CORAL -> R.string.settings_accent_coral
            AccentColor.VIOLET -> R.string.settings_accent_violet
        }
    )
    val cdText = stringResource(R.string.ds_cd_accent_color_format, accentName)
    val stateText = stringResource(
        if (selected) R.string.ds_state_selected else R.string.ds_state_not_selected
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(
                    enabled = enabled,
                    role = Role.RadioButton,
                    onClick = onClick
                )
                .semantics {
                    contentDescription = cdText
                    stateDescription = stateText
                }
                .testTag("settings_accent_${accent.name.lowercase()}")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (enabled) color else color.copy(alpha = 0.35f))
                    .then(
                        if (selected) {
                            Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                        } else {
                            Modifier
                        }
                    )
            ) {
                if (selected) {
                    val isLightSwatch = color == ShareFlowMarpleColors.Cream ||
                        color == ShareFlowMarpleColors.Peach
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = if (isLightSwatch) {
                            ShareFlowMarpleColors.LightTextPrimary
                        } else {
                            Color.White
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Text(
            text = accentName,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.outline
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun SettingsGroupCard(
    title: String,
    testTag: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val spacing = ShareFlowDesign.spacing
    SFGlassCard(
        contentPadding = PaddingValues(spacing.cardPadding),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

/**
 * Lightweight single-box selectable option chip matching ShareFlow's visual chip design while
 * avoiding Material 3 FilterChip's deep Surface/StateLayer layout tree across 24 Settings options.
 */
@Composable
internal fun SettingsOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val shape = ShareFlowDesign.shapes.chip
    val glass = ShareFlowDesign.glass
    val colorScheme = MaterialTheme.colorScheme
    val containerColor = if (selected) {
        colorScheme.primaryContainer.copy(alpha = 0.85f)
    } else {
        glass.cardBackground
    }
    val labelColor = if (selected) {
        colorScheme.onPrimaryContainer
    } else {
        colorScheme.onSurfaceVariant
    }
    val borderColor = if (selected) {
        colorScheme.primary.copy(alpha = 0.72f)
    } else {
        glass.borderMiddle
    }
    val borderWidth = if (selected) 1.25.dp else 1.dp

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .clip(shape)
            .background(containerColor)
            .border(width = borderWidth, color = borderColor, shape = shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .testTag(testTag)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun SettingsToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
