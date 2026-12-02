// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.health

import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.webkit.WebViewCompat
import java.io.File
import java.security.KeyStore

/**
 * Multi-layer Android System Health, Persistence & Backdoor Indicator-of-Compromise (IoC) Scanner:
 * 1. USB-Debugging (ADB) & Wireless-ADB exposure (PhoneSploit vector)
 * 2. Root / su / Magisk / Bootloader / Verified Boot & System-Partition Relocation audit
 * 3. Rogue User-installed CA Certificates (HTTPS MITM backdoor)
 * 4. Active Accessibility Services & Device Administrators / MDM Device Owner
 * 5. Active Notification Listeners (2FA / SMS / Messenger interception)
 * 6. Third-Party Keyboards / Input Methods (Keylogger check)
 * 7. Google Play Protect / App Verification status (malware often disables this)
 * 8. Full installed-app risk scan (hidden apps, sideloaded spyware, droppers, system app updates)
 * 9. Recent installations timeline (last 14 days — detects companion dropper apps)
 * 10. Device lock, encryption, security patch level, and WebView engine freshness
 */
class SystemHealthScanner(private val context: Context) {

    companion object {
        private const val FOURTEEN_DAYS_MS = 14L * 24L * 60L * 60L * 1000L
    }

    fun runFullScan(userTrustedPackages: Set<String> = emptySet()): SystemHealthReport {
        val findings = mutableListOf<HealthCheckFinding>()

        val enabledAccessibilityPackages = getEnabledComponentPackages(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        val activeDeviceAdminPackages = getActiveDeviceAdminPackages()
        val notificationListenerPackages = getEnabledComponentPackages("enabled_notification_listeners")
        val enabledKeyboardPackages = getEnabledComponentPackages(Settings.Secure.ENABLED_INPUT_METHODS)

        // 1. ADB / USB-Debugging & Wireless Debugging
        findings.add(checkAdbAndDeveloperMode())

        // 2. Root, Verified Boot & System-Partition Relocation Integrity
        val rootFinding = checkRootAndSystemIntegrity()
        findings.add(rootFinding)

        // 3. Rogue User CA Certificates (MITM)
        findings.add(checkUserCaCertificates())

        // 4. Accessibility Services & Device Admins
        findings.add(checkAccessibilityAndAdmins(enabledAccessibilityPackages, activeDeviceAdminPackages))

        // 5. Notification Listeners (2FA / Messenger Spying)
        findings.add(checkNotificationListeners(notificationListenerPackages))

        // 6. Third-Party Keyboards (Keylogger check)
        findings.add(checkThirdPartyKeyboards(enabledKeyboardPackages))

        // 7. Google Play Protect / App Verification Status
        findings.add(checkPlayProtectStatus())

        // 8. Full Installed App & System-Update Tampering Scan + 14-Day Recent Apps Timeline
        val scanResult = scanInstalledApps(
            enabledAccessibilityPackages = enabledAccessibilityPackages,
            activeDeviceAdminPackages = activeDeviceAdminPackages,
            notificationListenerPackages = notificationListenerPackages,
            enabledKeyboardPackages = enabledKeyboardPackages,
            userTrustedPackages = userTrustedPackages
        )

        // Dedicated finding answering: "Could an uninstalled app have moved into /system?"
        findings.add(
            buildSystemRelocationFinding(
                rootDetected = rootFinding.severity == CheckSeverity.CRITICAL,
                tamperedSystemUpdates = scanResult.untrustedSystemUpdates,
                totalSystemApps = scanResult.systemAppCount
            )
        )

        // Summary of User App / Backdoor Scan
        if (scanResult.suspiciousApps.isEmpty()) {
            findings.add(
                HealthCheckFinding(
                    id = "app_scan_summary",
                    title = "App- & Backdoor-Scan unauffällig",
                    summary = "${scanResult.userAppCount} Benutzer-Apps geprüft – keine aktiven Spyware-/Backdoor-Muster gefunden.",
                    details = "Geprüft wurden Installationsquelle (Sideloading), versteckte Apps ohne Icon, Dropper-Rechte, Überwachungs-Kombinationen sowie bekannte RAT-/Stalkerware-Signaturen.",
                    severity = CheckSeverity.OK,
                    category = "Backdoor-Scan"
                )
            )
        } else {
            val criticalCount = scanResult.suspiciousApps.count { it.severity == CheckSeverity.CRITICAL }
            findings.add(
                HealthCheckFinding(
                    id = "app_scan_summary",
                    title = "${scanResult.suspiciousApps.size} auffällige App(s) gefunden",
                    summary = if (criticalCount > 0) {
                        "$criticalCount kritische und ${scanResult.suspiciousApps.size - criticalCount} prüfenswerte App(s) unter ${scanResult.userAppCount} Benutzer-Apps."
                    } else {
                        "${scanResult.suspiciousApps.size} App(s) mit erhöhtem Risikoprofil unter ${scanResult.userAppCount} Benutzer-Apps."
                    },
                    details = "Prüfe die unten gelisteten Apps inklusive Installationsdatum & Berechtigungen. Unbekannte Apps solltest du sofort deinstallieren.",
                    severity = if (criticalCount > 0) CheckSeverity.CRITICAL else CheckSeverity.WARNING,
                    category = "Backdoor-Scan"
                )
            )
        }

        // 9. Device Lock & Encryption + Patch Level + WebView
        findings.add(checkDeviceLockAndEncryption())
        findings.add(checkSecurityPatchLevel())
        findings.add(checkWebViewEngine())

        val score = BackdoorRiskEvaluator.calculateOverallScore(findings, scanResult.suspiciousApps)
        val overallSeverity = when {
            findings.any { it.severity == CheckSeverity.CRITICAL } ||
                scanResult.suspiciousApps.any { it.severity == CheckSeverity.CRITICAL } -> CheckSeverity.CRITICAL
            findings.any { it.severity == CheckSeverity.WARNING } ||
                scanResult.suspiciousApps.isNotEmpty() -> CheckSeverity.WARNING
            else -> CheckSeverity.OK
        }

        return SystemHealthReport(
            score = score,
            overallSeverity = overallSeverity,
            scannedAtMillis = System.currentTimeMillis(),
            totalUserAppsScanned = scanResult.userAppCount,
            totalSystemAppsAudited = scanResult.systemAppCount,
            findings = findings,
            suspiciousApps = scanResult.suspiciousApps.sortedByDescending { it.riskScore },
            recentInstalledApps = scanResult.recentApps.sortedByDescending { it.firstInstallTimeMs },
            signatureReports = scanResult.signatureReports
        )
    }

    private fun checkAdbAndDeveloperMode(): HealthCheckFinding {
        val resolver = context.contentResolver
        val adbEnabled = Settings.Global.getInt(resolver, Settings.Global.ADB_ENABLED, 0) == 1
        val adbWifiEnabled = try {
            Settings.Global.getInt(resolver, "adb_wifi_enabled", 0) == 1
        } catch (_: Exception) {
            false
        }
        val devOptionsEnabled = Settings.Global.getInt(
            resolver,
            Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
            0
        ) == 1

        return when {
            adbWifiEnabled -> HealthCheckFinding(
                id = "adb_wifi",
                title = "WLAN-Debugging (Wireless ADB) ist AKTIV!",
                summary = "Hohes Backdoor-Risiko: Angreifer im gleichen Netzwerk (z. B. über Tools wie PhoneSploit) können ADB-Ports angreifen.",
                details = "Deaktiviere sofort 'Kabelloses Debugging' und 'USB-Debugging' in den Entwickleroptionen.",
                severity = CheckSeverity.CRITICAL,
                category = "Fernzugriff & ADB",
                remediationAction = RemediationAction.OPEN_DEVELOPER_SETTINGS
            )
            adbEnabled -> HealthCheckFinding(
                id = "adb_usb",
                title = "USB-Debugging (ADB) ist aktiviert",
                summary = "Ermöglicht PCs direkten Systemzugriff über USB.",
                details = "Schalte USB-Debugging nach der Installation über Android Studio wieder aus, um dein Gerät bestmöglich abzusichern.",
                severity = CheckSeverity.WARNING,
                category = "Fernzugriff & ADB",
                remediationAction = RemediationAction.OPEN_DEVELOPER_SETTINGS
            )
            devOptionsEnabled -> HealthCheckFinding(
                id = "dev_mode",
                title = "Entwickleroptionen sichtbar (ADB sicher aus)",
                summary = "USB- und WLAN-Debugging sind deaktiviert.",
                details = "Kein offener ADB-Zugang erkannt.",
                severity = CheckSeverity.INFO,
                category = "Fernzugriff & ADB",
                remediationAction = RemediationAction.OPEN_DEVELOPER_SETTINGS
            )
            else -> HealthCheckFinding(
                id = "adb_ok",
                title = "ADB & Fern-Debugging deaktiviert",
                summary = "Kein aktives USB- oder WLAN-Debugging erkannt.",
                details = "Angriffe über offene Android-Debug-Bridge-Ports sind blockiert.",
                severity = CheckSeverity.OK,
                category = "Fernzugriff & ADB"
            )
        }
    }

    private fun checkRootAndSystemIntegrity(): HealthCheckFinding {
        val suPaths = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/system/sd/xbin/su",
            "/data/local/su",
            "/data/local/bin/su",
            "/data/local/xbin/su",
            "/su/bin/su",
            "/magisk/.core/bin/su"
        )
        val foundSuPaths = suPaths.filter { path ->
            try {
                File(path).exists()
            } catch (_: Exception) {
                false
            }
        }
        val hasTestKeys = Build.TAGS?.contains("test-keys", ignoreCase = true) == true
        val verifiedBootState = readSystemProperty("ro.boot.verifiedbootstate")
        val flashLocked = readSystemProperty("ro.boot.flash.locked")

        val pm = context.packageManager
        val foundRootApps = BackdoorRiskEvaluator.KNOWN_ROOT_OR_HOOKING_PACKAGES.filter { pkg ->
            try {
                pm.getPackageInfo(pkg, 0)
                true
            } catch (_: Exception) {
                false
            }
        }

        val indicators = mutableListOf<String>()
        if (foundSuPaths.isNotEmpty()) indicators.add("su-Binaries: ${foundSuPaths.joinToString()}")
        if (hasTestKeys) indicators.add("Unsignierter System-Build (test-keys)")
        if (foundRootApps.isNotEmpty()) indicators.add("Root-/Hooking-Pakete: ${foundRootApps.joinToString()}")
        if (verifiedBootState.equals("orange", ignoreCase = true) || verifiedBootState.equals("red", ignoreCase = true)) {
            indicators.add("Entsperrter Bootloader / Verified Boot: $verifiedBootState")
        }
        if (flashLocked == "0") {
            indicators.add("Bootloader entsperrt (flash.locked=0)")
        }

        return if (indicators.isNotEmpty()) {
            HealthCheckFinding(
                id = "root_detected",
                title = "Root-, Bootloader- oder System-Manipulation erkannt",
                summary = "Hinweise auf Root-Zugriff, entsperrten Bootloader oder Hooking-Tools gefunden.",
                details = "Gefundene Indikatoren: ${indicators.joinToString(" · ")}. Auf gerooteten Geräten könnten Schadprogramme die Systempartition verändern.",
                severity = CheckSeverity.CRITICAL,
                category = "System-Integrität"
            )
        } else {
            val vbNote = if (!verifiedBootState.isNullOrBlank()) " (Verified Boot: $verifiedBootState)" else ""
            HealthCheckFinding(
                id = "root_ok",
                title = "Keine Root- oder Bootloader-Manipulation$vbNote",
                summary = "Keine su-Binaries, Magisk/Xposed-Pakete oder test-keys erkannt.",
                details = "Ohne Root ist die Android-Systempartition schreibgeschützt – normale Apps können sich nicht ins System verlagern.",
                severity = CheckSeverity.OK,
                category = "System-Integrität"
            )
        }
    }

