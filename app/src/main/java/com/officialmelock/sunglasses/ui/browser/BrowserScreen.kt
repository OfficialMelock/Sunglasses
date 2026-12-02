// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.ui.browser

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.officialmelock.sunglasses.browser.AdBlockerEngine
import com.officialmelock.sunglasses.browser.BrowserPrivacyWiper
import com.officialmelock.sunglasses.browser.BrowserTabStore
import com.officialmelock.sunglasses.browser.HardenedBrowserCallbacks
import com.officialmelock.sunglasses.browser.HardenedWebViewFactory
import com.officialmelock.sunglasses.browser.LongPressWebTarget
import com.officialmelock.sunglasses.browser.SavedBrowserTab
import com.officialmelock.sunglasses.browser.UrlSecurityPolicy
import com.officialmelock.sunglasses.data.BookmarkRepository
import com.officialmelock.sunglasses.i18n.AppI18n
import com.officialmelock.sunglasses.i18n.tr
import com.officialmelock.sunglasses.i18n.trNonCompose
import com.officialmelock.sunglasses.network.TorVpnAssistant
import com.officialmelock.sunglasses.security.SecurityPreferences
import com.officialmelock.sunglasses.ui.bookmarks.BookmarkEditorDialog
import com.officialmelock.sunglasses.ui.theme.AmberWarning
import com.officialmelock.sunglasses.ui.theme.CyberCyan
import com.officialmelock.sunglasses.ui.theme.ObsidianBackground
import com.officialmelock.sunglasses.ui.theme.ObsidianBorder
import com.officialmelock.sunglasses.ui.theme.ObsidianCard
import com.officialmelock.sunglasses.ui.theme.ObsidianSurface
import com.officialmelock.sunglasses.ui.theme.PanicCrimson
import com.officialmelock.sunglasses.ui.theme.ShieldEmerald
import com.officialmelock.sunglasses.ui.theme.TextMuted
import com.officialmelock.sunglasses.ui.theme.TextPrimary
import com.officialmelock.sunglasses.ui.theme.TextSecondary
import com.officialmelock.sunglasses.vault.DetectedWebImage
import com.officialmelock.sunglasses.vault.DetectedWebVideo
import com.officialmelock.sunglasses.vault.VaultMediaDownloader
import com.officialmelock.sunglasses.vault.VaultMediaPreviewLoader
import com.officialmelock.sunglasses.vault.VaultRepository
import com.officialmelock.sunglasses.vault.VaultVideoDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.util.UUID

private data class BrowserTabState(
    val id: String,
    val url: String,
    val title: String,
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val blockedCount: Int = 0,
    val detectedVideos: List<DetectedWebVideo> = emptyList(),
    val detectedImages: List<DetectedWebImage> = emptyList(),
    val pagePosterUrl: String? = null,
    val activeVideoFrameDataUrl: String? = null
)

