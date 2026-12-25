package com.example.shareflow.ui.history

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.shareflow.core.common.ShareFlowFormatters
import com.example.shareflow.core.common.rememberThumbnailImageRequest
import com.example.shareflow.core.designsystem.components.LocalShareFlowStatusBarTopInset
import com.example.shareflow.core.designsystem.components.SFBottomSheet
import com.example.shareflow.core.designsystem.theme.ShareFlowDesign
import com.example.shareflow.core.designsystem.theme.ShareFlowMarpleColors
import com.example.shareflow.core.designsystem.theme.ShareFlowMonoStyle
import com.example.shareflow.domain.model.ConnectionState
import com.example.shareflow.domain.model.TransferDirection
import com.example.shareflow.domain.model.TransferFileType
import com.example.shareflow.domain.model.TransferRecord
import com.example.shareflow.domain.model.TransferState
import com.example.shareflow.domain.model.TransferStatus
import com.example.shareflow.ui.common.ReceivedHistoryAppIcon
import com.example.shareflow.ui.common.TransferDisplayPresentation
import com.example.shareflow.ui.common.rememberAppIconBitmap

/**
 * Compact Minimal Modern + iOS-style top bar for Transfer History.
 * Keeps header height restrained while organizing Back, Export CSV, Clear, and Settings icons cleanly.
 */
