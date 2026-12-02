// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.modules

import android.content.Context
import android.os.Build
import androidx.webkit.WebViewCompat
import com.officialmelock.sunglasses.i18n.AppI18n
import com.officialmelock.sunglasses.i18n.trNonCompose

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

    fun getModules(lang: String = AppI18n.activeLang): List<SecurityModuleDescriptor> {
        val isDe = lang == AppI18n.LANG_DE
        fun t(de: String, en: String) = if (isDe) de else en

        return listOf(
            SecurityModuleDescriptor(
                id = ModuleId.SECURE_BROWSER,
                numberLabel = t("MODUL 01", "MODULE 01"),
                title = "Secure WebBrowser",
                subtitle = t(
                    "Anonyme Multi-Tabs (Long-Press = Neuer Tab), Werbeblocker, Anti-Redirect & Videos/Bilder mit Vorschau in den Vault.",
                    "Anonymous multi-tabs (long-press = new tab), ad blocker, anti-redirect & direct video/image capture with preview into the Vault."
                ),
                highlightTag = "Multi-Tab + AdBlock"
            ),
            SecurityModuleDescriptor(
                id = ModuleId.SYSTEM_HEALTH_CHECK,
                numberLabel = t("MODUL 02", "MODULE 02"),
                title = "System Health & Backdoor Check",
                subtitle = t(
                    "Scannt auf Backdoors, Signatur-Fälschungen, USB/WLAN-ADB, Root, MITM-Zertifikate & Auto-Fix-Assistent.",
                    "Scans for backdoors, forged signatures, USB/Wireless ADB, root, MITM certificates & guided Auto-Fix Assistant."
                ),
                highlightTag = t("Backdoor-Scan", "Backdoor Scan")
            ),
            SecurityModuleDescriptor(
                id = ModuleId.NETWORK_ANONYMITY_CHECK,
                numberLabel = t("MODUL 03", "MODULE 03"),
                title = t("Netzwerk & Anonymitäts-Check", "Network & Anonymity Check"),
                subtitle = t(
                    "1-Klick Super-Schutz: App-übergreifender Werbeblocker (DNS-VPN), Tor/Orbot-Prüfung, Privates DNS & IP-Check.",
                    "1-Tap Super Shield: system-wide ad blocker (DNS VPN), Tor/Orbot verification, Private DNS & live IP check."
                ),
                highlightTag = t("System-Werbeblocker", "System AdBlock")
            ),
            SecurityModuleDescriptor(
                id = ModuleId.ENCRYPTED_VAULT,
                numberLabel = t("MODUL 04", "MODULE 04"),
                title = t("Vault · Verschlüsselter Tresor", "Vault · Encrypted Media Safe"),
                subtitle = t(
                    "Ordner/Alben & Mehrfachauswahl für Fotos & Videos mit AES-256-GCM, Zero-Plaintext-Player & Video-Malware-Scan.",
                    "Folders/albums & multi-select for photos & videos with AES-256-GCM, zero-plaintext player & video malware scan."
                ),
                highlightTag = "AES-256-GCM"
            ),
            SecurityModuleDescriptor(
                id = ModuleId.EXIF_CLEANER,
                numberLabel = t("MODUL 05", "MODULE 05"),
                title = t("EXIF- & GPS-Foto-Wäscher", "EXIF & GPS Photo Scrubber"),
                subtitle = t(
                    "Zeigt versteckte GPS-Koordinaten, Kamera- & Zeitdaten deiner Vault-Fotos und bereinigt einzelne oder alle Bilder.",
                    "Reveals hidden GPS coordinates, camera & timestamp metadata on Vault photos and scrubs single or all images."
                ),
                highlightTag = t("Metadaten-Schutz", "Metadata Shield")
            ),
            SecurityModuleDescriptor(
                id = ModuleId.GHOST_CAM,
                numberLabel = t("MODUL 06", "MODULE 06"),
                title = t("Ghost-Cam · Direkt in den Vault", "Ghost-Cam · Straight to Vault"),
                subtitle = t(
                    "Fotos direkt im Arbeitsspeicher aufnehmen, EXIF entfernen & mit AES-256-GCM speichern – 0 Spuren in Galerie & Cloud.",
                    "Capture photos purely in RAM, strip EXIF & save with AES-256-GCM – zero traces in Gallery or cloud sync."
                ),
                highlightTag = t("Zero-Galerie", "Zero Gallery")
            ),
            SecurityModuleDescriptor(
                id = ModuleId.PHISHING_CHECKER,
                numberLabel = t("MODUL 07", "MODULE 07"),
                title = t("Phishing- & Link-Checker", "Phishing & Link Inspector"),
                subtitle = t(
                    "Prüft verdächtige SMS-/WhatsApp-Links, löst Kurzlinks (bit.ly) gefahrlos auf & entlarvt Fake-Domains vor dem Öffnen.",
                    "Inspects suspicious SMS/WhatsApp links, safely resolves shortlinks (bit.ly) & exposes spoofed domains before opening."
                ),
                highlightTag = t("Betrugs-Schutz", "Anti-Phishing")
            ),
            SecurityModuleDescriptor(
                id = ModuleId.SECURE_NOTES,
                numberLabel = t("MODUL 08", "MODULE 08"),
                title = t("Geheime Notizen & Tresor-Texte", "Secret Notes & Vault Texts"),
                subtitle = t(
                    "Speichere PINs, Recovery-Phrasen, Ausweisdaten & private Notizen hardware-verschlüsselt mit AES-256-GCM.",
                    "Store PINs, recovery phrases, ID details & private notes hardware-encrypted with AES-256-GCM."
                ),
                highlightTag = t("Text-Tresor", "Text Vault")
            ),
            SecurityModuleDescriptor(
                id = ModuleId.BLUETOOTH_TRACKER_SCANNER,
                numberLabel = t("MODUL 09", "MODULE 09"),
                title = t("Bluetooth-Tracker-Scanner", "Bluetooth Tracker Radar"),
                subtitle = t(
                    "Präzisions-Radar mit Signal-Glättung & Haptik-Geigerzähler für AirTag, SmartTag, Tile & Google Find My.",
                    "Precision radar with signal smoothing & haptic Geiger counter for AirTag, SmartTag, Tile & Google Find My."
                ),
                highlightTag = "AirTag Radar"
            ),
            SecurityModuleDescriptor(
                id = ModuleId.WIFI_CAMERA_SCANNER,
                numberLabel = t("MODUL 10", "MODULE 10"),
                title = t("WLAN- & Kamera-Scanner", "Wi-Fi & Hidden Camera Scanner"),
                subtitle = t(
                    "Sucht versteckte IP-Kameras im WLAN (RTSP/ONVIF/UPnP), Kamera-Hotspots sowie Offline-Kameras per Magnetfeld & Linsen-/IR-Sucher.",
                    "Detects hidden IP cameras on Wi-Fi (RTSP/ONVIF/UPnP), camera hotspots & offline cameras via magnetometer & lens/IR finder."
                ),
                highlightTag = t("Kamera-Check", "Camera Check")
            )
        )
    }

    fun inspectLivePosture(context: Context, adBlockDomainsCount: Int): LiveSecurityPosture {
        val webViewPkg = WebViewCompat.getCurrentWebViewPackage(context)
        return LiveSecurityPosture(
            webViewPackage = webViewPkg?.packageName ?: "Android System WebView",
            webViewVersion = webViewPkg?.versionName ?: trNonCompose("Unbekannt", "Unknown"),
            androidVersionLabel = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            adBlockDomainsCount = adBlockDomainsCount
        )
    }
}
