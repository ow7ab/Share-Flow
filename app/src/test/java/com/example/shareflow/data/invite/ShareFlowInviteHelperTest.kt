package com.example.shareflow.data.invite

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.shareflow.core.common.AppError
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.core.common.DefaultDispatcherProvider
import com.example.shareflow.core.security.Sha256ChecksumVerifier
import com.example.shareflow.data.update.CloudUpdateManager
import com.example.shareflow.data.update.UpdateManager
import com.example.shareflow.domain.model.ApkExtractionStatus
import com.example.shareflow.domain.model.ExtractedApkArtifact
import com.example.shareflow.domain.model.InstalledAppInfo
import com.example.shareflow.domain.model.ReceivedApkInfo
import com.example.shareflow.domain.model.ShareableAppInfo
import com.example.shareflow.domain.repository.AppSharingRepository
import com.example.shareflow.network.LocalSessionController
import java.io.File
import java.io.FileInputStream
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShareFlowInviteHelperTest {

    private lateinit var context: Context
    private lateinit var exportRoot: File
    private val checksumVerifier = Sha256ChecksumVerifier()

    @Before
    fun setUp() {
        clearFileProviderStaticCache()
        context = ApplicationProvider.getApplicationContext()
        exportRoot = File(context.cacheDir, ShareFlowInviteHelper.EXPORT_CACHE_DIR).apply {
            deleteRecursively()
            mkdirs()
        }
    }

    private fun clearFileProviderStaticCache() {
        runCatching {
            val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            (field.get(null) as? MutableMap<*, *>)?.clear()
        }
    }

    @Test
    fun `evaluatePublicApkPaths detects valid single, valid split, missing base, and missing split`() {
        val base = File(exportRoot, "base.apk").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val split = File(exportRoot, "split_ar.apk").apply { writeBytes(byteArrayOf(5, 6, 7)) }

        val singleOk = ShareFlowInviteHelper.evaluatePublicApkPaths(base.absolutePath, emptyList())
        assertTrue(singleOk.isExtractable)
        assertEquals(4L, singleOk.totalSizeBytes)

        val splitOk = ShareFlowInviteHelper.evaluatePublicApkPaths(base.absolutePath, listOf(split.absolutePath))
        assertTrue(splitOk.isExtractable)
        assertEquals(7L, splitOk.totalSizeBytes)

        val missingBase = ShareFlowInviteHelper.evaluatePublicApkPaths(File(exportRoot, "nope.apk").absolutePath, emptyList())
        assertFalse(missingBase.isExtractable)

        val missingSplit = ShareFlowInviteHelper.evaluatePublicApkPaths(
            base.absolutePath,
            listOf(File(exportRoot, "missing_split.apk").absolutePath)
        )
        assertFalse(missingSplit.isExtractable)
    }

    @Test
    fun `prepareExternalSharePackage exports verified single APK via FileProvider URI`() = runTest {
        val apkFile = File(exportRoot, "ShareFlow_v0.0.6.apk").apply {
            writeBytes("fake-apk-payload-single".toByteArray())
        }
        val sha = (checksumVerifier.computeSha256(FileInputStream(apkFile)) as AppResult.Success).data

        val selfApp = ShareableAppInfo(
            packageName = context.packageName,
            appName = "ShareFlow",
            versionName = "0.0.6",
            versionCode = 6L,
            baseApkPath = apkFile.absolutePath,
            splitApkPaths = emptyList(),
            totalApkSizeBytes = apkFile.length(),
            isSystemApp = false,
            isSplitApk = false,
            extractionStatus = ApkExtractionStatus.EXTRACTABLE
        )
        val fakeRepo = FakeAppSharingRepository(
            result = AppResult.Success(
                listOf(
                    ExtractedApkArtifact(
                        packageName = context.packageName,
                        appName = "ShareFlow",
                        versionName = "0.0.6",
                        fileName = apkFile.name,
                        relativePath = "",
                        localFilePath = apkFile.absolutePath,
                        uriString = Uri.fromFile(apkFile).toString(),
                        sizeBytes = apkFile.length(),
                        sha256Checksum = sha,
                        isSplitPart = false,
                        versionCode = 6L,
                        isBaseApk = true
                    )
                )
            )
        )

        val result = ShareFlowInviteHelper.prepareExternalSharePackage(
            context = context,
            appSharingRepository = fakeRepo,
            checksumVerifier = checksumVerifier,
            ioDispatcher = Dispatchers.Unconfined,
            selfAppOverride = selfApp
        )

        assertTrue("Expected success, got $result", result is AppResult.Success)
        val prepared = (result as AppResult.Success).data
        assertFalse(prepared.isBundleArchive)
        assertEquals(ShareFlowInviteHelper.APK_MIME_TYPE, prepared.mimeType)
        assertEquals(sha, prepared.sha256Checksum)
        assertEquals("content", prepared.contentUri.scheme)
        assertEquals("${context.packageName}.fileprovider", prepared.contentUri.authority)
        assertTrue(ShareFlowInviteHelper.isShareFlowProviderUri(context, prepared.contentUri))
    }

    @Test
    fun `prepareExternalSharePackage bundles split APK parts into verified apks archive`() = runTest {
        val bundleDir = File(exportRoot, "split_src").apply { mkdirs() }
        val baseApk = File(bundleDir, "base.apk").apply { writeBytes("base-apk-bytes".toByteArray()) }
        val splitApk = File(bundleDir, "split_config.ar.apk").apply { writeBytes("split-ar-bytes".toByteArray()) }
        val manifest = File(bundleDir, "shareflow_bundle_manifest.json").apply { writeText("{\"parts\":2}") }

        val baseSha = (checksumVerifier.computeSha256(FileInputStream(baseApk)) as AppResult.Success).data
        val splitSha = (checksumVerifier.computeSha256(FileInputStream(splitApk)) as AppResult.Success).data
        val manifestSha = (checksumVerifier.computeSha256(FileInputStream(manifest)) as AppResult.Success).data

        val selfApp = ShareableAppInfo(
            packageName = context.packageName,
            appName = "ShareFlow",
            versionName = "0.0.6",
            versionCode = 6L,
            baseApkPath = baseApk.absolutePath,
            splitApkPaths = listOf(splitApk.absolutePath),
            totalApkSizeBytes = baseApk.length() + splitApk.length(),
            isSystemApp = false,
            isSplitApk = true,
            extractionStatus = ApkExtractionStatus.SPLIT_APK_EXTRACTABLE
        )
        val fakeRepo = FakeAppSharingRepository(
            result = AppResult.Success(
                listOf(
                    ExtractedApkArtifact(
                        packageName = context.packageName,
                        appName = "ShareFlow",
                        versionName = "0.0.6",
                        fileName = baseApk.name,
                        relativePath = "split_src",
                        localFilePath = baseApk.absolutePath,
                        uriString = Uri.fromFile(baseApk).toString(),
                        sizeBytes = baseApk.length(),
                        sha256Checksum = baseSha,
                        isSplitPart = true,
                        versionCode = 6L,
                        isBaseApk = true,
                        expectedComponentCount = 2
                    ),
                    ExtractedApkArtifact(
                        packageName = context.packageName,
                        appName = "ShareFlow",
                        versionName = "0.0.6",
                        fileName = splitApk.name,
                        relativePath = "split_src",
                        localFilePath = splitApk.absolutePath,
                        uriString = Uri.fromFile(splitApk).toString(),
                        sizeBytes = splitApk.length(),
                        sha256Checksum = splitSha,
                        isSplitPart = true,
                        versionCode = 6L,
                        isBaseApk = false,
                        splitName = "config.ar",
                        expectedComponentCount = 2
                    ),
                    ExtractedApkArtifact(
                        packageName = context.packageName,
                        appName = "ShareFlow",
                        versionName = "0.0.6",
                        fileName = manifest.name,
                        relativePath = "split_src",
                        localFilePath = manifest.absolutePath,
                        uriString = Uri.fromFile(manifest).toString(),
                        sizeBytes = manifest.length(),
                        sha256Checksum = manifestSha,
                        isSplitPart = true,
                        isBundleManifest = true,
                        versionCode = 6L,
                        isBaseApk = false,
                        expectedComponentCount = 2
                    )
                )
            )
        )

        val result = ShareFlowInviteHelper.prepareExternalSharePackage(
            context = context,
            appSharingRepository = fakeRepo,
            checksumVerifier = checksumVerifier,
            ioDispatcher = Dispatchers.Unconfined,
            selfAppOverride = selfApp
        )

        assertTrue("Expected split bundle success, got $result", result is AppResult.Success)
        val prepared = (result as AppResult.Success).data
        assertTrue(prepared.isBundleArchive)
        assertEquals(2, prepared.componentCount)
        assertTrue(prepared.shareFile.name.endsWith(".apks"))
        assertEquals(ShareFlowInviteHelper.SPLIT_BUNDLE_MIME_TYPE, prepared.mimeType)
        assertTrue(ShareFlowInviteHelper.isShareFlowProviderUri(context, prepared.contentUri))

        ZipFile(prepared.shareFile).use { zip ->
            val names = zip.entries().toList().map { it.name }.toSet()
            assertTrue(names.contains("base.apk"))
            assertTrue(names.contains("split_config.ar.apk"))
            assertTrue(names.contains("shareflow_bundle_manifest.json"))
        }
        val recomputedSha = (checksumVerifier.computeSha256(FileInputStream(prepared.shareFile)) as AppResult.Success).data
        assertEquals(recomputedSha, prepared.sha256Checksum)
    }

    @Test
    fun `prepareExternalSharePackage rejects tampered APK with IntegrityMismatch`() = runTest {
        val apkFile = File(exportRoot, "tampered.apk").apply { writeBytes("actual-bytes".toByteArray()) }
        val selfApp = ShareableAppInfo(
            packageName = context.packageName,
            appName = "ShareFlow",
            versionName = "0.0.6",
            versionCode = 6L,
            baseApkPath = apkFile.absolutePath,
            splitApkPaths = emptyList(),
            totalApkSizeBytes = apkFile.length(),
            isSystemApp = false,
            isSplitApk = false,
            extractionStatus = ApkExtractionStatus.EXTRACTABLE
        )
        val fakeRepo = FakeAppSharingRepository(
            result = AppResult.Success(
                listOf(
                    ExtractedApkArtifact(
                        packageName = context.packageName,
                        appName = "ShareFlow",
                        versionName = "0.0.6",
                        fileName = apkFile.name,
                        relativePath = "",
                        localFilePath = apkFile.absolutePath,
                        uriString = Uri.fromFile(apkFile).toString(),
                        sizeBytes = apkFile.length(),
                        sha256Checksum = "0".repeat(64),
                        isSplitPart = false,
                        versionCode = 6L,
                        isBaseApk = true
                    )
                )
            )
        )

        val result = ShareFlowInviteHelper.prepareExternalSharePackage(
            context = context,
            appSharingRepository = fakeRepo,
            checksumVerifier = checksumVerifier,
            ioDispatcher = Dispatchers.Unconfined,
            selfAppOverride = selfApp
        )

        assertTrue(result is AppResult.Failure)
        assertTrue((result as AppResult.Failure).error is AppError.IntegrityMismatch)
    }

    @Test
    fun `Quick Share and Bluetooth intents fall back safely to chooser with read URI grant`() = runTest {
        val apkFile = File(exportRoot, "intent_test.apk").apply { writeBytes("apk".toByteArray()) }
        val sha = (checksumVerifier.computeSha256(FileInputStream(apkFile)) as AppResult.Success).data
        val prepared = PreparedInvitePackage(
            info = InvitePackageInfo(
                packageName = context.packageName,
                appName = "ShareFlow",
                versionName = "0.0.6",
                versionCode = 6L,
                isSplitApk = false,
                totalSizeBytes = apkFile.length(),
                splitCount = 0,
                isExtractable = true
            ),
            shareFile = apkFile,
            contentUri = Uri.parse("content://${context.packageName}.fileprovider/shareflow_apk_exports/intent_test.apk"),
            mimeType = ShareFlowInviteHelper.APK_MIME_TYPE,
            sha256Checksum = sha,
            isBundleArchive = false,
            componentCount = 1
        )

        val quickShare = ShareFlowInviteHelper.buildQuickShareIntent(context, prepared, "Share ShareFlow")
        val btShare = ShareFlowInviteHelper.buildBluetoothShareIntent(context, prepared, "Share ShareFlow")

        assertEquals(Intent.ACTION_CHOOSER, quickShare.intent.action)
        assertTrue(quickShare.usedChooserFallback)
        assertTrue((quickShare.intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)

        assertEquals(Intent.ACTION_CHOOSER, btShare.intent.action)
        assertTrue(btShare.usedChooserFallback)
        assertTrue((btShare.intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)

        val linkIntent = ShareFlowInviteHelper.buildDownloadLinkShareIntent("https://github.com/ow7ab/Share-Flow/releases", "Share")
        assertEquals(Intent.ACTION_CHOOSER, linkIntent.action)
    }

    @Test
    fun `resolveLatestDownloadLink resolves dynamic GitHub release URL and falls back when offline`() = runTest {
        val liveApkUrl = "https://github.com/ow7ab/Share-Flow/releases/download/v9.9.9/ShareFlow-9.9.9.apk"
        val validJson = """
            {
              "versionCode": 999,
              "versionName": "9.9.9",
              "apkDownloadUrl": "$liveApkUrl",
              "sha256": "${"a".repeat(64)}",
              "fileSizeBytes": 12345678
            }
        """.trimIndent()
        val okClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(validJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val onlineManager = UpdateManager(
            okHttpClient = okClient,
            dispatcher = Dispatchers.Unconfined,
            currentVersionCode = 6,
            currentVersionName = "0.0.6",
            enableGitHubReleasesApi = false
        )

        val resolved = ShareFlowInviteHelper.resolveLatestDownloadLink(onlineManager)
        assertTrue(resolved.isLiveResolved)
        assertTrue(resolved.isOfficialReleaseAsset)
        assertEquals(liveApkUrl, resolved.url)
        assertEquals("9.9.9", resolved.versionName)

        val offlineClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(503)
                    .message("Offline")
                    .body("".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
            .build()
        val offlineManager = UpdateManager(
            okHttpClient = offlineClient,
            dispatcher = Dispatchers.Unconfined,
            currentVersionCode = 6,
            currentVersionName = "0.0.6",
            enableGitHubReleasesApi = false
        )

        val fallback = ShareFlowInviteHelper.resolveLatestDownloadLink(offlineManager)
        assertFalse(fallback.isLiveResolved)
        assertEquals(CloudUpdateManager.OFFICIAL_RELEASES_PAGE_URL, fallback.url)
    }

    @Test
    fun `LocalSessionController initializes cleanly with empty send queue`() {
        val controller = LocalSessionController(context, DefaultDispatcherProvider())
        assertTrue(controller.selectedSendFiles.value.isEmpty())
    }

    private class FakeAppSharingRepository(
        private val result: AppResult<List<ExtractedApkArtifact>>
    ) : AppSharingRepository {
        override suspend fun listShareableApps(includeSystemApps: Boolean): AppResult<List<InstalledAppInfo>> =
            AppResult.Success(emptyList())

        override suspend fun discoverInstalledApps(includeSystemApps: Boolean): AppResult<List<ShareableAppInfo>> =
            AppResult.Success(emptyList())

        override fun loadAppIcon(packageName: String) = null

        override suspend fun extractApksForSharing(apps: List<ShareableAppInfo>): AppResult<List<ExtractedApkArtifact>> =
            result

        override fun observeReceivedApks(): Flow<List<ReceivedApkInfo>> = MutableStateFlow(emptyList())

        override suspend fun verifyReceivedApk(
            apkFile: File,
            expectedSha256: String?,
            recordId: String?,
            peerDeviceName: String?,
            receivedAtEpochMillis: Long
        ): ReceivedApkInfo = error("Unused in test")

        override suspend fun createSystemInstallIntent(apkFile: File, expectedSha256: String?): AppResult<Intent> =
            AppResult.Failure(AppError.NotFound("Unused"))
    }
}
