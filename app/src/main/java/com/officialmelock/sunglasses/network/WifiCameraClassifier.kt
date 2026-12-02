// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.network

import java.util.Locale

enum class LanDeviceRisk(val sortPriority: Int, val badgeLabel: String) {
    SUSPICIOUS_CAMERA(0, "MÖGLICHE KAMERA"),
    UNKNOWN_IOT(1, "PRÜFEN / IOT"),
    NORMAL_DEVICE(2, "NORMAL"),
    ROUTER_GATEWAY(3, "ROUTER"),
    THIS_DEVICE(4, "DEIN HANDY")
}

data class DiscoveredLanDevice(
    val ip: String,
    val hostname: String?,
    val displayName: String,
    val risk: LanDeviceRisk,
    val categoryLabel: String,
    val openPorts: List<Int>,
    val serviceHints: List<String>,
    val bannerSummary: String?,
    val reasons: List<String>,
    val isThisDevice: Boolean = false,
    val isGateway: Boolean = false
)

enum class HotspotRisk(val sortPriority: Int, val badgeLabel: String) {
    SUSPICIOUS_CAMERA_AP(0, "KAMERA-HOTSPOT"),
    HIDDEN_STRONG_AP(1, "VERSTECKT & NAH"),
    NORMAL_AP(2, "NORMALES WLAN")
}

data class NearbyWifiHotspot(
    val ssid: String,
    val bssid: String,
    val rssi: Int,
    val frequencyMhz: Int,
    val risk: HotspotRisk,
    val reason: String
)

/**
 * Pure JVM classifier for local Wi-Fi LAN devices, RTSP/HTTP camera banners,
 * and nearby standalone spy-camera Wi-Fi hotspots.
 */
object WifiCameraClassifier {

    // Ports strongly associated with IP / hidden Wi-Fi cameras & video streaming
    val HIGH_CONFIDENCE_CAMERA_PORTS = setOf(554, 8554, 37777, 34567, 8899)
    val SECONDARY_CAMERA_OR_STREAM_PORTS = setOf(8000, 1935, 5000)
    val IOT_OR_WEB_PORTS = setOf(80, 443, 8080, 8081, 23, 5555)
    val CONSUMER_DEVICE_PORTS = setOf(62078, 5357, 445, 8008, 8009, 9100, 631)

    val PORT_LABELS: Map<Int, String> = mapOf(
        554 to "RTSP-Video (554)",
        8554 to "RTSP-Alt (8554)",
        37777 to "Dahua-Kamera (37777)",
        34567 to "XMeye/Mini-Cam (34567)",
        8899 to "ONVIF-Kamera (8899)",
        8000 to "Hikvision/Stream (8000)",
        1935 to "RTMP-Video (1935)",
        5000 to "UPnP/ONVIF (5000)",
        80 to "HTTP (80)",
        443 to "HTTPS (443)",
        8080 to "HTTP-Web (8080)",
        8081 to "Kamera-Web (8081)",
        23 to "Telnet (23)",
        22 to "SSH (22)",
        53 to "DNS (53)",
        445 to "SMB/Dateifreigabe (445)",
        5357 to "Windows-Dienst (5357)",
        62078 to "Apple iPhone/iPad (62078)",
        8008 to "Chromecast/TV (8008)",
        5555 to "ADB/IoT (5555)"
    )

    private val CAMERA_KEYWORDS = listOf(
        "ipcam", "ip-cam", "netcam", "webcam", "spycam", "minicam", "wificam", "hdwificam",
        "lookcam", "v380", "xmeye", "hikvision", "dahua", "reolink", "ezviz", "tapo",
        "wyze", "eufy", "arlo", "ring", "blink", "foscam", "amcrest", "axis", "unifi-protect",
        "onvif", "rtsp", "mjpeg", "cctv", "dvr", "nvr", "ycc365", "yi-cam", "littlestars",
        "little stars", "goahead", "boa/", "camera", "kamera", "babyphone", "doorbell",
        "cam_", "ipc_", "ipc-", "netwave", "hi3510", "hisilicon"
    )

    private val IOT_MODULE_KEYWORDS = listOf(
        "espressif", "esp_", "esp-", "esp32", "esp8266", "tuya", "smartlife", "beken",
        "shelly", "sonoff", "tasmota", "wemos", "nodemcu", "ai-thinker", "ewelink"
    )

    private val ROUTER_KEYWORDS = listOf(
        "fritz.box", "fritzbox", "speedport", "router", "gateway", "openwrt", "asus",
        "netgear", "vodafone", "telekom", "tp-link", "ubiquiti", "unifi", "mikrotik", "linksys"
    )

