// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlSecurityPolicyTest {

    private val adBlocker = AdBlockerEngine()

    @Test
    fun blocksDangerousSchemesAndIntentBackdoors() {
        val blockedUrls = listOf(
            "intent://evil.app/#Intent;scheme=https;end",
            "market://details?id=com.malware.app",
            "file:///etc/passwd",
            "content://com.android.contacts/contacts",
            "javascript:alert(1)",
            "data:text/html,<script>evil()</script>",
            "tel:+49123456789"
        )
        blockedUrls.forEach { url ->
            val decision = UrlSecurityPolicy.evaluateNavigation(url, adBlocker)
            assertTrue("Expected blocked for $url", decision is UrlSecurityPolicy.NavigationDecision.Block)
        }
    }

    @Test
    fun blocksApkExecutableArchiveAndPdfDownloads() {
        val blockedDownloads = listOf(
            "https://example.com/files/payload.apk",
            "https://example.com/files/backdoor.xapk",
            "https://example.com/files/installer.exe",
            "https://example.com/files/archive.zip",
            "https://example.com/files/script.sh",
            "https://example.com/files/doc.pdf",
            "https://example.com/get?file=test&download=1"
        )
        blockedDownloads.forEach { url ->
            val decision = UrlSecurityPolicy.evaluateNavigation(url, adBlocker)
            assertTrue("Expected download blocked for $url", decision is UrlSecurityPolicy.NavigationDecision.Block)
            val block = decision as UrlSecurityPolicy.NavigationDecision.Block
            assertEquals(UrlSecurityPolicy.BlockCategory.DOWNLOAD_BLOCKED, block.category)
        }
    }

    @Test
    fun allowsOnlineVideosAndImagesAndNormalHttpsPages() {
        val allowed = listOf(
            "https://duckduckgo.com/",
            "https://media.example.com/stream/clip.mp4",
            "https://media.example.com/live/playlist.m3u8",
            "https://cdn.example.com/gallery/photo.jpg",
            "https://cdn.example.com/gallery/pic.webp"
        )
        allowed.forEach { url ->
            val decision = UrlSecurityPolicy.evaluateNavigation(url, adBlocker)
            assertTrue("Expected allowed for $url", decision is UrlSecurityPolicy.NavigationDecision.Allow)
        }
    }

    @Test
    fun upgradesHttpToHttpsAutomatically() {
        val decision = UrlSecurityPolicy.evaluateNavigation("http://example.com/news", adBlocker)
        assertTrue(decision is UrlSecurityPolicy.NavigationDecision.UpgradeToHttps)
        assertEquals(
            "https://example.com/news",
            (decision as UrlSecurityPolicy.NavigationDecision.UpgradeToHttps).upgradedUrl
        )
    }

    @Test
    fun resolvesOmniboxDomainsAndSearchQueries() {
        assertEquals(
            "https://wikipedia.org",
            UrlSecurityPolicy.resolveOmniboxInput("wikipedia.org", SearchEngine.DUCKDUCKGO)
        )
        assertEquals(
            "https://example.com/test",
            UrlSecurityPolicy.resolveOmniboxInput("http://example.com/test", SearchEngine.DUCKDUCKGO)
        )
        assertEquals(
            "https://duckduckgo.com/?q=android+privacy+browser",
            UrlSecurityPolicy.resolveOmniboxInput("android privacy browser", SearchEngine.DUCKDUCKGO)
        )
    }

    @Test
    fun blocksInvoluntaryCrossDomainSpamRedirectsWhileAllowingUserClicks() {
        // Script forces redirect to random spam domain without user tap -> BLOCKED!
        assertTrue(
            UrlSecurityPolicy.isInvoluntaryCrossDomainSpamRedirect(
                currentPageUrl = "https://streaming-portal.example/watch/123",
                targetUrl = "https://win-prize-casino.xyz/offer",
                hasUserGesture = false,
                isServerRedirect = false
            )
        )

        // User actually tapped the link -> ALLOWED!
        assertEquals(
            false,
            UrlSecurityPolicy.isInvoluntaryCrossDomainSpamRedirect(
                currentPageUrl = "https://streaming-portal.example/watch/123",
                targetUrl = "https://another-site.org/article",
                hasUserGesture = true,
                isServerRedirect = false
            )
        )

        // Same registrable domain (subdomain navigation) -> ALLOWED!
        assertEquals(
            false,
            UrlSecurityPolicy.isInvoluntaryCrossDomainSpamRedirect(
                currentPageUrl = "https://www.example-news.de/home",
                targetUrl = "https://m.example-news.de/story",
                hasUserGesture = false,
                isServerRedirect = false
            )
        )
    }
}
