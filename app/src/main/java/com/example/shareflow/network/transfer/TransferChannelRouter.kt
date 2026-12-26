package com.example.shareflow.network.transfer

import com.example.shareflow.core.common.AppError
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.network.security.DecryptedFrame
import com.example.shareflow.network.security.EncryptedPeerChannel
import java.io.Closeable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ClosedSendChannelException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Full-duplex frame demultiplexer & keepalive coordinator for a single [EncryptedPeerChannel].
 *
 * Allows a single authenticated AES-256-GCM TCP connection to perform BOTH sequential (A→B then B→A)
 * AND concurrent (A→B while B→A) file transfers cleanly without reconnecting, socket timeout races,
 * or cross-wired control frames:
 * - One dedicated reader coroutine reads encrypted frames monotonically (`receiveLock`).
 * - Outgoing write operations in [TransferSender] and [TransferReceiver] share `sendLock` safely.
 * - `FRAME_TRANSFER_OFFER_RESPONSE`, `FRAME_TRANSFER_CHUNK_ACK`, and `FRAME_TRANSFER_FILE_VERIFIED`
 *   route directly to the active sender queue.
 * - `FRAME_TRANSFER_OFFER`, `FRAME_TRANSFER_CHUNK`, `FRAME_TRANSFER_FILE_DONE`, and
 *   `FRAME_TRANSFER_SESSION_DONE` route directly to the inbound receiver queue.
 * - `FRAME_TRANSFER_CONTROL` messages route deterministically by encoded `ControlMessage.sessionId`.
 * - `FRAME_PING` / `FRAME_PONG` keepalives are handled transparently without disrupting active sessions.
 */
