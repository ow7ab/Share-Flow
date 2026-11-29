package com.example.shareflow.data.apps

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.core.common.Clock
import com.example.shareflow.core.common.DefaultDispatcherProvider
import com.example.shareflow.core.security.Sha256ChecksumVerifier
import com.example.shareflow.data.local.database.ShareFlowDatabase
import com.example.shareflow.data.repository.TransferHistoryRepositoryImpl
import com.example.shareflow.data.repository.TransferRepositoryImpl
import com.example.shareflow.domain.model.AppPackageMetadata
import com.example.shareflow.domain.model.ConnectionType
import com.example.shareflow.domain.model.DeviceType
import com.example.shareflow.domain.model.LogicalTransferType
import com.example.shareflow.domain.model.PeerDevice
import com.example.shareflow.domain.model.TransferConfig
import com.example.shareflow.domain.model.TransferDirection
import com.example.shareflow.domain.model.TransferFileType
import com.example.shareflow.domain.model.TransferItem
import com.example.shareflow.domain.model.TransferRecord
import com.example.shareflow.domain.model.TransferSession
import com.example.shareflow.domain.model.TransferState
import com.example.shareflow.domain.model.TransferStatus
import com.example.shareflow.network.security.AndroidDeviceIdentityManager
import com.example.shareflow.network.security.EncryptedPeerChannel
import com.example.shareflow.network.security.PairingTokenManager
import com.example.shareflow.network.security.PeerHandshakeProtocol
import com.example.shareflow.network.security.ReplayProtectionCache
import com.example.shareflow.network.transfer.AndroidTransferDataSource
import com.example.shareflow.network.transfer.ChunkProcessor
import com.example.shareflow.network.transfer.StorageSpaceChecker
import com.example.shareflow.network.transfer.TransferReceiver
import com.example.shareflow.network.transfer.TransferRecoveryManager
import com.example.shareflow.network.transfer.TransferSender
import com.example.shareflow.network.transfer.TransferVerifier
import com.example.shareflow.network.transfer.TransferWireProtocol
import com.example.shareflow.ui.common.TransferDisplayPresentation
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.Random
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SplitApkGroupingAndMetadataTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var senderDb: ShareFlowDatabase
    private lateinit var receiverDb: ShareFlowDatabase
    private lateinit var senderRepo: TransferRepositoryImpl
    private lateinit var receiverRepo: TransferRepositoryImpl
    private lateinit var senderHistoryRepo: TransferHistoryRepositoryImpl
    private lateinit var receiverHistoryRepo: TransferHistoryRepositoryImpl
    private lateinit var extractor: ApkMetadataExtractor
    private lateinit var clock: FakeClock
    private val dispatchers = DefaultDispatcherProvider()

    private class FakeClock(initial: Long = 1_760_000_000_000L) : Clock {
        private val now = AtomicLong(initial)
        override fun nowEpochMillis(): Long = now.addAndGet(10L)
    }

    private class FixedStorageChecker(private val freeBytes: Long) : StorageSpaceChecker {
        override fun getAvailableBytes(directory: File): Long = freeBytes
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        clock = FakeClock()
        extractor = ApkMetadataExtractor(context)
        senderDb = Room.inMemoryDatabaseBuilder(context, ShareFlowDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        receiverDb = Room.inMemoryDatabaseBuilder(context, ShareFlowDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        senderRepo = TransferRepositoryImpl(senderDb.transferSessionDao(), dispatchers)
        receiverRepo = TransferRepositoryImpl(receiverDb.transferSessionDao(), dispatchers)
        senderHistoryRepo = TransferHistoryRepositoryImpl(senderDb.transferHistoryDao(), dispatchers)
        receiverHistoryRepo = TransferHistoryRepositoryImpl(receiverDb.transferHistoryDao(), dispatchers)
    }

    @After
    fun tearDown() {
        senderDb.close()
        receiverDb.close()
    }

    @Test
    fun `wire protocol SFM2 round-trips logical group metadata and icon bytes while preserving v1 compatibility`() {
        val sampleIconBytes = createValidPngBytes(48, 48)
        val groupId = ApkMetadataExtractor.buildLogicalGroupId("com.example.whatsapp", 241005L)
        val offer = TransferWireProtocol.TransferOffer(
            sessionId = "sess-sfm2",
            chunkSizeBytes = 128 * 1024,
            files = listOf(
                TransferWireProtocol.OfferFileDescriptor(
                    itemId = "it-1",
                    fileName = "base.apk",
                    relativePath = "WhatsApp_v2.24_split_apk",
                    mimeType = "application/vnd.android.package-archive",
                    fileType = TransferFileType.APK,
                    fileSizeBytes = 6_144L,
                    totalChunks = 1,
                    expectedSha256 = "a".repeat(64),
                    logicalGroupId = groupId,
                    packageName = "com.example.whatsapp",
                    appName = "WhatsApp",
                    versionName = "2.24.10",
                    versionCode = 241005L,
                    isBaseApk = true,
                    splitName = null,
                    expectedComponentCount = 4
                ),
                TransferWireProtocol.OfferFileDescriptor(
                    itemId = "it-2",
                    fileName = "split_config.arm64_v8a.apk",
                    relativePath = "WhatsApp_v2.24_split_apk",
                    mimeType = "application/vnd.android.package-archive",
                    fileType = TransferFileType.APK,
                    fileSizeBytes = 4_096L,
                    totalChunks = 1,
                    expectedSha256 = "b".repeat(64),
                    logicalGroupId = groupId,
                    packageName = "com.example.whatsapp",
                    appName = "WhatsApp",
                    versionName = "2.24.10",
                    versionCode = 241005L,
                    isBaseApk = false,
                    splitName = "config.arm64_v8a",
                    expectedComponentCount = 4
                )
            ),
            appManifests = listOf(
                TransferWireProtocol.WireAppMetadataManifest(
                    logicalGroupId = groupId,
                    packageName = "com.example.whatsapp",
                    appName = "WhatsApp",
                    versionName = "2.24.10",
                    versionCode = 241005L,
                    isSplitBundle = true,
                    baseApkFileName = "base.apk",
                    totalComponents = 4,
                    splitNames = listOf("config.arm64_v8a"),
                    iconBytes = sampleIconBytes
                )
            )
        )

        val encoded = TransferWireProtocol.encodeOffer(offer)
        val decodedRes = TransferWireProtocol.decodeAndValidateOffer(encoded)
        assertTrue("Expected decode success: $decodedRes", decodedRes is AppResult.Success<*>)
        val decoded = (decodedRes as AppResult.Success).data

        assertEquals(offer.sessionId, decoded.sessionId)
        assertEquals(2, decoded.files.size)
        assertEquals(groupId, decoded.files[0].logicalGroupId)
        assertEquals("com.example.whatsapp", decoded.files[0].packageName)
        assertEquals("WhatsApp", decoded.files[0].appName)
        assertEquals(true, decoded.files[0].isBaseApk)
        assertEquals(4, decoded.files[0].expectedComponentCount)
        assertEquals("config.arm64_v8a", decoded.files[1].splitName)
        assertEquals(1, decoded.appManifests.size)
        assertArrayEquals(sampleIconBytes, decoded.appManifests.single().iconBytes)

        // Verify v1 backward compatibility: an offer with NO group metadata omits SFM2 trailer and decodes cleanly
        val v1Offer = TransferWireProtocol.TransferOffer(
            sessionId = "sess-v1",
            chunkSizeBytes = 64 * 1024,
            files = listOf(
                TransferWireProtocol.OfferFileDescriptor(
                    itemId = "plain-1",
                    fileName = "photo.jpg",
                    relativePath = "",
                    mimeType = "image/jpeg",
                    fileType = TransferFileType.IMAGE,
                    fileSizeBytes = 1024L,
                    totalChunks = 1,
                    expectedSha256 = "c".repeat(64)
                )
            )
        )
        val decodedV1Res = TransferWireProtocol.decodeAndValidateOffer(TransferWireProtocol.encodeOffer(v1Offer))
        assertTrue(decodedV1Res is AppResult.Success<*>)
        val decodedV1 = (decodedV1Res as AppResult.Success).data
        assertEquals("photo.jpg", decodedV1.files.single().fileName)
        assertNull(decodedV1.files.single().logicalGroupId)
        assertTrue(decodedV1.appManifests.isEmpty())
    }

    @Test
    fun `malformed or corrupted APK is rejected safely without crashing`() = runBlocking {
        val badApk = File(tempFolder.root, "corrupted.apk").apply {
            writeBytes(ByteArray(256) { (it * 7).toByte() })
        }
        val inspection = extractor.inspectExternalApkFile(badApk)
        assertFalse(inspection.isValidArchive)
        assertNull(inspection.packageName)
        assertNotNull(inspection.errorReason)

        // Malicious/invalid image bytes are rejected by saveReceivedIconBytes
        assertNull(extractor.saveReceivedIconBytes("grp_bad", ByteArray(64) { 0x41 }))
    }

    @Test
    fun `incomplete split APK package NEVER becomes COMPLETED_VERIFIED or installable`() {
        val groupId = ApkMetadataExtractor.buildLogicalGroupId("com.example.biggame", 10L)
        val peer = PeerDevice(
            deviceId = "peer-1",
            displayName = "Sender Phone",
            deviceType = DeviceType.PHONE,
            connectionType = ConnectionType.LOCAL_LAN_NSD,
            publicKeyFingerprint = "fp",
            isTrusted = true,
            lastSeenEpochMillis = 1000L
        )
        val items = listOf(
            TransferItem(
                itemId = "c1",
                sessionId = "s-incomplete",
                fileName = "base.apk",
                relativePath = "BigGame_split_apk",
                mimeType = "application/vnd.android.package-archive",
                fileType = TransferFileType.APK,
                fileSizeBytes = 10_000L,
                bytesTransferred = 10_000L,
                expectedSha256 = "a".repeat(64),
                verifiedSha256 = "a".repeat(64),
                state = TransferState.COMPLETED,
                logicalGroupId = groupId,
                packageName = "com.example.biggame",
                appName = "Big Game",
                versionName = "1.0",
                versionCode = 10L,
                isBaseApk = true,
                expectedComponentCount = 4
            ),
            TransferItem(
                itemId = "c2",
                sessionId = "s-incomplete",
                fileName = "split_config.arm64_v8a.apk",
                relativePath = "BigGame_split_apk",
                mimeType = "application/vnd.android.package-archive",
                fileType = TransferFileType.APK,
                fileSizeBytes = 5_000L,
                bytesTransferred = 5_000L,
                expectedSha256 = "b".repeat(64),
                verifiedSha256 = "b".repeat(64),
                state = TransferState.COMPLETED,
                logicalGroupId = groupId,
                packageName = "com.example.biggame",
                appName = "Big Game",
                versionName = "1.0",
                versionCode = 10L,
                isBaseApk = false,
                splitName = "config.arm64_v8a",
                expectedComponentCount = 4
            ),
            TransferItem(
                itemId = "c3",
                sessionId = "s-incomplete",
                fileName = "split_config.xhdpi.apk",
                relativePath = "BigGame_split_apk",
                mimeType = "application/vnd.android.package-archive",
                fileType = TransferFileType.APK,
                fileSizeBytes = 3_000L,
                bytesTransferred = 1_200L,
                expectedSha256 = "c".repeat(64),
                verifiedSha256 = null,
                state = TransferState.FAILED,
                logicalGroupId = groupId,
                packageName = "com.example.biggame",
                appName = "Big Game",
                versionName = "1.0",
                versionCode = 10L,
                isBaseApk = false,
                splitName = "config.xhdpi",
                expectedComponentCount = 4
            ),
            TransferItem(
                itemId = "c4",
                sessionId = "s-incomplete",
                fileName = "split_config.en.apk",
                relativePath = "BigGame_split_apk",
                mimeType = "application/vnd.android.package-archive",
                fileType = TransferFileType.APK,
                fileSizeBytes = 2_000L,
                bytesTransferred = 0L,
                expectedSha256 = "d".repeat(64),
                verifiedSha256 = null,
                state = TransferState.PENDING,
                logicalGroupId = groupId,
                packageName = "com.example.biggame",
                appName = "Big Game",
                versionName = "1.0",
                versionCode = 10L,
                isBaseApk = false,
                splitName = "config.en",
                expectedComponentCount = 4
            )
        )
        val session = TransferSession(
            sessionId = "s-incomplete",
            peer = peer,
            direction = TransferDirection.RECEIVED,
            state = TransferState.FAILED,
            transferItems = items,
            createdAtEpochMillis = 1000L,
            updatedAtEpochMillis = 2000L
        )

        val (parentRecord, components) = LogicalTransferGrouper.buildLogicalGroupHistoryRecord(
            session = session,
            groupKey = groupId,
            groupItems = items,
            nowEpochMillis = 2000L
        )

        assertEquals(TransferStatus.FAILED, parentRecord.status)
        assertFalse(parentRecord.isChecksumVerified)
        assertFalse(parentRecord.isCompleteInstallablePackage)
        assertEquals(4, parentRecord.componentCount)
        assertEquals(2, parentRecord.completedComponentCount)
        assertEquals(4, components.size)
        assertEquals(2, components.count { it.isChecksumVerified })
    }

    @Test
    fun `legacy pre-v5 flat split history rows and shareflow_app_manifest json unify into ONE logical card`() {
        val legacyRecords = listOf(
            TransferRecord(
                id = "r1",
                sessionId = "sess-old",
                fileName = "Telegram_v10.5_split_apk/base.apk",
                mimeType = "application/vnd.android.package-archive",
                fileType = TransferFileType.APK,
                fileSizeBytes = 20_000L,
                bytesTransferred = 20_000L,
                direction = TransferDirection.RECEIVED,
                status = TransferStatus.COMPLETED_VERIFIED,
                peerDeviceId = "p1",
                peerDeviceName = "Galaxy",
                localUri = "file:///tmp/Telegram_v10.5_split_apk/base.apk",
                sha256Checksum = "a".repeat(64),
                isChecksumVerified = true,
                startedAtEpochMillis = 1000L,
                completedAtEpochMillis = 2000L
            ),
            TransferRecord(
                id = "r2",
                sessionId = "sess-old",
                fileName = "Telegram_v10.5_split_apk/split_config.arm64_v8a.apk",
                mimeType = "application/vnd.android.package-archive",
                fileType = TransferFileType.APK,
                fileSizeBytes = 12_000L,
                bytesTransferred = 12_000L,
                direction = TransferDirection.RECEIVED,
                status = TransferStatus.COMPLETED_VERIFIED,
                peerDeviceId = "p1",
                peerDeviceName = "Galaxy",
                localUri = "file:///tmp/Telegram_v10.5_split_apk/split_config.arm64_v8a.apk",
                sha256Checksum = "b".repeat(64),
                isChecksumVerified = true,
                startedAtEpochMillis = 1005L,
                completedAtEpochMillis = 2005L
            ),
            TransferRecord(
                id = "r3",
                sessionId = "sess-old",
                fileName = "Telegram_v10.5_split_apk/shareflow_app_manifest.json",
                mimeType = "application/json",
                fileType = TransferFileType.OTHER,
                fileSizeBytes = 400L,
                bytesTransferred = 400L,
                direction = TransferDirection.RECEIVED,
                status = TransferStatus.COMPLETED_VERIFIED,
                peerDeviceId = "p1",
                peerDeviceName = "Galaxy",
                localUri = "file:///tmp/Telegram_v10.5_split_apk/shareflow_app_manifest.json",
                sha256Checksum = "c".repeat(64),
                isChecksumVerified = true,
                startedAtEpochMillis = 1006L,
                completedAtEpochMillis = 2006L
            )
        )

        assertTrue(TransferDisplayPresentation.isHiddenInternalArtifact("shareflow_app_manifest.json"))
        assertTrue(TransferDisplayPresentation.isHiddenInternalArtifact("shareflow_apk_bundle.json"))

        val unified = LogicalTransferGrouper.unifyHistoryRecordsForDisplay(legacyRecords)
        assertEquals(1, unified.size)
        val appCard = unified.single()
        assertEquals(LogicalTransferType.APPLICATION_PACKAGE, appCard.logicalTransferType)
        assertEquals("Telegram", appCard.resolvedDisplayName)
        assertEquals(32_000L, appCard.fileSizeBytes)
        assertEquals(2, appCard.componentCount)
        assertEquals(2, appCard.components.size)
        assertTrue(appCard.isCompleteInstallablePackage)
    }

    @Test
    fun `end-to-end encrypted transfer of 4-component Split APK produces ONE history card on sender and receiver with intact separate APK files and pre-transferred icon`() = runBlocking {
        val bundleDir = tempFolder.newFolder("SuperApp_v3.2_split_apk")
        val baseApk = createZipLikeApk(File(bundleDir, "base.apk"), 180 * 1024, seed = 1L)
        val splitArm = createZipLikeApk(File(bundleDir, "split_config.arm64_v8a.apk"), 140 * 1024, seed = 2L)
        val splitDpi = createZipLikeApk(File(bundleDir, "split_config.xxhdpi.apk"), 96 * 1024, seed = 3L)
        val splitLang = createZipLikeApk(File(bundleDir, "split_config.ar.apk"), 32 * 1024, seed = 4L)
        val manifestFile = File(bundleDir, "shareflow_app_manifest.json").apply {
            writeText("""{"packageName":"com.example.superapp","versionCode":320}""")
        }

        val groupId = ApkMetadataExtractor.buildLogicalGroupId("com.example.superapp", 320L)
        val senderIconPath = extractor.saveReceivedIconBytes("${groupId}_sender_src", createValidPngBytes(64, 64))
        assertNotNull(senderIconPath)

        val expectedDigests = mapOf(
            "base.apk" to sha256Of(baseApk),
            "split_config.arm64_v8a.apk" to sha256Of(splitArm),
            "split_config.xxhdpi.apk" to sha256Of(splitDpi),
            "split_config.ar.apk" to sha256Of(splitLang),
            "shareflow_app_manifest.json" to sha256Of(manifestFile)
        )

        val peer = PeerDevice(
            deviceId = "peer-rx",
            displayName = "Receiver Tab",
            deviceType = DeviceType.TABLET,
            connectionType = ConnectionType.LOCAL_LAN_NSD,
            publicKeyFingerprint = "fp-rx",
            isTrusted = true,
            lastSeenEpochMillis = clock.nowEpochMillis()
        )
        val sessionId = "sess-split-e2e"
        val relPath = "SuperApp_v3.2_split_apk"
        val items = listOf(
            makeSplitItem(sessionId, "i1", baseApk, relPath, expectedDigests["base.apk"]!!, groupId, true, null, senderIconPath),
            makeSplitItem(sessionId, "i2", splitArm, relPath, expectedDigests["split_config.arm64_v8a.apk"]!!, groupId, false, "config.arm64_v8a", senderIconPath),
            makeSplitItem(sessionId, "i3", splitDpi, relPath, expectedDigests["split_config.xxhdpi.apk"]!!, groupId, false, "config.xxhdpi", senderIconPath),
            makeSplitItem(sessionId, "i4", splitLang, relPath, expectedDigests["split_config.ar.apk"]!!, groupId, false, "config.ar", senderIconPath),
            TransferItem(
                itemId = "i5",
                sessionId = sessionId,
                fileName = manifestFile.name,
                relativePath = relPath,
                mimeType = "application/json",
                fileType = TransferFileType.OTHER,
                fileSizeBytes = manifestFile.length(),
                expectedSha256 = expectedDigests["shareflow_app_manifest.json"]!!,
                sourceUri = Uri.fromFile(manifestFile).toString(),
                state = TransferState.PENDING,
                logicalGroupId = groupId,
                packageName = "com.example.superapp",
                appName = "SuperApp",
                versionName = "3.2.0",
                versionCode = 320L,
                isBaseApk = false,
                expectedComponentCount = 4,
                iconCachePath = senderIconPath
            )
        )

        val session = TransferSession(
            sessionId = sessionId,
            peer = peer,
            direction = TransferDirection.SENT,
            state = TransferState.PENDING,
            transferItems = items,
            chunkSizeBytes = 64 * 1024,
            createdAtEpochMillis = clock.nowEpochMillis(),
            updatedAtEpochMillis = clock.nowEpochMillis()
        )
        senderRepo.saveSession(session)

        val dataSource = AndroidTransferDataSource(context)
        val chunkProcessor = ChunkProcessor(dataSource, FixedStorageChecker(1_000_000_000L))
        val verifier = TransferVerifier(Sha256ChecksumVerifier(), dataSource)
        val recovery = TransferRecoveryManager(receiverRepo, dataSource, verifier, chunkProcessor, clock)

        val sender = TransferSender(chunkProcessor, verifier, senderRepo, clock, apkMetadataExtractor = extractor)
        val receiver = TransferReceiver(chunkProcessor, verifier, recovery, receiverRepo, clock, apkMetadataExtractor = extractor)
        val receiveRoot = tempFolder.newFolder("rx_split_root")
        val transferConfig = TransferConfig(chunkSizeBytes = 64 * 1024)

        val (senderCh, receiverCh) = openLoopbackPair()
        try {
            val rxJob = CoroutineScope(Dispatchers.IO).async {
                receiver.receiveNextSession(
                    channel = receiverCh,
                    destinationRoot = receiveRoot,
                    config = transferConfig,
                    offerApprovalCallback = { offer ->
                        // Offer must already persist the pre-transferred app icon BEFORE chunks stream
                        assertTrue(offer.items.any { !it.iconCachePath.isNullOrBlank() && File(it.iconCachePath!!).exists() })
                        true
                    },
                    progressListener = {}
                )
            }
            val txJob = CoroutineScope(Dispatchers.IO).async {
                sender.sendSession(
                    channel = senderCh,
                    initialSession = session,
                    config = transferConfig,
                    progressListener = {}
                )
            }

            val txRes = txJob.await()
            val rxRes = rxJob.await()
            assertTrue("Sender failed: $txRes", txRes is AppResult.Success<*>)
            assertTrue("Receiver failed: $rxRes", rxRes is AppResult.Success<*>)

            // Verify EXACTLY ONE unified history card on sender AND ONE on receiver!
            val senderHistory = senderHistoryRepo.observeAllRecords().first()
            val receiverHistory = receiverHistoryRepo.observeAllRecords().first()

            assertEquals("Sender must persist exactly 1 unified parent record", 1, senderHistory.size)
            assertEquals("Receiver must persist exactly 1 unified parent record", 1, receiverHistory.size)

            val rxCard = receiverHistory.single()
            assertEquals(LogicalTransferType.APPLICATION_PACKAGE, rxCard.logicalTransferType)
            assertEquals("SuperApp", rxCard.resolvedDisplayName)
            assertEquals("com.example.superapp", rxCard.packageName)
            assertEquals("3.2.0", rxCard.versionName)
            assertEquals(320L, rxCard.versionCode)
            assertEquals(TransferStatus.COMPLETED_VERIFIED, rxCard.status)
            assertTrue(rxCard.isChecksumVerified)
            assertTrue(rxCard.isCompleteInstallablePackage)
            assertEquals(4, rxCard.componentCount)
            assertEquals(4, rxCard.completedComponentCount)
            assertEquals(4, rxCard.components.size)
            assertNotNull("Receiver must persist pre-transferred app icon", rxCard.iconCachePath)
            assertTrue(File(rxCard.iconCachePath!!).exists())

            // Verify all 4 Split APK files remain separate, unmerged, and byte-identical on disk
            val expectedCombinedSize = baseApk.length() + splitArm.length() + splitDpi.length() + splitLang.length()
            assertEquals(expectedCombinedSize, rxCard.fileSizeBytes)

            val rxBundleDir = File(receiveRoot, relPath)
            listOf("base.apk", "split_config.arm64_v8a.apk", "split_config.xxhdpi.apk", "split_config.ar.apk").forEach { name ->
                val receivedFile = File(rxBundleDir, name)
                assertTrue("Component $name must exist separately on disk", receivedFile.exists())
                assertEquals(expectedDigests[name], sha256Of(receivedFile))
            }
            assertTrue("Internal manifest must exist on disk for PackageInstaller", File(rxBundleDir, "shareflow_app_manifest.json").exists())
        } finally {
            runCatching { senderCh.close() }
            runCatching { receiverCh.close() }
        }
    }

    private fun makeSplitItem(
        sessionId: String,
        itemId: String,
        file: File,
        relPath: String,
        sha256: String,
        groupId: String,
        isBase: Boolean,
        splitName: String?,
        iconPath: String?
    ): TransferItem = TransferItem(
        itemId = itemId,
        sessionId = sessionId,
        fileName = file.name,
        relativePath = relPath,
        mimeType = "application/vnd.android.package-archive",
        fileType = TransferFileType.APK,
        fileSizeBytes = file.length(),
        expectedSha256 = sha256,
        sourceUri = Uri.fromFile(file).toString(),
        state = TransferState.PENDING,
        logicalGroupId = groupId,
        packageName = "com.example.superapp",
        appName = "SuperApp",
        versionName = "3.2.0",
        versionCode = 320L,
        isBaseApk = isBase,
        splitName = splitName,
        expectedComponentCount = 4,
        iconCachePath = iconPath
    )

    private fun createZipLikeApk(target: File, payloadBytes: Int, seed: Long): File {
        val random = Random(seed)
        val data = ByteArray(payloadBytes).also { random.nextBytes(it) }
        ZipOutputStream(FileOutputStream(target)).use { zos ->
            zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zos.write("manifest-$seed".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("classes.dex"))
            zos.write(data)
            zos.closeEntry()
        }
        return target
    }

    private fun createValidPngBytes(w: Int, h: Int): ByteArray {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(0xFFE94F37.toInt())
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 90, baos)
        bmp.recycle()
        return baos.toByteArray()
    }

    private fun sha256Of(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            var r = input.read(buf)
            while (r != -1) {
                md.update(buf, 0, r)
                r = input.read(buf)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private suspend fun openLoopbackPair(): Pair<EncryptedPeerChannel, EncryptedPeerChannel> {
        val senderId = AndroidDeviceIdentityManager(preferAndroidKeystore = false)
        val receiverId = AndroidDeviceIdentityManager(preferAndroidKeystore = false)
        val receiverTokens = PairingTokenManager(clock = clock)
        val senderTokens = PairingTokenManager(clock = clock)
        val rxProto = PeerHandshakeProtocol(receiverId, receiverTokens, ReplayProtectionCache(clock), clock)
        val txProto = PeerHandshakeProtocol(senderId, senderTokens, ReplayProtectionCache(clock), clock)

        val serverSocket = ServerSocket(0, 5, InetAddress.getLoopbackAddress())
        val port = serverSocket.localPort
        val payload = receiverTokens.createPairingPayload(
            localIdentity = receiverId.getLocalIdentity(),
            displayName = "Receiver Tab",
            hostAddress = "127.0.0.1",
            port = port,
            preferredConnectionType = ConnectionType.LOCAL_LAN_NSD
        )

        val serverJob = CoroutineScope(Dispatchers.IO).async {
            val accepted = serverSocket.accept()
            rxProto.performServerHandshake(accepted, "Receiver Tab", true, { _, _ -> false }, { true })
        }
        val clientJob = CoroutineScope(Dispatchers.IO).async {
            val socket = Socket(InetAddress.getLoopbackAddress(), port)
            txProto.performClientHandshake(
                socket = socket,
                localDisplayName = "Sender Phone",
                targetTransport = ConnectionType.LOCAL_LAN_NSD,
                sessionId = payload.sessionId,
                pairingToken = payload.pairingToken,
                expectedServerFingerprint = payload.publicKeyFingerprint
            )
        }
        val rxRes = serverJob.await() as AppResult.Success<EncryptedPeerChannel>
        val txRes = clientJob.await() as AppResult.Success<EncryptedPeerChannel>
        runCatching { serverSocket.close() }
        return txRes.data to rxRes.data
    }
}
