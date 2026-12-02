// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import java.util.Locale

/**
 * Reactive Compose localization provider carrying the active language code ("de" or "en").
 */
val LocalAppLang = compositionLocalOf { AppI18n.activeLang }

/**
 * Lightweight, zero-overhead bilingual localization helper (German <-> English) with automatic
 * OS language detection, instant live Compose recomposition, and non-Composable engine support.
 */
object AppI18n {

    const val PREF_AUTO = "auto"
    const val LANG_DE = "de"
    const val LANG_EN = "en"

    @Volatile
    var activeLang: String = resolveLang(PREF_AUTO)
        private set

    /**
     * Alias for non-Composable engines & background services.
     */
    val currentLang: String
        get() = activeLang

    fun resolveLang(pref: String): String {
        return when (pref.trim().lowercase(Locale.ROOT)) {
            LANG_DE -> LANG_DE
            LANG_EN -> LANG_EN
            else -> {
                val sysLang = Locale.getDefault().language.lowercase(Locale.ROOT)
                if (sysLang.startsWith(LANG_DE)) LANG_DE else LANG_EN
            }
        }
    }

    fun syncPreference(pref: String): String {
        val resolved = resolveLang(pref)
        activeLang = resolved
        return resolved
    }

    fun setActiveLang(lang: String) {
        activeLang = if (lang == LANG_DE) LANG_DE else LANG_EN
    }

    fun isGerman(): Boolean = activeLang == LANG_DE

    fun activeLocale(lang: String = activeLang): Locale =
        if (lang == LANG_DE) Locale.GERMANY else Locale.US

    /**
     * Maps canonical persisted built-in folder / category names to localized UI labels
     * without mutating stored repository keys or custom user-created names.
     */
    fun displayFolder(canonical: String, lang: String = activeLang): String {
        if (lang == LANG_DE) return canonical
        return when (canonical) {
            "Alle" -> "All"
            "Allgemein" -> "General"
            "Privat" -> "Private"
            "Dokumente" -> "Documents"
            "Videos" -> "Videos"
            "Bilder" -> "Images"
            "Lesen" -> "Reading"
            "Einbrecher-Log" -> "Intruder Log"
            "PINs & Codes" -> "PINs & Codes"
            "Recovery-Phrasen" -> "Recovery Phrases"
            "Ausweis & Bank" -> "ID & Banking"
            else -> canonical
        }
    }

    private val EXACT_TRANSLATIONS: Map<String, String> = mapOf(
        "AES-256-GCM geschützt" to "AES-256-GCM protected",
        "✓ EXIF, GPS & Kameradaten restlos entfernt" to "✓ EXIF, GPS & camera metadata completely removed",
        "EXIF/GPS entfernt · AES-256-GCM verschlüsselt" to "EXIF/GPS stripped · AES-256-GCM encrypted",
        "Ghost-Cam (EXIF-frei)" to "Ghost-Cam (EXIF-free)",
        "Vom Gerät importiert" to "Imported from device",
        "Importiert" to "Imported",
        "Backup wiederhergestellt" to "Restored from backup",
        "Automatisch (Rechner / Startbildschirm)" to "Automatic (Calculator / Home Screen)",
        "Startbildschirm (Home)" to "Home Screen"
    )

    private val EMAIL_SENT_REGEX =
        Regex("^✓ Foto automatisch & still per E-Mail an (.+) gesendet$")
    private val EMAIL_FAIL_REGEX =
        Regex("^E-Mail-Versand fehlgeschlagen: (.+)$")
    private val CLEAN_VIDEO_REGEX =
        Regex("^✓?\\s*Sauber \\((.+)\\) · Keine versteckte Schadsoftware, Polyglots oder Skripte erkannt\\.$")
    private val WARN_VIDEO_REGEX =
        Regex("^✓?\\s*Video gespeichert \\((.+)\\) mit Hinweis – keine ausführbare Malware erkannt\\.$")

    /**
     * Translates previously persisted German status/summary strings when rendering in English.
     */
    fun translate(de: String, lang: String = activeLang): String {
        if (lang == LANG_DE || de.isBlank()) return de
        EXACT_TRANSLATIONS[de]?.let { return it }

        EMAIL_SENT_REGEX.matchEntire(de)?.let { m ->
            return "✓ Photo sent silently via email to ${m.groupValues[1]}"
        }
        EMAIL_FAIL_REGEX.matchEntire(de)?.let { m ->
            return "Email delivery failed: ${m.groupValues[1]}"
        }
        CLEAN_VIDEO_REGEX.matchEntire(de)?.let { m ->
            val prefix = if (de.startsWith("✓")) "✓ " else ""
            return "${prefix}Clean (${m.groupValues[1]}) · No hidden malware, polyglots, or scripts detected."
        }
        WARN_VIDEO_REGEX.matchEntire(de)?.let { m ->
            val prefix = if (de.startsWith("✓")) "✓ " else ""
            return "${prefix}Video saved (${m.groupValues[1]}) with note – no executable malware detected."
        }
        return de
    }
}

@Composable
fun tr(de: String, en: String): String =
    if (LocalAppLang.current == AppI18n.LANG_DE) de else en

fun trNonCompose(de: String, en: String): String =
    if (AppI18n.activeLang == AppI18n.LANG_DE) de else en

@Composable
fun trFolder(canonical: String): String =
    AppI18n.displayFolder(canonical, LocalAppLang.current)
