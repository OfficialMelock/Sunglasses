// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.health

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
                    "Sunglasses-Schutzfunktionen automatisch aktivieren"
                } else {
                    "Sofort-Härtung & Browser-Spuren bereinigen"
                },
                instruction = if (needsInAppHardening) {
                    "Aktiviert vollautomatisch Werbeblocker, Auto-Lock im Hintergrund, automatisches Spuren-Löschen und leert alle temporären Browser-Daten."
                } else {
                    "Löscht sofort alle Cookies, Cache & Verläufe und prüft den lokalen Tor-Proxy-Zustand."
                },
                buttonLabel = "Automatisch ausführen",
                isAutomatic = true
            )
        )

        // 2. Suspicious Apps -> Direct native Android Uninstall Dialog (ACTION_DELETE)
        report.suspiciousApps
            .sortedByDescending { it.riskScore }
            .forEach { app ->
                steps.add(
                    AutoFixStep(
                        id = "uninstall_${app.packageName}",
                        type = AutoFixStepType.UNINSTALL_SUSPICIOUS_APP,
                        severity = app.severity,
                        title = "Verdächtige App entfernen: ${app.appName}",
                        instruction = "Risiko ${app.riskScore} (${app.reasons.firstOrNull() ?: "Verdächtiges Profil"}). Tippe auf 'Direkt deinstallieren' und bestätige den Android-Dialog mit OK.",
                        buttonLabel = "Direkt deinstallieren",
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
                "adb_wifi" -> "Deaktiviere im geöffneten Menü sofort 'Kabelloses Debugging' und 'USB-Debugging', dann kehre per Zurück zu Sunglasses zurück."
                "adb_usb" -> "Schalte im geöffneten Menü 'USB-Debugging' auf AUS (sobald du keine APK mehr per PC überträgst) und kehre zurück."
                "user_ca_certs" -> "Öffne Verschlüsselung & Anmeldedaten → Nutzerzertifikate und entferne alle unbekannten Zertifikate."
                "privileged_services" -> "Prüfe unter 'Installierte Apps' alle aktiven Bedienungshilfen und schalte unbekannte Dienste AUS."
                "notification_listeners" -> "Prüfe alle Apps mit Benachrichtigungs-Zugriff und schalte unbekannte Apps AUS."
                "sideloaded_keyboard" -> "Deaktiviere die unbekannte Sideload-Tastatur und aktiviere nur deine offizielle System-Tastatur."
                "lock_missing" -> "Richte eine sichere Displaysperre (PIN, Passwort oder Biometrie) ein."
                "play_protect_off" -> "Aktiviere Google Play Protect / App-Überprüfung wieder."
                else -> finding.details
            }
            val btnLabel = when (finding.remediationAction) {
                RemediationAction.OPEN_DEVELOPER_SETTINGS -> "Entwickleroptionen öffnen"
                RemediationAction.OPEN_ACCESSIBILITY_SETTINGS -> "Bedienungshilfen öffnen"
                RemediationAction.OPEN_NOTIFICATION_LISTENER_SETTINGS -> "Benachrichtigungen öffnen"
                RemediationAction.OPEN_INPUT_METHOD_SETTINGS -> "Tastaturen öffnen"
                RemediationAction.OPEN_SECURITY_SETTINGS -> "Sicherheit öffnen"
                RemediationAction.OPEN_APP_DETAILS -> "App-Info öffnen"
                RemediationAction.NONE -> "Prüfen"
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
