// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.browser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.SafeBrowsingResponse
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ScriptHandler
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.officialmelock.sunglasses.i18n.trNonCompose
import com.officialmelock.sunglasses.vault.DetectedWebVideo
import com.officialmelock.sunglasses.vault.VaultVideoDetector
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import java.net.URI
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

data class LongPressWebTarget(
    val linkUrl: String? = null,
    val title: String? = null,
    val previewImageUrl: String? = null,
    val videoUrl: String? = null
) {
    val hasActionableContent: Boolean
        get() = !linkUrl.isNullOrBlank() || !previewImageUrl.isNullOrBlank() || !videoUrl.isNullOrBlank()
}

/**
 * Callbacks bridging the hardened WebView with the Compose Browser UI.
 */
interface HardenedBrowserCallbacks {
    fun onUrlChanged(url: String)
    fun onTitleChanged(title: String)
    fun onProgressChanged(progress: Int)
    fun onNavigationStateChanged(canGoBack: Boolean, canGoForward: Boolean, isLoading: Boolean)
    fun onAdOrTrackerBlocked(url: String)
    fun onVideoDetected(video: DetectedWebVideo)
    fun onLongPressTarget(target: LongPressWebTarget)
    fun onSpamRedirectBlocked(blockedUrl: String, host: String)
    fun onSecurityAlert(message: String)
    fun onEnterFullscreenVideo(view: View, callback: WebChromeClient.CustomViewCallback)
    fun onExitFullscreenVideo()
}

data class BrowserHardeningConfig(
    val adBlockEnabled: Boolean = true,
    val javaScriptEnabled: Boolean = true,
    val blockAllCookies: Boolean = false
)

/**
 * Creates and hardens an isolated Android WebView with:
 * - document_start JavaScript anti-popup & MutationObserver cosmetic ad-shield (runs BEFORE page JS!)
 * - Strict WebChromeClient.onCreateWindow() popup & popunder killer
 * - First-party / third-party aware Ad, Tracker, VAST Video-Ad, and Click-Hijack blocker
 * - Zero download / backdoor / intent / filesystem / hardware-spying exposure
 */
object HardenedWebViewFactory {

    // Privacy-sanitized generic Android Chrome mobile User-Agent (hides device model & "wv" marker)
    const val SANITIZED_MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    val PRIVACY_HEADERS: Map<String, String> = mapOf(
        "DNT" to "1",
        "Sec-GPC" to "1"
    )

    private val SEARCH_ENGINE_BASES = setOf(
        "duckduckgo.com",
        "startpage.com",
        "qwant.com"
    )

    private val mainHandler = Handler(Looper.getMainLooper())

