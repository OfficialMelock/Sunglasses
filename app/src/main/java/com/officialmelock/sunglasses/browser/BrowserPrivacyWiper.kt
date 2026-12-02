// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.browser

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase

/**
 * Purges all browsing traces (cookies, DOM storage, cache, history, form data, HTTP auth)
 * to guarantee zero persistent footprint between sessions or on Panic Quick-Switch.
 */
object BrowserPrivacyWiper {

    fun wipeAllBrowsingTraces(context: Context, activeWebView: WebView? = null) {
        try {
            activeWebView?.apply {
                stopLoading()
                clearCache(true)
                clearHistory()
                clearFormData()
                clearSslPreferences()
                clearMatches()
            }
        } catch (_: Exception) {
            // Safe cleanup even if WebView is already detached
        }

        try {
            val cookieManager = CookieManager.getInstance()
            cookieManager.removeAllCookies(null)
            cookieManager.removeSessionCookies(null)
            cookieManager.flush()
        } catch (_: Exception) {
            // Ignore if WebView provider unavailable
        }

        try {
            WebStorage.getInstance().deleteAllData()
        } catch (_: Exception) {
            // Ignore
        }

        try {
            WebViewDatabase.getInstance(context.applicationContext).apply {
                clearHttpAuthUsernamePassword()
                @Suppress("DEPRECATION")
                clearFormData()
            }
        } catch (_: Exception) {
            // Ignore
        }
    }
}
