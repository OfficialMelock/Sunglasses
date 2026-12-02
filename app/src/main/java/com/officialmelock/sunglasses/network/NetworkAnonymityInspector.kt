// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.os.Build
import com.officialmelock.sunglasses.i18n.trNonCompose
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
            !isConnected -> trNonCompose("Offline (Keine Verbindung)", "Offline (No connection)")
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> trNonCompose("WLAN", "Wi-Fi")
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> trNonCompose("Mobilfunk", "Cellular")
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "Ethernet"
            hasVpnTransport -> trNonCompose("VPN-Tunnel", "VPN Tunnel")
            else -> trNonCompose("Aktiv", "Active")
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
                trNonCompose(
                    "Kein externer VPN- oder Tor-Tunnel aktiv: Websites und dein Internetanbieter sehen deine echte öffentliche IP-Adresse. Für echte IP-Anonymität nutze z. B. Mullvad, Proton VPN oder Orbot (Tor).",
                    "No external VPN or Tor tunnel active: websites and your ISP see your real public IP address. For true IP anonymity, use Mullvad, Proton VPN, or Orbot (Tor)."
                )
            )
        }

        if (isPrivateDnsActive) {
            score += 20
        } else if (sunglassesVpnRunning) {
            score += 15
            recommendations.add(
                trNonCompose(
                    "Sunglasses DNS-Werbeblocker ist systemweit aktiv (filtert Werbung/Tracker in allen Apps).",
                    "Sunglasses DNS ad blocker is active system-wide (filtering ads/trackers across all apps)."
                )
            )
        } else {
            recommendations.add(
                trNonCompose(
                    "Aktiviere entweder den Sunglasses App-übergreifenden Werbeblocker unten ODER richte in Android unter Privates DNS z. B. 'dns.adguard-dns.com' / 'dns.quad9.net' ein.",
                    "Either enable the Sunglasses system-wide ad blocker OR configure Android Private DNS (e.g., 'dns.adguard-dns.com' / 'dns.quad9.net')."
                )
            )
        }

        if (httpProxy != null) {
            score -= 25
            recommendations.add(
                trNonCompose(
                    "Achtung: System-Proxy ($httpProxy) aktiv! Prüfe, ob du diesen Proxy bewusst eingerichtet hast, da Proxys Datenverkehr abfangen können.",
                    "Warning: System HTTP proxy ($httpProxy) is active! Verify you configured this intentionally, as proxies can intercept traffic."
                )
            )
        } else {
            score += 10
        }

        if (macRandomizationSupported) {
            recommendations.add(
                trNonCompose(
                    "MAC-Anonymität: Android ${Build.VERSION.RELEASE} unterstützt native WLAN-MAC-Randomisierung (zufällige MAC pro WLAN in den WLAN-Einstellungen prüfen).",
                    "MAC privacy: Android ${Build.VERSION.RELEASE} supports native Wi-Fi MAC randomization (verify per-network randomized MAC in Wi-Fi settings)."
                )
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
                PublicIpCheckResult(
                    publicIp = null,
                    errorMessage = trNonCompose(
                        "Server antwortete mit HTTP ${conn.responseCode}",
                        "Server responded with HTTP ${conn.responseCode}"
                    )
                )
            }
        } catch (e: Exception) {
            PublicIpCheckResult(
                publicIp = null,
                errorMessage = trNonCompose(
                    "Konnte öffentliche IP nicht abrufen (Offline oder blockiert).",
                    "Could not fetch public IP (offline or blocked)."
                )
            )
        } finally {
            conn?.disconnect()
        }
    }
}
