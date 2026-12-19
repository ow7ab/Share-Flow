package com.example.shareflow.network.transfer

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.core.common.Clock
import com.example.shareflow.core.common.DefaultDispatcherProvider
import com.example.shareflow.core.permissions.PermissionManager
import com.example.shareflow.core.security.Sha256ChecksumVerifier
import com.example.shareflow.data.apps.ApplicationInstallationManager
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
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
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
class BidirectionalTransferAndApkLifecycleTest {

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
        val sRes = server.await()
        val cRes = client.await()
        serverSocket.close()
        assertTrue(sRes is AppResult.Success && cRes is AppResult.Success)
        return (cRes as AppResult.Success).data to (sRes as AppResult.Success).data
    }

    private fun buildEndpoint(repo: TransferRepositoryImpl): Pair<TransferSender, TransferReceiver> {
        val dataSource = AndroidTransferDataSource(context)
        val processor = ChunkProcessor(dataSource, freeStorageChecker)
        val verifier = TransferVerifier(Sha256ChecksumVerifier(), dataSource)
        val sender = TransferSender(
            chunkProcessor = processor,
            verifier = verifier,
            transferRepository = repo,
            clock = clock
        )
        val recovery = TransferRecoveryManager(
            transferRepository = repo,
            dataSource = dataSource,
            verifier = verifier,
            chunkProcessor = processor,
            clock = clock
        )
        val receiver = TransferReceiver(
            chunkProcessor = processor,
            verifier = verifier,
            recoveryManager = recovery,
            transferRepository = repo,
            clock = clock
        )
        return sender to receiver
    }

    private fun createSession(
        sessionId: String,
        peer: PeerDevice,
        file: File,
        chunkSizeBytes: Int
    ): TransferSession {
        val now = clock.nowEpochMillis()
        val item = TransferItem(
            itemId = "${sessionId}_0",
            sessionId = sessionId,
            fileName = file.name,
            relativePath = "",
            mimeType = "application/octet-stream",
            fileType = TransferFileType.DOCUMENT,
            fileSizeBytes = file.length(),
            chunkSizeBytes = chunkSizeBytes,
            totalChunks = ChunkProcessor.calculateTotalChunks(file.length(), chunkSizeBytes),
            sourceUri = Uri.fromFile(file).toString(),
            state = TransferState.PENDING,
            isRecoverable = true,
            startedAtEpochMillis = now
        )
        return TransferSession(
            sessionId = sessionId,
            peer = peer,
            direction = TransferDirection.SENT,
            state = TransferState.PENDING,
            transferItems = listOf(item),
            chunkSizeBytes = chunkSizeBytes,
            isResumable = true,
            createdAtEpochMillis = now,
            updatedAtEpochMillis = now
        )
    }

    @Test
    fun `single encrypted channel supports both sequential and concurrent bidirectional transfers`() = runBlocking {
        val (chanA, chanB) = openPair()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val routerA = TransferChannelRouter(chanA, scope, keepaliveIntervalMs = 200L)
        val routerB = TransferChannelRouter(chanB, scope, keepaliveIntervalMs = 200L)
        routerA.start()
        routerB.start()

        try {
            val (senderA, receiverA) = buildEndpoint(repoA)
            val (senderB, receiverB) = buildEndpoint(repoB)

            val rng = Random(42)
            val dataAB1 = ByteArray(180 * 1024).also { rng.nextBytes(it) }
            val dataBA1 = ByteArray(160 * 1024).also { rng.nextBytes(it) }
            val dataAB2 = ByteArray(140 * 1024).also { rng.nextBytes(it) }
            val dataBA2 = ByteArray(150 * 1024).also { rng.nextBytes(it) }

            val fAB1 = tempFolder.newFile("a_to_b_1.bin").apply { writeBytes(dataAB1) }
            val fBA1 = tempFolder.newFile("b_to_a_1.bin").apply { writeBytes(dataBA1) }
            val fAB2 = tempFolder.newFile("a_to_b_2.bin").apply { writeBytes(dataAB2) }
            val fBA2 = tempFolder.newFile("b_to_a_2.bin").apply { writeBytes(dataBA2) }

            val destA = tempFolder.newFolder("dest_a")
            val destB = tempFolder.newFolder("dest_b")
            val chunkSize = 32 * 1024
            val cfg = TransferConfig(chunkSizeBytes = chunkSize, maxInFlightChunks = 4)

            // 1. Sequential A -> B
            val rxB1 = async { receiverB.receiveNextSession(chanB, destB, cfg, router = routerB) }
            val txA1 = senderA.sendSession(
                chanA,
                createSession("seq_ab", chanA.remotePeer, fAB1, chunkSize),
                cfg,
                router = routerA
            )
            val rxB1Res = rxB1.await()
            assertTrue("Sequential A->B send failed: $txA1", txA1 is AppResult.Success)
            assertTrue("Sequential A->B recv failed: $rxB1Res", rxB1Res is AppResult.Success)
            assertArrayEquals(dataAB1, File(destB, "a_to_b_1.bin").readBytes())

            // 2. Reverse Sequential B -> A on SAME channel without reconnect
            val rxA1 = async { receiverA.receiveNextSession(chanA, destA, cfg, router = routerA) }
            val txB1 = senderB.sendSession(
                chanB,
                createSession("seq_ba", chanB.remotePeer, fBA1, chunkSize),
                cfg,
                router = routerB
            )
            val rxA1Res = rxA1.await()
            assertTrue("Sequential B->A send failed: $txB1", txB1 is AppResult.Success)
            assertTrue("Sequential B->A recv failed: $rxA1Res", rxA1Res is AppResult.Success)
            assertArrayEquals(dataBA1, File(destA, "b_to_a_1.bin").readBytes())

            // 3. Simultaneous full-duplex A <-> B on SAME channel
            val dupRxB = async { receiverB.receiveNextSession(chanB, destB, cfg, router = routerB) }
            val dupRxA = async { receiverA.receiveNextSession(chanA, destA, cfg, router = routerA) }
            val dupTxA = async {
                senderA.sendSession(
                    chanA,
                    createSession("dup_ab", chanA.remotePeer, fAB2, chunkSize),
                    cfg,
                    router = routerA
                )
            }
            val dupTxB = async {
                senderB.sendSession(
                    chanB,
                    createSession("dup_ba", chanB.remotePeer, fBA2, chunkSize),
                    cfg,
                    router = routerB
                )
            }

            assertTrue("Duplex A->B tx failed", dupTxA.await() is AppResult.Success)
            assertTrue("Duplex B->A tx failed", dupTxB.await() is AppResult.Success)
            assertTrue("Duplex B rx failed", dupRxB.await() is AppResult.Success)
            assertTrue("Duplex A rx failed", dupRxA.await() is AppResult.Success)
            assertArrayEquals(dataAB2, File(destB, "a_to_b_2.bin").readBytes())
            assertArrayEquals(dataBA2, File(destA, "b_to_a_2.bin").readBytes())
        } finally {
            routerA.close()
            routerB.close()
            chanA.close()
            chanB.close()
            scope.cancel()
        }
    }

    @Test
    fun `apk install lifecycle deduplicates prompts and preserves host task intent flags`() {
        val pm = PermissionManager(context)
        val manager = ApplicationInstallationManager(
            context = context,
            checksumVerifier = Sha256ChecksumVerifier(),
            permissionManager = pm
        )
        assertTrue(manager.tryConsumeConfirmationLaunch(101))
        assertFalse(manager.tryConsumeConfirmationLaunch(101))
        assertTrue(manager.tryConsumeConfirmationLaunch(102))

        assertTrue(manager.tryConsumeUnknownSourcesPrompt("com.example.demo"))
        assertFalse(manager.tryConsumeUnknownSourcesPrompt("com.example.demo"))

        val inTaskIntent = pm.createManageUnknownSourcesIntent(addNewTaskFlag = false)
        assertEquals(0, inTaskIntent.flags and Intent.FLAG_ACTIVITY_NEW_TASK)

        val newTaskIntent = pm.createManageUnknownSourcesIntent(addNewTaskFlag = true)
        assertTrue((newTaskIntent.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
    }
}
