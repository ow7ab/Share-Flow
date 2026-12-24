package com.example.shareflow.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.shareflow.core.common.ShareFlowBrandLogoImage
import com.example.shareflow.core.common.ShareFlowFormatters
import com.example.shareflow.core.designsystem.components.SFBottomSheet
import com.example.shareflow.core.designsystem.theme.ShareFlowDesign
import com.example.shareflow.core.designsystem.theme.ShareFlowMarpleColors
import com.example.shareflow.data.invite.InvitePackageInfo

/**
 * Identifies which invite sharing option is currently executing.
 */
enum class InviteOption {
    SHAREFLOW,
    QUICK_SHARE,
    BLUETOOTH,
    DOWNLOAD_LINK
}

/**
 * Lightweight, iOS-inspired frosted glass modal bottom sheet allowing users to invite friends
 * to ShareFlow using:
 * 1. Share via ShareFlow (reuses existing transfer engine)
 * 2. Quick Share (secure FileProvider URI + safe Sharesheet fallback)
 * 3. Bluetooth (direct Bluetooth component + safe Sharesheet fallback)
 * 4. Download Link (dynamically resolved latest official GitHub Releases URL)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InviteShareSheet(
    packageInfo: InvitePackageInfo?,
    activeOption: InviteOption?,
    statusMessage: String?,
    isErrorMessage: Boolean,
    onSelectOption: (InviteOption) -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val glass = ShareFlowDesign.glass
    val locale = ShareFlowDesign.locale
    val isBusy = activeOption != null

    val brandIconBorder = remember(glass) {
        if (glass.isDark) {
            BorderStroke(1.dp, glass.borderMiddle)
        } else {
            BorderStroke(1.dp, Brush.verticalGradient(listOf(glass.borderTop, glass.borderBottom)))
        }
    }

    SFBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        modifier = modifier.testTag("invite_share_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header with ShareFlow brand icon, exact title & subtitle, and close button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(glass.cardElevatedBackground)
                        .border(brandIconBorder, RoundedCornerShape(16.dp))
                ) {
                    ShareFlowBrandLogoImage(
                        drawableResId = R.drawable.ic_shareflow_foreground_art,
                        contentDescription = stringResource(R.string.cd_app_logo),
                        targetSize = 38.dp,
                        modifier = Modifier.size(38.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.invite_sheet_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("invite_sheet_title")
                    )
                    Text(
                        text = stringResource(R.string.invite_sheet_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("invite_sheet_subtitle")
                    )
                }

                IconButton(
                    onClick = onDismissRequest,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("invite_sheet_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.invite_feedback_close_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Compact metadata strip (actual installed version, size, split APK & SHA-256 badge)
            if (packageInfo != null) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InviteMetaChip(
                        label = stringResource(R.string.invite_version_badge_format, packageInfo.versionName),
                        tint = ShareFlowMarpleColors.Ruby,
                        backgroundColor = if (glass.isDark) {
                            ShareFlowMarpleColors.Ruby.copy(alpha = 0.22f)
                        } else {
                            ShareFlowMarpleColors.Ruby.copy(alpha = 0.10f)
                        }
                    )
                    if (packageInfo.totalSizeBytes > 0L) {
                        InviteMetaChip(
                            label = ShareFlowFormatters.formatBytes(packageInfo.totalSizeBytes, locale),
                            tint = if (glass.isDark) ShareFlowMarpleColors.Cream else Color(0xFF9A5B22),
                            backgroundColor = if (glass.isDark) {
                                ShareFlowMarpleColors.Peach.copy(alpha = 0.18f)
                            } else {
                                ShareFlowMarpleColors.Cream.copy(alpha = 0.55f)
                            }
                        )
                    }
                    if (packageInfo.isSplitApk) {
                        InviteMetaChip(
                            label = stringResource(
                                R.string.invite_split_apk_badge_format,
                                packageInfo.totalComponentCount
                            ),
                            tint = if (glass.isDark) ShareFlowMarpleColors.Peach else Color(0xFFB5473C),
                            backgroundColor = if (glass.isDark) {
                                ShareFlowMarpleColors.Coral.copy(alpha = 0.20f)
                            } else {
                                ShareFlowMarpleColors.Coral.copy(alpha = 0.12f)
                            }
                        )
                    }
                    InviteMetaChip(
                        label = stringResource(R.string.invite_verified_sha256_badge),
                        icon = Icons.Outlined.VerifiedUser,
                        tint = if (glass.isDark) Color(0xFF6CE0A0) else Color(0xFF147A4B),
                        backgroundColor = if (glass.isDark) {
                            Color(0xFF147A4B).copy(alpha = 0.25f)
                        } else {
                            Color(0xFF147A4B).copy(alpha = 0.10f)
                        }
                    )
                }
            }

            // Inline progress / error / notice banner
            AnimatedVisibility(
                visible = !statusMessage.isNullOrBlank(),
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isErrorMessage) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (glass.isDark) 0.55f else 0.72f)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("invite_sheet_status_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = ShareFlowMarpleColors.Ruby,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = if (isErrorMessage) {
                                    Icons.Outlined.ErrorOutline
                                } else {
                                    Icons.Outlined.VerifiedUser
                                },
                                contentDescription = null,
                                tint = if (isErrorMessage) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    ShareFlowMarpleColors.Ruby
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = statusMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = if (isErrorMessage) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Four ShareFlow-themed rounded glass option tiles
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                InviteOptionRow(
                    title = stringResource(R.string.invite_option_shareflow_title),
                    subtitle = stringResource(R.string.invite_option_shareflow_desc),
                    icon = Icons.AutoMirrored.Outlined.Send,
                    accentStart = ShareFlowMarpleColors.Ruby,
                    accentEnd = ShareFlowMarpleColors.Coral,
                    isLoading = activeOption == InviteOption.SHAREFLOW,
                    enabled = !isBusy,
                    testTag = "invite_option_shareflow",
                    onClick = { onSelectOption(InviteOption.SHAREFLOW) }
                )
                InviteOptionRow(
                    title = stringResource(R.string.invite_option_quick_share_title),
                    subtitle = stringResource(R.string.invite_option_quick_share_desc),
                    icon = Icons.Filled.Radar,
                    accentStart = ShareFlowMarpleColors.Coral,
                    accentEnd = ShareFlowMarpleColors.Peach,
                    isLoading = activeOption == InviteOption.QUICK_SHARE,
                    enabled = !isBusy,
                    testTag = "invite_option_quick_share",
                    onClick = { onSelectOption(InviteOption.QUICK_SHARE) }
                )
                InviteOptionRow(
                    title = stringResource(R.string.invite_option_bluetooth_title),
                    subtitle = stringResource(R.string.invite_option_bluetooth_desc),
                    painter = painterResource(R.drawable.ic_invite_bluetooth),
                    accentStart = ShareFlowMarpleColors.Peach,
                    accentEnd = ShareFlowMarpleColors.Coral,
                    isLoading = activeOption == InviteOption.BLUETOOTH,
                    enabled = !isBusy,
                    testTag = "invite_option_bluetooth",
                    onClick = { onSelectOption(InviteOption.BLUETOOTH) }
                )
                InviteOptionRow(
                    title = stringResource(R.string.invite_option_download_link_title),
                    subtitle = stringResource(R.string.invite_option_download_link_desc),
                    icon = Icons.Filled.Link,
                    accentStart = ShareFlowMarpleColors.Ruby,
                    accentEnd = ShareFlowMarpleColors.Peach,
                    isLoading = activeOption == InviteOption.DOWNLOAD_LINK,
                    enabled = !isBusy,
                    testTag = "invite_option_download_link",
                    onClick = { onSelectOption(InviteOption.DOWNLOAD_LINK) }
                )
            }

            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

@Composable
private fun InviteOptionRow(
    title: String,
    subtitle: String,
    accentStart: Color,
    accentEnd: Color,
    isLoading: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    painter: Painter? = null
) {
    val glass = ShareFlowDesign.glass
    val rowShape = remember { RoundedCornerShape(22.dp) }
    val borderStroke = remember(glass) {
        if (glass.isDark) {
            BorderStroke(1.dp, glass.borderMiddle)
        } else {
            BorderStroke(1.dp, Brush.verticalGradient(listOf(glass.borderTop, glass.borderBottom)))
        }
    }

    val containerAlpha = if (enabled || isLoading) 1f else 0.55f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(rowShape)
            .background(glass.cardElevatedBackground.copy(alpha = glass.cardElevatedBackground.alpha * containerAlpha))
            .border(borderStroke, rowShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(accentStart, accentEnd)
                    )
                )
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    strokeWidth = 2.5.dp,
                    color = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            } else if (painter != null) {
                Icon(
                    painter = painter,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = containerAlpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = containerAlpha),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 0.7f else 0.35f),
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun InviteMetaChip(
    label: String,
    tint: Color,
    backgroundColor: Color,
    icon: ImageVector? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .clip(CircleShape)
            .background(backgroundColor)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(13.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
