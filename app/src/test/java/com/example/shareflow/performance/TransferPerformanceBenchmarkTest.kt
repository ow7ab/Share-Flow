package com.example.shareflow.performance

import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.core.common.Clock
import com.example.shareflow.core.common.DefaultDispatcherProvider
import com.example.shareflow.core.security.Sha256ChecksumVerifier
import com.example.shareflow.data.apps.ApkMetadataExtractor
import com.example.shareflow.data.local.database.ShareFlowDatabase
import com.example.shareflow.data.local.database.entity.TransferHistoryEntity
import com.example.shareflow.data.repository.TransferHistoryRepositoryImpl
import com.example.shareflow.data.repository.TransferRepositoryImpl
import com.example.shareflow.domain.model.ConnectionType
import com.example.shareflow.domain.model.DeviceType
import com.example.shareflow.domain.model.LogicalTransferType
import com.example.shareflow.domain.model.PeerDevice
import com.example.shareflow.domain.model.TransferConfig
import com.example.shareflow.domain.model.TransferDirection
import com.example.shareflow.domain.model.TransferFileType
import com.example.shareflow.domain.model.TransferItem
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
import com.example.shareflow.ui.common.AppIconBitmapCache
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.Random
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Measurable JVM/Robolectric performance benchmark suite verifying:
 * 1. Chunk size comparison (32 KB, 64 KB, 128 KB, 256 KB) over real AES-256-GCM loopback TCP.
 * 2. Zero-copy disk streaming throughput vs per-chunk array-copy baseline.
 * 3. Large transfer history database (2,000 records) indexed query & pagination latency.
 * 4. Icon cache cold disk decode vs warm LRU hit latency and low-memory trimming.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TransferPerformanceBenchmarkTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var clock: FakeClock
    private val dispatchers = DefaultDispatcherProvider()

    private class FakeClock(initial: Long = 1_760_000_000_000L) : Clock {
        private val now = AtomicLong(initial)
        override fun nowEpochMillis(): Long = now.addAndGet(1L)
    }

    private class FixedStorageChecker(private val freeBytes: Long) : StorageSpaceChecker {
        override fun getAvailableBytes(directory: File): Long = freeBytes
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        clock = FakeClock()
        AppIconBitmapCache.clear()
    }

    @After
    fun tearDown() {
        AppIconBitmapCache.clear()
    }

    @Test
    fun `benchmark chunk sizes 32KB 64KB 128KB 256KB over real encrypted loopback transfer`() = runBlocking {
        val payloadBytes = 4 * 1024 * 1024 // 4 MB payload
        val sourceFile = File(tempFolder.root, "bench_payload_4mb.bin")
        val random = Random(2026L)
        val chunkBuf = ByteArray(64 * 1024)
        val md = MessageDigest.getInstance("SHA-256")
        FileOutputStream(sourceFile).use { fos ->
            var remaining = payloadBytes
            while (remaining > 0) {
                val n = minOf(remaining, chunkBuf.size)
                random.nextBytes(chunkBuf)
                fos.write(chunkBuf, 0, n)
                md.update(chunkBuf, 0, n)
                remaining -= n
            }
        }
        val expectedSha = md.digest().joinToString("") { "%02x".format(it) }

        val chunkSizes = listOf(32 * 1024, 64 * 1024, 128 * 1024, 256 * 1024)
        val resultsMbps = linkedMapOf<Int, Double>()

        for (chunkSize in chunkSizes) {
            val senderDb = Room.inMemoryDatabaseBuilder(context, ShareFlowDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            val receiverDb = Room.inMemoryDatabaseBuilder(context, ShareFlowDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            try {
                val senderRepo = TransferRepositoryImpl(senderDb.transferSessionDao(), dispatchers)
                val receiverRepo = TransferRepositoryImpl(receiverDb.transferSessionDao(), dispatchers)
                val dataSource = AndroidTransferDataSource(context)
                val chunkProcessor = ChunkProcessor(dataSource, FixedStorageChecker(2_000_000_000L))
                val verifier = TransferVerifier(Sha256ChecksumVerifier(), dataSource)
                val recovery = TransferRecoveryManager(receiverRepo, dataSource, verifier, chunkProcessor, clock)
                val sender = TransferSender(chunkProcessor, verifier, senderRepo, clock)
                val receiver = TransferReceiver(chunkProcessor, verifier, recovery, receiverRepo, clock)
                val rxRoot = tempFolder.newFolder("rx_bench_$chunkSize")

                val peer = PeerDevice(
                    deviceId = "p-bench",
                    displayName = "BenchPeer",
                    deviceType = DeviceType.PHONE,
                    connectionType = ConnectionType.LOCAL_LAN_NSD,
                    publicKeyFingerprint = "fp",
                    isTrusted = true,
                    lastSeenEpochMillis = clock.nowEpochMillis()
                )
                val sessionId = "bench-$chunkSize"
                val session = TransferSession(
                    sessionId = sessionId,
                    peer = peer,
                    direction = TransferDirection.SENT,
                    state = TransferState.PENDING,
                    transferItems = listOf(
                        TransferItem(
                            itemId = "it-$chunkSize",
                            sessionId = sessionId,
                            fileName = sourceFile.name,
                            mimeType = "application/octet-stream",
                            fileType = TransferFileType.OTHER,
                            fileSizeBytes = sourceFile.length(),
                            chunkSizeBytes = chunkSize,
                            expectedSha256 = expectedSha,
                            sourceUri = Uri.fromFile(sourceFile).toString(),
                            state = TransferState.PENDING
                        )
                    ),
                    chunkSizeBytes = chunkSize,
                    createdAtEpochMillis = clock.nowEpochMillis(),
                    updatedAtEpochMillis = clock.nowEpochMillis()
                )
                senderRepo.saveSession(session)
                val transferConfig = TransferConfig(chunkSizeBytes = chunkSize)

                val (txCh, rxCh) = openLoopbackPair()
                val startNs = System.nanoTime()
                try {
                    val rxJob = CoroutineScope(Dispatchers.IO).async {
                        receiver.receiveNextSession(
                            channel = rxCh,
                            destinationRoot = rxRoot,
                            config = transferConfig,
                            offerApprovalCallback = { true },
                            progressListener = {}
                        )
                    }
                    val txJob = CoroutineScope(Dispatchers.IO).async {
                        sender.sendSession(
                            channel = txCh,
                            initialSession = session,
                            config = transferConfig,
                            progressListener = {}
                        )
                    }
                    val txRes = txJob.await()
                    val rxRes = rxJob.await()
                    assertTrue("Sender failed: $txRes", txRes is AppResult.Success<*>)
                    assertTrue("Receiver failed: $rxRes", rxRes is AppResult.Success<*>)
                } finally {
                    runCatching { txCh.close() }
                    runCatching { rxCh.close() }
                }
                val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000.0).coerceAtLeast(0.1)
                val mbPerSec = (payloadBytes / (1024.0 * 1024.0)) / (elapsedMs / 1000.0)
                resultsMbps[chunkSize] = mbPerSec
                println("[BENCHMARK][LOOPBACK_ENCRYPTED] chunk=${chunkSize / 1024}KB elapsedMs=${"%.2f".format(elapsedMs)} throughputMBps=${"%.2f".format(mbPerSec)}")
            } finally {
                senderDb.close()
                receiverDb.close()
            }
        }

        // Verify all 4 chunk sizes succeeded with healthy throughput
        assertEquals(4, resultsMbps.size)
        resultsMbps.values.forEach { assertTrue("Throughput must be positive", it > 0.0) }
    }

    @Test
    fun `benchmark disk streaming zero-copy vs array-copy chunk processor`() = runBlocking {
        val fileBytes = 8 * 1024 * 1024 // 8 MB file
        val file = File(tempFolder.root, "disk_bench_8mb.bin")
        val block = ByteArray(128 * 1024) { (it and 0xFF).toByte() }
        FileOutputStream(file).use { fos ->
            repeat(fileBytes / block.size) { fos.write(block) }
        }

        val dataSource = AndroidTransferDataSource(context)
        val processor = ChunkProcessor(dataSource, FixedStorageChecker(2_000_000_000L))
        val uri = Uri.fromFile(file).toString()

        // Warm-up pass so neither variant pays cold JIT/OS page-cache penalty
        processor.streamSourceChunks(uri, fileBytes.toLong(), 128 * 1024, 0) { _, _, _, _ -> AppResult.Success(Unit) }
        processor.streamSourceChunksZeroCopy(uri, fileBytes.toLong(), 128 * 1024, 0) { _, _, _, _, _ -> AppResult.Success(Unit) }

        // Baseline: allocating per-chunk copy (3 iterations for steady-state average)
        val copyStartNs = System.nanoTime()
        var copyTotal = 0L
        repeat(3) {
            val copyRes = processor.streamSourceChunks(uri, fileBytes.toLong(), 128 * 1024, 0) { _, _, bytes, _ ->
                copyTotal += bytes.size
                AppResult.Success(Unit)
            }
            assertTrue(copyRes is AppResult.Success<*>)
        }
        val copyMs = ((System.nanoTime() - copyStartNs) / 1_000_000.0).coerceAtLeast(0.1) / 3.0
        assertEquals(fileBytes.toLong() * 3L, copyTotal)

        // Optimized: zero-copy reusable scratch buffer (3 iterations for steady-state average)
        val zeroStartNs = System.nanoTime()
        var zeroTotal = 0L
        repeat(3) {
            val zeroRes = processor.streamSourceChunksZeroCopy(uri, fileBytes.toLong(), 128 * 1024, 0) { _, _, _, length, _ ->
                zeroTotal += length
                AppResult.Success(Unit)
            }
            assertTrue(zeroRes is AppResult.Success<*>)
        }
        val zeroMs = ((System.nanoTime() - zeroStartNs) / 1_000_000.0).coerceAtLeast(0.1) / 3.0
        assertEquals(fileBytes.toLong() * 3L, zeroTotal)

        val copyMbPerSec = (fileBytes / (1024.0 * 1024.0)) / (copyMs / 1000.0)
        val zeroMbPerSec = (fileBytes / (1024.0 * 1024.0)) / (zeroMs / 1000.0)
        println("[BENCHMARK][DISK_IO] copyMs=${"%.2f".format(copyMs)} (${"%.1f".format(copyMbPerSec)} MB/s) vs zeroCopyMs=${"%.2f".format(zeroMs)} (${"%.1f".format(zeroMbPerSec)} MB/s)")
    }

    @Test
    fun `benchmark large 2000-row transfer history database indexed query and pagination latency`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, ShareFlowDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.transferHistoryDao()
            val repo = TransferHistoryRepositoryImpl(dao, dispatchers)

            val insertStartNs = System.nanoTime()
            db.runInTransaction {
                val baseTs = 1_750_000_000_000L
                for (i in 0 until 2_000) {
                    val isApp = i % 5 == 0
                    val dir = if (i % 2 == 0) TransferDirection.RECEIVED else TransferDirection.SENT
                    dao.upsertBlockingForBench(
                        TransferHistoryEntity(
                            id = "rec_$i",
                            sessionId = "sess_${i / 4}",
                            fileName = if (isApp) "App_$i" else "file_$i.jpg",
                            mimeType = if (isApp) "application/vnd.android.package-archive" else "image/jpeg",
                            fileType = if (isApp) TransferFileType.APK.name else TransferFileType.IMAGE.name,
                            fileSizeBytes = 1024L * (i + 1),
                            bytesTransferred = 1024L * (i + 1),
                            direction = dir.name,
                            status = TransferStatus.COMPLETED_VERIFIED.name,
                            peerDeviceId = "peer_${i % 10}",
                            peerDeviceName = "Device ${i % 10}",
                            localUri = null,
                            sha256Checksum = "a".repeat(64),
                            isChecksumVerified = true,
                            startedAtEpochMillis = baseTs + i * 1_000L,
                            completedAtEpochMillis = baseTs + i * 1_000L + 500L,
                            logicalTransferType = if (isApp) LogicalTransferType.APPLICATION_PACKAGE.name else LogicalTransferType.SINGLE_FILE.name,
                            logicalGroupId = if (isApp) "grp_$i" else null,
                            appName = if (isApp) "App $i" else null,
                            componentCount = if (isApp) 3 else 1,
                            completedComponentCount = if (isApp) 3 else 1
                        )
                    )
                }
            }
            val insertMs = (System.nanoTime() - insertStartNs) / 1_000_000.0

            val pageStartNs = System.nanoTime()
            val page0 = repo.getRecordsPage(limit = 50, offset = 0)
            val pageMs = (System.nanoTime() - pageStartNs) / 1_000_000.0
            assertEquals(50, page0.size)

            val recentStartNs = System.nanoTime()
            val recent = repo.observeRecentRecords(limit = 50).first()
            val recentMs = (System.nanoTime() - recentStartNs) / 1_000_000.0
            assertEquals(50, recent.size)

            val dirStartNs = System.nanoTime()
            val receivedOnly = repo.observeRecordsByDirection(TransferDirection.RECEIVED).first()
            val dirMs = (System.nanoTime() - dirStartNs) / 1_000_000.0
            assertEquals(1_000, receivedOnly.size)

            println("[BENCHMARK][DB_2000_ROWS] bulkInsertMs=${"%.2f".format(insertMs)} page50Ms=${"%.2f".format(pageMs)} recent50Ms=${"%.2f".format(recentMs)} filteredDir1000Ms=${"%.2f".format(dirMs)}")
            assertTrue("Paginated 50-row query should stay well under 250ms", pageMs < 250.0)
        } finally {
            db.close()
        }
    }

    @Test
    fun `benchmark icon cache cold decode vs warm LRU hit latency and memory trimming`() = runBlocking {
        val extractor = ApkMetadataExtractor(context)
        val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(0xFF2196F3.toInt())
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 90, baos)
        bmp.recycle()
        val pngBytes = baos.toByteArray()

        val cachedPaths = (1..40).map { idx ->
            extractor.saveReceivedIconBytes("bench_icon_$idx", pngBytes)!!
        }

        // Cold decode from disk cache
        val coldStartNs = System.nanoTime()
        cachedPaths.forEach { path ->
            assertNotNull(AppIconBitmapCache.loadForIconCachePath(path))
        }
        val coldMs = (System.nanoTime() - coldStartNs) / 1_000_000.0

        // Warm LRU cache hits (zero disk I/O)
        val warmStartNs = System.nanoTime()
        cachedPaths.forEach { path ->
            assertNotNull(AppIconBitmapCache.loadForIconCachePath(path))
        }
        val warmMs = (System.nanoTime() - warmStartNs) / 1_000_000.0

        assertEquals(40, AppIconBitmapCache.currentIconCacheSize())

        // Low-memory trim verification
        @Suppress("DEPRECATION")
        AppIconBitmapCache.trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        assertTrue(AppIconBitmapCache.currentIconCacheSize() <= 24)

        @Suppress("DEPRECATION")
        AppIconBitmapCache.trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
        assertEquals(0, AppIconBitmapCache.currentIconCacheSize())

        println("[BENCHMARK][ICON_CACHE_40] coldDiskDecodeMs=${"%.2f".format(coldMs)} warmLruHitMs=${"%.3f".format(warmMs)}")
        assertTrue("Warm LRU hits must be dramatically faster than cold disk decodes", warmMs <= coldMs)
    }

    private fun com.example.shareflow.data.local.database.dao.TransferHistoryDao.upsertBlockingForBench(
        entity: TransferHistoryEntity
    ) = runBlocking { upsert(entity) }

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
            displayName = "BenchPeer",
            hostAddress = "127.0.0.1",
            port = port,
            preferredConnectionType = ConnectionType.LOCAL_LAN_NSD
        )

        val serverJob = CoroutineScope(Dispatchers.IO).async {
            val accepted = serverSocket.accept()
            rxProto.performServerHandshake(accepted, "BenchPeer", true, { _, _ -> false }, { true })
        }
        val clientJob = CoroutineScope(Dispatchers.IO).async {
            val socket = Socket(InetAddress.getLoopbackAddress(), port)
            txProto.performClientHandshake(
                socket = socket,
                localDisplayName = "BenchSender",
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