    private fun buildSystemRelocationFinding(
        rootDetected: Boolean,
        tamperedSystemUpdates: List<String>,
        totalSystemApps: Int
    ): HealthCheckFinding {
        return when {
            tamperedSystemUpdates.isNotEmpty() -> HealthCheckFinding(
                id = "system_relocation_warn",
                title = "${tamperedSystemUpdates.size} System-App-Update(s) aus unbekannter Quelle",
                summary = "Folgende System-Pakete wurden nicht über den Play Store/Hersteller-Store aktualisiert: ${tamperedSystemUpdates.joinToString()}.",
                details = "Prüfe diese Pakete in den App-Einstellungen und setze bei Verdacht Updates zurück ('Updates deinstallieren').",
                severity = CheckSeverity.WARNING,
                category = "System-Verlagerung",
                remediationAction = RemediationAction.OPEN_SECURITY_SETTINGS
            )
            rootDetected -> HealthCheckFinding(
                id = "system_relocation_root",
                title = "System-Verlagerung wegen Root nicht ausschließbar",
                summary = "Da Root-/Bootloader-Indikatoren vorliegen, wäre eine Veränderung der Systempartition theoretisch möglich.",
                details = "Bei Verdacht auf Kompromittierung eines gerooteten Geräts hilft nur das Neuflashen der offiziellen Hersteller-Firmware.",
                severity = CheckSeverity.CRITICAL,
                category = "System-Verlagerung"
            )
            else -> HealthCheckFinding(
                id = "system_relocation_ok",
                title = "Systempartition geschützt · $totalSystemApps System-Pakete geprüft",
                summary = "Keine System-App wurde über fremde/unbekannte Quellen überschrieben.",
                details = "Auf einem nicht-gerooteten Android-Handy ist /system schreibgeschützt (Verified Boot / dm-verity). Deinstallierte Benutzer-Apps können sich dort nicht selbst einnisten.",
                severity = CheckSeverity.OK,
                category = "System-Verlagerung"
            )
        }
    }