@Composable
fun HistoryCompactTopBar(
    title: String,
    hasAnyItems: Boolean,
    isSelectionMode: Boolean,
    canExportCsv: Boolean,
    onNavigateBack: (() -> Unit)?,
    onExportCsv: (() -> Unit)?,
    onClearHistory: () -> Unit,
    onNavigateToSettings: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val parentInset = LocalShareFlowStatusBarTopInset.current
    Surface(
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
        contentColor = MaterialTheme.colorScheme.onBackground,
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (parentInset > 0.dp) Modifier.padding(top = parentInset)
                        else Modifier.statusBarsPadding()
                    )
                    .heightIn(min = 52.dp)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onNavigateBack != null) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .widthIn(min = 48.dp)
                            .testTag("top_bar_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(12.dp))
                }

                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                        .semantics { heading() }
                        .testTag("history_header_title")
                )

                if (!isSelectionMode) {
                    if (hasAnyItems && canExportCsv && onExportCsv != null) {
                        IconButton(
                            onClick = onExportCsv,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .widthIn(min = 48.dp)
                                .testTag("history_export_csv_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = stringResource(R.string.history_export_csv_action),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                    if (hasAnyItems) {
                        IconButton(
                            onClick = onClearHistory,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .widthIn(min = 48.dp)
                                .testTag("history_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = stringResource(R.string.history_clear_action),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                    if (onNavigateToSettings != null) {
                        IconButton(
                            onClick = onNavigateToSettings,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .widthIn(min = 48.dp)
                                .testTag("history_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = stringResource(R.string.history_settings_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )
        }
    }
}

/**
 * Live active transfer card — displayed ONLY while a transfer is actively running, paused, waiting,
 * verifying, or recoverable. Shows real progress %, speed, ETA, transferred/total bytes, peer
 * connection state, and Cancel/Pause/Resume/Retry actions.
 */
@Composable
fun HistoryActiveTransferCard(
    item: ActiveTransferUiItem,
    connectionState: ConnectionState,
    onCancel: (() -> Unit)?,
    onPause: (() -> Unit)?,
    onResume: (() -> Unit)?,
    onRetry: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val locale = ShareFlowDesign.locale
    val semantic = ShareFlowDesign.semanticColors
    val isSent = item.direction == TransferDirection.SENT
    val animatedProgress by animateFloatAsState(
        targetValue = item.progressFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 220),
        label = "active_history_progress"
    )
    val isPaused = item.state == TransferState.PAUSED
    val isFailed = item.state == TransferState.FAILED
    val isVerifying = item.state == TransferState.VERIFYING
    val isRunning = item.state == TransferState.TRANSFERRING

    val statusText = when (item.state) {
        TransferState.PENDING, TransferState.WAITING_APPROVAL -> stringResource(R.string.history_status_queued)
        TransferState.CONNECTING -> stringResource(R.string.history_status_connecting)
        TransferState.TRANSFERRING -> stringResource(R.string.history_status_active)
        TransferState.PAUSED -> stringResource(R.string.history_status_paused)
        TransferState.VERIFYING -> stringResource(R.string.history_status_verifying)
        TransferState.FAILED -> stringResource(R.string.history_status_failed)
        TransferState.CANCELLED -> stringResource(R.string.history_status_cancelled)
        TransferState.COMPLETED -> stringResource(R.string.history_status_completed)
    }

    val connText = when (connectionState) {
        is ConnectionState.Connected -> if (connectionState.isEncrypted) {
            stringResource(R.string.history_conn_connected_encrypted)
        } else {
            stringResource(R.string.history_conn_connected)
        }
        is ConnectionState.Connecting -> stringResource(R.string.history_conn_connecting)
        is ConnectionState.AwaitingApproval -> stringResource(R.string.history_conn_awaiting_approval)
        else -> stringResource(R.string.history_conn_disconnected)
    }
    val isConnected = connectionState is ConnectionState.Connected

    val statusColor = when {
        isFailed -> MaterialTheme.colorScheme.error
        isPaused -> semantic.warningAccent
        isVerifying -> semantic.success
        else -> MaterialTheme.colorScheme.primary
    }
    val borderColor = if (isFailed) {
        MaterialTheme.colorScheme.error.copy(alpha = 0.42f)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.34f)
    }
    val cardBg = MaterialTheme.colorScheme.surfaceContainerLow

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = if (ShareFlowDesign.glass.isDark) 0.dp else 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("history_active_card_${item.sessionId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HistoryFileThumbnail(
                    recordId = item.itemId,
                    displayName = item.displayName,
                    fileName = item.fileName,
                    mimeType = item.mimeType,
                    fileType = item.fileType,
                    isApp = item.isApplicationPackage,
                    isSent = isSent,
                    localUri = item.localUri,
                    packageName = item.packageName,
                    iconCachePath = item.iconCachePath,
                    lastModifiedEpochMillis = item.updatedAtEpochMillis,
                    sizeDp = 42
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("history_active_name_${item.sessionId}")
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = statusColor,
                            maxLines = 1
                        )
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(
                                if (isSent) R.string.history_device_to_format else R.string.history_device_from_format,
                                item.peerDeviceName
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }

                // Live percentage shown ONLY while active
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = statusColor.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = ShareFlowFormatters.formatPercentage(animatedProgress, locale),
                        style = ShareFlowMonoStyle.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = MaterialTheme.typography.labelMedium.fontSize
                        ),
                        color = statusColor,
                        modifier = Modifier
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("history_active_percent_${item.sessionId}")
                    )
                }
            }

            // Active progress bar with ShareFlow brand gradient
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress.coerceAtLeast(if (isRunning || isVerifying) 0.03f else 0f))
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(
                            if (isFailed) {
                                Brush.horizontalGradient(
                                    listOf(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.error)
                                )
                            } else {
                                Brush.horizontalGradient(
                                    listOf(ShareFlowMarpleColors.Ruby, ShareFlowMarpleColors.Coral, ShareFlowMarpleColors.Peach)
                                )
                            }
                        )
                )
            }

            // Bytes transferred / total + real speed + real ETA + file count
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${ShareFlowFormatters.formatBytes(item.bytesTransferred, locale)} / ${ShareFlowFormatters.formatBytes(item.totalBytes, locale)}",
                    style = ShareFlowMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("history_active_bytes_${item.sessionId}")
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (item.speedBytesPerSec > 0L && isRunning) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.testTag("history_active_speed_${item.sessionId}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Speed,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = ShareFlowFormatters.formatTransferSpeed(item.speedBytesPerSec, locale),
                                style = ShareFlowMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                        }
                    }
                    if (item.estimatedRemainingSeconds != null && isRunning) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.testTag("history_active_eta_${item.sessionId}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AccessTime,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = ShareFlowFormatters.formatRemainingTime(item.estimatedRemainingSeconds, locale),
                                style = ShareFlowMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (!item.errorMessage.isNullOrBlank()) {
                Text(
                    text = "${stringResource(R.string.history_reason_label)}: ${item.errorMessage}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Connection status pill + file count + action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isConnected) {
                            semantic.successContainer.copy(alpha = 0.72f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        modifier = Modifier.testTag("history_active_connection_${item.sessionId}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = if (isConnected) Icons.Filled.Wifi else Icons.Outlined.WifiOff,
                                contentDescription = null,
                                tint = if (isConnected) semantic.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = connText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isConnected) semantic.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (item.fileCount > 1) {
                        Text(
                            text = stringResource(
                                R.string.history_active_files_progress_format,
                                item.completedFileCount,
                                item.fileCount
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (isRunning && isSent && onPause != null) {
                        IconButton(
                            onClick = onPause,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .widthIn(min = 48.dp)
                                .testTag("history_active_pause_${item.sessionId}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Pause,
                                contentDescription = stringResource(R.string.history_action_pause),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    if (isPaused && isSent && onResume != null) {
                        IconButton(
                            onClick = onResume,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .widthIn(min = 48.dp)
                                .testTag("history_active_resume_${item.sessionId}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayCircle,
                                contentDescription = stringResource(R.string.history_action_resume),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    if ((isFailed || item.isResumable) && !isRunning && onRetry != null) {
                        TextButton(
                            onClick = onRetry,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("history_active_retry_${item.sessionId}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(
                                text = stringResource(R.string.history_retry_failed_action),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                    if (item.state.isActive && onCancel != null) {
                        TextButton(
                            onClick = onCancel,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("history_active_cancel_${item.sessionId}")
                        ) {
                            Text(
                                text = stringResource(R.string.history_action_cancel),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact Minimal Modern + iOS-style persisted transfer history card.
 * - COMPLETED_VERIFIED: NO speed, NO ETA, NO connection details, NO big 100%,
 *   single checkmark badge + sleek thin completed bar + tight card height.
 * - FAILED: distinct error border/tint, status pill, optional failure reason, Retry button.
 * - CANCELLED: distinct muted/warning border/tint, status pill, optional reason, Retry button.
 * - Tap opens full details sheet; overflow menu offers quick actions per record.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryCompactRecordCard(
    record: TransferRecord,
    failureReason: String?,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onOpenDetails: () -> Unit,
    onPreview: (() -> Unit)?,
    onSendAgainOrRetry: (() -> Unit)?,
    onShare: (() -> Unit)?,
    onInstallApk: (() -> Unit)?,
    onEnterSelection: () -> Unit,
    onRequestDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = ShareFlowDesign.semanticColors
    val locale = ShareFlowDesign.locale
    var menuExpanded by remember { mutableStateOf(false) }

    val isSent = record.direction == TransferDirection.SENT
    val isApp = record.isApplicationPackage
    val isCompleted = record.status == TransferStatus.COMPLETED_VERIFIED
    val isFailed = record.status == TransferStatus.FAILED
    val isCancelled = record.status == TransferStatus.CANCELLED
    val isPersistedActive = record.status == TransferStatus.QUEUED ||
        record.status == TransferStatus.IN_PROGRESS ||
        record.status == TransferStatus.VERIFYING
    val canRecover = (isFailed || isCancelled) && !record.localUri.isNullOrBlank() && onSendAgainOrRetry != null

    val displayName = if (isApp) {
        record.appName?.takeIf { it.isNotBlank() }
            ?: TransferDisplayPresentation.cleanAppDisplayName(record.fileName)
    } else {
        record.fileName
    }
    val fileCount = record.componentCount.coerceAtLeast(record.components.size.coerceAtLeast(1))
    val fileCountLabel = if (fileCount == 1) {
        stringResource(R.string.history_file_count_single)
    } else {
        stringResource(R.string.history_file_count_format, fileCount)
    }
    val timestampEpoch = record.completedAtEpochMillis ?: record.startedAtEpochMillis
    val formattedTime = ShareFlowFormatters.formatTimestamp(timestampEpoch, locale)
    val deviceText = stringResource(
        if (isSent) R.string.history_device_to_format else R.string.history_device_from_format,
        record.peerDeviceName
    )
    val selectedStateText = stringResource(
        if (selected) R.string.ds_state_selected else R.string.ds_state_not_selected
    )
    val directionLabel = stringResource(
        if (isSent) R.string.history_direction_sent else R.string.history_direction_received
    )

    val containerColor = when {
        selected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        isFailed -> MaterialTheme.colorScheme.errorContainer.copy(alpha = if (ShareFlowDesign.glass.isDark) 0.24f else 0.36f)
        isCancelled -> semantic.warningContainer.copy(alpha = if (ShareFlowDesign.glass.isDark) 0.22f else 0.38f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val borderColor = when {
        selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
        isFailed -> MaterialTheme.colorScheme.error.copy(alpha = 0.38f)
        isCancelled -> semantic.warningAccent.copy(alpha = 0.36f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 1.25.dp else 0.75.dp, borderColor),
        shadowElevation = if (ShareFlowDesign.glass.isDark) 0.dp else 0.5.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .semantics {
                if (selectionMode) {
                    stateDescription = selectedStateText
                }
            }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = if (selectionMode) 4.dp else 10.dp,
                        end = 2.dp,
                        top = 8.dp,
                        bottom = if (isCompleted) 6.dp else 8.dp
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (selectionMode) {
                    Checkbox(
                        checked = selected,
                        onCheckedChange = { _ -> onClick() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("history_checkbox_${record.id}")
                    )
                }

                HistoryFileThumbnail(
                    recordId = record.id,
                    displayName = displayName,
                    fileName = record.fileName,
                    mimeType = record.mimeType,
                    fileType = record.fileType,
                    isApp = isApp,
                    isSent = isSent,
                    localUri = record.localUri,
                    packageName = record.packageName,
                    iconCachePath = record.iconCachePath,
                    lastModifiedEpochMillis = timestampEpoch,
                    sizeDp = 40
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Start,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("history_record_name_${record.id}")
                        )
                    }

                    // Meta line: direction • size • file count
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = directionLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = if (isSent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                            maxLines = 1
                        )
                        Text("•", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = ShareFlowFormatters.formatBytes(record.fileSizeBytes, locale),
                            style = ShareFlowMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.testTag("history_record_size_${record.id}")
                        )
                        Text("•", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = fileCountLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("history_record_count_${record.id}")
                        )
                    }

                    // Peer device + timestamp row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = deviceText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .testTag("history_record_peer_${record.id}")
                        )
                        Text("•", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        Text(
                            text = formattedTime,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("history_record_time_${record.id}")
                        )
                    }

                    if ((isFailed || isCancelled) && !failureReason.isNullOrBlank()) {
                        Text(
                            text = "${stringResource(R.string.history_reason_label)}: $failureReason",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isFailed) MaterialTheme.colorScheme.error else semantic.warningAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .testTag("history_record_reason_${record.id}")
                        )
                    }

                    if (isPersistedActive) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(record.progressFraction.coerceIn(0.04f, 1f))
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                    }
                }

                // Trailing status badge (single checkmark for completed, distinct pills for failed/cancelled)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    when {
                        isCompleted -> {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = stringResource(R.string.history_status_completed),
                                tint = semantic.success,
                                modifier = Modifier
                                    .size(18.dp)
                                    .testTag("history_status_icon_${record.id}")
                            )
                        }
                        isFailed -> {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                                modifier = Modifier.testTag("history_status_badge_${record.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.history_status_failed),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.error,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        isCancelled -> {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = semantic.warningAccent.copy(alpha = 0.14f),
                                modifier = Modifier.testTag("history_status_badge_${record.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Cancel,
                                        contentDescription = null,
                                        tint = semantic.warningAccent,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.history_status_cancelled),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = semantic.warningAccent,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        isPersistedActive -> {
                            Text(
                                text = ShareFlowFormatters.formatPercentage(record.progressFraction, locale),
                                style = ShareFlowMonoStyle.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = MaterialTheme.typography.labelSmall.fontSize
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("history_status_percent_${record.id}")
                            )
                        }
                    }

                    if (!selectionMode) {
                        Box {
                            IconButton(
                                onClick = { menuExpanded = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                                    .widthIn(min = 48.dp)
                                    .testTag("history_record_menu_${record.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = stringResource(R.string.history_menu_cd),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.history_action_details)) },
                                    leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenDetails()
                                    },
                                    modifier = Modifier.testTag("history_menu_details_${record.id}")
                                )
                                if (onPreview != null && isCompleted && !record.localUri.isNullOrBlank()) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.history_action_preview)) },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            menuExpanded = false
                                            onPreview()
                                        }
                                    )
                                }
                                if (onSendAgainOrRetry != null && !record.localUri.isNullOrBlank()) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    if (isFailed || isCancelled) R.string.history_retry_failed_action
                                                    else R.string.history_action_send_again
                                                )
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                if (isFailed || isCancelled) Icons.Filled.Refresh else Icons.AutoMirrored.Filled.Send,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onSendAgainOrRetry()
                                        },
                                        modifier = Modifier.testTag("history_menu_retry_${record.id}")
                                    )
                                }
                                if (onShare != null && isCompleted && !record.localUri.isNullOrBlank()) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.history_share_selected_action)) },
                                        leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            menuExpanded = false
                                            onShare()
                                        }
                                    )
                                }
                                if (onInstallApk != null && record.direction == TransferDirection.RECEIVED && record.isCompleteInstallablePackage) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.history_install_selected_action)) },
                                        leadingIcon = { Icon(Icons.Filled.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            menuExpanded = false
                                            onInstallApk()
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.history_select_action)) },
                                    leadingIcon = { Icon(Icons.Filled.SelectAll, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        menuExpanded = false
                                        onEnterSelection()
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.history_action_delete_record),
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Outlined.Delete,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onRequestDelete()
                                    },
                                    modifier = Modifier.testTag("history_menu_delete_${record.id}")
                                )
                            }
                        }
                    }
                }
            }

            // Inline compact Retry bar ONLY for recoverable Failed / Cancelled items
            if (canRecover && !selectionMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = { onSendAgainOrRetry() },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("history_card_retry_${record.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(
                            text = stringResource(R.string.history_retry_failed_action),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }

            // Sleek slim completed progress bar along bottom edge (NO big 100%, NO speed, NO ETA)
            if (isCompleted) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(semantic.success.copy(alpha = 0.72f))
                        .testTag("history_completed_bar_${record.id}")
                )
            }
        }
    }
}

