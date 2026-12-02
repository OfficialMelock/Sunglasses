// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.browser

import com.officialmelock.sunglasses.i18n.trNonCompose
import java.net.URI
import java.util.Locale

/**
 * Pure JVM URL security policy enforced on every browser navigation.
 * - Blocks all non-HTTPS schemes (intent://, file://, content://, market://, javascript:, data:, etc.)
 *   to eliminate drive-by app launches, APK installs, and WebView backdoor redirections.
 * - Blocks direct downloads (executables, APKs, scripts, archives, documents) while explicitly
 *   permitting online streaming video and inline images.
 * - Automatically upgrades user-entered URLs to HTTPS.
 */
object UrlSecurityPolicy {

    sealed class NavigationDecision {
        data class Allow(val url: String) : NavigationDecision()
        data class UpgradeToHttps(val upgradedUrl: String) : NavigationDecision()
        data class Block(val reason: String, val category: BlockCategory) : NavigationDecision()
    }

    enum class BlockCategory {
        DANGEROUS_SCHEME,
        DOWNLOAD_BLOCKED,
        CLEARTEXT_HTTP,
        MALICIOUS_HOST
    }

    private val BLOCKED_DOWNLOAD_EXTENSIONS = setOf(
        ".apk", ".xapk", ".apks", ".aab", ".dex", ".jar", ".odex",
        ".exe", ".msi", ".msp", ".bat", ".cmd", ".com", ".scr", ".pif",
        ".sh", ".bash", ".zsh", ".bin", ".run", ".elf", ".so", ".dll",
        ".vbs", ".vbe", ".jse", ".wsf", ".wsh", ".ps1", ".psm1", ".hta",
        ".dmg", ".pkg", ".app", ".deb", ".rpm", ".appimage", ".snap",
        ".iso", ".img", ".vhd", ".vmdk",
        ".zip", ".rar", ".7z", ".tar", ".gz", ".tgz", ".bz2", ".xz", ".cab", ".lz",
        ".torrent", ".magnet",
        ".doc", ".docx", ".docm", ".xls", ".xlsx", ".xlsm", ".ppt", ".pptx", ".pptm", ".rtf",
        ".pdf", ".epub", ".mobi", ".csv"
    )

    private val ALLOWED_INLINE_MEDIA_EXTENSIONS = setOf(
        ".jpg", ".jpeg", ".png", ".webp", ".gif", ".svg", ".avif", ".bmp", ".ico",
        ".mp4", ".webm", ".m3u8", ".mpd", ".m4v", ".mov", ".ogg", ".ogv", ".mp3", ".m4a", ".wav"
    )

    private val DANGEROUS_SCHEMES = setOf(
        "intent", "android-app", "market", "file", "content",
        "javascript", "vbscript", "data", "blob",
        "tel", "sms", "smsto", "mms", "mailto", "geo",
        "ftp", "sftp", "ssh", "smb", "rtsp", "about"
    )

    private val DOWNLOAD_QUERY_MARKERS = listOf(
        "download=1",
        "download=true",
        "dl=1",
        "attachment=1",
        "attachment=true",
        "response-content-disposition=attachment",
        "content-disposition=attachment"
    )

    private val DOMAIN_LIKE_REGEX = Regex(
        """^(https?://)?([a-zA-Z0-9-]+\.)+[a-zA-Z]{2,}(:\d+)?(/.*)?$"""
    )

    fun evaluateNavigation(
        rawUrl: String,
        adBlocker: AdBlockerEngine? = null
    ): NavigationDecision {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return NavigationDecision.Block(
                trNonCompose("Leere Adresse blockiert.", "Empty address blocked."),
                BlockCategory.DANGEROUS_SCHEME
            )
        }

        val scheme = trimmed.substringBefore(':', missingDelimiterValue = "").lowercase(Locale.ROOT)
        if (scheme.isEmpty() || scheme in DANGEROUS_SCHEMES) {
            return NavigationDecision.Block(
                reason = trNonCompose(
                    "Unsicheres Protokoll ($scheme://) aus Sicherheitsgründen blockiert.",
                    "Unsafe protocol ($scheme://) blocked for security reasons."
                ),
                category = BlockCategory.DANGEROUS_SCHEME
            )
        }

        if (scheme == "http") {
            val upgraded = "https://" + trimmed.removePrefix("http://").removePrefix("HTTP://")
            return NavigationDecision.UpgradeToHttps(upgraded)
        }

