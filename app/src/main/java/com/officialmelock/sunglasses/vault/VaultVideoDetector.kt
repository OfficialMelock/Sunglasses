// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.vault

import java.net.URI
import java.util.Locale

enum class DetectedVideoKind(val label: String, val extension: String, val mimeType: String) {
    MP4("MP4", "mp4", "video/mp4"),
    WEBM("WEBM", "webm", "video/webm"),
    MOV("MOV", "mov", "video/quicktime"),
    HLS_M3U8("HLS Stream", "ts", "video/mp2t")
}

data class DetectedWebVideo(
    val url: String,
    val kind: DetectedVideoKind,
    val host: String,
    val detectedAt: Long = System.currentTimeMillis(),
    val posterUrl: String? = null,
    val inlineFrameDataUrl: String? = null,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val titleHint: String? = null
)

data class DetectedWebImage(
    val url: String,
    val host: String,
    val width: Int = 0,
    val height: Int = 0,
    val altText: String = "",
    val detectedAt: Long = System.currentTimeMillis()
)

/**
 * Pure JVM detector for streamable online video & image URLs seen by the Secure Browser
 * (direct MP4/WebM/MOV media files, HLS .m3u8 playlists, and high-res HTTPS page images).
 */
object VaultVideoDetector {

    private val DIRECT_VIDEO_EXTENSIONS = mapOf(
        ".mp4" to DetectedVideoKind.MP4,
        ".m4v" to DetectedVideoKind.MP4,
        ".webm" to DetectedVideoKind.WEBM,
        ".mov" to DetectedVideoKind.MOV,
        ".m3u8" to DetectedVideoKind.HLS_M3U8
    )

    // Ignore individual small HLS segments so the user sees clean master/media playlists instead
    private val IGNORED_SEGMENT_EXTENSIONS = setOf(".ts", ".m4s", ".m4a", ".vtt", ".srt", ".key")

    fun inspectUrl(rawUrl: String): DetectedWebVideo? {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return null

        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return null
        }

        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        val pathLower = (uri.rawPath ?: "").lowercase(Locale.ROOT)
        val queryLower = (uri.rawQuery ?: "").lowercase(Locale.ROOT)

        if (IGNORED_SEGMENT_EXTENSIONS.any { pathLower.endsWith(it) }) {
            return null
        }

        // 1. Direct file extension match in URL path
        for ((ext, kind) in DIRECT_VIDEO_EXTENSIONS) {
            if (pathLower.endsWith(ext)) {
                return DetectedWebVideo(url = trimmed, kind = kind, host = host)
            }
        }

        // 2. Query parameter MIME hints (e.g. ?mime=video/mp4 or .m3u8 in query)
        if (queryLower.contains("mime=video%2fmp4") || queryLower.contains("mime=video/mp4")) {
            return DetectedWebVideo(url = trimmed, kind = DetectedVideoKind.MP4, host = host)
        }
        if (queryLower.contains("mime=video%2fwebm") || queryLower.contains("mime=video/webm")) {
            return DetectedWebVideo(url = trimmed, kind = DetectedVideoKind.WEBM, host = host)
        }
        if (pathLower.contains(".m3u8") || queryLower.contains(".m3u8")) {
            return DetectedWebVideo(url = trimmed, kind = DetectedVideoKind.HLS_M3U8, host = host)
        }