    private fun checkUserCaCertificates(): HealthCheckFinding {
        val userCerts = mutableListOf<String>()
        try {
            val ks = KeyStore.getInstance("AndroidCAStore")
            ks.load(null)
            val aliases = ks.aliases()
            while (aliases.hasMoreElements()) {
                val alias = aliases.nextElement()
                if (alias.startsWith("user:")) {
                    userCerts.add(alias)
                }
            }
        } catch (_: Exception) {
            // Ignore
        }

        return if (userCerts.isNotEmpty()) {
            HealthCheckFinding(
                id = "user_ca_certs",
                title = "${userCerts.size} benutzerdefinierte(s) Root-Zertifikat(e) installiert!",
                summary = "Fremde CA-Zertifikate können verschlüsselten HTTPS-Datenverkehr mitlesen (MITM).",
                details = "Entferne unbekannte Nutzerzertifikate unter Einstellungen → Sicherheit → Verschlüsselung & Anmeldedaten.",
                severity = CheckSeverity.CRITICAL,
                category = "Zertifikate & MITM",
                remediationAction = RemediationAction.OPEN_SECURITY_SETTINGS
            )
        } else {
            HealthCheckFinding(
                id = "user_ca_ok",
                title = "Keine fremden Nutzer-Zertifikate",
                summary = "Kein verdächtiges MITM-Root-Zertifikat im Benutzerspeicher.",
                details = "HTTPS vertraut nur offiziellen System-Zertifizierungsstellen.",
                severity = CheckSeverity.OK,
                category = "Zertifikate & MITM"
            )
        }
    }

