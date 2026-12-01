package com.example.shareflow.data.apps

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.core.graphics.drawable.toBitmap
import com.example.shareflow.domain.model.AppPackageMetadata
import com.example.shareflow.domain.model.ShareableAppInfo
import com.example.shareflow.domain.model.TransferFileType
import com.example.shareflow.domain.model.TransferSourceItem
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Reliable Android application metadata & icon extraction service for both installed apps
 * (via [PackageManager]) and externally selected APK / Split APK files (via archive parsing +
 * safe ZIP structure inspection).
 *
 * Key guarantees:
 * - Never merges Split APK binaries into one invalid APK file.
 * - Handles malformed, truncated, or unreadable APKs gracefully without crashing.
 * - Persists compact cached icon thumbnails (PNG/WEBP <= 32 KB) so icons are transmitted
 *   alongside the transfer offer and rendered immediately on the receiver without repeated decoding.
 */
class ApkMetadataExtractor(
    context: Context
) {
    private val appContext = context.applicationContext
    private val iconCacheDir: File by lazy {
        File(appContext.cacheDir, ICON_CACHE_DIR_NAME).apply { if (!exists()) mkdirs() }
    }

    data class ExternalApkInspection(
        val file: File,
        val isValidArchive: Boolean,
        val packageName: String?,
        val appName: String?,
        val versionName: String?,
        val versionCode: Long?,
        val isBaseApk: Boolean,
        val splitName: String?,
        val iconCachePath: String?,
        val errorReason: String? = null
    )

    /**
     * Builds deterministic [AppPackageMetadata] and caches a compact icon PNG on disk for an
     * installed application before its APK(s) are streamed.
     */
    suspend fun buildMetadataForInstalledApp(
        app: ShareableAppInfo,
        baseApkFileName: String,
        splitNames: List<String> = emptyList()
    ): AppPackageMetadata = withContext(Dispatchers.IO) {
        val groupId = buildLogicalGroupId(app.packageName, app.versionCode)
        val iconPath = cacheInstalledAppIcon(app.packageName, groupId)
        val componentCount = (1 + app.splitApkPaths.size).coerceAtLeast(1)
        AppPackageMetadata(
            logicalGroupId = groupId,
            packageName = app.packageName,
            appName = app.appName.ifBlank { app.packageName },
            versionName = app.versionName,
            versionCode = app.versionCode,
            isSplitBundle = app.isSplitApk || app.splitApkPaths.isNotEmpty(),
            baseApkFileName = baseApkFileName,
            componentCount = componentCount,
            splitNames = splitNames,
            iconCachePath = iconPath
        )
    }

    /**
     * Extracts compact PNG bytes (<= [MAX_WIRE_ICON_BYTES]) for wire transmission inside the
     * transfer offer manifest. Reads from disk icon cache first to avoid re-decoding.
     */
    fun readCachedIconBytes(iconCachePath: String?): ByteArray? {
        if (iconCachePath.isNullOrBlank()) return null
        val file = File(iconCachePath)
        if (!file.exists() || !file.isFile) return null
        val length = file.length()
        if (length <= 0L || length > MAX_WIRE_ICON_BYTES) return null
        return runCatching { file.readBytes() }.getOrNull()
    }

    /**
     * Persists verified icon bytes received inside a transfer offer manifest into the local icon
     * cache directory so the receiver UI displays the authentic app icon immediately before any
     * APK bytes finish downloading.
     */
    fun saveReceivedIconBytes(logicalGroupId: String, iconBytes: ByteArray): String? {
        if (iconBytes.isEmpty() || iconBytes.size > MAX_WIRE_ICON_BYTES) return null
        if (!hasValidImageHeader(iconBytes)) return null
        return runCatching {
            // Validate decodability without loading huge bitmaps
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(iconBytes, 0, iconBytes.size, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0 ||
                opts.outWidth > MAX_ICON_DIMENSION_PX || opts.outHeight > MAX_ICON_DIMENSION_PX
            ) {
                return@runCatching null
            }
            val safeName = sanitizeKey(logicalGroupId) + ".png"
            val target = File(iconCacheDir, safeName)
            target.writeBytes(iconBytes)
            target.absolutePath
        }.getOrNull()
    }

    /**
     * Safely parses an externally selected APK file using Android [PackageManager.getPackageArchiveInfo]
     * plus ZIP structural checks for split APKs. Never throws on malformed or truncated APKs.
     */
    @Suppress("DEPRECATION")
    suspend fun inspectExternalApkFile(apkFile: File): ExternalApkInspection = withContext(Dispatchers.IO) {
        if (!apkFile.exists() || !apkFile.isFile || apkFile.length() <= 0L) {
            return@withContext ExternalApkInspection(
                file = apkFile,
                isValidArchive = false,
                packageName = null,
                appName = null,
                versionName = null,
                versionCode = null,
                isBaseApk = false,
                splitName = null,
                iconCachePath = null,
                errorReason = "APK file is missing or empty"
            )
        }

        val zipHasManifest = runCatching {
            ZipFile(apkFile).use { zip ->
                zip.getEntry("AndroidManifest.xml") != null
            }
        }.getOrDefault(false)

        if (!zipHasManifest) {
            return@withContext ExternalApkInspection(
                file = apkFile,
                isValidArchive = false,
                packageName = null,
                appName = null,
                versionName = null,
                versionCode = null,
                isBaseApk = false,
                splitName = null,
                iconCachePath = null,
                errorReason = "Malformed APK archive: missing AndroidManifest.xml"
            )
        }

        val pm = appContext.packageManager
        val pkgInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(0L))
            } else {
                pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }
        }.getOrNull()

        val inferredSplitName = inferSplitNameFromFileName(apkFile.name)
        val isSplitByName = inferredSplitName != null

        if (pkgInfo == null) {
            // Config split APKs (e.g., split_config.arm64_v8a.apk) often cannot be parsed standalone by
            // getPackageArchiveInfo because they lack an application entry; keep them recognized as valid split parts.
            return@withContext ExternalApkInspection(
                file = apkFile,
                isValidArchive = true,
                packageName = null,
                appName = null,
                versionName = null,
                versionCode = null,
                isBaseApk = !isSplitByName && apkFile.name.equals("base.apk", ignoreCase = true),
                splitName = inferredSplitName,
                iconCachePath = null,
                errorReason = null
            )
        }

        val appInfo = pkgInfo.applicationInfo
        if (appInfo != null) {
            appInfo.sourceDir = apkFile.absolutePath
            appInfo.publicSourceDir = apkFile.absolutePath
        }
        val pkgName = pkgInfo.packageName?.takeIf { it.isNotBlank() }
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.longVersionCode
        } else {
            pkgInfo.versionCode.toLong()
        }
        val versionName = pkgInfo.versionName.orEmpty()
        val label = appInfo?.let { info ->
            runCatching { pm.getApplicationLabel(info)?.toString()?.trim() }.getOrNull()
        }?.takeIf { it.isNotBlank() }

        val splitFromManifest = pkgInfo.splitNames?.firstOrNull()?.takeIf { it.isNotBlank() }
        val resolvedSplitName = splitFromManifest ?: inferredSplitName
        val isBase = resolvedSplitName == null

        val iconPath = if (isBase && appInfo != null && pkgName != null) {
            val groupId = buildLogicalGroupId(pkgName, versionCode)
            runCatching {
                val drawable = appInfo.loadIcon(pm)
                encodeAndCacheDrawable(drawable, groupId)
            }.getOrNull()
        } else {
            null
        }

        ExternalApkInspection(
            file = apkFile,
            isValidArchive = true,
            packageName = pkgName,
            appName = label,
            versionName = versionName,
            versionCode = versionCode,
            isBaseApk = isBase,
            splitName = resolvedSplitName,
            iconCachePath = iconPath
        )
    }

    /**
     * Groups externally selected `.apk` [TransferSourceItem]s (e.g., `base.apk` + `split_config.*.apk`
     * chosen from the file manager) into unified logical application transfer groups without ever
     * merging APK binaries. Existing already-grouped items are preserved untouched.
     */
    suspend fun enrichAndGroupSources(sources: List<TransferSourceItem>): List<TransferSourceItem> =
        withContext(Dispatchers.IO) {
            if (sources.isEmpty()) return@withContext sources

            // Separate items that already carry complete logical metadata vs ungrouped APK candidates
            val ungroupedApkIndices = sources.indices.filter { idx ->
                val src = sources[idx]
                src.logicalGroupId.isNullOrBlank() &&
                    !src.isInternalArtifact &&
                    (src.fileType == TransferFileType.APK || src.fileName.endsWith(".apk", ignoreCase = true))
            }
            if (ungroupedApkIndices.isEmpty()) return@withContext sources

            val tempStageDir = File(appContext.cacheDir, "apk_group_stage_${System.nanoTime()}").apply { mkdirs() }
            try {
                val inspections = HashMap<Int, ExternalApkInspection>()
                for (idx in ungroupedApkIndices) {
                    val file = resolveLocalFile(sources[idx].uriString)
                        ?: stageContentApkForInspection(
                            uriString = sources[idx].uriString,
                            displayName = sources[idx].fileName,
                            stageDir = tempStageDir,
                            index = idx
                        )
                        ?: continue
                    inspections[idx] = inspectExternalApkFile(file)
                }
                if (inspections.isEmpty()) return@withContext sources

                // Group by (packageName, versionCode) first; attach sibling config splits from the same parent folder
                val mutableSources = sources.toMutableList()
                val groupsByPkgVersion = linkedMapOf<String, MutableList<Int>>()
                val unparsedSplitsByParentDir = linkedMapOf<String, MutableList<Int>>()
                val baseGroupByParentDir = HashMap<String, String>()

                for (idx in ungroupedApkIndices) {
                    val inspection = inspections[idx] ?: continue
                    if (!inspection.isValidArchive) continue
                    val parentDir = inspection.file.parentFile?.absolutePath.orEmpty()
                    if (!inspection.packageName.isNullOrBlank()) {
                        val key = "${inspection.packageName}|${inspection.versionCode ?: 0L}"
                        groupsByPkgVersion.getOrPut(key) { mutableListOf() }.add(idx)
                        if (inspection.isBaseApk && parentDir.isNotBlank()) {
                            baseGroupByParentDir[parentDir] = key
                        }
                    } else if (inspection.splitName != null && parentDir.isNotBlank()) {
                        unparsedSplitsByParentDir.getOrPut(parentDir) { mutableListOf() }.add(idx)
                    }
                }

                // Attach unparsed config splits (like split_config.arm64_v8a.apk) to their sibling base.apk group
                unparsedSplitsByParentDir.forEach { (parentDir, splitIndices) ->
                    val siblingGroupKey = baseGroupByParentDir[parentDir]
                    if (siblingGroupKey != null) {
                        groupsByPkgVersion[siblingGroupKey]?.addAll(splitIndices)
                    }
                }

                groupsByPkgVersion.forEach { (_, memberIndices) ->
                    if (memberIndices.isEmpty()) return@forEach
                    val baseIndex = memberIndices.firstOrNull { inspections[it]?.isBaseApk == true }
                        ?: memberIndices.first()
                    val baseInspection = inspections[baseIndex] ?: return@forEach
                    val pkgName = baseInspection.packageName ?: return@forEach
                    val versionCode = baseInspection.versionCode ?: 0L
                    val versionName = baseInspection.versionName.orEmpty()
                    val appName = baseInspection.appName?.takeIf { it.isNotBlank() }
                        ?: cleanFallbackAppName(sources[baseIndex].fileName)
                    val groupId = buildLogicalGroupId(pkgName, versionCode)
                    val isSplit = memberIndices.size > 1
                    val splitNames = memberIndices.mapNotNull { inspections[it]?.splitName }.distinct()

                    val safeFolder = if (isSplit && sources[baseIndex].relativePath.isBlank()) {
                        val stem = sanitizeKey(appName).ifBlank { sanitizeKey(pkgName) }
                        "${stem}_split_apk"
                    } else {
                        sources[baseIndex].relativePath
                    }

                    val metadata = AppPackageMetadata(
                        logicalGroupId = groupId,
                        packageName = pkgName,
                        appName = appName,
                        versionName = versionName,
                        versionCode = versionCode,
                        isSplitBundle = isSplit,
                        baseApkFileName = sources[baseIndex].fileName,
                        componentCount = memberIndices.size,
                        splitNames = splitNames,
                        iconCachePath = baseInspection.iconCachePath
                    )

                    for (idx in memberIndices) {
                        val src = mutableSources[idx]
                        val insp = inspections[idx]
                        mutableSources[idx] = src.copy(
                            relativePath = if (src.relativePath.isBlank() && isSplit) safeFolder else src.relativePath,
                            mimeType = APK_MIME_TYPE,
                            fileType = TransferFileType.APK,
                            logicalGroupId = groupId,
                            appMetadata = metadata,
                            isBaseApk = insp?.isBaseApk == true || idx == baseIndex,
                            splitName = insp?.splitName
                        )
                    }
                }

                mutableSources
            } finally {
                runCatching { tempStageDir.deleteRecursively() }
            }
        }

    private fun cacheInstalledAppIcon(packageName: String, groupId: String): String? {
        val cached = File(iconCacheDir, "${sanitizeKey(groupId)}.png")
        if (cached.exists() && cached.isFile && cached.length() in 1..MAX_WIRE_ICON_BYTES) {
            return cached.absolutePath
        }
        return runCatching {
            val drawable = appContext.packageManager.getApplicationIcon(packageName)
            encodeAndCacheDrawable(drawable, groupId)
        }.getOrNull()
    }

    private fun encodeAndCacheDrawable(drawable: android.graphics.drawable.Drawable, groupId: String): String? {
        val target = File(iconCacheDir, "${sanitizeKey(groupId)}.png")
        if (target.exists() && target.isFile && target.length() in 1..MAX_WIRE_ICON_BYTES) {
            return target.absolutePath
        }
        var dimension = ICON_EXPORT_SIZE_PX
        while (dimension >= 48) {
            val bitmap = drawable.toBitmap(width = dimension, height = dimension, config = Bitmap.Config.ARGB_8888)
            val baos = ByteArrayOutputStream(8 * 1024)
            bitmap.compress(Bitmap.CompressFormat.PNG, 90, baos)
            bitmap.recycle()
            val bytes = baos.toByteArray()
            if (bytes.size <= MAX_WIRE_ICON_BYTES) {
                target.writeBytes(bytes)
                return target.absolutePath
            }
            dimension -= 16
        }
        return null
    }

    private suspend fun stageContentApkForInspection(
        uriString: String,
        displayName: String,
        stageDir: File,
        index: Int
    ): File? {
        if (!uriString.startsWith("content://", ignoreCase = true)) return null
        val parsedUri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        val safeName = sanitizeKey(displayName.ifBlank { "package_$index.apk" })
            .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }
        val target = if (!File(stageDir, safeName).exists()) {
            File(stageDir, safeName)
        } else {
            File(File(stageDir, "dup_$index").apply { mkdirs() }, safeName)
        }
        return try {
            appContext.contentResolver.openInputStream(parsedUri)?.use { input ->
                val header = ByteArray(4)
                var headerRead = 0
                while (headerRead < 4) {
                    val r = input.read(header, headerRead, 4 - headerRead)
                    if (r < 0) break
                    headerRead += r
                }
                val isZipHeader = headerRead == 4 &&
                    header[0] == 0x50.toByte() &&
                    header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
                if (!isZipHeader) return null

                var totalWritten = 4L
                target.outputStream().use { output ->
                    output.write(header, 0, 4)
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        totalWritten += read
                        if (totalWritten > MAX_TEMP_CONTENT_APK_BYTES) {
                            runCatching { target.delete() }
                            return null
                        }
                        output.write(buffer, 0, read)
                    }
                }
                target.takeIf { it.exists() && it.isFile }
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            runCatching { target.delete() }
            throw ce
        } catch (_: Throwable) {
            runCatching { target.delete() }
            null
        }
    }

    private fun resolveLocalFile(uriString: String): File? {
        val path = when {
            uriString.startsWith("file://", ignoreCase = true) -> runCatching { Uri.parse(uriString).path }.getOrNull()
            uriString.startsWith("content://", ignoreCase = true) -> null
            else -> uriString
        } ?: return null
        return File(path).takeIf { it.exists() && it.isFile }
    }

    private fun hasValidImageHeader(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val isPng = bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte()
        val isWebp = bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() &&
            bytes[11] == 'P'.code.toByte()
        return isPng || isWebp
    }

    private fun cleanFallbackAppName(fileName: String): String =
        fileName.removeSuffix(".apk").removeSuffix(".APK").replace('_', ' ').trim().ifBlank { fileName }

    companion object {
        const val ICON_CACHE_DIR_NAME = "shareflow_app_icons"
        const val MAX_WIRE_ICON_BYTES = 32 * 1024
        const val MAX_ICON_DIMENSION_PX = 256
        private const val ICON_EXPORT_SIZE_PX = 96
        private const val MAX_TEMP_CONTENT_APK_BYTES = 256L * 1024L * 1024L
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

        private val SPLIT_CONFIG_REGEX = Regex(
            pattern = "^(?:split_)?(config\\.[A-Za-z0-9_.-]+|split_[A-Za-z0-9_.-]+)\\.apk$",
            option = RegexOption.IGNORE_CASE
        )

        fun buildLogicalGroupId(packageName: String, versionCode: Long): String {
            val raw = "${packageName.trim().lowercase(java.util.Locale.US)}:$versionCode"
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(raw.toByteArray(Charsets.UTF_8))
                .take(8)
                .joinToString("") { "%02x".format(java.util.Locale.US, it) }
            return "app_$digest"
        }

        fun inferSplitNameFromFileName(fileName: String): String? {
            val lower = fileName.trim().lowercase()
            if (lower == "base.apk") return null
            val match = SPLIT_CONFIG_REGEX.matchEntire(fileName.trim()) ?: return null
            return match.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() }
        }

        private fun sanitizeKey(raw: String): String =
            raw.replace(Regex("[^A-Za-z0-9_.-]"), "_").take(64).ifBlank { "app_icon" }
    }
}
