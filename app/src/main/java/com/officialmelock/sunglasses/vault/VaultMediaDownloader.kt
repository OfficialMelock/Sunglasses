// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.vault

import android.webkit.CookieManager
import com.officialmelock.sunglasses.browser.HardenedWebViewFactory
import com.officialmelock.sunglasses.i18n.trNonCompose
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.SequenceInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections
import java.util.Enumeration
import java.util.Locale

data class VaultDownloadProgress(
    val downloadedBytes: Long,
    val totalBytes: Long?, // null if chunked / HLS
    val statusText: String
)

/**
 * Downloads a verified online video stream directly into the AES-256-GCM encrypted Vault
 * without ever writing unencrypted media files to Downloads or shared storage.
 * Supports direct HTTPS videos (MP4/WebM/MOV) as well as unencrypted HLS (.m3u8) streams.
 */
class VaultMediaDownloader(private val vaultRepository: VaultRepository) {

    companion object {
        private const val MAX_VIDEO_SIZE_BYTES = 512L * 1024L * 1024L // 512 MB safety cap
        private const val MAX_IMAGE_SIZE_BYTES = 30L * 1024L * 1024L // 30 MB safety cap
        private const val MAX_HLS_SEGMENTS = 1200
        private val BLOCKED_CONTENT_TYPES = listOf(
            "text/html",
            "application/vnd.android.package-archive",
            "application/x-msdownload",
            "application/x-sh",
            "application/javascript",
            "text/javascript"
        )
    }

    fun downloadImageToVault(
        image: DetectedWebImage,
        displayName: String,
        refererUrl: String?,
        onProgress: (VaultDownloadProgress) -> Unit
    ): Result<VaultItem> {
        if (!image.url.startsWith("https://", ignoreCase = true)) {
            return Result.failure(
                IllegalArgumentException(
                    trNonCompose("Nur verschlüsselte HTTPS-Bilder sind erlaubt.", "Only encrypted HTTPS images are allowed.")
                )
            )
        }

        return try {
            onProgress(VaultDownloadProgress(0L, null, trNonCompose("Lade Bild sicher über HTTPS...", "Downloading image securely over HTTPS...")))
            val conn = openSecureConnection(image.url, refererUrl)
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    return Result.failure(
                        IllegalStateException(
                            trNonCompose("Bild konnte nicht geladen werden (HTTP $code).", "Failed to download image (HTTP $code).")
                        )
                    )
                }

                val contentType = (conn.contentType ?: "").lowercase(Locale.ROOT)
                if (BLOCKED_CONTENT_TYPES.any { contentType.contains(it) }) {
                    return Result.failure(
                        SecurityException(
                            trNonCompose(
                                "Blockiert: Server liefert keine Bilddatei ($contentType).",
                                "Blocked: server did not return an image file ($contentType)."
                            )
                        )
                    )
                }

                val contentLength = conn.contentLengthLong.takeIf { it > 0L }
                if (contentLength != null && contentLength > MAX_IMAGE_SIZE_BYTES) {
                    return Result.failure(
                        IllegalStateException(
                            trNonCompose(
                                "Bild überschreitet das Sicherheitslimit von 30 MB.",
                                "Image exceeds the 30 MB safety limit."
                            )
                        )
                    )
                }

                val rawBytes = conn.inputStream.use { rawStream ->
                    val limited = SizeLimitedInputStream(rawStream, MAX_IMAGE_SIZE_BYTES)
                    val baos = ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = limited.read(buf)
                        if (read <= 0) break
                        baos.write(buf, 0, read)
                        total += read
                        onProgress(
                            VaultDownloadProgress(
                                downloadedBytes = total,
                                totalBytes = contentLength,
                                statusText = trNonCompose("Lade Bild in den Arbeitsspeicher...", "Loading image into RAM...")
                            )
                        )
                    }
                    baos.toByteArray()
                }

                onProgress(
                    VaultDownloadProgress(
                        downloadedBytes = rawBytes.size.toLong(),
                        totalBytes = rawBytes.size.toLong(),
                        statusText = trNonCompose("Entferne EXIF-/GPS-Daten & neutralisiere Payloads...", "Stripping EXIF/GPS metadata & sanitizing payloads...")
                    )
                )

                // Re-encode pixels in RAM: validates real image, removes 100% EXIF/GPS & strips any appended polyglot payload
                val sanitizedBytes = ExifMetadataCleaner.stripAllMetadata(rawBytes)
                    ?: return Result.failure(
                        SecurityException(
                            trNonCompose(
                                "Blockiert: Datei ist kein gültiges Bildformat.",
                                "Blocked: file is not a valid image format."
                            )
                        )
                    )

