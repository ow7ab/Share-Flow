package com.example.shareflow.ui.tools

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.shareflow.core.designsystem.theme.ShareFlowDesign
import com.example.shareflow.core.designsystem.theme.ShareFlowMarpleColors
import com.example.shareflow.navigation.ShareFlowRoutes

@Immutable
internal enum class ToolCategory(
    @param:StringRes val titleRes: Int,
    val chipTestTag: String
) {
    TRANSFER_AND_PAIRING(
        titleRes = R.string.tools_category_transfer,
        chipTestTag = "tools_filter_transfer"
    ),
    FILES_AND_MEDIA(
        titleRes = R.string.tools_category_files_media,
        chipTestTag = "tools_filter_files_media"
    ),
    SECURITY_AND_STORAGE(
        titleRes = R.string.tools_category_security_storage,
        chipTestTag = "tools_filter_security_storage"
    )
}

@Immutable
internal enum class ToolAccentTone {
    RUBY,
    CORAL,
    PEACH,
    CREAM
}

@Immutable
internal data class ShareFlowToolItem(
    val id: String,
    val category: ToolCategory,
    @param:StringRes val titleRes: Int,
    @param:StringRes val descriptionRes: Int,
    val icon: ImageVector,
    val accentTone: ToolAccentTone,
    val route: String,
    val testTag: String,
    val searchKeywords: String
)

internal object ShareFlowToolsCatalog {
    const val ACTION_OPEN_PDF_PICKER: String = "__action_open_pdf_picker__"