    private fun checkAccessibilityAndAdmins(
        accessibilityPkgs: Set<String>,
        adminPkgs: Set<String>
    ): HealthCheckFinding {
        val pm = context.packageManager
        val nonSystemAccessibility = accessibilityPkgs.filter { !isSystemPackage(pm, it) }
        val nonSystemAdmins = adminPkgs.filter { !isSystemPackage(pm, it) }

        return if (nonSystemAccessibility.isNotEmpty() || nonSystemAdmins.isNotEmpty()) {
            val parts = mutableListOf<String>()
            if (nonSystemAccessibility.isNotEmpty()) parts.add("Bedienungshilfen: ${nonSystemAccessibility.joinToString()}")
            if (nonSystemAdmins.isNotEmpty()) parts.add("Geräte-Admins: ${nonSystemAdmins.joinToString()}")
            HealthCheckFinding(
                id = "privileged_services",
                title = "Erhöhte Rechte durch Drittanbieter-Apps aktiv",
                summary = "${nonSystemAccessibility.size} Bedienungshilfe(n) & ${nonSystemAdmins.size} Geräte-Admin(s) aktiv.",
                details = "Prüfe, ob du diese Dienste bewusst aktiviert hast: ${parts.joinToString(" · ")}.",
                severity = CheckSeverity.WARNING,
                category = "Persistenz & Vollzugriff",
                remediationAction = RemediationAction.OPEN_ACCESSIBILITY_SETTINGS
            )
        } else {
            HealthCheckFinding(
                id = "privileged_services_ok",
                title = "Keine Drittanbieter-Bedienungshilfen oder Admins",
                summary = "Keine fremde App besitzt Vollzugriff per Accessibility Service oder Device Admin.",
                details = "Kein aktiver Persistenz-Missbrauch über Bedienungshilfen oder Geräte-Administratoren.",
                severity = CheckSeverity.OK,
                category = "Persistenz & Vollzugriff"
            )
        }
    }

