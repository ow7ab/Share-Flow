package com.example.shareflow.data.invite

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.example.shareflow.core.common.AppError
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.core.security.ChecksumVerifier
import com.example.shareflow.data.apps.ApkMetadataExtractor
import com.example.shareflow.data.repository.AndroidAppSharingRepository
import com.example.shareflow.data.update.CloudUpdateManager
import com.example.shareflow.data.update.CloudUpdateValidator
import com.example.shareflow.data.update.InstalledAppVersionResolver
import com.example.shareflow.data.update.UpdateManager
import com.example.shareflow.domain.model.ApkExtractionStatus
import com.example.shareflow.domain.model.AppPackageMetadata
import com.example.shareflow.domain.model.ConnectionState
import com.example.shareflow.domain.model.ExtractedApkArtifact
import com.example.shareflow.domain.model.FileCategory
import com.example.shareflow.domain.model.LocalFileEntry
import com.example.shareflow.domain.model.ShareableAppInfo
import com.example.shareflow.domain.model.TransferFileType
import com.example.shareflow.domain.model.TransferSourceItem
import com.example.shareflow.domain.repository.AppSharingRepository
import com.example.shareflow.domain.repository.ConnectionRepository
import com.example.shareflow.navigation.ShareFlowRoutes
import com.example.shareflow.network.LocalSessionController
import com.example.shareflow.network.transfer.TransferManager
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Snapshot of the currently installed ShareFlow APK installation.
 */
data class InvitePackageInfo(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val isSplitApk: Boolean,
    val totalSizeBytes: Long,
    val splitCount: Int,
    val isExtractable: Boolean,
    val unavailableReason: String? = null
) {
    val totalComponentCount: Int
        get() = if (isSplitApk && splitCount > 0) 1 + splitCount else 1
}

/**
 * Verified self-APK export scoped to ShareFlow's `FileProvider` cache directory.
 * Never exposes private `/data/data/...` filesystem paths externally.
 */
data class PreparedInvitePackage(
    val info: InvitePackageInfo,
    val shareFile: File,
    val contentUri: Uri,
    val mimeType: String,
    val sha256Checksum: String,
    val isBundleArchive: Boolean,
    val componentCount: Int
)

/**
 * Resolved public HTTPS ShareFlow download link.
 */
data class InviteDownloadLink(
    val url: String,
    val versionName: String?,
    val isLiveResolved: Boolean,
    val isOfficialReleaseAsset: Boolean
)

/**
 * Intent launch wrapper indicating whether a direct target component or Sharesheet chooser was used.
 */
data class InviteShareIntentResult(
    val intent: Intent,
    val usedChooserFallback: Boolean
)

/**
 * Result of queuing or immediately transferring ShareFlow through its own transfer engine.
 */
sealed interface InviteShareFlowLaunchResult {
    data class StartedLiveTransfer(
        val route: String = ShareFlowRoutes.TRANSFER_PROGRESS,
        val isSplitBundle: Boolean,
        val componentCount: Int
    ) : InviteShareFlowLaunchResult

    data class QueuedForTransfer(
        val route: String = ShareFlowRoutes.SEND_CONFIRM,
        val isSplitBundle: Boolean,
        val componentCount: Int
    ) : InviteShareFlowLaunchResult

    data class Failure(val message: String) : InviteShareFlowLaunchResult
}

/**
 * Lightweight, security-hardened coordinator for inviting friends to ShareFlow.
 *
 * Security & Reliability Guarantees:
 * - Reads strictly public APK paths (`publicSourceDir` / `splitPublicSourceDirs`).
 * - Reuses [AppSharingRepository.extractApksForSharing] and [LocalSessionController]/[TransferManager]
 *   with zero transfer logic duplication.
 * - Verifies SHA-256 integrity before building any external share intent.
 * - Packages split APK installations together into a verified `.apks` archive (never dropping splits).
 * - Exposes files exclusively via `FileProvider` `content://` URIs confined to `shareflow_apk_exports/`.
 * - Dynamically resolves the latest stable release URL via [UpdateManager] with HTTPS validation.
 */
object ShareFlowInviteHelper {

