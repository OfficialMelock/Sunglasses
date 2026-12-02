// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses

import android.app.Application
import com.officialmelock.sunglasses.browser.AdBlockerEngine
import com.officialmelock.sunglasses.browser.BrowserPrivacyWiper
import com.officialmelock.sunglasses.browser.BrowserTabStore
import com.officialmelock.sunglasses.data.BookmarkRepository
import com.officialmelock.sunglasses.data.SecureNotesRepository
import com.officialmelock.sunglasses.i18n.AppI18n
import com.officialmelock.sunglasses.security.AuthManager
import com.officialmelock.sunglasses.security.IntruderAlertStore
import com.officialmelock.sunglasses.security.SecurityPreferences
import com.officialmelock.sunglasses.security.SilentEmailConfigStore
import com.officialmelock.sunglasses.vault.VaultRepository
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.Executors

/**
 * Application entry point for Sunglasses (Publisher: OfficialMelock).
 * Initializes local Keystore-backed repositories and preloads the curated ad/tracker blocklist.
 */
class SunglassesApplication : Application() {

    lateinit var authManager: AuthManager
        private set

    lateinit var securityPreferences: SecurityPreferences
        private set

    lateinit var bookmarkRepository: BookmarkRepository
        private set

    lateinit var vaultRepository: VaultRepository
        private set

    lateinit var adBlockerEngine: AdBlockerEngine
        private set

    lateinit var browserTabStore: BrowserTabStore
        private set

    lateinit var secureNotesRepository: SecureNotesRepository
        private set

    lateinit var intruderAlertStore: IntruderAlertStore
        private set

    lateinit var silentEmailConfigStore: SilentEmailConfigStore
        private set

    private val ioExecutor = Executors.newSingleThreadExecutor()

    override fun onCreate() {
        super.onCreate()
        authManager = AuthManager(this)
        securityPreferences = SecurityPreferences(this)
        AppI18n.syncPreference(securityPreferences.settings.value.appLanguage)
        bookmarkRepository = BookmarkRepository(this)
        vaultRepository = VaultRepository(this)
        adBlockerEngine = AdBlockerEngine()
        browserTabStore = BrowserTabStore(this)
        secureNotesRepository = SecureNotesRepository(this)
        intruderAlertStore = IntruderAlertStore(this)
        silentEmailConfigStore = SilentEmailConfigStore(this)

        // Ensure clean ephemeral state on cold start
        BrowserPrivacyWiper.wipeAllBrowsingTraces(this)

        // Load bundled curated ad/tracker/malware domain blocklist asynchronously
        ioExecutor.execute {
            try {
                assets.open("adblock_hosts.txt").use { stream ->
                    BufferedReader(InputStreamReader(stream)).use { reader ->
                        adBlockerEngine.loadDomainsFromLines(reader.lineSequence())
                    }
                }
            } catch (_: Exception) {
                // Core domains remain loaded as fallback
            }
        }
    }
}
