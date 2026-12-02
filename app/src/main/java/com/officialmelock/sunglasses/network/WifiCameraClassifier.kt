// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.network

import com.officialmelock.sunglasses.i18n.trNonCompose
import java.util.Locale

enum class LanDeviceRisk(val sortPriority: Int, private val badgeDe: String, private val badgeEn: String) {
    SUSPICIOUS_CAMERA(0, "MÖGLICHE KAMERA", "POSSIBLE CAMERA"),
    UNKNOWN_IOT(1, "PRÜFEN / IOT", "CHECK / IOT"),
    NORMAL_DEVICE(2, "NORMAL", "NORMAL"),
    ROUTER_GATEWAY(3, "ROUTER", "ROUTER"),
    THIS_DEVICE(4, "DEIN HANDY", "THIS DEVICE");

    val badgeLabel: String
        get() = trNonCompose(badgeDe, badgeEn)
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

enum class HotspotRisk(val sortPriority: Int, private val badgeDe: String, private val badgeEn: String) {
    SUSPICIOUS_CAMERA_AP(0, "KAMERA-HOTSPOT", "CAMERA HOTSPOT"),
    HIDDEN_STRONG_AP(1, "VERSTECKT & NAH", "HIDDEN & CLOSE"),
    NORMAL_AP(2, "NORMALES WLAN", "NORMAL WI-FI");

    val badgeLabel: String
        get() = trNonCompose(badgeDe, badgeEn)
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

    val PORT_LABELS: Map<Int, String>
        get() = mapOf(
            554 to trNonCompose("RTSP-Video (554)", "RTSP Video (554)"),
            8554 to trNonCompose("RTSP-Alt (8554)", "RTSP Alt (8554)"),
            37777 to trNonCompose("Dahua-Kamera (37777)", "Dahua Camera (37777)"),
            34567 to trNonCompose("XMeye/Mini-Cam (34567)", "XMeye/Mini-Cam (34567)"),
            8899 to trNonCompose("ONVIF-Kamera (8899)", "ONVIF Camera (8899)"),
            8000 to trNonCompose("Hikvision/Stream (8000)", "Hikvision/Stream (8000)"),
            1935 to trNonCompose("RTMP-Video (1935)", "RTMP Video (1935)"),
            5000 to "UPnP/ONVIF (5000)",
            80 to "HTTP (80)",
            443 to "HTTPS (443)",
            8080 to "HTTP-Web (8080)",
            8081 to trNonCompose("Kamera-Web (8081)", "Camera Web (8081)"),
            23 to "Telnet (23)",
            22 to "SSH (22)",
            53 to "DNS (53)",
            445 to trNonCompose("SMB/Dateifreigabe (445)", "SMB File Share (445)"),
            5357 to trNonCompose("Windows-Dienst (5357)", "Windows Service (5357)"),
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
                displayName = cleanHost ?: trNonCompose("Dieses Smartphone", "This Smartphone"),
                risk = LanDeviceRisk.THIS_DEVICE,
                categoryLabel = trNonCompose("Dein eigenes Gerät", "Your own device"),
                openPorts = openPorts.sorted(),
                serviceHints = serviceHints,
                bannerSummary = bannerSummary,
                reasons = listOf(trNonCompose("Lokale WLAN-IP dieses Smartphones.", "Local Wi-Fi IP of this smartphone.")),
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
            reasons.add(trNonCompose("Aktiver RTSP-Videostream auf Port 554/8554 bestätigt!", "Active RTSP video stream confirmed on port 554/8554!"))
        } else if (554 in portSet || 8554 in portSet) {
            reasons.add(trNonCompose("RTSP-Kamera-/Streaming-Port (554/8554) ist offen.", "RTSP camera/streaming port (554/8554) is open."))
        }
        if (34567 in portSet) reasons.add(trNonCompose("Port 34567 offen (typisch für günstige XMeye-/Mini-Spionagekameras).", "Port 34567 open (common on XMeye/mini spy cameras)."))
        if (37777 in portSet) reasons.add(trNonCompose("Port 37777 offen (Dahua IP-Kamera / Rekorder).", "Port 37777 open (Dahua IP camera / NVR)."))
        if (8899 in portSet) reasons.add(trNonCompose("Port 8899 offen (ONVIF-Kamera-Steuerung).", "Port 8899 open (ONVIF camera control)."))
        if (8000 in portSet) reasons.add(trNonCompose("Port 8000 offen (häufig Hikvision-Kameras oder Video-Server).", "Port 8000 open (often Hikvision cameras or video servers)."))
        if (matchedCamKeyword != null) {
            reasons.add(trNonCompose("Kamera-/Streaming-Signatur erkannt („$matchedCamKeyword“).", "Camera/streaming signature detected (\"$matchedCamKeyword\")."))
        }
        if (hasRtspHint) {
            reasons.add(trNonCompose("mDNS/UPnP meldet einen Kamera- oder RTSP-Dienst.", "mDNS/UPnP advertises a camera or RTSP service."))
        }

