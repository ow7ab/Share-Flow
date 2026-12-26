package com.example.shareflow.network.transfer

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.shareflow.core.common.AppError
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.core.common.Clock
import com.example.shareflow.core.common.DefaultDispatcherProvider
import com.example.shareflow.core.security.Sha256ChecksumVerifier
import com.example.shareflow.data.local.database.ShareFlowDatabase
import com.example.shareflow.data.repository.TransferRepositoryImpl
import com.example.shareflow.domain.model.ConnectionType
import com.example.shareflow.domain.model.PeerDevice
import com.example.shareflow.domain.model.TransferConfig
import com.example.shareflow.domain.model.TransferDirection
import com.example.shareflow.domain.model.TransferFileType
import com.example.shareflow.domain.model.TransferItem
import com.example.shareflow.domain.model.TransferSession
import com.example.shareflow.domain.model.TransferState
import com.example.shareflow.network.security.AndroidDeviceIdentityManager
import com.example.shareflow.network.security.EncryptedPeerChannel
import com.example.shareflow.network.security.PairingTokenManager
import com.example.shareflow.network.security.PeerHandshakeProtocol
import com.example.shareflow.network.security.ReplayProtectionCache
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Random
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class ReceiveStabilityAndBackpressureTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var dbA: ShareFlowDatabase
    private lateinit var dbB: ShareFlowDatabase
    private lateinit var repoA: TransferRepositoryImpl
    private lateinit var repoB: TransferRepositoryImpl
    private lateinit var idA: AndroidDeviceIdentityManager
    private lateinit var idB: AndroidDeviceIdentityManager
    private val dispatchers = DefaultDispatcherProvider()
    private val clock = object : Clock {
        private val now = AtomicLong(1_750_000_000_000L)
        override fun nowEpochMillis(): Long = now.addAndGet(5L)
    }

    private val freeStorageChecker = object : StorageSpaceChecker {
        override fun getAvailableBytes(directory: File): Long = 512L * 1024L * 1024L
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dbA = Room.inMemoryDatabaseBuilder(context, ShareFlowDatabase::class.java)
            .allowMainThreadQueries().build()
        dbB = Room.inMemoryDatabaseBuilder(context, ShareFlowDatabase::class.java)
            .allowMainThreadQueries().build()
        repoA = TransferRepositoryImpl(dbA.transferSessionDao(), dispatchers)
        repoB = TransferRepositoryImpl(dbB.transferSessionDao(), dispatchers)
        idA = AndroidDeviceIdentityManager(preferAndroidKeystore = false)
        idB = AndroidDeviceIdentityManager(preferAndroidKeystore = false)
    }

    @After
    fun tearDown() {
        dbA.close()
        dbB.close()
    }

    private suspend fun openPair(): Pair<EncryptedPeerChannel, EncryptedPeerChannel> {
        val tokens = PairingTokenManager(clock = clock)
        val protoA = PeerHandshakeProtocol(idA, tokens, ReplayProtectionCache(clock = clock), clock)
        val protoB = PeerHandshakeProtocol(idB, tokens, ReplayProtectionCache(clock = clock), clock)

        val serverSocket = ServerSocket(0, 5, InetAddress.getLoopbackAddress())
        val payload = tokens.createPairingPayload(
            localIdentity = idB.getLocalIdentity(),
            displayName = "Peer B",
            hostAddress = "127.0.0.1",
            port = serverSocket.localPort,
            preferredConnectionType = ConnectionType.LOCAL_LAN_NSD
        )
        val server = CoroutineScope(Dispatchers.IO).async {
            protoB.performServerHandshake(
                socket = serverSocket.accept(),
                localDisplayName = "Peer B",
                requirePairingToken = true,
                trustedLookup = { _, _ -> false },
                approvalCallback = { true }
            )
        }
        val client = CoroutineScope(Dispatchers.IO).async {
            protoA.performClientHandshake(
                socket = Socket(InetAddress.getLoopbackAddress(), serverSocket.localPort),
                localDisplayName = "Peer A",
                targetTransport = ConnectionType.LOCAL_LAN_NSD,
                sessionId = payload.sessionId,
                pairingToken = payload.pairingToken,
                expectedServerFingerprint = payload.publicKeyFingerprint
            )
        }
        val cRes = client.await()
        val sRes = server.await()
        serverSocket.close()
        assertTrue("Client handshake failed: $cRes", cRes is AppResult.Success)
        assertTrue("Server handshake failed: $sRes", sRes is AppResult.Success)
        return (cRes as AppResult.Success).data to (sRes as AppResult.Success).data
    }

    @Test
    fun `encrypted channel rejects oversized non-offer frames before allocating 8MB buffer`() = runBlocking {
        val (chanA, chanB) = openPair()
        try {
            assertEquals(
                EncryptedPeerChannel.MAX_OFFER_FRAME_BYTES,
                EncryptedPeerChannel.maxPlaintextBytesForFrameType(EncryptedPeerChannel.FRAME_TRANSFER_OFFER)
            )
            assertEquals(
                EncryptedPeerChannel.MAX_CHUNK_FRAME_BYTES,
                EncryptedPeerChannel.maxPlaintextBytesForFrameType(EncryptedPeerChannel.FRAME_TRANSFER_CHUNK)
            )
            assertEquals(
                EncryptedPeerChannel.MAX_CONTROL_FRAME_BYTES,
                EncryptedPeerChannel.maxPlaintextBytesForFrameType(EncryptedPeerChannel.FRAME_TRANSFER_CHUNK_ACK)
            )
            assertEquals(
                EncryptedPeerChannel.MAX_CONTROL_FRAME_BYTES,
                EncryptedPeerChannel.maxPlaintextBytesForFrameType(EncryptedPeerChannel.FRAME_TRANSFER_CONTROL)
            )

            val oversizedChunkAck = ByteArray(EncryptedPeerChannel.MAX_CONTROL_FRAME_BYTES + 128)
            val sendRes = chanA.sendEncryptedFrame(EncryptedPeerChannel.FRAME_TRANSFER_CHUNK_ACK, oversizedChunkAck)
            assertTrue("Expected test send to succeed: $sendRes", sendRes is AppResult.Success)

            val recvRes = chanB.receiveEncryptedFrame(
                maxPlaintextBytes = EncryptedPeerChannel.MAX_OFFER_FRAME_BYTES
            )
            assertTrue("Oversized ACK frame must be rejected: $recvRes", recvRes is AppResult.Failure)
            assertTrue((recvRes as AppResult.Failure).error is AppError.Security)
        } finally {
            chanA.close()
            chanB.close()
        }
    }

    @Test
    fun `channel router bounds inbound queue with backpressure and delivers all frames in order`() = runBlocking {
        val (chanA, chanB) = openPair()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val routerB = TransferChannelRouter(
            channel = chanB,
            scope = scope,
            keepaliveIntervalMs = 0L,
            inboundQueueCapacity = 2,
            outgoingReplyQueueCapacity = 4
        )
        routerB.start()
        try {
            val totalFrames = 10
            val senderJob = async(Dispatchers.IO) {
                for (i in 0 until totalFrames) {
                    val payload = byteArrayOf(i.toByte(), (i * 3).toByte())
                    val res = chanA.sendEncryptedFrame(EncryptedPeerChannel.FRAME_TRANSFER_CHUNK, payload)
                    assertTrue("Failed sending frame $i: $res", res is AppResult.Success)
                }
                chanA.sendEncryptedFrame(EncryptedPeerChannel.FRAME_DISCONNECT, ByteArray(0))
            }

            // Delay draining to force backpressure on the bounded queue (capacity = 2)
            delay(80L)
            val receivedIndices = mutableListOf<Int>()
            for (i in 0 until totalFrames) {
                val frameRes = routerB.receiveInboundFrame(timeoutMillis = 5_000L)
                assertTrue("Expected frame $i but got $frameRes", frameRes is AppResult.Success)
                val data = (frameRes as AppResult.Success).data.payload
                receivedIndices.add(data[0].toInt())
                assertEquals((i * 3).toByte(), data[1])
            }
            senderJob.await()
            assertEquals((0 until totalFrames).toList(), receivedIndices)

            // Terminal failure must still be delivered even after a previously full bounded queue
            val terminalRes = routerB.receiveInboundFrame(timeoutMillis = 2_000L)
            assertTrue("Expected terminal disconnect failure: $terminalRes", terminalRes is AppResult.Failure)
            assertTrue((terminalRes as AppResult.Failure).error is AppError.Network)
        } finally {
            routerB.close()
            chanA.close()
            chanB.close()
            scope.cancel()
        }
    }

    @Test
    fun `receiver coalesces onFilePublished and keeps session active until SESSION_DONE`() = runBlocking {
        val (chanA, chanB) = openPair()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val routerA = TransferChannelRouter(chanA, scope, keepaliveIntervalMs = 0L)
        val routerB = TransferChannelRouter(chanB, scope, keepaliveIntervalMs = 0L)
        routerA.start()
        routerB.start()

        val publishCalls = AtomicInteger(0)
        val observedStates = CopyOnWriteArrayList<TransferState>()

        try {
            val dataSource = AndroidTransferDataSource(context)
            val processor = ChunkProcessor(dataSource, freeStorageChecker)
            val verifier = TransferVerifier(Sha256ChecksumVerifier(), dataSource)
            val recoveryB = TransferRecoveryManager(
                transferRepository = repoB,
                dataSource = dataSource,
                verifier = verifier,
                chunkProcessor = processor,
                clock = clock
            )

            val sender = TransferSender(
                chunkProcessor = processor,
                verifier = verifier,
                transferRepository = repoA,
                clock = clock
            )
            val receiver = TransferReceiver(
                chunkProcessor = processor,
                verifier = verifier,
                recoveryManager = recoveryB,
                transferRepository = repoB,
                clock = clock,
                onFilePublished = { publishCalls.incrementAndGet() }
            )

            val rng = Random(123)
            val fileCount = 5
            val chunkSize = 32 * 1024
            val files = (0 until fileCount).map { idx ->
                val data = ByteArray(10 * 1024 + idx * 1024).also { rng.nextBytes(it) }
                val file = tempFolder.newFile("batch_$idx.bin").apply { writeBytes(data) }
                file to data
            }
            val now = clock.nowEpochMillis()
            val items = files.mapIndexed { idx, (file, _) ->
                TransferItem(
                    itemId = "item_$idx",
                    sessionId = "batch_session",
                    fileName = file.name,
                    relativePath = "",
                    mimeType = "application/octet-stream",
                    fileType = TransferFileType.DOCUMENT,
                    fileSizeBytes = file.length(),
                    chunkSizeBytes = chunkSize,
                    totalChunks = ChunkProcessor.calculateTotalChunks(file.length(), chunkSize),
                    sourceUri = Uri.fromFile(file).toString(),
                    state = TransferState.PENDING,
                    isRecoverable = true,
                    startedAtEpochMillis = now
                )
            }
            val session = TransferSession(
                sessionId = "batch_session",
                peer = chanA.remotePeer,
                direction = TransferDirection.SENT,
                state = TransferState.PENDING,
                transferItems = items,
                chunkSizeBytes = chunkSize,
                isResumable = true,
                createdAtEpochMillis = now,
                updatedAtEpochMillis = now
            )

            val destB = tempFolder.newFolder("dest_batch")
            val cfg = TransferConfig(chunkSizeBytes = chunkSize, maxInFlightChunks = 2)

            val rxJob = async {
                receiver.receiveNextSession(
                    channel = chanB,
                    destinationRoot = destB,
                    config = cfg,
                    router = routerB
                ) { updated ->
                    observedStates.add(updated.state)
                }
            }
            val txRes = sender.sendSession(chanA, session, cfg, router = routerA)
            val rxRes = rxJob.await()

            assertTrue("Send failed: $txRes", txRes is AppResult.Success)
            assertTrue("Receive failed: $rxRes", rxRes is AppResult.Success)

            // All files must arrive byte-for-byte identical
            files.forEach { (src, expectedBytes) ->
                assertArrayEquals(expectedBytes, File(destB, src.name).readBytes())
            }

            // 5 rapid files within <2s must coalesce onFilePublished to 2 calls (initial + flush), not 5
            assertTrue(
                "Expected coalesced onFilePublished calls (<$fileCount) and >=1, got ${publishCalls.get()}",
                publishCalls.get() in 1 until fileCount
            )

            // Session must only transition to COMPLETED once at SESSION_DONE
            val completedCount = observedStates.count { it == TransferState.COMPLETED }
            assertEquals("Session should emit COMPLETED exactly once, saw: $observedStates", 1, completedCount)
            assertEquals(TransferState.COMPLETED, observedStates.last())
            assertFalse(
                "COMPLETED must not appear before the final session update: $observedStates",
                observedStates.dropLast(1).contains(TransferState.COMPLETED)
            )
        } finally {
            routerA.close()
            routerB.close()
            chanA.close()
            chanB.close()
            scope.cancel()
        }
    }
}