@Composable
private fun HistoryFileThumbnail(
    recordId: String,
    displayName: String,
    fileName: String,
    mimeType: String,
    fileType: TransferFileType,
    isApp: Boolean,
    isSent: Boolean,
    localUri: String?,
    packageName: String?,
    iconCachePath: String?,
    lastModifiedEpochMillis: Long,
    sizeDp: Int
) {
    val semantic = ShareFlowDesign.semanticColors
    val isImage = fileType == TransferFileType.IMAGE || mimeType.startsWith("image/", ignoreCase = true)
    val isVideo = fileType == TransferFileType.VIDEO || mimeType.startsWith("video/", ignoreCase = true)
    val thumbShape = RoundedCornerShape(11.dp)
    val directionCd = stringResource(
        if (isSent) R.string.history_direction_sent else R.string.history_direction_received
    )
    val badgeBg = if (isSent) MaterialTheme.colorScheme.primary else semantic.receiveAccent
    val badgeFg = Color.White

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size((sizeDp + 6).dp)
            .testTag("history_file_icon_$recordId")
    ) {
        when {
            isApp && !isSent -> {
                ReceivedHistoryAppIcon(
                    apkPathOrUri = localUri,
                    appDisplayName = displayName,
                    recordKey = recordId,
                    iconSize = (sizeDp - 2).dp,
                    packageName = packageName,
                    iconCachePath = iconCachePath,
                    modifier = Modifier.testTag("history_received_app_icon_$recordId")
                )
            }
            isApp && isSent -> {
                val appIcon = rememberAppIconBitmap(
                    packageName = packageName,
                    apkPathOrUri = localUri,
                    iconCachePath = iconCachePath
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(sizeDp.dp)
                        .clip(thumbShape)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.80f))
                        .testTag("history_sent_app_icon_$recordId")
                ) {
                    if (appIcon != null) {
                        Image(
                            bitmap = appIcon,
                            contentDescription = displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Android,
                            contentDescription = displayName,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
            (isImage || isVideo) && !localUri.isNullOrBlank() -> {
                val thumbRequest = rememberThumbnailImageRequest(
                    uriString = localUri,
                    targetSizePx = 128,
                    isVideo = isVideo,
                    lastModifiedEpochMillis = lastModifiedEpochMillis
                )
                Box(
                    modifier = Modifier
                        .size(sizeDp.dp)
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
                    fileType == TransferFileType.AUDIO || mimeType.startsWith("audio/", ignoreCase = true) -> Icons.Outlined.AudioFile
                    fileType == TransferFileType.DOCUMENT || mimeType.contains("pdf", ignoreCase = true) || mimeType.startsWith("text/", ignoreCase = true) -> Icons.Outlined.Description
                    fileType == TransferFileType.ARCHIVE || fileName.endsWith(".zip", ignoreCase = true) || fileName.endsWith(".rar", ignoreCase = true) || fileName.endsWith(".7z", ignoreCase = true) -> Icons.Outlined.Archive
                    else -> Icons.AutoMirrored.Outlined.InsertDriveFile
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(sizeDp.dp)
                        .clip(thumbShape)
                        .background(
                            if (isSent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
                            else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f)
                        )
                ) {
                    Icon(
                        imageVector = fallbackIcon,
                        contentDescription = displayName,
                        tint = if (isSent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Surface(
            shape = CircleShape,
            color = badgeBg,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier
                .size(18.dp)
                .align(Alignment.BottomEnd)
                .testTag("history_direction_badge_$recordId")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isSent) Icons.Filled.ArrowUpward else Icons.Outlined.ArrowDownward,
                    contentDescription = directionCd,
                    tint = badgeFg,
                    modifier = Modifier.size(10.dp)
                )
            }
        }
    }
}

/**
 * Full details bottom sheet displayed when the user taps a Transfer History card or chooses Details.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryRecordDetailsSheet(
    record: TransferRecord,
    failureReason: String?,
    onDismiss: () -> Unit,
    onPreview: (() -> Unit)?,
    onSendAgainOrRetry: (() -> Unit)?,
    onShare: (() -> Unit)?,
    onMoveToVault: (() -> Unit)?,
    onInstallApk: (() -> Unit)?,
    onRequestDelete: () -> Unit
) {
    val locale = ShareFlowDesign.locale
    val semantic = ShareFlowDesign.semanticColors
    val isSent = record.direction == TransferDirection.SENT
    val isCompleted = record.status == TransferStatus.COMPLETED_VERIFIED
    val isFailed = record.status == TransferStatus.FAILED
    val isCancelled = record.status == TransferStatus.CANCELLED
    val fileCount = record.componentCount.coerceAtLeast(record.components.size.coerceAtLeast(1))

    val statusLabel = when (record.status) {
        TransferStatus.COMPLETED_VERIFIED -> stringResource(R.string.history_status_completed)
        TransferStatus.IN_PROGRESS -> stringResource(R.string.history_status_active)
        TransferStatus.QUEUED -> stringResource(R.string.history_status_queued)
        TransferStatus.VERIFYING -> stringResource(R.string.history_status_verifying)
        TransferStatus.FAILED -> stringResource(R.string.history_status_failed)
        TransferStatus.CANCELLED -> stringResource(R.string.history_status_cancelled)
    }
    val statusColor = when {
        isCompleted -> semantic.success
        isFailed -> MaterialTheme.colorScheme.error
        isCancelled -> semantic.warningAccent
        else -> MaterialTheme.colorScheme.primary
    }

    SFBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
                .testTag("history_details_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.history_details_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .widthIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.invite_feedback_close_cd)
                    )
                }
            }

            // Summary header card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HistoryFileThumbnail(
                        recordId = "detail_${record.id}",
                        displayName = record.resolvedDisplayName,
                        fileName = record.fileName,
                        mimeType = record.mimeType,
                        fileType = record.fileType,
                        isApp = record.isApplicationPackage,
                        isSent = isSent,
                        localUri = record.localUri,
                        packageName = record.packageName,
                        iconCachePath = record.iconCachePath,
                        lastModifiedEpochMillis = record.completedAtEpochMillis ?: record.startedAtEpochMillis,
                        sizeDp = 44
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = record.resolvedDisplayName,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = statusColor.copy(alpha = 0.14f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Icon(
                                    imageVector = when {
                                        isCompleted -> Icons.Filled.Verified
                                        isFailed -> Icons.Filled.ErrorOutline
                                        isCancelled -> Icons.Filled.Cancel
                                        else -> Icons.Filled.Info
                                    },
                                    contentDescription = null,
                                    tint = statusColor,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = statusColor
                                )
                            }
                        }
                    }
                }
            }

            if ((isFailed || isCancelled) && !failureReason.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isFailed) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                    else semantic.warningContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${stringResource(R.string.history_reason_label)}: $failureReason",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isFailed) MaterialTheme.colorScheme.onErrorContainer else semantic.warningAccent,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Metadata table
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    DetailMetaRow(
                        label = stringResource(R.string.history_detail_direction),
                        value = stringResource(if (isSent) R.string.history_direction_sent else R.string.history_direction_received)
                    )
                    DetailMetaDivider()
                    DetailMetaRow(
                        label = stringResource(R.string.history_detail_peer),
                        value = record.peerDeviceName
                    )
                    DetailMetaDivider()
                    DetailMetaRow(
                        label = stringResource(R.string.history_detail_size),
                        value = ShareFlowFormatters.formatBytes(record.fileSizeBytes, locale),
                        mono = true
                    )
                    DetailMetaDivider()
                    DetailMetaRow(
                        label = stringResource(R.string.history_detail_files),
                        value = if (fileCount == 1) stringResource(R.string.history_file_count_single)
                        else stringResource(R.string.history_file_count_format, fileCount)
                    )
                    DetailMetaDivider()
                    DetailMetaRow(
                        label = stringResource(R.string.history_detail_time),
                        value = ShareFlowFormatters.formatTimestamp(record.completedAtEpochMillis ?: record.startedAtEpochMillis, locale)
                    )
                    DetailMetaDivider()
                    DetailMetaRow(
                        label = stringResource(R.string.history_detail_session),
                        value = record.sessionId,
                        mono = true
                    )
                    if (!record.packageName.isNullOrBlank()) {
                        DetailMetaDivider()
                        DetailMetaRow(
                            label = stringResource(R.string.history_detail_package),
                            value = record.packageName,
                            mono = true
                        )
                    }
                    if (!record.versionName.isNullOrBlank()) {
                        DetailMetaDivider()
                        DetailMetaRow(
                            label = stringResource(R.string.history_detail_version),
                            value = record.versionName,
                            mono = true
                        )
                    }
                    val avgSpeed = record.averageSpeedBytesPerSec
                    if (avgSpeed != null && avgSpeed > 0L) {
                        DetailMetaDivider()
                        DetailMetaRow(
                            label = stringResource(R.string.history_detail_speed),
                            value = ShareFlowFormatters.formatTransferSpeed(avgSpeed, locale),
                            mono = true
                        )
                    }
                    if (!record.sha256Checksum.isNullOrBlank()) {
                        DetailMetaDivider()
                        DetailMetaRow(
                            label = stringResource(R.string.history_detail_checksum),
                            value = ShareFlowFormatters.formatShortHash(record.sha256Checksum),
                            mono = true
                        )
                    }
                }
            }

            if (record.components.size > 1) {
                Text(
                    text = stringResource(R.string.history_detail_components),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    record.components.forEach { comp ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = comp.fileName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = ShareFlowFormatters.formatBytes(comp.fileSizeBytes, locale),
                                    style = ShareFlowMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Primary action row
            if (isCompleted && onPreview != null && !record.localUri.isNullOrBlank()) {
                Button(
                    onClick = onPreview,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("history_detail_preview_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(stringResource(R.string.history_action_preview))
                }
            }

            if (onInstallApk != null && record.direction == TransferDirection.RECEIVED && record.isCompleteInstallablePackage) {
                OutlinedButton(
                    onClick = onInstallApk,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("history_detail_install_button")
                ) {
                    Icon(Icons.Filled.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(stringResource(R.string.history_install_selected_action))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onSendAgainOrRetry != null && !record.localUri.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = onSendAgainOrRetry,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("history_detail_retry_button")
                    ) {
                        Icon(
                            imageVector = if (isFailed || isCancelled) Icons.Filled.Refresh else Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = stringResource(
                                if (isFailed || isCancelled) R.string.history_retry_failed_action
                                else R.string.history_action_send_again
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (isCompleted && onShare != null && !record.localUri.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = onShare,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("history_detail_share_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(stringResource(R.string.history_share_selected_action), maxLines = 1)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isCompleted && onMoveToVault != null && !record.localUri.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = onMoveToVault,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("history_detail_vault_button")
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(stringResource(R.string.history_vault_selected_action), maxLines = 1)
                    }
                }
                TextButton(
                    onClick = onRequestDelete,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("history_detail_delete_button")
                ) {
                    Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(stringResource(R.string.history_action_delete_record), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun DetailMetaRow(
    label: String,
    value: String,
    mono: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = value,
            style = if (mono) {
                ShareFlowMonoStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize)
            } else {
                MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
            },
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

@Composable
private fun DetailMetaDivider() {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        modifier = Modifier.padding(horizontal = 14.dp)
    )
}
