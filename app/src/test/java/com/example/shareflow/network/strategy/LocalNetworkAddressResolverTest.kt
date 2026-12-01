package com.example.shareflow.network.strategy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalNetworkAddressResolverTest {

    @Test
    fun `selectWifiLanInterface excludes cellular and VPN interfaces and prefers wlan0`() {
        val candidates = listOf(
            "rmnet_data0" to "10.139.134.46",
            "tun0" to "10.8.0.2",
            "ccmni0" to "100.64.12.5",
            "wlan0" to "192.168.1.42"
        )

        val (iface, ip) = LocalNetworkAddressResolver.selectWifiLanInterface(candidates)
        assertEquals("wlan0", iface)
        assertEquals("192.168.1.42", ip)
    }

    @Test
    fun `selectApInterface never leaks pre-existing wlan0 STA IP or cellular IP while waiting for SoftAP`() {
        val preExistingStaIps = setOf("172.21.93.13", "10.139.134.46")

        // Before ap0/swlan0 receives its IPv4, must return null instead of stale wlan0 IP 172.21.93.13
        val beforeApReady = listOf(
            "rmnet_data0" to "10.139.134.46",
            "wlan0" to "172.21.93.13"
        )
        val pending = LocalNetworkAddressResolver.selectApInterface(
            candidates = beforeApReady,
            excludeStaIps = preExistingStaIps,
            allowExistingStaFallback = false
        )
        assertNull(pending.first)
        assertNull(pending.second)

        // Once SoftAP interface comes up, it is selected immediately
        val afterApReady = beforeApReady + ("swlan0" to "192.168.187.1")
        val ready = LocalNetworkAddressResolver.selectApInterface(
            candidates = afterApReady,
            excludeStaIps = preExistingStaIps,
            allowExistingStaFallback = false
        )
        assertEquals("swlan0", ready.first)
        assertEquals("192.168.187.1", ready.second)
    }

    @Test
    fun `deriveHotspotGatewayFallback computes dot-1 gateway for LocalOnlyHotspot subnets`() {
        assertEquals("10.139.134.1", LocalNetworkAddressResolver.deriveHotspotGatewayFallback("10.139.134.46", 24))
        assertEquals("192.168.49.1", LocalNetworkAddressResolver.deriveHotspotGatewayFallback("192.168.49.25", 24))
        assertNull(LocalNetworkAddressResolver.deriveHotspotGatewayFallback("192.168.49.1", 24))
    }

    @Test
    fun `detects cross-subnet mismatch between 10-139-134-46 and 172-21-93-13`() {
        assertTrue(LocalNetworkAddressResolver.isCrossSubnetMismatch("10.139.134.46", "172.21.93.13"))
        assertFalse(LocalNetworkAddressResolver.isCrossSubnetMismatch("192.168.1.46", "192.168.1.13"))
        assertFalse(LocalNetworkAddressResolver.isCrossSubnetMismatch("127.0.0.1", "172.21.93.13"))
    }

    @Test
    fun `orderCandidateHosts prioritizes same-subnet hotspot gateway over stale cross-subnet QR hint`() {
        val ordered = LocalNetworkAddressResolver.orderCandidateHosts(
            primaryHost = "172.21.93.13",
            gatewayHost = "10.139.134.1",
            derivedHotspotGateway = "10.139.134.1",
            qrHintHost = "172.21.93.13",
            localIpv4 = "10.139.134.46",
            isLocalOnlyHotspot = true
        )

        assertEquals(listOf("10.139.134.1", "172.21.93.13"), ordered)
    }
}
