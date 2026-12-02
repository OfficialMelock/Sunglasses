// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.browser

import android.content.Context
import android.util.Base64
import com.officialmelock.sunglasses.security.KeystoreCrypto
import com.officialmelock.sunglasses.vault.VaultStreamCrypto
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class SavedBrowserTab(
    val id: String,
    val title: String,
    val url: String
)

/**
 * Hardware-backed encrypted persistence for up to 200 open browser tabs so the user can
 * immediately resume browsing after Panic Quick-Switch, Flip-to-Escape, Screen-Off, or restart.
 *
 * Uses a Keystore-wrapped 256-bit DEK + local AES-256-GCM file so even 200+ tabs with long URLs
 * never hit Android Keymaster Binder transaction size limits.
 *
 * Never read or written in Decoy Mode so real tabs remain 100% invisible and untouched.
 */
class BrowserTabStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val storeFile = File(appContext.filesDir, TABS_FILE_NAME)

    fun loadTabs(): Pair<List<SavedBrowserTab>, String?> {
        // 1. Try v2 DEK-encrypted file (scales effortlessly to 200+ tabs)
        val v2Json = readV2EncryptedJson()
        if (v2Json != null) {
            return parseTabsJson(v2Json)
        }

        // 2. Seamless migration fallback from legacy v1 SharedPreferences payload
        val legacyEncrypted = prefs.getString(KEY_TABS_PAYLOAD_V1, null) ?: return emptyList<SavedBrowserTab>() to null
        val legacyJson = KeystoreCrypto.decrypt(legacyEncrypted) ?: return emptyList<SavedBrowserTab>() to null
        val parsed = parseTabsJson(legacyJson)
        if (parsed.first.isNotEmpty()) {
            saveTabs(parsed.first, parsed.second)
            prefs.edit().remove(KEY_TABS_PAYLOAD_V1).apply()
        }
        return parsed
    }

    fun saveTabs(tabs: List<SavedBrowserTab>, activeTabId: String?) {
        val sanitized = tabs
            .filter { it.url.startsWith("https://", ignoreCase = true) }
            .take(MAX_PERSISTED_TABS)
        if (sanitized.isEmpty()) {
            clearAll()
            return
        }
        val effectiveActiveId = activeTabId?.takeIf { id -> sanitized.any { it.id == id } }
            ?: sanitized.first().id
        val json = serializeTabsJson(sanitized, effectiveActiveId)
        writeV2EncryptedJson(json)
    }

    fun clearAll() {
        prefs.edit().remove(KEY_TABS_PAYLOAD_V1).apply()
        VaultStreamCrypto.secureDelete(storeFile)
    }

    private fun getOrCreateDek(): ByteArray {
        val wrapped = prefs.getString(KEY_WRAPPED_DEK_V2, null)
        if (wrapped != null) {
            val b64 = KeystoreCrypto.decrypt(wrapped)
            if (b64 != null) {
                val decoded = runCatching { Base64.decode(b64, Base64.NO_WRAP) }.getOrNull()
                if (decoded != null && decoded.size == 32) {
                    return decoded
                }
            }
        }
        val dek = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val newlyWrapped = KeystoreCrypto.encrypt(Base64.encodeToString(dek, Base64.NO_WRAP))
        prefs.edit().putString(KEY_WRAPPED_DEK_V2, newlyWrapped).apply()
        return dek
    }

    private fun writeV2EncryptedJson(json: String) {
        val dek = getOrCreateDek()
        try {
            val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(dek, "AES"), GCMParameterSpec(128, iv))
            val ciphertext = cipher.doFinal(json.toByteArray(StandardCharsets.UTF_8))

            val tmp = File(appContext.filesDir, "$TABS_FILE_NAME.tmp")
            tmp.outputStream().use { out ->
                out.write(iv)
                out.write(ciphertext)
                out.flush()
            }
            if (storeFile.exists()) storeFile.delete()
            tmp.renameTo(storeFile)
        } catch (_: Exception) {
            // Safe ignore on transient I/O error
        } finally {
            dek.fill(0)
        }
    }

    private fun readV2EncryptedJson(): String? {
        if (!storeFile.exists()) return null
        val wrapped = prefs.getString(KEY_WRAPPED_DEK_V2, null) ?: return null
        val b64 = KeystoreCrypto.decrypt(wrapped) ?: return null
        val dek = runCatching { Base64.decode(b64, Base64.NO_WRAP) }.getOrNull() ?: return null
        if (dek.size != 32) return null

        return try {
            val raw = storeFile.readBytes()
            if (raw.size <= 12 + 16) return null
            val iv = raw.copyOfRange(0, 12)
            val ciphertext = raw.copyOfRange(12, raw.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(dek, "AES"), GCMParameterSpec(128, iv))
            val plain = cipher.doFinal(ciphertext)
            String(plain, StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        } finally {
            dek.fill(0)
        }
    }

    companion object {
        private const val PREFS_NAME = "sunglasses_tabs_vault"
        private const val KEY_TABS_PAYLOAD_V1 = "encrypted_open_tabs_v1"
        private const val KEY_WRAPPED_DEK_V2 = "wrapped_tabs_dek_v2"
        private const val TABS_FILE_NAME = "browser_tabs_v2.sgb"
        const val MAX_PERSISTED_TABS = 400

        fun serializeTabsJson(tabs: List<SavedBrowserTab>, activeTabId: String?): String {
            val root = JSONObject()
            if (!activeTabId.isNullOrBlank()) {
                root.put("activeTabId", activeTabId)
            }
            val arr = JSONArray()
            for (tab in tabs.take(MAX_PERSISTED_TABS)) {
                arr.put(
                    JSONObject().apply {
                        put("id", tab.id)
                        put("title", tab.title.take(120))
                        put("url", tab.url)
                    }
                )
            }
            root.put("tabs", arr)
            return root.toString()
        }

        fun parseTabsJson(json: String): Pair<List<SavedBrowserTab>, String?> {
            return try {
                val root = JSONObject(json)
                val activeTabId = root.optString("activeTabId").ifBlank { null }
                val arr = root.optJSONArray("tabs") ?: return emptyList<SavedBrowserTab>() to null
                val list = mutableListOf<SavedBrowserTab>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val url = obj.optString("url").trim()
                    val title = obj.optString("title").trim().ifBlank {
                        UrlSecurityPolicy.extractDisplayHost(url)
                    }
                    if (id.isNotEmpty() && url.startsWith("https://", ignoreCase = true)) {
                        list.add(SavedBrowserTab(id = id, title = title, url = url))
                    }
                }
                list.take(MAX_PERSISTED_TABS) to activeTabId
            } catch (_: Exception) {
                emptyList<SavedBrowserTab>() to null
            }
        }
    }
}
