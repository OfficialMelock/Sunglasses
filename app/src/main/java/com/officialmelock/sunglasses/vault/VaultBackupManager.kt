// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.vault

import android.content.Context
import android.net.Uri
import com.officialmelock.sunglasses.data.BookmarkRepository
import com.officialmelock.sunglasses.data.SecureNote
import com.officialmelock.sunglasses.data.SecureNotesRepository
import com.officialmelock.sunglasses.i18n.trNonCompose
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupOperationReport(
    val vaultCount: Int,
    val bookmarkCount: Int,
    val noteCount: Int
)

/**
 * Exports and restores complete device-independent Sunglasses backups (".sgbackup")
 * containing Vault media (including folders), encrypted Bookmarks, and Secret Notes.
 *
 * Streams directly between encrypted internal storage and the password-encrypted .sgbackup
 * container without ever writing plaintext temporary files to disk!
 */
object VaultBackupManager {

    private const val ENTRY_MANIFEST = "manifest.json"
    private const val ENTRY_BOOKMARKS = "bookmarks.json"
    private const val ENTRY_NOTES = "notes.json"
    private const val BLOBS_PREFIX = "blobs/"

    fun exportEncryptedBackup(
        context: Context,
        destinationUri: Uri,
        backupPassword: String,
        vaultRepository: VaultRepository,
        bookmarkRepository: BookmarkRepository,
        notesRepository: SecureNotesRepository,
        onStatus: (String) -> Unit
    ): Result<BackupOperationReport> {
        if (backupPassword.length < BackupCrypto.MIN_BACKUP_PASSWORD_LENGTH) {
            return Result.failure(
                IllegalArgumentException(
                    trNonCompose(
                        "Das Backup-Passwort muss mindestens ${BackupCrypto.MIN_BACKUP_PASSWORD_LENGTH} Zeichen lang sein.",
                        "The backup password must be at least ${BackupCrypto.MIN_BACKUP_PASSWORD_LENGTH} characters long."
                    )
                )
            )
        }

        val pwChars = backupPassword.toCharArray()
        return try {
            val rawOut = context.contentResolver.openOutputStream(destinationUri)
                ?: return Result.failure(
                    IllegalStateException(
                        trNonCompose(
                            "Ziel-Datei konnte nicht zum Schreiben geöffnet werden.",
                            "Could not open destination file for writing."
                        )
                    )
                )

            val vaultItems = vaultRepository.items.value
            val vaultFolders = vaultRepository.folders.value
            val bookmarks = bookmarkRepository.bookmarks.value
            val notes = notesRepository.notes.value

            onStatus(trNonCompose("Leite AES-256-Backup-Schlüssel ab (PBKDF2)...", "Deriving AES-256 backup key (PBKDF2)..."))

            BackupCrypto.BackupEncryptingOutputStream(BufferedOutputStream(rawOut), pwChars).use { encOut ->
                ZipOutputStream(encOut).use { zip ->
                    // Media files are already compressed; fast compression saves battery & time
                    zip.setLevel(Deflater.BEST_SPEED)

                    // 1. Write manifest.json first (always parsed before blobs during restore!)
                    onStatus(trNonCompose("Schreibe verschlüsselten Backup-Index...", "Writing encrypted backup index..."))
                    val manifest = JSONObject().apply {
                        put("format", "SGBK1")
                        put("exportedAt", System.currentTimeMillis())
                        put("folders", JSONArray(vaultFolders))
                        put("vaultItems", JSONArray().apply {
                            vaultItems.forEach { item ->
                                put(
                                    JSONObject().apply {
                                        put("id", item.id)
                                        put("displayName", item.displayName)
                                        put("mediaType", item.mediaType.name)
                                        put("mimeType", item.mimeType)
                                        put("sourceLabel", item.sourceLabel)
                                        put("folder", item.folder)
                                    }
                                )
                            }
                        })
                    }
                    writeJsonEntry(zip, ENTRY_MANIFEST, manifest.toString())

                    // 2. Write bookmarks.json
                    val bookmarksJson = JSONArray().apply {
                        bookmarks.forEach { bm ->
                            put(
                                JSONObject().apply {
                                    put("title", bm.title)
                                    put("url", bm.url)
                                    put("folder", bm.folder)
                                }
                            )
                        }
                    }
                    writeJsonEntry(zip, ENTRY_BOOKMARKS, bookmarksJson.toString())

                    // 3. Write notes.json
                    val notesJson = JSONArray().apply {
                        notes.forEach { note ->
                            put(
                                JSONObject().apply {
                                    put("id", note.id)
                                    put("title", note.title)
                                    put("content", note.content)
                                    put("category", note.category)
                                    put("updatedAt", note.updatedAt)
                                }
                            )
                        }
                    }
                    writeJsonEntry(zip, ENTRY_NOTES, notesJson.toString())

                    // 4. Stream every Vault media file chunk-by-chunk directly into encrypted backup ZIP
                    var exportedVault = 0
                    vaultItems.forEachIndexed { idx, item ->
                        onStatus(
                            trNonCompose(
                                "Verschlüssele Vault-Datei ${idx + 1} / ${vaultItems.size}: ${item.displayName}",
                                "Encrypting Vault file ${idx + 1} / ${vaultItems.size}: ${item.displayName}"
                            )
                        )
                        zip.putNextEntry(ZipEntry("$BLOBS_PREFIX${item.id}.bin"))
                        val ok = vaultRepository.streamDecryptedTo(item.id, zip)
                        zip.closeEntry()
                        if (ok) exportedVault++
                    }

                    onStatus(trNonCompose("Backup erfolgreich abgeschlossen!", "Backup completed successfully!"))
                    Result.success(
                        BackupOperationReport(
                            vaultCount = exportedVault,
                            bookmarkCount = bookmarks.size,
                            noteCount = notes.size
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            pwChars.fill('\u0000')
        }
    }

    fun restoreEncryptedBackup(
        context: Context,
        sourceUri: Uri,
        backupPassword: String,
        vaultRepository: VaultRepository,
        bookmarkRepository: BookmarkRepository,
        notesRepository: SecureNotesRepository,
        onStatus: (String) -> Unit
    ): Result<BackupOperationReport> {
        if (backupPassword.isEmpty()) {
            return Result.failure(
                IllegalArgumentException(trNonCompose("Bitte gib das Backup-Passwort ein.", "Please enter the backup password."))
            )
        }

        val pwChars = backupPassword.toCharArray()
        return try {
            val rawIn = context.contentResolver.openInputStream(sourceUri)
                ?: return Result.failure(
                    IllegalStateException(trNonCompose("Backup-Datei konnte nicht geöffnet werden.", "Could not open backup file."))
                )

            onStatus(trNonCompose("Prüfe Backup-Passwort & Integrität (AES-256-GCM)...", "Verifying backup password & integrity (AES-256-GCM)..."))

            data class VaultItemMeta(
                val id: String,
                val displayName: String,
                val mediaType: VaultMediaType,
                val mimeType: String,
                val sourceLabel: String,
                val folder: String
            )

            val metaById = mutableMapOf<String, VaultItemMeta>()
            var restoredVault = 0
            var restoredBookmarks = 0
            var restoredNotes = 0

            BackupCrypto.BackupDecryptingInputStream(rawIn, pwChars).use { decIn ->
                ZipInputStream(decIn).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        val name = entry.name
                        when {
                            name == ENTRY_MANIFEST -> {
                                val text = readEntryText(zip)
                                val obj = JSONObject(text)
                                val foldersArr = obj.optJSONArray("folders")
                                if (foldersArr != null) {
                                    for (i in 0 until foldersArr.length()) {
                                        vaultRepository.createFolder(foldersArr.optString(i))
                                    }
                                }
                                val itemsArr = obj.optJSONArray("vaultItems")
                                if (itemsArr != null) {
                                    for (i in 0 until itemsArr.length()) {
                                        val m = itemsArr.optJSONObject(i) ?: continue
                                        val id = m.optString("id").trim()
                                        if (id.isEmpty()) continue
                                        val type = runCatching {
                                            VaultMediaType.valueOf(m.optString("mediaType", "IMAGE"))
                                        }.getOrDefault(VaultMediaType.IMAGE)
                                        metaById[id] = VaultItemMeta(
                                            id = id,
                                            displayName = m.optString("displayName", "Backup_Datei"),
                                            mediaType = type,
                                            mimeType = m.optString("mimeType", "application/octet-stream"),
                                            sourceLabel = m.optString("sourceLabel", "Backup wiederhergestellt"),
                                            folder = m.optString("folder", VaultRepository.DEFAULT_FOLDER)
                                        )
                                    }
                                }
                            }

                            name == ENTRY_BOOKMARKS -> {
                                onStatus(trNonCompose("Stelle gespeicherte Links wieder her...", "Restoring saved links..."))
                                val arr = JSONArray(readEntryText(zip))
                                for (i in 0 until arr.length()) {
                                    val obj = arr.optJSONObject(i) ?: continue
                                    val url = obj.optString("url").trim()
                                    if (url.startsWith("https://", true) || url.startsWith("http://", true)) {
                                        bookmarkRepository.addOrUpdate(
                                            title = obj.optString("title", url),
                                            url = url,
                                            folder = obj.optString("folder", BookmarkRepository.DEFAULT_FOLDER)
                                        )
                                        restoredBookmarks++
                                    }
                                }
                            }

                            name == ENTRY_NOTES -> {
                                onStatus(trNonCompose("Stelle geheime Notizen wieder her...", "Restoring secret notes..."))
                                val arr = JSONArray(readEntryText(zip))
                                val incoming = mutableListOf<SecureNote>()
                                for (i in 0 until arr.length()) {
                                    val obj = arr.optJSONObject(i) ?: continue
                                    incoming.add(
                                        SecureNote(
                                            id = obj.optString("id"),
                                            title = obj.optString("title", trNonCompose("Notiz", "Note")),
                                            content = obj.optString("content", ""),
                                            category = obj.optString("category", SecureNotesRepository.DEFAULT_CATEGORY),
                                            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                                        )
                                    )
                                }
                                restoredNotes = notesRepository.importNotes(incoming)
                            }

                            name.startsWith(BLOBS_PREFIX) && name.endsWith(".bin") -> {
                                val blobId = name.removePrefix(BLOBS_PREFIX).removeSuffix(".bin")
                                val meta = metaById[blobId]
                                if (meta != null) {
                                    onStatus(trNonCompose("Importiere Vault-Datei: ${meta.displayName}", "Importing Vault file: ${meta.displayName}"))
                                    val res = vaultRepository.saveEncryptedStream(
                                        inputStream = NonClosingInputStream(zip),
                                        displayName = meta.displayName,
                                        mediaType = meta.mediaType,
                                        mimeType = meta.mimeType,
                                        sourceLabel = meta.sourceLabel,
                                        folder = meta.folder
                                    )
                                    if (res.isSuccess) restoredVault++
                                }
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }

            Result.success(
                BackupOperationReport(
                    vaultCount = restoredVault,
                    bookmarkCount = restoredBookmarks,
                    noteCount = restoredNotes
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            pwChars.fill('\u0000')
        }
    }

    private fun writeJsonEntry(zip: ZipOutputStream, entryName: String, json: String) {
        zip.putNextEntry(ZipEntry(entryName))
        zip.write(json.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }

    private fun readEntryText(zip: ZipInputStream): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val n = zip.read(buf)
            if (n <= 0) break
            out.write(buf, 0, n)
        }
        return String(out.toByteArray(), StandardCharsets.UTF_8)
    }

    private class NonClosingInputStream(private val delegate: InputStream) : InputStream() {
        override fun read(): Int = delegate.read()
        override fun read(b: ByteArray, off: Int, len: Int): Int = delegate.read(b, off, len)
        override fun close() {
            // Intentionally keep ZipInputStream open for subsequent entries
        }
    }
}
