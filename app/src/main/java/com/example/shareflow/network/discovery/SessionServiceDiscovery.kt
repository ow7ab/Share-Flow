package com.example.shareflow.network.discovery

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import com.example.shareflow.core.common.AppError
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.core.common.DispatcherProvider
import com.example.shareflow.domain.model.BoundWifiNetworkHandle
import com.example.shareflow.domain.model.DiscoveredReceiverEndpoint
import com.example.shareflow.domain.model.ReceiverDiscoveryMethod
import com.example.shareflow.domain.model.SmartQrPairingPayload
import com.example.shareflow.network.TransferProtocol
import com.example.shareflow.network.security.AndroidDeviceIdentityManager
import com.example.shareflow.network.strategy.LocalNetworkAddressResolver
import com.example.shareflow.network.strategy.SenderWifiConnector
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Phase 4 Per-Session Service Discovery interface.
 * Supports Android NSD (`_shareflow._tcp.`) + HMAC-SHA256 authenticated UDP discovery
 * explicitly bound to the connected Android [android.net.Network] — zero hardcoded IPs.
 */
interface SessionServiceDiscovery {
    val statusLabel: StateFlow<String>

    suspend fun startSessionAdvertising(
        payload: SmartQrPairingPayload,
        ephemeralKeyHash: String
    )

    suspend fun stopSessionAdvertising()

    suspend fun discoverReceiverForSession(
        payload: SmartQrPairingPayload,
        boundNetwork: BoundWifiNetworkHandle?,
        timeoutMillis: Long = 10_000L
    ): AppResult<DiscoveredReceiverEndpoint>
}

