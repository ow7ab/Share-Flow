package com.example.shareflow.ui.viewer

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.R
import com.example.shareflow.core.common.ShareFlowFormatters
import com.example.shareflow.core.designsystem.theme.ShareFlowDesign
import com.example.shareflow.domain.model.LocalFileEntry
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Real metadata extracted from an APK archive via Android [PackageManager.getPackageArchiveInfo].
 * Never fabricates antivirus claims, package identifiers, icons, or permission lists.
 */
@Immutable
data class ApkPreviewMetadata(
    val appLabel: String,
    val packageName: String? = null,
    val versionName: String? = null,
    val versionCode: Long? = null,
    val appIcon: ImageBitmap? = null,
    val isValidArchive: Boolean = false,
    val hasSigningCertificate: Boolean = false,
    val isSplitApk: Boolean = false,
    val permissionGroupLabelResIds: List<Int> = emptyList(),
    val declaredPermissionCount: Int = 0,
    val isLoading: Boolean = true
)

@Composable
internal fun rememberApkPreviewMetadata(
    context: Context,
    file: LocalFileEntry
): ApkPreviewMetadata {
    val fallbackLabel = remember(file.displayName) {
        file.displayName
            .removeSuffix(".apk")
            .removeSuffix(".APK")
            .ifBlank { file.displayName }
    }
    var metadata by remember(file.uriString, file.lastModifiedEpochMillis, file.sizeBytes) {
        mutableStateOf(
            ApkPreviewMetadata(
                appLabel = fallbackLabel,
                isSplitApk = isLikelySplitApkName(file.displayName),
                isLoading = true
            )
        )
    }

    LaunchedEffect(file.uriString, file.lastModifiedEpochMillis, file.sizeBytes) {
        metadata = try {
            withContext(Dispatchers.IO) {
                inspectApkForViewer(context.applicationContext, file, fallbackLabel)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            ApkPreviewMetadata(
                appLabel = fallbackLabel,
                isValidArchive = false,
                hasSigningCertificate = false,
                isSplitApk = isLikelySplitApkName(file.displayName),
                isLoading = false
            )
        }
    }

    return metadata
}

@Suppress("DEPRECATION")
private fun inspectApkForViewer(
    appContext: Context,
    file: LocalFileEntry,
    fallbackLabel: String
): ApkPreviewMetadata {
    val uri = runCatching { Uri.parse(file.uriString) }.getOrNull()
        ?: return ApkPreviewMetadata(appLabel = fallbackLabel, isLoading = false)

    var tempCopy: File? = null
    return try {
        val localApkFile: File? = when {
            uri.scheme.equals("file", ignoreCase = true) -> uri.path?.let { File(it) }
            else -> {
                if (file.sizeBytes in 1L..MAX_INSPECTABLE_CONTENT_URI_BYTES) {
                    val staged = File(
                        appContext.cacheDir,
                        "apk_preview_${System.nanoTime()}.apk"
                    )
                    val copied = runCatching {
                        appContext.contentResolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(staged).use { output ->
                                input.copyTo(output, bufferSize = 32 * 1024)
                            }
                        } != null
                    }.getOrDefault(false)
                    if (copied && staged.exists() && staged.length() > 0L) {
                        tempCopy = staged
                        staged
                    } else {
                        runCatching { staged.delete() }
                        null
                    }
                } else {
                    null
                }
            }
        }

        if (localApkFile == null || !localApkFile.exists() || !localApkFile.isFile || localApkFile.length() <= 0L) {
            return ApkPreviewMetadata(
                appLabel = fallbackLabel,
                isValidArchive = false,
                hasSigningCertificate = false,
                isSplitApk = isLikelySplitApkName(file.displayName),
                isLoading = false
            )
        }

        val hasManifestEntry = runCatching {
            ZipFile(localApkFile).use { zip ->
                zip.getEntry("AndroidManifest.xml") != null
            }
        }.getOrDefault(false)

        if (!hasManifestEntry) {
            return ApkPreviewMetadata(
                appLabel = fallbackLabel,
                isValidArchive = false,
                hasSigningCertificate = false,
                isSplitApk = isLikelySplitApkName(file.displayName),
                isLoading = false
            )
        }

        val pm = appContext.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_PERMISSIONS.toLong() or PackageManager.GET_SIGNING_CERTIFICATES.toLong()
        } else {
            (PackageManager.GET_PERMISSIONS or PackageManager.GET_SIGNATURES).toLong()
        }

        val pkgInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(localApkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags))
            } else {
                pm.getPackageArchiveInfo(localApkFile.absolutePath, flags.toInt())
            }
        }.getOrNull()

        val splitByName = isLikelySplitApkName(file.displayName)
        if (pkgInfo == null) {
            return ApkPreviewMetadata(
                appLabel = fallbackLabel,
                isValidArchive = true,
                hasSigningCertificate = false,
                isSplitApk = splitByName,
                isLoading = false
            )
        }

        val appInfo = pkgInfo.applicationInfo
        if (appInfo != null) {
            appInfo.sourceDir = localApkFile.absolutePath
            appInfo.publicSourceDir = localApkFile.absolutePath
        }

        val label = appInfo?.let { info ->
            runCatching { pm.getApplicationLabel(info).toString().trim() }.getOrNull()
        }?.takeIf { it.isNotBlank() } ?: fallbackLabel

        val packageName = pkgInfo.packageName.takeIf { it.isNotBlank() }
        val versionName = pkgInfo.versionName?.takeIf { it.isNotBlank() }
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.longVersionCode
        } else {
            pkgInfo.versionCode.toLong()
        }

        val hasSignature = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = pkgInfo.signingInfo
            if (signingInfo == null) {
                false
            } else if (signingInfo.hasMultipleSigners()) {
                !signingInfo.apkContentsSigners.isNullOrEmpty()
            } else {
                !signingInfo.signingCertificateHistory.isNullOrEmpty()
            }
        } else {
            !pkgInfo.signatures.isNullOrEmpty()
        }

        val isSplit = splitByName || !pkgInfo.splitNames.isNullOrEmpty()

        val iconBitmap: ImageBitmap? = if (appInfo != null) {
            runCatching {
                val drawable = appInfo.loadIcon(pm)
                val rendered = drawable.toBitmap(
                    width = 192,
                    height = 192,
                    config = Bitmap.Config.ARGB_8888
                )
                rendered.asImageBitmap()
            }.getOrNull()
        } else {
            null
        }

        val requestedPerms = pkgInfo.requestedPermissions.orEmpty()
        val mappedGroups = mapPermissionGroups(requestedPerms)

        ApkPreviewMetadata(
            appLabel = label,
            packageName = packageName,
            versionName = versionName,
            versionCode = versionCode,
            appIcon = iconBitmap,
            isValidArchive = true,
            hasSigningCertificate = hasSignature,
            isSplitApk = isSplit,
            permissionGroupLabelResIds = mappedGroups,
            declaredPermissionCount = requestedPerms.size,
            isLoading = false
        )
    } finally {
        tempCopy?.let { runCatching { it.delete() } }
    }
}