    val items: List<ShareFlowToolItem> = listOf(
        // Transfer & Pairing (6 items — exact 2x3 rows)
        ShareFlowToolItem(
            id = "send_files",
            category = ToolCategory.TRANSFER_AND_PAIRING,
            titleRes = R.string.module_send_title,
            descriptionRes = R.string.tools_card_short_send,
            icon = Icons.AutoMirrored.Filled.Send,
            accentTone = ToolAccentTone.RUBY,
            route = ShareFlowRoutes.SEND,
            testTag = "tools_card_send_files",
            searchKeywords = "send share upload transfer إرسال مشاركة ملفات"
        ),
        ShareFlowToolItem(
            id = "receive_files",
            category = ToolCategory.TRANSFER_AND_PAIRING,
            titleRes = R.string.module_receive_title,
            descriptionRes = R.string.tools_card_short_receive,
            icon = Icons.Filled.CloudDownload,
            accentTone = ToolAccentTone.CORAL,
            route = ShareFlowRoutes.RECEIVE,
            testTag = "tools_card_receive_files",
            searchKeywords = "receive download incoming استلام استقبال ملفات"
        ),
        ShareFlowToolItem(
            id = "qr_scanner",
            category = ToolCategory.TRANSFER_AND_PAIRING,
            titleRes = R.string.module_qr_scanner_title,
            descriptionRes = R.string.tools_card_short_qr_scanner,
            icon = Icons.Filled.QrCodeScanner,
            accentTone = ToolAccentTone.RUBY,
            route = ShareFlowRoutes.QR_SCANNER,
            testTag = "tools_card_qr_scanner",
            searchKeywords = "qr scanner camera scan code مسح باركود كاميرا اقتران"
        ),
        ShareFlowToolItem(
            id = "qr_generator",
            category = ToolCategory.TRANSFER_AND_PAIRING,
            titleRes = R.string.tools_card_title_qr_generator,
            descriptionRes = R.string.tools_card_short_qr_generator,
            icon = Icons.Filled.QrCode2,
            accentTone = ToolAccentTone.PEACH,
            route = ShareFlowRoutes.QR_PAIRING,
            testTag = "tools_card_qr_pairing",
            searchKeywords = "qr generator pairing pin code انشاء مولد باركود اقتران"
        ),
        ShareFlowToolItem(
            id = "file_transfer",
            category = ToolCategory.TRANSFER_AND_PAIRING,
            titleRes = R.string.tools_card_title_file_transfer,
            descriptionRes = R.string.tools_card_short_file_transfer,
            icon = Icons.Filled.SyncAlt,
            accentTone = ToolAccentTone.CORAL,
            route = ShareFlowRoutes.TRANSFER_PROGRESS,
            testTag = "tools_card_file_transfer",
            searchKeywords = "transfer progress speed active queue نقل مباشر سرعة"
        ),
        ShareFlowToolItem(
            id = "connection_tools",
            category = ToolCategory.TRANSFER_AND_PAIRING,
            titleRes = R.string.tools_card_title_connection,
            descriptionRes = R.string.tools_card_short_connection,
            icon = Icons.Filled.NetworkCheck,
            accentTone = ToolAccentTone.CREAM,
            route = ShareFlowRoutes.CONNECTION_DIAGNOSTICS,
            testTag = "tools_card_connection_diagnostics",
            searchKeywords = "connection wifi diagnostics network hotspot اتصال تشخيص شبكة واي فاي"
        ),

        // Files & Media (6 items — exact 2x3 rows)
        ShareFlowToolItem(
            id = "file_manager",
            category = ToolCategory.FILES_AND_MEDIA,
            titleRes = R.string.module_file_manager_title,
            descriptionRes = R.string.tools_card_short_file_manager,
            icon = Icons.Filled.Folder,
            accentTone = ToolAccentTone.CORAL,
            route = ShareFlowRoutes.FILES_HUB,
            testTag = "tools_card_file_manager",
            searchKeywords = "file manager browse folders documents مدير ملفات مجلدات مستندات"
        ),
        ShareFlowToolItem(
            id = "app_sharing",
            category = ToolCategory.FILES_AND_MEDIA,
            titleRes = R.string.module_app_sharing_title,
            descriptionRes = R.string.tools_card_short_app_sharing,
            icon = Icons.Filled.InstallMobile,
            accentTone = ToolAccentTone.RUBY,
            route = ShareFlowRoutes.APPLICATION_SHARING,
            testTag = "tools_card_app_sharing",
            searchKeywords = "app sharing apk install backup مشاركة تطبيقات برامج"
        ),
        ShareFlowToolItem(
            id = "image_tools",
            category = ToolCategory.FILES_AND_MEDIA,
            titleRes = R.string.tools_card_title_image_tools,
            descriptionRes = R.string.tools_card_short_image_tools,
            icon = Icons.Filled.PhotoLibrary,
            accentTone = ToolAccentTone.PEACH,
            route = ShareFlowRoutes.IMAGE_GALLERY,
            testTag = "tools_card_image_tools",
            searchKeywords = "image photo gallery viewer zoom صور معرض"
        ),
        ShareFlowToolItem(
            id = "video_tools",
            category = ToolCategory.FILES_AND_MEDIA,
            titleRes = R.string.tools_card_title_video_tools,
            descriptionRes = R.string.tools_card_short_video_tools,
            icon = Icons.Filled.PlayCircle,
            accentTone = ToolAccentTone.RUBY,
            route = ShareFlowRoutes.VIDEO_PLAYER,
            testTag = "tools_card_video_tools",
            searchKeywords = "video player media playback فيديو مشغل مقاطع"
        ),
        ShareFlowToolItem(
            id = "recent_files",
            category = ToolCategory.FILES_AND_MEDIA,
            titleRes = R.string.module_recent_files_title,
            descriptionRes = R.string.tools_card_short_recent_files,
            icon = Icons.Outlined.AccessTime,
            accentTone = ToolAccentTone.CORAL,
            route = ShareFlowRoutes.RECENT_FILES,
            testTag = "tools_card_recent_files",
            searchKeywords = "recent latest new files حديثة اخيرة ملفات"
        ),
        ShareFlowToolItem(
            id = "pdf_reader",
            category = ToolCategory.FILES_AND_MEDIA,
            titleRes = R.string.pdf_reader_title,
            descriptionRes = R.string.tools_card_short_pdf_reader,
            icon = Icons.Filled.Description,
            accentTone = ToolAccentTone.RUBY,
            route = ACTION_OPEN_PDF_PICKER,
            testTag = "tools_card_pdf_reader",
            searchKeywords = "pdf reader viewer document book قارئ بي دي اف مستندات ملفات كتاب قراءة"
        ),
        ShareFlowToolItem(
            id = "music_player",
            category = ToolCategory.FILES_AND_MEDIA,
            titleRes = R.string.module_music_player_title,
            descriptionRes = R.string.tools_card_short_music_player,
            icon = Icons.Filled.LibraryMusic,
            accentTone = ToolAccentTone.PEACH,
            route = ShareFlowRoutes.MUSIC_PLAYER,
            testTag = "tools_card_music_player",
            searchKeywords = "music audio sound player موسيقى صوتيات مشغل"
        ),
        ShareFlowToolItem(
            id = "compression",
            category = ToolCategory.FILES_AND_MEDIA,
            titleRes = R.string.module_file_compression_title,
            descriptionRes = R.string.tools_card_short_compression,
            icon = Icons.Filled.Archive,
            accentTone = ToolAccentTone.CREAM,
            route = ShareFlowRoutes.COMPRESSION,
            testTag = "tools_card_compression",
            searchKeywords = "compression zip archive extract ضغط فك ارشيف"
        ),

        // Security, Storage & History (4 items — exact 2x2 rows)
        ShareFlowToolItem(
            id = "private_vault",
            category = ToolCategory.SECURITY_AND_STORAGE,
            titleRes = R.string.module_private_vault_title,
            descriptionRes = R.string.tools_card_short_vault,
            icon = Icons.Outlined.Lock,
            accentTone = ToolAccentTone.RUBY,
            route = ShareFlowRoutes.PRIVATE_VAULT,
            testTag = "tools_card_private_vault",
            searchKeywords = "private vault lock encrypt security خزنة خاصة امان تشفير قفل"
        ),
        ShareFlowToolItem(
            id = "storage_analyzer",
            category = ToolCategory.SECURITY_AND_STORAGE,
            titleRes = R.string.tools_card_title_storage_info,
            descriptionRes = R.string.tools_card_short_storage,
            icon = Icons.Filled.Storage,
            accentTone = ToolAccentTone.CORAL,
            route = ShareFlowRoutes.STORAGE_ANALYZER,
            testTag = "tools_card_storage_analyzer",
            searchKeywords = "storage analyzer space disk info تخزين مساحة ذاكرة تحليل"
        ),
        ShareFlowToolItem(
            id = "phone_migration",
            category = ToolCategory.SECURITY_AND_STORAGE,
            titleRes = R.string.module_phone_migration_title,
            descriptionRes = R.string.tools_card_short_migration,
            icon = Icons.Filled.SwapHoriz,
            accentTone = ToolAccentTone.PEACH,
            route = ShareFlowRoutes.PHONE_MIGRATION,
            testTag = "tools_card_phone_migration",
            searchKeywords = "phone migration clone move data نقل هاتف بيانات"
        ),
        ShareFlowToolItem(
            id = "transfer_history",
            category = ToolCategory.SECURITY_AND_STORAGE,
            titleRes = R.string.module_transfer_history_title,
            descriptionRes = R.string.tools_card_short_history,
            icon = Icons.Filled.History,
            accentTone = ToolAccentTone.RUBY,
            route = ShareFlowRoutes.TRANSFER_HISTORY,
            testTag = "tools_card_transfer_history",
            searchKeywords = "history logs sent received سجل النقل تاريخ"
        )
    )
}

