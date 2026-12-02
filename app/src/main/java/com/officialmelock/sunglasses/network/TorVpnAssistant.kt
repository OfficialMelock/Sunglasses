// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.network

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.officialmelock.sunglasses.i18n.trNonCompose
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors

data class ExternalTunnelProvider(
    val id: String,
    val name: String,
    val packageName: String,
    val badge: String,
    val description: String,
    val supportsLocalTorProxy: Boolean = false
)

data class InstalledTunnelStatus(
    val provider: ExternalTunnelProvider,
    val isInstalled: Boolean,
    val isActiveNow: Boolean = false
)

data class OrbotProxyEndpoint(
    val scheme: String, // "http" or "socks5"
    val host: String,
    val port: Int
) {
    val proxyRule: String get() = "$scheme://$host:$port"
    val displayLabel: String get() = "${scheme.uppercase()} $host:$port"
}

/**
 * Assists the user in activating genuine external IP anonymity via trusted Tor / VPN apps
 * (Orbot, Proton VPN, Mullvad, WireGuard) and manages direct WebView Tor-Proxy routing
 * via AndroidX WebKit [ProxyController] supporting BOTH Orbot HTTP (8118) and SOCKS5 (9050)!
 */
object TorVpnAssistant {

    const val ORBOT_PACKAGE = "org.torproject.android"
    private const val LOOPBACK = "127.0.0.1"
    private const val ORBOT_HTTP_PORT = 8118
    private const val ORBOT_SOCKS_PORT = 9050

    private val proxyExecutor = Executors.newSingleThreadExecutor()

    fun getRecommendedProviders(): List<ExternalTunnelProvider> = listOf(
        ExternalTunnelProvider(
            id = "orbot",
            name = trNonCompose("Orbot (Tor-Netzwerk)", "Orbot (Tor Network)"),
            packageName = ORBOT_PACKAGE,
            badge = trNonCompose("Kostenlos · Tor", "Free · Tor"),
            description = trNonCompose(
                "Leitet deinen Traffic kostenlos über 3 verschlüsselte Tor-Server weltweit (echte anonyme IP). Unterstützt sowohl systemweites Tor-VPN als auch lokalen Proxy für Sunglasses.",
                "Routes your traffic free of charge through 3 encrypted Tor relays worldwide (true anonymous IP). Supports both system-wide Tor VPN and local proxy for Sunglasses."
            ),
            supportsLocalTorProxy = true
        ),
        ExternalTunnelProvider(
            id = "protonvpn",
            name = "Proton VPN",
            packageName = "ch.protonvpn.android",
            badge = trNonCompose("Kostenlose Stufe · VPN", "Free Tier · VPN"),
            description = trNonCompose(
                "Schnelles Open-Source-VPN aus der Schweiz (kostenloser Basis-Tarif ohne Logs) für systemweite IP-Anonymität in allen Apps inkl. Chrome.",
                "Fast open-source VPN from Switzerland (free no-logs tier) for system-wide IP anonymity across all apps including Chrome."
            ),
            supportsLocalTorProxy = false
        ),
        ExternalTunnelProvider(
            id = "mullvad",
            name = "Mullvad VPN",
            packageName = "net.mullvad.mullvadvpn",
            badge = trNonCompose("Max. Anonymität · VPN", "Max Anonymity · VPN"),
            description = trNonCompose(
                "Kein E-Mail-Account erforderlich, WireGuard-Protokoll & unabhängig geprüft.",
                "No email account required, WireGuard protocol & independently audited."
            ),
            supportsLocalTorProxy = false
        ),
        ExternalTunnelProvider(
            id = "wireguard",
            name = "WireGuard",
            packageName = "com.wireguard.android",
            badge = trNonCompose("Eigener VPN-Server", "Self-Hosted VPN"),
            description = trNonCompose(
                "Für eigene VPN-Tunnel (z. B. über deine Fritz!Box oder eigenen Server).",
                "For your own VPN tunnels (e.g., via your home router or private server)."
            ),
            supportsLocalTorProxy = false
        )
    )

