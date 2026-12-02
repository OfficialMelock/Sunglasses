// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.vault

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.Base64
import android.webkit.CookieManager
import com.officialmelock.sunglasses.browser.HardenedWebViewFactory
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class WebVideoPreview(
    val bitmap: Bitmap? = null,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0
)

/**
 * Pure RAM-only thumbnail & video-frame preview loader for the Secure Browser's Vault Capture Sheet.
 * Never writes unencrypted preview caches to disk or external storage.
 */
object VaultMediaPreviewLoader {

    private const val MAX_PREVIEW_BYTES = 10 * 1024 * 1024 // 10 MB RAM cap

    fun decodeDataUrlBitmap(dataUrl: String?): Bitmap? {
        if (dataUrl.isNullOrBlank()) return null
        val commaIdx = dataUrl.indexOf(',')
        if (commaIdx <= 0 || !dataUrl.substring(0, commaIdx).contains("base64", ignoreCase = true)) {
            return null
        }
        return try {
            val bytes = Base64.decode(dataUrl.substring(commaIdx + 1), Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Fetches an HTTPS image directly into RAM and downsamples it cleanly to [maxDimensionPx].
     */
    fun fetchImageThumbnail(
        imageUrl: String,
        refererUrl: String?,
        maxDimensionPx: Int = 420
    ): Bitmap? {
        if (!imageUrl.startsWith("https://", ignoreCase = true)) return null
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 6_000
                readTimeout = 8_000
                setRequestProperty("User-Agent", HardenedWebViewFactory.SANITIZED_MOBILE_UA)
                setRequestProperty("DNT", "1")
                setRequestProperty("Sec-GPC", "1")
                if (!refererUrl.isNullOrBlank() && refererUrl.startsWith("https://", ignoreCase = true)) {
                    setRequestProperty("Referer", refererUrl)
                }
                val cookie = try {
                    CookieManager.getInstance().getCookie(imageUrl)
                } catch (_: Exception) {
                    null
                }
                if (!cookie.isNullOrBlank()) {
                    setRequestProperty("Cookie", cookie)
                }
            }
            if (conn.responseCode !in 200..299) return null
            val contentType = (conn.contentType ?: "").lowercase(Locale.ROOT)
            if (contentType.contains("text/html") || contentType.contains("javascript") || contentType.contains("svg")) {
                return null
            }

            val rawBytes = conn.inputStream.use { stream ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_PREVIEW_BYTES) return null
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            }

            decodeSampledBitmap(rawBytes, maxDimensionPx)
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Builds a rich preview (thumbnail frame + duration + resolution) for a detected browser video
     * using: (1) inline DOM canvas frame, (2) video's own poster image, (3) MediaMetadataRetriever
     * remote keyframe probe, and (4) page-level fallback frame/poster (ideal for HLS.js streams).
     */
    fun fetchVideoPreview(
        video: DetectedWebVideo,
        refererUrl: String?,
        pageFallbackFrameDataUrl: String?,
        pageFallbackPosterUrl: String?
    ): WebVideoPreview {
        var durationMs = video.durationMs
        var width = video.width
        var height = video.height

        // 1. Instant live canvas frame directly captured from this specific <video> element
        decodeDataUrlBitmap(video.inlineFrameDataUrl)?.let { bmp ->
            return WebVideoPreview(bmp, durationMs, width, height)
        }

        // 2. Video element's own dedicated poster image (fast & unique per video)
        if (!video.posterUrl.isNullOrBlank()) {
            fetchImageThumbnail(video.posterUrl, refererUrl, maxDimensionPx = 480)?.let { bmp ->
                return WebVideoPreview(bmp, durationMs, width, height)
            }
        }

        // 3. Probe the video stream directly via MediaMetadataRetriever (downloads only header + 1 keyframe!)
        val probed = probeRemoteVideoKeyframe(video.url, refererUrl)
        if (probed != null) {
            if (probed.durationMs > 0L) durationMs = probed.durationMs
            if (probed.width > 0 && probed.height > 0) {
                width = probed.width
                height = probed.height
            }
            if (probed.bitmap != null) {
                return WebVideoPreview(probed.bitmap, durationMs, width, height)
            }
        }

        // 4. Fallback for HLS.js / MSE players: active player live frame or page og:image poster
        decodeDataUrlBitmap(pageFallbackFrameDataUrl)?.let { bmp ->
            return WebVideoPreview(bmp, durationMs, width, height)
        }
        if (!pageFallbackPosterUrl.isNullOrBlank()) {
            fetchImageThumbnail(pageFallbackPosterUrl, refererUrl, maxDimensionPx = 480)?.let { bmp ->
                return WebVideoPreview(bmp, durationMs, width, height)
            }
        }

        return WebVideoPreview(null, durationMs, width, height)
    }

    private fun probeRemoteVideoKeyframe(videoUrl: String, refererUrl: String?): WebVideoPreview? {
        if (!videoUrl.startsWith("https://", ignoreCase = true)) return null
        val retriever = MediaMetadataRetriever()
        return try {
            val headers = mutableMapOf(
                "User-Agent" to HardenedWebViewFactory.SANITIZED_MOBILE_UA,
                "DNT" to "1",
                "Sec-GPC" to "1"
            )
            if (!refererUrl.isNullOrBlank() && refererUrl.startsWith("https://", ignoreCase = true)) {
                headers["Referer"] = refererUrl
            }
            val cookie = try {
                CookieManager.getInstance().getCookie(videoUrl)
            } catch (_: Exception) {
                null
            }
            if (!cookie.isNullOrBlank()) {
                headers["Cookie"] = cookie
            }

            retriever.setDataSource(videoUrl, headers)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0

            val seekUs = if (dur > 3_000L) 1_500_000L else 0L
            val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    seekUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    480,
                    270
                ) ?: retriever.getScaledFrameAtTime(
                    0L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    480,
                    270
                )
            } else {
                @Suppress("DEPRECATION")
                retriever.getFrameAtTime(seekUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }

            WebVideoPreview(bitmap = frame, durationMs = dur, width = w, height = h)
        } catch (_: Throwable) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
                // Ignore release errors
            }
        }
    }

    private fun decodeSampledBitmap(bytes: ByteArray, maxDimensionPx: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        var sampleSize = 1
        while ((rawW / sampleSize) > maxDimensionPx * 2 || (rawH / sampleSize) > maxDimensionPx * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }
}