private fun isLikelySplitApkName(fileName: String): Boolean {
    val lower = fileName.lowercase(Locale.ROOT)
    return lower.startsWith("split_config.") ||
        lower.startsWith("config.") && lower.endsWith(".apk")
}

private fun mapPermissionGroups(permissions: Array<out String?>): List<Int> {
    if (permissions.isEmpty()) return emptyList()
    val result = LinkedHashSet<Int>()
    for (perm in permissions) {
        if (perm.isNullOrBlank()) continue
        val p = perm.uppercase(Locale.ROOT)
        val resId = when {
            p.contains("READ_EXTERNAL_STORAGE") || p.contains("WRITE_EXTERNAL_STORAGE") ||
                p.contains("MANAGE_EXTERNAL_STORAGE") -> R.string.viewer_apk_perm_storage
            p.contains("CLEAR_APP_CACHE") || p.contains("GET_PACKAGE_SIZE") -> R.string.viewer_apk_perm_cache
            p.contains("REQUEST_INSTALL_PACKAGES") || p.contains("REQUEST_DELETE_PACKAGES") ||
                p.contains("QUERY_ALL_PACKAGES") || p.contains("PACKAGE_USAGE_STATS") ||
                p.contains("KILL_BACKGROUND_PROCESSES") -> R.string.viewer_apk_perm_app_mgmt
            p.contains("READ_MEDIA_") -> R.string.viewer_apk_perm_media
            p.contains("CAMERA") -> R.string.viewer_apk_perm_camera
            p.contains("LOCATION") -> R.string.viewer_apk_perm_location
            p.contains("CONTACTS") -> R.string.viewer_apk_perm_contacts
            p.contains("RECORD_AUDIO") || p.contains("MICROPHONE") -> R.string.viewer_apk_perm_microphone
            p.contains("PHONE") || p.contains("CALL_") -> R.string.viewer_apk_perm_phone
            p.contains("POST_NOTIFICATIONS") -> R.string.viewer_apk_perm_notifications
            p.contains("INTERNET") || p.contains("NETWORK_STATE") || p.contains("WIFI_STATE") ->
                R.string.viewer_apk_perm_network
            p.contains("BLUETOOTH") -> R.string.viewer_apk_perm_bluetooth
            p.contains("SMS") || p.contains("MMS") -> R.string.viewer_apk_perm_sms
            p.contains("CALENDAR") -> R.string.viewer_apk_perm_calendar
            p.contains("BODY_SENSORS") || p.contains("ACTIVITY_RECOGNITION") ->
                R.string.viewer_apk_perm_sensors
            else -> null
        }
        if (resId != null) {
            result.add(resId)
        }
    }
    return result.toList()
}

