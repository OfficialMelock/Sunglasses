// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.vault

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import com.officialmelock.sunglasses.i18n.trNonCompose
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale

data class ImageExifReport(
    val hasGps: Boolean,
    val hasCameraInfo: Boolean,
    val hasTimestamp: Boolean,
    val detectedTags: List<String>
) {
    val hasSensitiveMetadata: Boolean
        get() = hasGps || hasCameraInfo || hasTimestamp || detectedTags.isNotEmpty()
}

/**
 * Inspects and completely strips all EXIF, GPS, XMP, IPTC, camera serial, and timestamp
 * metadata from images purely in RAM (never writes unencrypted temporary copies to Gallery).
 */
object ExifMetadataCleaner {

    fun inspectBytes(imageBytes: ByteArray): ImageExifReport {
        val tags = mutableListOf<String>()
        var hasGps = false
        var hasCamera = false
        var hasTimestamp = false

        try {
            ByteArrayInputStream(imageBytes).use { stream ->
                val exif = ExifInterface(stream)

                val latLong = exif.latLong
                if (latLong != null) {
                    hasGps = true
                    tags.add(
                        String.format(
                            Locale.ROOT,
                            "GPS: %.4f, %.4f",
                            latLong[0],
                            latLong[1]
                        )
                    )
                } else if (!exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE).isNullOrBlank()) {
                    hasGps = true
                    tags.add(trNonCompose("GPS-Koordinaten vorhanden", "GPS coordinates present"))
                }

                val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim().orEmpty()
                val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim().orEmpty()
                if (make.isNotEmpty() || model.isNotEmpty()) {
                    hasCamera = true
                    val dev = listOf(make, model).filter { it.isNotEmpty() }.joinToString(" ")
                    tags.add(trNonCompose("Gerät: $dev", "Device: $dev"))
                }

                val software = exif.getAttribute(ExifInterface.TAG_SOFTWARE)?.trim().orEmpty()
                if (software.isNotEmpty()) {
                    hasCamera = true
                    tags.add("Software: $software")
                }

                val date = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.trim()
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME)?.trim()
                if (!date.isNullOrBlank()) {
                    hasTimestamp = true
                    tags.add(trNonCompose("Aufnahmezeit: $date", "Captured: $date"))
                }

                val artist = exif.getAttribute(ExifInterface.TAG_ARTIST)?.trim().orEmpty()
                if (artist.isNotEmpty()) {
                    tags.add(trNonCompose("Autor: $artist", "Author: $artist"))
                }
            }
        } catch (_: Exception) {
            // Non-EXIF image format (e.g. clean PNG/WebP) -> no EXIF tags
        }

        return ImageExifReport(
            hasGps = hasGps,
            hasCameraInfo = hasCamera,
            hasTimestamp = hasTimestamp,
            detectedTags = tags
        )
    }

    /**
     * Re-encodes image pixel data into a pristine metadata-free JPEG while baking visual
     * EXIF rotation into the pixels so portrait photos stay upright with zero EXIF tags.
     */
    fun stripAllMetadata(
        imageBytes: ByteArray,
        extraRotationDegrees: Int = 0,
        jpegQuality: Int = 94
    ): ByteArray? {
        val orientation = try {
            ByteArrayInputStream(imageBytes).use {
                ExifInterface(it).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val decoded = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size) ?: return null
        val rotated = applyOrientation(decoded, orientation, extraRotationDegrees)
        val out = ByteArrayOutputStream()
        return try {
            rotated.compress(Bitmap.CompressFormat.JPEG, jpegQuality, out)
            out.toByteArray()
        } finally {
            if (rotated !== decoded) {
                rotated.recycle()
            }
            decoded.recycle()
        }
    }

    fun wipeCleanShareCache(cacheDir: File) {
        val dir = File(cacheDir, "clean_share")
        if (dir.exists()) {
            dir.listFiles()?.forEach { VaultStreamCrypto.secureDelete(it) }
        }
    }

    private fun applyOrientation(bitmap: Bitmap, exifOrientation: Int, extraDegrees: Int): Bitmap {
        val matrix = Matrix()
        var needsTransform = false
        when (exifOrientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> {
                matrix.postRotate(90f); needsTransform = true
            }
            ExifInterface.ORIENTATION_ROTATE_180 -> {
                matrix.postRotate(180f); needsTransform = true
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> {
                matrix.postRotate(270f); needsTransform = true
            }
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> {
                matrix.postScale(-1f, 1f); needsTransform = true
            }
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.postScale(1f, -1f); needsTransform = true
            }
        }
        if (extraDegrees % 360 != 0) {
            matrix.postRotate(extraDegrees.toFloat())
            needsTransform = true
        }
        return if (needsTransform) {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } else {
            bitmap
        }
    }
}