    val RECOMMENDED_PROVIDERS: List<ExternalTunnelProvider>
        get() = getRecommendedProviders()

    fun inspectProviders(
        context: Context,
        orbotEndpoint: OrbotProxyEndpoint?,
        externalVpnActive: Boolean
    ): List<InstalledTunnelStatus> {
        val pm = context.packageManager
        return getRecommendedProviders().map { provider ->
            val installed = try {
                pm.getPackageInfo(provider.packageName, 0)
                true
            } catch (_: Exception) {
                false
            }
            val active = when {
                provider.packageName == ORBOT_PACKAGE && (orbotEndpoint != null || (installed && externalVpnActive)) -> true
                else -> false
            }
            InstalledTunnelStatus(
                provider = provider,
                isInstalled = installed,
                isActiveNow = active
            )
        }
    }

    fun launchOrInstall(context: Context, status: InstalledTunnelStatus): Boolean {
        val pkg = status.provider.packageName
        if (status.isInstalled) {
            if (pkg == ORBOT_PACKAGE) {
                try {
                    val startTor = Intent("org.torproject.android.intent.action.START").apply {
                        setPackage(ORBOT_PACKAGE)
                        putExtra("org.torproject.android.intent.extra.PACKAGE_NAME", context.packageName)
                    }
                    context.sendBroadcast(startTor)
                } catch (_: Exception) {
                    // Fallback to opening Orbot UI directly
                }
            }
            val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                return true
            }
        }

        return try {
            val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(marketIntent)
            true
        } catch (_: Exception) {
            try {
                val webIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=$pkg")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(webIntent)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    /**
     * Detects an active local Orbot Tor proxy on either HTTP (:8118) or SOCKS5 (:9050).
     * Modern Orbot v17+ frequently exposes SOCKS5 :9050 even when HTTP :8118 is disabled.
     * Must be called off the main thread.
     */
    fun detectActiveOrbotEndpoint(): OrbotProxyEndpoint? {
        if (isPortOpen(LOOPBACK, ORBOT_HTTP_PORT)) {
            return OrbotProxyEndpoint("http", LOOPBACK, ORBOT_HTTP_PORT)
        }
        if (isPortOpen(LOOPBACK, ORBOT_SOCKS_PORT)) {
            return OrbotProxyEndpoint("socks5", LOOPBACK, ORBOT_SOCKS_PORT)
        }
        return null
    }

    fun isOrbotLocalProxyReachable(): Boolean = detectActiveOrbotEndpoint() != null

    private fun isPortOpen(host: String, port: Int): Boolean {
        var socket: Socket? = null
        return try {
            socket = Socket()
            socket.connect(InetSocketAddress(host, port), 450)
            true
        } catch (_: Exception) {
            false
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {}
        }
    }

    fun isWebViewProxyOverrideSupported(): Boolean {
        return WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)
    }

    /**
     * Enables or clears direct Tor proxy routing (HTTP :8118 or SOCKS5 :9050) inside Sunglasses' WebView.
     */
    fun applyBrowserTorProxy(
        enabled: Boolean,
        endpoint: OrbotProxyEndpoint? = null,
        onFinished: (Boolean) -> Unit = {}
    ) {
        if (!isWebViewProxyOverrideSupported()) {
            onFinished(false)
            return
        }
        try {
            val controller = ProxyController.getInstance()
            if (enabled) {
                val target = endpoint ?: OrbotProxyEndpoint("socks5", LOOPBACK, ORBOT_SOCKS_PORT)
                val config = ProxyConfig.Builder()
                    .addProxyRule(target.proxyRule)
                    .build()
                controller.setProxyOverride(config, proxyExecutor) {
                    onFinished(true)
                }
            } else {
                controller.clearProxyOverride(proxyExecutor) {
                    onFinished(true)
                }
            }
        } catch (_: Exception) {
            onFinished(false)
        }
    }
}