    fun create(
        context: Context,
        adBlocker: AdBlockerEngine,
        configProvider: () -> BrowserHardeningConfig,
        callbacks: HardenedBrowserCallbacks
    ): WebView {
        val webView = WebView(context)
        val currentMainFrameUrl = AtomicReference<String?>(null)
        var docStartScriptHandler: ScriptHandler? = null

        fun syncDocumentStartScript(cfg: BrowserHardeningConfig) {
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
            try {
                if (cfg.adBlockEnabled && cfg.javaScriptEnabled) {
                    if (docStartScriptHandler == null) {
                        docStartScriptHandler = WebViewCompat.addDocumentStartJavaScript(
                            webView,
                            AdBlockerEngine.DOCUMENT_START_SHIELD_JS,
                            setOf("*")
                        )
                    }
                } else {
                    docStartScriptHandler?.remove()
                    docStartScriptHandler = null
                }
            } catch (_: Exception) {
                // Safe fallback to onPageCommitVisible injection
            }
        }

        val initialConfig = configProvider()
        applyHardeningSettings(webView, initialConfig)
        syncDocumentStartScript(initialConfig)

        // Always block automatic/unsolicited downloads — verified videos go explicitly via Vault button
        webView.setDownloadListener { _, _, _, _, _ ->
            mainHandler.post {
                callbacks.onSecurityAlert(
                    trNonCompose(
                        "Download blockiert – Videos kannst du unten über den Vault-Button verschlüsselt speichern.",
                        "Download blocked – use the Vault button below to save videos encrypted."
                    )
                )
            }
        }

        // Custom hardened long-press handler: detects links, linked thumbnail cards, AND hover-preview videos
        // so the user gets "In neuem Tab öffnen" without ever exposing unsafe native download menus.
        var lastTouchX = 0f
        var lastTouchY = 0f
        @SuppressLint("ClickableViewAccessibility")
        webView.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
                lastTouchX = event.x
                lastTouchY = event.y
            }
            false
        }
        webView.isLongClickable = true
        webView.setOnLongClickListener { view ->
            val wv = view as? WebView ?: return@setOnLongClickListener true
            val hit = wv.hitTestResult
            val hitAnchor = if (hit.type == WebView.HitTestResult.SRC_ANCHOR_TYPE) {
                hit.extra?.trim()?.takeIf { it.startsWith("http", ignoreCase = true) }
            } else {
                null
            }
            val hitImage = if (hit.type == WebView.HitTestResult.IMAGE_TYPE ||
                hit.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
            ) {
                hit.extra?.trim()?.takeIf { it.startsWith("http", ignoreCase = true) }
            } else {
                null
            }

            fun dispatchIfActionable(target: LongPressWebTarget) {
                if (target.hasActionableContent) {
                    wv.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    callbacks.onLongPressTarget(target)
                }
            }

            val cfg = configProvider()
            val wvWidth = wv.width.coerceAtLeast(1)
            val wvHeight = wv.height.coerceAtLeast(1)
            val rx = (lastTouchX / wvWidth.toFloat()).coerceIn(0f, 1f)
            val ry = (lastTouchY / wvHeight.toFloat()).coerceIn(0f, 1f)

            if (cfg.javaScriptEnabled) {
                val js = buildLongPressLookupJs(rx, ry)
                wv.evaluateJavascript(js) { raw ->
                    var domLink: String? = null
                    var domTitle: String? = null
                    var domPreview: String? = null
                    var domVideo: String? = null
                    if (!raw.isNullOrBlank() && raw != "null") {
                        try {
                            val unquoted = if (raw.startsWith("\"") && raw.endsWith("\"")) {
                                JSONTokener(raw).nextValue() as? String
                            } else {
                                raw
                            }
                            if (!unquoted.isNullOrBlank()) {
                                val obj = JSONObject(unquoted)
                                domLink = obj.optString("linkUrl").trim()
                                    .takeIf { it.startsWith("http", ignoreCase = true) }
                                domTitle = obj.optString("title").trim().ifBlank { null }
                                domPreview = obj.optString("previewUrl").trim()
                                    .takeIf { it.startsWith("http", ignoreCase = true) }
                                domVideo = obj.optString("videoSrc").trim()
                                    .takeIf { it.startsWith("http", ignoreCase = true) }
                            }
                        } catch (_: Exception) {
                            // Fall back to HitTestResult / requestFocusNodeHref
                        }
                    }

                    val mergedLink = domLink ?: hitAnchor
                    val mergedPreview = domPreview ?: hitImage
                    if (mergedLink != null || mergedPreview != null || domVideo != null) {
                        dispatchIfActionable(
                            LongPressWebTarget(
                                linkUrl = mergedLink,
                                title = domTitle,
                                previewImageUrl = mergedPreview,
                                videoUrl = domVideo
                            )
                        )
                    } else if (hit.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) {
                        // Extra native fallback when an image link wasn't caught by elementFromPoint
                        val focusHandler = Handler(Looper.getMainLooper()) { m ->
                            val href = m.data.getString("url")?.trim()
                                ?.takeIf { it.startsWith("http", ignoreCase = true) }
                            val src = m.data.getString("src")?.trim()
                                ?.takeIf { it.startsWith("http", ignoreCase = true) }
                            val title = m.data.getString("title")?.trim()?.ifBlank { null }
                            dispatchIfActionable(
                                LongPressWebTarget(
                                    linkUrl = href,
                                    title = title,
                                    previewImageUrl = src ?: hitImage
                                )
                            )
                            true
                        }
                        wv.requestFocusNodeHref(focusHandler.obtainMessage())
                    }
                }
            } else {
                // JavaScript disabled: use native Android WebView focus node href inspection
                val focusHandler = Handler(Looper.getMainLooper()) { m ->
                    val href = m.data.getString("url")?.trim()
                        ?.takeIf { it.startsWith("http", ignoreCase = true) } ?: hitAnchor
                    val src = m.data.getString("src")?.trim()
                        ?.takeIf { it.startsWith("http", ignoreCase = true) } ?: hitImage
                    val title = m.data.getString("title")?.trim()?.ifBlank { null }
                    dispatchIfActionable(
                        LongPressWebTarget(
                            linkUrl = href,
                            title = title,
                            previewImageUrl = src
                        )
                    )
                    true
                }
                wv.requestFocusNodeHref(focusHandler.obtainMessage())
            }
            true
        }

        webView.webViewClient = object : WebViewClient() {

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val reqUrl = request?.url?.toString() ?: return null
                if (request.isForMainFrame) {
                    currentMainFrameUrl.set(reqUrl)
                }
                val config = configProvider()
                val pageUrl = currentMainFrameUrl.get()
                if (config.adBlockEnabled &&
                    adBlocker.shouldBlock(
                        url = reqUrl,
                        isMainFrame = request.isForMainFrame,
                        pageUrl = pageUrl
                    )
                ) {
                    mainHandler.post { callbacks.onAdOrTrackerBlocked(reqUrl) }
                    return if (adBlocker.isVastAdUrl(reqUrl)) {
                        emptyVastXmlResponse()
                    } else {
                        emptyBlockedResponse()
                    }
                }
                // Passively detect streamable online videos so user can optionally save them encrypted into Vault
                VaultVideoDetector.inspectUrl(reqUrl)?.let { detectedVideo ->
                    mainHandler.post { callbacks.onVideoDetected(detectedVideo) }
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val reqUrl = request?.url?.toString() ?: return true
                val config = configProvider()
                val blocker = if (config.adBlockEnabled) adBlocker else null
                val currentPage = view?.url ?: currentMainFrameUrl.get()

                return when (val decision = UrlSecurityPolicy.evaluateNavigation(reqUrl, blocker)) {
                    is UrlSecurityPolicy.NavigationDecision.Allow -> {
                        handleAllowedMainFrameNavigation(
                            targetUrl = decision.url,
                            currentPageUrl = currentPage,
                            request = request,
                            config = config,
                            adBlocker = adBlocker,
                            callbacks = callbacks,
                            onProceed = { false }
                        )
                    }
                    is UrlSecurityPolicy.NavigationDecision.UpgradeToHttps -> {
                        handleAllowedMainFrameNavigation(
                            targetUrl = decision.upgradedUrl,
                            currentPageUrl = currentPage,
                            request = request,
                            config = config,
                            adBlocker = adBlocker,
                            callbacks = callbacks,
                            onProceed = {
                                view?.loadUrl(decision.upgradedUrl, PRIVACY_HEADERS)
                                true
                            }
                        )
                    }
                    is UrlSecurityPolicy.NavigationDecision.Block -> {
                        mainHandler.post {
                            if (decision.category == UrlSecurityPolicy.BlockCategory.MALICIOUS_HOST) {
                                callbacks.onAdOrTrackerBlocked(reqUrl)
                            }
                            callbacks.onSecurityAlert(decision.reason)
                        }
                        true
                    }
                }
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                syncDocumentStartScript(configProvider())
                if (!url.isNullOrBlank()) {
                    currentMainFrameUrl.set(url)
                    callbacks.onUrlChanged(url)
                }
                callbacks.onNavigationStateChanged(
                    canGoBack = view?.canGoBack() == true,
                    canGoForward = view?.canGoForward() == true,
                    isLoading = true
                )
            }

            override fun onPageCommitVisible(view: WebView?, url: String?) {
                super.onPageCommitVisible(view, url)
                injectShieldFallbackIfEnabled(view, configProvider())
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (!url.isNullOrBlank()) {
                    currentMainFrameUrl.set(url)
                    callbacks.onUrlChanged(url)
                }
                injectShieldFallbackIfEnabled(view, configProvider())
                callbacks.onNavigationStateChanged(
                    canGoBack = view?.canGoBack() == true,
                    canGoForward = view?.canGoForward() == true,
                    isLoading = false
                )
            }

            override fun onReceivedSslError(
                view: WebView?,
                handler: SslErrorHandler?,
                error: SslError?
            ) {
                handler?.cancel()
                callbacks.onSecurityAlert(
                    trNonCompose(
                        "Unsicheres SSL-Zertifikat erkannt – Verbindung zum Schutz abgebrochen.",
                        "Insecure SSL certificate detected – connection aborted for your protection."
                    )
                )
            }

            override fun onSafeBrowsingHit(
                view: WebView?,
                request: WebResourceRequest?,
                threatType: Int,
                callback: SafeBrowsingResponse?
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    callback?.backToSafety(false)
                }
                callbacks.onSecurityAlert(
                    trNonCompose(
                        "Safe Browsing: Gefährliche/Malware-Website blockiert!",
                        "Safe Browsing: Dangerous or malware website blocked!"
                    )
                )
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                callbacks.onProgressChanged(newProgress)
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) {
                    callbacks.onTitleChanged(title)
                }
            }

            /**
             * Strict Popup & Popunder Killer!
             * Because setSupportMultipleWindows(true) is active, EVERY window.open() and
             * <a target="_blank"> ad popup lands here instead of hijacking the current tab!
             */
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                val config = configProvider()
                val pageUrl = view?.url ?: currentMainFrameUrl.get()

                // Always kill script-triggered popups & dialogs unconditionally
                if (!isUserGesture || isDialog) {
                    mainHandler.post { callbacks.onAdOrTrackerBlocked("popup://blocked") }
                    return false
                }

                // For user-tapped target="_blank" links, inspect the exact tapped link URL
                val hitExtra = view?.hitTestResult?.extra?.trim()
                if (hitExtra.isNullOrBlank() || !hitExtra.startsWith("http", ignoreCase = true)) {
                    mainHandler.post { callbacks.onAdOrTrackerBlocked("popup://blank-hijack") }
                    return false
                }

                val targetUrl = if (hitExtra.startsWith("http://", ignoreCase = true)) {
                    "https://" + hitExtra.substring(7)
                } else {
                    hitExtra
                }

                if (config.adBlockEnabled) {
                    val isBlockedAd = adBlocker.shouldBlock(targetUrl, isMainFrame = true, pageUrl = pageUrl)
                    val pageBase = pageUrl?.let { UrlSecurityPolicy.extractRegistrableDomain(it) }
                    val targetBase = UrlSecurityPolicy.extractRegistrableDomain(targetUrl)
                    val fromSearchEngine = pageBase in SEARCH_ENGINE_BASES
                    val sameDomain = pageBase != null && pageBase == targetBase

                    // Kill ad/spam popups AND unsolicited cross-domain target="_blank" popunders (except from search results!)
                    if (isBlockedAd || (!sameDomain && !fromSearchEngine)) {
                        val targetHost = UrlSecurityPolicy.extractDisplayHost(targetUrl)
                        mainHandler.post {
                            callbacks.onAdOrTrackerBlocked(targetUrl)
                            callbacks.onSpamRedirectBlocked(targetUrl, targetHost)
                        }
                        return false
                    }
                }

                // Legitimate same-site or search-result target="_blank" link: open cleanly in current tab
                view.loadUrl(targetUrl, PRIVACY_HEADERS)
                return false
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                request?.deny()
                callbacks.onSecurityAlert(
                    trNonCompose(
                        "Zugriff auf Kamera/Mikrofon durch Website blockiert.",
                        "Website access to camera/microphone blocked."
                    )
                )
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: GeolocationPermissions.Callback?
            ) {
                callback?.invoke(origin, false, false)
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<android.net.Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                filePathCallback?.onReceiveValue(null)
                callbacks.onSecurityAlert(
                    trNonCompose(
                        "Dateizugriff für Websites ist aus Sicherheitsgründen deaktiviert.",
                        "Website file access is disabled for security reasons."
                    )
                )
                return true
            }

            override fun onJsAlert(
                view: WebView?,
                url: String?,
                message: String?,
                result: JsResult?
            ): Boolean {
                result?.cancel()
                return true
            }

            override fun onJsConfirm(
                view: WebView?,
                url: String?,
                message: String?,
                result: JsResult?
            ): Boolean {
                result?.cancel()
                return true
            }

            override fun onJsPrompt(
                view: WebView?,
                url: String?,
                message: String?,
                defaultValue: String?,
                result: JsPromptResult?
            ): Boolean {
                result?.cancel()
                return true
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (view != null && callback != null) {
                    callbacks.onEnterFullscreenVideo(view, callback)
                }
            }

            override fun onHideCustomView() {
                callbacks.onExitFullscreenVideo()
            }
        }

        return webView
    }

    private fun handleAllowedMainFrameNavigation(
        targetUrl: String,
        currentPageUrl: String?,
        request: WebResourceRequest,
        config: BrowserHardeningConfig,
        adBlocker: AdBlockerEngine,
        callbacks: HardenedBrowserCallbacks,
        onProceed: () -> Boolean
    ): Boolean {
        if (config.adBlockEnabled && request.isForMainFrame) {
            // 1. Block involuntary script-driven cross-domain spam redirects (no user tap)
            if (UrlSecurityPolicy.isInvoluntaryCrossDomainSpamRedirect(
                    currentPageUrl = currentPageUrl,
                    targetUrl = targetUrl,
                    hasUserGesture = request.hasGesture(),
                    isServerRedirect = request.isRedirect
                )
            ) {
                val targetHost = UrlSecurityPolicy.extractDisplayHost(targetUrl)
                mainHandler.post {
                    callbacks.onAdOrTrackerBlocked(targetUrl)
                    callbacks.onSpamRedirectBlocked(targetUrl, targetHost)
                }
                return true
            }

            // 2. Block first-click popunder / affiliate / throwaway-TLD hijacks even when user tapped "Play"!
            val uri = try { URI(targetUrl) } catch (_: Exception) { null }
            val targetHost = uri?.host?.lowercase(Locale.ROOT)
            val currentBase = currentPageUrl?.let { UrlSecurityPolicy.extractRegistrableDomain(it) }
            val targetBase = UrlSecurityPolicy.extractRegistrableDomain(targetUrl)
            val isCrossDomain = currentBase != null && targetBase != null && currentBase != targetBase
            val fromSearchEngine = currentBase in SEARCH_ENGINE_BASES

            if (isCrossDomain && !fromSearchEngine && targetHost != null) {
                val pathLower = (uri.rawPath ?: "").lowercase(Locale.ROOT)
                val queryLower = (uri.rawQuery ?: "").lowercase(Locale.ROOT)
                if (adBlocker.isClickHijackOrAffiliateRedirect(targetHost, pathLower, queryLower)) {
                    val displayHost = UrlSecurityPolicy.extractDisplayHost(targetUrl)
                    mainHandler.post {
                        callbacks.onAdOrTrackerBlocked(targetUrl)
                        callbacks.onSpamRedirectBlocked(targetUrl, displayHost)
                    }
                    return true
                }
            }
        }
        return onProceed()
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun applyHardeningSettings(webView: WebView, config: BrowserHardeningConfig) {
        val settings = webView.settings

        settings.javaScriptEnabled = config.javaScriptEnabled
        settings.javaScriptCanOpenWindowsAutomatically = false
        // MUST be true so WebChromeClient.onCreateWindow() intercepts and silently KILLS popups!
        settings.setSupportMultipleWindows(true)

        settings.allowFileAccess = false
        settings.allowContentAccess = false
        @Suppress("DEPRECATION")
        settings.allowFileAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        settings.allowUniversalAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        settings.databaseEnabled = false
        @Suppress("DEPRECATION")
        settings.saveFormData = false
        @Suppress("DEPRECATION")
        settings.setGeolocationEnabled(false)

        settings.domStorageEnabled = true
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            settings.safeBrowsingEnabled = true
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
            WebSettingsCompat.setSafeBrowsingEnabled(settings, true)
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, true)
        }

        settings.cacheMode = WebSettings.LOAD_NO_CACHE
        settings.userAgentString = SANITIZED_MOBILE_UA

        settings.mediaPlaybackRequiresUserGesture = true
        settings.loadsImagesAutomatically = true
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.builtInZoomControls = true
        settings.displayZoomControls = false

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(!config.blockAllCookies)
        cookieManager.setAcceptThirdPartyCookies(webView, false)
    }

    private fun injectShieldFallbackIfEnabled(view: WebView?, config: BrowserHardeningConfig) {
        if (view != null && config.adBlockEnabled && config.javaScriptEnabled) {
            view.evaluateJavascript(AdBlockerEngine.DOCUMENT_START_SHIELD_JS, null)
        }
    }

    /**
     * Resolves the link, preview thumbnail, title, and/or <video> source under a long-press
     * point using normalized viewport coordinates (accurate across HiDPI & pinch-zoom).
     */
    private fun buildLongPressLookupJs(rx: Float, ry: Float): String {
        val rxStr = String.format(Locale.ROOT, "%.5f", rx)
        val ryStr = String.format(Locale.ROOT, "%.5f", ry)
        return """
            (function() {
                try {
                    var vv = window.visualViewport;
                    var x = vv ? (vv.offsetLeft + $rxStr * vv.width) : ($rxStr * window.innerWidth);
                    var y = vv ? (vv.offsetTop + $ryStr * vv.height) : ($ryStr * window.innerHeight);
                    var el = document.elementFromPoint(x, y);
                    if (!el) return null;

                    var toAbs = function(u) {
                        if (!u || typeof u !== 'string') return '';
                        try { return new URL(u, location.href).href; } catch(e) { return u; }
                    };

                    var a = el.closest ? el.closest('a[href]') : null;
                    if (!a) {
                        // Also support modern video-preview cards where <video> or overlay <div> sits next to <a href>
                        var cur = el;
                        for (var i = 0; i < 4 && cur && cur !== document.body; i++) {
                            if (cur.tagName === 'A' && cur.href) { a = cur; break; }
                            var r = cur.getBoundingClientRect ? cur.getBoundingClientRect() : null;
                            var isCardSized = r && r.width <= window.innerWidth * 0.96 && r.height <= window.innerHeight * 0.7;
                            if (isCardSized && cur.querySelector) {
                                var innerA = cur.querySelector('a[href]');
                                if (innerA && innerA.href) { a = innerA; break; }
                            }
                            cur = cur.parentElement;
                        }
                    }

                    var container = a || el.parentElement || el;
                    var img = (el.tagName === 'IMG') ? el : (container.querySelector ? container.querySelector('img') : null);
                    var vid = (el.tagName === 'VIDEO') ? el : (container.querySelector ? container.querySelector('video') : null);

                    var linkUrl = (a && a.href) ? toAbs(a.href) : '';
                    if (!linkUrl) {
                        var dataHref = el.getAttribute && (el.getAttribute('data-href') || el.getAttribute('data-url'));
                        if (dataHref) linkUrl = toAbs(dataHref);
                    }

                    var rawTitle = '';
                    if (a) rawTitle = a.getAttribute('title') || a.getAttribute('aria-label') || a.innerText || '';
                    if (!rawTitle && img) rawTitle = img.alt || img.title || '';
                    if (!rawTitle && vid) rawTitle = vid.getAttribute('title') || vid.getAttribute('aria-label') || '';
                    rawTitle = rawTitle.replace(/\s+/g, ' ').trim().slice(0, 90);

                    var previewUrl = '';
                    if (img) previewUrl = toAbs(img.currentSrc || img.src || '');
                    if (!previewUrl && vid) previewUrl = toAbs(vid.poster || vid.getAttribute('data-poster') || '');

                    var videoSrc = '';
                    if (vid) {
                        videoSrc = toAbs(vid.currentSrc || vid.src || '');
                        if (!videoSrc && vid.querySelector) {
                            var srcEl = vid.querySelector('source[src]');
                            if (srcEl) videoSrc = toAbs(srcEl.src);
                        }
                    }

                    if (!linkUrl && !previewUrl && !videoSrc) return null;
                    return JSON.stringify({
                        linkUrl: linkUrl,
                        title: rawTitle,
                        previewUrl: previewUrl,
                        videoSrc: videoSrc
                    });
                } catch(e) {
                    return null;
                }
            })();
        """.trimIndent()
    }

    private fun emptyBlockedResponse(): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "utf-8",
            204,
            "No Content",
            mapOf("X-Sunglasses-Blocked" to "1"),
            ByteArrayInputStream(ByteArray(0))
        )
    }

    /**
     * Returns a valid empty VAST 3.0 XML document so HTML5 video players immediately skip
     * blocked pre-roll/mid-roll ads and start playing the real video without hanging!
     */
    private fun emptyVastXmlResponse(): WebResourceResponse {
        val bytes = AdBlockerEngine.EMPTY_VAST_XML.toByteArray(Charsets.UTF_8)
        return WebResourceResponse(
            "application/xml",
            "utf-8",
            200,
            "OK",
            mapOf(
                "Access-Control-Allow-Origin" to "*",
                "X-Sunglasses-Blocked" to "1"
            ),
            ByteArrayInputStream(bytes)
        )
    }
}