    private val CONSUMER_KEYWORDS = listOf(
        "iphone", "ipad", "macbook", "imac", "appletv", "airplay", "galaxy", "samsung",
        "pixel", "oneplus", "xiaomi", "windows", "desktop", "laptop", "chromecast",
        "googlecast", "sonos", "playstation", "xbox", "nintendo", "bravia", "webos",
        "tizen", "epson", "canon", "brother", "hp-", "printer", "synology", "qnap", "plex"
    )

    private val CAMERA_HOTSPOT_PATTERNS = listOf(
        Regex("^(v380|mv\\d{5,}|ipc[-_]|cam[-_]|hdwificam|lookcam|ycc365|xmeye|bwc[-_]|dgo[-_]|dgk[-_]|accq|spycam|minicam|wificam|ipcam|littlestars|little.?stars|hikvision|reolink|ezviz|tapo_cam|wyze|esp[_-][0-9a-f]{4,})", RegexOption.IGNORE_CASE),
        Regex("^(f[0-9a-f]{6,}|care-[a-z0-9]{4,}|cloudcam|p2pcam|smartcam|hidden.?cam)", RegexOption.IGNORE_CASE)
    )

    /**
     * Generates up to 254 host IPv4 addresses within the local /24 window around [localIpv4].
     * Always caps larger subnets (e.g. /16 hotel Wi-Fi) to the active /24 block so scans stay fast.
     */
    fun buildSubnetHosts(localIpv4: String, prefixLength: Int = 24): List<String> {
        val parts = localIpv4.trim().split(".")
        if (parts.size != 4) return emptyList()
        val octets = parts.mapNotNull { it.toIntOrNull()?.takeIf { v -> v in 0..255 } }
        if (octets.size != 4) return emptyList()

        val effectivePrefix = prefixLength.coerceIn(24, 30)
        val ipInt = (octets[0] shl 24) or (octets[1] shl 16) or (octets[2] shl 8) or octets[3]
        val hostBits = 32 - effectivePrefix
        val mask = (-1 shl hostBits)
        val network = ipInt and mask
        val broadcast = network or mask.inv()

        val hosts = ArrayList<String>((broadcast - network).coerceIn(0, 254))
        var addr = network + 1
        while (addr < broadcast && hosts.size < 254) {
            val a = (addr ushr 24) and 0xFF
            val b = (addr ushr 16) and 0xFF
            val c = (addr ushr 8) and 0xFF
            val d = addr and 0xFF
            hosts.add("$a.$b.$c.$d")
            addr++
        }
        return hosts
    }

    /**
     * Extracts clean Server header, WWW-Authenticate realm, and HTML <title> from a raw HTTP response.
     */
    fun parseHttpBanner(rawResponse: String): String? {
        if (rawResponse.isBlank()) return null
        val server = Regex("(?im)^Server:\\s*(.+)$").find(rawResponse)?.groupValues?.getOrNull(1)?.trim()
        val realm = Regex("(?i)realm=\"([^\"]+)\"").find(rawResponse)?.groupValues?.getOrNull(1)?.trim()
        val title = Regex("(?is)<title[^>]*>\\s*([^<]{1,80})\\s*</title>").find(rawResponse)?.groupValues?.getOrNull(1)
            ?.replace(Regex("\\s+"), " ")
            ?.trim()

        return listOfNotNull(
            title?.takeIf { it.isNotBlank() },
            server?.takeIf { it.isNotBlank() }?.let { "Server: $it" },
            realm?.takeIf { it.isNotBlank() }?.let { "Login: $it" }
        ).distinct().joinToString(" · ").takeIf { it.isNotBlank() }
    }