@Composable
internal fun ToolsHeaderSection(
    visibleCount: Int,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    selectedCategory: ToolCategory?,
    onSelectCategory: (ToolCategory?) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = ShareFlowDesign.spacing
    val isDark = ShareFlowDesign.glass.isDark
    val focusManager = LocalFocusManager.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.sm)
    ) {
        // Compact title + live count pill + subtitle
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.tools_title),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.testTag("tools_header_title")
                )
                Surface(
                    shape = CircleShape,
                    color = if (isDark) {
                        ShareFlowMarpleColors.DarkPrimaryContainer
                    } else {
                        ShareFlowMarpleColors.Cream.copy(alpha = 0.55f)
                    },
                    border = BorderStroke(
                        width = 0.8.dp,
                        color = if (isDark) {
                            ShareFlowMarpleColors.DarkBorder
                        } else {
                            ShareFlowMarpleColors.Peach.copy(alpha = 0.45f)
                        }
                    ),
                    modifier = Modifier.testTag("tools_count_badge")
                ) {
                    Text(
                        text = stringResource(R.string.tools_count_badge_format, visibleCount),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (isDark) {
                            ShareFlowMarpleColors.DarkOnPrimaryContainer
                        } else {
                            ShareFlowMarpleColors.Ruby
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
            Text(
                text = stringResource(R.string.tools_hub_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Sleek iOS / One UI pill search bar
        ToolsSearchBar(
            query = searchQuery,
            onQueryChange = onSearchQueryChange,
            onSearchSubmit = { focusManager.clearFocus() }
        )

        // Category quick-filter pills
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("tools_category_filter_row")
        ) {
            item(key = "filter_all") {
                ToolFilterChip(
                    label = stringResource(R.string.tools_filter_all),
                    selected = selectedCategory == null,
                    onClick = { onSelectCategory(null) },
                    testTag = "tools_filter_all"
                )
            }
            items(
                items = ToolCategory.entries,
                key = { it.name }
            ) { category ->
                ToolFilterChip(
                    label = stringResource(category.titleRes),
                    selected = selectedCategory == category,
                    onClick = {
                        onSelectCategory(if (selectedCategory == category) null else category)
                    },
                    testTag = category.chipTestTag
                )
            }
        }
    }
}

@Composable
private fun ToolsSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = ShareFlowDesign.glass.isDark
    val surfaceColor = if (isDark) {
        ShareFlowMarpleColors.DarkSurface
    } else {
        ShareFlowMarpleColors.LightSurface
    }
    val borderColor = if (isDark) {
        ShareFlowMarpleColors.DarkBorder
    } else {
        ShareFlowMarpleColors.LightBorder
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = surfaceColor,
        shadowElevation = if (isDark) 0.dp else 1.5.dp,
        border = BorderStroke(0.9.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .testTag("tools_search_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = if (query.isNotBlank()) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.tools_search_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tools_search_input")
                )
            }
            AnimatedVisibility(
                visible = query.isNotEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("tools_search_clear_icon")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.tools_search_clear_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val isDark = ShareFlowDesign.glass.isDark
    val containerColor = when {
        selected && isDark -> ShareFlowMarpleColors.DarkPrimary
        selected -> ShareFlowMarpleColors.Ruby
        isDark -> ShareFlowMarpleColors.DarkSurface
        else -> ShareFlowMarpleColors.LightSurface
    }
    val contentColor = when {
        selected && isDark -> ShareFlowMarpleColors.DarkOnPrimary
        selected -> Color.White
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = when {
        selected -> containerColor
        isDark -> ShareFlowMarpleColors.DarkBorder
        else -> ShareFlowMarpleColors.LightBorder
    }

    Surface(
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(0.85.dp, borderColor),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .semantics { this.selected = selected }
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = if (selected) Color.White else MaterialTheme.colorScheme.primary),
                role = Role.Tab,
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
        )
    }
}

@Composable
internal fun ToolsCategoryHeader(
    title: String,
    count: Int,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp, start = 2.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 3.5.dp, height = 16.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.1).sp
            ),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Text(
            text = "$count",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun ToolGridCard(
    item: ShareFlowToolItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = ShareFlowDesign.glass
    val isDark = glass.isDark
    val motion = ShareFlowDesign.motion
    val reducedMotion = ShareFlowDesign.reducedMotion
    val allowPressScale = !reducedMotion && ShareFlowDesign.performanceProfile.allowPressScaleMicroAnimations
    val cardShape = ShareFlowDesign.shapes.card

    val (iconBg, iconTint) = remember(item.accentTone, isDark) {
        resolveToolAccentColors(item.accentTone, isDark)
    }

    val interactionSource = remember { MutableInteractionSource() }
    val scaleModifier = if (allowPressScale) {
        val isPressed by interactionSource.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (isPressed) 0.965f else 1f,
            animationSpec = motion.buttonSpring(),
            label = "tool_card_press_${item.id}"
        )
        Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    } else {
        Modifier
    }

    val cardBg = if (isDark) ShareFlowMarpleColors.DarkSurface else ShareFlowMarpleColors.LightSurface
    val cardBorder = if (isDark) ShareFlowMarpleColors.DarkBorder else ShareFlowMarpleColors.LightBorder
    val title = stringResource(item.titleRes)
    val description = stringResource(item.descriptionRes)

    Surface(
        shape = cardShape,
        color = cardBg,
        border = BorderStroke(0.85.dp, cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 142.dp)
            .then(scaleModifier)
            .then(
                if (!isDark) {
                    Modifier.shadow(
                        elevation = 2.dp,
                        shape = cardShape,
                        clip = false,
                        ambientColor = glass.ambientShadow,
                        spotColor = glass.ambientShadow
                    )
                } else {
                    Modifier
                }
            )
            .minimumInteractiveComponentSize()
            .clip(cardShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = iconTint.copy(alpha = 0.25f)),
                role = Role.Button,
                onClick = onClick
            )
            .semantics(mergeDescendants = true) {}
            .testTag(item.testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(iconBg)
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .size(18.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 19.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall.copy(
                        lineHeight = 16.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun ToolsSearchEmptyState(
    onClearSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = ShareFlowDesign.glass.isDark
    Surface(
        shape = ShareFlowDesign.shapes.card,
        color = if (isDark) ShareFlowMarpleColors.DarkSurface else ShareFlowMarpleColors.LightSurface,
        border = BorderStroke(
            width = 0.85.dp,
            color = if (isDark) ShareFlowMarpleColors.DarkBorder else ShareFlowMarpleColors.LightBorder
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .testTag("tools_search_empty_state")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(
                        if (isDark) {
                            ShareFlowMarpleColors.DarkPrimaryContainer
                        } else {
                            ShareFlowMarpleColors.LightRubyContainer
                        }
                    )
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = stringResource(R.string.tools_search_empty_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.tools_search_empty_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            FilledTonalButton(
                onClick = onClearSearch,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (isDark) {
                        ShareFlowMarpleColors.DarkPrimaryContainer
                    } else {
                        ShareFlowMarpleColors.LightRubyContainer
                    },
                    contentColor = if (isDark) {
                        ShareFlowMarpleColors.DarkOnPrimaryContainer
                    } else {
                        ShareFlowMarpleColors.Ruby
                    }
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("tools_search_clear_button")
            ) {
                Text(
                    text = stringResource(R.string.tools_search_clear_action),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

private fun resolveToolAccentColors(
    tone: ToolAccentTone,
    isDark: Boolean
): Pair<Color, Color> = when (tone) {
    ToolAccentTone.RUBY -> if (isDark) {
        ShareFlowMarpleColors.DarkPrimaryContainer to ShareFlowMarpleColors.DarkPrimary
    } else {
        ShareFlowMarpleColors.LightRubyContainer to ShareFlowMarpleColors.Ruby
    }
    ToolAccentTone.CORAL -> if (isDark) {
        ShareFlowMarpleColors.DarkSecondaryContainer to ShareFlowMarpleColors.DarkSecondary
    } else {
        ShareFlowMarpleColors.LightCoralContainer to ShareFlowMarpleColors.Coral
    }
    ToolAccentTone.PEACH -> if (isDark) {
        ShareFlowMarpleColors.DarkTertiaryContainer to ShareFlowMarpleColors.DarkTertiary
    } else {
        ShareFlowMarpleColors.LightPeachContainer to Color(0xFFD96F24)
    }
    ToolAccentTone.CREAM -> if (isDark) {
        ShareFlowMarpleColors.DarkTertiaryContainer.copy(alpha = 0.85f) to ShareFlowMarpleColors.DarkAccent
    } else {
        ShareFlowMarpleColors.Cream.copy(alpha = 0.65f) to ShareFlowMarpleColors.Ruby
    }
}
