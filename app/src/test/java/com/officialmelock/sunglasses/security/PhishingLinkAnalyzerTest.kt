// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.security

import com.officialmelock.sunglasses.browser.AdBlockerEngine
import com.officialmelock.sunglasses.i18n.AppI18n
import com.officialmelock.sunglasses.vault.VaultVideoDetector
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PhishingLinkAnalyzerTest {

    @Before
    fun setUp() {
        AppI18n.setActiveLang(AppI18n.LANG_DE)
    }

    @After
    fun tearDown() {
        AppI18n.syncPreference(AppI18n.PREF_AUTO)
    }

    @Test
    fun extractsUrlFromSmsMessageAndStripsTrailingPunctuation() {
        val sms = "Ihr DHL Paket konnte nicht zugestellt werden! Bitte pruefen: https://dhl-paket-zoll.xyz/verify."
        assertEquals(
            "https://dhl-paket-zoll.xyz/verify",
            PhishingLinkAnalyzer.extractUrlFromText(sms)
        )
    }

    @Test
    fun detectsBrandImpersonationOnFakeDhlAndSparkasseDomains() {
        val fakeDhl = PhishingLinkAnalyzer.analyzeChain(
            originalInput = "https://dhl-paket-zoll.xyz/zustellung",
            extractedUrl = "https://dhl-paket-zoll.xyz/zustellung",
            redirectChain = listOf("https://dhl-paket-zoll.xyz/zustellung")
        )
        assertEquals(LinkRiskLevel.DANGEROUS, fakeDhl.riskLevel)
        assertTrue(fakeDhl.riskScore >= 70)
        assertTrue(fakeDhl.flags.any { it.contains("MARKEN-FÄLSCHUNG", ignoreCase = true) })

        val fakeSparkasse = PhishingLinkAnalyzer.analyzeChain(
            originalInput = "https://sparkasse-pushtan-verifizieren.top/login",
            extractedUrl = "https://sparkasse-pushtan-verifizieren.top/login",
            redirectChain = listOf("https://sparkasse-pushtan-verifizieren.top/login")
        )
        assertEquals(LinkRiskLevel.DANGEROUS, fakeSparkasse.riskLevel)
        assertTrue(fakeSparkasse.flags.any { it.contains("sparkasse", ignoreCase = true) })
    }

    @Test
    fun allowsOfficialBrandDomainsWithoutFalsePositives() {
        val realDhl = PhishingLinkAnalyzer.analyzeChain(
            originalInput = "https://www.dhl.de/de/privatkunden.html",
            extractedUrl = "https://www.dhl.de/de/privatkunden.html",
            redirectChain = listOf("https://www.dhl.de/de/privatkunden.html")
        )
        assertEquals(LinkRiskLevel.SAFE, realDhl.riskLevel)
        assertTrue(realDhl.canSafelyOpenInBrowser)

        val realSparkasse = PhishingLinkAnalyzer.analyzeChain(
            originalInput = "https://www.sparkasse.de/service.html",
            extractedUrl = "https://www.sparkasse.de/service.html",
            redirectChain = listOf("https://www.sparkasse.de/service.html")
        )
        assertEquals(LinkRiskLevel.SAFE, realSparkasse.riskLevel)
    }

    @Test
    fun flagsAtSignAuthorityTrickPunycodeAndRawIp() {
        val atTrick = PhishingLinkAnalyzer.analyzeChain(
            originalInput = "https://paypal.com@evil-login.net/auth",
            extractedUrl = "https://paypal.com@evil-login.net/auth",
            redirectChain = listOf("https://paypal.com@evil-login.net/auth")
        )
        assertEquals(LinkRiskLevel.DANGEROUS, atTrick.riskLevel)
        assertTrue(atTrick.flags.any { it.contains("'@'-Täuschungstrick") })

        val punycode = PhishingLinkAnalyzer.analyzeChain(
            originalInput = "https://xn--pypal-4ve.com/signin",
            extractedUrl = "https://xn--pypal-4ve.com/signin",
            redirectChain = listOf("https://xn--pypal-4ve.com/signin")
        )
        assertEquals(LinkRiskLevel.DANGEROUS, punycode.riskLevel)
        assertTrue(punycode.flags.any { it.contains("Punycode", ignoreCase = true) })

        val rawIp = PhishingLinkAnalyzer.analyzeChain(
            originalInput = "http://185.199.110.42/login",
            extractedUrl = "http://185.199.110.42/login",
            redirectChain = listOf("http://185.199.110.42/login")
        )
        assertEquals(LinkRiskLevel.DANGEROUS, rawIp.riskLevel)
        assertTrue(rawIp.flags.any { it.contains("IP-Adresse", ignoreCase = true) })
    }

    @Test
    fun blocksDirectApkDownloadAndFlagsLongRedirectChain() {
        val apkLink = PhishingLinkAnalyzer.analyzeChain(
            originalInput = "https://bit.ly/paket123",
            extractedUrl = "https://bit.ly/paket123",
            redirectChain = listOf(
                "https://bit.ly/paket123",
                "https://hop1.example.net/r",
                "https://hop2.example.net/r",
                "https://files.bad-drop.xyz/DHL_Sendung.apk"
            )
        )
        assertEquals(LinkRiskLevel.DANGEROUS, apkLink.riskLevel)
        assertFalse(apkLink.canSafelyOpenInBrowser)
        assertTrue(apkLink.flags.any { it.contains("APK", ignoreCase = true) })
        assertTrue(apkLink.flags.any { it.contains("Weiterleitungskette", ignoreCase = true) })
    }

    @Test
    fun detectsBlocklistedAdOrMalwareHostWhenEngineProvided() {
        val blocker = AdBlockerEngine()
        val report = PhishingLinkAnalyzer.analyzeChain(
            originalInput = "https://doubleclick.net/promo",
            extractedUrl = "https://doubleclick.net/promo",
            redirectChain = listOf("https://doubleclick.net/promo"),
            adBlocker = blocker
        )
        assertEquals(LinkRiskLevel.DANGEROUS, report.riskLevel)
        assertTrue(report.flags.any { it.contains("Blocklist", ignoreCase = true) })
    }

    @Test
    fun inspectsValidWebImagesAndFiltersTrackingPixelsAndIcons() {
        val valid = VaultVideoDetector.inspectImageUrl("https://cdn.example.org/photos/sunset.jpg", 1920, 1080)
        assertNotNull(valid)
        assertEquals("cdn.example.org", valid!!.host)
        assertEquals(1920, valid.width)

        assertNull(VaultVideoDetector.inspectImageUrl("http://insecure.example.org/img.jpg", 800, 600))
        assertNull(VaultVideoDetector.inspectImageUrl("https://example.org/favicon.ico", 32, 32))
        assertNull(VaultVideoDetector.inspectImageUrl("https://example.org/icon.svg", 200, 200))
        assertEquals("Mein_Foto_2.jpg", VaultVideoDetector.buildSafeImageFileName("Mein_Foto!", 2))
    }
}