class AndroidSessionServiceDiscovery(
    private val context: Context,
    private val senderWifiConnector: SenderWifiConnector,
    private val dispatchers: DispatcherProvider,
    private val udpPort: Int = TransferProtocol.UDP_DISCOVERY_PORT
) : SessionServiceDiscovery {

    private val appContext = context.applicationContext
    private val nsdManager: NsdManager? =
        appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager: WifiManager? =
        appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val secureRandom = SecureRandom()

    private val _statusLabel = MutableStateFlow("IDLE")
    override val statusLabel: StateFlow<String> = _statusLabel.asStateFlow()

    private var registrationListener: NsdManager.RegistrationListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var udpResponderSocket: DatagramSocket? = null
    private var udpResponderJob: Job? = null
    private val nsdResolveExecutor = Executors.newSingleThreadExecutor()
    private val legacyResolveMutex = Mutex()

    override suspend fun startSessionAdvertising(
        payload: SmartQrPairingPayload,
        ephemeralKeyHash: String
    ) = withContext(dispatchers.io) {
        stopSessionAdvertising()
        _statusLabel.value = "ADVERTISING_STARTING"

        // 1. Register NSD service with session metadata TXT records
        val manager = nsdManager
        if (manager != null) {
            runCatching {
                val info = NsdServiceInfo().apply {
                    serviceName = payload.serviceName
                    serviceType = TransferProtocol.SERVICE_TYPE_NSD
                    port = payload.servicePort
                    setAttribute(TransferProtocol.TXT_APP, TransferProtocol.SERVICE_APP_ID)
                    setAttribute(TransferProtocol.TXT_VERSION, payload.protocolVersion.toString())
                    setAttribute(TransferProtocol.TXT_DEVICE_ID, payload.deviceId)
                    setAttribute(TransferProtocol.TXT_SESSION_ID, payload.sessionId)
                    setAttribute(TransferProtocol.TXT_EPHEMERAL_KEY_HASH, ephemeralKeyHash)
                    setAttribute(TransferProtocol.TXT_PORT, payload.servicePort.toString())
                }
                val listener = object : NsdManager.RegistrationListener {
                    override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                        _statusLabel.value = "NSD_AND_UDP_ACTIVE"
                    }

                    override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        _statusLabel.value = "UDP_ACTIVE_NSD_ERR_$errorCode"
                    }

                    override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {
                        if (_statusLabel.value.startsWith("NSD")) {
                            _statusLabel.value = "IDLE"
                        }
                    }

                    override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
                }
                registrationListener = listener
                manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
            }
        }

        // 2. Start authenticated UDP discovery responder (for local-only hotspots where mDNS may be filtered)
        startAuthenticatedUdpResponder(payload, ephemeralKeyHash)
    }

    override suspend fun stopSessionAdvertising() = withContext(dispatchers.io) {
        udpResponderJob?.cancel()
        udpResponderJob = null
        runCatching { udpResponderSocket?.close() }
        udpResponderSocket = null

        val listener = registrationListener
        registrationListener = null
        if (listener != null) {
            runCatching { nsdManager?.unregisterService(listener) }
        }
        releaseMulticastLock()
        _statusLabel.value = "IDLE"
    }

    override suspend fun discoverReceiverForSession(
        payload: SmartQrPairingPayload,
        boundNetwork: BoundWifiNetworkHandle?,
        timeoutMillis: Long
    ): AppResult<DiscoveredReceiverEndpoint> = withContext(dispatchers.io) {
        _statusLabel.value = "DISCOVERING_NSD_AND_UDP"

        val derivedHotspotGw = if (boundNetwork?.isLocalOnlyHotspot == true) {
            LocalNetworkAddressResolver.deriveHotspotGatewayFallback(boundNetwork.localIpv4Address)
        } else {
            null
        }
        val hotspotGateways = if (boundNetwork?.isLocalOnlyHotspot == true) {
            listOfNotNull(
                boundNetwork.gatewayIpv4Address?.trim()?.takeIf { it.isNotBlank() },
                derivedHotspotGw
            ).distinct()
        } else {
            emptyList()
        }

        val hintHost = payload.hostAddressHint?.trim()?.takeIf { it.isNotBlank() }
        val hintOnDifferentSubnet = hintHost != null &&
            boundNetwork?.localIpv4Address != null &&
            LocalNetworkAddressResolver.isCrossSubnetMismatch(boundNetwork.localIpv4Address, hintHost)
        val probeHintDirectly = hintHost != null &&
            !hintOnDifferentSubnet &&
            payload.servicePort in 1024..65535 &&
            hintHost !in hotspotGateways

        val totalBranches = 2 + (if (hotspotGateways.isNotEmpty()) 1 else 0) + (if (probeHintDirectly) 1 else 0)

        val found = withTimeoutOrNull(timeoutMillis) {
            coroutineScope {
                val winner = CompletableDeferred<DiscoveredReceiverEndpoint?>()
                val remainingCount = AtomicInteger(totalBranches)
                fun completeIfLast() {
                    if (remainingCount.decrementAndGet() <= 0 && !winner.isCompleted) {
                        winner.complete(null)
                    }
                }

                val jobs = mutableListOf<Job>()

                // Parallel hotspot gateway TCP probes (immediate win on temporary SoftAP without mDNS delay)
                if (hotspotGateways.isNotEmpty()) {
                    jobs += launch {
                        var resolvedGw: DiscoveredReceiverEndpoint? = null
                        for (gw in hotspotGateways) {
                            if (!isActive || winner.isCompleted) break
                            if (verifyTcpReachability(gw, payload.servicePort, boundNetwork)) {
                                resolvedGw = DiscoveredReceiverEndpoint(
                                    hostAddress = gw,
                                    port = payload.servicePort,
                                    serviceName = payload.serviceName,
                                    method = ReceiverDiscoveryMethod.QR_HOST_HINT_VERIFIED
                                )
                                break
                            }
                        }
                        if (resolvedGw != null) winner.complete(resolvedGw) else completeIfLast()
                    }
                }

                // Parallel same-subnet QR host hint TCP probe
                val directHintHost = if (probeHintDirectly) hintHost else null
                if (directHintHost != null) {
                    jobs += launch {
                        val res = if (verifyTcpReachability(directHintHost, payload.servicePort, boundNetwork)) {
                            DiscoveredReceiverEndpoint(
                                hostAddress = directHintHost,
                                port = payload.servicePort,
                                serviceName = payload.serviceName,
                                method = ReceiverDiscoveryMethod.QR_HOST_HINT_VERIFIED
                            )
                        } else {
                            null
                        }
                        if (res != null) winner.complete(res) else completeIfLast()
                    }
                }

                jobs += launch {
                    val res = discoverViaAuthenticatedUdp(payload, boundNetwork, (timeoutMillis - 400L).coerceAtLeast(1_200L))
                    if (res != null) winner.complete(res) else completeIfLast()
                }

                jobs += launch {
                    val res = discoverViaNsd(payload, boundNetwork, (timeoutMillis - 400L).coerceAtLeast(1_200L))
                    if (res != null) winner.complete(res) else completeIfLast()
                }

                val result = winner.await()
                jobs.forEach { it.cancel() }
                result
            }
        }

        if (found != null) {
            _statusLabel.value = "RESOLVED_${found.method.name}"
            return@withContext AppResult.Success(found)
        }

        // Fast final probe of any remaining ordered candidates not yet covered
        val alreadyProbed = (hotspotGateways + listOfNotNull(hintHost.takeIf { probeHintDirectly })).toSet()
        val fallbackHosts = LocalNetworkAddressResolver.orderCandidateHosts(
            primaryHost = null,
            gatewayHost = boundNetwork?.gatewayIpv4Address?.takeIf { boundNetwork.isLocalOnlyHotspot },
            derivedHotspotGateway = derivedHotspotGw,
            qrHintHost = payload.hostAddressHint,
            localIpv4 = boundNetwork?.localIpv4Address,
            isLocalOnlyHotspot = boundNetwork?.isLocalOnlyHotspot == true
        ).filterNot { it in alreadyProbed }

        for (candidateHost in fallbackHosts) {
            if (verifyTcpReachability(candidateHost, payload.servicePort, boundNetwork, connectTimeoutMs = 1_500)) {
                _statusLabel.value = "RESOLVED_QR_HINT_VERIFIED"
                return@withContext AppResult.Success(
                    DiscoveredReceiverEndpoint(
                        hostAddress = candidateHost,
                        port = payload.servicePort,
                        serviceName = payload.serviceName,
                        method = ReceiverDiscoveryMethod.QR_HOST_HINT_VERIFIED
                    )
                )
            }
        }

        _statusLabel.value = "DISCOVERY_FAILED"
        AppResult.Failure(
            AppError.Network(
                "Could not locate ShareFlow receiver '${payload.displayName}' on the connected network"
            )
        )
    }

    private fun startAuthenticatedUdpResponder(
        payload: SmartQrPairingPayload,
        ephemeralKeyHash: String
    ) {
        acquireMulticastLock()
        udpResponderJob = scope.launch {
            var socket: DatagramSocket? = null
            try {
                socket = runCatching {
                    DatagramSocket(null).apply {
                        reuseAddress = true
                        bind(InetSocketAddress(udpPort))
                        soTimeout = 1_500
                    }
                }.getOrNull() ?: return@launch

                udpResponderSocket = socket
                if (_statusLabel.value == "ADVERTISING_STARTING") {
                    _statusLabel.value = "UDP_ACTIVE"
                }

                val buffer = ByteArray(1024)
                while (isActive && !socket.isClosed) {
                    val packet = DatagramPacket(buffer, buffer.size)
                    try {
                        socket.receive(packet)
                    } catch (_: SocketTimeoutException) {
                        continue
                    } catch (_: Throwable) {
                        if (socket.isClosed) break else continue
                    }

                    val msg = String(packet.data, packet.offset, packet.length, Charsets.UTF_8).trim()
                    val parts = msg.split('|')
                    // Probe format: SF3_PROBE|<sessionId>|<nonce>|<hmac>
                    if (parts.size == 4 && parts[0] == PROBE_PREFIX && parts[1] == payload.sessionId) {
                        val nonce = parts[2]
                        val suppliedProbeHmac = parts[3]
                        val expectedProbeHmac = computeProbeHmac(payload.pairingToken, payload.sessionId, nonce)
                        if (constantTimeEquals(expectedProbeHmac, suppliedProbeHmac)) {
                            val respHmac = computeResponseHmac(
                                pairingToken = payload.pairingToken,
                                sessionId = payload.sessionId,
                                nonce = nonce,
                                port = payload.servicePort,
                                epkHash = ephemeralKeyHash
                            )
                            val responseText = "$RESPONSE_PREFIX|${payload.sessionId}|$nonce|${payload.servicePort}|$ephemeralKeyHash|$respHmac"
                            val respBytes = responseText.toByteArray(Charsets.UTF_8)
                            val respPacket = DatagramPacket(
                                respBytes,
                                respBytes.size,
                                packet.address,
                                packet.port
                            )
                            runCatching { socket.send(respPacket) }
                        }
                    }
                }
            } finally {
                runCatching { socket?.close() }
                if (udpResponderSocket === socket) {
                    udpResponderSocket = null
                }
                releaseMulticastLock()
            }
        }
    }

    private suspend fun discoverViaAuthenticatedUdp(
        payload: SmartQrPairingPayload,
        boundNetwork: BoundWifiNetworkHandle?,
        timeoutMillis: Long
    ): DiscoveredReceiverEndpoint? = withContext(dispatchers.io) {
        val targets = LinkedHashSet<String>()
        boundNetwork?.gatewayIpv4Address?.takeIf { it.isNotBlank() }?.let { targets.add(it) }
        if (boundNetwork?.isLocalOnlyHotspot == true) {
            LocalNetworkAddressResolver.deriveHotspotGatewayFallback(boundNetwork.localIpv4Address)
                ?.let { targets.add(it) }
        }
        boundNetwork?.broadcastIpv4Addresses?.forEach { if (it.isNotBlank()) targets.add(it) }
        payload.hostAddressHint?.takeIf { it.isNotBlank() }?.let { targets.add(it) }
        targets.add("255.255.255.255")

        val socket = runCatching {
            if (boundNetwork != null) {
                senderWifiConnector.createBoundUdpSocket(boundNetwork)
            } else {
                DatagramSocket()
            }.apply {
                broadcast = true
                soTimeout = 700
            }
        }.getOrNull() ?: return@withContext null

        val deadline = System.currentTimeMillis() + timeoutMillis.coerceAtLeast(1_500L)
        val recvBuffer = ByteArray(1024)

        try {
            while (System.currentTimeMillis() < deadline && isActive) {
                val nonceBytes = ByteArray(12).also { secureRandom.nextBytes(it) }
                val nonce = AndroidDeviceIdentityManager.encodeBase64Url(nonceBytes)
                val probeHmac = computeProbeHmac(payload.pairingToken, payload.sessionId, nonce)
                val probeBytes = "$PROBE_PREFIX|${payload.sessionId}|$nonce|$probeHmac".toByteArray(Charsets.UTF_8)

                for (targetHost in targets) {
                    runCatching {
                        val destAddr = InetAddress.getByName(targetHost)
                        socket.send(DatagramPacket(probeBytes, probeBytes.size, destAddr, udpPort))
                    }
                }

                val receiveUntil = (System.currentTimeMillis() + 900L).coerceAtMost(deadline)
                while (System.currentTimeMillis() < receiveUntil && isActive) {
                    val pkt = DatagramPacket(recvBuffer, recvBuffer.size)
                    try {
                        socket.receive(pkt)
                        val text = String(pkt.data, pkt.offset, pkt.length, Charsets.UTF_8).trim()
                        val parts = text.split('|')
                        // Response format: SF3_RESP|<sessionId>|<nonce>|<port>|<epkHash>|<hmac>
                        if (parts.size == 6 &&
                            parts[0] == RESPONSE_PREFIX &&
                            parts[1] == payload.sessionId &&
                            parts[2] == nonce
                        ) {
                            val port = parts[3].toIntOrNull() ?: continue
                            val epkHash = parts[4]
                            val suppliedHmac = parts[5]
                            val expectedHmac = computeResponseHmac(
                                pairingToken = payload.pairingToken,
                                sessionId = payload.sessionId,
                                nonce = nonce,
                                port = port,
                                epkHash = epkHash
                            )
                            val senderIp = (pkt.address as? Inet4Address)?.hostAddress
                                ?: pkt.address?.hostAddress
                            if (!senderIp.isNullOrBlank() &&
                                port in 1024..65535 &&
                                constantTimeEquals(expectedHmac, suppliedHmac)
                            ) {
                                return@withContext DiscoveredReceiverEndpoint(
                                    hostAddress = senderIp,
                                    port = port,
                                    serviceName = payload.serviceName,
                                    method = ReceiverDiscoveryMethod.AUTHENTICATED_UDP,
                                    ephemeralKeyHash = epkHash
                                )
                            }
                        }
                    } catch (_: SocketTimeoutException) {
                        break
                    }
                }
                delay(200L)
            }
            null
        } finally {
            runCatching { socket.close() }
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun discoverViaNsd(
        payload: SmartQrPairingPayload,
        boundNetwork: BoundWifiNetworkHandle?,
        timeoutMillis: Long
    ): DiscoveredReceiverEndpoint? {
        val manager = nsdManager ?: return null
        return withTimeoutOrNull(timeoutMillis.coerceAtLeast(1_500L)) {
            suspendCancellableCoroutine<DiscoveredReceiverEndpoint?> { cont ->
                var discoveryListener: NsdManager.DiscoveryListener? = null
                val discoveryStopped = AtomicBoolean(false)
                var activeServiceInfoCallback: Any? = null

                fun unregisterActiveServiceCallback() {
                    val cb = activeServiceInfoCallback
                    activeServiceInfoCallback = null
                    if (cb != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                        cb is NsdManager.ServiceInfoCallback
                    ) {
                        runCatching { manager.unregisterServiceInfoCallback(cb) }
                    }
                }

                fun stopDiscoveryOnce() {
                    unregisterActiveServiceCallback()
                    if (discoveryStopped.compareAndSet(false, true)) {
                        discoveryListener?.let { runCatching { manager.stopServiceDiscovery(it) } }
                    }
                }

                fun tryCompleteWithResolved(resolved: NsdServiceInfo) {
                    val sidAttr = resolved.attributes[TransferProtocol.TXT_SESSION_ID]
                        ?.toString(Charsets.UTF_8)
                    val didAttr = resolved.attributes[TransferProtocol.TXT_DEVICE_ID]
                        ?.toString(Charsets.UTF_8)
                    val sessionMatches = sidAttr == null || sidAttr == payload.sessionId
                    val deviceMatches = didAttr == null || didAttr.equals(payload.deviceId, ignoreCase = true)
                    val hostIp = resolveIpv4Address(resolved)
                    val port = resolved.port.takeIf { it in 1024..65535 }
                        ?: resolved.attributes[TransferProtocol.TXT_PORT]?.toString(Charsets.UTF_8)?.toIntOrNull()
                        ?: 0
                    if (sessionMatches && deviceMatches && !hostIp.isNullOrBlank() && port in 1024..65535) {
                        stopDiscoveryOnce()
                        if (cont.isActive) {
                            cont.resume(
                                DiscoveredReceiverEndpoint(
                                    hostAddress = hostIp,
                                    port = port,
                                    serviceName = resolved.serviceName,
                                    method = ReceiverDiscoveryMethod.NSD
                                )
                            )
                        }
                    }
                }

                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(regType: String) = Unit

                    override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                        val nameMatches = serviceInfo.serviceName.equals(payload.serviceName, ignoreCase = true) ||
                            serviceInfo.serviceName.contains(payload.deviceId.take(8), ignoreCase = true)
                        if (!nameMatches) return

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            unregisterActiveServiceCallback()
                            val infoCallback = object : NsdManager.ServiceInfoCallback {
                                override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) = Unit
                                override fun onServiceUpdated(updatedInfo: NsdServiceInfo) {
                                    tryCompleteWithResolved(updatedInfo)
                                }
                                override fun onServiceLost() = Unit
                                override fun onServiceInfoCallbackUnregistered() = Unit
                            }
                            activeServiceInfoCallback = infoCallback
                            runCatching {
                                manager.registerServiceInfoCallback(serviceInfo, nsdResolveExecutor, infoCallback)
                            }
                        } else {
                            scope.launch {
                                legacyResolveMutex.withLock {
                                    if (!cont.isActive) return@withLock
                                    withTimeoutOrNull(2_000L) {
                                        suspendCancellableCoroutine { resolveCont ->
                                            runCatching {
                                                manager.resolveService(
                                                    serviceInfo,
                                                    object : NsdManager.ResolveListener {
                                                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                                                            if (resolveCont.isActive) resolveCont.resume(Unit)
                                                        }

                                                        override fun onServiceResolved(resolved: NsdServiceInfo) {
                                                            tryCompleteWithResolved(resolved)
                                                            if (resolveCont.isActive) resolveCont.resume(Unit)
                                                        }
                                                    }
                                                )
                                            }.onFailure {
                                                if (resolveCont.isActive) resolveCont.resume(Unit)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit
                    override fun onDiscoveryStopped(serviceType: String) = Unit
                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                        stopDiscoveryOnce()
                        if (cont.isActive) cont.resume(null)
                    }

                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                }
                discoveryListener = listener
                try {
                    val network = boundNetwork?.network
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && network != null) {
                        manager.discoverServices(
                            TransferProtocol.SERVICE_TYPE_NSD,
                            NsdManager.PROTOCOL_DNS_SD,
                            network,
                            nsdResolveExecutor,
                            listener
                        )
                    } else {
                        manager.discoverServices(
                            TransferProtocol.SERVICE_TYPE_NSD,
                            NsdManager.PROTOCOL_DNS_SD,
                            listener
                        )
                    }
                } catch (_: Throwable) {
                    discoveryStopped.set(true)
                    if (cont.isActive) cont.resume(null)
                }

                cont.invokeOnCancellation {
                    stopDiscoveryOnce()
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveIpv4Address(info: NsdServiceInfo): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val addresses = info.hostAddresses
            val ipv4List = addresses.filterIsInstance<Inet4Address>()
                .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
            val privateIpv4 = ipv4List.firstOrNull { LocalNetworkAddressResolver.isPrivateRfc1918Ipv4(it.hostAddress) }
            if (privateIpv4 != null) return privateIpv4.hostAddress
            ipv4List.firstOrNull()?.hostAddress?.let { return it }
            addresses.firstOrNull { !it.isLoopbackAddress }?.hostAddress?.let { return it }
        }
        return info.host?.takeIf { !it.isLoopbackAddress }?.hostAddress
    }

    private fun verifyTcpReachability(
        host: String,
        port: Int,
        boundNetwork: BoundWifiNetworkHandle?,
        connectTimeoutMs: Int = 2_000
    ): Boolean = runCatching {
        val socket = if (boundNetwork != null) {
            senderWifiConnector.createBoundTcpSocket(boundNetwork)
        } else {
            java.net.Socket()
        }
        socket.use { sock ->
            sock.connect(InetSocketAddress(host, port), connectTimeoutMs)
            // Identify explicitly as a benign ShareFlow probe so the receiver closes cleanly without
            // triggering an authentication failure banner.
            runCatching {
                sock.getOutputStream().apply {
                    write(TransferProtocol.PROBE_MAGIC_HEADER.toByteArray(Charsets.US_ASCII))
                    flush()
                }
            }
            true
        }
    }.getOrDefault(false)

    private fun acquireMulticastLock() {
        runCatching {
            val lock = wifiManager?.createMulticastLock("ShareFlowSmartDiscovery")?.apply {
                setReferenceCounted(false)
                acquire()
            }
            multicastLock = lock
        }
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
        multicastLock = null
    }

    companion object {
        private const val PROBE_PREFIX = "SF3_PROBE"
        private const val RESPONSE_PREFIX = "SF3_RESP"

        fun computeProbeHmac(pairingToken: String, sessionId: String, nonce: String): String {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(pairingToken.toByteArray(Charsets.UTF_8), "HmacSHA256"))
            val raw = "PROBE|$sessionId|$nonce".toByteArray(Charsets.UTF_8)
            return AndroidDeviceIdentityManager.encodeBase64Url(mac.doFinal(raw))
        }

        fun computeResponseHmac(
            pairingToken: String,
            sessionId: String,
            nonce: String,
            port: Int,
            epkHash: String
        ): String {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(pairingToken.toByteArray(Charsets.UTF_8), "HmacSHA256"))
            val raw = "RESP|$sessionId|$nonce|$port|$epkHash".toByteArray(Charsets.UTF_8)
            return AndroidDeviceIdentityManager.encodeBase64Url(mac.doFinal(raw))
        }

        private fun constantTimeEquals(a: String, b: String): Boolean =
            MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
    }
}