/**
 * Elevated Material Design 3 App Details hero card matching the warm pastel-pink & berry-rose
 * ShareFlow aesthetic with genuine package inspection, signature badge, and structured metadata grid.
 */
@Composable
internal fun ApkDetailsPreviewCard(
    file: LocalFileEntry,
    metadata: ApkPreviewMetadata,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val semantic = ShareFlowDesign.semanticColors
    val locale = ShareFlowDesign.locale
    val isDark = semantic.isDark

    val formattedSize = remember(file.sizeBytes, locale) {
        ShareFlowFormatters.formatBytes(file.sizeBytes, locale)
    }
    val formattedModified = remember(file.lastModifiedEpochMillis, locale) {
        if (file.lastModifiedEpochMillis > 0L) {
            ShareFlowFormatters.formatTimestamp(file.lastModifiedEpochMillis, locale)
        } else {
            null
        }
    }

    val cardShape = RoundedCornerShape(30.dp)
    val cardColor = if (isDark) {
        colorScheme.surfaceContainerLow
    } else {
        colorScheme.surfaceContainerLowest.copy(alpha = 0.96f)
    }
    val cardBorderColor = if (isDark) {
        colorScheme.outlineVariant.copy(alpha = 0.5f)
    } else {
        colorScheme.primaryContainer.copy(alpha = 0.72f)
    }

    val tileColor = if (isDark) {
        colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
    } else {
        colorScheme.surfaceContainerLow.copy(alpha = 0.9f)
    }
    val tileBorderColor = if (isDark) {
        colorScheme.outlineVariant.copy(alpha = 0.35f)
    } else {
        colorScheme.outlineVariant.copy(alpha = 0.42f)
    }

    Surface(
        modifier = modifier
            .shadow(
                elevation = if (isDark) 6.dp else 14.dp,
                shape = cardShape,
                ambientColor = colorScheme.primary.copy(alpha = 0.14f),
                spotColor = colorScheme.primary.copy(alpha = 0.16f)
            )
            .testTag("viewer_file_card"),
        shape = cardShape,
        color = cardColor,
        border = BorderStroke(1.dp, cardBorderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // App Icon Badge with soft pink glow halo
            ApkHeroIconBadge(
                appIcon = metadata.appIcon,
                appLabel = metadata.appLabel,
                isDark = isDark
            )

            Spacer(modifier = Modifier.height(18.dp))

            // App Title
            Text(
                text = metadata.appLabel,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp
                ),
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("viewer_apk_app_title")
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Subtitle: .apk • size (• version)
            val subtitleText = buildString {
                append(".apk • ")
                append(formattedSize)
                if (!metadata.versionName.isNullOrBlank()) {
                    append(" • v")
                    append(metadata.versionName)
                }
            }
            Text(
                text = subtitleText,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium
                ),
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Real Integrity / Signature Banner
            ApkSecurityStatusBanner(
                metadata = metadata,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Row 1: File Type + Size
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ApkMetadataTile(
                    title = stringResource(
                        if (metadata.isSplitApk) {
                            R.string.viewer_apk_field_split_type
                        } else {
                            R.string.viewer_apk_field_file_type
                        }
                    ),
                    value = file.mimeType.ifBlank { "application/vnd.android.package-archive" },
                    backgroundColor = tileColor,
                    borderColor = tileBorderColor,
                    valueMaxLines = 2,
                    modifier = Modifier
                        .weight(1.62f)
                        .fillMaxHeight()
                )
                ApkMetadataTile(
                    title = stringResource(R.string.viewer_apk_field_size),
                    value = formattedSize,
                    backgroundColor = tileColor,
                    borderColor = tileBorderColor,
                    valueMaxLines = 2,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Row 2: Modified + Package Name
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ApkMetadataTile(
                    title = stringResource(R.string.viewer_apk_field_modified),
                    value = formattedModified ?: stringResource(R.string.viewer_apk_package_unavailable),
                    backgroundColor = tileColor,
                    borderColor = tileBorderColor,
                    valueMaxLines = 2,
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight()
                )
                ApkMetadataTile(
                    title = stringResource(R.string.viewer_apk_field_package),
                    value = metadata.packageName ?: stringResource(R.string.viewer_apk_package_unavailable),
                    backgroundColor = tileColor,
                    borderColor = tileBorderColor,
                    valueMaxLines = 2,
                    modifier = Modifier
                        .weight(1.15f)
                        .fillMaxHeight()
                        .testTag("viewer_apk_package_tile")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Row 3: Permissions / App Info
            val permissionsSummary = when {
                metadata.isLoading -> stringResource(R.string.viewer_apk_inspecting_title)
                !metadata.isValidArchive || metadata.packageName == null ->
                    stringResource(R.string.viewer_apk_permissions_unavailable)
                metadata.permissionGroupLabelResIds.isEmpty() ->
                    stringResource(R.string.viewer_apk_permissions_none)
                else -> {
                    val displayed = metadata.permissionGroupLabelResIds.take(4).map { resId ->
                        stringResource(resId)
                    }
                    val remaining = metadata.permissionGroupLabelResIds.size - displayed.size
                    if (remaining > 0) {
                        displayed.joinToString(", ") + " " +
                            stringResource(R.string.viewer_apk_permissions_more_format, remaining)
                    } else {
                        displayed.joinToString(", ")
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = tileColor,
                border = BorderStroke(0.75.dp, tileBorderColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("viewer_apk_permissions_tile")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = stringResource(R.string.viewer_apk_field_permissions),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.List,
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = permissionsSummary,
                            style = MaterialTheme.typography.bodySmall.copy(
                                lineHeight = 18.sp
                            ),
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ApkHeroIconBadge(
    appIcon: ImageBitmap?,
    appLabel: String,
    isDark: Boolean
) {
    val colorScheme = MaterialTheme.colorScheme
    val outerShape = RoundedCornerShape(26.dp)
    val glowBrush = remember(colorScheme.primaryContainer, colorScheme.secondaryContainer, isDark) {
        if (isDark) {
            Brush.linearGradient(
                colors = listOf(
                    colorScheme.primaryContainer.copy(alpha = 0.85f),
                    colorScheme.secondaryContainer.copy(alpha = 0.65f)
                )
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    colorScheme.primaryContainer.copy(alpha = 0.45f),
                    colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    colorScheme.primaryContainer.copy(alpha = 0.72f)
                )
            )
        }
    }
    val mascotGradient = remember(colorScheme.primary, colorScheme.secondary) {
        Brush.linearGradient(
            colors = listOf(
                colorScheme.primary,
                colorScheme.secondary
            )
        )
    }

    Box(
        modifier = Modifier
            .size(96.dp)
            .shadow(
                elevation = if (isDark) 8.dp else 14.dp,
                shape = outerShape,
                ambientColor = colorScheme.primary.copy(alpha = 0.28f),
                spotColor = colorScheme.primary.copy(alpha = 0.30f)
            )
            .clip(outerShape)
            .background(glowBrush),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = outerShape,
            color = Color.Transparent,
            border = BorderStroke(
                width = 1.5.dp,
                color = if (isDark) {
                    colorScheme.primary.copy(alpha = 0.28f)
                } else {
                    Color.White.copy(alpha = 0.85f)
                }
            ),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                if (appIcon != null) {
                    Image(
                        bitmap = appIcon,
                        contentDescription = appLabel,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(18.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(mascotGradient),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Android,
                            contentDescription = appLabel,
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ApkSecurityStatusBanner(
    metadata: ApkPreviewMetadata,
    modifier: Modifier = Modifier
) {
    val semantic = ShareFlowDesign.semanticColors
    val colorScheme = MaterialTheme.colorScheme
    val isDark = semantic.isDark

    val statusState = when {
        metadata.isLoading -> ApkSecurityVisualState.INSPECTING
        metadata.isValidArchive && metadata.hasSigningCertificate -> ApkSecurityVisualState.VERIFIED
        metadata.isValidArchive -> ApkSecurityVisualState.UNSIGNED
        else -> ApkSecurityVisualState.UNVERIFIED
    }

    AnimatedContent(
        targetState = statusState,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "apk_security_banner_transition",
        modifier = modifier.testTag("viewer_apk_security_banner")
    ) { state ->
        val (containerColor, borderColor, accentColor, icon, titleRes, subtitleRes) = when (state) {
            ApkSecurityVisualState.VERIFIED -> SecurityBannerStyle(
                container = semantic.verifiedContainer.copy(alpha = if (isDark) 0.55f else 0.85f),
                border = semantic.verifiedBadge.copy(alpha = if (isDark) 0.38f else 0.28f),
                accent = semantic.verifiedBadge,
                icon = Icons.Filled.VerifiedUser,
                titleRes = R.string.viewer_apk_verified_title,
                subtitleRes = R.string.viewer_apk_verified_subtitle
            )
            ApkSecurityVisualState.UNSIGNED -> SecurityBannerStyle(
                container = colorScheme.tertiaryContainer.copy(alpha = if (isDark) 0.45f else 0.72f),
                border = colorScheme.tertiary.copy(alpha = 0.28f),
                accent = colorScheme.onTertiaryContainer,
                icon = Icons.Filled.Warning,
                titleRes = R.string.viewer_apk_unsigned_title,
                subtitleRes = R.string.viewer_apk_unsigned_subtitle
            )
            ApkSecurityVisualState.UNVERIFIED -> SecurityBannerStyle(
                container = colorScheme.errorContainer.copy(alpha = if (isDark) 0.48f else 0.78f),
                border = colorScheme.error.copy(alpha = 0.28f),
                accent = colorScheme.error,
                icon = Icons.Filled.ErrorOutline,
                titleRes = R.string.viewer_apk_unverified_title,
                subtitleRes = R.string.viewer_apk_unverified_subtitle
            )
            ApkSecurityVisualState.INSPECTING -> SecurityBannerStyle(
                container = colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
                border = colorScheme.outlineVariant.copy(alpha = 0.45f),
                accent = colorScheme.onSurfaceVariant,
                icon = null,
                titleRes = R.string.viewer_apk_inspecting_title,
                subtitleRes = R.string.viewer_apk_inspecting_subtitle
            )
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(24.dp)
                    )
                } else {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(titleRes),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(subtitleRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private enum class ApkSecurityVisualState {
    INSPECTING,
    VERIFIED,
    UNSIGNED,
    UNVERIFIED
}

private data class SecurityBannerStyle(
    val container: Color,
    val border: Color,
    val accent: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector?,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int
)

@Composable
private fun ApkMetadataTile(
    title: String,
    value: String,
    backgroundColor: Color,
    borderColor: Color,
    valueMaxLines: Int = 2,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = backgroundColor,
        border = BorderStroke(0.75.dp, borderColor),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall.copy(
                    lineHeight = 17.sp
                ),
                color = colorScheme.onSurfaceVariant,
                maxLines = valueMaxLines,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private const val MAX_INSPECTABLE_CONTENT_URI_BYTES = 300L * 1024L * 1024L