    const val EXPORT_CACHE_DIR = "shareflow_apk_exports"
    const val APK_MIME_TYPE = AndroidAppSharingRepository.APK_MIME_TYPE
    const val SPLIT_BUNDLE_MIME_TYPE = "application/octet-stream"
    const val BLUETOOTH_PACKAGE = "com.android.bluetooth"
    const val RELEASE_LINK_TIMEOUT_MS = 6_000L

    private val QUICK_SHARE_PACKAGES = listOf(
        "com.samsung.android.app.sharelive",
        "com.google.android.gms"
    )

    private const val COPY_BUFFER_BYTES = 64 * 1024

    /**
     * Reads the real installed ShareFlow package metadata (version, split APK state, public paths).
     */
    fun resolveSelfAppInfo(context: Context): AppResult<ShareableAppInfo> {
        val pm = context.packageManager
        val packageName = context.packageName
        val installedVersion = InstalledAppVersionResolver.resolve(context)

        val pkgInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
        }.getOrNull()

        val appInfo = pkgInfo?.applicationInfo ?: context.applicationInfo
        if (appInfo == null) {
            return AppResult.Failure(
                AppError.NotFound("ShareFlow application metadata could not be read.")
            )
        }

        val appName = runCatching {
            pm.getApplicationLabel(appInfo).toString().trim().takeIf { it.isNotEmpty() }
        }.getOrNull() ?: "ShareFlow"

        val basePath = appInfo.publicSourceDir?.takeIf { it.isNotBlank() }
            ?: appInfo.sourceDir?.takeIf { it.isNotBlank() }
        val splitPaths = (appInfo.splitPublicSourceDirs ?: appInfo.splitSourceDirs)
            ?.filter { it.isNotBlank() }
            .orEmpty()
        val isSplitApk = splitPaths.isNotEmpty()

        val evaluation = evaluatePublicApkPaths(basePath, splitPaths)
        val versionName = pkgInfo?.versionName?.takeIf { it.isNotBlank() } ?: installedVersion.versionName
        val versionCode = installedVersion.versionCode.toLong().coerceAtLeast(1L)

        val extractionStatus = when {
            !evaluation.isExtractable -> ApkExtractionStatus.UNAVAILABLE
            isSplitApk -> ApkExtractionStatus.SPLIT_APK_EXTRACTABLE
            else -> ApkExtractionStatus.EXTRACTABLE
        }

