package com.example.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.example.data.local.NetworkRoute
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Automatic ECUT Campus Intranet vs Off-Campus aTrust WebVPN detector.
 *
 * Probes the ECUT 172.x intranet hosts (primarily 172.20.130.13 for Zhengfang jwglxt)
 * without requiring any Location / Wi-Fi SSID permissions.
 */
class NetworkAutoDetector(private val context: Context) {

    data class ProbeResult(
        val route: NetworkRoute,
        val isCampusReachable: Boolean,
        val detail: String
    )

    companion object {
        // ECUT intranet 172-series academic hosts & probe ports
        private val CAMPUS_172_HOSTS = listOf(
            "172.20.130.13" to 80,
            "172.20.130.13" to 443
        )
        private val CAMPUS_172_HTTP_URLS = listOf(
            "http://172.20.130.13/jwglxt/xtgl/login_slogin.html",
            "http://172.20.130.13/jwglxt/"
        )
        private const val PROBE_TIMEOUT_MS = 1400
    }

    private var callback: ConnectivityManager.NetworkCallback? = null

    fun registerNetworkListener(onNetworkChanged: () -> Unit) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        unregisterNetworkListener()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                onNetworkChanged()
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                // Only react when transport switches (Wi-Fi <-> Cellular)
            }

            override fun onLost(network: Network) {
                onNetworkChanged()
            }
        }
        callback = cb
        try {
            cm.registerDefaultNetworkCallback(cb)
        } catch (_: Exception) {
            callback = null
        }
    }

    fun unregisterNetworkListener() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        callback?.let {
            try {
                cm.unregisterNetworkCallback(it)
            } catch (_: Exception) {
            }
        }
        callback = null
    }

    /**
     * Probes ECUT 172-series intranet reachability.
     * - If on cellular without VPN, fast-tracks off-campus detection after quick 172 check.
     * - If 172.20.130.13 responds over TCP/HTTP, confirms Campus Intranet.
     * - Otherwise selects aTrust WebVPN.
     */
    suspend fun probeNetworkRoute(): ProbeResult = withContext(Dispatchers.IO) {
        val local172Ip = findLocalCampus172Ip()

        // 1. Primary fast TCP probe on ECUT 172.20.130.13 (ports 80 / 443)
        for ((host, port) in CAMPUS_172_HOSTS) {
            if (isTcpReachable(host, port, PROBE_TIMEOUT_MS)) {
                val ipTag = local172Ip?.let { " · 本机 $it" } ?: ""
                return@withContext ProbeResult(
                    route = NetworkRoute.CAMPUS_EHALL,
                    isCampusReachable = true,
                    detail = "已探测 $host:$port 可直连$ipTag → 校内网"
                )
            }
        }

        // 2. HTTP fallback probe on 172.20.130.13/jwglxt/ (handles transparent campus proxies)
        for (urlStr in CAMPUS_172_HTTP_URLS) {
            if (isHttpReachable(urlStr, PROBE_TIMEOUT_MS)) {
                return@withContext ProbeResult(
                    route = NetworkRoute.CAMPUS_EHALL,
                    isCampusReachable = true,
                    detail = "已探测 172.20.130.13 教务可直连 → 校内网"
                )
            }
        }

        // 3. Not reachable -> off-campus, switch to aTrust WebVPN
        val isCellularOnly = isCellularTransportOnly()
        val reason = if (isCellularOnly) {
            "当前为移动流量且 172.20.130.13 不可达 → aTrust VPN"
        } else {
            "172.20.130.13 不可达（非校园内网）→ aTrust VPN"
        }
        ProbeResult(
            route = NetworkRoute.ATRUST_WEBVPN,
            isCampusReachable = false,
            detail = reason
        )
    }

    private fun isTcpReachable(host: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun isHttpReachable(urlStr: String, timeoutMs: Int): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = false
            }
            val code = conn.responseCode
            code in 200..499
        } catch (_: Exception) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    private fun isCellularTransportOnly(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        } catch (_: Exception) {
            false
        }
    }

    private fun findLocalCampus172Ip(): String? {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            while (interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        val parts = ip.split(".")
                        val second = parts.getOrNull(1)?.toIntOrNull() ?: continue
                        if (parts[0] == "172" && second in 16..31) {
                            return ip
                        }
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }
}