        if (scheme != "https") {
            return NavigationDecision.Block(
                reason = trNonCompose(
                    "Unbekanntes Protokoll ($scheme://) blockiert – nur HTTPS erlaubt.",
                    "Unknown protocol ($scheme://) blocked – only HTTPS is allowed."
                ),
                category = BlockCategory.DANGEROUS_SCHEME
            )
        }

        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return NavigationDecision.Block(
                reason = trNonCompose(
                    "Ungültige oder manipulierte URL blockiert.",
                    "Invalid or tampered URL blocked."
                ),
                category = BlockCategory.DANGEROUS_SCHEME
            )
        }

        val host = uri.host?.lowercase(Locale.ROOT)
            ?: return NavigationDecision.Block(
                reason = trNonCompose(
                    "Ungültiger Hostname blockiert.",
                    "Invalid hostname blocked."
                ),
                category = BlockCategory.DANGEROUS_SCHEME
            )

        if (adBlocker != null && adBlocker.isDomainBlocked(host)) {
            return NavigationDecision.Block(
                reason = trNonCompose(
                    "Bekannte Werbe-/Tracker- oder Schad-Domain ($host) blockiert.",
                    "Known ad, tracker, or malicious domain ($host) blocked."
                ),
                category = BlockCategory.MALICIOUS_HOST
            )
        }

        if (isBlockedDownloadUrl(uri)) {
            return NavigationDecision.Block(
                reason = trNonCompose(
                    "Datei-Download blockiert. Nur Online-Ansicht (Bilder & Videos) erlaubt.",
                    "File download blocked. Only online viewing (images & videos) is permitted."
                ),
                category = BlockCategory.DOWNLOAD_BLOCKED
            )
        }

        return NavigationDecision.Allow(trimmed)
    }

    fun isBlockedDownloadUrl(uri: URI): Boolean {
        val pathLower = (uri.rawPath ?: "").lowercase(Locale.ROOT)
        val queryLower = (uri.rawQuery ?: "").lowercase(Locale.ROOT)

        // Online media viewing / streaming is always permitted
        if (ALLOWED_INLINE_MEDIA_EXTENSIONS.any { pathLower.endsWith(it) }) {
            return false
        }

        if (BLOCKED_DOWNLOAD_EXTENSIONS.any { pathLower.endsWith(it) }) {
            return true
        }

        if (DOWNLOAD_QUERY_MARKERS.any { queryLower.contains(it) }) {
            return true
        }

        return false
    }

    fun resolveOmniboxInput(input: String, searchEngine: SearchEngine): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) {
            return searchEngine.homeUrl
        }
        if (trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }
        if (trimmed.startsWith("http://", ignoreCase = true)) {
            return "https://" + trimmed.substring(7)
        }
        if (!trimmed.contains(' ') && DOMAIN_LIKE_REGEX.matches(trimmed)) {
            return "https://$trimmed"
        }
        return searchEngine.buildSearchUrl(trimmed)
    }

    fun extractDisplayHost(url: String): String {
        return try {
            URI(url).host?.removePrefix("www.") ?: url
        } catch (_: Exception) {
            url
        }
    }

    /**
     * Extracts the registrable base domain (e.g. "m.spiegel.de" -> "spiegel.de") for
     * cross-domain involuntary spam-redirect detection.
     */
    fun extractRegistrableDomain(url: String): String? {
        val host = try {
            URI(url).host?.lowercase(Locale.ROOT)?.trimEnd('.')
        } catch (_: Exception) {
            null
        } ?: return null

        val parts = host.split('.').filter { it.isNotEmpty() }
        if (parts.size <= 2) return host

        // Handle common 2-level public suffixes (co.uk, com.au, co.jp, etc.)
        val lastTwo = "${parts[parts.size - 2]}.${parts.last()}"
        val twoLevelSuffixes = setOf("co.uk", "org.uk", "com.au", "co.jp", "com.br", "co.in", "com.tr")
        return if (lastTwo in twoLevelSuffixes && parts.size >= 3) {
            "${parts[parts.size - 3]}.$lastTwo"
        } else {
            lastTwo
        }
    }

    /**
     * Detects involuntary script-driven cross-domain spam redirects (e.g. a page silently forcing
     * window.location to an unrelated spam/casino/scareware domain without the user tapping a link).
     */
    fun isInvoluntaryCrossDomainSpamRedirect(
        currentPageUrl: String?,
        targetUrl: String,
        hasUserGesture: Boolean,
        isServerRedirect: Boolean
    ): Boolean {
        if (hasUserGesture || isServerRedirect) return false
        if (currentPageUrl.isNullOrBlank()) return false

        val currentBase = extractRegistrableDomain(currentPageUrl) ?: return false
        val targetBase = extractRegistrableDomain(targetUrl) ?: return false
        if (currentBase == targetBase) return false

        // Allow known legitimate search/auth/video transitions without false positives
        val trustedAuthOrSearchBases = setOf(
            "duckduckgo.com",
            "startpage.com",
            "qwant.com",
            "google.com",
            "accounts.google.com",
            "youtube.com",
            "youtu.be",
            "wikipedia.org",
            "github.com",
            "apple.com",
            "microsoft.com"
        )
        if (currentBase in trustedAuthOrSearchBases || targetBase in trustedAuthOrSearchBases) {
            return false
        }
        return true
    }
}