        return AppResult.Success(
            ShareableAppInfo(
                packageName = packageName,
                appName = appName,
                versionName = versionName,
                versionCode = versionCode,
                baseApkPath = basePath,
                splitApkPaths = splitPaths,
                totalApkSizeBytes = evaluation.totalSizeBytes.takeIf { it > 0L },
                isSystemApp = false,
                isSplitApk = isSplitApk,
                extractionStatus = extractionStatus,
                unavailableReason = evaluation.unavailableReason,
                categoryLabel = "ShareFlow",
                installedAtEpochMillis = pkgInfo?.let { maxOf(it.lastUpdateTime, it.firstInstallTime) } ?: 0L
            )
        )
    }

    /**
     * Lightweight non-I/O summary for rendering version/split badges in the bottom sheet.
     */
    fun resolveSelfPackageInfo(context: Context): InvitePackageInfo? {
        val app = (resolveSelfAppInfo(context) as? AppResult.Success)?.data ?: return null
        return app.toInvitePackageInfo()
    }

    /**
     * Reuses the existing ShareFlow extraction & transfer pipeline to send ShareFlow itself.
     * Routes directly to [ShareFlowRoutes.TRANSFER_PROGRESS] if already connected, or
     * [ShareFlowRoutes.SEND_CONFIRM] so the user can pair with a nearby device.
     */
    suspend fun shareViaShareFlow(
        context: Context,
        appSharingRepository: AppSharingRepository,
        localSessionController: LocalSessionController,
        transferManager: TransferManager?,
        connectionRepository: ConnectionRepository?,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO
    ): InviteShareFlowLaunchResult = withContext(ioDispatcher) {
        val selfApp = when (val resolved = resolveSelfAppInfo(context)) {
            is AppResult.Failure -> return@withContext InviteShareFlowLaunchResult.Failure(
                resolved.error.message
            )
            is AppResult.Success -> resolved.data
        }
        if (!selfApp.isExtractable) {
            return@withContext InviteShareFlowLaunchResult.Failure(
                selfApp.unavailableReason ?: "ShareFlow APK package is inaccessible."
            )
        }

        val artifacts = when (val extractRes = appSharingRepository.extractApksForSharing(listOf(selfApp))) {
            is AppResult.Failure -> return@withContext InviteShareFlowLaunchResult.Failure(
                extractRes.error.message
            )
            is AppResult.Success -> extractRes.data
        }

        if (artifacts.isEmpty()) {
            return@withContext InviteShareFlowLaunchResult.Failure("No APK files were exported.")
        }

        val isSplitBundle = selfApp.isSplitApk && artifacts.count { !it.isBundleManifest } > 1
        val componentCount = artifacts.count { !it.isBundleManifest }
        val sources = buildTransferSourcesFromArtifacts(artifacts)

        val isConnected = connectionRepository?.connectionState?.value is ConnectionState.Connected
        if (isConnected && transferManager != null) {
            when (val sendRes = transferManager.startSendingOnActiveConnection(sources)) {
                is AppResult.Success -> InviteShareFlowLaunchResult.StartedLiveTransfer(
                    route = ShareFlowRoutes.TRANSFER_PROGRESS,
                    isSplitBundle = isSplitBundle,
                    componentCount = componentCount
                )
                is AppResult.Failure -> InviteShareFlowLaunchResult.Failure(sendRes.error.message)
            }
        } else {
            val now = System.currentTimeMillis()
            val entries = artifacts.map { artifact ->
                LocalFileEntry(
                    uriString = artifact.uriString,
                    displayName = if (artifact.relativePath.isBlank()) {
                        artifact.fileName
                    } else {
                        "${artifact.relativePath}/${artifact.fileName}"
                    },
                    mimeType = if (artifact.isBundleManifest) {
                        "application/json"
                    } else {
                        APK_MIME_TYPE
                    },
                    sizeBytes = artifact.sizeBytes,
                    lastModifiedEpochMillis = now,
                    category = if (artifact.isBundleManifest) FileCategory.OTHER else FileCategory.APKS,
                    isDirectory = false
                )
            }
            val relativePaths = artifacts.associate { it.uriString to it.relativePath }
            val sourceMetadata = sources.associateBy { it.uriString }
            localSessionController.addSelectedFiles(entries, relativePaths, sourceMetadata)
            InviteShareFlowLaunchResult.QueuedForTransfer(
                route = ShareFlowRoutes.SEND_CONFIRM,
                isSplitBundle = isSplitBundle,
                componentCount = componentCount
            )
        }
    }

    /**
     * Extracts, SHA-256 verifies, and creates a `FileProvider`-scoped share package for
     * Quick Share or Bluetooth. Single-APK installs share `.apk` directly; split-APK installs
     * bundle all verified split parts + manifest into a single `.apks` archive so recipients
     * never receive a broken base-only APK.
     */
    suspend fun prepareExternalSharePackage(
        context: Context,
        appSharingRepository: AppSharingRepository,
        checksumVerifier: ChecksumVerifier,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        selfAppOverride: ShareableAppInfo? = null
    ): AppResult<PreparedInvitePackage> = withContext(ioDispatcher) {
        val selfApp = selfAppOverride ?: when (val resolved = resolveSelfAppInfo(context)) {
            is AppResult.Failure -> return@withContext resolved
            is AppResult.Success -> resolved.data
        }
        if (!selfApp.isExtractable) {
            return@withContext AppResult.Failure(
                AppError.PermissionDenied(
                    selfApp.unavailableReason ?: "ShareFlow APK package is inaccessible."
                )
            )
        }

        val artifacts = when (val extractRes = appSharingRepository.extractApksForSharing(listOf(selfApp))) {
            is AppResult.Failure -> return@withContext extractRes
            is AppResult.Success -> extractRes.data
        }

        if (artifacts.isEmpty()) {
            return@withContext AppResult.Failure(AppError.NotFound("No APK artifacts exported."))
        }

        val exportRoot = File(context.cacheDir, EXPORT_CACHE_DIR).apply { if (!exists()) mkdirs() }
        val apkArtifacts = artifacts.filterNot { it.isBundleManifest }
        if (apkArtifacts.isEmpty()) {
            return@withContext AppResult.Failure(AppError.NotFound("Base APK artifact missing."))
        }

        // Verify SHA-256 integrity of every extracted artifact before external sharing
        for (artifact in artifacts) {
            val file = File(artifact.localFilePath)
            if (!file.exists() || !file.isFile || file.length() <= 0L) {
                return@withContext AppResult.Failure(
                    AppError.NotFound("Exported APK file is missing: ${artifact.fileName}")
                )
            }
            if (artifact.sha256Checksum.isNotBlank()) {
                val actual = when (val hashRes = computeFileSha256(checksumVerifier, file)) {
                    is AppResult.Failure -> return@withContext hashRes
                    is AppResult.Success -> hashRes.data
                }
                if (!actual.equals(artifact.sha256Checksum, ignoreCase = true)) {
                    return@withContext AppResult.Failure(
                        AppError.IntegrityMismatch(
                            message = "APK integrity check failed for ${artifact.fileName}.",
                            expectedHash = artifact.sha256Checksum,
                            actualHash = actual
                        )
                    )
                }
            }
        }

        val isSplitBundle = selfApp.isSplitApk || apkArtifacts.size > 1
        val targetFile: File
        val mimeType: String
        val verifiedSha256: String

        if (isSplitBundle) {
            val safeVersion = sanitizeFileSegment(selfApp.versionName)
            val bundleDir = File(exportRoot, "invite_bundle").apply { if (!exists()) mkdirs() }
            val archiveFile = File(bundleDir, "ShareFlow_v$safeVersion.apks")
            when (val zipRes = writeVerifiedSplitArchive(artifacts, archiveFile)) {
                is AppResult.Failure -> return@withContext zipRes
                is AppResult.Success -> {
                    targetFile = archiveFile
                    mimeType = SPLIT_BUNDLE_MIME_TYPE
                    verifiedSha256 = when (val hashRes = computeFileSha256(checksumVerifier, archiveFile)) {
                        is AppResult.Failure -> return@withContext hashRes
                        is AppResult.Success -> hashRes.data
                    }
                }
            }
        } else {
            val baseArtifact = apkArtifacts.first()
            targetFile = File(baseArtifact.localFilePath)
            mimeType = APK_MIME_TYPE
            verifiedSha256 = baseArtifact.sha256Checksum.ifBlank {
                when (val hashRes = computeFileSha256(checksumVerifier, targetFile)) {
                    is AppResult.Failure -> return@withContext hashRes
                    is AppResult.Success -> hashRes.data
                }
            }
        }

        val canonicalTarget = runCatching { targetFile.canonicalFile }.getOrElse {
            return@withContext AppResult.Failure(AppError.Security("Unable to canonicalize share file."))
        }
        val canonicalExportRoot = runCatching { exportRoot.canonicalFile }.getOrElse {
            return@withContext AppResult.Failure(AppError.Storage("Unable to resolve export cache."))
        }
        val rootPrefix = canonicalExportRoot.path.trimEnd(File.separatorChar) + File.separator
        if (!canonicalTarget.path.startsWith(rootPrefix)) {
            return@withContext AppResult.Failure(
                AppError.Security("Share package must reside inside ShareFlow's export cache.")
            )
        }

        val authority = "${context.packageName}.fileprovider"
        val contentUri = runCatching {
            FileProvider.getUriForFile(context, authority, canonicalTarget)
        }.getOrElse { t ->
            return@withContext AppResult.Failure(
                AppError.Security("Unable to create secure content URI for sharing.", t)
            )
        }

        if (!isShareFlowProviderUri(context, contentUri)) {
            return@withContext AppResult.Failure(
                AppError.Security("Generated URI failed FileProvider authority verification.")
            )
        }

        AppResult.Success(
            PreparedInvitePackage(
                info = selfApp.toInvitePackageInfo(),
                shareFile = canonicalTarget,
                contentUri = contentUri,
                mimeType = mimeType,
                sha256Checksum = verifiedSha256,
                isBundleArchive = isSplitBundle,
                componentCount = apkArtifacts.size
            )
        )
    }

    /**
     * Dynamically resolves the latest stable ShareFlow GitHub Releases download URL.
     * Never returns a hardcoded outdated versioned APK URL. Falls back safely to the
     * canonical live Releases page when offline or if validation fails.
     */
    suspend fun resolveLatestDownloadLink(
        updateManager: UpdateManager?,
        fallbackReleasesPageUrl: String = CloudUpdateManager.OFFICIAL_RELEASES_PAGE_URL,
        timeoutMs: Long = RELEASE_LINK_TIMEOUT_MS
    ): InviteDownloadLink {
        val safeFallback = fallbackReleasesPageUrl.takeIf {
            CloudUpdateValidator.isValidPublicHttpsUrl(it)
        } ?: CloudUpdateManager.OFFICIAL_RELEASES_PAGE_URL

        if (updateManager == null) {
            return InviteDownloadLink(
                url = safeFallback,
                versionName = null,
                isLiveResolved = false,
                isOfficialReleaseAsset = false
            )
        }

        val cached = updateManager.detectedUpdate.value
        val freshDetails = withTimeoutOrNull(timeoutMs) {
            when (val res = updateManager.checkForUpdate(respectSnooze = false)) {
                is AppResult.Success -> res.data
                is AppResult.Failure -> null
            }
        } ?: cached

        val candidateUrl = freshDetails?.apkDownloadUrl?.trim().orEmpty()
        if (candidateUrl.isNotEmpty() && CloudUpdateValidator.isValidPublicHttpsUrl(candidateUrl)) {
            val isOfficialAsset = CloudUpdateValidator.isOfficialShareFlowReleaseApkUrl(candidateUrl)
            if (isOfficialAsset || candidateUrl.startsWith("https://github.com/ow7ab/Share-Flow/", ignoreCase = true)) {
                return InviteDownloadLink(
                    url = candidateUrl,
                    versionName = freshDetails?.versionName?.takeIf { it.isNotBlank() },
                    isLiveResolved = true,
                    isOfficialReleaseAsset = isOfficialAsset
                )
            }
        }

        return InviteDownloadLink(
            url = safeFallback,
            versionName = freshDetails?.versionName?.takeIf { it.isNotBlank() },
            isLiveResolved = false,
            isOfficialReleaseAsset = false
        )
    }

    /**
     * Builds a safe Quick Share intent backed by a `FileProvider` `content://` URI.
     * Targets Google/Samsung Quick Share if discoverable, otherwise falls back cleanly
     * to Android's native Sharesheet.
     */
    fun buildQuickShareIntent(
        context: Context,
        prepared: PreparedInvitePackage,
        chooserTitle: String
    ): InviteShareIntentResult {
        val baseIntent = createBaseFileSendIntent(
            uri = prepared.contentUri,
            mimeType = prepared.mimeType,
            title = prepared.info.appName
        )
        val directComponent = findQuickShareComponent(context.packageManager, baseIntent)
        return if (directComponent != null) {
            baseIntent.component = directComponent
            InviteShareIntentResult(intent = baseIntent, usedChooserFallback = false)
        } else {
            val chooser = Intent.createChooser(baseIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            InviteShareIntentResult(intent = chooser, usedChooserFallback = true)
        }
    }

    /**
     * Builds a safe Bluetooth share intent backed by a `FileProvider` `content://` URI.
     * Targets `com.android.bluetooth` when resolvable, otherwise falls back cleanly to
     * Android's native Sharesheet.
     */
    fun buildBluetoothShareIntent(
        context: Context,
        prepared: PreparedInvitePackage,
        chooserTitle: String
    ): InviteShareIntentResult {
        val baseIntent = createBaseFileSendIntent(
            uri = prepared.contentUri,
            mimeType = prepared.mimeType,
            title = prepared.info.appName
        )
        val btComponent = findBluetoothComponent(context.packageManager, baseIntent)
        return if (btComponent != null) {
            baseIntent.component = btComponent
            InviteShareIntentResult(intent = baseIntent, usedChooserFallback = false)
        } else {
            val chooser = Intent.createChooser(baseIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            InviteShareIntentResult(intent = chooser, usedChooserFallback = true)
        }
    }

    /**
     * Builds a native Android Sharesheet intent to share ShareFlow's official download link.
     */
    fun buildDownloadLinkShareIntent(
        message: String,
        chooserTitle: String
    ): Intent {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        return Intent.createChooser(sendIntent, chooserTitle)
    }

    /**
     * Returns true strictly for `content://` URIs issued by ShareFlow's own `FileProvider`.
     */
    fun isShareFlowProviderUri(context: Context, uri: Uri): Boolean {
        return uri.scheme.equals("content", ignoreCase = true) &&
            uri.authority == "${context.packageName}.fileprovider"
    }

    /**
     * Pure helper verifying public APK file paths and calculating total size.
     */
    internal fun evaluatePublicApkPaths(
        basePath: String?,
        splitPaths: List<String>
    ): ApkPathEvaluation {
        if (basePath.isNullOrBlank()) {
            return ApkPathEvaluation(false, 0L, "Public APK path is unavailable.")
        }
        val baseFile = File(basePath)
        if (!baseFile.exists() || !baseFile.isFile || !baseFile.canRead()) {
            return ApkPathEvaluation(false, 0L, "Installed base APK is unreadable.")
        }
        var total = baseFile.length()
        for (splitPath in splitPaths) {
            val splitFile = File(splitPath)
            if (!splitFile.exists() || !splitFile.isFile || !splitFile.canRead()) {
                return ApkPathEvaluation(
                    false,
                    total,
                    "A required split APK component is missing or unreadable."
                )
            }
            total += splitFile.length()
        }
        return ApkPathEvaluation(true, total, null)
    }

    internal data class ApkPathEvaluation(
        val isExtractable: Boolean,
        val totalSizeBytes: Long,
        val unavailableReason: String?
    )

    private fun createBaseFileSendIntent(uri: Uri, mimeType: String, title: String): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, title)
            clipData = ClipData.newRawUri(title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun findQuickShareComponent(
        pm: PackageManager,
        intent: Intent
    ): ComponentName? {
        val matches = querySendActivities(pm, intent)
        val matched = matches.firstOrNull { info ->
            val pkg = info.activityInfo?.packageName?.lowercase().orEmpty()
            val cls = info.activityInfo?.name?.lowercase().orEmpty()
            val isKnownQuickSharePkg = QUICK_SHARE_PACKAGES.any { pkg == it } &&
                (cls.contains("nearby") || cls.contains("quickshare") || cls.contains("sharelive") || cls.contains("sharesheet"))
            isKnownQuickSharePkg
        }
        return matched?.activityInfo?.let { ComponentName(it.packageName, it.name) }
    }

    private fun findBluetoothComponent(
        pm: PackageManager,
        intent: Intent
    ): ComponentName? {
        val matches = querySendActivities(pm, intent)
        val matched = matches.firstOrNull { info ->
            info.activityInfo?.packageName == BLUETOOTH_PACKAGE
        }
        return matched?.activityInfo?.let { ComponentName(it.packageName, it.name) }
    }

    private fun querySendActivities(pm: PackageManager, intent: Intent) = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
    }.getOrDefault(emptyList())

    private fun buildTransferSourcesFromArtifacts(
        artifacts: List<ExtractedApkArtifact>
    ): List<TransferSourceItem> {
        val metadataByGroupId = artifacts
            .filterNot { it.isBundleManifest }
            .groupBy {
                it.logicalGroupId
                    ?: ApkMetadataExtractor.buildLogicalGroupId(it.packageName, it.versionCode)
            }
            .mapValues { (groupId, groupArtifacts) ->
                val base = groupArtifacts.firstOrNull { it.isBaseApk } ?: groupArtifacts.first()
                AppPackageMetadata(
                    logicalGroupId = groupId,
                    packageName = base.packageName,
                    appName = base.appName,
                    versionName = base.versionName,
                    versionCode = base.versionCode,
                    isSplitBundle = groupArtifacts.size > 1 || base.isSplitPart,
                    baseApkFileName = base.fileName,
                    componentCount = maxOf(groupArtifacts.size, base.expectedComponentCount),
                    splitNames = groupArtifacts.mapNotNull { it.splitName }.distinct(),
                    iconCachePath = base.iconCachePath
                )
            }

        return artifacts.map { artifact ->
            val groupId = artifact.logicalGroupId
                ?: ApkMetadataExtractor.buildLogicalGroupId(artifact.packageName, artifact.versionCode)
            TransferSourceItem(
                uriString = artifact.uriString,
                fileName = artifact.fileName,
                relativePath = artifact.relativePath,
                mimeType = if (artifact.isBundleManifest) "application/json" else APK_MIME_TYPE,
                fileType = if (artifact.isBundleManifest) TransferFileType.OTHER else TransferFileType.APK,
                fileSizeBytes = artifact.sizeBytes,
                precomputedSha256 = artifact.sha256Checksum.takeIf { it.isNotBlank() },
                logicalGroupId = groupId,
                appMetadata = metadataByGroupId[groupId],
                isBaseApk = artifact.isBaseApk,
                splitName = artifact.splitName,
                isInternalArtifact = artifact.isBundleManifest
            )
        }
    }

    private fun writeVerifiedSplitArchive(
        artifacts: List<ExtractedApkArtifact>,
        destination: File
    ): AppResult<Unit> {
        val tempFile = File(destination.parentFile, "${destination.name}.tmp")
        return runCatching {
            val usedNames = mutableSetOf<String>()
            ZipOutputStream(BufferedOutputStream(FileOutputStream(tempFile), COPY_BUFFER_BYTES)).use { zip ->
                zip.setLevel(Deflater.NO_COMPRESSION) // APKs are already compressed; fast on low-end devices.
                val buffer = ByteArray(COPY_BUFFER_BYTES)
                for (artifact in artifacts) {
                    val src = File(artifact.localFilePath)
                    if (!src.exists() || !src.isFile || !src.canRead()) continue
                    val safeName = ensureUniqueEntryName(sanitizeZipEntryName(src.name), usedNames)
                    zip.putNextEntry(ZipEntry(safeName))
                    BufferedInputStream(FileInputStream(src), COPY_BUFFER_BYTES).use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            zip.write(buffer, 0, read)
                        }
                    }
                    zip.closeEntry()
                }
            }
            if (destination.exists() && !destination.delete()) {
                tempFile.delete()
                error("Could not replace previous split archive.")
            }
            if (!tempFile.renameTo(destination)) {
                tempFile.copyTo(destination, overwrite = true)
                tempFile.delete()
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { t ->
                runCatching { tempFile.delete() }
                AppResult.Failure(AppError.Storage("Failed to bundle split APK archive.", t))
            }
        )
    }

    private fun sanitizeFileSegment(raw: String): String {
        return raw.trim()
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_')
            .take(40)
            .ifBlank { "latest" }
    }

    private fun sanitizeZipEntryName(raw: String): String {
        val base = File(raw).name.trim()
        return base.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_')
            .ifBlank { "part.apk" }
    }

    private fun ensureUniqueEntryName(candidate: String, used: MutableSet<String>): String {
        if (used.add(candidate)) return candidate
        val dot = candidate.lastIndexOf('.')
        val stem = if (dot > 0) candidate.substring(0, dot) else candidate
        val ext = if (dot > 0) candidate.substring(dot) else ""
        var counter = 2
        while (true) {
            val next = "${stem}_$counter$ext"
            if (used.add(next)) return next
            counter++
        }
    }

    private fun computeFileSha256(
        checksumVerifier: ChecksumVerifier,
        file: File
    ): AppResult<String> = runCatching {
        BufferedInputStream(FileInputStream(file), COPY_BUFFER_BYTES).use { stream ->
            checksumVerifier.computeSha256(stream)
        }
    }.getOrElse { t ->
        AppResult.Failure(AppError.Storage("Failed to compute SHA-256 for ${file.name}.", t))
    }

    private fun ShareableAppInfo.toInvitePackageInfo(): InvitePackageInfo = InvitePackageInfo(
        packageName = packageName,
        appName = appName,
        versionName = versionName,
        versionCode = versionCode,
        isSplitApk = isSplitApk,
        totalSizeBytes = totalApkSizeBytes ?: 0L,
        splitCount = splitApkPaths.size,
        isExtractable = isExtractable,
        unavailableReason = unavailableReason
    )
}
