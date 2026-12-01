package com.example.shareflow.network.strategy

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.shareflow.domain.model.BoundWifiNetworkHandle

/**
 * Testable provider for Strategy #4 (ExistingLocalWiFiStrategy) when both devices share a Wi-Fi router.
 */
interface ExistingWifiNetworkProvider {
    fun getActiveWifiNetworkHandle(): BoundWifiNetworkHandle?
}

/**
 * Phase 1 Strategy #4: Shared Local Wi-Fi fallback.
 * Locates the active Wi-Fi [android.net.Network] via [ConnectivityManager] (scanning all active
 * networks when a VPN or cellular data is the OS default route) so sockets bind strictly to Wi-Fi
 * instead of routing over mobile data or VPN tunnels.
 */
class ExistingLocalWiFiStrategy(
    private val context: Context,
    private val permissionHelper: NetworkPermissionHelper
) : ExistingWifiNetworkProvider {

    private val appContext = context.applicationContext
    private val connectivityManager: ConnectivityManager? =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    override fun getActiveWifiNetworkHandle(): BoundWifiNetworkHandle? {
        val cm = connectivityManager ?: return null

        // 1. Prefer activeNetwork when it is a direct non-VPN Wi-Fi network
        val active = runCatching { cm.activeNetwork }.getOrNull()
        if (active != null) {
            val caps = runCatching { cm.getNetworkCapabilities(active) }.getOrNull()
            if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true &&
                !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            ) {
                val props = runCatching { cm.getLinkProperties(active) }.getOrNull()
                return WiFiNetworkSpecifierStrategy.buildHandleFromNetwork(active, props, isLocalOnly = false)
            }
        }

        // 2. Fallback: scan all connected networks so an active Wi-Fi LAN is still found when
        //    a VPN is active or when Android keeps cellular as default due to "No Internet" Wi-Fi.
        @Suppress("DEPRECATION")
        val allNetworks = runCatching { cm.allNetworks }.getOrNull().orEmpty()
        var fallbackWithoutIp: BoundWifiNetworkHandle? = null
        for (net in allNetworks) {
            val caps = runCatching { cm.getNetworkCapabilities(net) }.getOrNull() ?: continue
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            ) {
                continue
            }
            val props = runCatching { cm.getLinkProperties(net) }.getOrNull()
            val handle = WiFiNetworkSpecifierStrategy.buildHandleFromNetwork(net, props, isLocalOnly = false)
            if (!handle.localIpv4Address.isNullOrBlank()) {
                return handle
            }
            if (fallbackWithoutIp == null) {
                fallbackWithoutIp = handle
            }
        }
        return fallbackWithoutIp
    }

    fun isWifiConnected(): Boolean =
        getActiveWifiNetworkHandle() != null || permissionHelper.isWifiEnabled()

    fun resolveCurrentLocalInterface(): Pair<String?, String?> =
        LocalNetworkAddressResolver.selectWifiLanInterface(
            LocalNetworkAddressResolver.enumerateActiveIpv4Interfaces()
        )
}
