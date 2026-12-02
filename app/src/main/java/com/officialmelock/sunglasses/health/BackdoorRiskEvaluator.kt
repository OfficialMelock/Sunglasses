// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.health

import com.officialmelock.sunglasses.i18n.trNonCompose
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class CheckSeverity {
    OK,
    INFO,
    WARNING,
    CRITICAL
}

enum class RemediationAction {
    NONE,
    OPEN_DEVELOPER_SETTINGS,
    OPEN_ACCESSIBILITY_SETTINGS,
    OPEN_NOTIFICATION_LISTENER_SETTINGS,
    OPEN_INPUT_METHOD_SETTINGS,
    OPEN_SECURITY_SETTINGS,
    OPEN_APP_DETAILS
}

data class HealthCheckFinding(
    val id: String,
    val title: String,
    val summary: String,
    val details: String,
    val severity: CheckSeverity,
    val category: String,
    val remediationAction: RemediationAction = RemediationAction.NONE,
    val targetPackage: String? = null
)

data class SuspiciousAppFinding(
    val packageName: String,
    val appName: String,
    val riskScore: Int,
    val severity: CheckSeverity,
    val reasons: List<String>,
    val grantedSensitiveLabels: List<String>,
    val installerPackage: String?,
    val isHiddenFromLauncher: Boolean,
    val firstInstallTimeMs: Long,
    val signatureSummary: String = "",
    val sha256Short: String = ""
)

data class RecentInstalledApp(
    val packageName: String,
    val appName: String,
    val installerPackage: String?,
    val isSideloaded: Boolean,
    val canInstallPackages: Boolean,
    val hasLauncherIcon: Boolean,
    val firstInstallTimeMs: Long
)

data class SystemHealthReport(
    val score: Int, // 0..100
    val overallSeverity: CheckSeverity,
    val scannedAtMillis: Long,
    val totalUserAppsScanned: Int,
    val totalSystemAppsAudited: Int,
    val findings: List<HealthCheckFinding>,
    val suspiciousApps: List<SuspiciousAppFinding>,
    val recentInstalledApps: List<RecentInstalledApp>,
    val signatureReports: List<ApkSignatureReport> = emptyList()
)

/**
 * Pure JVM risk evaluation rules for Android backdoor, stalkerware, RAT, dropper,
 * persistence (Accessibility, Notification Listeners, Keyboards, Device Admin),
 * and system-tampering indicators.
 */
object BackdoorRiskEvaluator {

    // Trusted official store & OEM system update installers
    val TRUSTED_INSTALLERS = setOf(
        "com.android.vending",                  // Google Play Store
        "com.sec.android.app.samsungapps",      // Samsung Galaxy Store
        "com.samsung.android.app.updatecenter", // Samsung Update Center
        "com.samsung.android.app.omcagent",     // Samsung Carrier / System Config
        "com.sec.android.soagent",              // Samsung Software Update Agent
        "com.wssyncmldm",                       // Samsung FOTA / DM Updater
        "com.huawei.appmarket",                 // Huawei AppGallery
        "com.xiaomi.mipicks",                   // Xiaomi GetApps
        "com.amazon.venezia",                   // Amazon Appstore
        "org.fdroid.fdroid"                     // F-Droid
    )

    // Known root / hooking / exploit framework package signatures
    val KNOWN_ROOT_OR_HOOKING_PACKAGES = setOf(
        "com.topjohnwu.magisk",
        "io.github.vvb2060.magisk",
        "io.github.huskydg.magisk",
        "me.weishu.kernelsu",
        "eu.chainfire.supersu",
        "com.koushikdutta.superuser",
        "com.noshufou.android.su",
        "com.thirdparty.superuser",
        "de.robv.android.xposed.installer",
        "org.lsposed.manager",
        "com.saurik.substrate",
        "re.frida.server"
    )

    // Known commercial stalkerware / common Android RAT package patterns
    private val KNOWN_STALKERWARE_OR_RAT_KEYWORDS = listOf(
        "metasploit",
        "meterpreter",
        "spynote",
        "ahmyth",
        "androrat",
        "droidjack",
        "cerberus.rat",
        "flexispy",
        "mspy",
        "hoverwatch",
        "kidsguard",
        "cocopy",
        "spyic",
        "spyzie",
        "thetruthspy",
        "xnspy",
        "mobistealth",
        "ikeymonitor",
        "phonesploit",
        "cypher.rat",
        "craxsrat"
    )

