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
import com.officialmelock.sunglasses.i18n.trNonCompose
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
                    title = trNonCompose("App- & Backdoor-Scan unauffällig", "App & Backdoor Scan Clean"),
                    summary = trNonCompose(
                        "${scanResult.userAppCount} Benutzer-Apps geprüft – keine aktiven Spyware-/Backdoor-Muster gefunden.",
                        "${scanResult.userAppCount} user apps scanned – no active spyware or backdoor patterns detected."
                    ),
                    details = trNonCompose(
                        "Geprüft wurden Installationsquelle (Sideloading), versteckte Apps ohne Icon, Dropper-Rechte, Überwachungs-Kombinationen sowie bekannte RAT-/Stalkerware-Signaturen.",
                        "Audited install source (sideloading), hidden iconless apps, dropper permissions, surveillance combos, and known RAT/stalkerware signatures."
                    ),
                    severity = CheckSeverity.OK,
                    category = trNonCompose("Backdoor-Scan", "Backdoor Scan")
                )
            )
        } else {
            val criticalCount = scanResult.suspiciousApps.count { it.severity == CheckSeverity.CRITICAL }
            findings.add(
                HealthCheckFinding(
                    id = "app_scan_summary",
                    title = trNonCompose(
                        "${scanResult.suspiciousApps.size} auffällige App(s) gefunden",
                        "${scanResult.suspiciousApps.size} suspicious app(s) detected"
                    ),
                    summary = if (criticalCount > 0) {
                        trNonCompose(
                            "$criticalCount kritische und ${scanResult.suspiciousApps.size - criticalCount} prüfenswerte App(s) unter ${scanResult.userAppCount} Benutzer-Apps.",
                            "$criticalCount critical and ${scanResult.suspiciousApps.size - criticalCount} review-worthy app(s) among ${scanResult.userAppCount} user apps."
                        )
                    } else {
                        trNonCompose(
                            "${scanResult.suspiciousApps.size} App(s) mit erhöhtem Risikoprofil unter ${scanResult.userAppCount} Benutzer-Apps.",
                            "${scanResult.suspiciousApps.size} app(s) with an elevated risk profile among ${scanResult.userAppCount} user apps."
                        )
                    },
                    details = trNonCompose(
                        "Prüfe die unten gelisteten Apps inklusive Installationsdatum & Berechtigungen. Unbekannte Apps solltest du sofort deinstallieren.",
                        "Review the apps listed below including install dates & permissions. Uninstall any unfamiliar apps immediately."
                    ),
                    severity = if (criticalCount > 0) CheckSeverity.CRITICAL else CheckSeverity.WARNING,
                    category = trNonCompose("Backdoor-Scan", "Backdoor Scan")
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

        val catAdb = trNonCompose("Fernzugriff & ADB", "Remote Access & ADB")
        return when {
            adbWifiEnabled -> HealthCheckFinding(
                id = "adb_wifi",
                title = trNonCompose("WLAN-Debugging (Wireless ADB) ist AKTIV!", "Wireless Debugging (Wireless ADB) is ACTIVE!"),
                summary = trNonCompose(
                    "Hohes Backdoor-Risiko: Angreifer im gleichen Netzwerk (z. B. über Tools wie PhoneSploit) können ADB-Ports angreifen.",
                    "High backdoor risk: attackers on the same network (e.g., via tools like PhoneSploit) can exploit exposed ADB ports."
                ),
                details = trNonCompose(
                    "Deaktiviere sofort 'Kabelloses Debugging' und 'USB-Debugging' in den Entwickleroptionen.",
                    "Immediately disable 'Wireless debugging' and 'USB debugging' in Developer Options."
                ),
                severity = CheckSeverity.CRITICAL,
                category = catAdb,
                remediationAction = RemediationAction.OPEN_DEVELOPER_SETTINGS
            )
            adbEnabled -> HealthCheckFinding(
                id = "adb_usb",
                title = trNonCompose("USB-Debugging (ADB) ist aktiviert", "USB Debugging (ADB) is enabled"),
                summary = trNonCompose("Ermöglicht PCs direkten Systemzugriff über USB.", "Allows connected PCs direct system access over USB."),
                details = trNonCompose(
                    "Schalte USB-Debugging nach der Installation über Android Studio wieder aus, um dein Gerät bestmöglich abzusichern.",
                    "Turn off USB debugging after finishing PC installations to harden your device."
                ),
                severity = CheckSeverity.WARNING,
                category = catAdb,
                remediationAction = RemediationAction.OPEN_DEVELOPER_SETTINGS
            )
            devOptionsEnabled -> HealthCheckFinding(
                id = "dev_mode",
                title = trNonCompose("Entwickleroptionen sichtbar (ADB sicher aus)", "Developer Options visible (ADB safely off)"),
                summary = trNonCompose("USB- und WLAN-Debugging sind deaktiviert.", "USB and Wireless debugging are disabled."),
                details = trNonCompose("Kein offener ADB-Zugang erkannt.", "No exposed ADB debug interface detected."),
                severity = CheckSeverity.INFO,
                category = catAdb,
                remediationAction = RemediationAction.OPEN_DEVELOPER_SETTINGS
            )
            else -> HealthCheckFinding(
                id = "adb_ok",
                title = trNonCompose("ADB & Fern-Debugging deaktiviert", "ADB & Remote Debugging disabled"),
                summary = trNonCompose("Kein aktives USB- oder WLAN-Debugging erkannt.", "No active USB or Wireless debugging detected."),
                details = trNonCompose(
                    "Angriffe über offene Android-Debug-Bridge-Ports sind blockiert.",
                    "Attacks over exposed Android Debug Bridge ports are blocked."
                ),
                severity = CheckSeverity.OK,
                category = catAdb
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
        if (foundSuPaths.isNotEmpty()) indicators.add(trNonCompose("su-Binaries: ${foundSuPaths.joinToString()}", "su binaries: ${foundSuPaths.joinToString()}"))
        if (hasTestKeys) indicators.add(trNonCompose("Unsignierter System-Build (test-keys)", "Unsigned system build (test-keys)"))
        if (foundRootApps.isNotEmpty()) indicators.add(trNonCompose("Root-/Hooking-Pakete: ${foundRootApps.joinToString()}", "Root/hooking packages: ${foundRootApps.joinToString()}"))
        if (verifiedBootState.equals("orange", ignoreCase = true) || verifiedBootState.equals("red", ignoreCase = true)) {
            indicators.add(trNonCompose("Entsperrter Bootloader / Verified Boot: $verifiedBootState", "Unlocked bootloader / Verified Boot: $verifiedBootState"))
        }
        if (flashLocked == "0") {
            indicators.add(trNonCompose("Bootloader entsperrt (flash.locked=0)", "Bootloader unlocked (flash.locked=0)"))
        }

        val catIntegrity = trNonCompose("System-Integrität", "System Integrity")
        return if (indicators.isNotEmpty()) {
            HealthCheckFinding(
                id = "root_detected",
                title = trNonCompose("Root-, Bootloader- oder System-Manipulation erkannt", "Root, Bootloader, or System Tampering Detected"),
                summary = trNonCompose(
                    "Hinweise auf Root-Zugriff, entsperrten Bootloader oder Hooking-Tools gefunden.",
                    "Indicators of root access, unlocked bootloader, or hooking frameworks were found."
                ),
                details = trNonCompose(
                    "Gefundene Indikatoren: ${indicators.joinToString(" · ")}. Auf gerooteten Geräten könnten Schadprogramme die Systempartition verändern.",
                    "Detected indicators: ${indicators.joinToString(" · ")}. On rooted devices, malware may be able to modify the system partition."
                ),
                severity = CheckSeverity.CRITICAL,
                category = catIntegrity
            )
        } else {
            val vbNote = if (!verifiedBootState.isNullOrBlank()) " (Verified Boot: $verifiedBootState)" else ""
            HealthCheckFinding(
                id = "root_ok",
                title = trNonCompose("Keine Root- oder Bootloader-Manipulation$vbNote", "No Root or Bootloader Tampering$vbNote"),
                summary = trNonCompose(
                    "Keine su-Binaries, Magisk/Xposed-Pakete oder test-keys erkannt.",
                    "No su binaries, Magisk/Xposed packages, or test-keys detected."
                ),
                details = trNonCompose(
                    "Ohne Root ist die Android-Systempartition schreibgeschützt – normale Apps können sich nicht ins System verlagern.",
                    "Without root, Android's system partition is read-only – regular apps cannot relocate themselves into /system."
                ),
                severity = CheckSeverity.OK,
                category = catIntegrity
            )
        }
    }

    private fun buildSystemRelocationFinding(
        rootDetected: Boolean,
        tamperedSystemUpdates: List<String>,
        totalSystemApps: Int
    ): HealthCheckFinding {
        val catReloc = trNonCompose("System-Verlagerung", "System Partition Audit")
        return when {
            tamperedSystemUpdates.isNotEmpty() -> HealthCheckFinding(
                id = "system_relocation_warn",
                title = trNonCompose(
                    "${tamperedSystemUpdates.size} System-App-Update(s) aus unbekannter Quelle",
                    "${tamperedSystemUpdates.size} system app update(s) from unknown source"
                ),
                summary = trNonCompose(
                    "Folgende System-Pakete wurden nicht über den Play Store/Hersteller-Store aktualisiert: ${tamperedSystemUpdates.joinToString()}.",
                    "The following system packages were not updated via Play Store or OEM store: ${tamperedSystemUpdates.joinToString()}."
                ),
                details = trNonCompose(
                    "Prüfe diese Pakete in den App-Einstellungen und setze bei Verdacht Updates zurück ('Updates deinstallieren').",
                    "Inspect these packages in App Settings and choose 'Uninstall updates' if suspicious."
                ),
                severity = CheckSeverity.WARNING,
                category = catReloc,
                remediationAction = RemediationAction.OPEN_SECURITY_SETTINGS
            )
            rootDetected -> HealthCheckFinding(
                id = "system_relocation_root",
                title = trNonCompose(
                    "System-Verlagerung wegen Root nicht ausschließbar",
                    "System relocation cannot be ruled out due to root"
                ),
                summary = trNonCompose(
                    "Da Root-/Bootloader-Indikatoren vorliegen, wäre eine Veränderung der Systempartition theoretisch möglich.",
                    "Because root/bootloader indicators are present, system partition modification is theoretically possible."
                ),
                details = trNonCompose(
                    "Bei Verdacht auf Kompromittierung eines gerooteten Geräts hilft nur das Neuflashen der offiziellen Hersteller-Firmware.",
                    "If a rooted device is suspected to be compromised, only reflashing official stock firmware guarantees removal."
                ),
                severity = CheckSeverity.CRITICAL,
                category = catReloc
            )
            else -> HealthCheckFinding(
                id = "system_relocation_ok",
                title = trNonCompose(
                    "Systempartition geschützt · $totalSystemApps System-Pakete geprüft",
                    "System partition protected · $totalSystemApps system packages audited"
                ),
                summary = trNonCompose(
                    "Keine System-App wurde über fremde/unbekannte Quellen überschrieben.",
                    "No system app was overwritten from untrusted or unknown sources."
                ),
                details = trNonCompose(
                    "Auf einem nicht-gerooteten Android-Handy ist /system schreibgeschützt (Verified Boot / dm-verity). Deinstallierte Benutzer-Apps können sich dort nicht selbst einnisten.",
                    "On a non-rooted Android device, /system is read-only (Verified Boot / dm-verity). Uninstalled user apps cannot persist there."
                ),
                severity = CheckSeverity.OK,
                category = catReloc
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

        val catMitm = trNonCompose("Zertifikate & MITM", "Certificates & MITM")
        return if (userCerts.isNotEmpty()) {
            HealthCheckFinding(
                id = "user_ca_certs",
                title = trNonCompose(
                    "${userCerts.size} benutzerdefinierte(s) Root-Zertifikat(e) installiert!",
                    "${userCerts.size} user-installed root certificate(s) detected!"
                ),
                summary = trNonCompose(
                    "Fremde CA-Zertifikate können verschlüsselten HTTPS-Datenverkehr mitlesen (MITM).",
                    "Foreign CA certificates can intercept and decrypt HTTPS traffic (MITM)."
                ),
                details = trNonCompose(
                    "Entferne unbekannte Nutzerzertifikate unter Einstellungen → Sicherheit → Verschlüsselung & Anmeldedaten.",
                    "Remove unfamiliar user certificates under Settings → Security → Encryption & credentials."
                ),
                severity = CheckSeverity.CRITICAL,
                category = catMitm,
                remediationAction = RemediationAction.OPEN_SECURITY_SETTINGS
            )
        } else {
            HealthCheckFinding(
                id = "user_ca_ok",
                title = trNonCompose("Keine fremden Nutzer-Zertifikate", "No foreign user certificates"),
                summary = trNonCompose(
                    "Kein verdächtiges MITM-Root-Zertifikat im Benutzerspeicher.",
                    "No suspicious MITM root certificate found in the user trust store."
                ),
                details = trNonCompose(
                    "HTTPS vertraut nur offiziellen System-Zertifizierungsstellen.",
                    "HTTPS trusts only official system Certificate Authorities."
                ),
                severity = CheckSeverity.OK,
                category = catMitm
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

        val catPersist = trNonCompose("Persistenz & Vollzugriff", "Persistence & Full Access")
        return if (nonSystemAccessibility.isNotEmpty() || nonSystemAdmins.isNotEmpty()) {
            val parts = mutableListOf<String>()
            if (nonSystemAccessibility.isNotEmpty()) {
                parts.add(trNonCompose("Bedienungshilfen: ${nonSystemAccessibility.joinToString()}", "Accessibility: ${nonSystemAccessibility.joinToString()}"))
            }
            if (nonSystemAdmins.isNotEmpty()) {
                parts.add(trNonCompose("Geräte-Admins: ${nonSystemAdmins.joinToString()}", "Device Admins: ${nonSystemAdmins.joinToString()}"))
            }
            HealthCheckFinding(
                id = "privileged_services",
                title = trNonCompose("Erhöhte Rechte durch Drittanbieter-Apps aktiv", "Elevated third-party privileges active"),
                summary = trNonCompose(
                    "${nonSystemAccessibility.size} Bedienungshilfe(n) & ${nonSystemAdmins.size} Geräte-Admin(s) aktiv.",
                    "${nonSystemAccessibility.size} accessibility service(s) & ${nonSystemAdmins.size} device admin(s) active."
                ),
                details = trNonCompose(
                    "Prüfe, ob du diese Dienste bewusst aktiviert hast: ${parts.joinToString(" · ")}.",
                    "Verify you intentionally enabled these services: ${parts.joinToString(" · ")}."
                ),
                severity = CheckSeverity.WARNING,
                category = catPersist,
                remediationAction = RemediationAction.OPEN_ACCESSIBILITY_SETTINGS
            )
        } else {
            HealthCheckFinding(
                id = "privileged_services_ok",
                title = trNonCompose("Keine Drittanbieter-Bedienungshilfen oder Admins", "No third-party accessibility or device admins"),
                summary = trNonCompose(
                    "Keine fremde App besitzt Vollzugriff per Accessibility Service oder Device Admin.",
                    "No third-party app holds full control via Accessibility Service or Device Admin."
                ),
                details = trNonCompose(
                    "Kein aktiver Persistenz-Missbrauch über Bedienungshilfen oder Geräte-Administratoren.",
                    "No active persistence abuse detected via Accessibility Services or Device Administrators."
                ),
                severity = CheckSeverity.OK,
                category = catPersist
            )
        }
    }

    private fun checkNotificationListeners(listenerPkgs: Set<String>): HealthCheckFinding {
        val pm = context.packageManager
        val thirdPartyListeners = listenerPkgs.filter { !isSystemPackage(pm, it) && it != context.packageName }

        val catNotif = trNonCompose("Nachrichten-Spionage", "Notification Spying")
        return if (thirdPartyListeners.isNotEmpty()) {
            HealthCheckFinding(
                id = "notification_listeners",
                title = trNonCompose(
                    "${thirdPartyListeners.size} App(s) mit Benachrichtigungs-Zugriff",
                    "${thirdPartyListeners.size} app(s) with Notification Access"
                ),
                summary = trNonCompose(
                    "Apps mit diesem Recht können eingehende SMS-Codes (2FA), WhatsApp & Banking-Hinweise mitlesen.",
                    "Apps with this permission can read incoming 2FA SMS codes, WhatsApp messages & banking alerts."
                ),
                details = trNonCompose(
                    "Aktive Drittanbieter-Listener: ${thirdPartyListeners.joinToString()}. Entziehe unbekannten Apps sofort den Zugriff.",
                    "Active third-party listeners: ${thirdPartyListeners.joinToString()}. Revoke access for any unknown apps."
                ),
                severity = CheckSeverity.WARNING,
                category = catNotif,
                remediationAction = RemediationAction.OPEN_NOTIFICATION_LISTENER_SETTINGS
            )
        } else {
            HealthCheckFinding(
                id = "notification_listeners_ok",
                title = trNonCompose("Kein fremder Benachrichtigungs-Zugriff aktiv", "No third-party notification listeners active"),
                summary = trNonCompose(
                    "Keine Drittanbieter-App liest deine Benachrichtigungen oder 2FA-Codes mit.",
                    "No third-party app is reading your notifications or 2FA codes."
                ),
                details = trNonCompose("Notification-Listener-Berechtigungen sind sauber.", "Notification listener permissions are clean."),
                severity = CheckSeverity.OK,
                category = catNotif
            )
        }
    }

    private fun checkThirdPartyKeyboards(keyboardPkgs: Set<String>): HealthCheckFinding {
        val pm = context.packageManager
        val thirdPartyKeyboards = keyboardPkgs.filter { !isSystemPackage(pm, it) }
        val sideloadedKeyboards = thirdPartyKeyboards.filter { pkg ->
            BackdoorRiskEvaluator.isSideloadedInstaller(getInstallerPackage(pm, pkg))
        }

        val catKeylogger = trNonCompose("Keylogger-Prüfung", "Keylogger Check")
        return when {
            sideloadedKeyboards.isNotEmpty() -> HealthCheckFinding(
                id = "sideloaded_keyboard",
                title = trNonCompose(
                    "Sideloaded Tastatur-App aktiv (Keylogger-Risiko!)",
                    "Sideloaded keyboard app enabled (Keylogger risk!)"
                ),
                summary = trNonCompose(
                    "Eine nicht aus dem Play Store stammende Tastatur ist aktiviert: ${sideloadedKeyboards.joinToString()}.",
                    "A keyboard installed outside official app stores is active: ${sideloadedKeyboards.joinToString()}."
                ),
                details = trNonCompose(
                    "Tastaturen können jedes eingegebene Passwort mitlesen. Deaktiviere unbekannte Tastaturen sofort!",
                    "Keyboards can capture every password you type. Disable unfamiliar keyboards immediately!"
                ),
                severity = CheckSeverity.CRITICAL,
                category = catKeylogger,
                remediationAction = RemediationAction.OPEN_INPUT_METHOD_SETTINGS
            )
            thirdPartyKeyboards.isNotEmpty() -> HealthCheckFinding(
                id = "third_party_keyboard",
                title = trNonCompose(
                    "${thirdPartyKeyboards.size} Drittanbieter-Tastatur(en) aktiviert",
                    "${thirdPartyKeyboards.size} third-party keyboard(s) enabled"
                ),
                summary = trNonCompose(
                    "Aktivierte Tastaturen: ${thirdPartyKeyboards.joinToString()}.",
                    "Enabled keyboards: ${thirdPartyKeyboards.joinToString()}."
                ),
                details = trNonCompose(
                    "Nutze für sensible Passwörter möglichst nur vertrauenswürdige Standard-Tastaturen (z. B. Gboard / Samsung Keyboard).",
                    "For sensitive passwords, prefer trusted default keyboards (e.g., Gboard or Samsung Keyboard)."
                ),
                severity = CheckSeverity.INFO,
                category = catKeylogger,
                remediationAction = RemediationAction.OPEN_INPUT_METHOD_SETTINGS
            )
            else -> HealthCheckFinding(
                id = "keyboard_ok",
                title = trNonCompose("Nur System-Tastaturen aktiviert", "Only system keyboards enabled"),
                summary = trNonCompose(
                    "Keine verdächtige Drittanbieter- oder Keylogger-Tastatur erkannt.",
                    "No suspicious third-party or keylogger keyboard detected."
                ),
                details = trNonCompose(
                    "Deine Eingabemethoden stammen ausschließlich vom System.",
                    "All enabled input methods come exclusively from the system."
                ),
                severity = CheckSeverity.OK,
                category = catKeylogger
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

        val catProt = trNonCompose("System-Schutz", "System Protection")
        return if (verifierEnabled == 0 || consent < 0) {
            HealthCheckFinding(
                id = "play_protect_off",
                title = trNonCompose("App-Prüfung (Play Protect) ist deaktiviert!", "App Verification (Play Protect) is disabled!"),
                summary = trNonCompose(
                    "Schadsoftware schaltet häufig Google Play Protect ab, um unbemerkt weitere Apps nachzuladen.",
                    "Malware often disables Google Play Protect to silently install additional payloads."
                ),
                details = trNonCompose(
                    "Öffne den Google Play Store → Profilbild → Play Protect und aktiviere 'Apps mit Play Protect scannen' wieder.",
                    "Open Google Play Store → Profile icon → Play Protect and re-enable 'Scan apps with Play Protect'."
                ),
                severity = CheckSeverity.WARNING,
                category = catProt,
                remediationAction = RemediationAction.OPEN_SECURITY_SETTINGS
            )
        } else {
            HealthCheckFinding(
                id = "play_protect_ok",
                title = trNonCompose("Android App-Verifizierung aktiv", "Android App Verification active"),
                summary = trNonCompose(
                    "Die systemseitige App-Überprüfung (Play Protect) wurde nicht deaktiviert.",
                    "System app verification (Play Protect) has not been disabled."
                ),
                details = trNonCompose(
                    "Neu installierte Pakete werden zusätzlich vom System geprüft.",
                    "Newly installed packages are verified by Android's built-in scanner."
                ),
                severity = CheckSeverity.OK,
                category = catProt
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

        val catDevice = trNonCompose("Geräteschutz", "Device Protection")
        return when {
            !isDeviceSecure -> HealthCheckFinding(
                id = "lock_missing",
                title = trNonCompose("Keine sichere Displaysperre erkannt", "No secure screen lock detected"),
                summary = trNonCompose(
                    "Das Gerät hat keine PIN-, Passwort- oder Biometrie-Sperre.",
                    "This device has no PIN, password, or biometric lock enabled."
                ),
                details = trNonCompose(
                    "Richte eine sichere Displaysperre in den Android-Sicherheitseinstellungen ein.",
                    "Configure a strong screen lock in Android Security settings."
                ),
                severity = CheckSeverity.CRITICAL,
                category = catDevice,
                remediationAction = RemediationAction.OPEN_SECURITY_SETTINGS
            )
            !isEncrypted -> HealthCheckFinding(
                id = "encryption_warn",
                title = trNonCompose("Gerätespeicher-Verschlüsselung unklar", "Device storage encryption unverified"),
                summary = trNonCompose(
                    "Displaysperre ist aktiv, Verschlüsselungsstatus konnte nicht bestätigt werden.",
                    "Screen lock is active, but storage encryption status could not be confirmed."
                ),
                details = trNonCompose(
                    "Prüfe unter Sicherheit → Verschlüsselung, dass der Speicher verschlüsselt ist.",
                    "Check Settings → Security → Encryption to confirm device storage is encrypted."
                ),
                severity = CheckSeverity.WARNING,
                category = catDevice,
                remediationAction = RemediationAction.OPEN_SECURITY_SETTINGS
            )
            else -> HealthCheckFinding(
                id = "device_lock_ok",
                title = trNonCompose("Displaysperre & Speicherverschlüsselung aktiv", "Screen lock & storage encryption active"),
                summary = trNonCompose(
                    "Sperrbildschirm und Android-Speicherverschlüsselung sind aktiv.",
                    "Lock screen and Android storage encryption are active."
                ),
                details = trNonCompose(
                    "Lokale Daten sind im gesperrten Zustand kryptografisch abgesichert.",
                    "Local data is cryptographically protected while the device is locked."
                ),
                severity = CheckSeverity.OK,
                category = catDevice
            )
        }
    }

    private fun checkSecurityPatchLevel(): HealthCheckFinding {
        val patch = Build.VERSION.SECURITY_PATCH
        val ageDays = BackdoorRiskEvaluator.evaluateSecurityPatchAgeDays(patch)
        val catUpdates = trNonCompose("System-Updates", "System Updates")
        return when {
            ageDays == null -> HealthCheckFinding(
                id = "patch_unknown",
                title = trNonCompose("Sicherheits-Patchstand: $patch", "Security Patch Level: $patch"),
                summary = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}).",
                details = trNonCompose("Prüfe regelmäßig auf Android-Sicherheitsupdates.", "Check regularly for Android security updates."),
                severity = CheckSeverity.INFO,
                category = catUpdates
            )
            ageDays > 180 -> HealthCheckFinding(
                id = "patch_outdated",
                title = trNonCompose("Android-Sicherheitsupdate veraltet ($patch)", "Android security patch outdated ($patch)"),
                summary = trNonCompose(
                    "Der letzte Sicherheitspatch ist über ${ageDays / 30} Monate alt.",
                    "Your last security patch is over ${ageDays / 30} months old."
                ),
                details = trNonCompose(
                    "Prüfe auf System- & Google-Play-Systemupdates.",
                    "Check for Android system and Google Play system updates."
                ),
                severity = CheckSeverity.WARNING,
                category = catUpdates,
                remediationAction = RemediationAction.OPEN_SECURITY_SETTINGS
            )
            else -> HealthCheckFinding(
                id = "patch_ok",
                title = trNonCompose("Android-Sicherheitsupdate aktuell ($patch)", "Android security patch up to date ($patch)"),
                summary = trNonCompose(
                    "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · vor ca. $ageDays Tagen gepatcht.",
                    "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · patched ~$ageDays days ago."
                ),
                details = trNonCompose("System-Patchlevel ist aktuell.", "System security patch level is current."),
                severity = CheckSeverity.OK,
                category = catUpdates
            )
        }
    }

    private fun checkWebViewEngine(): HealthCheckFinding {
        val webViewPkg = WebViewCompat.getCurrentWebViewPackage(context)
        val version = webViewPkg?.versionName ?: trNonCompose("Unbekannt", "Unknown")
        val majorVersion = version.substringBefore('.').toIntOrNull() ?: 0
        val catEngine = trNonCompose("Browser-Engine", "Browser Engine")
        return if (majorVersion in 1..119) {
            HealthCheckFinding(
                id = "webview_old",
                title = trNonCompose("Veraltete WebView-Engine ($version)", "Outdated WebView engine ($version)"),
                summary = trNonCompose(
                    "Bitte Android System WebView im Play Store aktualisieren!",
                    "Please update Android System WebView via Google Play Store!"
                ),
                details = trNonCompose(
                    "Eine aktuelle WebView schließt Browser-Sicherheitslücken.",
                    "An up-to-date WebView closes known browser vulnerabilities."
                ),
                severity = CheckSeverity.WARNING,
                category = catEngine
            )
        } else {
            HealthCheckFinding(
                id = "webview_ok",
                title = trNonCompose("WebView-Engine aktuell ($version)", "WebView engine up to date ($version)"),
                summary = "Provider: ${webViewPkg?.packageName ?: "Android System WebView"}",
                details = trNonCompose(
                    "Safe Browsing, HTTPS-Only und Werbeblocker laufen auf einer modernen Browser-Engine.",
                    "Safe Browsing, HTTPS-Only, and the ad blocker run on a modern browser engine."
                ),
                severity = CheckSeverity.OK,
                category = catEngine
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
