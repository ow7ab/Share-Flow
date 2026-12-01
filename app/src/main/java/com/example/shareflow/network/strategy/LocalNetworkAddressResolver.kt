package com.example.shareflow.network.strategy

import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

/**
 * Centralized, pure IPv4 interface and subnet resolution utilities for ShareFlow.
 *
 * Prevents common Android multi-interface bugs where cellular (`rmnet_data*`, `ccmni*`),
 * VPN (`tun*`, `wg*`), or pre-existing router STA (`wlan0`) addresses leak into Local-Only Hotspot
 * QR payloads or cause sender sockets to time out across mismatched subnets.
 */
object LocalNetworkAddressResolver {

    private val EXCLUDED_INTERFACE_PREFIXES = listOf(
        "rmnet",
        "r_rmnet",
        "v4-rmnet",
        "ccmni",
        "clat",
        "pdp",
        "wwan",
        "radio",
        "seth_lte",
        "epdg",
        "ims",
        "tun",
        "tap",
        "ppp",
        "wg",
        "ipsec",
        "xfrm",
        "dummy",
        "sit",
        "ip6tnl",
        "ifb",
        "lo"
    )

    fun isExcludedInterface(interfaceName: String?): Boolean {
        val lower = interfaceName?.trim()?.lowercase().orEmpty()
        if (lower.isBlank()) return true
        return EXCLUDED_INTERFACE_PREFIXES.any { prefix -> lower.startsWith(prefix) }
    }

    fun isHotspotApInterface(interfaceName: String?): Boolean {
        val lower = interfaceName?.trim()?.lowercase().orEmpty()
        if (lower.isBlank() || isExcludedInterface(lower)) return false
        return lower.startsWith("ap") ||
            lower.startsWith("swlan") ||
            lower.contains("softap") ||
            lower.contains("wlan_ap") ||
            lower.startsWith("p2p-") ||
            lower == "p2p0" ||
            lower == "wlan1" ||
            lower == "wlan2" ||
            lower == "wlan3"
    }

    fun isWifiLanInterface(interfaceName: String?): Boolean {
        val lower = interfaceName?.trim()?.lowercase().orEmpty()
        if (lower.isBlank() || isExcludedInterface(lower)) return false
        return lower.startsWith("wlan") ||
            lower.startsWith("wifi") ||
            lower.startsWith("eth") ||
            lower.startsWith("en")
    }