    // High-risk surveillance / persistence permissions (NOTE: RECEIVE_BOOT_COMPLETED alone is normal for keyboards & system services!)
    val SURVEILLANCE_PERMISSIONS = mapOf(
        "android.permission.RECORD_AUDIO" to ("Mikrofon" to "Microphone"),
        "android.permission.CAMERA" to ("Kamera" to "Camera"),
        "android.permission.ACCESS_FINE_LOCATION" to ("GPS-Standort" to "GPS Location"),
        "android.permission.ACCESS_BACKGROUND_LOCATION" to ("Hintergrund-Standort" to "Background Location"),
        "android.permission.READ_SMS" to ("SMS lesen" to "Read SMS"),
        "android.permission.RECEIVE_SMS" to ("SMS abfangen" to "Intercept SMS"),
        "android.permission.READ_CALL_LOG" to ("Anrufliste" to "Call Log"),
        "android.permission.READ_CONTACTS" to ("Kontakte" to "Contacts"),
        "android.permission.SYSTEM_ALERT_WINDOW" to ("Bildschirm-Overlay" to "Screen Overlay"),
        "android.permission.REQUEST_INSTALL_PACKAGES" to ("APKs installieren (Dropper)" to "Install APKs (Dropper)"),
        "android.permission.BIND_ACCESSIBILITY_SERVICE" to ("Bedienungshilfe" to "Accessibility Service"),
        "android.permission.BIND_DEVICE_ADMIN" to ("Geräte-Admin" to "Device Admin")
    )

    data class InstalledAppInput(
        val packageName: String,
        val appName: String,
        val isSystemApp: Boolean,
        val isUpdatedSystemApp: Boolean = false,
        val isVerifiedPlatformOrOemSigned: Boolean = false,
        val isOwnDeveloperSigned: Boolean = false,
        val isPreinstalledVendorApp: Boolean = false,
        val isDebugSigned: Boolean = false,
        val installerPackage: String?,
        val hasLauncherIcon: Boolean,
        val grantedPermissions: Set<String>,
        val hasAccessibilityService: Boolean,
        val isDeviceAdmin: Boolean,
        val isNotificationListener: Boolean = false,
        val isEnabledKeyboard: Boolean = false,
        val firstInstallTimeMs: Long = 0L
    )

    fun isSideloadedInstaller(installerPackage: String?): Boolean {
        return installerPackage.isNullOrBlank() || installerPackage !in TRUSTED_INSTALLERS
    }