private data class PendingBookmarkPopup(
    val title: String,
    val url: String,
    val initialCategory: String,
    val isExisting: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    isVisible: Boolean,
    adBlocker: AdBlockerEngine,
    securityPreferences: SecurityPreferences,
    bookmarkRepository: BookmarkRepository,
    vaultRepository: VaultRepository,
    browserTabStore: BrowserTabStore,
    isDecoyMode: Boolean,
    pendingUrlToLoad: String?,
    onPendingUrlConsumed: () -> Unit,
    onWebViewReady: (WebView?) -> Unit,
    onFullscreenChanged: (Boolean) -> Unit,
    onOpenVault: () -> Unit,
    onQuickSwitchTriggered: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val settings by securityPreferences.settings.collectAsState()
    val realBookmarks by bookmarkRepository.bookmarks.collectAsState()
    val realBookmarkCategories by bookmarkRepository.categories.collectAsState()

    val latestSettings = remember { mutableStateOf(settings) }
    latestSettings.value = settings

    // Restore encrypted tabs ONLY in Real Mode; Decoy Mode always starts clean with 1 anonymous tab!
    val initialRestore = remember(isDecoyMode) {
        if (!isDecoyMode) {
            val (savedTabs, savedActiveId) = browserTabStore.loadTabs()
            if (savedTabs.isNotEmpty()) {
                val restored = savedTabs.map {
                    BrowserTabState(id = it.id, url = it.url, title = it.title)
                }
                val activeId = savedActiveId?.takeIf { id -> restored.any { it.id == id } }
                    ?: restored.first().id
                restored to activeId
            } else {
                val first = BrowserTabState(
                    id = UUID.randomUUID().toString(),
                    url = settings.searchEngine.homeUrl,
                    title = trNonCompose("Startseite", "Home")
                )
                listOf(first) to first.id
            }
        } else {
            val first = BrowserTabState(
                id = UUID.randomUUID().toString(),
                url = settings.searchEngine.homeUrl,
                title = trNonCompose("Startseite", "Home")
            )
            listOf(first) to first.id
        }
    }

    var tabs by remember(isDecoyMode) { mutableStateOf(initialRestore.first) }
    var activeTabId by remember(isDecoyMode) { mutableStateOf(initialRestore.second) }
    val activeTabIdRef = remember { mutableStateOf(activeTabId) }
    activeTabIdRef.value = activeTabId

    val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()

    // Strict sleep-mode WebView pool: ONLY the single active tab holds a live WebView.
    // All other tabs (up to 400) stay completely asleep (0 network, 0 CPU, 0 WebView RAM) until opened!
    val webViewPool = remember(isDecoyMode) { mutableMapOf<String, WebView>() }

    fun hibernateInactiveWebViews(keepActiveId: String) {
        val inactiveIds = webViewPool.keys.filter { it != keepActiveId }
        inactiveIds.forEach { oldId ->
            webViewPool.remove(oldId)?.let { oldWv ->
                (oldWv.parent as? ViewGroup)?.removeView(oldWv)
                oldWv.stopLoading()
                oldWv.onPause()
                oldWv.destroy()
            }
        }
    }

    // Ephemeral in-memory bookmarks for Decoy Mode so real bookmarks are NEVER read or written
    var decoyBookmarkedUrls by remember(isDecoyMode) { mutableStateOf(setOf<String>()) }
    var decoyCategories by remember(isDecoyMode) { mutableStateOf(BookmarkRepository.DEFAULT_FOLDERS) }
    var pendingBookmarkPopup by remember { mutableStateOf<PendingBookmarkPopup?>(null) }

    var addressBarText by remember(activeTabId) { mutableStateOf(activeTab.url) }
    var addressBarFocused by remember { mutableStateOf(false) }
    var securityBanner by remember { mutableStateOf<String?>(null) }
    var blockedRedirectUrl by remember { mutableStateOf<String?>(null) }
    var showShieldSheet by remember { mutableStateOf(false) }
    var showVideoCaptureSheet by remember { mutableStateOf(false) }
    var showTabSwitcherSheet by remember { mutableStateOf(false) }
    var longPressTarget by remember { mutableStateOf<LongPressWebTarget?>(null) }

    // Fullscreen HTML5 video playback state
    var fullscreenVideoView by remember { mutableStateOf<View?>(null) }
    var fullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    fun updateTab(tabId: String, transform: (BrowserTabState) -> BrowserTabState) {
        tabs = tabs.map { if (it.id == tabId) transform(it) else it }
    }

    fun getOrCreateWebView(tab: BrowserTabState): WebView {
        val existing = webViewPool[tab.id]
        if (existing != null) {
            return existing
        }

        val tabId = tab.id
        val created = HardenedWebViewFactory.create(
            context = context,
            adBlocker = adBlocker,
            configProvider = { latestSettings.value.toBrowserConfig() },
            callbacks = object : HardenedBrowserCallbacks {
                override fun onUrlChanged(url: String) {
                    updateTab(tabId) { current ->
                        val hostChanged = UrlSecurityPolicy.extractDisplayHost(url) !=
                            UrlSecurityPolicy.extractDisplayHost(current.url)
                        current.copy(
                            url = url,
                            detectedVideos = if (hostChanged) emptyList() else current.detectedVideos,
                            detectedImages = if (hostChanged) emptyList() else current.detectedImages,
                            pagePosterUrl = if (hostChanged) null else current.pagePosterUrl,
                            activeVideoFrameDataUrl = if (hostChanged) null else current.activeVideoFrameDataUrl
                        )
                    }
                    if (activeTabIdRef.value == tabId && !addressBarFocused) {
                        addressBarText = url
                    }
                }

                override fun onTitleChanged(title: String) {
                    updateTab(tabId) { it.copy(title = title) }
                }

                override fun onProgressChanged(progressValue: Int) {
                    updateTab(tabId) { it.copy(progress = progressValue) }
                }

                override fun onNavigationStateChanged(
                    back: Boolean,
                    forward: Boolean,
                    loading: Boolean
                ) {
                    updateTab(tabId) {
                        it.copy(canGoBack = back, canGoForward = forward, isLoading = loading)
                    }
                }

                override fun onAdOrTrackerBlocked(url: String) {
                    updateTab(tabId) { it.copy(blockedCount = it.blockedCount + 1) }
                }

                override fun onVideoDetected(video: DetectedWebVideo) {
                    updateTab(tabId) { current ->
                        if (current.detectedVideos.none { it.url == video.url }) {
                            current.copy(detectedVideos = (listOf(video) + current.detectedVideos).take(12))
                        } else {
                            current
                        }
                    }
                }

                override fun onLongPressTarget(target: LongPressWebTarget) {
                    if (activeTabIdRef.value == tabId) {
                        longPressTarget = target
                    }
                }

                override fun onSpamRedirectBlocked(blockedUrl: String, host: String) {
                    if (activeTabIdRef.value == tabId) {
                        blockedRedirectUrl = blockedUrl
                        securityBanner = trNonCompose(
                            "Automatische Spam-Weiterleitung zu $host blockiert!",
                            "Blocked automatic spam redirect to $host!"
                        )
                    }
                }

                override fun onSecurityAlert(message: String) {
                    if (activeTabIdRef.value == tabId) {
                        blockedRedirectUrl = null
                        securityBanner = message
                    }
                }

                override fun onEnterFullscreenVideo(
                    view: View,
                    callback: WebChromeClient.CustomViewCallback
                ) {
                    fullscreenVideoView = view
                    fullscreenCallback = callback
                    onFullscreenChanged(true)
                }

                override fun onExitFullscreenVideo() {
                    fullscreenVideoView = null
                    fullscreenCallback?.onCustomViewHidden()
                    fullscreenCallback = null
                    onFullscreenChanged(false)
                }
            }
        ).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            loadUrl(tab.url, HardenedWebViewFactory.PRIVACY_HEADERS)
        }
        webViewPool[tabId] = created
        return created
    }

    val activeWebView = getOrCreateWebView(activeTab)

    // Persist open tabs encrypted whenever tab list, titles, URLs, or active tab change (ONLY in Real Mode!)
    val persistedTabSnapshot = remember(tabs) {
        tabs.map { SavedBrowserTab(id = it.id, title = it.title, url = it.url) }
    }
    LaunchedEffect(persistedTabSnapshot, activeTabId, isDecoyMode) {
        if (!isDecoyMode) {
            withContext(Dispatchers.IO) {
                browserTabStore.saveTabs(
                    tabs = persistedTabSnapshot,
                    activeTabId = activeTabId
                )
            }
        }
    }

    // Immediately hibernate & destroy all inactive tab WebViews after Compose switches to activeTabId
    LaunchedEffect(activeTabId) {
        hibernateInactiveWebViews(keepActiveId = activeTabId)
        val liveActive = webViewPool[activeTabId]
        liveActive?.onResume()
        onWebViewReady(liveActive)
        if (!addressBarFocused) {
            addressBarText = activeTab.url
        }
    }

    // Auto-dismiss transient security warning banner after 6 seconds
    LaunchedEffect(securityBanner) {
        if (securityBanner != null) {
            delay(6_000L)
            securityBanner = null
            blockedRedirectUrl = null
        }
    }

    // Re-apply hardening toggles live to all open tab WebViews
    LaunchedEffect(settings.adBlockEnabled, settings.javaScriptEnabled, settings.blockAllCookies) {
        val cfg = settings.toBrowserConfig()
        webViewPool.values.forEach { wv ->
            HardenedWebViewFactory.applyHardeningSettings(wv, cfg)
        }
    }

    // Keep WebView Tor-Proxy synced with Orbot availability (supports HTTP :8118 and SOCKS5 :9050)
    LaunchedEffect(settings.browserTorProxyEnabled) {
        if (settings.browserTorProxyEnabled) {
            val endpoint = withContext(Dispatchers.IO) { TorVpnAssistant.detectActiveOrbotEndpoint() }
            if (endpoint != null) {
                TorVpnAssistant.applyBrowserTorProxy(true, endpoint)
            } else {
                TorVpnAssistant.applyBrowserTorProxy(false)
                securityPreferences.update { it.copy(browserTorProxyEnabled = false) }
                onShowMessage(
                    trNonCompose(
                        "Orbot-Tor-Proxy nicht mehr aktiv – Browser-Proxy wurde automatisch zurückgesetzt.",
                        "Orbot Tor proxy is no longer active — browser proxy was automatically reset."
                    )
                )
            }
        } else {
            TorVpnAssistant.applyBrowserTorProxy(false)
        }
    }

    fun openNewTab(
        initialUrl: String = settings.searchEngine.homeUrl,
        switchImmediately: Boolean = true,
        initialTitle: String? = null
    ) {
        if (tabs.size >= BrowserTabStore.MAX_PERSISTED_TABS) {
            onShowMessage(
                trNonCompose(
                    "Tab-Limit (${BrowserTabStore.MAX_PERSISTED_TABS} Tabs) erreicht – bitte schließe zuerst ältere Tabs.",
                    "Tab limit (${BrowserTabStore.MAX_PERSISTED_TABS} tabs) reached — please close older tabs first."
                )
            )
            return
        }
        val blocker = if (settings.adBlockEnabled) adBlocker else null
        val safeUrl = when (val decision = UrlSecurityPolicy.evaluateNavigation(initialUrl, blocker)) {
            is UrlSecurityPolicy.NavigationDecision.Allow -> decision.url
            is UrlSecurityPolicy.NavigationDecision.UpgradeToHttps -> decision.upgradedUrl
            is UrlSecurityPolicy.NavigationDecision.Block -> {
                securityBanner = decision.reason
                return
            }
        }
        val newTab = BrowserTabState(
            id = UUID.randomUUID().toString(),
            url = safeUrl,
            title = initialTitle?.ifBlank { null }
                ?: UrlSecurityPolicy.extractDisplayHost(safeUrl).ifBlank { trNonCompose("Neuer Tab", "New Tab") }
        )
        val updatedTabs = tabs + newTab
        tabs = updatedTabs
        if (switchImmediately) {
            activeTabId = newTab.id
            addressBarText = safeUrl
        } else {
            onShowMessage(
                trNonCompose(
                    "In neuem Hintergrund-Tab geöffnet (${updatedTabs.size} Tabs).",
                    "Opened in new background tab (${updatedTabs.size} tabs)."
                )
            )
        }
    }

    fun closeTab(tabId: String) {
        webViewPool.remove(tabId)?.let { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.stopLoading()
            wv.destroy()
        }
        val remaining = tabs.filterNot { it.id == tabId }
        if (remaining.isEmpty()) {
            val fresh = BrowserTabState(
                id = UUID.randomUUID().toString(),
                url = settings.searchEngine.homeUrl,
                title = trNonCompose("Startseite", "Home")
            )
            tabs = listOf(fresh)
            activeTabId = fresh.id
            addressBarText = fresh.url
        } else {
            tabs = remaining
            if (activeTabId == tabId) {
                activeTabId = remaining.last().id
            }
        }
    }

    fun loadUrlSafelyInActiveOrNewTab(rawTarget: String, preferNewTabIfBusy: Boolean) {
        val resolved = UrlSecurityPolicy.resolveOmniboxInput(rawTarget, settings.searchEngine)
        val blocker = if (settings.adBlockEnabled) adBlocker else null
        when (val decision = UrlSecurityPolicy.evaluateNavigation(resolved, blocker)) {
            is UrlSecurityPolicy.NavigationDecision.Allow -> {
                if (preferNewTabIfBusy && activeTab.url != settings.searchEngine.homeUrl) {
                    openNewTab(decision.url)
                } else {
                    activeWebView.loadUrl(decision.url, HardenedWebViewFactory.PRIVACY_HEADERS)
                }
            }
            is UrlSecurityPolicy.NavigationDecision.UpgradeToHttps -> {
                if (preferNewTabIfBusy && activeTab.url != settings.searchEngine.homeUrl) {
                    openNewTab(decision.upgradedUrl)
                } else {
                    activeWebView.loadUrl(decision.upgradedUrl, HardenedWebViewFactory.PRIVACY_HEADERS)
                }
            }
            is UrlSecurityPolicy.NavigationDecision.Block -> {
                securityBanner = decision.reason
            }
        }
    }

    // Load bookmark or Link-Checker URL requests
    LaunchedEffect(pendingUrlToLoad) {
        if (!pendingUrlToLoad.isNullOrBlank()) {
            loadUrlSafelyInActiveOrNewTab(pendingUrlToLoad, preferNewTabIfBusy = true)
            onPendingUrlConsumed()
        }
    }

    // Cleanly wipe WebView traces and destroy WebViews on unmount (persisted tab URLs stay encrypted in BrowserTabStore!)
    DisposableEffect(isDecoyMode) {
        onDispose {
            onWebViewReady(null)
            fullscreenCallback?.onCustomViewHidden()
            onFullscreenChanged(false)
            webViewPool.values.forEach { wv ->
                (wv.parent as? ViewGroup)?.removeView(wv)
                BrowserPrivacyWiper.wipeAllBrowsingTraces(context, wv)
                wv.destroy()
            }
            webViewPool.clear()
        }
    }

    // Handle Android Back button cleanly (exit fullscreen video -> active WebView back)
    BackHandler(enabled = isVisible && (fullscreenVideoView != null || activeTab.canGoBack)) {
        when {
            fullscreenVideoView != null -> {
                fullscreenCallback?.onCustomViewHidden()
                fullscreenVideoView = null
                fullscreenCallback = null
                onFullscreenChanged(false)
            }
            activeWebView.canGoBack() -> activeWebView.goBack()
        }
    }

    val isCurrentBookmarked = remember(realBookmarks, decoyBookmarkedUrls, activeTab.url, isDecoyMode) {
        if (isDecoyMode) {
            activeTab.url in decoyBookmarkedUrls
        } else {
            bookmarkRepository.isBookmarked(activeTab.url)
        }
    }

    fun navigateFromOmnibox() {
        focusManager.clearFocus()
        loadUrlSafelyInActiveOrNewTab(addressBarText, preferNewTabIfBusy = false)
    }

    fun scanActiveTabForMedia() {
        val currentTabId = activeTab.id
        // 1. Scan HTML5 <video>/<source> elements + posters + live frames + page og:image
        activeWebView.evaluateJavascript(VaultVideoDetector.DOM_VIDEO_SCAN_JS) { rawResult ->
            if (rawResult.isNullOrBlank() || rawResult == "null") return@evaluateJavascript
            try {
                val unquoted = if (rawResult.startsWith("\"") && rawResult.endsWith("\"")) {
                    JSONTokener(rawResult).nextValue() as? String ?: return@evaluateJavascript
                } else {
                    rawResult
                }
                val root = JSONObject(unquoted)
                val pagePoster = root.optString("activePoster").ifBlank { root.optString("pagePoster") }
                    .takeIf { it.startsWith("https://", ignoreCase = true) }
                val activeFrame = root.optString("activeFrame").ifBlank { null }
                val activeDur = root.optLong("activeDurationMs", 0L).coerceAtLeast(0L)
                val activeW = root.optInt("activeW", 0).coerceAtLeast(0)
                val activeH = root.optInt("activeH", 0).coerceAtLeast(0)

                val arr = root.optJSONArray("videos") ?: JSONArray()
                val found = mutableListOf<DetectedWebVideo>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url")
                    VaultVideoDetector.inspectUrl(url)?.let { base ->
                        val poster = obj.optString("poster").takeIf { it.startsWith("https://", true) }
                        val frame = obj.optString("frame").ifBlank { null }
                        val dur = obj.optLong("durationMs", 0L).coerceAtLeast(0L)
                        val w = obj.optInt("w", 0).coerceAtLeast(0)
                        val h = obj.optInt("h", 0).coerceAtLeast(0)
                        val titleHint = obj.optString("title").ifBlank { null }
                        found.add(
                            base.copy(
                                posterUrl = poster,
                                inlineFrameDataUrl = frame,
                                durationMs = dur,
                                width = w,
                                height = h,
                                titleHint = titleHint
                            )
                        )
                    }
                }

                updateTab(currentTabId) { tab ->
                    val byUrl = LinkedHashMap<String, DetectedWebVideo>()
                    // DOM-enriched videos take precedence (carry poster/frame/duration)
                    for (v in found) {
                        byUrl[v.url] = v
                    }
                    // Keep passively intercepted videos (e.g. HLS .m3u8) and enrich missing metadata
                    for (existing in tab.detectedVideos) {
                        val current = byUrl[existing.url]
                        if (current == null) {
                            byUrl[existing.url] = existing.copy(
                                durationMs = if (existing.durationMs > 0L) existing.durationMs else activeDur,
                                width = if (existing.width > 0) existing.width else activeW,
                                height = if (existing.height > 0) existing.height else activeH
                            )
                        }
                    }
                    tab.copy(
                        detectedVideos = byUrl.values.toList().take(12),
                        pagePosterUrl = pagePoster ?: tab.pagePosterUrl,
                        activeVideoFrameDataUrl = activeFrame ?: tab.activeVideoFrameDataUrl
                    )
                }
            } catch (_: Exception) {
                // Safe ignore on malformed DOM return
            }
        }

        // 2. Scan visible high-res <img> elements + alt labels
        activeWebView.evaluateJavascript(VaultVideoDetector.DOM_IMAGE_SCAN_JS) { rawResult ->
            if (rawResult.isNullOrBlank() || rawResult == "null") return@evaluateJavascript
            try {
                val unquoted = if (rawResult.startsWith("\"") && rawResult.endsWith("\"")) {
                    JSONTokener(rawResult).nextValue() as? String ?: return@evaluateJavascript
                } else {
                    rawResult
                }
                val arr = JSONArray(unquoted)
                val found = mutableListOf<DetectedWebImage>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val imgUrl = obj.optString("url")
                    val w = obj.optInt("w", 0)
                    val h = obj.optInt("h", 0)
                    val alt = obj.optString("alt", "")
                    VaultVideoDetector.inspectImageUrl(imgUrl, w, h, alt)?.let { found.add(it) }
                }
                updateTab(currentTabId) { tab ->
                    tab.copy(detectedImages = found.take(24))
                }
            } catch (_: Exception) {
                // Safe ignore
            }
        }
    }

    fun wipeAndResetAllTabs() {
        webViewPool.values.forEach { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            BrowserPrivacyWiper.wipeAllBrowsingTraces(context, wv)
            wv.destroy()
        }
        webViewPool.clear()
        if (!isDecoyMode) {
            browserTabStore.clearAll()
        }
        val home = settings.searchEngine.homeUrl
        val fresh = BrowserTabState(
            id = UUID.randomUUID().toString(),
            url = home,
            title = trNonCompose("Startseite", "Home")
        )
        tabs = listOf(fresh)
        activeTabId = fresh.id
        addressBarText = home
        onShowMessage(
            trNonCompose(
                "Alle Tabs, Cookies & Cache gelöscht – neue anonyme Sitzung gestartet.",
                "All tabs, cookies & cache wiped — started a fresh private session."
            )
        )
    }

    val totalDetectedMedia = activeTab.detectedVideos.size + activeTab.detectedImages.size

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBackground)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Browser Omnibox + Shield + Save Link + Instant Quick-Switch Bar
            Surface(
                color = ObsidianSurface,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Shield + Live Blocked Ads Counter
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (settings.adBlockEnabled) {
                                        ShieldEmerald.copy(alpha = 0.14f)
                                    } else {
                                        AmberWarning.copy(alpha = 0.14f)
                                    }
                                )
                                .border(
                                    1.dp,
                                    if (settings.adBlockEnabled) {
                                        ShieldEmerald.copy(alpha = 0.4f)
                                    } else {
                                        AmberWarning.copy(alpha = 0.4f)
                                    },
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { showShieldSheet = true }
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = tr("Schutzschild öffnen", "Open Security Shield"),
                                tint = if (settings.adBlockEnabled) ShieldEmerald else AmberWarning,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = if (settings.browserTorProxyEnabled) {
                                    "TOR · ${activeTab.blockedCount}"
                                } else {
                                    "${activeTab.blockedCount}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (settings.adBlockEnabled) ShieldEmerald else AmberWarning,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // URL / Search Input Box
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ObsidianCard)
                                .border(
                                    1.dp,
                                    if (addressBarFocused) CyberCyan else ObsidianBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = tr("HTTPS aktiv", "HTTPS active"),
                                tint = if (activeTab.url.startsWith("https://")) ShieldEmerald else AmberWarning,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            BasicTextField(
                                value = addressBarText,
                                onValueChange = { addressBarText = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = TextPrimary,
                                    fontSize = 13.sp
                                ),
                                cursorBrush = SolidColor(CyberCyan),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Go
                                ),
                                keyboardActions = KeyboardActions(
                                    onGo = { navigateFromOmnibox() }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .onFocusChanged { focusState ->
                                        addressBarFocused = focusState.isFocused
                                        if (!focusState.isFocused) {
                                            addressBarText = activeTab.url
                                        }
                                    },
                                decorationBox = { innerTextField ->
                                    Box(contentAlignment = Alignment.CenterStart) {
                                        if (addressBarText.isEmpty()) {
                                            Text(
                                                text = tr("Anonym suchen oder HTTPS-Link...", "Search privately or enter HTTPS URL..."),
                                                color = TextMuted,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        innerTextField()
                                    }
                                }
                            )
                            if (addressBarFocused && addressBarText.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = tr("Eingabe leeren", "Clear input"),
                                    tint = TextSecondary,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable { addressBarText = "" }
                                )
                            }
                        }

                        // Save Link / Bookmark button — opens Category Picker popup!
                        IconButton(
                            onClick = {
                                val existing = if (isDecoyMode) null else bookmarkRepository.findByUrl(activeTab.url)
                                pendingBookmarkPopup = PendingBookmarkPopup(
                                    title = existing?.title ?: activeTab.title.ifBlank {
                                        UrlSecurityPolicy.extractDisplayHost(activeTab.url)
                                    },
                                    url = activeTab.url,
                                    initialCategory = existing?.folder ?: BookmarkRepository.DEFAULT_FOLDER,
                                    isExisting = isCurrentBookmarked
                                )
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = if (isCurrentBookmarked) {
                                    Icons.Default.Bookmark
                                } else {
                                    Icons.Default.BookmarkBorder
                                },
                                contentDescription = tr("Link speichern", "Save link"),
                                tint = if (isCurrentBookmarked) CyberCyan else TextSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        // Always-reachable Instant Quick-Switch / Panic Escape button
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(PanicCrimson)
                                .clickable { onQuickSwitchTriggered() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.FlashOn,
                                contentDescription = tr("Sofort-Wechsel (App verstecken)", "Instant Quick-Switch (Hide App)"),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Loading Progress Bar
                    if (activeTab.isLoading && activeTab.progress in 1..99) {
                        LinearProgressIndicator(
                            progress = { activeTab.progress / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp),
                            color = CyberCyan,
                            trackColor = ObsidianBackground
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(ObsidianBorder)
                        )
                    }
                }
            }

            // Security Alert Banner (blocked downloads, blocked spam redirects, unsafe certs)
            AnimatedVisibility(visible = securityBanner != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF2B1318))
                        .border(0.5.dp, PanicCrimson.copy(alpha = 0.5f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = AmberWarning,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = securityBanner.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (blockedRedirectUrl != null) {
                        Text(
                            text = tr("Öffnen", "Open"),
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberCyan,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable {
                                    val urlToOpen = blockedRedirectUrl
                                    securityBanner = null
                                    blockedRedirectUrl = null
                                    if (!urlToOpen.isNullOrBlank()) {
                                        activeWebView.loadUrl(urlToOpen, HardenedWebViewFactory.PRIVACY_HEADERS)
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = tr("Schließen", "Close"),
                        tint = TextSecondary,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable {
                                securityBanner = null
                                blockedRedirectUrl = null
                            }
                    )
                }
            }

            // Active Tab Isolated Hardened WebView Viewport (instant switch via key(activeTabId))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                key(activeTab.id) {
                    AndroidView(
                        factory = {
                            val wv = getOrCreateWebView(activeTab)
                            (wv.parent as? ViewGroup)?.removeView(wv)
                            wv
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Compact Browser Controls Bar (with Multi-Tab Switcher [N] + Media Vault Capture + Wipe)
            Surface(
                color = ObsidianSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.5.dp, ObsidianBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { if (activeWebView.canGoBack()) activeWebView.goBack() },
                        enabled = activeTab.canGoBack
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = tr("Zurück", "Back"),
                            tint = if (activeTab.canGoBack) TextPrimary else TextMuted
                        )
                    }

                    IconButton(
                        onClick = { if (activeWebView.canGoForward()) activeWebView.goForward() },
                        enabled = activeTab.canGoForward
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = tr("Vorwärts", "Forward"),
                            tint = if (activeTab.canGoForward) TextPrimary else TextMuted
                        )
                    }

                    IconButton(
                        onClick = {
                            if (activeTab.isLoading) activeWebView.stopLoading() else activeWebView.reload()
                        }
                    ) {
                        Icon(
                            imageVector = if (activeTab.isLoading) Icons.Default.Close else Icons.Default.Refresh,
                            contentDescription = if (activeTab.isLoading) tr("Stoppen", "Stop") else tr("Neu laden", "Reload"),
                            tint = TextPrimary
                        )
                    }

                    IconButton(
                        onClick = {
                            val home = settings.searchEngine.homeUrl
                            activeWebView.loadUrl(home, HardenedWebViewFactory.PRIVACY_HEADERS)
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Home,
                            contentDescription = tr("Startseite", "Home"),
                            tint = TextPrimary
                        )
                    }

                    // Multi-Tab Switcher Badge [N]
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(CyberCyan.copy(alpha = 0.12f))
                            .border(1.5.dp, CyberCyan, RoundedCornerShape(8.dp))
                            .clickable { showTabSwitcherSheet = true }
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${tabs.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberCyan,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    // Capture online Videos & Images directly into encrypted Vault
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (totalDetectedMedia > 0) {
                                    CyberCyan.copy(alpha = 0.18f)
                                } else {
                                    Color.Transparent
                                }
                            )
                            .clickable {
                                scanActiveTabForMedia()
                                showVideoCaptureSheet = true
                            }
                            .padding(horizontal = 7.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DownloadForOffline,
                                contentDescription = tr("Videos & Bilder in Vault speichern", "Save videos & images to Vault"),
                                tint = if (totalDetectedMedia > 0) CyberCyan else TextSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                            if (activeTab.detectedVideos.isNotEmpty()) {
                                Text(
                                    text = "${activeTab.detectedVideos.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CyberCyan,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }

                    // Instant Wipe All Tabs & Browsing Traces
                    IconButton(onClick = { wipeAndResetAllTabs() }) {
                        Icon(
                            imageVector = Icons.Default.CleaningServices,
                            contentDescription = tr("Alle Spuren & Tabs sofort löschen", "Wipe all traces & tabs now"),
                            tint = CyberCyan
                        )
                    }
                }
            }
        }

        // Fullscreen HTML5 Video Overlay
        fullscreenVideoView?.let { customView ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                AndroidView(
                    factory = { customView },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    if (showShieldSheet) {
        SecurityShieldSheet(
            currentHost = UrlSecurityPolicy.extractDisplayHost(activeTab.url),
            blockedCount = activeTab.blockedCount,
            blocklistDomainCount = adBlocker.getBlockedDomainCount(),
            settings = settings,
            onToggleAdBlock = { enabled ->
                securityPreferences.update { it.copy(adBlockEnabled = enabled) }
                activeWebView.reload()
            },
            onToggleJavaScript = { enabled ->
                securityPreferences.update { it.copy(javaScriptEnabled = enabled) }
                activeWebView.reload()
            },
            onToggleBlockAllCookies = { enabled ->
                securityPreferences.update { it.copy(blockAllCookies = enabled) }
                activeWebView.reload()
            },
            onWipeNow = { wipeAndResetAllTabs() },
            onDismiss = { showShieldSheet = false }
        )
    }

    if (showVideoCaptureSheet) {
        VaultVideoCaptureSheet(
            detectedVideos = activeTab.detectedVideos,
            detectedImages = activeTab.detectedImages,
            pageTitle = activeTab.title,
            currentPageUrl = activeTab.url,
            pageFallbackFrameDataUrl = activeTab.activeVideoFrameDataUrl,
            pageFallbackPosterUrl = activeTab.pagePosterUrl,
            vaultRepository = vaultRepository,
            isDecoyMode = isDecoyMode,
            onRescanPage = { scanActiveTabForMedia() },
            onOpenVault = onOpenVault,
            onDismiss = { showVideoCaptureSheet = false }
        )
    }

    if (showTabSwitcherSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTabSwitcherSheet = false },
            containerColor = ObsidianSurface,
            contentColor = TextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = tr(
                                "Anonyme Tabs (${tabs.size} / ${BrowserTabStore.MAX_PERSISTED_TABS})",
                                "Private Tabs (${tabs.size} / ${BrowserTabStore.MAX_PERSISTED_TABS})"
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = tr(
                                "Inaktive Tabs schlafen komplett (0 % Last) & laden erst beim Aufruf",
                                "Inactive tabs sleep completely (0% load) & only load when opened"
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = ShieldEmerald
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            openNewTab()
                            showTabSwitcherSheet = false
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberCyan,
                            contentColor = Color(0xFF041418)
                        )
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("Neuer Tab", "New Tab"), fontWeight = FontWeight.Bold)
                    }

                    if (tabs.size > 1) {
                        OutlinedButton(
                            onClick = {
                                wipeAndResetAllTabs()
                                showTabSwitcherSheet = false
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                Icons.Default.DeleteSweep,
                                contentDescription = null,
                                tint = PanicCrimson,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("Alle schließen", "Close All"), color = PanicCrimson)
                        }
                    }
                }

                var tabSearchQuery by remember { mutableStateOf("") }
                val listState = rememberLazyListState()
                val activeIndex = remember(tabs, activeTabId) {
                    tabs.indexOfFirst { it.id == activeTabId }.coerceAtLeast(0)
                }

                LaunchedEffect(showTabSwitcherSheet) {
                    if (showTabSwitcherSheet && activeIndex > 0) {
                        listState.scrollToItem(activeIndex)
                    }
                }

                if (tabs.size >= 8) {
                    OutlinedTextField(
                        value = tabSearchQuery,
                        onValueChange = { tabSearchQuery = it },
                        singleLine = true,
                        placeholder = {
                            Text(
                                tr("In ${tabs.size} Tabs suchen...", "Search ${tabs.size} tabs..."),
                                color = TextMuted
                            )
                        },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextSecondary) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyberCyan,
                            unfocusedBorderColor = ObsidianBorder,
                            focusedContainerColor = ObsidianCard,
                            unfocusedContainerColor = ObsidianCard,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                }

                val filteredIndexedTabs = remember(tabs, tabSearchQuery) {
                    val q = tabSearchQuery.trim().lowercase()
                    tabs.mapIndexed { index, tab -> (index + 1) to tab }.filter { (_, tab) ->
                        q.isEmpty() ||
                            tab.title.lowercase().contains(q) ||
                            tab.url.lowercase().contains(q)
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        items = filteredIndexedTabs,
                        key = { _, pair -> pair.second.id }
                    ) { _, (tabNumber, tab) ->
                        val isSelected = tab.id == activeTabId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSelected) CyberCyan.copy(alpha = 0.14f) else ObsidianCard
                                )
                                .border(
                                    if (isSelected) 1.5.dp else 1.dp,
                                    if (isSelected) CyberCyan else ObsidianBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    activeTabId = tab.id
                                    showTabSwitcherSheet = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSelected) CyberCyan else ObsidianSurface)
                                    .padding(horizontal = 7.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "#$tabNumber",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) Color(0xFF041418) else TextSecondary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tab.title.ifBlank { UrlSecurityPolicy.extractDisplayHost(tab.url) },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isSelected) {
                                        tr(
                                            "Aktiv · ${UrlSecurityPolicy.extractDisplayHost(tab.url)}",
                                            "Active · ${UrlSecurityPolicy.extractDisplayHost(tab.url)}"
                                        )
                                    } else {
                                        tr(
                                            "Ruhezustand · ${UrlSecurityPolicy.extractDisplayHost(tab.url)}",
                                            "Sleeping · ${UrlSecurityPolicy.extractDisplayHost(tab.url)}"
                                        )
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) CyberCyan else TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { closeTab(tab.id) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = tr("Tab schließen", "Close tab"),
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    longPressTarget?.let { target ->
        LongPressActionSheet(
            target = target,
            currentPageUrl = activeTab.url,
            isDecoyMode = isDecoyMode,
            onOpenInNewTab = { url, title ->
                longPressTarget = null
                openNewTab(initialUrl = url, switchImmediately = true, initialTitle = title)
            },
            onOpenInBackgroundTab = { url, title ->
                longPressTarget = null
                openNewTab(initialUrl = url, switchImmediately = false, initialTitle = title)
            },
            onCopyLink = { url ->
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("Sunglasses Link", url))
                longPressTarget = null
                onShowMessage(trNonCompose("Link in Zwischenablage kopiert.", "Link copied to clipboard."))
            },
            onSaveBookmark = { url, title ->
                val cleanUrl = if (url.startsWith("http://", true)) {
                    "https://" + url.substring(7)
                } else {
                    url
                }
                val existing = if (isDecoyMode) null else bookmarkRepository.findByUrl(cleanUrl)
                longPressTarget = null
                pendingBookmarkPopup = PendingBookmarkPopup(
                    title = existing?.title ?: title?.ifBlank { null }
                        ?: UrlSecurityPolicy.extractDisplayHost(cleanUrl),
                    url = cleanUrl,
                    initialCategory = existing?.folder ?: BookmarkRepository.DEFAULT_FOLDER,
                    isExisting = if (isDecoyMode) cleanUrl in decoyBookmarkedUrls else existing != null
                )
            },
            onSaveImageToVault = { imageUrl, title ->
                longPressTarget = null
                if (isDecoyMode) {
                    onShowMessage(
                        trNonCompose(
                            "Vault-Speicher steht in dieser Sitzung nicht zur Verfügung.",
                            "Vault storage is not available in this session."
                        )
                    )
                } else {
                    val httpsUrl = if (imageUrl.startsWith("http://", true)) {
                        "https://" + imageUrl.substring(7)
                    } else {
                        imageUrl
                    }
                    val detected = VaultVideoDetector.inspectImageUrl(httpsUrl, altText = title.orEmpty())
                    if (detected == null) {
                        onShowMessage(
                            trNonCompose(
                                "Bild-URL kann nicht direkt gespeichert werden.",
                                "Image URL cannot be saved directly."
                            )
                        )
                    } else {
                        onShowMessage(
                            trNonCompose(
                                "Speichere Bild EXIF-frei in den Vault...",
                                "Saving EXIF-free image to Vault..."
                            )
                        )
                        scope.launch {
                            val downloader = VaultMediaDownloader(vaultRepository)
                            val name = VaultVideoDetector.buildSafeImageFileName(
                                pageTitle = title?.ifBlank { activeTab.title } ?: activeTab.title
                            )
                            val result = withContext(Dispatchers.IO) {
                                downloader.downloadImageToVault(
                                    image = detected,
                                    displayName = name,
                                    refererUrl = activeTab.url,
                                    onProgress = {}
                                )
                            }
                            result.onSuccess { item ->
                                onShowMessage(
                                    trNonCompose(
                                        "Im Vault gespeichert (EXIF-frei): ${item.displayName}",
                                        "Saved to Vault (EXIF-free): ${item.displayName}"
                                    )
                                )
                            }.onFailure { err ->
                                onShowMessage(
                                    err.message ?: trNonCompose(
                                        "Bild konnte nicht gespeichert werden.",
                                        "Failed to save image."
                                    )
                                )
                            }
                        }
                    }
                }
            },
            onCaptureVideoInVault = { videoUrl ->
                longPressTarget = null
                val httpsUrl = if (videoUrl.startsWith("http://", true)) {
                    "https://" + videoUrl.substring(7)
                } else {
                    videoUrl
                }
                VaultVideoDetector.inspectUrl(httpsUrl)?.let { video ->
                    updateTab(activeTab.id) { tab ->
                        val enriched = video.copy(
                            posterUrl = target.previewImageUrl?.takeIf { it.startsWith("https://", true) },
                            titleHint = target.title
                        )
                        val deduped = tab.detectedVideos.filterNot { it.url == enriched.url }
                        tab.copy(detectedVideos = (listOf(enriched) + deduped).take(12))
                    }
                }
                scanActiveTabForMedia()
                showVideoCaptureSheet = true
            },
            onDismiss = { longPressTarget = null }
        )
    }

    pendingBookmarkPopup?.let { draft ->
        BookmarkEditorDialog(
            dialogTitle = if (draft.isExisting) {
                tr("Gespeicherten Link anpassen", "Edit Saved Link")
            } else {
                tr("Link in Kategorie speichern", "Save Link to Category")
            },
            initialTitle = draft.title,
            initialUrl = draft.url,
            initialCategory = draft.initialCategory,
            categories = if (isDecoyMode) decoyCategories else realBookmarkCategories,
            urlEditable = false,
            showRemoveButton = draft.isExisting,
            onRemove = {
                if (isDecoyMode) {
                    decoyBookmarkedUrls = decoyBookmarkedUrls - draft.url
                    onShowMessage(trNonCompose("Link entfernt.", "Link removed."))
                } else {
                    bookmarkRepository.removeByUrl(draft.url)
                    onShowMessage(
                        trNonCompose(
                            "Link aus gespeicherten Links entfernt.",
                            "Link removed from saved links."
                        )
                    )
                }
                pendingBookmarkPopup = null
            },
            onDismiss = { pendingBookmarkPopup = null },
            onSave = { finalTitle, finalUrl, category ->
                val catLabel = AppI18n.displayFolder(category)
                if (isDecoyMode) {
                    decoyBookmarkedUrls = decoyBookmarkedUrls + finalUrl
                    if (category !in decoyCategories) {
                        decoyCategories = decoyCategories + category
                    }
                    onShowMessage(
                        trNonCompose("Link in '$catLabel' gespeichert.", "Link saved to '$catLabel'.")
                    )
                } else {
                    bookmarkRepository.addOrUpdate(
                        title = finalTitle.ifBlank { UrlSecurityPolicy.extractDisplayHost(finalUrl) },
                        url = finalUrl,
                        folder = category
                    )
                    onShowMessage(
                        trNonCompose(
                            "Link verschlüsselt in '$catLabel' gespeichert.",
                            "Link encrypted & saved to '$catLabel'."
                        )
                    )
                }
                pendingBookmarkPopup = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LongPressActionSheet(
    target: LongPressWebTarget,
    currentPageUrl: String,
    isDecoyMode: Boolean,
    onOpenInNewTab: (url: String, title: String?) -> Unit,
    onOpenInBackgroundTab: (url: String, title: String?) -> Unit,
    onCopyLink: (String) -> Unit,
    onSaveBookmark: (url: String, title: String?) -> Unit,
    onSaveImageToVault: (imageUrl: String, title: String?) -> Unit,
    onCaptureVideoInVault: (videoUrl: String) -> Unit,
    onDismiss: () -> Unit
) {
    var previewBitmap by remember(target.previewImageUrl) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(target.previewImageUrl) {
        val url = target.previewImageUrl
        if (!url.isNullOrBlank()) {
            val httpsUrl = if (url.startsWith("http://", true)) "https://" + url.substring(7) else url
            previewBitmap = withContext(Dispatchers.IO) {
                VaultMediaPreviewLoader.fetchImageThumbnail(httpsUrl, currentPageUrl, maxDimensionPx = 280)
            }
        }
    }

    DisposableEffect(target.previewImageUrl) {
        onDispose { previewBitmap = null }
    }

    val linkUrl = target.linkUrl
    val previewImageUrl = target.previewImageUrl
    val videoUrl = target.videoUrl?.takeIf { VaultVideoDetector.inspectUrl(it) != null }
    val primaryDisplayUrl = linkUrl ?: videoUrl ?: previewImageUrl.orEmpty()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Preview Thumbnail + Title + Target Domain Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ObsidianCard)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (previewBitmap != null) {
                    Image(
                        bitmap = previewBitmap!!.asImageBitmap(),
                        contentDescription = tr("Vorschau", "Preview"),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 76.dp, height = 54.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(CyberCyan.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Language,
                            contentDescription = null,
                            tint = CyberCyan,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = target.title?.ifBlank { null }
                            ?: UrlSecurityPolicy.extractDisplayHost(primaryDisplayUrl),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = primaryDisplayUrl,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (linkUrl != null) {
                // Primary Action: Open in new tab immediately
                Button(
                    onClick = { onOpenInNewTab(linkUrl, target.title) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberCyan,
                        contentColor = Color(0xFF041418)
                    )
                ) {
                    Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(tr("In neuem Tab öffnen", "Open in New Tab"), fontWeight = FontWeight.Bold)
                }

                // Secondary Action: Open in background tab (stay on current list!)
                OutlinedButton(
                    onClick = { onOpenInBackgroundTab(linkUrl, target.title) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        Icons.Default.Tab,
                        contentDescription = null,
                        tint = CyberCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(tr("Im Hintergrund-Tab öffnen", "Open in Background Tab"), color = TextPrimary, fontWeight = FontWeight.SemiBold)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onCopyLink(linkUrl) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("Link kopieren", "Copy Link"), color = TextPrimary)
                    }

                    OutlinedButton(
                        onClick = { onSaveBookmark(linkUrl, target.title) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            Icons.Default.BookmarkBorder,
                            contentDescription = null,
                            tint = CyberCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("Speichern", "Save"), color = TextPrimary)
                    }
                }
            }

            if (videoUrl != null) {
                Button(
                    onClick = { onCaptureVideoInVault(videoUrl) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ShieldEmerald,
                        contentColor = Color(0xFF041B12)
                    )
                ) {
                    Icon(Icons.Default.EnhancedEncryption, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(tr("Video direkt in Vault speichern", "Save Video Directly to Vault"), fontWeight = FontWeight.Bold)
                }
            }

            if (previewImageUrl != null) {
                OutlinedButton(
                    onClick = { onSaveImageToVault(previewImageUrl, target.title) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        Icons.Default.EnhancedEncryption,
                        contentDescription = null,
                        tint = ShieldEmerald,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        tr("Vorschaubild EXIF-frei in Vault speichern", "Save Preview Image EXIF-Free to Vault"),
                        color = ShieldEmerald,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
