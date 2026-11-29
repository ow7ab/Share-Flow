package com.example.shareflow.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.BuildConfig
import com.example.R
import com.example.shareflow.core.designsystem.components.PrimaryActionButton
import com.example.shareflow.core.designsystem.components.SFGlassCard
import com.example.shareflow.core.designsystem.components.SecondaryActionButton
import com.example.shareflow.core.designsystem.components.ShareFlowInputDefaults
import com.example.shareflow.core.designsystem.components.StatusPill
import com.example.shareflow.core.designsystem.theme.ShareFlowDesign
import com.example.shareflow.core.designsystem.theme.ShareFlowMonoStyle
import com.example.shareflow.data.update.GitHubReleasesParser
import com.example.shareflow.domain.model.AppLanguage
import com.example.shareflow.domain.model.ThemeMode

/**
 * Unified Settings card combining Language, Appearance, and Device Information
 * inside a single surface with clear dividers and generous spacing.
 */
@Composable
internal fun GeneralDeviceSettingsCard(
    appLanguage: AppLanguage,
    onAppLanguageSelected: (AppLanguage) -> Unit,
    themeMode: ThemeMode,
    onThemeModeSelected: (ThemeMode) -> Unit,
    deviceNameDraft: String,
    persistedDeviceName: String,
    deviceNameError: Boolean,
    isSaving: Boolean,
    onDeviceNameDraftChange: (String) -> Unit,
    onSaveDeviceName: () -> Unit,
    keepScreenOnDuringTransfer: Boolean = true,
    onKeepScreenOnDuringTransferChanged: (Boolean) -> Unit = {}
) {
    val spacing = ShareFlowDesign.spacing
    val inputColors = ShareFlowInputDefaults.outlinedTextFieldColors()

    val onSelectLangSystem = remember(onAppLanguageSelected) { { onAppLanguageSelected(AppLanguage.SYSTEM) } }
    val onSelectLangEnglish = remember(onAppLanguageSelected) { { onAppLanguageSelected(AppLanguage.ENGLISH) } }
    val onSelectLangArabic = remember(onAppLanguageSelected) { { onAppLanguageSelected(AppLanguage.ARABIC) } }

    val onSelectThemeSystem = remember(onThemeModeSelected) { { onThemeModeSelected(ThemeMode.SYSTEM) } }
    val onSelectThemeLight = remember(onThemeModeSelected) { { onThemeModeSelected(ThemeMode.LIGHT) } }
    val onSelectThemeDark = remember(onThemeModeSelected) { { onThemeModeSelected(ThemeMode.DARK) } }

    SFGlassCard(
        contentPadding = PaddingValues(spacing.cardPadding),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_card_general_device")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            // 1. Language
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_section_language"),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Text(
                    text = stringResource(R.string.settings_section_language),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    SettingsOptionChip(
                        label = stringResource(R.string.settings_language_system),
                        selected = appLanguage == AppLanguage.SYSTEM,
                        onClick = onSelectLangSystem,
                        testTag = "settings_language_system_chip",
                        modifier = Modifier.weight(1f)
                    )
                    SettingsOptionChip(
                        label = stringResource(R.string.settings_language_english),
                        selected = appLanguage == AppLanguage.ENGLISH,
                        onClick = onSelectLangEnglish,
                        testTag = "settings_language_english_chip",
                        modifier = Modifier.weight(1f)
                    )
                    SettingsOptionChip(
                        label = stringResource(R.string.settings_language_arabic),
                        selected = appLanguage == AppLanguage.ARABIC,
                        onClick = onSelectLangArabic,
                        testTag = "settings_language_arabic_chip",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 2. Appearance
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_section_appearance"),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Text(
                    text = stringResource(R.string.settings_section_appearance),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    SettingsOptionChip(
                        label = stringResource(R.string.settings_theme_system),
                        selected = themeMode == ThemeMode.SYSTEM,
                        onClick = onSelectThemeSystem,
                        testTag = "settings_theme_system_chip",
                        modifier = Modifier.weight(1f)
                    )
                    SettingsOptionChip(
                        label = stringResource(R.string.settings_theme_light),
                        selected = themeMode == ThemeMode.LIGHT,
                        onClick = onSelectThemeLight,
                        testTag = "settings_theme_light_chip",
                        modifier = Modifier.weight(1f)
                    )
                    SettingsOptionChip(
                        label = stringResource(R.string.settings_theme_dark),
                        selected = themeMode == ThemeMode.DARK,
                        onClick = onSelectThemeDark,
                        testTag = "settings_theme_dark_chip",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 3. Device Information
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_section_device_info"),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Text(
                    text = stringResource(R.string.settings_section_identity),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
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
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 4. Keep Screen On During Large File Transfers
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        role = Role.Switch,
                        onClick = { onKeepScreenOnDuringTransferChanged(!keepScreenOnDuringTransfer) }
                    )
                    .padding(vertical = 2.dp)
                    .testTag("settings_keep_screen_on_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Filled.BrightnessHigh,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_keep_screen_on_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.settings_keep_screen_on_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = keepScreenOnDuringTransfer,
                    onCheckedChange = onKeepScreenOnDuringTransferChanged,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("settings_keep_screen_on_switch")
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
internal fun AboutSettingsSection(
    onAppUpdate: () -> Unit,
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
            text = stringResource(R.string.settings_about_update_app),
            onClick = onAppUpdate,
            outlined = false,
            leadingIcon = Icons.Filled.SystemUpdate,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_app_update_button")
        )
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
 * avoiding Material 3 FilterChip's deep Surface/StateLayer layout tree across Settings options.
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
