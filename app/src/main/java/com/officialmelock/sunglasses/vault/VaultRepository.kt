// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.vault

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.officialmelock.sunglasses.i18n.trNonCompose
import com.officialmelock.sunglasses.security.KeystoreCrypto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

enum class VaultMediaType {
    IMAGE,
    VIDEO
}

data class VaultItem(
    val id: String,
    val displayName: String,
    val mediaType: VaultMediaType,
    val mimeType: String,
    val sizeBytes: Long,
    val durationMs: Long = 0L,
    val sourceLabel: String = "Importiert",
    val securityScanSummary: String = "AES-256-GCM geschützt",
    val folder: String = VaultRepository.DEFAULT_FOLDER,
    val createdAt: Long = System.currentTimeMillis()
)

private data class VaultItemRecord(
    val item: VaultItem,
    val wrappedDek: String // Base64(DEK) encrypted with Android Keystore AES-256-GCM
)

/**
 * Manages the Sunglasses Encrypted Media Vault:
 * - Stores files as AES-256-GCM chunk-encrypted .sgv blobs inside private internal storage (invisible to Gallery / MediaStore).
 * - Stores encrypted thumbnails separately as .sgv blobs.
 * - Stores metadata + Keystore-wrapped per-file 256-bit DEKs inside an AES-256-GCM encrypted index.
 */
class VaultRepository(context: Context) {

    companion object {
        const val DEFAULT_FOLDER = "Allgemein"
        const val FOLDER_INTRUDER_LOG = "Einbrecher-Log"
        val DEFAULT_FOLDERS = listOf("Allgemein", "Privat", "Dokumente", "Videos", FOLDER_INTRUDER_LOG)

        private const val PREFS_NAME = "sunglasses_file_vault_index"
        private const val KEY_ENCRYPTED_INDEX = "enc_vault_items_v1"
        private const val KEY_ENCRYPTED_FOLDERS = "enc_vault_folders_v1"
        private const val BLOBS_DIR = "vault_blobs"
        private const val THUMBS_DIR = "vault_thumbs"
        private const val MAX_THUMB_PX = 360
    }

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val blobsDir = File(appContext.filesDir, BLOBS_DIR).apply {
        mkdirs()
        ensureNoMediaFile(this)
    }

    private val thumbsDir = File(appContext.filesDir, THUMBS_DIR).apply {
        mkdirs()
        ensureNoMediaFile(this)
    }

    private val lock = Any()
    private var records: MutableList<VaultItemRecord> = loadRecords().toMutableList()
    private var customFolders: MutableList<String> = loadCustomFolders().toMutableList()

    private val _items = MutableStateFlow(records.map { it.item }.sortedByDescending { it.createdAt })
    val items: StateFlow<List<VaultItem>> = _items.asStateFlow()

    private val _folders = MutableStateFlow(computeMergedFolders())
    val folders: StateFlow<List<String>> = _folders.asStateFlow()

    fun getBlobFile(itemId: String): File = File(blobsDir, "$itemId.sgv")
    fun getThumbFile(itemId: String): File = File(thumbsDir, "$itemId.sgv")