    private fun checkNotificationListeners(listenerPkgs: Set<String>): HealthCheckFinding {
        val pm = context.packageManager
        val thirdPartyListeners = listenerPkgs.filter { !isSystemPackage(pm, it) && it != context.packageName }

        return if (thirdPartyListeners.isNotEmpty()) {
            HealthCheckFinding(
                id = "notification_listeners",
                title = "${thirdPartyListeners.size} App(s) mit Benachrichtigungs-Zugriff",
                summary = "Apps mit diesem Recht können eingehende SMS-Codes (2FA), WhatsApp & Banking-Hinweise mitlesen.",
                details = "Aktive Drittanbieter-Listener: ${thirdPartyListeners.joinToString()}. Entziehe unbekannten Apps sofort den Zugriff.",
                severity = CheckSeverity.WARNING,
                category = "Nachrichten-Spionage",
                remediationAction = RemediationAction.OPEN_NOTIFICATION_LISTENER_SETTINGS
            )
        } else {
            HealthCheckFinding(
                id = "notification_listeners_ok",
                title = "Kein fremder Benachrichtigungs-Zugriff aktiv",
                summary = "Keine Drittanbieter-App liest deine Benachrichtigungen oder 2FA-Codes mit.",
                details = "Notification-Listener-Berechtigungen sind sauber.",
                severity = CheckSeverity.OK,
                category = "Nachrichten-Spionage"
            )
        }
    }

    private fun checkThirdPartyKeyboards(keyboardPkgs: Set<String>): HealthCheckFinding {
        val pm = context.packageManager
        val thirdPartyKeyboards = keyboardPkgs.filter { !isSystemPackage(pm, it) }
        val sideloadedKeyboards = thirdPartyKeyboards.filter { pkg ->
            BackdoorRiskEvaluator.isSideloadedInstaller(getInstallerPackage(pm, pkg))
        }

        return when {
            sideloadedKeyboards.isNotEmpty() -> HealthCheckFinding(
                id = "sideloaded_keyboard",
                title = "Sideloaded Tastatur-App aktiv (Keylogger-Risiko!)",
                summary = "Eine nicht aus dem Play Store stammende Tastatur ist aktiviert: ${sideloadedKeyboards.joinToString()}.",
                details = "Tastaturen können jedes eingegebene Passwort mitlesen. Deaktiviere unbekannte Tastaturen sofort!",
                severity = CheckSeverity.CRITICAL,
                category = "Keylogger-Prüfung",
                remediationAction = RemediationAction.OPEN_INPUT_METHOD_SETTINGS
            )
            thirdPartyKeyboards.isNotEmpty() -> HealthCheckFinding(
                id = "third_party_keyboard",
                title = "${thirdPartyKeyboards.size} Drittanbieter-Tastatur(en) aktiviert",
                summary = "Aktivierte Tastaturen: ${thirdPartyKeyboards.joinToString()}.",
                details = "Nutze für sensible Passwörter möglichst nur vertrauenswürdige Standard-Tastaturen (z. B. Gboard / Samsung Keyboard).",
                severity = CheckSeverity.INFO,
                category = "Keylogger-Prüfung",
                remediationAction = RemediationAction.OPEN_INPUT_METHOD_SETTINGS
            )
            else -> HealthCheckFinding(
                id = "keyboard_ok",
                title = "Nur System-Tastaturen aktiviert",
                summary = "Keine verdächtige Drittanbieter- oder Keylogger-Tastatur erkannt.",
                details = "Deine Eingabemethoden stammen ausschließlich vom System.",
                severity = CheckSeverity.OK,
                category = "Keylogger-Prüfung"
            )
        }
    }

    private fun checkPlayProtectStatus(): HealthCheckFinding {
        val resolver = context.contentResolver
        val verifierEnabled = try {
            Settings.Global.getInt(resolver, "package_verifier_enable", 1)
        } catch (_: Exception) {
            1
        }
        val consent = try {
            Settings.Secure.getInt(resolver, "package_verifier_user_consent", 1)
        } catch (_: Exception) {
            1
        }

        return if (verifierEnabled == 0 || consent < 0) {
            HealthCheckFinding(
                id = "play_protect_off",
                title = "App-Prüfung (Play Protect) ist deaktiviert!",
                summary = "Schadsoftware schaltet häufig Google Play Protect ab, um unbemerkt weitere Apps nachzuladen.",
                details = "Öffne den Google Play Store → Profilbild → Play Protect und aktiviere 'Apps mit Play Protect scannen' wieder.",
                severity = CheckSeverity.WARNING,
                category = "System-Schutz",
                remediationAction = RemediationAction.OPEN_SECURITY_SETTINGS
            )
        } else {
            HealthCheckFinding(
                id = "play_protect_ok",
                title = "Android App-Verifizierung aktiv",
                summary = "Die systemseitige App-Überprüfung (Play Protect) wurde nicht deaktiviert.",
                details = "Neu installierte Pakete werden zusätzlich vom System geprüft.",
                severity = CheckSeverity.OK,
                category = "System-Schutz"
            )
        }
    }

