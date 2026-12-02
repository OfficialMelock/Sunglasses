// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.health

import com.officialmelock.sunglasses.i18n.trNonCompose
import com.officialmelock.sunglasses.security.SunglassesSettings

enum class AutoFixStepType {
    AUTO_HARDEN_SUNGLASSES,
    UNINSTALL_SUSPICIOUS_APP,
    GUIDED_SYSTEM_SETTING
}

data class AutoFixStep(
    val id: String,
    val type: AutoFixStepType,
    val severity: CheckSeverity,
    val title: String,
    val instruction: String,
    val buttonLabel: String,
    val remediationAction: RemediationAction = RemediationAction.NONE,
    val targetPackage: String? = null,
    val isAutomatic: Boolean = false
)

/**
 * Pure JVM planner that converts a [SystemHealthReport] and current [SunglassesSettings]
 * into a prioritized, actionable Auto-Fix queue (automatic in-app hardening first,
 * followed by critical suspicious app removals and guided Android system remediations).
 */
object AutoFixPlanBuilder {

    fun buildPlan(
        report: SystemHealthReport,
        settings: SunglassesSettings
    ): List<AutoFixStep> {
        val steps = mutableListOf<AutoFixStep>()

        // 1. Always offer/check automatic Sunglasses self-hardening & trace cleanup
        val needsInAppHardening = !settings.adBlockEnabled ||
            !settings.autoLockOnBackground ||
            !settings.wipeTracesOnLock

        steps.add(
            AutoFixStep(
                id = "auto_harden_sunglasses",
                type = AutoFixStepType.AUTO_HARDEN_SUNGLASSES,
                severity = if (needsInAppHardening) CheckSeverity.WARNING else CheckSeverity.INFO,
                title = if (needsInAppHardening) {
                    trNonCompose(
                        "Sunglasses-Schutzfunktionen automatisch aktivieren",
                        "Automatically enable Sunglasses security protections"
                    )
                } else {
                    trNonCompose(
                        "Sofort-Härtung & Browser-Spuren bereinigen",
                        "Instant hardening & browser trace cleanup"
                    )
                },
                instruction = if (needsInAppHardening) {
                    trNonCompose(
                        "Aktiviert vollautomatisch Werbeblocker, Auto-Lock im Hintergrund, automatisches Spuren-Löschen und leert alle temporären Browser-Daten.",
                        "Automatically enables the ad blocker, background auto-lock, automatic trace wiping, and clears all temporary browser data."
                    )
                } else {
                    trNonCompose(
                        "Löscht sofort alle Cookies, Cache & Verläufe und prüft den lokalen Tor-Proxy-Zustand.",
                        "Immediately wipes all cookies, cache & history and verifies local Tor proxy status."
                    )
                },
                buttonLabel = trNonCompose("Automatisch ausführen", "Run automatically"),
                isAutomatic = true
            )
        )

        // 2. Suspicious Apps -> Direct native Android Uninstall Dialog (ACTION_DELETE)
        report.suspiciousApps
            .sortedByDescending { it.riskScore }
            .forEach { app ->
                val primaryReason = app.reasons.firstOrNull()
                    ?: trNonCompose("Verdächtiges Profil", "Suspicious profile")
                steps.add(
                    AutoFixStep(
                        id = "uninstall_${app.packageName}",
                        type = AutoFixStepType.UNINSTALL_SUSPICIOUS_APP,
                        severity = app.severity,
                        title = trNonCompose(
                            "Verdächtige App entfernen: ${app.appName}",
                            "Remove suspicious app: ${app.appName}"
                        ),
                        instruction = trNonCompose(
                            "Risiko ${app.riskScore} ($primaryReason). Tippe auf 'Direkt deinstallieren' und bestätige den Android-Dialog mit OK.",
                            "Risk ${app.riskScore} ($primaryReason). Tap 'Uninstall directly' and confirm the Android dialog."
                        ),
                        buttonLabel = trNonCompose("Direkt deinstallieren", "Uninstall directly"),
                        remediationAction = RemediationAction.OPEN_APP_DETAILS,
                        targetPackage = app.packageName,
                        isAutomatic = false
                    )
                )
            }

        // 3. Actionable Critical & Warning System Findings -> Direct Android Settings jump + step guide
        val actionableFindings = report.findings
            .filter {
                (it.severity == CheckSeverity.CRITICAL || it.severity == CheckSeverity.WARNING) &&
                    it.remediationAction != RemediationAction.NONE
            }
            .sortedByDescending { if (it.severity == CheckSeverity.CRITICAL) 2 else 1 }

        actionableFindings.forEach { finding ->
            val instruction = when (finding.id) {
                "adb_wifi" -> trNonCompose(
                    "Deaktiviere im geöffneten Menü sofort 'Kabelloses Debugging' und 'USB-Debugging', dann kehre per Zurück zu Sunglasses zurück.",
                    "Immediately disable 'Wireless debugging' and 'USB debugging' in the menu, then return to Sunglasses."
                )
                "adb_usb" -> trNonCompose(
                    "Schalte im geöffneten Menü 'USB-Debugging' auf AUS (sobald du keine APK mehr per PC überträgst) und kehre zurück.",
                    "Turn OFF 'USB debugging' in the menu (once you are done sideloading via PC) and return."
                )
                "user_ca_certs" -> trNonCompose(
                    "Öffne Verschlüsselung & Anmeldedaten → Nutzerzertifikate und entferne alle unbekannten Zertifikate.",
                    "Open Encryption & credentials → User credentials and remove any unknown certificates."
                )
                "privileged_services" -> trNonCompose(
                    "Prüfe unter 'Installierte Apps' alle aktiven Bedienungshilfen und schalte unbekannte Dienste AUS.",
                    "Check all active accessibility services under 'Installed apps' and turn OFF any unknown services."
                )
                "notification_listeners" -> trNonCompose(
                    "Prüfe alle Apps mit Benachrichtigungs-Zugriff und schalte unbekannte Apps AUS.",
                    "Review all apps with Notification Access and disable any unfamiliar apps."
                )
                "sideloaded_keyboard" -> trNonCompose(
                    "Deaktiviere die unbekannte Sideload-Tastatur und aktiviere nur deine offizielle System-Tastatur.",
                    "Disable the unknown sideloaded keyboard and keep only your official system keyboard enabled."
                )
                "lock_missing" -> trNonCompose(
                    "Richte eine sichere Displaysperre (PIN, Passwort oder Biometrie) ein.",
                    "Set up a secure screen lock (PIN, password, or biometrics)."
                )
                "play_protect_off" -> trNonCompose(
                    "Aktiviere Google Play Protect / App-Überprüfung wieder.",
                    "Re-enable Google Play Protect / app verification."
                )
                else -> finding.details
            }
            val btnLabel = when (finding.remediationAction) {
                RemediationAction.OPEN_DEVELOPER_SETTINGS -> trNonCompose("Entwickleroptionen öffnen", "Open Developer Options")
                RemediationAction.OPEN_ACCESSIBILITY_SETTINGS -> trNonCompose("Bedienungshilfen öffnen", "Open Accessibility")
                RemediationAction.OPEN_NOTIFICATION_LISTENER_SETTINGS -> trNonCompose("Benachrichtigungen öffnen", "Open Notification Access")
                RemediationAction.OPEN_INPUT_METHOD_SETTINGS -> trNonCompose("Tastaturen öffnen", "Open Keyboards")
                RemediationAction.OPEN_SECURITY_SETTINGS -> trNonCompose("Sicherheit öffnen", "Open Security")
                RemediationAction.OPEN_APP_DETAILS -> trNonCompose("App-Info öffnen", "Open App Info")
                RemediationAction.NONE -> trNonCompose("Prüfen", "Check")
            }

            steps.add(
                AutoFixStep(
                    id = "fix_${finding.id}",
                    type = AutoFixStepType.GUIDED_SYSTEM_SETTING,
                    severity = finding.severity,
                    title = finding.title,
                    instruction = instruction,
                    buttonLabel = btnLabel,
                    remediationAction = finding.remediationAction,
                    targetPackage = finding.targetPackage,
                    isAutomatic = false
                )
            )
        }

        return steps
    }

    fun countActionableIssues(report: SystemHealthReport, settings: SunglassesSettings): Int {
        val inAppWeak = if (!settings.adBlockEnabled || !settings.autoLockOnBackground || !settings.wipeTracesOnLock) 1 else 0
        val appCount = report.suspiciousApps.size
        val findingCount = report.findings.count {
            (it.severity == CheckSeverity.CRITICAL || it.severity == CheckSeverity.WARNING) &&
                it.remediationAction != RemediationAction.NONE
        }
        return inAppWeak + appCount + findingCount
    }
}
