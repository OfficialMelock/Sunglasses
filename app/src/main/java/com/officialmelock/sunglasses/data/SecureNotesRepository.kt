// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.data

import android.content.Context
import android.content.SharedPreferences
import com.officialmelock.sunglasses.i18n.trNonCompose
import com.officialmelock.sunglasses.security.KeystoreCrypto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class SecureNote(
    val id: String,
    val title: String,
    val content: String,
    val category: String = SecureNotesRepository.DEFAULT_CATEGORY,
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Hardware-backed AES-256-GCM repository for secret notes, PINs, recovery phrases, and ID details.
 * Never read or modified while in Decoy Mode.
 */
class SecureNotesRepository(context: Context) {

    companion object {
        const val DEFAULT_CATEGORY = "Allgemein"
        val DEFAULT_CATEGORIES = listOf(
            "Allgemein",
            "PINs & Codes",
            "Recovery-Phrasen",
            "Ausweis & Bank",
            "Privat"
        )
        private const val PREFS_NAME = "sunglasses_notes_vault"
        private const val KEY_ENCRYPTED_NOTES = "enc_secure_notes_v1"
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val lock = Any()
    private val _notes = MutableStateFlow(loadNotes())
    val notes: StateFlow<List<SecureNote>> = _notes.asStateFlow()

    fun addOrUpdate(
        id: String? = null,
        title: String,
        content: String,
        category: String = DEFAULT_CATEGORY
    ): SecureNote {
        val cleanTitle = title.trim().ifBlank { trNonCompose("Geheime Notiz", "Secret Note") }
        val cleanCategory = category.trim().ifBlank { DEFAULT_CATEGORY }
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val current = _notes.value.toMutableList()
            val note = SecureNote(
                id = id ?: UUID.randomUUID().toString(),
                title = cleanTitle,
                content = content,
                category = cleanCategory,
                updatedAt = now
            )
            current.removeAll { it.id == note.id }
            current.add(0, note)
            persistLocked(current)
            return note
        }
    }

    fun delete(id: String) {
        synchronized(lock) {
            val updated = _notes.value.filterNot { it.id == id }
            persistLocked(updated)
        }
    }

    fun importNotes(incoming: List<SecureNote>): Int {
        if (incoming.isEmpty()) return 0
        var added = 0
        synchronized(lock) {
            val current = _notes.value.toMutableList()
            val existingFingerprints = current.map { "${it.title}|${it.content}" }.toMutableSet()
            for (note in incoming) {
                val fp = "${note.title}|${note.content}"
                if (fp !in existingFingerprints) {
                    current.add(
                        note.copy(
                            id = UUID.randomUUID().toString(),
                            category = note.category.ifBlank { DEFAULT_CATEGORY }
                        )
                    )
                    existingFingerprints.add(fp)
                    added++
                }
            }
            if (added > 0) {
                persistLocked(current.sortedByDescending { it.updatedAt })
            }
        }
        return added
    }

    fun clearAll() {
        synchronized(lock) {
            persistLocked(emptyList())
        }
    }

    private fun loadNotes(): List<SecureNote> {
        val encrypted = prefs.getString(KEY_ENCRYPTED_NOTES, null) ?: return emptyList()
        val json = KeystoreCrypto.decrypt(encrypted) ?: return emptyList()
        return try {
            val arr = JSONArray(json)
            val list = mutableListOf<SecureNote>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                if (id.isEmpty()) continue
                list.add(
                    SecureNote(
                        id = id,
                        title = obj.optString("title", trNonCompose("Notiz", "Note")),
                        content = obj.optString("content", ""),
                        category = obj.optString("category", DEFAULT_CATEGORY).ifBlank { DEFAULT_CATEGORY },
                        updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
            }
            list.sortedByDescending { it.updatedAt }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persistLocked(list: List<SecureNote>) {
        val arr = JSONArray()
        list.forEach { note ->
            arr.put(
                JSONObject().apply {
                    put("id", note.id)
                    put("title", note.title)
                    put("content", note.content)
                    put("category", note.category)
                    put("updatedAt", note.updatedAt)
                }
            )
        }
        val encrypted = KeystoreCrypto.encrypt(arr.toString())
        prefs.edit().putString(KEY_ENCRYPTED_NOTES, encrypted).apply()
        _notes.value = list
    }
}