    private fun checkDeviceLockAndEncryption(): HealthCheckFinding {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val isDeviceSecure = keyguard?.isDeviceSecure == true
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        val encryptionStatus = dpm?.storageEncryptionStatus ?: DevicePolicyManager.ENCRYPTION_STATUS_UNSUPPORTED
        val isEncrypted = encryptionStatus == DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE ||
            encryptionStatus == DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_PER_USER

        return when {
            !isDeviceSecure -> HealthCheckFinding(
                id = "lock_missing",
                title = "Keine sichere Displaysperre erkannt",
                summary = "Das Gerät hat keine PIN-, Passwort- oder Biometrie-Sperre.",
                details = "Richte eine sichere Displaysperre in den Android-Sicherheitseinstellungen ein.",
                severity = CheckSeverity.CRITICAL,
                category = "Geräteschutz",
                remediationAction = RemediationAction.OPEN_SECURITY_SETTINGS
            )
            !isEncrypted -> HealthCheckFinding(
                id = "encryption_warn",
                title = "Gerätespeicher-Verschlüsselung unklar",
                summary = "Displaysperre ist aktiv, Verschlüsselungsstatus konnte nicht bestätigt werden.",
                details = "Prüfe unter Sicherheit → Verschlüsselung, dass der Speicher verschlüsselt ist.",
                severity = CheckSeverity.WARNING,
                category = "Geräteschutz",
                remediationAction = RemediationAction.OPEN_SECURITY_SETTINGS
            )
            else -> HealthCheckFinding(
                id = "device_lock_ok",
                title = "Displaysperre & Speicherverschlüsselung aktiv",
                summary = "Sperrbildschirm und Android-Speicherverschlüsselung sind aktiv.",
                details = "Lokale Daten sind im gesperrten Zustand kryptografisch abgesichert.",
                severity = CheckSeverity.OK,
                category = "Geräteschutz"
            )
        }
    }

