// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiCameraClassifierTest {

    @Test
    fun buildsCappedLocalSubnetHostList() {
        val hosts24 = WifiCameraClassifier.buildSubnetHosts("192.168.178.42", 24)
        assertEquals(254, hosts24.size)
        assertEquals("192.168.178.1", hosts24.first())
        assertEquals("192.168.178.254", hosts24.last())

        // Large hotel /16 subnet must stay capped to the active /24 window (254 hosts)
        val hosts16 = WifiCameraClassifier.buildSubnetHosts("10.20.5.88", 16)
        assertEquals(254, hosts16.size)
        assertEquals("10.20.5.1", hosts16.first())
        assertEquals("10.20.5.254", hosts16.last())
    }

    @Test
    fun parsesHttpTitleServerAndAuthRealm() {
        val raw = """
            HTTP/1.1 401 Unauthorized
            Server: GoAhead-Webs
            WWW-Authenticate: Basic realm="IPCamera-Admin"
            Content-Type: text/html

            <html><head><title>NetCam Live View</title></head><body></body></html>
        """.trimIndent()

        val banner = WifiCameraClassifier.parseHttpBanner(raw)
        assertNotNull(banner)
        assertTrue(banner!!.contains("NetCam Live View"))
        assertTrue(banner.contains("GoAhead-Webs"))
        assertTrue(banner.contains("IPCamera-Admin"))
    }

    @Test
    fun classifiesIpCamerasIotRoutersAndNormalDevicesAccurately() {
        val rtspCam = WifiCameraClassifier.classifyLanDevice(
            ip = "192.168.1.44",
            hostname = "ipc-bedroom.local",
            openPorts = listOf(80, 554),
            serviceHints = emptyList(),
            bannerSummary = "RTSP (Hikvision)",
            rtspConfirmed = true
        )
        assertEquals(LanDeviceRisk.SUSPICIOUS_CAMERA, rtspCam.risk)

        val xmeyeMiniCam = WifiCameraClassifier.classifyLanDevice(
            ip = "192.168.1.89",
            hostname = null,
            openPorts = listOf(34567),
            serviceHints = emptyList(),
            bannerSummary = null
        )
        assertEquals(LanDeviceRisk.SUSPICIOUS_CAMERA, xmeyeMiniCam.risk)

        val espIot = WifiCameraClassifier.classifyLanDevice(
            ip = "192.168.1.60",
            hostname = "esp32-a1b2c3.fritz.box",
            openPorts = listOf(80),
            serviceHints = emptyList(),
            bannerSummary = null
        )
        assertEquals(LanDeviceRisk.UNKNOWN_IOT, espIot.risk)

        val router = WifiCameraClassifier.classifyLanDevice(
            ip = "192.168.1.1",
            hostname = "fritz.box",
            openPorts = listOf(53, 80, 443),
            serviceHints = emptyList(),
            bannerSummary = "FRITZ!Box 7590",
            isGateway = true
        )
        assertEquals(LanDeviceRisk.ROUTER_GATEWAY, router.risk)

        val iphone = WifiCameraClassifier.classifyLanDevice(
            ip = "192.168.1.15",
            hostname = "iPhone-Anna.local",
            openPorts = listOf(62078),
            serviceHints = emptyList(),
            bannerSummary = null
        )
        assertEquals(LanDeviceRisk.NORMAL_DEVICE, iphone.risk)
    }

    @Test
    fun classifiesSpyCameraHotspotsAndHiddenStrongAccessPoints() {
        val v380 = WifiCameraClassifier.classifyNearbyHotspot(
            ssid = "MV48291044",
            bssid = "aa:bb:cc:dd:ee:01",
            rssi = -52,
            frequencyMhz = 2412
        )
        assertEquals(HotspotRisk.SUSPICIOUS_CAMERA_AP, v380.risk)

        val lookCam = WifiCameraClassifier.classifyNearbyHotspot(
            ssid = "HDWiFiCam_8831",
            bssid = "aa:bb:cc:dd:ee:02",
            rssi = -60,
            frequencyMhz = 2437
        )
        assertEquals(HotspotRisk.SUSPICIOUS_CAMERA_AP, lookCam.risk)

        val hiddenClose = WifiCameraClassifier.classifyNearbyHotspot(
            ssid = "",
            bssid = "aa:bb:cc:dd:ee:03",
            rssi = -46,
            frequencyMhz = 2462
        )
        assertEquals(HotspotRisk.HIDDEN_STRONG_AP, hiddenClose.risk)

        val normalRouter = WifiCameraClassifier.classifyNearbyHotspot(
            ssid = "FRITZ!Box 7590 AX",
            bssid = "aa:bb:cc:dd:ee:04",
            rssi = -44,
            frequencyMhz = 5180
        )
        assertEquals(HotspotRisk.NORMAL_AP, normalRouter.risk)
    }
}