                vaultRepository.saveEncryptedStream(
                    inputStream = ByteArrayInputStream(sanitizedBytes),
                    displayName = displayName,
                    mediaType = VaultMediaType.IMAGE,
                    mimeType = "image/jpeg",
                    sourceLabel = "Browser (${image.host})",
                    onStatusMessage = { status ->
                        onProgress(
                            VaultDownloadProgress(
                                downloadedBytes = sanitizedBytes.size.toLong(),
                                totalBytes = sanitizedBytes.size.toLong(),
                                statusText = status
                            )
                        )
                    }
                )
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun downloadVideoToVault(
        video: DetectedWebVideo,
        displayName: String,
        refererUrl: String?,
        onProgress: (VaultDownloadProgress) -> Unit
    ): Result<VaultItem> {
        if (!video.url.startsWith("https://", ignoreCase = true)) {
            return Result.failure(
                IllegalArgumentException(
                    trNonCompose("Nur verschlüsselte HTTPS-Videostreams sind erlaubt.", "Only encrypted HTTPS video streams are allowed.")
                )
            )
        }

        return try {
            if (video.kind == DetectedVideoKind.HLS_M3U8) {
                downloadHlsStreamToVault(video, displayName, refererUrl, onProgress)
            } else {
                downloadDirectVideoToVault(video, displayName, refererUrl, onProgress)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun downloadDirectVideoToVault(
        video: DetectedWebVideo,
        displayName: String,
        refererUrl: String?,
        onProgress: (VaultDownloadProgress) -> Unit
    ): Result<VaultItem> {
        onProgress(VaultDownloadProgress(0L, null, trNonCompose("Verbinde sicher über HTTPS...", "Connecting securely over HTTPS...")))
        val conn = openSecureConnection(video.url, refererUrl)
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                return Result.failure(
                    IllegalStateException(
                        trNonCompose("Videostream konnte nicht geladen werden (HTTP $code).", "Failed to load video stream (HTTP $code).")
                    )
                )
            }

            val contentType = (conn.contentType ?: "").lowercase(Locale.ROOT)
            if (BLOCKED_CONTENT_TYPES.any { contentType.contains(it) }) {
                return Result.failure(
                    SecurityException(
                        trNonCompose(
                            "Blockiert: Server liefert keine Videodatei ($contentType).",
                            "Blocked: server did not return a video file ($contentType)."
                        )
                    )
                )
            }

            val contentLength = conn.contentLengthLong.takeIf { it > 0L }
            if (contentLength != null && contentLength > MAX_VIDEO_SIZE_BYTES) {
                return Result.failure(
                    IllegalStateException(
                        trNonCompose(
                            "Video überschreitet das Sicherheitslimit von 512 MB.",
                            "Video exceeds the 512 MB safety limit."
                        )
                    )
                )
            }

            val mime = when {
                contentType.startsWith("video/") -> contentType.substringBefore(';')
                else -> video.kind.mimeType
            }

            conn.inputStream.use { rawStream ->
                val limitedStream = SizeLimitedInputStream(rawStream, MAX_VIDEO_SIZE_BYTES)
                vaultRepository.saveEncryptedStream(
                    inputStream = limitedStream,
                    displayName = displayName,
                    mediaType = VaultMediaType.VIDEO,
                    mimeType = mime,
                    sourceLabel = "Browser (${video.host})",
                    onStatusMessage = { status ->
                        onProgress(
                            VaultDownloadProgress(
                                downloadedBytes = contentLength ?: 0L,
                                totalBytes = contentLength,
                                statusText = status
                            )
                        )
                    },
                    onProgressBytes = { bytes ->
                        onProgress(
                            VaultDownloadProgress(
                                downloadedBytes = bytes,
                                totalBytes = contentLength,
                                statusText = trNonCompose("Lade & verschlüssele (AES-256-GCM)...", "Downloading & encrypting (AES-256-GCM)...")
                            )
                        )
                    }
                )
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun downloadHlsStreamToVault(
        video: DetectedWebVideo,
        displayName: String,
        refererUrl: String?,
        onProgress: (VaultDownloadProgress) -> Unit
    ): Result<VaultItem> {
        onProgress(VaultDownloadProgress(0L, null, trNonCompose("Analysiere HLS-Videostream...", "Analyzing HLS video stream...")))
        val firstText = fetchText(video.url, refererUrl)
            ?: return Result.failure(
                IllegalStateException(trNonCompose("HLS-Playlist konnte nicht geladen werden.", "Failed to load HLS playlist."))
            )

        var parsed = VaultVideoDetector.parseHlsPlaylist(video.url, firstText)
        if (parsed.isMasterPlaylist) {
            val variantUrl = parsed.bestVariantUrl
                ?: return Result.failure(
                    IllegalStateException(
                        trNonCompose(
                            "Keine abspielbare Video-Qualität im HLS-Stream gefunden.",
                            "No playable video quality found in HLS stream."
                        )
                    )
                )
            val variantText = fetchText(variantUrl, refererUrl)
                ?: return Result.failure(
                    IllegalStateException(trNonCompose("HLS-Variante konnte nicht geladen werden.", "Failed to load HLS variant."))
                )
            parsed = VaultVideoDetector.parseHlsPlaylist(variantUrl, variantText)
        }

        if (parsed.hasEncryptionKey) {
            return Result.failure(
                UnsupportedOperationException(
                    trNonCompose(
                        "Dieser HLS-Stream ist DRM-/Key-geschützt und kann nicht direkt gespeichert werden.",
                        "This HLS stream is DRM/key-protected and cannot be saved directly."
                    )
                )
            )
        }

        val segments = parsed.segmentUrls
        if (segments.isEmpty()) {
            return Result.failure(
                IllegalStateException(trNonCompose("Keine Videosegmente in der HLS-Playlist gefunden.", "No video segments found in HLS playlist."))
            )
        }
        if (segments.size > MAX_HLS_SEGMENTS) {
            return Result.failure(
                IllegalStateException(
                    trNonCompose("Stream ist zu lang (über $MAX_HLS_SEGMENTS Segmente).", "Stream is too long (over $MAX_HLS_SEGMENTS segments).")
                )
            )
        }

        val segmentCount = segments.size
        val enumeration: Enumeration<InputStream> = object : Enumeration<InputStream> {
            private var index = 0
            override fun hasMoreElements(): Boolean = index < segmentCount
            override fun nextElement(): InputStream {
                val segUrl = segments[index]
                val currentNum = index + 1
                index++
                onProgress(
                    VaultDownloadProgress(
                        downloadedBytes = 0L,
                        totalBytes = null,
                        statusText = trNonCompose(
                            "Verschlüssele Stream-Segment $currentNum / $segmentCount...",
                            "Encrypting stream segment $currentNum / $segmentCount..."
                        )
                    )
                )
                val conn = openSecureConnection(segUrl, refererUrl)
                if (conn.responseCode !in 200..299) {
                    conn.disconnect()
                    throw IllegalStateException(
                        trNonCompose(
                            "Segment $currentNum fehlgeschlagen (HTTP ${conn.responseCode})",
                            "Segment $currentNum failed (HTTP ${conn.responseCode})"
                        )
                    )
                }
                return DisconnectingInputStream(conn)
            }
        }

        return SequenceInputStream(enumeration).use { combinedStream ->
            val limited = SizeLimitedInputStream(combinedStream, MAX_VIDEO_SIZE_BYTES)
            vaultRepository.saveEncryptedStream(
                inputStream = limited,
                displayName = displayName,
                mediaType = VaultMediaType.VIDEO,
                mimeType = DetectedVideoKind.HLS_M3U8.mimeType,
                sourceLabel = "Browser HLS (${video.host})",
                onStatusMessage = { status ->
                    onProgress(
                        VaultDownloadProgress(
                            downloadedBytes = 0L,
                            totalBytes = null,
                            statusText = status
                        )
                    )
                },
                onProgressBytes = { bytes ->
                    onProgress(
                        VaultDownloadProgress(
                            downloadedBytes = bytes,
                            totalBytes = null,
                            statusText = trNonCompose(
                                "Verschlüssele HLS-Video (${bytes / (1024 * 1024)} MB)...",
                                "Encrypting HLS video (${bytes / (1024 * 1024)} MB)..."
                            )
                        )
                    )
                }
            )
        }
    }

    private fun fetchText(urlStr: String, refererUrl: String?): String? {
        val conn = openSecureConnection(urlStr, refererUrl)
        return try {
            if (conn.responseCode !in 200..299) return null
            BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun openSecureConnection(urlStr: String, refererUrl: String?): HttpURLConnection {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = 10_000
            readTimeout = 20_000
            setRequestProperty("User-Agent", HardenedWebViewFactory.SANITIZED_MOBILE_UA)
            setRequestProperty("DNT", "1")
            setRequestProperty("Sec-GPC", "1")
            if (!refererUrl.isNullOrBlank() && refererUrl.startsWith("https://", ignoreCase = true)) {
                setRequestProperty("Referer", refererUrl)
            }
            val cookie = try {
                CookieManager.getInstance().getCookie(urlStr)
            } catch (_: Exception) {
                null
            }
            if (!cookie.isNullOrBlank()) {
                setRequestProperty("Cookie", cookie)
            }
        }
        return conn
    }

    private class DisconnectingInputStream(private val conn: HttpURLConnection) : InputStream() {
        private val delegate = conn.inputStream
        override fun read(): Int = delegate.read()
        override fun read(b: ByteArray, off: Int, len: Int): Int = delegate.read(b, off, len)
        override fun close() {
            try {
                delegate.close()
            } finally {
                conn.disconnect()
            }
        }
    }

    private class SizeLimitedInputStream(
        private val delegate: InputStream,
        private val maxBytes: Long
    ) : InputStream() {
        private var count = 0L
        override fun read(): Int {
            val v = delegate.read()
            if (v >= 0) checkLimit(1)
            return v
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = delegate.read(b, off, len)
            if (n > 0) checkLimit(n.toLong())
            return n
        }

        private fun checkLimit(added: Long) {
            count += added
            if (count > maxBytes) {
                val limitMb = maxBytes / (1024 * 1024)
                throw IllegalStateException(
                    trNonCompose(
                        "Sicherheitslimit von $limitMb MB überschritten.",
                        "Safety limit of $limitMb MB exceeded."
                    )
                )
            }
        }

        override fun close() = delegate.close()
    }
}
