// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.i18n

import com.officialmelock.sunglasses.BuildConfig
import com.officialmelock.sunglasses.modules.SecurityModuleRegistry
import com.officialmelock.sunglasses.network.WifiCameraClassifier
import com.officialmelock.sunglasses.security.BleTrackerClassifier
import com.officialmelock.sunglasses.security.LinkRiskLevel
import com.officialmelock.sunglasses.security.PasswordHasher
import com.officialmelock.sunglasses.security.PhishingLinkAnalyzer
import com.officialmelock.sunglasses.security.TrackerBrand
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class AppI18nTest {

    private val originalLocale = Locale.getDefault()

    @After
    fun tearDown() {
        Locale.setDefault(originalLocale)
        AppI18n.syncPreference(AppI18n.PREF_AUTO)
    }

    @Test
    fun resolvesExplicitAndAutoLanguagesCorrectly() {
        assertEquals(AppI18n.LANG_DE, AppI18n.resolveLang("de"))
        assertEquals(AppI18n.LANG_EN, AppI18n.resolveLang("en"))

        Locale.setDefault(Locale.GERMANY)
        assertEquals(AppI18n.LANG_DE, AppI18n.resolveLang(AppI18n.PREF_AUTO))

        Locale.setDefault(Locale.US)
        assertEquals(AppI18n.LANG_EN, AppI18n.resolveLang(AppI18n.PREF_AUTO))

        Locale.setDefault(Locale.FRANCE)
        assertEquals(AppI18n.LANG_EN, AppI18n.resolveLang(AppI18n.PREF_AUTO))
    }

    @Test
    fun mapsBuiltInFoldersWhilePreservingCustomNames() {
        assertEquals("Allgemein", AppI18n.displayFolder("Allgemein", AppI18n.LANG_DE))
        assertEquals("General", AppI18n.displayFolder("Allgemein", AppI18n.LANG_EN))
        assertEquals("Intruder Log", AppI18n.displayFolder("Einbrecher-Log", AppI18n.LANG_EN))
        assertEquals("Recovery Phrases", AppI18n.displayFolder("Recovery-Phrasen", AppI18n.LANG_EN))
        assertEquals("MyCustomFolder", AppI18n.displayFolder("MyCustomFolder", AppI18n.LANG_EN))
    }

    @Test
    fun translatesLegacyPersistedGermanStatusStringsIntoEnglish() {
        assertEquals(
            "AES-256-GCM protected",
            AppI18n.translate("AES-256-GCM geschützt", AppI18n.LANG_EN)
        )
        assertEquals(
            "✓ Photo sent silently via email to test@example.com",
            AppI18n.translate("✓ Foto automatisch & still per E-Mail an test@example.com gesendet", AppI18n.LANG_EN)
        )
        assertEquals(
            "✓ Clean (MP4) · No hidden malware, polyglots, or scripts detected.",
            AppI18n.translate("✓ Sauber (MP4) · Keine versteckte Schadsoftware, Polyglots oder Skripte erkannt.", AppI18n.LANG_EN)
        )
    }

    @Test
    fun securityModulesAndCoreEnginesSwitchCleanlyBetweenGermanAndEnglish() {
        val deModules = SecurityModuleRegistry.getModules(AppI18n.LANG_DE)
        val enModules = SecurityModuleRegistry.getModules(AppI18n.LANG_EN)
        assertEquals(10, deModules.size)
        assertEquals(10, enModules.size)
        assertTrue(deModules.first().numberLabel.startsWith("MODUL"))
        assertTrue(enModules.first().numberLabel.startsWith("MODULE"))
        assertNotEquals(deModules[7].title, enModules[7].title)

        AppI18n.setActiveLang(AppI18n.LANG_EN)
        val enPhishing = PhishingLinkAnalyzer.analyzeChain(
            originalInput = "https://paypal.com@evil-login.net/auth",
            extractedUrl = "https://paypal.com@evil-login.net/auth",
            redirectChain = listOf("https://paypal.com@evil-login.net/auth")
        )
        assertEquals(LinkRiskLevel.DANGEROUS, enPhishing.riskLevel)
        assertEquals("High Phishing / Malware Risk!", enPhishing.riskLevel.label)
        assertTrue(enPhishing.flags.any { it.contains("spoofing trick", ignoreCase = true) })

        val enProx = BleTrackerClassifier.estimateProximity(-48, TrackerBrand.APPLE_AIRTAG)
        assertTrue(enProx.label.contains("Right next to you", ignoreCase = true))

        val enHotspot = WifiCameraClassifier.classifyNearbyHotspot("MV48291044", "aa:bb:cc:dd:ee:01", -52, 2412)
        assertEquals("CAMERA HOTSPOT", enHotspot.risk.badgeLabel)

        val enStrength = PasswordHasher.evaluateStrength("StrongP@ss2026!")
        assertEquals("Very strong", enStrength.label)

        // Verify version bump and GitHub flavor donation flag
        assertEquals("4.4.0", BuildConfig.VERSION_NAME)
        assertEquals(24, BuildConfig.VERSION_CODE)
        assertEquals(BuildConfig.FLAVOR == "github", BuildConfig.ENABLE_EXTERNAL_DONATIONS)
    }
}