    fun evaluateAppRisk(
        app: InstalledAppInput,
        selfPackageName: String,
        userTrustedPackages: Set<String> = emptySet()
    ): SuspiciousAppFinding? {
        if (app.packageName == selfPackageName || app.packageName in userTrustedPackages) return null

        val reasons = mutableListOf<String>()
        var score = 0
        val pkgLower = app.packageName.lowercase(Locale.ROOT)
        val nameLower = app.appName.lowercase(Locale.ROOT)
        val isSideloaded = isSideloadedInstaller(app.installerPackage)
        val matchedSpyPerms = app.grantedPermissions.filter { it in SURVEILLANCE_PERMISSIONS }
        val sensitiveLabels = matchedSpyPerms.mapNotNull { perm ->
            SURVEILLANCE_PERMISSIONS[perm]?.let { (de, en) -> trNonCompose(de, en) }
        }.distinct()

        // 1. Known Stalkerware / RAT signature match (checked even on system apps)
        if (KNOWN_STALKERWARE_OR_RAT_KEYWORDS.any { pkgLower.contains(it) || nameLower.contains(it) }) {
            score += 90
            reasons.add(
                trNonCompose(
                    "Bekanntes Spyware-/RAT-Muster im Paket- oder App-Namen erkannt",
                    "Known spyware/RAT pattern detected in package or app name"
                )
            )
        }

        // 2. Known Root / Hooking framework
        if (app.packageName in KNOWN_ROOT_OR_HOOKING_PACKAGES) {
            score += 55
            reasons.add(
                trNonCompose(
                    "Bekanntes Root-/Hooking-Tool erkannt",
                    "Known root/hooking tool detected"
                )
            )
        }

        // Apps signed with the exact same developer signing key as Sunglasses (your own company/dev apps)
        // or cryptographically verified Platform/OEM components or known preinstalled OEM/Meta system stubs
        if (app.isOwnDeveloperSigned || app.isVerifiedPlatformOrOemSigned || (app.isSystemApp && app.isPreinstalledVendorApp)) {
            if (score == 0) return null
        } else if (app.isSystemApp) {
            // Check if a non-OEM-signed system app was overwritten via an untrusted sideload installer
            if (app.isUpdatedSystemApp && app.installerPackage != null && isSideloaded) {
                score += 45
                reasons.add(
                    trNonCompose(
                        "System-App wurde über unbekannte Quelle (${app.installerPackage}) aktualisiert",
                        "System app was updated from an unknown source (${app.installerPackage})"
                    )
                )
            }
            if (score == 0) return null
        } else {
            // 2b. Foreign third-party app signed with insecure Android Debug certificate
            if (app.isDebugSigned) {
                score += 40
                reasons.add(
                    trNonCompose(
                        "App wurde mit einem fremden Entwickler-/Debug-Zertifikat signiert",
                        "App is signed with a foreign developer/debug certificate"
                    )
                )
            }

            // 3. Hidden user app (no launcher icon) — flag only when combined with REAL surveillance/persistence rights
            val hasRealRiskRights = matchedSpyPerms.isNotEmpty() ||
                app.hasAccessibilityService ||
                app.isDeviceAdmin ||
                app.isNotificationListener
            if (!app.hasLauncherIcon && hasRealRiskRights) {
                score += 35
                reasons.add(
                    trNonCompose(
                        "Versteckte Benutzer-App ohne sichtbares App-Icon mit sensiblen Rechten",
                        "Hidden user app with no launcher icon holding sensitive permissions"
                    )
                )
            }

            // 4. Active Accessibility Service (can read passwords / control screen)
            if (app.hasAccessibilityService) {
                score += if (isSideloaded) 45 else 25
                reasons.add(
                    trNonCompose(
                        "Aktiver Bedienungshilfen-Dienst (kann Bildschirm & Eingaben mitlesen)",
                        "Active Accessibility Service (can read screen content & keystrokes)"
                    )
                )
            }

            // 5. Active Device Admin (blocks uninstallation)
            if (app.isDeviceAdmin) {
                score += if (isSideloaded) 45 else 25
                reasons.add(
                    trNonCompose(
                        "Aktiver Geräte-Administrator (erschwert Deinstallation)",
                        "Active Device Administrator (can prevent uninstallation)"
                    )
                )
            }

            // 6. Active Notification Listener (reads 2FA codes, WhatsApp, SMS previews)
            if (app.isNotificationListener) {
                score += if (isSideloaded) 40 else 20
                reasons.add(
                    trNonCompose(
                        "Aktiver Benachrichtigungs-Zugriff (kann 2FA-Codes & Nachrichten mitlesen)",
                        "Active Notification Access (can read 2FA codes & messages)"
                    )
                )
            }

            // 7. Sideloaded third-party Keyboard (classic keylogger vector)
            if (app.isEnabledKeyboard && isSideloaded) {
                score += 45
                reasons.add(
                    trNonCompose(
                        "Sideloaded Tastatur-App aktiv (mögliches Keylogger-Risiko)",
                        "Sideloaded keyboard app enabled (potential keylogger risk)"
                    )
                )
            }

            // 8. Sideloaded app holding dangerous surveillance / dropper / persistence permissions
            if (isSideloaded) {
                val hasInstallPerm = "android.permission.REQUEST_INSTALL_PACKAGES" in app.grantedPermissions
                val hasBootAutostart = "android.permission.RECEIVE_BOOT_COMPLETED" in app.grantedPermissions
                val hasSmsOrCall = "android.permission.READ_SMS" in app.grantedPermissions ||
                    "android.permission.RECEIVE_SMS" in app.grantedPermissions ||
                    "android.permission.READ_CALL_LOG" in app.grantedPermissions
                val hasSpyCombo = "android.permission.RECORD_AUDIO" in app.grantedPermissions &&
                    ("android.permission.ACCESS_FINE_LOCATION" in app.grantedPermissions ||
                        "android.permission.CAMERA" in app.grantedPermissions)

                if (hasSmsOrCall) {
                    score += 35
                    reasons.add(
                        trNonCompose(
                            "Sideloaded App mit Zugriff auf SMS oder Anrufliste",
                            "Sideloaded app with access to SMS or call log"
                        )
                    )
                }
                if (hasSpyCombo) {
                    score += 30
                    reasons.add(
                        trNonCompose(
                            "Sideloaded App mit Überwachungs-Kombination (Mikrofon + Kamera/Standort)",
                            "Sideloaded app with surveillance combo (Microphone + Camera/Location)"
                        )
                    )
                }
                if (hasInstallPerm) {
                    score += 25
                    reasons.add(
                        trNonCompose(
                            "Sideloaded Dropper-Recht: darf weitere APKs nachinstallieren",
                            "Sideloaded dropper permission: allowed to install additional APKs"
                        )
                    )
                }
                if (hasBootAutostart && matchedSpyPerms.size >= 3) {
                    score += 15
                    reasons.add(
                        trNonCompose(
                            "Startet automatisch beim Handy-Neustart mit sensiblen Rechten",
                            "Auto-starts on device boot with sensitive permissions"
                        )
                    )
                }
                if (matchedSpyPerms.size >= 4) {
                    score += 20
                    reasons.add(
                        trNonCompose(
                            "Sideloaded App mit ${matchedSpyPerms.size} sensiblen Berechtigungen",
                            "Sideloaded app holding ${matchedSpyPerms.size} sensitive permissions"
                        )
                    )
                }
            } else {
                // Even Store apps with extreme surveillance + SMS + background location combo
                val extremeCombo = "android.permission.READ_SMS" in app.grantedPermissions &&
                    "android.permission.RECORD_AUDIO" in app.grantedPermissions &&
                    "android.permission.ACCESS_BACKGROUND_LOCATION" in app.grantedPermissions
                if (extremeCombo) {
                    score += 35
                    reasons.add(
                        trNonCompose(
                            "Ungewöhnliche Kombination: SMS + Mikrofon + Hintergrund-Standort",
                            "Unusual combination: SMS + Microphone + Background Location"
                        )
                    )
                }
            }
        }

        if (score < 30 || reasons.isEmpty()) return null

        val severity = when {
            score >= 60 -> CheckSeverity.CRITICAL
            score >= 30 -> CheckSeverity.WARNING
            else -> CheckSeverity.INFO
        }

        return SuspiciousAppFinding(
            packageName = app.packageName,
            appName = app.appName,
            riskScore = score.coerceAtMost(100),
            severity = severity,
            reasons = reasons,
            grantedSensitiveLabels = sensitiveLabels,
            installerPackage = app.installerPackage,
            isHiddenFromLauncher = !app.hasLauncherIcon,
            firstInstallTimeMs = app.firstInstallTimeMs
        )
    }

    fun evaluateSecurityPatchAgeDays(patchDateStr: String?, today: LocalDate = LocalDate.now()): Long? {
        if (patchDateStr.isNullOrBlank()) return null
        return try {
            val patchDate = LocalDate.parse(patchDateStr.trim())
            ChronoUnit.DAYS.between(patchDate, today).coerceAtLeast(0L)
        } catch (_: Exception) {
            null
        }
    }

    fun calculateOverallScore(
        findings: List<HealthCheckFinding>,
        suspiciousApps: List<SuspiciousAppFinding>
    ): Int {
        var score = 100
        findings.forEach { finding ->
            score -= when (finding.severity) {
                CheckSeverity.CRITICAL -> 25
                CheckSeverity.WARNING -> 10
                CheckSeverity.INFO -> 2
                CheckSeverity.OK -> 0
            }
        }
        suspiciousApps.forEach { app ->
            score -= when (app.severity) {
                CheckSeverity.CRITICAL -> 20
                CheckSeverity.WARNING -> 8
                else -> 0
            }
        }
        return score.coerceIn(0, 100)
    }
}
