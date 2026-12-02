// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.health

import com.officialmelock.sunglasses.security.SunglassesSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoFixPlanBuilderTest {

    @Test
    fun prioritizesAutomaticHardeningThenSuspiciousAppsThenCriticalFindings() {
        val report = SystemHealthReport(
            score = 35,
            overallSeverity = CheckSeverity.CRITICAL,
            scannedAtMillis = 0L,
            totalUserAppsScanned = 20,
            totalSystemAppsAudited = 150,
            findings = listOf(
                HealthCheckFinding(
                    id = "adb_usb",
                    title = "USB-Debugging an",
                    summary = "USB ADB",
                    details = "Ausmachen",
                    severity = CheckSeverity.WARNING,
                    category = "ADB",
                    remediationAction = RemediationAction.OPEN_DEVELOPER_SETTINGS
                ),
                HealthCheckFinding(
                    id = "user_ca_certs",
                    title = "Fremdes Zertifikat",
                    summary = "MITM",
                    details = "Entfernen",
                    severity = CheckSeverity.CRITICAL,
                    category = "MITM",
                    remediationAction = RemediationAction.OPEN_SECURITY_SETTINGS
                ),
                HealthCheckFinding(
                    id = "root_ok",
                    title = "Kein Root",
                    summary = "OK",
                    details = "OK",
                    severity = CheckSeverity.OK,
                    category = "System"
                )
            ),
            suspiciousApps = listOf(
                SuspiciousAppFinding(
                    packageName = "com.evil.spy",
                    appName = "Evil Spy",
                    riskScore = 95,
                    severity = CheckSeverity.CRITICAL,
                    reasons = listOf("RAT erkannt"),
                    grantedSensitiveLabels = listOf("SMS lesen"),
                    installerPackage = null,
                    isHiddenFromLauncher = true,
                    firstInstallTimeMs = 0L
                )
            ),
            recentInstalledApps = emptyList()
        )

        val weakSettings = SunglassesSettings(adBlockEnabled = false)
        val plan = AutoFixPlanBuilder.buildPlan(report, weakSettings)

        assertEquals(4, plan.size)
        assertEquals(AutoFixStepType.AUTO_HARDEN_SUNGLASSES, plan[0].type)
        assertTrue(plan[0].isAutomatic)
        assertEquals(AutoFixStepType.UNINSTALL_SUSPICIOUS_APP, plan[1].type)
        assertEquals("com.evil.spy", plan[1].targetPackage)
        // Critical system finding comes before warning finding
        assertEquals("fix_user_ca_certs", plan[2].id)
        assertEquals("fix_adb_usb", plan[3].id)

        assertEquals(4, AutoFixPlanBuilder.countActionableIssues(report, weakSettings))
    }

    @Test
    fun reportsZeroActionableIssuesWhenDeviceAndSettingsAreClean() {
        val cleanReport = SystemHealthReport(
            score = 100,
            overallSeverity = CheckSeverity.OK,
            scannedAtMillis = 0L,
            totalUserAppsScanned = 15,
            totalSystemAppsAudited = 150,
            findings = listOf(
                HealthCheckFinding("adb_ok", "ADB aus", "OK", "OK", CheckSeverity.OK, "ADB")
            ),
            suspiciousApps = emptyList(),
            recentInstalledApps = emptyList()
        )
        val strongSettings = SunglassesSettings(
            adBlockEnabled = true,
            autoLockOnBackground = true,
            wipeTracesOnLock = true
        )
        assertEquals(0, AutoFixPlanBuilder.countActionableIssues(cleanReport, strongSettings))
        val plan = AutoFixPlanBuilder.buildPlan(cleanReport, strongSettings)
        assertEquals(1, plan.size) // Only optional automatic trace cleanup step
        assertTrue(plan[0].isAutomatic)
    }
}
