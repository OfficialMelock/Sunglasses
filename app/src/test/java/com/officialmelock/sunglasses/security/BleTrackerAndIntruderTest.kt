// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BleTrackerAndIntruderTest {

    @Test
    fun classifiesSeparatedAppleAirTagThirdPartyFindMySmartTagTileAndGoogleFmdn() {
        // 1. Apple AirTag Offline-Finding payload (Company 0x004C, Type 0x12, Len 0x19, Status 0x10 -> type 1 = AirTag)
        val airTagBytes = ByteArray(27).apply {
            this[0] = 0x12
            this[1] = 0x19
            this[2] = 0x10
        }
        val airTag = BleTrackerClassifier.classify(
            deviceName = null,
            manufacturerData = mapOf(BleTrackerClassifier.COMPANY_ID_APPLE to airTagBytes),
            serviceUuidShorts = emptySet()
        )
        assertNotNull(airTag)
        assertEquals(TrackerBrand.APPLE_AIRTAG, airTag!!.brand)
        assertTrue(airTag.isSeparatedFromOwner)

        // 2. Third-party Find My tracker (Status 0x20 -> type 2 = Chipolo/Pebblebee/Eufy)
        val thirdPartyFindMy = ByteArray(27).apply {
            this[0] = 0x12
            this[1] = 0x19
            this[2] = 0x20
        }
        val thirdParty = BleTrackerClassifier.classify(
            deviceName = null,
            manufacturerData = mapOf(BleTrackerClassifier.COMPANY_ID_APPLE to thirdPartyFindMy),
            serviceUuidShorts = emptySet()
        )
        assertNotNull(thirdParty)
        assertEquals(TrackerBrand.APPLE_FINDMY, thirdParty!!.brand)
        assertTrue(thirdParty.isSeparatedFromOwner)

        // 3. Samsung SmartTag via service UUID 0xFD5A with offline state byte 0x20
        val smartTag = BleTrackerClassifier.classify(
            deviceName = null,
            manufacturerData = emptyMap(),
            serviceUuidShorts = setOf("FD5A"),
            serviceData = mapOf("FD5A" to byteArrayOf(0x20, 0x01, 0x02))
        )
        assertNotNull(smartTag)
        assertEquals(TrackerBrand.SAMSUNG_SMARTTAG, smartTag!!.brand)
        assertTrue(smartTag.isSeparatedFromOwner)

        // 4. Tile via 0xFEED
        val tile = BleTrackerClassifier.classify(
            deviceName = null,
            manufacturerData = emptyMap(),
            serviceUuidShorts = setOf("FEED")
        )
        assertNotNull(tile)
        assertEquals(TrackerBrand.TILE, tile!!.brand)

        // 5. Google Find My Device Network via 0xFEAA with FMDN UTP frame 0x41
        val googleTag = BleTrackerClassifier.classify(
            deviceName = null,
            manufacturerData = emptyMap(),
            serviceUuidShorts = setOf("FEAA"),
            serviceData = mapOf("FEAA" to byteArrayOf(0x41, 0x11, 0x22, 0x33))
        )
        assertNotNull(googleTag)
        assertEquals(TrackerBrand.GOOGLE_FINDMY, googleTag!!.brand)
        assertTrue(googleTag.isSeparatedFromOwner)
    }

    @Test
    fun rejectsFalsePositivesFromIphonesAirPodsFastPairEddystoneAndGalaxyDevices() {
        // Regular iPhone / MacBook Find My frame (deviceTypeBits == 0x00) -> MUST NOT trigger!
        val iphoneBytes = ByteArray(27).apply {
            this[0] = 0x12
            this[1] = 0x19
            this[2] = 0x00
        }
        assertNull(
            BleTrackerClassifier.classify(
                deviceName = null,
                manufacturerData = mapOf(BleTrackerClassifier.COMPANY_ID_APPLE to iphoneBytes),
                serviceUuidShorts = emptySet()
            )
        )

        // AirPods / Beats (deviceTypeBits == 0x03) -> MUST NOT trigger!
        val airpodsBytes = ByteArray(27).apply {
            this[0] = 0x12
            this[1] = 0x19
            this[2] = 0x30
        }
        assertNull(
            BleTrackerClassifier.classify(
                deviceName = null,
                manufacturerData = mapOf(BleTrackerClassifier.COMPANY_ID_APPLE to airpodsBytes),
                serviceUuidShorts = emptySet()
            )
        )

        // Google Fast Pair (0xFE2C headphones/phones/speakers) -> MUST NOT trigger!
        assertNull(
            BleTrackerClassifier.classify(
                deviceName = "Pixel Buds Pro",
                manufacturerData = emptyMap(),
                serviceUuidShorts = setOf("FE2C")
            )
        )

        // Ordinary Eddystone-URL retail beacon (0xFEAA frame 0x10) -> MUST NOT trigger!
        assertNull(
            BleTrackerClassifier.classify(
                deviceName = null,
                manufacturerData = emptyMap(),
                serviceUuidShorts = setOf("FEAA"),
                serviceData = mapOf("FEAA" to byteArrayOf(0x10, 0x00, 0x02))
            )
        )

        // Samsung Galaxy Buds / Watch Continuity -> MUST NOT trigger!
        assertNull(
            BleTrackerClassifier.classify(
                deviceName = "Galaxy Buds3 Pro",
                manufacturerData = mapOf(BleTrackerClassifier.COMPANY_ID_SAMSUNG to byteArrayOf(0x42, 0x04)),
                serviceUuidShorts = setOf("FD5A")
            )
        )
    }

    @Test
    fun rssiFilterSmoothsMultipathSpikesAndDetectsMovementTrends() {
        val filter = RssiSignalFilter(-70)
        filter.addSample(-71)
        filter.addSample(-69)
        filter.addSample(-70)

        // Sudden isolated -94 dBm multipath drop must be strongly damped (not jump straight to -94!)
        val afterSpike = filter.addSample(-94)
        assertTrue("Expected smoothed RSSI to resist isolated spike, got $afterSpike", afterSpike > -78)

        // Approaching sequence (-66 -> -58 -> -52 -> -48) must report APPROACHING
        val approachFilter = RssiSignalFilter(-82)
        listOf(-80, -78, -72, -64, -56, -50).forEach { approachFilter.addSample(it) }
        val now = 100_000L
        assertEquals(SignalTrend.APPROACHING, approachFilter.computeTrend(now, now - 500L))
        assertEquals(SignalTrend.SIGNAL_LOST, approachFilter.computeTrend(now, now - 15_000L))

        val close = BleTrackerClassifier.estimateProximity(-48, TrackerBrand.APPLE_AIRTAG)
        val far = BleTrackerClassifier.estimateProximity(-92, TrackerBrand.APPLE_AIRTAG)
        assertTrue(close.strengthFraction > far.strengthFraction)
        assertTrue(close.estimatedMeters < far.estimatedMeters)
        assertFalse(close.label.isEmpty())
    }

    @Test
    fun formatsGermanAndInternationalNumbersToWhatsappJid() {
        assertEquals(
            "491701234567@s.whatsapp.net",
            IntruderAlertStore.formatWhatsappJid("+49 170 123-4567")
        )
        assertEquals(
            "491701234567@s.whatsapp.net",
            IntruderAlertStore.formatWhatsappJid("0170 1234567")
        )
        assertEquals(
            "436601234567@s.whatsapp.net",
            IntruderAlertStore.formatWhatsappJid("0043 660 1234567")
        )
        assertNull(IntruderAlertStore.formatWhatsappJid("123"))
        assertNull(IntruderAlertStore.formatWhatsappJid(""))
    }
}
