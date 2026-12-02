// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdBlockerEngineTest {

    private val engine = AdBlockerEngine()

    @Test
    fun blocksKnownAdAndTrackerDomainsAndSubdomains() {
        assertTrue(engine.shouldBlock("https://doubleclick.net/ad.js"))
        assertTrue(engine.shouldBlock("https://googleads.g.doubleclick.net/pagead/ads?id=1"))
        assertTrue(engine.shouldBlock("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js"))
        assertTrue(engine.shouldBlock("https://cdn.taboola.com/libtrc/loader.js"))
        assertTrue(engine.shouldBlock("https://ads.example.com/banner.js"))
        assertTrue(engine.shouldBlock("https://tracker.someportal.de/pixel.gif"))
    }

    @Test
    fun blocksYouTubeAdEndpointsWhilePreservingVideoStreams() {
        assertTrue(engine.shouldBlock("https://www.youtube.com/pagead/adview?ai=123"))
        assertTrue(engine.shouldBlock("https://www.youtube.com/api/stats/ads?v=abc"))
        assertFalse(engine.shouldBlock("https://rr1---sn-abc.googlevideo.com/videoplayback?id=123"))
        assertFalse(engine.shouldBlock("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg"))
    }

    @Test
    fun allowsNormalWebPagesAndOnlineImagesAndVideos() {
        assertFalse(engine.shouldBlock("https://duckduckgo.com/?q=privacy", isMainFrame = true))
        assertFalse(engine.shouldBlock("https://de.wikipedia.org/wiki/Datenschutz", isMainFrame = true))
        assertFalse(engine.shouldBlock("https://cdn.example.org/media/movie.mp4"))
        assertFalse(engine.shouldBlock("https://images.example.org/photo.webp"))
    }

    @Test
    fun loadsCustomHostsFormatLines() {
        engine.loadDomainsFromLines(
            sequenceOf(
                "# comment",
                "0.0.0.0 evil-ad-network.example",
                "popunder-spam.test"
            )
        )
        assertTrue(engine.shouldBlock("https://sub.evil-ad-network.example/script.js"))
        assertTrue(engine.shouldBlock("https://popunder-spam.test/pop.html", isMainFrame = true))
    }

    @Test
    fun blocksThirdPartyThrowawayAdTldsVastVideoAdsAndAffiliateClickHijacks() {
        val currentPage = "https://streaming-site.org/video/42"

        // Rotating random throwaway-TLD 3rd-party ad script -> BLOCKED!
        assertTrue(
            engine.shouldBlock(
                url = "https://random-98234.cfd/loader.js",
                isMainFrame = false,
                pageUrl = currentPage
            )
        )
        assertTrue(
            engine.shouldBlock(
                url = "https://push-offer.xyz/in/multitag.js",
                isMainFrame = false,
                pageUrl = currentPage
            )
        )

        // Legitimate embedded video players & CDNs on .stream/.xyz/.cam MUST NOT be broken!
        assertFalse(
            engine.shouldBlock(
                url = "https://cdn2.vidhost.stream/embed/99412",
                isMainFrame = false,
                pageUrl = currentPage
            )
        )
        assertFalse(
            engine.shouldBlock(
                url = "https://static.vidhost.xyz/js/hls.min.js",
                isMainFrame = false,
                pageUrl = currentPage
            )
        )

        // VAST pre-roll video ad XML -> BLOCKED, while real MP4 stream stays ALLOWED!
        assertTrue(
            engine.shouldBlock(
                url = "https://ads-cdn.example.org/vast/preroll.xml?adtagurl=1",
                isMainFrame = false,
                pageUrl = currentPage
            )
        )
        assertFalse(
            engine.shouldBlock(
                url = "https://cdn.streaming-site.org/media/movie.mp4",
                isMainFrame = false,
                pageUrl = currentPage
            )
        )

        // First-click affiliate/popunder hijack -> BLOCKED even on main-frame click!
        assertTrue(
            engine.shouldBlock(
                url = "https://offer-jump.top/go/?zoneid=99123&click_id=abc",
                isMainFrame = true,
                pageUrl = currentPage
            )
        )
        assertTrue(
            engine.isClickHijackOrAffiliateRedirect(
                host = "random-promo.com",
                pathLower = "/offer",
                queryLower = "aff_id=123&subid=456&campaign_id=789"
            )
        )
    }

    @Test
    fun blocksThirdPartyAdBannerImagesWhilePreservingNormalSiteImages() {
        val currentPage = "https://news-portal.de/artikel/123"

        // Third-party ad network banner JPG/GIF/WebP MUST be blocked (fixes SAFE_MEDIA_OR_PLAYER_HINTS regression!)
        assertTrue(
            engine.shouldBlock(
                url = "https://cdn.my-realsrv-mirror.net/creative/promo.gif",
                isMainFrame = false,
                pageUrl = currentPage
            )
        )
        assertTrue(
            engine.shouldBlock(
                url = "https://media.random-adhost.org/creatives/300x250/banner.webp",
                isMainFrame = false,
                pageUrl = currentPage
            )
        )
        assertTrue(
            engine.shouldBlock(
                url = "https://static.some-site.org/ad-banner/promo.jpg",
                isMainFrame = false,
                pageUrl = currentPage
            )
        )

        // Normal article/site images & thumbnails MUST remain allowed
        assertFalse(
            engine.shouldBlock(
                url = "https://img.news-portal.de/photos/article-hero.jpg",
                isMainFrame = false,
                pageUrl = currentPage
            )
        )
        assertFalse(
            engine.shouldBlock(
                url = "https://cdn.unsplash.com/photo-123456.webp",
                isMainFrame = false,
                pageUrl = currentPage
            )
        )
    }
}