    /**
     * Imports a user-selected image or video from Android SAF URI directly into the encrypted Vault.
     */
    fun importFromUri(uri: Uri, folder: String = DEFAULT_FOLDER): Result<VaultItem> {
        return try {
            val resolver = appContext.contentResolver
            val mimeType = resolver.getType(uri) ?: "application/octet-stream"
            val mediaType = when {
                mimeType.startsWith("video/", ignoreCase = true) -> VaultMediaType.VIDEO
                mimeType.startsWith("image/", ignoreCase = true) -> VaultMediaType.IMAGE
                else -> {
                    val nameHint = queryDisplayName(uri).lowercase()
                    if (nameHint.endsWith(".mp4") || nameHint.endsWith(".webm") || nameHint.endsWith(".mov") || nameHint.endsWith(".mkv")) {
                        VaultMediaType.VIDEO
                    } else {
                        VaultMediaType.IMAGE
                    }
                }
            }
            val displayName = queryDisplayName(uri)

            val inputStream = resolver.openInputStream(uri)
                ?: return Result.failure(
                    IllegalStateException(trNonCompose("Datei konnte nicht geöffnet werden.", "File could not be opened."))
                )

            inputStream.use { stream ->
                saveEncryptedStream(
                    inputStream = stream,
                    displayName = displayName,
                    mediaType = mediaType,
                    mimeType = mimeType,
                    sourceLabel = trNonCompose("Vom Gerät importiert", "Imported from device"),
                    folder = folder
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Streams arbitrary media bytes (from SAF import, Ghost-Cam, Intruder Selfie, or Secure Browser)
     * straight into an AES-256-GCM encrypted Vault file and generates an encrypted thumbnail.
     */
    fun saveEncryptedStream(
        inputStream: InputStream,
        displayName: String,
        mediaType: VaultMediaType,
        mimeType: String,
        sourceLabel: String,
        folder: String = DEFAULT_FOLDER,
        onStatusMessage: ((String) -> Unit)? = null,
        onProgressBytes: ((Long) -> Unit)? = null
    ): Result<VaultItem> {
        val id = UUID.randomUUID().toString()
        val blobFile = getBlobFile(id)
        val thumbFile = getThumbFile(id)
        val dek = VaultStreamCrypto.generateFileKey()

        return try {
            val plainSize = VaultStreamCrypto.encryptStream(
                input = inputStream,
                outputFile = blobFile,
                dek = dek,
                onProgressBytes = onProgressBytes
            )
            if (plainSize <= 0L) {
                VaultStreamCrypto.secureDelete(blobFile)
                return Result.failure(
                    IllegalStateException(trNonCompose("Leere Datei kann nicht im Vault gespeichert werden.", "Cannot save empty file in Vault."))
                )
            }

            // Automatic Malware & Polyglot Binary Scan on every video BEFORE admitting it into the Vault!
            var scanSummary = trNonCompose("AES-256-GCM geschützt", "AES-256-GCM protected")
            if (mediaType == VaultMediaType.VIDEO) {
                onStatusMessage?.invoke(
                    trNonCompose("Scanne Video auf versteckte Schadsoftware & Polyglots...", "Scanning video for hidden malware & polyglots...")
                )
                val scanReport = VideoMalwareScanner.scanEncryptedVaultVideo(blobFile, dek)
                if (scanReport.verdict == VideoScanVerdict.THREAT_BLOCKED) {
                    VaultStreamCrypto.secureDelete(blobFile)
                    val details = if (scanReport.findings.isNotEmpty()) {
                        "\n" + scanReport.findings.joinToString("\n• ", prefix = "• ")
                    } else {
                        ""
                    }
                    return Result.failure(SecurityException("${scanReport.summary}$details"))
                }
                scanSummary = "✓ ${scanReport.summary}"
            }

            // Generate encrypted thumbnail + read video duration directly from encrypted blob (zero plaintext on disk!)
            onStatusMessage?.invoke(trNonCompose("Erstelle verschlüsselte Vorschau...", "Generating encrypted thumbnail..."))
            val durationMs = generateEncryptedThumbnailAndDuration(
                blobFile = blobFile,
                thumbFile = thumbFile,
                dek = dek,
                mediaType = mediaType
            )

            val wrappedDek = KeystoreCrypto.encrypt(Base64.encodeToString(dek, Base64.NO_WRAP))
            val cleanName = displayName.trim().ifEmpty {
                if (mediaType == VaultMediaType.VIDEO) "Video_${id.take(6)}.mp4" else "Bild_${id.take(6)}.jpg"
            }

            val cleanFolder = folder.trim().take(32).ifBlank { DEFAULT_FOLDER }
            val item = VaultItem(
                id = id,
                displayName = cleanName,
                mediaType = mediaType,
                mimeType = mimeType,
                sizeBytes = plainSize,
                durationMs = durationMs,
                sourceLabel = sourceLabel,
                securityScanSummary = scanSummary,
                folder = cleanFolder,
                createdAt = System.currentTimeMillis()
            )

            synchronized(lock) {
                if (cleanFolder !in DEFAULT_FOLDERS && cleanFolder !in customFolders) {
                    customFolders.add(cleanFolder)
                    persistFoldersLocked()
                }
                records.add(0, VaultItemRecord(item = item, wrappedDek = wrappedDek))
                persistRecordsLocked()
            }

            Result.success(item)
        } catch (e: Exception) {
            VaultStreamCrypto.secureDelete(blobFile)
            VaultStreamCrypto.secureDelete(thumbFile)
            Result.failure(e)
        } finally {
            dek.fill(0)
        }
    }

    /**
     * Unwraps the per-file 256-bit DEK via Android Keystore. Caller MUST zero the returned ByteArray after use.
     */
    fun unwrapDekForItem(itemId: String): ByteArray? {
        val wrapped = synchronized(lock) {
            records.firstOrNull { it.item.id == itemId }?.wrappedDek
        } ?: return null
        val b64 = KeystoreCrypto.decrypt(wrapped) ?: return null
        return try {
            Base64.decode(b64, Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
    }

    fun openVideoDataSource(itemId: String): EncryptedVaultMediaDataSource? {
        val file = getBlobFile(itemId)
        if (!file.exists()) return null
        val dek = unwrapDekForItem(itemId) ?: return null
        return try {
            EncryptedVaultMediaDataSource(file, dek)
        } catch (_: Exception) {
            null
        } finally {
            dek.fill(0)
        }
    }

    fun loadDecryptedBitmap(itemId: String, maxDimensionPx: Int = 2048): Bitmap? {
        val file = getBlobFile(itemId)
        if (!file.exists()) return null
        val dek = unwrapDekForItem(itemId) ?: return null
        return try {
            val bytes = VaultStreamCrypto.decryptAllToBytes(file, dek)
            try {
                decodeSampledBitmap(bytes, maxDimensionPx)
            } finally {
                bytes.fill(0)
            }
        } catch (_: Exception) {
            null
        } finally {
            dek.fill(0)
        }
    }

    fun loadDecryptedThumbnail(itemId: String): Bitmap? {
        val thumbFile = getThumbFile(itemId)
        if (!thumbFile.exists()) return null
        val dek = unwrapDekForItem(itemId) ?: return null
        return try {
            val bytes = VaultStreamCrypto.decryptAllToBytes(thumbFile, dek)
            try {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } finally {
                bytes.fill(0)
            }
        } catch (_: Exception) {
            null
        } finally {
            dek.fill(0)
        }
    }

    fun renameItem(itemId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        synchronized(lock) {
            val idx = records.indexOfFirst { it.item.id == itemId }
            if (idx >= 0) {
                val rec = records[idx]
                records[idx] = rec.copy(item = rec.item.copy(displayName = trimmed))
                persistRecordsLocked()
            }
        }
    }

    fun createFolder(name: String): String? {
        val clean = name.trim().take(32)
        if (clean.isEmpty()) return null
        synchronized(lock) {
            if (clean !in DEFAULT_FOLDERS && clean !in customFolders) {
                customFolders.add(clean)
                persistFoldersLocked()
            }
            _folders.value = computeMergedFolders()
        }
        return clean
    }

    fun moveItemsToFolder(itemIds: Set<String>, targetFolder: String): Int {
        val cleanFolder = targetFolder.trim().take(32).ifBlank { DEFAULT_FOLDER }
        if (itemIds.isEmpty()) return 0
        var moved = 0
        synchronized(lock) {
            if (cleanFolder !in DEFAULT_FOLDERS && cleanFolder !in customFolders) {
                customFolders.add(cleanFolder)
                persistFoldersLocked()
            }
            for (i in records.indices) {
                if (records[i].item.id in itemIds) {
                    records[i] = records[i].copy(item = records[i].item.copy(folder = cleanFolder))
                    moved++
                }
            }
            if (moved > 0) {
                persistRecordsLocked()
            }
        }
        return moved
    }

    fun deleteItems(itemIds: Set<String>): Int {
        if (itemIds.isEmpty()) return 0
        val deletedIds = synchronized(lock) {
            val matching = records.filter { it.item.id in itemIds }.map { it.item.id }
            if (matching.isNotEmpty()) {
                records.removeAll { it.item.id in itemIds }
                persistRecordsLocked()
            }
            matching
        }
        deletedIds.forEach { id ->
            VaultStreamCrypto.secureDelete(getBlobFile(id))
            VaultStreamCrypto.secureDelete(getThumbFile(id))
        }
        return deletedIds.size
    }

    fun streamDecryptedTo(itemId: String, outputStream: OutputStream): Boolean {
        val blobFile = getBlobFile(itemId)
        if (!blobFile.exists()) return false
        val dek = unwrapDekForItem(itemId) ?: return false
        return try {
            VaultStreamCrypto.decryptToStream(blobFile, dek, outputStream)
            true
        } catch (_: Exception) {
            false
        } finally {
            dek.fill(0)
        }
    }

    fun deleteItem(itemId: String) {
        synchronized(lock) {
            records.removeAll { it.item.id == itemId }
            persistRecordsLocked()
        }
        VaultStreamCrypto.secureDelete(getBlobFile(itemId))
        VaultStreamCrypto.secureDelete(getThumbFile(itemId))
    }

    fun clearAll() {
        val ids = synchronized(lock) {
            val list = records.map { it.item.id }
            records.clear()
            persistRecordsLocked()
            list
        }
        ids.forEach { id ->
            VaultStreamCrypto.secureDelete(getBlobFile(id))
            VaultStreamCrypto.secureDelete(getThumbFile(id))
        }
    }

    fun totalVaultSizeBytes(): Long = _items.value.sumOf { it.sizeBytes }

    fun inspectVaultImageExif(itemId: String): ImageExifReport? {
        val file = getBlobFile(itemId)
        if (!file.exists()) return null
        val dek = unwrapDekForItem(itemId) ?: return null
        return try {
            val plainBytes = VaultStreamCrypto.decryptAllToBytes(file, dek)
            try {
                ExifMetadataCleaner.inspectBytes(plainBytes)
            } finally {
                plainBytes.fill(0)
            }
        } catch (_: Exception) {
            null
        } finally {
            dek.fill(0)
        }
    }

    /**
     * Decrypts a Vault image purely in RAM, strips 100% of EXIF/GPS/camera metadata,
     * and re-encrypts it in-place with a brand-new 256-bit DEK.
     */
    fun cleanVaultImageMetadata(itemId: String): Result<Unit> {
        val existingRecord = synchronized(lock) { records.firstOrNull { it.item.id == itemId } }
            ?: return Result.failure(IllegalArgumentException(trNonCompose("Datei nicht im Vault gefunden.", "File not found in Vault.")))
        if (existingRecord.item.mediaType != VaultMediaType.IMAGE) {
            return Result.failure(
                IllegalArgumentException(trNonCompose("Nur Bilder können von EXIF-Daten bereinigt werden.", "Only images can be scrubbed of EXIF metadata."))
            )
        }

        val oldDek = unwrapDekForItem(itemId)
            ?: return Result.failure(IllegalStateException(trNonCompose("Schlüssel konnte nicht entsperrt werden.", "Key could not be unlocked.")))
        val blobFile = getBlobFile(itemId)
        val thumbFile = getThumbFile(itemId)

        val cleanBytes: ByteArray = try {
            val plain = VaultStreamCrypto.decryptAllToBytes(blobFile, oldDek)
            try {
                ExifMetadataCleaner.stripAllMetadata(plain)
                    ?: return Result.failure(IllegalStateException(trNonCompose("Bild konnte nicht neu kodiert werden.", "Image could not be re-encoded.")))
            } finally {
                plain.fill(0)
            }
        } finally {
            oldDek.fill(0)
        }

        val newDek = VaultStreamCrypto.generateFileKey()
        return try {
            val newSize = VaultStreamCrypto.encryptBytes(cleanBytes, blobFile, newDek)
            generateEncryptedThumbnailAndDuration(blobFile, thumbFile, newDek, VaultMediaType.IMAGE)
            val wrappedNewDek = KeystoreCrypto.encrypt(Base64.encodeToString(newDek, Base64.NO_WRAP))

            synchronized(lock) {
                val idx = records.indexOfFirst { it.item.id == itemId }
                if (idx >= 0) {
                    val rec = records[idx]
                    records[idx] = rec.copy(
                        item = rec.item.copy(
                            sizeBytes = newSize,
                            mimeType = "image/jpeg",
                            securityScanSummary = trNonCompose(
                                "✓ EXIF, GPS & Kameradaten restlos entfernt",
                                "✓ EXIF, GPS & camera metadata completely removed"
                            )
                        ),
                        wrappedDek = wrappedNewDek
                    )
                    persistRecordsLocked()
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            cleanBytes.fill(0)
            newDek.fill(0)
        }
    }

    /**
     * Produces a temporary EXIF/GPS-free JPEG inside cacheDir/clean_share/ strictly for
     * sharing via Android FileProvider (auto-wiped on lock/panic).
     */
    fun createSanitizedShareCopy(itemId: String): Result<File> {
        val item = _items.value.firstOrNull { it.id == itemId }
            ?: return Result.failure(IllegalArgumentException(trNonCompose("Bild nicht gefunden.", "Image not found.")))
        val dek = unwrapDekForItem(itemId)
            ?: return Result.failure(IllegalStateException(trNonCompose("Schlüssel nicht verfügbar.", "Key unavailable.")))
        val blobFile = getBlobFile(itemId)
        return try {
            val plain = VaultStreamCrypto.decryptAllToBytes(blobFile, dek)
            val clean = try {
                ExifMetadataCleaner.stripAllMetadata(plain)
                    ?: return Result.failure(IllegalStateException(trNonCompose("Bild konnte nicht bereinigt werden.", "Image could not be scrubbed.")))
            } finally {
                plain.fill(0)
            }
            try {
                val shareDir = File(appContext.cacheDir, "clean_share").apply { mkdirs() }
                val safeName = item.displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    .substringBeforeLast('.') + "_clean.jpg"
                val outFile = File(shareDir, safeName)
                outFile.writeBytes(clean)
                Result.success(outFile)
            } finally {
                clean.fill(0)
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            dek.fill(0)
        }
    }

    private fun generateEncryptedThumbnailAndDuration(
        blobFile: File,
        thumbFile: File,
        dek: ByteArray,
        mediaType: VaultMediaType
    ): Long {
        var durationMs = 0L
        try {
            val thumbBitmap: Bitmap? = when (mediaType) {
                VaultMediaType.IMAGE -> {
                    val raw = VaultStreamCrypto.decryptAllToBytes(blobFile, dek)
                    try {
                        decodeSampledBitmap(raw, MAX_THUMB_PX)
                    } finally {
                        raw.fill(0)
                    }
                }
                VaultMediaType.VIDEO -> {
                    val retriever = MediaMetadataRetriever()
                    val ds = EncryptedVaultMediaDataSource(blobFile, dek)
                    try {
                        retriever.setDataSource(ds)
                        durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                            ?.toLongOrNull() ?: 0L
                        val frame = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            ?: retriever.getFrameAtTime(0L)
                        frame?.let { scaleDownBitmap(it, MAX_THUMB_PX) }
                    } catch (_: Exception) {
                        null
                    } finally {
                        try {
                            retriever.release()
                        } catch (_: Exception) {}
                        ds.close()
                    }
                }
            }

            if (thumbBitmap != null) {
                val baos = ByteArrayOutputStream()
                thumbBitmap.compress(Bitmap.CompressFormat.JPEG, 78, baos)
                thumbBitmap.recycle()
                val jpegBytes = baos.toByteArray()
                try {
                    VaultStreamCrypto.encryptBytes(jpegBytes, thumbFile, dek)
                } finally {
                    jpegBytes.fill(0)
                }
            }
        } catch (_: Exception) {
            // Thumbnail generation is best-effort; vault file itself remains safely stored
        }
        return durationMs
    }

    private fun decodeSampledBitmap(bytes: ByteArray, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun scaleDownBitmap(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
        val scaled = Bitmap.createScaledBitmap(bitmap, (w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1), true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    private fun queryDisplayName(uri: Uri): String {
        try {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        } catch (_: Exception) {
            // Fallback below
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "Tresor-Datei"
    }

    private fun loadRecords(): List<VaultItemRecord> {
        val encrypted = prefs.getString(KEY_ENCRYPTED_INDEX, null) ?: return emptyList()
        val json = KeystoreCrypto.decrypt(encrypted) ?: return emptyList()
        return try {
            val arr = JSONArray(json)
            val result = mutableListOf<VaultItemRecord>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val id = obj.getString("id")
                if (!getBlobFile(id).exists()) continue
                val mediaType = runCatching { VaultMediaType.valueOf(obj.optString("mediaType", "IMAGE")) }
                    .getOrDefault(VaultMediaType.IMAGE)
                result.add(
                    VaultItemRecord(
                        item = VaultItem(
                            id = id,
                            displayName = obj.optString("displayName", "Datei"),
                            mediaType = mediaType,
                            mimeType = obj.optString("mimeType", "application/octet-stream"),
                            sizeBytes = obj.optLong("sizeBytes", 0L),
                            durationMs = obj.optLong("durationMs", 0L),
                            sourceLabel = obj.optString("sourceLabel", "Importiert"),
                            securityScanSummary = obj.optString("securityScanSummary", "AES-256-GCM geschützt"),
                            folder = obj.optString("folder", DEFAULT_FOLDER).ifBlank { DEFAULT_FOLDER },
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        ),
                        wrappedDek = obj.getString("wrappedDek")
                    )
                )
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun loadCustomFolders(): List<String> {
        val encrypted = prefs.getString(KEY_ENCRYPTED_FOLDERS, null) ?: return emptyList()
        val json = KeystoreCrypto.decrypt(encrypted) ?: return emptyList()
        return try {
            val arr = JSONArray(json)
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val f = arr.optString(i).trim()
                if (f.isNotEmpty() && f !in DEFAULT_FOLDERS && f !in list) list.add(f)
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persistFoldersLocked() {
        val arr = JSONArray()
        customFolders.forEach { arr.put(it) }
        val encrypted = KeystoreCrypto.encrypt(arr.toString())
        prefs.edit().putString(KEY_ENCRYPTED_FOLDERS, encrypted).apply()
        _folders.value = computeMergedFolders()
    }

    private fun computeMergedFolders(): List<String> {
        val fromItems = records.map { it.item.folder }.filter { it.isNotBlank() }
        return (DEFAULT_FOLDERS + customFolders + fromItems).distinct()
    }

    private fun persistRecordsLocked() {
        val arr = JSONArray()
        records.forEach { rec ->
            arr.put(
                JSONObject().apply {
                    put("id", rec.item.id)
                    put("displayName", rec.item.displayName)
                    put("mediaType", rec.item.mediaType.name)
                    put("mimeType", rec.item.mimeType)
                    put("sizeBytes", rec.item.sizeBytes)
                    put("durationMs", rec.item.durationMs)
                    put("sourceLabel", rec.item.sourceLabel)
                    put("securityScanSummary", rec.item.securityScanSummary)
                    put("folder", rec.item.folder)
                    put("createdAt", rec.item.createdAt)
                    put("wrappedDek", rec.wrappedDek)
                }
            )
        }
        val encrypted = KeystoreCrypto.encrypt(arr.toString())
        prefs.edit().putString(KEY_ENCRYPTED_INDEX, encrypted).apply()
        _items.value = records.map { it.item }.sortedByDescending { it.createdAt }
        _folders.value = computeMergedFolders()
    }

    private fun ensureNoMediaFile(dir: File) {
        val noMedia = File(dir, ".nomedia")
        if (!noMedia.exists()) {
            try {
                noMedia.createNewFile()
            } catch (_: Exception) {
                // Ignore
            }
        }
    }
}
