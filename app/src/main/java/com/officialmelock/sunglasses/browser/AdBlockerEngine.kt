// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.browser

import java.net.URI
import java.util.Locale

/**
 * Multi-layer Ad, Popup, Banner, Tracker, VAST Video-Ad, and Spam-Hijack Blocker.
 * Carefully engineered to eliminate banner images, popunders, ad iframes, and overlays
 * while preserving genuine HTML5/HLS/MP4 video players, streaming CDNs, and normal page images.
 */
class AdBlockerEngine(
    initialBlockedDomains: Set<String> = DEFAULT_CORE_DOMAINS
) {

    private val blockedDomains: HashSet<String> = HashSet<String>(initialBlockedDomains.size * 2).apply {
        initialBlockedDomains.forEach { domain ->
            val clean = domain.trim().lowercase(Locale.ROOT)
            if (clean.isNotEmpty() && !clean.startsWith("#")) {
                add(clean)
            }
        }
    }

    fun loadDomainsFromLines(lines: Sequence<String>) {
        synchronized(blockedDomains) {
            lines.forEach { raw ->
                val line = raw.trim().lowercase(Locale.ROOT)
                if (line.isEmpty() || line.startsWith("#")) return@forEach
                val token = line.substringBefore('#').trim().split(WHITESPACE_REGEX).lastOrNull()
                if (!token.isNullOrEmpty() && token.contains('.')) {
                    blockedDomains.add(token)
                }
            }
        }
    }

    fun getBlockedDomainCount(): Int = synchronized(blockedDomains) { blockedDomains.size }

    fun isVastAdUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.ROOT)
        return VAST_VIDEO_AD_MARKERS.any { lower.contains(it) }
    }

    fun shouldBlock(
        url: String,
        isMainFrame: Boolean = false,
        pageUrl: String? = null
    ): Boolean {
        val uri = try {
            URI(url)
        } catch (_: Exception) {
            return false
        }
        val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return false

        // 1. Exact & parent-suffix match against curated blocklist
        if (isDomainBlocked(host)) {
            return true
        }

        val fullLower = url.lowercase(Locale.ROOT)
        val pathLower = (uri.rawPath ?: "").lowercase(Locale.ROOT)
        val queryLower = (uri.rawQuery ?: "").lowercase(Locale.ROOT)

        val isThirdParty = if (!pageUrl.isNullOrBlank()) {
            val pageBase = UrlSecurityPolicy.extractRegistrableDomain(pageUrl)
            val reqBase = UrlSecurityPolicy.extractRegistrableDomain(url)
            pageBase != null && reqBase != null && pageBase != reqBase
        } else {
            !isMainFrame
        }

        // For main-frame navigations, block obvious affiliate/popunder hijack URLs & ad subdomains
        if (isMainFrame) {
            if (isAdSubdomainPrefix(host)) return true
            if (isThirdParty && isClickHijackOrAffiliateRedirect(host, pathLower, queryLower)) {
                return true
            }
            return false
        }

        // 2. VAST / VPAID / IMA video pre-roll / mid-roll ad tags (answered with valid empty VAST XML!)
        if (VAST_VIDEO_AD_MARKERS.any { pathLower.contains(it) || queryLower.contains(it) }) {
            return true
        }

        // 3. Dedicated ad/tracker/popunder subdomains
        if (isAdSubdomainPrefix(host)) {
            return true
        }

        // 4. Protect genuine VIDEO streams & HTML5 video player engines (NOTE: images are intentionally
        //    NOT exempted here so third-party ad banner JPG/PNG/WebP/GIFs ARE caught by rules 6-9!)
        if (SAFE_VIDEO_OR_PLAYER_HINTS.any { pathLower.contains(it) }) {
            return false
        }

        // 5. YouTube & video-platform ad/telemetry endpoints (preserves /videoplayback)
        if (host.endsWith("youtube.com") || host.endsWith("youtu.be")) {
            if (YOUTUBE_AD_PATHS.any { pathLower.contains(it) } ||
                queryLower.contains("adformat=") ||
                queryLower.contains("ad_type=")
            ) {
                return true
            }
        }

        // 6. Third-party host keyword heuristics (known ad/popunder/banner/cam-ad infrastructure)
        if (isThirdParty && THIRD_PARTY_AD_HOST_KEYWORDS.any { host.contains(it) }) {
            return true
        }

        // 7. Third-party throwaway spam-only TLDs for scripts, banners, popunders, and affiliate tags
        if (isThirdParty && isSpamOnlyTld(host) && (
                pathLower.endsWith(".js") ||
                    pathLower.endsWith(".gif") ||
                    pathLower.contains("/pop") ||
                    pathLower.contains("/afu") ||
                    pathLower.contains("/banner") ||
                    queryLower.contains("zone") ||
                    queryLower.contains("click")
                )
        ) {
            return true
        }

        // 8. Generic ad-script / banner / tracker / popunder URL path & query patterns
        if (BLOCKED_PATH_SUBSTRINGS.any { pathLower.contains(it) }) {
            return true
        }

        if (BLOCKED_URL_PATTERNS.any { it.containsMatchIn(fullLower) }) {
            return true
        }

        // 9. Third-party standard IAB ad banner size markers in URLs (e.g. /300x250/ or _728x90.gif)
        if (isThirdParty && IAB_BANNER_SIZE_REGEX.containsMatchIn(fullLower)) {
            return true
        }

        return false
    }

    /**
     * Checks if a cross-domain navigation looks like a first-click popunder or affiliate spam hijack.
     */
    fun isClickHijackOrAffiliateRedirect(
        host: String,
        pathLower: String,
        queryLower: String
    ): Boolean {
        if (isDomainBlocked(host) || isAdSubdomainPrefix(host)) return true
        if (THIRD_PARTY_AD_HOST_KEYWORDS.any { host.contains(it) }) return true
        if ((isSpamOnlyTld(host) || host.endsWith(".xyz") || host.endsWith(".top")) && (
                queryLower.isNotEmpty() ||
                    HIJACK_PATH_HINTS.any { pathLower.contains(it) }
                )
        ) {
            return true
        }
        val matchingAffiliateParams = AFFILIATE_HIJACK_QUERY_KEYS.count { queryLower.contains(it) }
        if (matchingAffiliateParams >= 2) return true
        if (HIJACK_QUERY_SINGLE_SIGNALS.any { queryLower.contains(it) }) return true
        return false
    }

    fun isDomainBlocked(host: String): Boolean {
        var current = host.lowercase(Locale.ROOT).trimEnd('.')
        synchronized(blockedDomains) {
            while (current.isNotEmpty()) {
                if (blockedDomains.contains(current)) {
                    return true
                }
                val dotIndex = current.indexOf('.')
                if (dotIndex < 0) break
                current = current.substring(dotIndex + 1)
            }
        }
        return false
    }

    private fun isAdSubdomainPrefix(host: String): Boolean {
        val firstLabel = host.substringBefore('.')
        if (firstLabel == host) return false
        return AD_SUBDOMAIN_LABELS.contains(firstLabel) ||
            firstLabel.startsWith("ad-") ||
            firstLabel.startsWith("ads-") ||
            firstLabel.startsWith("ads1") ||
            firstLabel.startsWith("ads2") ||
            firstLabel.startsWith("pop-") ||
            firstLabel.startsWith("trk-")
    }

    private fun isSpamOnlyTld(host: String): Boolean {
        val tld = host.substringAfterLast('.', "")
        return tld in SPAM_ONLY_TLDS
    }

    companion object {
        private val WHITESPACE_REGEX = Regex("\\s+")

        // Strictly ad/spam throwaway TLDs (deliberately EXCLUDES .stream, .cam, .tv, .xyz, .top, .pw used by video CDNs!)
        private val SPAM_ONLY_TLDS = setOf(
            "click", "icu", "cfd", "sbs", "cyou", "buzz",
            "monster", "quest", "rest", "loan", "bid", "racing", "date",
            "faith", "win", "trade", "casa", "hair", "makeup", "skin",
            "autos", "boats", "homes", "yachts", "mom", "bond"
        )

        private val THIRD_PARTY_AD_HOST_KEYWORDS = listOf(
            "doubleclick", "googlesyndication", "adservice", "adserver", "adsystem",
            "adnetwork", "adclick", "popunder", "popads", "popcash", "exoclick",
            "exosrv", "exdynsrv", "realsrv", "magsrv", "pemsrv", "adtng", "adsterra",
            "propeller", "monetag", "hilltopads", "clickadu", "admaven", "juicyads",
            "trafficjunky", "trafficstars", "traffichunt", "trafficforce", "trafficfactory",
            "tsyndicate", "adspyglass", "plugrush", "adxpansion", "ero-advertising",
            "bidvertiser", "clickaine", "galaksion", "richpush", "evadav", "pushhouse",
            "rollerads", "kadam", "lospollos", "imonetizeit", "crakrevenue", "adnium",
            "adcash", "acscdn", "highcpmgate", "highrevenuegate", "effectivegatecpm",
            "profitablegatecpm", "topcreativeformat", "strpjmp", "stripchat", "bongacams",
            "chaturbate", "livejasmin", "jerkmate", "myfreecams", "cam4", "taboola",
            "outbrain", "criteo", "pubmatic", "rubiconproject", "openx", "prebid",
            "yieldlove", "yieldmo", "smartadserver", "triplelift", "sharethrough",
            "teads", "mediavine", "adthrive", "ezoic", "mgid", "revcontent", "adroll",
            "bannerad", "inpagepush", "webpush", "pushnami", "zeroredirect", "onclick"
        )

        private val AD_SUBDOMAIN_LABELS = setOf(
            "ads", "ad", "adserver", "adservice", "adserv", "adtrack", "adtracker",
            "adsystem", "adnetwork", "adv", "advert", "adverts", "advertising",
            "banners", "banner", "pop", "pops", "popunder", "popups", "popup",
            "pixel", "pixels", "track", "tracker", "tracking", "telemetry",
            "metrics", "beacon", "beacons", "analytics", "pagead", "pagead2",
            "prebid", "ssp", "dsp", "rtb", "syndication", "promo", "promos",
            "sponsor", "sponsored", "click", "clicks", "trk", "trc", "adx",
            "adn", "adimg", "adcdn", "adsrv", "adtag", "vast"
        )

        // Protects real VIDEO streams, HLS/DASH segments, and HTML5 video player engines
        // (Does NOT include .jpg/.png/.webp/.gif so third-party ad banners ARE properly filtered!)
        private val SAFE_VIDEO_OR_PLAYER_HINTS = listOf(
            "/videoplayback", "/embed/", "player.js", "player.min.js",
            ".mp4", ".webm", ".m3u8", ".mpd", ".ts", ".m4s", ".m4v", ".mov", ".vtt",
            "hls.js", "hls.min.js", "video.min.js", "video.js", "plyr", "shaka-player",
            "fluidplayer", "clappr", "dash.all", "jwplayer.js"
        )

        private val VAST_VIDEO_AD_MARKERS = listOf(
            "/vast", "vast.xml", "vpaid", "ima3.js", "/preroll", "/midroll",
            "adtagurl=", "vast_tag", "ad_tag=", "video-ads", "videoads"
        )

        private val YOUTUBE_AD_PATHS = listOf(
            "/pagead/", "/api/stats/ads", "/api/stats/atr", "/api/stats/qoe",
            "/ptracking", "/get_midroll_info", "/youtubei/v1/log_event"
        )

        private val HIJACK_PATH_HINTS = listOf(
            "/afu.php", "/pop", "/click", "/redirect", "/redir", "/go/",
            "/out/", "/jump/", "/offer", "/promo", "/in/multitag", "/a/display"
        )

        private val AFFILIATE_HIJACK_QUERY_KEYS = listOf(
            "zoneid=", "zone_id=", "clickid=", "click_id=", "aff_id=", "affid=",
            "subid=", "sub_id=", "campaign_id=", "campaignid=", "banner_id=",
            "pubid=", "pub_id=", "offer_id=", "tid=", "trid=", "ad_id=", "adid="
        )

        private val HIJACK_QUERY_SINGLE_SIGNALS = listOf(
            "zoneid=", "popunder=", "pop_id=", "exoclick", "adsterra",
            "propeller", "monetag", "clickadu", "hilltopads", "tsyndicate", "adtng"
        )

        private val BLOCKED_PATH_SUBSTRINGS = listOf(
            "/pagead/", "/adserver/", "/adservice/", "/ads/js/", "/ads/v1/", "/ads/v2/",
            "/ads/banner", "/ads/script", "/ad_banner", "/ad-banner", "/ad_slot", "/adslot",
            "/popunder", "/popads", "/pop.js", "/pu.js", "/pops.js", "/popup.js",
            "/prebid.js", "/prebid.min.js", "/adsbygoogle.js", "/gpt.js", "/pubads_impl",
            "/fbevents.js", "/gtag/js", "/analytics.js", "/ga.js", "/gtm.js", "/bat.js",
            "/uwt.js", "/tracking-pixel", "/track/pixel", "/collect?v=", "/sponsor_ad",
            "/malvertising", "/afu.php", "/in/multitag", "/a/display.php", "/invoke.js",
            "/adframe", "/adscript", "/outstream", "/interstitial", "/sticky-ad",
            "/native-ad", "/nativeads", "/push-worker", "/sw-push", "/onesignal"
        )

        private val BLOCKED_URL_PATTERNS = listOf(
            Regex("""[/?&_](ad_?slot|ad_?unit|ad_?banner|ad_?tag|popunder|doubleclick|googlesyndication|zoneid)[=&/.]"""),
            Regex("""/(ads?|advert(ising)?|banners?|sponsor(ed)?|pop(up|under)?s?)/(js|tag|serve|deliver|click|imp|impression|view|pixel|show)"""),
            Regex("""/(track(ing|er)?|telemetry|beacon|pixel|popunder|popads)\.(js|gif|png|php)""")
        )

        private val IAB_BANNER_SIZE_REGEX = Regex(
            """[/_-](300x250|320x50|320x100|300x100|300x50|728x90|468x60|160x600|970x90|970x250|336x280)[._/-]"""
        )

        val DEFAULT_CORE_DOMAINS = setOf(
            "doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "googletagmanager.com", "google-analytics.com", "adservice.google.com",
            "adservice.google.de", "amazon-adsystem.com", "taboola.com", "outbrain.com",
            "criteo.com", "adnxs.com", "pubmatic.com", "rubiconproject.com", "openx.net",
            "propellerads.com", "popads.net", "popcash.net", "exoclick.com", "exosrv.com",
            "realsrv.com", "magsrv.com", "pemsrv.com", "adtng.com", "tsyndicate.com",
            "trafficjunky.net", "trafficstars.com", "juicyads.com", "adsterra.com",
            "adspyglass.com", "plugrush.com", "mgid.com", "revcontent.com",
            "scorecardresearch.com", "quantserve.com", "hotjar.com", "mixpanel.com",
            "coinhive.com", "monetag.com", "hilltopads.net", "clickadu.com",
            "admaven.com", "highcpmgate.com", "highrevenuegate.com", "effectivegatecpm.com",
            "profitablegatecpm.com", "topcreativeformat.com", "strpjmp.com",
            "testsafebrowsing.appspot.com"
        )

        const val EMPTY_VAST_XML = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><VAST version=\"3.0\"></VAST>"

        /**
         * Video-safe Document-Start JavaScript Shield:
         * - Locks window.open, push prompts, synthetic external <a target="_blank">.click(), and popunder SDKs
         * - Removes IAB banner iframes, affiliate promo tiles, and known ad slots
         * - Strictly preserves <video> elements, video player containers, and non-ad video <iframe> embeds!
         */
        val DOCUMENT_START_SHIELD_JS: String = """
            (function() {
                if (window.__sunglassesDocStartActive) return;
                window.__sunglassesDocStartActive = true;

                // 1. Permanently freeze window.open so popunder scripts cannot open popups
                try {
                    Object.defineProperty(window, 'open', {
                        value: function() { return null; },
                        writable: false,
                        configurable: false
                    });
                } catch (e) {
                    try { window.open = function() { return null; }; } catch (e2) {}
                }

                // 2. Deny web push-notification spam prompts silently
                try {
                    if (window.Notification) {
                        Object.defineProperty(Notification, 'permission', { get: function() { return 'denied'; } });
                        Notification.requestPermission = function(cb) {
                            if (typeof cb === 'function') { try { cb('denied'); } catch (e) {} }
                            return Promise.resolve('denied');
                        };
                    }
                } catch (e) {}

                // 3. Trap infamous popunder & ad-network global variables
                ['PopAds', 'popns', 'popMagic', 'zfgloadedpopup', 'atOptions', 'ExoLoader', 'aclib', 'adcashMacros', '_pop', 'u_pop', 'AdProvider'].forEach(function(prop) {
                    try {
                        Object.defineProperty(window, prop, {
                            get: function() { return undefined; },
                            set: function() {},
                            configurable: false
                        });
                    } catch (e) {}
                });

                // 4. Block synthetic JS-triggered clicks on offscreen / target="_blank" external hijack links
                try {
                    var origAnchorClick = HTMLAnchorElement.prototype.click;
                    HTMLAnchorElement.prototype.click = function() {
                        try {
                            var href = (this.href || '').toLowerCase();
                            var isBlank = (this.target || '').toLowerCase() === '_blank';
                            var isOffscreen = !document.body || !document.body.contains(this);
                            var isExternal = href.indexOf('http') === 0 && href.indexOf(location.hostname.toLowerCase()) === -1;
                            if ((isBlank || isOffscreen) && isExternal) {
                                return;
                            }
                        } catch (e) {}
                        return origAnchorClick.apply(this, arguments);
                    };
                } catch (e) {}

                // 5. Video-safe unambiguous ad CSS selectors
                var AD_CSS = [
                    'ins.adsbygoogle', '.adsbygoogle', 'ins.eas6a97888e', 'ins[data-zoneid]',
                    '[id^="google_ads"]', '[id^="div-gpt-ad"]', '[id^="taboola"]', '[id^="outbrain"]',
                    '[id^="exo_"]', '[class^="exo-"]', '[class*="exo-native"]', '[class*="tj-ad"]',
                    '.ad-banner', '.ad_banner', '.ads-banner', '.banner-ad', '.sticky-ad', '.sticky_ad',
                    '.ad-slot', '.adslot', '.ad-unit', '.floating-ad', '.bottom-ad', '.popunder', '.popup-ad',
                    '.sponsored-ad', '.sponsored-content', '.native-ad', '.taboola', '.outbrain', '.mgid',
                    '[data-ad-slot]', '[data-ad-client]', '[data-google-query-id]', '[data-ad-unit]', '[data-zoneid]',
                    'iframe[src*="doubleclick"]', 'iframe[src*="googlesyndication"]', 'iframe[src*="adnxs"]',
                    'iframe[src*="taboola"]', 'iframe[src*="outbrain"]', 'iframe[src*="exoclick"]',
                    'iframe[src*="exosrv"]', 'iframe[src*="popads"]', 'iframe[src*="adsterra"]',
                    'iframe[src*="monetag"]', 'iframe[src*="realsrv"]', 'iframe[src*="magsrv"]',
                    'iframe[src*="pemsrv"]', 'iframe[src*="adtng"]', 'iframe[src*="tsyndicate"]',
                    'iframe[src*="trafficjunky"]', 'iframe[src*="trafficstars"]', 'iframe[src*="juicyads"]',
                    'iframe[src*="mgid"]', 'iframe[src*="criteo"]', 'iframe[src*="pubmatic"]',
                    'iframe[src*="adspyglass"]', 'iframe[src*="plugrush"]', 'iframe[src*="zoneid="]',
                    'iframe[id*="google_ads"]', 'iframe[name*="google_ads"]',
                    'ytd-ad-slot-renderer', 'ytm-promoted-sparkles-web-renderer', 'ytm-promoted-video-renderer',
                    'ytm-companion-slot', '.ytp-ad-overlay-container', '.ytp-ad-module',
                    '.ad-showing .video-ads', '.ad-interrupting .video-ads'
                ].join(', ') + ' { display: none !important; visibility: hidden !important; height: 0 !important; min-height: 0 !important; max-height: 0 !important; overflow: hidden !important; pointer-events: none !important; }';

                function ensureStyleInjected() {
                    var root = document.head || document.documentElement;
                    if (!root || document.getElementById('sunglasses-cosmetic-shield')) return;
                    var style = document.createElement('style');
                    style.id = 'sunglasses-cosmetic-shield';
                    style.type = 'text/css';
                    style.appendChild(document.createTextNode(AD_CSS));
                    root.appendChild(style);
                }

                var AD_LINK_RE = /(exoclick|exosrv|realsrv|magsrv|pemsrv|adtng|tsyndicate|trafficjunky|trafficstars|juicyads|adsterra|monetag|propeller|popads|adspyglass|plugrush|crakrevenue|strpjmp|stripchat|bongacams|chaturbate|livejasmin|jerkmate|myfreecams|zoneid=|aff_id=|click_id=|clickid=)/i;
                var VIDEO_EMBED_RE = /(\/embed|\/player|\/video|\/stream|youtube\.com|youtu\.be|vimeo\.com|dailymotion\.com)/i;

                function isBannerSize(w, h) {
                    if (w <= 0 || h <= 0) return false;
                    // Classic mobile & desktop IAB banner sizes (strictly excludes full 16:9 video players!)
                    if (h <= 115 && w >= 240) return true; // 320x50, 320x100, 300x50, 300x100, 468x60, 728x90, 970x90
                    if (w >= 285 && w <= 345 && h >= 235 && h <= 290) return true; // 300x250, 336x280
                    if (w >= 145 && w <= 175 && h >= 550 && h <= 630) return true; // 160x600 skyscraper
                    return false;
                }

                // 6. Video-safe DOM sweeper: NEVER hides <video> or embedded video <iframe> players!
                var sweepScheduled = false;
                function runDomSweep() {
                    sweepScheduled = false;
                    ensureStyleInjected();

                    // Remove external meta-refresh spam redirects
                    try {
                        var hostNow = (location.hostname || '').toLowerCase();
                        document.querySelectorAll('meta[http-equiv="refresh" i]').forEach(function(m) {
                            var content = (m.getAttribute('content') || '').toLowerCase();
                            if (content.indexOf('url=') !== -1 && hostNow && content.indexOf(hostNow) === -1) {
                                m.remove();
                            }
                        });
                    } catch (e) {}

                    // Auto-skip video pre-roll skip buttons
                    try {
                        document.querySelectorAll('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button, .skip-ad').forEach(function(btn) {
                            if (btn && typeof btn.click === 'function') btn.click();
                        });
                    } catch (e) {}

                    try {
                        var vw = window.innerWidth || 360;
                        var vh = window.innerHeight || 640;
                        var hostLower = (location.hostname || '').toLowerCase();

                        // Case A: Invisible full-screen external <a> hijack links & external ad/affiliate banners
                        document.querySelectorAll('a[href]').forEach(function(a) {
                            if (a.querySelector && a.querySelector('video')) return;
                            var href = (a.href || '').toLowerCase();
                            if (href.indexOf('http') !== 0 || (hostLower && href.indexOf(hostLower) !== -1)) return;
                            if (AD_LINK_RE.test(href)) {
                                a.style.setProperty('display', 'none', 'important');
                                a.style.setProperty('pointer-events', 'none', 'important');
                                return;
                            }
                            var st = window.getComputedStyle(a);
                            if (st.position !== 'fixed' && st.position !== 'absolute') return;
                            var r = a.getBoundingClientRect();
                            if (r.width >= vw * 0.55 && r.height >= vh * 0.45 && a.children.length === 0) {
                                a.style.setProperty('display', 'none', 'important');
                                a.style.setProperty('pointer-events', 'none', 'important');
                            }
                        });

                        // Case B: High z-index ad/consent modal overlays (strictly skip anything containing video or iframe!)
                        document.querySelectorAll('div, section, aside').forEach(function(el) {
                            if (el.querySelector && el.querySelector('video, iframe')) return;
                            var idCls = ((el.id || '') + ' ' + (typeof el.className === 'string' ? el.className : '')).toLowerCase();
                            if (!/(popunder|popup-ad|ad-overlay|ad_overlay|admodal|exo-ad|propeller|monetag|onetrust|sp_message)/.test(idCls)) return;
                            var st = window.getComputedStyle(el);
                            if (st.position === 'fixed' || parseInt(st.zIndex || '0', 10) >= 9999) {
                                el.style.setProperty('display', 'none', 'important');
                                el.style.setProperty('pointer-events', 'none', 'important');
                                if (document.body && document.body.style.overflow === 'hidden') {
                                    document.body.style.setProperty('overflow', 'auto', 'important');
                                }
                            }
                        });

                        // Case C: Third-party IAB banner iframes (strictly skips real embedded video players!)
                        document.querySelectorAll('iframe').forEach(function(frame) {
                            var src = (frame.getAttribute('src') || frame.getAttribute('data-src') || '').toLowerCase();
                            if (VIDEO_EMBED_RE.test(src)) return;
                            var isExternal = src.indexOf('http') === 0 && hostLower && src.indexOf(hostLower) === -1;
                            if (AD_LINK_RE.test(src)) {
                                frame.style.setProperty('display', 'none', 'important');
                                return;
                            }
                            if (isExternal || src === '' || src === 'about:blank') {
                                var r = frame.getBoundingClientRect();
                                if (isBannerSize(Math.round(r.width), Math.round(r.height))) {
                                    frame.style.setProperty('display', 'none', 'important');
                                }
                            }
                        });
                    } catch (e) {}
                }

                function scheduleSweep() {
                    if (sweepScheduled) return;
                    sweepScheduled = true;
                    setTimeout(runDomSweep, 220);
                }

                function attachObserver() {
                    ensureStyleInjected();
                    runDomSweep();
                    var target = document.documentElement || document.body;
                    if (target && typeof MutationObserver !== 'undefined') {
                        var obs = new MutationObserver(function() { scheduleSweep(); });
                        obs.observe(target, { childList: true, subtree: true });
                    }
                    setInterval(runDomSweep, 1800);
                }

                if (document.readyState === 'loading') {
                    document.addEventListener('DOMContentLoaded', attachObserver, { once: true });
                    ensureStyleInjected();
                } else {
                    attachObserver();
                }
            })();
        """.trimIndent()
    }
}
