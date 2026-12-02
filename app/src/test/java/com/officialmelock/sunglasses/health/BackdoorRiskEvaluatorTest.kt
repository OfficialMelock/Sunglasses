// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BackdoorRiskEvaluatorTest {

    private val selfPkg = "com.officialmelock.sunglasses"

    @Test
    fun detectsKnownSpywareOrRatSignatureAsCritical() {
        val ratApp = BackdoorRiskEvaluator.InstalledAppInput(
            packageName = "com.metasploit.stage",
            appName = "MainActivity",
            isSystemApp = false,
            installerPackage = null,
            hasLauncherIcon = false,
            grantedPermissions = setOf("android.permission.RECORD_AUDIO"),
            hasAccessibilityService = false,
            isDeviceAdmin = false
        )
        val finding = BackdoorRiskEvaluator.evaluateAppRisk(ratApp, selfPkg)
        assertNotNull(finding)
        assertEquals(CheckSeverity.CRITICAL, finding?.severity)
        assertTrue((finding?.riskScore ?: 0) >= 90)
    }

    @Test
    fun detectsHiddenSideloadedSpywareWithSmsAndMicPermissions() {
        val suspicious = BackdoorRiskEvaluator.InstalledAppInput(
            packageName = "com.unknown.updatehelper",
            appName = "System Update",
            isSystemApp = false,
            installerPackage = null,
            hasLauncherIcon = false,
            grantedPermissions = setOf(
                "android.permission.READ_SMS",
                "android.permission.RECORD_AUDIO",
                "android.permission.ACCESS_FINE_LOCATION"
            ),
            hasAccessibilityService = true,
            isDeviceAdmin = false
        )
        val finding = BackdoorRiskEvaluator.evaluateAppRisk(suspicious, selfPkg)
        assertNotNull(finding)
        assertEquals(CheckSeverity.CRITICAL, finding?.severity)
        assertTrue(finding?.isHiddenFromLauncher == true)
    }

    @Test
    fun ignoresNormalPlayStoreAppWithoutExtremeSpyCombo() {
        val benign = BackdoorRiskEvaluator.InstalledAppInput(
            packageName = "com.example.calculator",
            appName = "Calculator",
            isSystemApp = false,
            installerPackage = "com.android.vending",
            hasLauncherIcon = true,
            grantedPermissions = setOf("android.permission.INTERNET"),
            hasAccessibilityService = false,
            isDeviceAdmin = false
        )
        assertNull(BackdoorRiskEvaluator.evaluateAppRisk(benign, selfPkg))
    }

    @Test
    fun evaluatesSecurityPatchAgeCorrectly() {
        val today = LocalDate.of(2026, 11, 30)
        assertEquals(25L, BackdoorRiskEvaluator.evaluateSecurityPatchAgeDays("2026-11-05", today))
        assertTrue((BackdoorRiskEvaluator.evaluateSecurityPatchAgeDays("2025-01-01", today) ?: 0L) > 180L)
        assertNull(BackdoorRiskEvaluator.evaluateSecurityPatchAgeDays("invalid", today))
    }

    @Test
    fun detectsSideloadedKeyloggerKeyboardAndNotificationSpy() {
        val keylogger = BackdoorRiskEvaluator.InstalledAppInput(
            packageName = "com.shady.keyboard",
            appName = "Emoji Keys",
            isSystemApp = false,
            installerPackage = null,
            hasLauncherIcon = true,
            grantedPermissions = setOf("android.permission.INTERNET"),
            hasAccessibilityService = false,
            isDeviceAdmin = false,
            isNotificationListener = true,
            isEnabledKeyboard = true
        )
        val finding = BackdoorRiskEvaluator.evaluateAppRisk(keylogger, selfPkg)
        assertNotNull(finding)
        assertEquals(CheckSeverity.CRITICAL, finding?.severity)
        assertTrue((finding?.riskScore ?: 0) >= 85)
    }

    @Test
    fun detectsUntrustedSystemAppUpdateTampering() {
        val tamperedSys = BackdoorRiskEvaluator.InstalledAppInput(
            packageName = "com.android.system.helper",
            appName = "System Helper",
            isSystemApp = true,
            isUpdatedSystemApp = true,
            isVerifiedPlatformOrOemSigned = false,
            installerPackage = "com.unknown.installer",
            hasLauncherIcon = false,
            grantedPermissions = emptySet(),
            hasAccessibilityService = false,
            isDeviceAdmin = false
        )
        val finding = BackdoorRiskEvaluator.evaluateAppRisk(tamperedSys, selfPkg)
        assertNotNull(finding)
        assertEquals(CheckSeverity.WARNING, finding?.severity)
    }

    @Test
    fun doesNotFalseFlagVerifiedOemComponentLikeSamsungVisionModel() {
        val samsungVisionModel = BackdoorRiskEvaluator.InstalledAppInput(
            packageName = "com.samsung.android.visionintelligence",
            appName = "Samsung Vision Model",
            isSystemApp = false,
            isUpdatedSystemApp = false,
            isVerifiedPlatformOrOemSigned = true,
            installerPackage = null,
            hasLauncherIcon = false,
            grantedPermissions = setOf("android.permission.CAMERA"),
            hasAccessibilityService = false,
            isDeviceAdmin = false
        )
        assertNull(BackdoorRiskEvaluator.evaluateAppRisk(samsungVisionModel, selfPkg))
    }

    @Test
    fun doesNotFalseFlagPreinstalledMetaSystemServicesOwnDevAppsOrPlayStoreBootServices() {
        // 1. Preinstalled Meta App Installer updated by com.facebook.system
        val metaInstaller = BackdoorRiskEvaluator.InstalledAppInput(
            packageName = "com.facebook.system",
            appName = "Meta App Installer",
            isSystemApp = true,
            isUpdatedSystemApp = true,
            isPreinstalledVendorApp = true,
            installerPackage = "com.facebook.system",
            hasLauncherIcon = false,
            grantedPermissions = setOf("android.permission.RECEIVE_BOOT_COMPLETED"),
            hasAccessibilityService = false,
            isDeviceAdmin = false
        )
        assertNull(BackdoorRiskEvaluator.evaluateAppRisk(metaInstaller, selfPkg))

        // 2. User's own company app signed with the exact same developer key as Sunglasses
        val ownCompanyApp = BackdoorRiskEvaluator.InstalledAppInput(
            packageName = "com.officialmelock.demoapp",
            appName = "DemoApp",
            isSystemApp = false,
            isOwnDeveloperSigned = true,
            isDebugSigned = true,
            installerPackage = "com.google.android.packageinstaller",
            hasLauncherIcon = true,
            grantedPermissions = setOf("android.permission.ACCESS_FINE_LOCATION"),
            hasAccessibilityService = false,
            isDeviceAdmin = false
        )
        assertNull(BackdoorRiskEvaluator.evaluateAppRisk(ownCompanyApp, selfPkg))

        // 3. Play Store iconless background service with only RECEIVE_BOOT_COMPLETED (e.g. SwiftKey / SafetyCore)
        val safetyCore = BackdoorRiskEvaluator.InstalledAppInput(
            packageName = "com.google.android.safetycore",
            appName = "Android System SafetyCore",
            isSystemApp = false,
            installerPackage = "com.android.vending",
            hasLauncherIcon = false,
            grantedPermissions = setOf("android.permission.RECEIVE_BOOT_COMPLETED"),
            hasAccessibilityService = false,
            isDeviceAdmin = false
        )
        assertNull(BackdoorRiskEvaluator.evaluateAppRisk(safetyCore, selfPkg))

        // 4. User-whitelisted app is respected
        val foreignDebug = BackdoorRiskEvaluator.InstalledAppInput(
            packageName = "com.partner.internaltool",
            appName = "Internal Tool",
            isSystemApp = false,
            isDebugSigned = true,
            installerPackage = null,
            hasLauncherIcon = true,
            grantedPermissions = emptySet(),
            hasAccessibilityService = false,
            isDeviceAdmin = false
        )
        assertNotNull(BackdoorRiskEvaluator.evaluateAppRisk(foreignDebug, selfPkg))
        assertNull(BackdoorRiskEvaluator.evaluateAppRisk(foreignDebug, selfPkg, setOf("com.partner.internaltool")))
    }
}