class TransferChannelRouter(
    val channel: EncryptedPeerChannel,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val keepaliveIntervalMs: Long = DEFAULT_KEEPALIVE_INTERVAL_MS,
    private val inboundQueueCapacity: Int = INBOUND_QUEUE_CAPACITY,
    private val outgoingReplyQueueCapacity: Int = OUTGOING_REPLY_QUEUE_CAPACITY
) : Closeable {

    private val started = AtomicBoolean(false)
    private val closed = AtomicBoolean(false)
    private val lastActivityEpochMs = AtomicLong(System.currentTimeMillis())
    private val terminalError = AtomicReference<AppError?>(null)

    private val outgoingReplyQueue = Channel<DecryptedFrame>(outgoingReplyQueueCapacity.coerceAtLeast(1))
    private val inboundReceiveQueue = Channel<DecryptedFrame>(inboundQueueCapacity.coerceAtLeast(1))

    private val activeOutgoingControlCallbacks =
        ConcurrentHashMap<String, ((TransferWireProtocol.ControlMessage) -> Unit)>()
    private val activeOutgoingSessions = ConcurrentHashMap.newKeySet<String>()
    private val activeIncomingSessions = ConcurrentHashMap.newKeySet<String>()

    private var readerJob: Job? = null
    private var heartbeatJob: Job? = null

    val isOpen: Boolean
        get() = !closed.get() && channel.isOpen

    fun start() {
        if (!started.compareAndSet(false, true)) return
        // Disable blocking read timeouts on the single demultiplexer loop so idle peers and
        // paused sessions do not trigger false SocketTimeoutException disconnections; per-step
        // transfer deadlines are enforced via coroutine timeouts on the routed queues instead.
        channel.setReadTimeout(0)

        readerJob = scope.launch(ioDispatcher) {
            try {
                while (isActive && !closed.get() && channel.isOpen) {
                    val frameRes = channel.receiveEncryptedFrame(
                        maxPlaintextBytes = EncryptedPeerChannel.MAX_OFFER_FRAME_BYTES
                    )
                    if (frameRes is AppResult.Failure) {
                        propagateTerminalFailure(frameRes.error)
                        break
                    }
                    lastActivityEpochMs.set(System.currentTimeMillis())
                    val frame = (frameRes as AppResult.Success).data
                    if (!dispatchFrame(frame)) {
                        break
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                propagateTerminalFailure(
                    AppError.Network("Encrypted peer channel reader terminated", t)
                )
            } finally {
                closed.set(true)
                heartbeatJob?.cancel()
            }
        }

        if (keepaliveIntervalMs > 0L) {
            heartbeatJob = scope.launch(ioDispatcher) {
                try {
                    while (isActive && !closed.get() && channel.isOpen) {
                        delay(keepaliveIntervalMs)
                        if (closed.get() || !channel.isOpen) break
                        val idleMs = System.currentTimeMillis() - lastActivityEpochMs.get()
                        if (idleMs >= keepaliveIntervalMs) {
                            val pingRes = channel.sendEncryptedFrame(
                                EncryptedPeerChannel.FRAME_PING,
                                ByteArray(0)
                            )
                            if (pingRes is AppResult.Failure) {
                                propagateTerminalFailure(pingRes.error)
                                break
                            }
                        }
                    }
                } catch (_: CancellationException) {
                    // Normal shutdown
                }
            }
        }
    }

    fun registerOutgoingSession(
        sessionId: String,
        onControl: ((TransferWireProtocol.ControlMessage) -> Unit)? = null
    ) {
        activeOutgoingSessions.add(sessionId)
        if (onControl != null) {
            activeOutgoingControlCallbacks[sessionId] = onControl
        }
    }

    fun unregisterOutgoingSession(sessionId: String) {
        activeOutgoingSessions.remove(sessionId)
        activeOutgoingControlCallbacks.remove(sessionId)
    }

    fun registerIncomingSession(sessionId: String) {
        activeIncomingSessions.add(sessionId)
    }

    fun unregisterIncomingSession(sessionId: String) {
        activeIncomingSessions.remove(sessionId)
    }

    suspend fun receiveOutgoingReplyFrame(timeoutMillis: Long): AppResult<DecryptedFrame> {
        start()
        return receiveFromQueue(outgoingReplyQueue, timeoutMillis, "Timed out awaiting peer transfer reply")
    }

    suspend fun receiveInboundFrame(timeoutMillis: Long = Long.MAX_VALUE): AppResult<DecryptedFrame> {
        start()
        return receiveFromQueue(inboundReceiveQueue, timeoutMillis, "Timed out awaiting incoming transfer data")
    }

    private suspend fun receiveFromQueue(
        queue: Channel<DecryptedFrame>,
        timeoutMillis: Long,
        timeoutMessage: String
    ): AppResult<DecryptedFrame> {
        val frame: DecryptedFrame? = if (timeoutMillis <= 0L || timeoutMillis == Long.MAX_VALUE) {
            queue.receiveCatching().getOrNull()
        } else {
            withTimeoutOrNull(timeoutMillis) {
                queue.receiveCatching().getOrNull()
            } ?: return AppResult.Failure(AppError.Network(timeoutMessage))
        }
        return if (frame != null) {
            AppResult.Success(frame)
        } else {
            AppResult.Failure(terminalError.get() ?: AppError.Network("Peer connection closed"))
        }
    }

    private suspend fun dispatchFrame(frame: DecryptedFrame): Boolean {
        when (frame.frameType) {
            EncryptedPeerChannel.FRAME_PING -> {
                channel.sendEncryptedFrame(EncryptedPeerChannel.FRAME_PONG, ByteArray(0))
                return true
            }

            EncryptedPeerChannel.FRAME_PONG -> return true

            EncryptedPeerChannel.FRAME_TRANSFER_OFFER_RESPONSE,
            EncryptedPeerChannel.FRAME_TRANSFER_CHUNK_ACK,
            EncryptedPeerChannel.FRAME_TRANSFER_FILE_VERIFIED -> {
                return enqueueOutgoingReply(frame)
            }

            EncryptedPeerChannel.FRAME_TRANSFER_OFFER,
            EncryptedPeerChannel.FRAME_TRANSFER_CHUNK,
            EncryptedPeerChannel.FRAME_TRANSFER_FILE_DONE,
            EncryptedPeerChannel.FRAME_TRANSFER_SESSION_DONE -> {
                return enqueueInboundFrame(frame)
            }

            EncryptedPeerChannel.FRAME_TRANSFER_CONTROL -> {
                val decoded = TransferWireProtocol.decodeControl(frame.payload)
                val ctrl = (decoded as? AppResult.Success)?.data
                return if (ctrl != null) {
                    if (activeOutgoingSessions.contains(ctrl.sessionId)) {
                        activeOutgoingControlCallbacks[ctrl.sessionId]?.invoke(ctrl)
                        enqueueOutgoingReply(frame)
                    } else if (activeIncomingSessions.contains(ctrl.sessionId)) {
                        enqueueInboundFrame(frame)
                    } else if (activeIncomingSessions.isNotEmpty()) {
                        enqueueInboundFrame(frame)
                    } else {
                        enqueueOutgoingReply(frame)
                    }
                } else {
                    enqueueInboundFrame(frame)
                }
            }

            EncryptedPeerChannel.FRAME_DISCONNECT -> {
                val err = AppError.Network("Peer disconnected cleanly")
                propagateTerminalFailure(err)
                return false
            }

            else -> {
                // Unknown control/app extension frame: ignore gracefully on shared channel
                return true
            }
        }
    }

    private suspend fun enqueueInboundFrame(frame: DecryptedFrame): Boolean {
        if (closed.get()) return false
        val fastPath = inboundReceiveQueue.trySend(frame)
        if (fastPath.isSuccess) return true
        if (fastPath.isClosed) return false

        // Unidirectional receive: apply true TCP backpressure so socket reads pause until
        // the receiver drains frames to disk, preventing GC thrashing and OOM crashes.
        if (activeOutgoingSessions.isEmpty()) {
            return try {
                inboundReceiveQueue.send(frame)
                true
            } catch (_: ClosedSendChannelException) {
                false
            }
        }

        // Simultaneous duplex: do not suspend the shared demultiplexer reader indefinitely
        // or outgoing ACK replies could starve and deadlock both peers.
        propagateTerminalFailure(AppError.Network("Inbound transfer queue overflow during duplex transfer"))
        return false
    }

    private suspend fun enqueueOutgoingReply(frame: DecryptedFrame): Boolean {
        if (closed.get()) return false
        val fastPath = outgoingReplyQueue.trySend(frame)
        if (fastPath.isSuccess) return true
        if (fastPath.isClosed) return false

        if (activeIncomingSessions.isEmpty()) {
            return try {
                outgoingReplyQueue.send(frame)
                true
            } catch (_: ClosedSendChannelException) {
                false
            }
        }

        propagateTerminalFailure(AppError.Network("Outgoing reply queue overflow during duplex transfer"))
        return false
    }

    private fun propagateTerminalFailure(error: AppError) {
        if (closed.compareAndSet(false, true)) {
            terminalError.compareAndSet(null, error)
            outgoingReplyQueue.close()
            inboundReceiveQueue.close()
        }
    }

    override fun close() {
        propagateTerminalFailure(AppError.Network("Transfer channel closed"))
        heartbeatJob?.cancel()
        readerJob?.cancel()
    }

    companion object {
        private const val DEFAULT_KEEPALIVE_INTERVAL_MS = 15_000L
        const val INBOUND_QUEUE_CAPACITY = 16
        const val OUTGOING_REPLY_QUEUE_CAPACITY = 64
    }
}