    fun classifyLanDevice(
        ip: String,
        hostname: String?,
        openPorts: List<Int>,
        serviceHints: List<String>,
        bannerSummary: String?,
        rtspConfirmed: Boolean = false,
        isThisDevice: Boolean = false,
        isGateway: Boolean = false
    ): DiscoveredLanDevice {
        val cleanHost = hostname?.takeIf { it.isNotBlank() && it != ip }
        val combinedText = buildString {
            append(cleanHost.orEmpty()).append(' ')
            append(bannerSummary.orEmpty()).append(' ')
            append(serviceHints.joinToString(" "))
        }.lowercase(Locale.ROOT)

        if (isThisDevice) {
            return DiscoveredLanDevice(
                ip = ip,
                hostname = cleanHost,
                displayName = cleanHost ?: "Dieses Smartphone",
                risk = LanDeviceRisk.THIS_DEVICE,
                categoryLabel = "Dein eigenes Gerät",
                openPorts = openPorts.sorted(),
                serviceHints = serviceHints,
                bannerSummary = bannerSummary,
                reasons = listOf("Lokale WLAN-IP dieses Smartphones."),
                isThisDevice = true,
                isGateway = false
            )
        }

        val portSet = openPorts.toSet()
        val reasons = mutableListOf<String>()

        val hasHighCamPort = portSet.any { it in HIGH_CONFIDENCE_CAMERA_PORTS }
        val hasSecondaryCamPort = portSet.any { it in SECONDARY_CAMERA_OR_STREAM_PORTS }
        val hasRtspHint = serviceHints.any { it.contains("rtsp", ignoreCase = true) || it.contains("camera", ignoreCase = true) }
        val matchedCamKeyword = CAMERA_KEYWORDS.firstOrNull { combinedText.contains(it) }
        val matchedIotKeyword = IOT_MODULE_KEYWORDS.firstOrNull { combinedText.contains(it) }
        val matchedRouterKeyword = ROUTER_KEYWORDS.firstOrNull { combinedText.contains(it) }
        val matchedConsumerKeyword = CONSUMER_KEYWORDS.firstOrNull { combinedText.contains(it) }
        val hasConsumerPort = portSet.any { it in CONSUMER_DEVICE_PORTS }

        if (rtspConfirmed) {
            reasons.add("Aktiver RTSP-Videostream auf Port 554/8554 bestätigt!")
        } else if (554 in portSet || 8554 in portSet) {
            reasons.add("RTSP-Kamera-/Streaming-Port (554/8554) ist offen.")
        }
        if (34567 in portSet) reasons.add("Port 34567 offen (typisch für günstige XMeye-/Mini-Spionagekameras).")
        if (37777 in portSet) reasons.add("Port 37777 offen (Dahua IP-Kamera / Rekorder).")
        if (8899 in portSet) reasons.add("Port 8899 offen (ONVIF-Kamera-Steuerung).")
        if (8000 in portSet) reasons.add("Port 8000 offen (häufig Hikvision-Kameras oder Video-Server).")
        if (matchedCamKeyword != null) {
            reasons.add("Kamera-/Streaming-Signatur erkannt („$matchedCamKeyword“).")
        }
        if (hasRtspHint) {
            reasons.add("mDNS/UPnP meldet einen Kamera- oder RTSP-Dienst.")
        }

        // 1. Router / Gateway check (unless it explicitly exposes an RTSP camera stream!)
        if ((isGateway || (53 in portSet && matchedRouterKeyword != null)) && !rtspConfirmed && !hasHighCamPort) {
            val routerReasons = listOf("Standard-Gateway / WLAN-Router dieses Netzwerks.") + reasons
            return DiscoveredLanDevice(
                ip = ip,
                hostname = cleanHost,
                displayName = cleanHost ?: "WLAN-Router ($ip)",
                risk = LanDeviceRisk.ROUTER_GATEWAY,
                categoryLabel = "Router / Gateway",
                openPorts = openPorts.sorted(),
                serviceHints = serviceHints,
                bannerSummary = bannerSummary,
                reasons = routerReasons,
                isGateway = true
            )
        }

        // 2. High-risk Suspicious Camera!
        val isSuspiciousCamera = rtspConfirmed ||
            hasHighCamPort ||
            hasRtspHint ||
            matchedCamKeyword != null ||
            (hasSecondaryCamPort && matchedConsumerKeyword == null && !hasConsumerPort)

        if (isSuspiciousCamera) {
            val display = cleanHost ?: bannerSummary?.take(36) ?: "Unbekannte IP-Kamera ($ip)"
            return DiscoveredLanDevice(
                ip = ip,
                hostname = cleanHost,
                displayName = display,
                risk = LanDeviceRisk.SUSPICIOUS_CAMERA,
                categoryLabel = "Verdächtige Kamera / Video-Gerät",
                openPorts = openPorts.sorted(),
                serviceHints = serviceHints,
                bannerSummary = bannerSummary,
                reasons = reasons.ifEmpty { listOf("Typische IP-Kamera-Merkmale im WLAN gefunden.") }
            )
        }

        // 3. Medium-risk Unknown IoT / Headless module (ESP32 / Tuya / Telnet / unidentified Web UI)
        val hasTelnetOrAdb = 23 in portSet || 5555 in portSet
        val hasUnidentifiedWeb = (80 in portSet || 8080 in portSet || 8081 in portSet) &&
            matchedConsumerKeyword == null &&
            matchedRouterKeyword == null &&
            !hasConsumerPort

        if (matchedIotKeyword != null || hasTelnetOrAdb || hasUnidentifiedWeb) {
            if (matchedIotKeyword != null) {
                reasons.add("IoT-Chip/Modul erkannt („$matchedIotKeyword“) – wird oft in Mini-Kameras oder Smart-Home-Geräten verbaut.")
            }
            if (23 in portSet) reasons.add("Unsicheres Telnet (Port 23) offen – häufig bei billigen IoT-/Kamera-Geräten.")
            if (5555 in portSet) reasons.add("Offener Port 5555 (ADB / IoT-Schnittstelle).")
            if (hasUnidentifiedWeb) reasons.add("Unbekanntes Gerät mit eigener Web-Oberfläche (${openPorts.filter { it in setOf(80, 8080, 8081) }.joinToString()}).")

            return DiscoveredLanDevice(
                ip = ip,
                hostname = cleanHost,
                displayName = cleanHost ?: "Unbekanntes IoT-Gerät ($ip)",
                risk = LanDeviceRisk.UNKNOWN_IOT,
                categoryLabel = "Unbekanntes IoT / Prüfen",
                openPorts = openPorts.sorted(),
                serviceHints = serviceHints,
                bannerSummary = bannerSummary,
                reasons = reasons
            )
        }

        // 4. Normal consumer device (Phone, PC, TV, Printer, Speaker, silent host)
        val category = when {
            62078 in portSet || combinedText.contains("iphone") || combinedText.contains("ipad") -> "Apple-Gerät (iPhone / iPad)"
            5357 in portSet || 445 in portSet || combinedText.contains("windows") -> "PC / NAS / Dateiserver"
            8008 in portSet || 8009 in portSet || combinedText.contains("chromecast") || combinedText.contains("tv") -> "Smart-TV / Streaming"
            9100 in portSet || 631 in portSet || combinedText.contains("printer") -> "Drucker"
            matchedConsumerKeyword != null -> "Bekanntes Heimgerät"
            else -> "Aktiv im WLAN (keine Kamera-Ports)"
        }
        val normalReasons = buildList {
            if (openPorts.isEmpty()) {
                add("Gerät antwortet im WLAN, hat aber keine offenen Kamera- oder Streaming-Ports.")
            } else {
                add("Offene Standard-Ports: ${openPorts.joinToString { PORT_LABELS[it] ?: it.toString() }}.")
            }
        }

        return DiscoveredLanDevice(
            ip = ip,
            hostname = cleanHost,
            displayName = cleanHost ?: "WLAN-Gerät ($ip)",
            risk = LanDeviceRisk.NORMAL_DEVICE,
            categoryLabel = category,
            openPorts = openPorts.sorted(),
            serviceHints = serviceHints,
            bannerSummary = bannerSummary,
            reasons = normalReasons
        )
    }

