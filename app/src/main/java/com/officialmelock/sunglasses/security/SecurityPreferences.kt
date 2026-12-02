// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.security

import android.content.Context
import android.content.SharedPreferences
import com.officialmelock.sunglasses.browser.BrowserHardeningConfig
import com.officialmelock.sunglasses.browser.SearchEngine
import com.officialmelock.sunglasses.i18n.AppI18n
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SunglassesSettings(
    val appLanguage: String = AppI18n.PREF_AUTO,
    val quickSwitchPackage: String = PanicSwitchManager.TARGET_AUTO_DECOY,
    val quickSwitchLabel: String = "Automatisch (Rechner / Startbildschirm)",
    val floatingPanicButtonEnabled: Boolean = true,
    val flipToEscapeEnabled: Boolean = true,
    val panicSwitchOnScreenOff: Boolean = true,
    val autoLockOnBackground: Boolean = true,
    val wipeTracesOnLock: Boolean = true,
    val adBlockEnabled: Boolean = true,
    val javaScriptEnabled: Boolean = true,
    val blockAllCookies: Boolean = false,
    val browserTorProxyEnabled: Boolean = false,
    val searchEngine: SearchEngine = SearchEngine.DUCKDUCKGO,
    val trustedPackages: Set<String> = emptySet(),
    val intruderSelfieEnabled: Boolean = false,
    val intruderTriggerAttempts: Int = 2,
    val intruderWhatsappName: String = "",
    val intruderWhatsappPhone: String = "",
    val ignoredTrackerIds: Set<String> = emptySet()
) {
    fun toBrowserConfig(): BrowserHardeningConfig = BrowserHardeningConfig(
        adBlockEnabled = adBlockEnabled,
        javaScriptEnabled = javaScriptEnabled,
        blockAllCookies = blockAllCookies
    )
}

class SecurityPreferences(context: Context) {

    companion object {
        private const val PREFS_NAME = "sunglasses_security_prefs"
        private const val KEY_APP_LANGUAGE = "app_language"
        private const val KEY_SWITCH_PKG = "quick_switch_pkg"
        private const val KEY_SWITCH_LABEL = "quick_switch_label"
        private const val KEY_FLOATING_PANIC = "floating_panic"
        private const val KEY_FLIP_TO_ESCAPE = "flip_to_escape"
        private const val KEY_PANIC_ON_SCREEN_OFF = "panic_on_screen_off"
        private const val KEY_AUTO_LOCK = "auto_lock"
        private const val KEY_WIPE_ON_LOCK = "wipe_on_lock"
        private const val KEY_ADBLOCK = "adblock_enabled"
        private const val KEY_JAVASCRIPT = "js_enabled"
        private const val KEY_BLOCK_ALL_COOKIES = "block_all_cookies"
        private const val KEY_TOR_PROXY = "browser_tor_proxy"
        private const val KEY_SEARCH_ENGINE = "search_engine"
        private const val KEY_TRUSTED_PACKAGES = "trusted_packages"
        private const val KEY_INTRUDER_ENABLED = "intruder_selfie_enabled"
        private const val KEY_INTRUDER_ATTEMPTS = "intruder_trigger_attempts"
        private const val KEY_INTRUDER_WA_NAME = "intruder_wa_name"
        private const val KEY_INTRUDER_WA_PHONE = "intruder_wa_phone"
        private const val KEY_IGNORED_TRACKERS = "ignored_ble_trackers"
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings().also { AppI18n.syncPreference(it.appLanguage) })
    val settings: StateFlow<SunglassesSettings> = _settings.asStateFlow()

