package com.example.shareflow.core.designsystem.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DevicesOther
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.TabletAndroid
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.foundation.shape.RoundedCornerShape
import coil.compose.AsyncImage
import com.example.shareflow.core.common.rememberThumbnailImageRequest
import com.example.shareflow.domain.model.TransferFileType
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.shareflow.core.common.ShareFlowFormatters
import com.example.shareflow.core.designsystem.theme.ShareFlowDesign
import com.example.shareflow.core.designsystem.theme.ShareFlowMonoStyle
import com.example.shareflow.domain.model.ConnectionType
import com.example.shareflow.domain.model.DeviceType
import com.example.shareflow.domain.model.PeerConnectionStatus
import com.example.shareflow.domain.model.PeerDevice
import com.example.shareflow.domain.model.TransferComponentRecord
import com.example.shareflow.domain.model.TransferDirection
import com.example.shareflow.domain.model.TransferRecord
import com.example.shareflow.domain.model.TransferStatus
import com.example.shareflow.ui.common.ReceivedHistoryAppIcon
import com.example.shareflow.ui.common.TransferDisplayPresentation
import com.example.shareflow.ui.common.rememberAppIconBitmap

/**
 * Share Flow 2.0 Device Card (`SFDeviceCard`) built on [SFGlassCard] with crisp outlined iconography
 * and live connection status badge.
 */
