package com.example.shareflow.network.transfer

import com.example.shareflow.core.common.AppError
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.network.security.DecryptedFrame
import com.example.shareflow.network.security.EncryptedPeerChannel
import java.io.Closeable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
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
    private val keepaliveIntervalMs: Long = DEFAULT_KEEPALIVE_INTERVAL_MS
) : Closeable {

    private sealed interface RoutedItem {
        data class Frame(val frame: DecryptedFrame) : RoutedItem
        data class Failure(val error: AppError) : RoutedItem
    }

    private val started = AtomicBoolean(false)
    private val closed = AtomicBoolean(false)
    private val lastActivityEpochMs = AtomicLong(System.currentTimeMillis())

    private val outgoingReplyQueue = Channel<RoutedItem>(Channel.UNLIMITED)
    private val inboundReceiveQueue = Channel<RoutedItem>(Channel.UNLIMITED)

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
        queue: Channel<RoutedItem>,
        timeoutMillis: Long,
        timeoutMessage: String
    ): AppResult<DecryptedFrame> {
        val item: RoutedItem? = if (timeoutMillis <= 0L || timeoutMillis == Long.MAX_VALUE) {
            queue.receiveCatching().getOrNull()
        } else {
            withTimeoutOrNull(timeoutMillis) {
                queue.receiveCatching().getOrNull()
            } ?: return AppResult.Failure(AppError.Network(timeoutMessage))
        }
        return when (item) {
            is RoutedItem.Frame -> AppResult.Success(item.frame)
            is RoutedItem.Failure -> AppResult.Failure(item.error)
            null -> AppResult.Failure(AppError.Network("Peer connection closed"))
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
                outgoingReplyQueue.trySend(RoutedItem.Frame(frame))
                return true
            }

            EncryptedPeerChannel.FRAME_TRANSFER_OFFER,
            EncryptedPeerChannel.FRAME_TRANSFER_CHUNK,
            EncryptedPeerChannel.FRAME_TRANSFER_FILE_DONE,
            EncryptedPeerChannel.FRAME_TRANSFER_SESSION_DONE -> {
                inboundReceiveQueue.trySend(RoutedItem.Frame(frame))
                return true
            }

            EncryptedPeerChannel.FRAME_TRANSFER_CONTROL -> {
                val decoded = TransferWireProtocol.decodeControl(frame.payload)
                val ctrl = (decoded as? AppResult.Success)?.data
                if (ctrl != null) {
                    if (activeOutgoingSessions.contains(ctrl.sessionId)) {
                        activeOutgoingControlCallbacks[ctrl.sessionId]?.invoke(ctrl)
                        outgoingReplyQueue.trySend(RoutedItem.Frame(frame))
                    } else if (activeIncomingSessions.contains(ctrl.sessionId)) {
                        inboundReceiveQueue.trySend(RoutedItem.Frame(frame))
                    } else if (activeIncomingSessions.isNotEmpty()) {
                        inboundReceiveQueue.trySend(RoutedItem.Frame(frame))
                    } else {
                        outgoingReplyQueue.trySend(RoutedItem.Frame(frame))
                    }
                } else {
                    inboundReceiveQueue.trySend(RoutedItem.Frame(frame))
                }
                return true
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

    private fun propagateTerminalFailure(error: AppError) {
        if (closed.compareAndSet(false, true)) {
            outgoingReplyQueue.trySend(RoutedItem.Failure(error))
            inboundReceiveQueue.trySend(RoutedItem.Failure(error))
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
    }
}