    private fun loadSettings(): SunglassesSettings {
        val savedLang = prefs.getString(KEY_APP_LANGUAGE, AppI18n.PREF_AUTO) ?: AppI18n.PREF_AUTO
        return SunglassesSettings(
            appLanguage = savedLang,
            quickSwitchPackage = prefs.getString(KEY_SWITCH_PKG, PanicSwitchManager.TARGET_AUTO_DECOY)
                ?: PanicSwitchManager.TARGET_AUTO_DECOY,
            quickSwitchLabel = prefs.getString(KEY_SWITCH_LABEL, "Automatisch (Rechner / Startbildschirm)")
                ?: "Automatisch (Rechner / Startbildschirm)",
            floatingPanicButtonEnabled = prefs.getBoolean(KEY_FLOATING_PANIC, true),
            flipToEscapeEnabled = prefs.getBoolean(KEY_FLIP_TO_ESCAPE, true),
            panicSwitchOnScreenOff = prefs.getBoolean(KEY_PANIC_ON_SCREEN_OFF, true),
            autoLockOnBackground = prefs.getBoolean(KEY_AUTO_LOCK, true),
            wipeTracesOnLock = prefs.getBoolean(KEY_WIPE_ON_LOCK, true),
            adBlockEnabled = prefs.getBoolean(KEY_ADBLOCK, true),
            javaScriptEnabled = prefs.getBoolean(KEY_JAVASCRIPT, true),
            blockAllCookies = prefs.getBoolean(KEY_BLOCK_ALL_COOKIES, false),
            browserTorProxyEnabled = prefs.getBoolean(KEY_TOR_PROXY, false),
            searchEngine = SearchEngine.fromId(prefs.getString(KEY_SEARCH_ENGINE, null)),
            trustedPackages = prefs.getStringSet(KEY_TRUSTED_PACKAGES, emptySet())?.toSet() ?: emptySet(),
            intruderSelfieEnabled = prefs.getBoolean(KEY_INTRUDER_ENABLED, false),
            intruderTriggerAttempts = prefs.getInt(KEY_INTRUDER_ATTEMPTS, 2).coerceIn(2, 4),
            intruderWhatsappName = prefs.getString(KEY_INTRUDER_WA_NAME, "") ?: "",
            intruderWhatsappPhone = prefs.getString(KEY_INTRUDER_WA_PHONE, "") ?: "",
            ignoredTrackerIds = prefs.getStringSet(KEY_IGNORED_TRACKERS, emptySet())?.toSet() ?: emptySet()
        )
    }

    fun update(transform: (SunglassesSettings) -> SunglassesSettings) {
        val updated = transform(_settings.value)
        AppI18n.syncPreference(updated.appLanguage)
        _settings.value = updated
        prefs.edit()
            .putString(KEY_APP_LANGUAGE, updated.appLanguage)
            .putString(KEY_SWITCH_PKG, updated.quickSwitchPackage)
            .putString(KEY_SWITCH_LABEL, updated.quickSwitchLabel)
            .putBoolean(KEY_FLOATING_PANIC, updated.floatingPanicButtonEnabled)
            .putBoolean(KEY_FLIP_TO_ESCAPE, updated.flipToEscapeEnabled)
            .putBoolean(KEY_PANIC_ON_SCREEN_OFF, updated.panicSwitchOnScreenOff)
            .putBoolean(KEY_AUTO_LOCK, updated.autoLockOnBackground)
            .putBoolean(KEY_WIPE_ON_LOCK, updated.wipeTracesOnLock)
            .putBoolean(KEY_ADBLOCK, updated.adBlockEnabled)
            .putBoolean(KEY_JAVASCRIPT, updated.javaScriptEnabled)
            .putBoolean(KEY_BLOCK_ALL_COOKIES, updated.blockAllCookies)
            .putBoolean(KEY_TOR_PROXY, updated.browserTorProxyEnabled)
            .putString(KEY_SEARCH_ENGINE, updated.searchEngine.id)
            .putStringSet(KEY_TRUSTED_PACKAGES, updated.trustedPackages)
            .putBoolean(KEY_INTRUDER_ENABLED, updated.intruderSelfieEnabled)
            .putInt(KEY_INTRUDER_ATTEMPTS, updated.intruderTriggerAttempts.coerceIn(2, 4))
            .putString(KEY_INTRUDER_WA_NAME, updated.intruderWhatsappName)
            .putString(KEY_INTRUDER_WA_PHONE, updated.intruderWhatsappPhone)
            .putStringSet(KEY_IGNORED_TRACKERS, updated.ignoredTrackerIds)
            .apply()
    }
}
