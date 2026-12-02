// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.data

import android.content.Context
import android.content.SharedPreferences
import com.officialmelock.sunglasses.security.KeystoreCrypto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Local encrypted repository for saved browser links and custom user categories.
 * All saved bookmarks & category names are encrypted at rest with Android Keystore AES-256-GCM
 * so they remain unreadable outside of Sunglasses.
 */
class BookmarkRepository(context: Context) {

    companion object {
        const val DEFAULT_FOLDER = "Allgemein"
        val DEFAULT_FOLDERS = listOf("Allgemein", "Videos", "Bilder", "Lesen", "Privat")

        private const val PREFS_NAME = "sunglasses_bookmarks_vault"
        private const val KEY_ENCRYPTED_BOOKMARKS = "enc_bookmarks_json"
        private const val KEY_ENCRYPTED_CATEGORIES = "enc_bookmark_categories_v1"
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val lock = Any()
    private val _bookmarks = MutableStateFlow(loadBookmarks())
    val bookmarks: StateFlow<List<Bookmark>> = _bookmarks.asStateFlow()

    private var customCategories: MutableList<String> = loadCustomCategories().toMutableList()
    private val _categories = MutableStateFlow(computeMergedCategories(_bookmarks.value))
    val categories: StateFlow<List<String>> = _categories.asStateFlow()

    private fun loadBookmarks(): List<Bookmark> {
        val encrypted = prefs.getString(KEY_ENCRYPTED_BOOKMARKS, null) ?: return emptyList()
        val json = KeystoreCrypto.decrypt(encrypted) ?: return emptyList()
        return try {
            val array = JSONArray(json)
            val result = mutableListOf<Bookmark>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                result.add(
                    Bookmark(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        title = obj.optString("title", ""),
                        url = obj.optString("url", ""),
                        folder = obj.optString("folder", DEFAULT_FOLDER).ifBlank { DEFAULT_FOLDER },
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
            result.sortedByDescending { it.createdAt }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun loadCustomCategories(): List<String> {
        val encrypted = prefs.getString(KEY_ENCRYPTED_CATEGORIES, null) ?: return emptyList()
        val json = KeystoreCrypto.decrypt(encrypted) ?: return emptyList()
        return try {
            val arr = JSONArray(json)
            val result = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val cat = arr.optString(i).trim()
                if (cat.isNotEmpty() && cat !in DEFAULT_FOLDERS && cat !in result) {
                    result.add(cat)
                }
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun computeMergedCategories(items: List<Bookmark>): List<String> {
        val fromItems = items.map { it.folder }.filter { it.isNotBlank() }
        return (DEFAULT_FOLDERS + customCategories + fromItems).distinct()
    }

    private fun persistLocked(items: List<Bookmark>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("url", item.url)
                    put("folder", item.folder)
                    put("createdAt", item.createdAt)
                }
            )
        }
        val encrypted = KeystoreCrypto.encrypt(array.toString())
        prefs.edit().putString(KEY_ENCRYPTED_BOOKMARKS, encrypted).apply()
        val sorted = items.sortedByDescending { it.createdAt }
        _bookmarks.value = sorted
        _categories.value = computeMergedCategories(sorted)
    }

    private fun persistCategoriesLocked() {
        val arr = JSONArray()
        customCategories.forEach { arr.put(it) }
        val encrypted = KeystoreCrypto.encrypt(arr.toString())
        prefs.edit().putString(KEY_ENCRYPTED_CATEGORIES, encrypted).apply()
        _categories.value = computeMergedCategories(_bookmarks.value)
    }

    fun isBookmarked(url: String): Boolean {
        val normalized = normalizeUrl(url)
        return _bookmarks.value.any { normalizeUrl(it.url) == normalized }
    }

    fun findByUrl(url: String): Bookmark? {
        val normalized = normalizeUrl(url)
        return _bookmarks.value.firstOrNull { normalizeUrl(it.url) == normalized }
    }

    fun createCategory(name: String): String? {
        val clean = name.trim().take(32)
        if (clean.isEmpty() || clean.equals("Alle", ignoreCase = true) || clean.equals("All", ignoreCase = true)) return null
        synchronized(lock) {
            if (clean !in DEFAULT_FOLDERS && clean !in customCategories) {
                customCategories.add(clean)
                persistCategoriesLocked()
            } else {
                _categories.value = computeMergedCategories(_bookmarks.value)
            }
        }
        return clean
    }

    fun deleteCategory(name: String) {
        val clean = name.trim()
        if (clean.isEmpty() || clean in DEFAULT_FOLDERS) return
        synchronized(lock) {
            customCategories.removeAll { it.equals(clean, ignoreCase = true) }
            val updatedItems = _bookmarks.value.map { item ->
                if (item.folder.equals(clean, ignoreCase = true)) {
                    item.copy(folder = DEFAULT_FOLDER)
                } else {
                    item
                }
            }
            persistCategoriesLocked()
            persistLocked(updatedItems)
        }
    }

    fun addOrUpdate(title: String, url: String, folder: String = DEFAULT_FOLDER) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return
        val normalized = normalizeUrl(cleanUrl)
        val cleanTitle = title.trim().ifEmpty { cleanUrl }
        val cleanFolder = folder.trim().take(32).ifEmpty { DEFAULT_FOLDER }

        synchronized(lock) {
            if (cleanFolder !in DEFAULT_FOLDERS && cleanFolder !in customCategories) {
                customCategories.add(cleanFolder)
                persistCategoriesLocked()
            }
            val current = _bookmarks.value.toMutableList()
            val existingIndex = current.indexOfFirst { normalizeUrl(it.url) == normalized }
            if (existingIndex >= 0) {
                val existing = current[existingIndex]
                current[existingIndex] = existing.copy(
                    title = cleanTitle,
                    url = cleanUrl,
                    folder = cleanFolder
                )
            } else {
                current.add(
                    0,
                    Bookmark(
                        id = UUID.randomUUID().toString(),
                        title = cleanTitle,
                        url = cleanUrl,
                        folder = cleanFolder
                    )
                )
            }
            persistLocked(current)
        }
    }

    fun updateBookmark(id: String, title: String, url: String, folder: String) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return
        val cleanTitle = title.trim().ifEmpty { cleanUrl }
        val cleanFolder = folder.trim().take(32).ifEmpty { DEFAULT_FOLDER }

        synchronized(lock) {
            if (cleanFolder !in DEFAULT_FOLDERS && cleanFolder !in customCategories) {
                customCategories.add(cleanFolder)
                persistCategoriesLocked()
            }
            val updated = _bookmarks.value.map { item ->
                if (item.id == id) {
                    item.copy(
                        title = cleanTitle,
                        url = cleanUrl,
                        folder = cleanFolder
                    )
                } else {
                    item
                }
            }
            persistLocked(updated)
        }
    }

    fun removeById(id: String) {
        synchronized(lock) {
            persistLocked(_bookmarks.value.filterNot { it.id == id })
        }
    }

    fun removeByUrl(url: String) {
        val normalized = normalizeUrl(url)
        synchronized(lock) {
            persistLocked(_bookmarks.value.filterNot { normalizeUrl(it.url) == normalized })
        }
    }

    fun clearAll() {
        synchronized(lock) {
            persistLocked(emptyList())
        }
    }

    private fun normalizeUrl(url: String): String = url.trim().trimEnd('/').lowercase()
}