        // 1. Router / Gateway check (unless it explicitly exposes an RTSP camera stream!)
        if ((isGateway || (53 in portSet && matchedRouterKeyword != null)) && !rtspConfirmed && !hasHighCamPort) {
            val routerReasons = listOf(trNonCompose("Standard-Gateway / WLAN-Router dieses Netzwerks.", "Default gateway / Wi-Fi router of this network.")) + reasons
            return DiscoveredLanDevice(
                ip = ip,
                hostname = cleanHost,
                displayName = cleanHost ?: trNonCompose("WLAN-Router ($ip)", "Wi-Fi Router ($ip)"),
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
            val display = cleanHost ?: bannerSummary?.take(36) ?: trNonCompose("Unbekannte IP-Kamera ($ip)", "Unknown IP Camera ($ip)")
            return DiscoveredLanDevice(
                ip = ip,
                hostname = cleanHost,
                displayName = display,
                risk = LanDeviceRisk.SUSPICIOUS_CAMERA,
                categoryLabel = trNonCompose("Verdächtige Kamera / Video-Gerät", "Suspicious Camera / Video Device"),
                openPorts = openPorts.sorted(),
                serviceHints = serviceHints,
                bannerSummary = bannerSummary,
                reasons = reasons.ifEmpty { listOf(trNonCompose("Typische IP-Kamera-Merkmale im WLAN gefunden.", "Typical IP camera traits found on Wi-Fi.")) }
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
                reasons.add(
                    trNonCompose(
                        "IoT-Chip/Modul erkannt („$matchedIotKeyword“) – wird oft in Mini-Kameras oder Smart-Home-Geräten verbaut.",
                        "IoT chip/module detected (\"$matchedIotKeyword\") – commonly used in mini cameras or smart-home devices."
                    )
                )
            }
            if (23 in portSet) {
                reasons.add(
                    trNonCompose(
                        "Unsicheres Telnet (Port 23) offen – häufig bei billigen IoT-/Kamera-Geräten.",
                        "Insecure Telnet (port 23) open – common on low-cost IoT/camera hardware."
                    )
                )
            }
            if (5555 in portSet) {
                reasons.add(trNonCompose("Offener Port 5555 (ADB / IoT-Schnittstelle).", "Open port 5555 (ADB / IoT interface)."))
            }
            if (hasUnidentifiedWeb) {
                val webPorts = openPorts.filter { it in setOf(80, 8080, 8081) }.joinToString()
                reasons.add(
                    trNonCompose(
                        "Unbekanntes Gerät mit eigener Web-Oberfläche ($webPorts).",
                        "Unknown device exposing a web interface ($webPorts)."
                    )
                )
            }

            return DiscoveredLanDevice(
                ip = ip,
                hostname = cleanHost,
                displayName = cleanHost ?: trNonCompose("Unbekanntes IoT-Gerät ($ip)", "Unknown IoT Device ($ip)"),
                risk = LanDeviceRisk.UNKNOWN_IOT,
                categoryLabel = trNonCompose("Unbekanntes IoT / Prüfen", "Unknown IoT / Inspect"),
                openPorts = openPorts.sorted(),
                serviceHints = serviceHints,
                bannerSummary = bannerSummary,
                reasons = reasons
            )
        }

        // 4. Normal consumer device (Phone, PC, TV, Printer, Speaker, silent host)
        val category = when {
            62078 in portSet || combinedText.contains("iphone") || combinedText.contains("ipad") -> trNonCompose("Apple-Gerät (iPhone / iPad)", "Apple Device (iPhone / iPad)")
            5357 in portSet || 445 in portSet || combinedText.contains("windows") -> trNonCompose("PC / NAS / Dateiserver", "PC / NAS / File Server")
            8008 in portSet || 8009 in portSet || combinedText.contains("chromecast") || combinedText.contains("tv") -> "Smart TV / Streaming"
            9100 in portSet || 631 in portSet || combinedText.contains("printer") -> trNonCompose("Drucker", "Printer")
            matchedConsumerKeyword != null -> trNonCompose("Bekanntes Heimgerät", "Known Home Device")
            else -> trNonCompose("Aktiv im WLAN (keine Kamera-Ports)", "Active on Wi-Fi (no camera ports)")
        }
        val portLabels = PORT_LABELS
        val normalReasons = buildList {
            if (openPorts.isEmpty()) {
                add(trNonCompose("Gerät antwortet im WLAN, hat aber keine offenen Kamera- oder Streaming-Ports.", "Device responded on Wi-Fi with no open camera or streaming ports."))
            } else {
                val listStr = openPorts.joinToString { portLabels[it] ?: it.toString() }
                add(trNonCompose("Offene Standard-Ports: $listStr.", "Open standard ports: $listStr."))
            }
        }

        return DiscoveredLanDevice(
            ip = ip,
            hostname = cleanHost,
            displayName = cleanHost ?: trNonCompose("WLAN-Gerät ($ip)", "Wi-Fi Device ($ip)"),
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
                reason = trNonCompose(
                    "SSID-Muster typisch für eigenständige Mini-WLAN-Kameras (z. B. V380 / LookCam / HDWiFiCam / ESP32)!",
                    "SSID pattern typical of standalone mini Wi-Fi cameras (e.g., V380 / LookCam / HDWiFiCam / ESP32)!"
                )
            )
            trimmed.isEmpty() && rssi >= -55 -> NearbyWifiHotspot(
                ssid = trNonCompose("(Verstecktes WLAN)", "(Hidden Wi-Fi)"),
                bssid = bssid,
                rssi = rssi,
                frequencyMhz = frequencyMhz,
                risk = HotspotRisk.HIDDEN_STRONG_AP,
                reason = trNonCompose(
                    "Versteckter WLAN-Hotspot mit sehr starkem Signal direkt in diesem Raum ($rssi dBm).",
                    "Hidden Wi-Fi hotspot with a very strong signal right inside this room ($rssi dBm)."
                )
            )
            else -> NearbyWifiHotspot(
                ssid = trimmed.ifEmpty { trNonCompose("(Verstecktes WLAN)", "(Hidden Wi-Fi)") },
                bssid = bssid,
                rssi = rssi,
                frequencyMhz = frequencyMhz,
                risk = HotspotRisk.NORMAL_AP,
                reason = trNonCompose(
                    "Reguläres WLAN-Netzwerk in Reichweite ($rssi dBm).",
                    "Regular Wi-Fi network in range ($rssi dBm)."
                )
            )
        }
    }
}