    /**
     * Snapshots all currently UP non-loopback, non-link-local IPv4 interface pairs.
     */
    fun enumerateActiveIpv4Interfaces(): List<Pair<String, String>> = runCatching {
        val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback }
        interfaces.flatMap { nif ->
            nif.inetAddresses.toList()
                .filterIsInstance<Inet4Address>()
                .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress && !it.isAnyLocalAddress }
                .mapNotNull { addr -> addr.hostAddress?.let { ip -> nif.name to ip } }
        }
    }.getOrDefault(emptyList())

    /**
     * Selects the active SoftAP / Local-Only Hotspot interface from [candidates].
     *
     * Never returns cellular (`rmnet*`) or VPN (`tun*`) interfaces.
     * When [excludeStaIps] is provided (snapshotted before starting LocalOnlyHotspot), avoids
     * returning the pre-existing `wlan0` router IP on dual-STA/AP devices before `ap0`/`swlan0`
     * finishes acquiring its AP IPv4 address.
     */
    fun selectApInterface(
        candidates: List<Pair<String, String>>,
        excludeStaIps: Set<String> = emptySet(),
        allowExistingStaFallback: Boolean = false
    ): Pair<String?, String?> {
        val valid = candidates.filter { (name, ip) ->
            !isExcludedInterface(name) && parseIpv4Bytes(ip) != null
        }
        if (valid.isEmpty()) return null to null

        // 1. Dedicated SoftAP / LocalOnlyHotspot interface with private IPv4 not matching pre-existing STA IP
        val dedicatedAp = valid.firstOrNull { (name, ip) ->
            isHotspotApInterface(name) && ip !in excludeStaIps && isPrivateRfc1918Ipv4(ip)
        } ?: valid.firstOrNull { (name, ip) ->
            isHotspotApInterface(name) && ip !in excludeStaIps
        }
        if (dedicatedAp != null) return dedicatedAp

        // 2. Single-interface STA/AP device whose wlan interface received a fresh IP after hotspot start
        if (excludeStaIps.isNotEmpty()) {
            val freshWifi = valid.firstOrNull { (name, ip) ->
                isWifiLanInterface(name) && ip !in excludeStaIps && isPrivateRfc1918Ipv4(ip)
            } ?: valid.firstOrNull { (name, ip) ->
                isWifiLanInterface(name) && ip !in excludeStaIps
            }
            if (freshWifi != null) return freshWifi
        }

        // 3. Dedicated AP interface even if IP overlapped (rare)
        val anyDedicatedAp = valid.firstOrNull { (name, _) -> isHotspotApInterface(name) }
        if (anyDedicatedAp != null) return anyDedicatedAp

        if (!allowExistingStaFallback) {
            return null to null
        }

        return selectWifiLanInterface(valid)
    }

    /**
     * Selects the best local Wi-Fi / LAN interface from [candidates], excluding cellular and VPN.
     */
    fun selectWifiLanInterface(
        candidates: List<Pair<String, String>>
    ): Pair<String?, String?> {
        val valid = candidates.filter { (name, ip) ->
            !isExcludedInterface(name) && parseIpv4Bytes(ip) != null
        }
        if (valid.isEmpty()) return null to null

        return valid.firstOrNull { (name, ip) ->
            name.equals("wlan0", ignoreCase = true) && isPrivateRfc1918Ipv4(ip)
        } ?: valid.firstOrNull { (name, ip) ->
            isWifiLanInterface(name) && isPrivateRfc1918Ipv4(ip)
        } ?: valid.firstOrNull { (name, ip) ->
            isHotspotApInterface(name) && isPrivateRfc1918Ipv4(ip)
        } ?: valid.firstOrNull { (_, ip) ->
            isPrivateRfc1918Ipv4(ip)
        } ?: valid.firstOrNull { (name, _) ->
            isWifiLanInterface(name)
        } ?: (null to null)
    }

    /**
     * Derives the standard `.1` gateway IPv4 for a Local-Only Hotspot subnet when Android's
     * [android.net.LinkProperties] omits both `dhcpServerAddress` and a default route gateway.
     */
    fun deriveHotspotGatewayFallback(
        localIpv4: String?,
        prefixLength: Int = 24
    ): String? {
        val bytes = parseIpv4Bytes(localIpv4) ?: return null
        if (isLoopbackIpv4(bytes)) return localIpv4
        if (prefixLength !in 8..30) return null
        val ipInt = ipv4BytesToInt(bytes)
        val mask = (-1) shl (32 - prefixLength)
        val gatewayInt = (ipInt and mask) or 1
        if (gatewayInt == ipInt) return null
        return intToIpv4String(gatewayInt)
    }

    fun isSameIpv4Subnet(
        ipA: String?,
        ipB: String?,
        prefixLength: Int = 24
    ): Boolean {
        val bytesA = parseIpv4Bytes(ipA) ?: return false
        val bytesB = parseIpv4Bytes(ipB) ?: return false
        // Loopback addresses are always considered compatible for unit/local tests
        if (isLoopbackIpv4(bytesA) || isLoopbackIpv4(bytesB)) return true
        if (prefixLength !in 1..32) return false
        val mask = if (prefixLength == 32) -1 else (-1) shl (32 - prefixLength)
        return (ipv4BytesToInt(bytesA) and mask) == (ipv4BytesToInt(bytesB) and mask)
    }

    /**
     * Returns true when both [localIpv4] and [remoteIpv4] are valid non-loopback IPv4 addresses
     * that reside on completely different local subnets (e.g. `10.139.134.46` vs `172.21.93.13`).
     */
    fun isCrossSubnetMismatch(
        localIpv4: String?,
        remoteIpv4: String?,
        prefixLength: Int = 24
    ): Boolean {
        val bytesA = parseIpv4Bytes(localIpv4) ?: return false
        val bytesB = parseIpv4Bytes(remoteIpv4) ?: return false
        if (isLoopbackIpv4(bytesA) || isLoopbackIpv4(bytesB)) return false
        return !isSameIpv4Subnet(localIpv4, remoteIpv4, prefixLength)
    }

    /**
     * Orders candidate receiver hosts so directly reachable same-subnet addresses (especially the
     * Local-Only Hotspot gateway) are always tried before potentially stale cross-subnet QR hints.
     */
    fun orderCandidateHosts(
        primaryHost: String?,
        gatewayHost: String?,
        derivedHotspotGateway: String?,
        qrHintHost: String?,
        localIpv4: String?,
        isLocalOnlyHotspot: Boolean
    ): List<String> {
        val raw = LinkedHashSet<String>()
        val cleanPrimary = primaryHost?.trim()?.takeIf { it.isNotBlank() }
        val cleanGateway = gatewayHost?.trim()?.takeIf { it.isNotBlank() }
        val cleanDerived = derivedHotspotGateway?.trim()?.takeIf { it.isNotBlank() }
        val cleanHint = qrHintHost?.trim()?.takeIf { it.isNotBlank() }

        if (isLocalOnlyHotspot) {
            if (cleanPrimary != null &&
                (localIpv4.isNullOrBlank() || isSameIpv4Subnet(localIpv4, cleanPrimary))
            ) {
                raw.add(cleanPrimary)
            }
            if (cleanGateway != null) raw.add(cleanGateway)
            if (cleanDerived != null) raw.add(cleanDerived)
            if (cleanPrimary != null) raw.add(cleanPrimary)
            if (cleanHint != null) raw.add(cleanHint)
        } else {
            if (cleanPrimary != null) raw.add(cleanPrimary)
            if (cleanHint != null) raw.add(cleanHint)
        }

        if (localIpv4.isNullOrBlank()) {
            return raw.toList()
        }

        val (sameSubnet, otherSubnet) = raw.partition { candidate ->
            isSameIpv4Subnet(localIpv4, candidate)
        }
        return sameSubnet + otherSubnet
    }

    fun isPrivateRfc1918Ipv4(ip: String?): Boolean {
        val b = parseIpv4Bytes(ip) ?: return false
        val o0 = b[0].toInt() and 0xFF
        val o1 = b[1].toInt() and 0xFF
        return o0 == 10 ||
            (o0 == 172 && o1 in 16..31) ||
            (o0 == 192 && o1 == 168)
    }

    internal fun parseIpv4Bytes(ip: String?): ByteArray? {
        val trimmed = ip?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val parts = trimmed.split('.')
        if (parts.size != 4) return null
        val out = ByteArray(4)
        for (i in 0..3) {
            val v = parts[i].toIntOrNull() ?: return null
            if (v !in 0..255) return null
            out[i] = v.toByte()
        }
        return out
    }

    private fun isLoopbackIpv4(bytes: ByteArray): Boolean =
        (bytes[0].toInt() and 0xFF) == 127

    private fun ipv4BytesToInt(bytes: ByteArray): Int =
        ((bytes[0].toInt() and 0xFF) shl 24) or
            ((bytes[1].toInt() and 0xFF) shl 16) or
            ((bytes[2].toInt() and 0xFF) shl 8) or
            (bytes[3].toInt() and 0xFF)

    private fun intToIpv4String(value: Int): String {
        val out = byteArrayOf(
            ((value ushr 24) and 0xFF).toByte(),
            ((value ushr 16) and 0xFF).toByte(),
            ((value ushr 8) and 0xFF).toByte(),
            (value and 0xFF).toByte()
        )
        return InetAddress.getByAddress(out).hostAddress.orEmpty()
    }
}