    /**
     * Evaluates a nearby Wi-Fi Access Point (SSID + BSSID + RSSI) for standalone spy-camera hotspots
     * that broadcast their own local Wi-Fi AP even when NOT connected to the hotel/home router.
     */
    fun classifyNearbyHotspot(
        ssid: String,
        bssid: String,
        rssi: Int,
        frequencyMhz: Int
    ): NearbyWifiHotspot {
        val trimmed = ssid.trim()
        val isCameraSsid = trimmed.isNotEmpty() && CAMERA_HOTSPOT_PATTERNS.any { it.containsMatchIn(trimmed) }

        return when {
            isCameraSsid -> NearbyWifiHotspot(
                ssid = trimmed,
                bssid = bssid,
                rssi = rssi,
                frequencyMhz = frequencyMhz,
                risk = HotspotRisk.SUSPICIOUS_CAMERA_AP,
                reason = "SSID-Muster typisch für eigenständige Mini-WLAN-Kameras (z. B. V380 / LookCam / HDWiFiCam / ESP32)!"
            )
            trimmed.isEmpty() && rssi >= -55 -> NearbyWifiHotspot(
                ssid = "(Verstecktes WLAN)",
                bssid = bssid,
                rssi = rssi,
                frequencyMhz = frequencyMhz,
                risk = HotspotRisk.HIDDEN_STRONG_AP,
                reason = "Versteckter WLAN-Hotspot mit sehr starkem Signal direkt in diesem Raum ($rssi dBm)."
            )
            else -> NearbyWifiHotspot(
                ssid = trimmed.ifEmpty { "(Verstecktes WLAN)" },
                bssid = bssid,
                rssi = rssi,
                frequencyMhz = frequencyMhz,
                risk = HotspotRisk.NORMAL_AP,
                reason = "Reguläres WLAN-Netzwerk in Reichweite ($rssi dBm)."
            )
        }
    }
}