@Composable
fun SFDeviceCard(
    device: PeerDevice,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false
) {
    val spacing = ShareFlowDesign.spacing
    val semantic = ShareFlowDesign.semanticColors
    val selectedStateText = stringResource(
        if (selected) R.string.ds_state_selected else R.string.ds_state_not_selected
    )

    val deviceIcon = when (device.deviceType) {
        DeviceType.PHONE -> Icons.Outlined.Smartphone
        DeviceType.TABLET -> Icons.Outlined.TabletAndroid
        DeviceType.DESKTOP -> Icons.Outlined.Computer
        DeviceType.UNKNOWN -> Icons.Outlined.DevicesOther
    }
    val connectionLabel = when (device.connectionType) {
        ConnectionType.WIFI_DIRECT -> stringResource(R.string.ds_connection_wifi_direct)
        ConnectionType.LOCAL_LAN_NSD -> stringResource(R.string.ds_connection_lan)
        ConnectionType.HOTSPOT -> stringResource(R.string.ds_connection_hotspot)
    }

    SFGlassCard(
        onClick = onClick,
        selected = selected,
        elevated = selected,
        contentPadding = PaddingValues(spacing.cardPadding),
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                stateDescription = selectedStateText
            }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Surface(
                shape = ShareFlowDesign.shapes.avatar,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = deviceIcon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(spacing.iconMedium)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    Text(
                        text = device.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Start,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (device.isTrusted) {
                        StatusPill(
                            label = stringResource(R.string.ds_device_trusted),
                            containerColor = semantic.verifiedContainer,
                            contentColor = semantic.verifiedBadge
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Wifi,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = connectionLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Text(
                        text = stringResource(R.string.discovery_device_id_format, device.shortDeviceId),
                        style = ShareFlowMonoStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val peerStatusLabel = when (device.connectionStatus) {
                    PeerConnectionStatus.AVAILABLE -> stringResource(R.string.peer_status_available)
                    PeerConnectionStatus.CONNECTING -> stringResource(R.string.peer_status_connecting)
                    PeerConnectionStatus.AWAITING_APPROVAL -> stringResource(R.string.peer_status_awaiting_approval)
                    PeerConnectionStatus.CONNECTED -> stringResource(R.string.peer_status_connected)
                    PeerConnectionStatus.REJECTED -> stringResource(R.string.peer_status_rejected)
                    PeerConnectionStatus.UNAVAILABLE -> stringResource(R.string.peer_status_unavailable)
                }
                val (peerPillContainer, peerPillContent) = when (device.connectionStatus) {
                    PeerConnectionStatus.CONNECTED ->
                        semantic.successContainer to semantic.success
                    PeerConnectionStatus.REJECTED ->
                        MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                    PeerConnectionStatus.CONNECTING,
                    PeerConnectionStatus.AWAITING_APPROVAL ->
                        MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                    else ->
                        MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
                }
                StatusPill(
                    label = peerStatusLabel,
                    containerColor = peerPillContainer,
                    contentColor = peerPillContent
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Compact Recent Transfer card for the Home Dashboard.
 * Displays strictly the file thumbnail/icon, file name, and file size.
 */
@Composable
fun SFRecentTransferCompactCard(
    record: TransferRecord,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val spacing = ShareFlowDesign.spacing
    val locale = ShareFlowDesign.locale
    val isSent = record.direction == TransferDirection.SENT
    val isApp = record.isApplicationPackage
    val isImage = record.fileType == TransferFileType.IMAGE ||
        record.mimeType.startsWith("image/", ignoreCase = true)
    val isVideo = record.fileType == TransferFileType.VIDEO ||
        record.mimeType.startsWith("video/", ignoreCase = true)
    val displayName = if (isApp) {
        record.appName?.takeIf { it.isNotBlank() }
            ?: TransferDisplayPresentation.cleanAppDisplayName(record.fileName)
    } else {
        record.fileName
    }
    val thumbShape = RoundedCornerShape(12.dp)

    SFGlassCard(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = spacing.cardPadding, vertical = 12.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            when {
                isApp && !isSent -> {
                    ReceivedHistoryAppIcon(
                        apkPathOrUri = record.localUri,
                        appDisplayName = displayName,
                        recordKey = record.id,
                        iconSize = 48.dp,
                        packageName = record.packageName,
                        iconCachePath = record.iconCachePath,
                        modifier = Modifier.testTag("home_recent_transfer_icon_${record.id}")
                    )
                }
                isApp && isSent -> {
                    SentHistoryAppIcon(
                        packageName = record.packageName,
                        apkPathOrUri = record.localUri,
                        iconCachePath = record.iconCachePath,
                        appDisplayName = displayName,
                        modifier = Modifier.testTag("home_recent_transfer_icon_${record.id}")
                    )
                }
                (isImage || isVideo) && !record.localUri.isNullOrBlank() -> {
                    val uri = record.localUri.orEmpty()
                    val thumbRequest = rememberThumbnailImageRequest(
                        uriString = uri,
                        targetSizePx = 144,
                        isVideo = isVideo,
                        lastModifiedEpochMillis = record.completedAtEpochMillis ?: record.startedAtEpochMillis
                    )
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(thumbShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = thumbRequest,
                            contentDescription = displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                else -> {
                    val fallbackIcon = when {
                        isImage -> Icons.Outlined.Image
                        isVideo -> Icons.Outlined.VideoFile
                        record.fileType == TransferFileType.AUDIO ||
                            record.mimeType.startsWith("audio/", ignoreCase = true) -> Icons.Outlined.AudioFile
                        record.fileType == TransferFileType.DOCUMENT ||
                            record.mimeType.contains("pdf", ignoreCase = true) ||
                            record.mimeType.startsWith("text/", ignoreCase = true) -> Icons.Outlined.Description
                        record.fileType == TransferFileType.ARCHIVE ||
                            record.fileName.endsWith(".zip", ignoreCase = true) -> Icons.Outlined.Archive
                        else -> Icons.AutoMirrored.Outlined.InsertDriveFile
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(thumbShape)
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f))
                    ) {
                        Icon(
                            imageVector = fallbackIcon,
                            contentDescription = displayName,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("home_recent_transfer_name_${record.id}")
                )
                Text(
                    text = ShareFlowFormatters.formatBytes(record.fileSizeBytes, locale),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("home_recent_transfer_size_${record.id}")
                )
            }
        }
    }
}

/**
 * Share Flow 2.0 Transfer History Card (`SFTransferCard`) built on [SFGlassCard].
 *
 * Displays unified application packages (single APK or Split APK bundles) as ONE card with
 * authentic app icon, app name, combined size, compact `"Application Package • N Components"`
 * indicator, overall progress/status/verification, and an expandable component details section.
 */
@Composable
fun SFTransferCard(
    record: TransferRecord,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onInstallApp: (() -> Unit)? = null
) {
    val spacing = ShareFlowDesign.spacing
    val semantic = ShareFlowDesign.semanticColors
    val locale = ShareFlowDesign.locale
    val isSent = record.direction == TransferDirection.SENT
    val isApp = record.isApplicationPackage
    val isSplitPackage = record.isSplitAppPackage
    val hasExpandableComponents = record.components.size > 1
    var expanded by rememberSaveable(record.id) { mutableStateOf(false) }

    val statusLabel = when (record.status) {
        TransferStatus.QUEUED -> stringResource(R.string.ds_status_queued)
        TransferStatus.IN_PROGRESS -> stringResource(R.string.ds_status_in_progress)
        TransferStatus.VERIFYING -> stringResource(R.string.ds_status_verifying)
        TransferStatus.COMPLETED_VERIFIED -> stringResource(R.string.ds_status_completed)
        TransferStatus.FAILED -> stringResource(R.string.ds_status_failed)
        TransferStatus.CANCELLED -> stringResource(R.string.ds_status_cancelled)
    }

    val (statusContainer, statusContent) = when (record.status) {
        TransferStatus.COMPLETED_VERIFIED -> semantic.verifiedContainer to semantic.verifiedBadge
        TransferStatus.FAILED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        TransferStatus.CANCELLED -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }

    val displayName = if (isApp) {
        record.appName?.takeIf { it.isNotBlank() }
            ?: TransferDisplayPresentation.cleanAppDisplayName(record.fileName)
    } else {
        record.fileName
    }

    val showIncompleteWarning = isSplitPackage && !record.isCompleteInstallablePackage &&
        (record.status == TransferStatus.FAILED ||
            record.status == TransferStatus.CANCELLED ||
            record.completedComponentCount < record.componentCount)

    SFGlassCard(
        onClick = onClick,
        contentPadding = PaddingValues(spacing.cardPadding),
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = false) {}
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                if (isApp && !isSent) {
                    ReceivedHistoryAppIcon(
                        apkPathOrUri = record.localUri,
                        appDisplayName = displayName,
                        recordKey = record.id,
                        iconSize = 44.dp,
                        packageName = record.packageName,
                        iconCachePath = record.iconCachePath,
                        modifier = Modifier.testTag("history_received_app_icon_${record.id}")
                    )
                } else if (isApp && isSent) {
                    SentHistoryAppIcon(
                        packageName = record.packageName,
                        apkPathOrUri = record.localUri,
                        iconCachePath = record.iconCachePath,
                        appDisplayName = displayName,
                        modifier = Modifier.testTag("history_sent_app_icon_${record.id}")
                    )
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(ShareFlowDesign.shapes.iconContainer)
                            .background(
                                if (isSent) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)
                                }
                            )
                    ) {
                        Icon(
                            imageVector = if (isSent) Icons.Outlined.ArrowUpward else Icons.Outlined.ArrowDownward,
                            contentDescription = stringResource(
                                if (isSent) R.string.history_direction_sent else R.string.history_direction_received
                            ),
                            tint = if (isSent) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Start,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        record.versionName?.takeIf { isApp && it.isNotBlank() }?.let { ver ->
                            Text(
                                text = "v$ver",
                                style = ShareFlowMonoStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = ShareFlowFormatters.formatBytes(record.fileSizeBytes, locale),
                            style = ShareFlowMonoStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                        Text(
                            text = record.peerDeviceName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        record.averageSpeedBytesPerSec?.takeIf { it > 0L }?.let { bps ->
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                            Text(
                                text = ShareFlowFormatters.formatTransferSpeed(bps, locale),
                                style = ShareFlowMonoStyle,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                        }
                    }

                    if (isSplitPackage) {
                        StatusPill(
                            label = stringResource(
                                R.string.transfer_app_package_components_badge,
                                record.componentCount.coerceAtLeast(record.components.size)
                            ),
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.testTag("history_package_badge_${record.id}")
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            label = statusLabel,
                            containerColor = statusContainer,
                            contentColor = statusContent
                        )
                        if (record.isChecksumVerified) {
                            Icon(
                                imageVector = Icons.Outlined.Verified,
                                contentDescription = stringResource(R.string.history_status_verified),
                                tint = semantic.verifiedBadge,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        if (isSplitPackage && record.componentCount > 1) {
                            Text(
                                text = stringResource(
                                    R.string.transfer_app_components_verified_format,
                                    record.completedComponentCount.coerceAtMost(record.componentCount),
                                    record.componentCount
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (record.isCompleteInstallablePackage) {
                                    semantic.verifiedBadge
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (hasExpandableComponents) {
                        IconButton(
                            onClick = { expanded = !expanded },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("history_expand_components_${record.id}")
                        ) {
                            Icon(
                                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = stringResource(
                                    if (expanded) {
                                        R.string.transfer_app_collapse_components_cd
                                    } else {
                                        R.string.transfer_app_expand_components_cd
                                    }
                                ),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (onDelete != null) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = stringResource(R.string.ds_cd_delete_record),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Show overall progress bar for active or partially completed transfers
            if (record.status == TransferStatus.IN_PROGRESS ||
                record.status == TransferStatus.VERIFYING ||
                (record.status == TransferStatus.FAILED && record.bytesTransferred > 0L && record.fileSizeBytes > 0L)
            ) {
                ShareFlowSignatureProgressBar(
                    progress = record.progressFraction,
                    height = 6.dp
                )
            }

            // Incomplete Split APK protection banner
            if (showIncompleteWarning) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("history_incomplete_package_${record.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.transfer_app_incomplete_package_warning),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Expandable Split APK component inspection list (individual APK components appear ONLY here)
            AnimatedVisibility(
                visible = expanded && hasExpandableComponents,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .testTag("history_components_panel_${record.id}"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                    Text(
                        text = stringResource(R.string.transfer_app_components_header, record.components.size),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    record.components.forEach { component ->
                        TransferComponentDetailRow(
                            component = component,
                            locale = locale
                        )
                    }
                    if (!isSent && onInstallApp != null && record.isCompleteInstallablePackage) {
                        FilledTonalButton(
                            onClick = onInstallApp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("history_install_package_${record.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.InstallMobile,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.transfer_app_install_verified_action),
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Clean Transfer History record card displaying strictly:
 * - File thumbnail / app icon / category icon with a directional arrow badge (sent/received)
 * - File name
 * - File size ONLY
 * - Peer device name at the bottom (`To: <device>` / `From: <device>`)
 *
 * Supports multi-selection via long-press and checkbox indicator in selection mode.
 */
@Composable
fun SFHistoryRecordCard(
    record: TransferRecord,
    modifier: Modifier = Modifier,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null
) {
    val spacing = ShareFlowDesign.spacing
    val semantic = ShareFlowDesign.semanticColors
    val locale = ShareFlowDesign.locale
    val isSent = record.direction == TransferDirection.SENT
    val isApp = record.isApplicationPackage
    val isImage = record.fileType == TransferFileType.IMAGE ||
        record.mimeType.startsWith("image/", ignoreCase = true)
    val isVideo = record.fileType == TransferFileType.VIDEO ||
        record.mimeType.startsWith("video/", ignoreCase = true)
    val displayName = if (isApp) {
        record.appName?.takeIf { it.isNotBlank() }
            ?: TransferDisplayPresentation.cleanAppDisplayName(record.fileName)
    } else {
        record.fileName
    }
    val thumbShape = RoundedCornerShape(12.dp)
    val directionCd = stringResource(
        if (isSent) R.string.history_direction_sent else R.string.history_direction_received
    )
    val deviceText = stringResource(
        if (isSent) R.string.history_device_to_format else R.string.history_device_from_format,
        record.peerDeviceName
    )
    val selectedStateText = stringResource(
        if (selected) R.string.ds_state_selected else R.string.ds_state_not_selected
    )
    val badgeBg = if (isSent) {
        MaterialTheme.colorScheme.primary
    } else {
        semantic.verifiedBadge
    }
    val badgeFg = if (isSent) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        Color.White
    }

    SFGlassCard(
        onClick = onClick,
        onLongClick = onLongClick,
        selected = selected,
        elevated = selected,
        contentPadding = PaddingValues(horizontal = spacing.cardPadding, vertical = 12.dp),
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                if (selectionMode) {
                    stateDescription = selectedStateText
                }
            }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                if (selectionMode) {
                    Checkbox(
                        checked = selected,
                        onCheckedChange = if (onClick != null) ({ _ -> onClick() }) else null,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("history_checkbox_${record.id}")
                    )
                }

                // File icon / thumbnail with single directional arrow badge overlaid at BottomEnd
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("history_file_icon_${record.id}")
                ) {
                    when {
                        isApp && !isSent -> {
                            ReceivedHistoryAppIcon(
                                apkPathOrUri = record.localUri,
                                appDisplayName = displayName,
                                recordKey = record.id,
                                iconSize = 40.dp,
                                packageName = record.packageName,
                                iconCachePath = record.iconCachePath,
                                modifier = Modifier.testTag("history_received_app_icon_${record.id}")
                            )
                        }
                        isApp && isSent -> {
                            SentHistoryAppIcon(
                                packageName = record.packageName,
                                apkPathOrUri = record.localUri,
                                iconCachePath = record.iconCachePath,
                                appDisplayName = displayName,
                                modifier = Modifier.testTag("history_sent_app_icon_${record.id}")
                            )
                        }
                        (isImage || isVideo) && !record.localUri.isNullOrBlank() -> {
                            val uri = record.localUri.orEmpty()
                            val thumbRequest = rememberThumbnailImageRequest(
                                uriString = uri,
                                targetSizePx = 144,
                                isVideo = isVideo,
                                lastModifiedEpochMillis = record.completedAtEpochMillis ?: record.startedAtEpochMillis
                            )
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(thumbShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = thumbRequest,
                                    contentDescription = displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        else -> {
                            val fallbackIcon = when {
                                isImage -> Icons.Outlined.Image
                                isVideo -> Icons.Outlined.VideoFile
                                record.fileType == TransferFileType.AUDIO ||
                                    record.mimeType.startsWith("audio/", ignoreCase = true) -> Icons.Outlined.AudioFile
                                record.fileType == TransferFileType.DOCUMENT ||
                                    record.mimeType.contains("pdf", ignoreCase = true) ||
                                    record.mimeType.startsWith("text/", ignoreCase = true) -> Icons.Outlined.Description
                                record.fileType == TransferFileType.ARCHIVE ||
                                    record.fileName.endsWith(".zip", ignoreCase = true) -> Icons.Outlined.Archive
                                else -> Icons.AutoMirrored.Outlined.InsertDriveFile
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(thumbShape)
                                    .background(
                                        if (isSent) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
                                        } else {
                                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f)
                                        }
                                    )
                            ) {
                                Icon(
                                    imageVector = fallbackIcon,
                                    contentDescription = displayName,
                                    tint = if (isSent) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    },
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    // SentHistoryAppIcon already includes its own BottomEnd arrow badge
                    if (!(isApp && isSent)) {
                        Surface(
                            shape = CircleShape,
                            color = badgeBg,
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier
                                .size(20.dp)
                                .align(Alignment.BottomEnd)
                                .testTag("history_direction_badge_${record.id}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isSent) Icons.Filled.ArrowUpward else Icons.Outlined.ArrowDownward,
                                    contentDescription = directionCd,
                                    tint = badgeFg,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Start,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("history_record_name_${record.id}")
                    )
                    Text(
                        text = ShareFlowFormatters.formatBytes(record.fileSizeBytes, locale),
                        style = ShareFlowMonoStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("history_record_size_${record.id}")
                    )
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            )

            Text(
                text = deviceText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("history_record_peer_${record.id}")
            )
        }
    }
}

@Composable
private fun SentHistoryAppIcon(
    packageName: String?,
    apkPathOrUri: String?,
    iconCachePath: String?,
    appDisplayName: String,
    modifier: Modifier = Modifier
) {
    val appIcon = rememberAppIconBitmap(
        packageName = packageName,
        apkPathOrUri = apkPathOrUri,
        iconCachePath = iconCachePath
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(48.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.80f),
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (appIcon != null) {
                    Image(
                        bitmap = appIcon,
                        contentDescription = appDisplayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(MaterialTheme.shapes.small)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Android,
                        contentDescription = appDisplayName,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier
                .size(18.dp)
                .align(Alignment.BottomEnd)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.ArrowUpward,
                    contentDescription = stringResource(R.string.history_direction_sent),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(11.dp)
                )
            }
        }
    }
}

@Composable
private fun TransferComponentDetailRow(
    component: TransferComponentRecord,
    locale: java.util.Locale
) {
    val semantic = ShareFlowDesign.semanticColors
    Surface(
        shape = ShareFlowDesign.shapes.chip,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_component_row_${component.componentId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = component.fileName,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(
                            if (component.isBaseApk) {
                                R.string.transfer_app_component_base_badge
                            } else {
                                R.string.transfer_app_component_split_badge
                            }
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Text(
                        text = ShareFlowFormatters.formatBytes(component.fileSizeBytes, locale),
                        style = ShareFlowMonoStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (component.isChecksumVerified && component.status == TransferStatus.COMPLETED_VERIFIED) {
                Icon(
                    imageVector = Icons.Outlined.Verified,
                    contentDescription = stringResource(R.string.history_status_verified),
                    tint = semantic.verifiedBadge,
                    modifier = Modifier.size(16.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = stringResource(R.string.ds_status_failed),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * Share Flow 2.0 Settings Row (`SFSettingsItem`) — Samsung One UI clean grouped row
 * with optional outlined icon badge, title, subtitle, trailing content or chevron, and divider.
 */
@Composable
fun SFSettingsItem(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    iconContainerColor: Color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
    iconTint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    showDivider: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val spacing = ShareFlowDesign.spacing

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = spacing.minTouchTarget)
                .then(
                    if (onClick != null) {
                        Modifier
                            .clip(ShareFlowDesign.shapes.chip)
                            .clickable(onClick = onClick)
                    } else {
                        Modifier
                    }
                )
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            if (leadingIcon != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(ShareFlowDesign.shapes.iconContainer)
                        .background(iconContainerColor)
                ) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (trailingContent != null) {
                trailingContent()
            } else if (onClick != null) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            )
        }
    }
}
