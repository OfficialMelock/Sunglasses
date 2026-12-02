// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignatureAnalyzerTest {

    @Test
    fun detectsDebugSigningCertificateSubjects() {
        assertTrue(SignatureAnalyzer.isDebugCertificateSubject("CN=Android Debug, O=Android, C=US"))
        assertFalse(SignatureAnalyzer.isDebugCertificateSubject("CN=Samsung Electronics, O=Samsung, C=KR"))
        assertFalse(SignatureAnalyzer.isDebugCertificateSubject("O=Meta Platforms, Inc., L=Menlo Park, C=US"))
    }

    @Test
    fun formatsSha256FingerprintAsColonSeparatedUpperHex() {
        val fp = SignatureAnalyzer.formatSha256("test-cert".toByteArray())
        assertEquals(32 * 3 - 1, fp.length) // 32 bytes * 2 hex chars + 31 colons
        assertTrue(fp.matches(Regex("^([0-9A-F]{2}:){31}[0-9A-F]{2}$")))
    }

    @Test
    fun classifiesPlatformOemMetaPreloadAndDebugTrustLevelsCorrectly() {
        assertEquals(
            SignatureTrustLevel.PLATFORM_SYSTEM,
            SignatureAnalyzer.classifyTrustLevel("android", false, false, true, false, "com.android.systemui")
        )
        assertEquals(
            SignatureTrustLevel.OWN_DEVELOPER_KEY,
            SignatureAnalyzer.classifyTrustLevel(null, true, true, false, true, "com.officialmelock.demoapp")
        )
        assertEquals(
            SignatureTrustLevel.VERIFIED_OEM,
            SignatureAnalyzer.classifyTrustLevel("com.sec.android.app.samsungapps", false, false, false, true, "com.samsung.android.visionintelligence")
        )
        assertEquals(
            SignatureTrustLevel.VERIFIED_VENDOR_PRELOAD,
            SignatureAnalyzer.classifyTrustLevel(null, false, false, true, true, "com.facebook.services")
        )
        assertEquals(
            SignatureTrustLevel.DEBUG_KEY_DANGER,
            SignatureAnalyzer.classifyTrustLevel(null, false, true, false, true, "com.shady.app")
        )
        assertTrue(
            SignatureAnalyzer.buildPrivacyHint(
                "com.facebook.services",
                SignatureTrustLevel.VERIFIED_VENDOR_PRELOAD,
                true
            )?.contains("1 Hacker Way") == true
        )
    }
}