    private fun checkSecurityPatchLevel(): HealthCheckFinding {
        val patch = Build.VERSION.SECURITY_PATCH
        val ageDays = BackdoorRiskEvaluator.evaluateSecurityPatchAgeDays(patch)
        return when {
            ageDays == null -> HealthCheckFinding(
                id = "patch_unknown",
                title = "Sicherheits-Patchstand: $patch",
                summary = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}).",
                details = "Prüfe regelmäßig auf Android-Sicherheitsupdates.",
                severity = CheckSeverity.INFO,
                category = "System-Updates"
            )
            ageDays > 180 -> HealthCheckFinding(
                id = "patch_outdated",
                title = "Android-Sicherheitsupdate veraltet ($patch)",
                summary = "Der letzte Sicherheitspatch ist über ${ageDays / 30} Monate alt.",
                details = "Prüfe auf System- & Google-Play-Systemupdates.",
                severity = CheckSeverity.WARNING,
                category = "System-Updates",
                remediationAction = RemediationAction.OPEN_SECURITY_SETTINGS
            )
            else -> HealthCheckFinding(
                id = "patch_ok",
                title = "Android-Sicherheitsupdate aktuell ($patch)",
                summary = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · vor ca. $ageDays Tagen gepatcht.",
                details = "System-Patchlevel ist aktuell.",
                severity = CheckSeverity.OK,
                category = "System-Updates"
            )
        }
    }

    private fun checkWebViewEngine(): HealthCheckFinding {
        val webViewPkg = WebViewCompat.getCurrentWebViewPackage(context)
        val version = webViewPkg?.versionName ?: "Unbekannt"
        val majorVersion = version.substringBefore('.').toIntOrNull() ?: 0
        return if (majorVersion in 1..119) {
            HealthCheckFinding(
                id = "webview_old",
                title = "Veraltete WebView-Engine ($version)",
                summary = "Bitte Android System WebView im Play Store aktualisieren!",
                details = "Eine aktuelle WebView schließt Browser-Sicherheitslücken.",
                severity = CheckSeverity.WARNING,
                category = "Browser-Engine"
            )
        } else {
            HealthCheckFinding(
                id = "webview_ok",
                title = "WebView-Engine aktuell ($version)",
                summary = "Provider: ${webViewPkg?.packageName ?: "Android System WebView"}",
                details = "Safe Browsing, HTTPS-Only und Werbeblocker laufen auf einer modernen Browser-Engine.",
                severity = CheckSeverity.OK,
                category = "Browser-Engine"
            )
        }
    }

    private data class AppScanOutput(
        val userAppCount: Int,
        val systemAppCount: Int,
        val untrustedSystemUpdates: List<String>,
        val suspiciousApps: List<SuspiciousAppFinding>,
        val recentApps: List<RecentInstalledApp>,
        val signatureReports: List<ApkSignatureReport>
    )

    private fun scanInstalledApps(
        enabledAccessibilityPackages: Set<String>,
        activeDeviceAdminPackages: Set<String>,
        notificationListenerPackages: Set<String>,
        enabledKeyboardPackages: Set<String>,
        userTrustedPackages: Set<String>
    ): AppScanOutput {
        val pm = context.packageManager
        val launchablePackages = getLaunchablePackageNames(pm)
        val packages: List<PackageInfo> = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
            }
        } catch (_: Exception) {
            emptyList()
        }

        val now = System.currentTimeMillis()
        var userAppCount = 0
        var systemAppCount = 0
        val untrustedSystemUpdates = mutableListOf<String>()
        val suspicious = mutableListOf<SuspiciousAppFinding>()
        val recentApps = mutableListOf<RecentInstalledApp>()
        val signatureReports = mutableListOf<ApkSignatureReport>()

        for (pkgInfo in packages) {
            val appInfo = pkgInfo.applicationInfo ?: continue
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val isUpdatedSystem = (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            val treatAsSystem = isSystem || isUpdatedSystem
            val installer = getInstallerPackage(pm, pkgInfo.packageName)
            val isSideloaded = BackdoorRiskEvaluator.isSideloadedInstaller(installer)

            val label = try {
                appInfo.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkgInfo.packageName }
            } catch (_: Exception) {
                pkgInfo.packageName
            }

            // Perform real cryptographic checkSignatures() + X.509 certificate inspection
            val sigReport = ApkSignatureInspector.inspectPackage(
                pm = pm,
                packageName = pkgInfo.packageName,
                selfPackageName = context.packageName,
                appName = label,
                isSystemApp = treatAsSystem,
                isSideloaded = isSideloaded
            )
            signatureReports.add(sigReport)

            val isOemOrPlatformSigned = sigReport.trustLevel == SignatureTrustLevel.PLATFORM_SYSTEM ||
                sigReport.trustLevel == SignatureTrustLevel.VERIFIED_OEM
            val isOwnDeveloperSigned = sigReport.trustLevel == SignatureTrustLevel.OWN_DEVELOPER_KEY
            val isAuthenticMetaSystem = sigReport.isPreinstalledMetaBloatware &&
                (sigReport.signerSubject.contains("Facebook", ignoreCase = true) ||
                    sigReport.signerSubject.contains("Meta", ignoreCase = true))

            if (treatAsSystem) {
                systemAppCount++
                if (isUpdatedSystem && !isOemOrPlatformSigned &&
                    !isAuthenticMetaSystem &&
                    installer != null && isSideloaded
                ) {
                    untrustedSystemUpdates.add(pkgInfo.packageName)
                }
            } else {
                userAppCount++
            }

            val grantedPermissions = mutableSetOf<String>()
            val reqPerms = pkgInfo.requestedPermissions
            val reqFlags = pkgInfo.requestedPermissionsFlags
            if (reqPerms != null && reqFlags != null) {
                for (i in reqPerms.indices) {
                    if ((reqFlags[i] and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0) {
                        grantedPermissions.add(reqPerms[i])
                    }
                }
            }

            val hasIcon = pkgInfo.packageName in launchablePackages

            // Collect recently installed non-system apps (last 14 days) to help spot companion droppers
            if (!treatAsSystem && pkgInfo.packageName != context.packageName &&
                pkgInfo.firstInstallTime > 0L && (now - pkgInfo.firstInstallTime) <= FOURTEEN_DAYS_MS
            ) {
                recentApps.add(
                    RecentInstalledApp(
                        packageName = pkgInfo.packageName,
                        appName = label,
                        installerPackage = installer,
                        isSideloaded = isSideloaded,
                        canInstallPackages = "android.permission.REQUEST_INSTALL_PACKAGES" in grantedPermissions,
                        hasLauncherIcon = hasIcon,
                        firstInstallTimeMs = pkgInfo.firstInstallTime
                    )
                )
            }

            val input = BackdoorRiskEvaluator.InstalledAppInput(
                packageName = pkgInfo.packageName,
                appName = label,
                isSystemApp = treatAsSystem,
                isUpdatedSystemApp = isUpdatedSystem,
                isVerifiedPlatformOrOemSigned = isOemOrPlatformSigned,
                isOwnDeveloperSigned = isOwnDeveloperSigned,
                isPreinstalledVendorApp = isAuthenticMetaSystem,
                isDebugSigned = sigReport.isDebugSigned,
                installerPackage = installer,
                hasLauncherIcon = hasIcon,
                grantedPermissions = grantedPermissions,
                hasAccessibilityService = pkgInfo.packageName in enabledAccessibilityPackages,
                isDeviceAdmin = pkgInfo.packageName in activeDeviceAdminPackages,
                isNotificationListener = pkgInfo.packageName in notificationListenerPackages,
                isEnabledKeyboard = pkgInfo.packageName in enabledKeyboardPackages,
                firstInstallTimeMs = pkgInfo.firstInstallTime
            )

            BackdoorRiskEvaluator.evaluateAppRisk(input, context.packageName, userTrustedPackages)?.let { finding ->
                suspicious.add(
                    finding.copy(
                        signatureSummary = "${sigReport.trustLevel.label} (${sigReport.signerSubject})",
                        sha256Short = sigReport.sha256Fingerprint.take(23) + "…"
                    )
                )
            }
        }

        // Sort signature inspector list: unverified/debug/Meta preload first, then alphabetical
        val sortedSigReports = signatureReports.sortedWith(
            compareBy<ApkSignatureReport>(
                {
                    when (it.trustLevel) {
                        SignatureTrustLevel.DEBUG_KEY_DANGER -> 0
                        SignatureTrustLevel.UNVERIFIED_SIDELOAD -> 1
                        SignatureTrustLevel.VERIFIED_VENDOR_PRELOAD -> 2
                        SignatureTrustLevel.OWN_DEVELOPER_KEY -> 3
                        SignatureTrustLevel.TRUSTED_STORE_THIRD_PARTY -> 4
                        SignatureTrustLevel.VERIFIED_OEM -> 5
                        SignatureTrustLevel.PLATFORM_SYSTEM -> 6
                    }
                },
                { it.appName.lowercase() }
            )
        )

        return AppScanOutput(
            userAppCount = userAppCount,
            systemAppCount = systemAppCount,
            untrustedSystemUpdates = untrustedSystemUpdates,
            suspiciousApps = suspicious,
            recentApps = recentApps,
            signatureReports = sortedSigReports
        )
    }

    private fun getEnabledComponentPackages(secureSettingKey: String): Set<String> {
        val enabled = try {
            Settings.Secure.getString(context.contentResolver, secureSettingKey)
        } catch (_: Exception) {
            null
        } ?: return emptySet()

        return enabled
            .split(':')
            .mapNotNull { entry -> entry.substringBefore('/').trim().takeIf { it.isNotEmpty() } }
            .toSet()
    }

    private fun getActiveDeviceAdminPackages(): Set<String> {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return emptySet()
        return dpm.activeAdmins?.map { it.packageName }?.toSet() ?: emptySet()
    }

    private fun getInstallerPackage(pm: PackageManager, packageName: String): String? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(packageName)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun getLaunchablePackageNames(pm: PackageManager): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        return resolved.mapNotNull { it.activityInfo?.packageName }.toSet()
    }

    private fun isSystemPackage(pm: PackageManager, packageName: String): Boolean {
        return try {
            val info = pm.getApplicationInfo(packageName, 0)
            (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        } catch (_: Exception) {
            false
        }
    }

    private fun readSystemProperty(key: String): String? {
        return try {
            val clazz = Class.forName("android.os.SystemProperties")
            val get = clazz.getMethod("get", String::class.java)
            (get.invoke(null, key) as? String)?.trim()?.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }
}
