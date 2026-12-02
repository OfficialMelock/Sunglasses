// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.modules

import android.content.Context
import android.os.Build
import androidx.webkit.WebViewCompat

enum class ModuleId {
    SECURE_BROWSER,
    SYSTEM_HEALTH_CHECK,
    NETWORK_ANONYMITY_CHECK,
    ENCRYPTED_VAULT,
    EXIF_CLEANER,
    GHOST_CAM,
    PHISHING_CHECKER,
    SECURE_NOTES,
    BLUETOOTH_TRACKER_SCANNER,
    WIFI_CAMERA_SCANNER
}

data class SecurityModuleDescriptor(
    val id: ModuleId,
    val numberLabel: String,
    val title: String,
    val subtitle: String,
    val highlightTag: String
)

data class LiveSecurityPosture(
    val webViewPackage: String,
    val webViewVersion: String,
    val androidVersionLabel: String,
    val adBlockDomainsCount: Int
)

/**
 * Central modular registry for Sunglasses.
 * All 10 security & privacy modules plug straight into this registry and appear on the Module Hub.
 */
object SecurityModuleRegistry {

    fun getModules(): List<SecurityModuleDescriptor> = listOf(
        SecurityModuleDescriptor(
            id = ModuleId.SECURE_BROWSER,
            numberLabel = "MODUL 01",
            title = "Secure WebBrowser",
            subtitle = "Anonyme Multi-Tabs (Long-Press = Neuer Tab), Werbeblocker, Anti-Redirect & Videos/Bilder mit Vorschau in den Vault.",
            highlightTag = "Multi-Tab + AdBlock"
        ),
        SecurityModuleDescriptor(
            id = ModuleId.SYSTEM_HEALTH_CHECK,
            numberLabel = "MODUL 02",
            title = "System Health & Backdoor Check",
            subtitle = "Scannt auf Backdoors, Signatur-Fälschungen, USB/WLAN-ADB, Root, MITM-Zertifikate & Auto-Fix-Assistent.",
            highlightTag = "Backdoor-Scan"
        ),
        SecurityModuleDescriptor(
            id = ModuleId.NETWORK_ANONYMITY_CHECK,
            numberLabel = "MODUL 03",
            title = "Netzwerk & Anonymitäts-Check",
            subtitle = "1-Klick Super-Schutz: App-übergreifender Werbeblocker (DNS-VPN), Tor/Orbot-Prüfung, Privates DNS & IP-Check.",
            highlightTag = "System-Werbeblocker"
        ),
        SecurityModuleDescriptor(
            id = ModuleId.ENCRYPTED_VAULT,
            numberLabel = "MODUL 04",
            title = "Vault · Verschlüsselter Tresor",
            subtitle = "Ordner/Alben & Mehrfachauswahl für Fotos & Videos mit AES-256-GCM, Zero-Plaintext-Player & Video-Malware-Scan.",
            highlightTag = "AES-256-GCM"
        ),
        SecurityModuleDescriptor(
            id = ModuleId.EXIF_CLEANER,
            numberLabel = "MODUL 05",
            title = "EXIF- & GPS-Foto-Wäscher",
            subtitle = "Zeigt versteckte GPS-Koordinaten, Kamera- & Zeitdaten deiner Vault-Fotos und bereinigt einzelne oder alle Bilder.",
            highlightTag = "Metadaten-Schutz"
        ),
        SecurityModuleDescriptor(
            id = ModuleId.GHOST_CAM,
            numberLabel = "MODUL 06",
            title = "Ghost-Cam · Direkt in den Vault",
            subtitle = "Fotos direkt im Arbeitsspeicher aufnehmen, EXIF entfernen & mit AES-256-GCM speichern – 0 Spuren in Galerie & Cloud.",
            highlightTag = "Zero-Galerie"
        ),
        SecurityModuleDescriptor(
            id = ModuleId.PHISHING_CHECKER,
            numberLabel = "MODUL 07",
            title = "Phishing- & Link-Checker",
            subtitle = "Prüft verdächtige SMS-/WhatsApp-Links, löst Kurzlinks (bit.ly) gefahrlos auf & entlarvt Fake-Domains vor dem Öffnen.",
            highlightTag = "Betrugs-Schutz"
        ),
        SecurityModuleDescriptor(
            id = ModuleId.SECURE_NOTES,
            numberLabel = "MODUL 08",
            title = "Geheime Notizen & Tresor-Texte",
            subtitle = "Speichere PINs, Recovery-Phrasen, Ausweisdaten & private Notizen hardware-verschlüsselt mit AES-256-GCM.",
            highlightTag = "Text-Tresor"
        ),
        SecurityModuleDescriptor(
            id = ModuleId.BLUETOOTH_TRACKER_SCANNER,
            numberLabel = "MODUL 09",
            title = "Bluetooth-Tracker-Scanner",
            subtitle = "Präzisions-Radar mit Signal-Glättung & Haptik-Geigerzähler für AirTag, SmartTag, Tile & Google Find My.",
            highlightTag = "AirTag-Radar"
        ),
        SecurityModuleDescriptor(
            id = ModuleId.WIFI_CAMERA_SCANNER,
            numberLabel = "MODUL 10",
            title = "WLAN- & Kamera-Scanner",
            subtitle = "Sucht versteckte IP-Kameras im WLAN (RTSP/ONVIF/UPnP), Kamera-Hotspots sowie Offline-Kameras per Magnetfeld & Linsen-/IR-Sucher.",
            highlightTag = "Kamera-Check"
        )
    )

    fun inspectLivePosture(context: Context, adBlockDomainsCount: Int): LiveSecurityPosture {
        val webViewPkg = WebViewCompat.getCurrentWebViewPackage(context)
        return LiveSecurityPosture(
            webViewPackage = webViewPkg?.packageName ?: "Android System WebView",
            webViewVersion = webViewPkg?.versionName ?: "Unbekannt",
            androidVersionLabel = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            adBlockDomainsCount = adBlockDomainsCount
        )
    }
}
