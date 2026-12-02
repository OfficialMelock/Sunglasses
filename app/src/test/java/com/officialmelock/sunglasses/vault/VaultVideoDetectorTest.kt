// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.vault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultVideoDetectorTest {

    @Test
    fun detectsDirectMp4WebmAndHlsStreamsOverHttps() {
        val mp4 = VaultVideoDetector.inspectUrl("https://cdn.example.com/videos/demo.mp4?token=abc")
        assertNotNull(mp4)
        assertEquals(DetectedVideoKind.MP4, mp4?.kind)

        val webm = VaultVideoDetector.inspectUrl("https://media.example.org/clip.webm")
        assertNotNull(webm)
        assertEquals(DetectedVideoKind.WEBM, webm?.kind)

        val hls = VaultVideoDetector.inspectUrl("https://stream.example.net/live/master.m3u8")
        assertNotNull(hls)
        assertEquals(DetectedVideoKind.HLS_M3U8, hls?.kind)
    }

    @Test
    fun ignoresInsecureHttpSegmentsAndNonVideoUrls() {
        assertNull(VaultVideoDetector.inspectUrl("http://insecure.example.com/video.mp4"))
        assertNull(VaultVideoDetector.inspectUrl("https://cdn.example.com/seg_001.ts"))
        assertNull(VaultVideoDetector.inspectUrl("https://cdn.example.com/photo.jpg"))
        assertNull(VaultVideoDetector.inspectUrl("https://cdn.example.com/app.apk"))
    }

    @Test
    fun parsesHlsMasterAndMediaPlaylistsAndDetectsEncryptionKey() {
        val master = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=640x360
            low/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2800000,RESOLUTION=1280x720
            hd/index.m3u8
        """.trimIndent()

        val parsedMaster = VaultVideoDetector.parseHlsPlaylist("https://video.example.com/stream/master.m3u8", master)
        assertTrue(parsedMaster.isMasterPlaylist)
        assertFalse(parsedMaster.hasEncryptionKey)
        assertEquals("https://video.example.com/stream/hd/index.m3u8", parsedMaster.bestVariantUrl)

        val encryptedMedia = """
            #EXTM3U
            #EXT-X-KEY:METHOD=AES-128,URI="https://video.example.com/key"
            #EXTINF:4.0,
            seg1.ts
        """.trimIndent()
        val parsedEnc = VaultVideoDetector.parseHlsPlaylist("https://video.example.com/stream/hd/index.m3u8", encryptedMedia)
        assertFalse(parsedEnc.isMasterPlaylist)
        assertTrue(parsedEnc.hasEncryptionKey)
        assertEquals(listOf("https://video.example.com/stream/hd/seg1.ts"), parsedEnc.segmentUrls)
    }
}