        return null
    }

    fun buildSafeFileName(pageTitle: String, kind: DetectedVideoKind): String {
        val cleaned = pageTitle
            .replace(Regex("[^a-zA-Z0-9äöüÄÖÜß _-]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(48)
            .ifBlank { "Sunglasses_Video" }
        val suffix = ".${kind.extension}"
        return if (cleaned.lowercase(Locale.ROOT).endsWith(suffix)) cleaned else "$cleaned$suffix"
    }

    fun inspectImageUrl(
        rawUrl: String,
        width: Int = 0,
        height: Int = 0,
        altText: String = ""
    ): DetectedWebImage? {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return null
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return null
        }
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        val pathLower = (uri.rawPath ?: "").lowercase(Locale.ROOT)

        // Skip vector icons, favicons, tracking pixels, and executable/document files
        if (pathLower.endsWith(".svg") ||
            pathLower.endsWith(".ico") ||
            pathLower.endsWith(".js") ||
            pathLower.endsWith(".css") ||
            pathLower.contains("favicon") ||
            pathLower.contains("/pixel") ||
            pathLower.contains("/spacer")
        ) {
            return null
        }

        return DetectedWebImage(
            url = trimmed,
            host = host,
            width = width.coerceAtLeast(0),
            height = height.coerceAtLeast(0),
            altText = altText.trim().take(60)
        )
    }

    fun buildSafeImageFileName(pageTitle: String, indexHint: Int = 0): String {
        val cleaned = pageTitle
            .replace(Regex("[^a-zA-Z0-9äöüÄÖÜß _-]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(44)
            .ifBlank { "Sunglasses_Bild" }
        val base = cleaned.removeSuffix(".jpg").removeSuffix(".jpeg").removeSuffix(".png").removeSuffix(".webp")
        val suffix = if (indexHint > 0) "_$indexHint.jpg" else ".jpg"
        return "$base$suffix"
    }

    /**
     * Parses an HLS .m3u8 playlist and resolves relative/absolute entry URIs against [playlistUrl].
     * Returns either variant playlist URLs (if master playlist) or media segment URLs.
     */
    data class ParsedHlsPlaylist(
        val isMasterPlaylist: Boolean,
        val hasEncryptionKey: Boolean,
        val bestVariantUrl: String?,
        val segmentUrls: List<String>
    )

    fun parseHlsPlaylist(playlistUrl: String, content: String): ParsedHlsPlaylist {
        val baseUri = URI(playlistUrl)
        val lines = content.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val hasKey = lines.any { it.startsWith("#EXT-X-KEY", ignoreCase = true) && !it.contains("METHOD=NONE", ignoreCase = true) }
        val isMaster = lines.any { it.startsWith("#EXT-X-STREAM-INF", ignoreCase = true) }

        if (isMaster) {
            var bestBandwidth = -1L
            var bestUrl: String? = null
            var i = 0
            while (i < lines.size) {
                val line = lines[i]
                if (line.startsWith("#EXT-X-STREAM-INF", ignoreCase = true)) {
                    val bw = Regex("BANDWIDTH=(\\d+)").find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                    val nextUrlLine = lines.drop(i + 1).firstOrNull { !it.startsWith("#") }
                    if (nextUrlLine != null && bw >= bestBandwidth) {
                        bestBandwidth = bw
                        bestUrl = resolveRelativeUri(baseUri, nextUrlLine)
                    }
                }
                i++
            }
            return ParsedHlsPlaylist(
                isMasterPlaylist = true,
                hasEncryptionKey = hasKey,
                bestVariantUrl = bestUrl,
                segmentUrls = emptyList()
            )
        }

        val segments = lines
            .filter { !it.startsWith("#") }
            .mapNotNull { resolveRelativeUri(baseUri, it) }

        return ParsedHlsPlaylist(
            isMasterPlaylist = false,
            hasEncryptionKey = hasKey,
            bestVariantUrl = null,
            segmentUrls = segments
        )
    }

    private fun resolveRelativeUri(baseUri: URI, candidate: String): String? {
        return try {
            val resolved = baseUri.resolve(candidate).toString()
            if (resolved.startsWith("https://", ignoreCase = true)) resolved else null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Safe JavaScript snippet executed via WebView.evaluateJavascript when opening the
     * Vault capture sheet. Discovers visible <video>/<source> URLs along with poster images,
     * live canvas preview frames (when CORS permits), duration, resolution, and page-level
     * og:image / active player metadata for HLS/MSE streams.
     */
    const val DOM_VIDEO_SCAN_JS = """
        (function() {
            var res = {
                pagePoster: '',
                activeFrame: '',
                activePoster: '',
                activeDurationMs: 0,
                activeW: 0,
                activeH: 0,
                videos: []
            };
            try {
                var og = document.querySelector('meta[property="og:image"], meta[name="twitter:image"], meta[property="og:image:secure_url"]');
                if (og && og.content && og.content.indexOf('https://') === 0) {
                    res.pagePoster = og.content;
                }
            } catch(e) {}

            var seen = {};
            var captureFrame = function(v) {
                try {
                    if (v.readyState >= 2 && v.videoWidth > 0 && v.videoHeight > 0) {
                        var c = document.createElement('canvas');
                        var scale = Math.min(1, 320 / v.videoWidth);
                        c.width = Math.max(1, Math.round(v.videoWidth * scale));
                        c.height = Math.max(1, Math.round(v.videoHeight * scale));
                        var ctx = c.getContext('2d');
                        if (ctx) {
                            ctx.drawImage(v, 0, 0, c.width, c.height);
                            var dataUrl = c.toDataURL('image/jpeg', 0.65);
                            if (dataUrl && dataUrl.length < 180000) return dataUrl;
                        }
                    }
                } catch(e) {}
                return '';
            };

            var findPoster = function(v) {
                var p = v.poster || v.getAttribute('data-poster') || '';
                if (p && p.indexOf('https://') === 0) return p;
                try {
                    if (v.parentElement) {
                        var img = v.parentElement.querySelector('img');
                        if (img) {
                            var s = img.currentSrc || img.src || '';
                            if (s.indexOf('https://') === 0) return s;
                        }
                    }
                } catch(e) {}
                return '';
            };

            document.querySelectorAll('video').forEach(function(v) {
                var poster = findPoster(v);
                var frame = captureFrame(v);
                var dur = (isFinite(v.duration) && v.duration > 0) ? Math.round(v.duration * 1000) : 0;
                var w = v.videoWidth || 0;
                var h = v.videoHeight || 0;
                var title = (v.getAttribute('title') || v.getAttribute('aria-label') || '').trim().slice(0, 60);

                if (frame && !res.activeFrame) res.activeFrame = frame;
                if (poster && !res.activePoster) res.activePoster = poster;
                if (dur > 0 && res.activeDurationMs === 0) res.activeDurationMs = dur;
                if (w > 0 && res.activeW === 0) { res.activeW = w; res.activeH = h; }

                var addUrl = function(u) {
                    if (!u || typeof u !== 'string' || u.indexOf('https://') !== 0 || seen[u]) return;
                    seen[u] = true;
                    res.videos.push({
                        url: u,
                        poster: poster,
                        frame: frame,
                        durationMs: dur,
                        w: w,
                        h: h,
                        title: title
                    });
                };
                addUrl(v.currentSrc);
                addUrl(v.src);
                v.querySelectorAll('source').forEach(function(s) { addUrl(s.src); });
            });
            return JSON.stringify(res);
        })();
    """

    /**
     * Safe JavaScript snippet executed via WebView.evaluateJavascript to collect visible
     * high-resolution page images (>= 120x120 px, HTTPS only) with dimensions & alt text.
     */
    const val DOM_IMAGE_SCAN_JS = """
        (function() {
            var seen = {};
            var items = [];
            document.querySelectorAll('img').forEach(function(img) {
                try {
                    var u = img.currentSrc || img.src || '';
                    if (!u || u.indexOf('https://') !== 0 || seen[u]) return;
                    var w = img.naturalWidth || img.width || 0;
                    var h = img.naturalHeight || img.height || 0;
                    if (w < 120 || h < 120) return;
                    seen[u] = true;
                    var alt = (img.alt || img.title || '').trim().slice(0, 60);
                    items.push({url: u, w: w, h: h, alt: alt});
                } catch(e) {}
            });
            items.sort(function(a, b) { return (b.w * b.h) - (a.w * a.h); });
            return JSON.stringify(items.slice(0, 24));
        })();
    """
}
