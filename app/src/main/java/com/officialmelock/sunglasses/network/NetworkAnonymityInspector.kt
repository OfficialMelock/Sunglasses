// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.os.Build
import com.officialmelock.sunglasses.vpn.VpnShieldController
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.URL

data class NetworkAnonymityStatus(
    val isConnected: Boolean,
    val transportLabel: String,
    val isExternalVpnActive: Boolean,
    val isSunglassesAdBlockVpnActive: Boolean,
    val isPrivateDnsActive: Boolean,
    val privateDnsServerName: String?,
    val activeDnsServers: List<String>,
    val localIpv4: String?,
    val localIpv6: String?,
    val httpProxyConfigured: String?,
    val macRandomizationSupported: Boolean,
    val anonymityScore: Int,
    val recommendations: List<String>
)

data class PublicIpCheckResult(
    val publicIp: String?,
    val errorMessage: String? = null
)

/**
 * Inspects local network posture, VPN/Tor tunneling, Private DNS (DoT), active DNS servers,
 * system HTTP proxy (MITM indicator), and Android MAC randomization support.
 * Public IP lookup is strictly opt-in (only executed when the user taps the check button).
 */
class NetworkAnonymityInspector(private val context: Context) {

    fun inspectLocalNetwork(): NetworkAnonymityStatus {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val linkProps: LinkProperties? = activeNetwork?.let { cm.getLinkProperties(it) }

        val isConnected = caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val hasVpnTransport = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        val sunglassesVpnRunning = VpnShieldController.state.value.isRunning

        val dnsServers = linkProps?.dnsServers?.mapNotNull { it.hostAddress } ?: emptyList()
        val addresses = linkProps?.linkAddresses?.map { it.address } ?: emptyList()

        // Guard against Android ConnectivityManager taking ~100–300 ms to tear down our own TUN
        // interface after stopping SunglassesAdBlockVpnService (prevents false "External VPN" flash).
        val isSunglassesLink = addresses.any {
            val host = it.hostAddress
            host == "10.111.222.1" || host == "fd00:111:222::1"
        } || dnsServers.any {
            it == "10.111.222.2" || it == "fd00:111:222::2"
        }
        val isExternalVpn = hasVpnTransport && !sunglassesVpnRunning && !isSunglassesLink

        val transportLabel = when {
            !isConnected -> "Offline (Keine Verbindung)"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "WLAN"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Mobilfunk"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "Ethernet"
            hasVpnTransport -> "VPN-Tunnel"
            else -> "Aktiv"
        }

        val isPrivateDnsActive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            linkProps?.isPrivateDnsActive == true
        } else {
            false
        }
        val privateDnsServer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            linkProps?.privateDnsServerName
        } else {
            null
        }

        val localIpv4 = addresses.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }?.hostAddress
        val localIpv6 = addresses.firstOrNull { it is Inet6Address && !it.isLoopbackAddress }?.hostAddress

        val proxyHost = System.getProperty("http.proxyHost")
        val proxyPort = System.getProperty("http.proxyPort")
        val httpProxy = if (!proxyHost.isNullOrBlank()) {
            if (!proxyPort.isNullOrBlank()) "$proxyHost:$proxyPort" else proxyHost
        } else {
            null
        }

        val macRandomizationSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

        var score = 40
        val recommendations = mutableListOf<String>()

        if (isExternalVpn) {
            score += 30
        } else {
            recommendations.add(
                "Kein externer VPN- oder Tor-Tunnel aktiv: Websites und dein Internetanbieter sehen deine echte öffentliche IP-Adresse. Für echte IP-Anonymität nutze z. B. Mullvad, Proton VPN oder Orbot (Tor)."
            )
        }

        if (isPrivateDnsActive) {
            score += 20
        } else if (sunglassesVpnRunning) {
            score += 15
            recommendations.add(
                "Sunglasses DNS-Werbeblocker ist systemweit aktiv (filtert Werbung/Tracker in allen Apps)."
            )
        } else {
            recommendations.add(
                "Aktiviere entweder den Sunglasses App-übergreifenden Werbeblocker unten ODER richte in Android unter Privates DNS z. B. 'dns.adguard-dns.com' / 'dns.quad9.net' ein."
            )
        }

        if (httpProxy != null) {
            score -= 25
            recommendations.add(
                "Achtung: System-Proxy ($httpProxy) aktiv! Prüfe, ob du diesen Proxy bewusst eingerichtet hast, da Proxys Datenverkehr abfangen können."
            )
        } else {
            score += 10
        }

        if (macRandomizationSupported) {
            recommendations.add(
                "MAC-Anonymität: Android ${Build.VERSION.RELEASE} unterstützt native WLAN-MAC-Randomisierung (zufällige MAC pro WLAN in den WLAN-Einstellungen prüfen)."
            )
        }

        return NetworkAnonymityStatus(
            isConnected = isConnected,
            transportLabel = transportLabel,
            isExternalVpnActive = isExternalVpn,
            isSunglassesAdBlockVpnActive = sunglassesVpnRunning,
            isPrivateDnsActive = isPrivateDnsActive,
            privateDnsServerName = privateDnsServer,
            activeDnsServers = dnsServers,
            localIpv4 = localIpv4,
            localIpv6 = localIpv6,
            httpProxyConfigured = httpProxy,
            macRandomizationSupported = macRandomizationSupported,
            anonymityScore = score.coerceIn(0, 100),
            recommendations = recommendations
        )
    }

    /**
     * Explicit opt-in HTTPS query to api64.ipify.org to show the user their current visible public IP.
     */
    fun fetchCurrentPublicIp(): PublicIpCheckResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("https://api64.ipify.org")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", "Sunglasses-Privacy-Check/1.0")
            }
            if (conn.responseCode == 200) {
                val ip = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readLine()?.trim() }
                PublicIpCheckResult(publicIp = ip)
            } else {
                PublicIpCheckResult(publicIp = null, errorMessage = "Server antwortete mit HTTP ${conn.responseCode}")
            }
        } catch (e: Exception) {
            PublicIpCheckResult(publicIp = null, errorMessage = "Konnte öffentliche IP nicht abrufen (Offline oder blockiert).")
        } finally {
            conn?.disconnect()
        }
    }
}
