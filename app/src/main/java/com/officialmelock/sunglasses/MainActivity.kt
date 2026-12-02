// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Bundle
import android.os.PowerManager
import android.view.WindowManager
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.officialmelock.sunglasses.browser.BrowserPrivacyWiper
import com.officialmelock.sunglasses.security.FlipToEscapeDetector
import com.officialmelock.sunglasses.security.PanicSwitchManager
import com.officialmelock.sunglasses.security.SystemDialogGuard
import com.officialmelock.sunglasses.ui.SunglassesApp
import com.officialmelock.sunglasses.ui.theme.SunglassesTheme
import com.officialmelock.sunglasses.vault.ExifMetadataCleaner

/**
 * Single-activity host for Sunglasses.
 * Enforces FLAG_SECURE (no screenshots / no Recents preview leakage),
 * automatic Panic Quick-Switch on Screen-Off (Power button OR display timeout),
 * Decoy Mode isolation, Flip-to-Escape sensor detection, and instant Quick-Switch.
 */
class MainActivity : ComponentActivity() {

    private var isUnlocked by mutableStateOf(false)
    private var isDecoyMode by mutableStateOf(false)
    private var activeWebView: WebView? = null
    private var isActivityResumed = false
    private var hasTriggeredPanicExit = false

    private lateinit var flipToEscapeDetector: FlipToEscapeDetector

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                handleScreenTurnedOff()
            }
        }
    }

    private val sunglassesApp: SunglassesApplication
        get() = application as SunglassesApplication

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hasTriggeredPanicExit = false

        flipToEscapeDetector = FlipToEscapeDetector(this) {
            runOnUiThread {
                if (isUnlocked && isActivityResumed) {
                    executeInstantQuickSwitch()
                }
            }
        }

        // Listen for display timeout OR power-button screen-off so Sunglasses vanishes before screen wakes again
        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        // Prevent screenshots, screen recording, and Recents thumbnail previews
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.parseColor("#FF090D16")),
            navigationBarStyle = SystemBarStyle.dark(Color.parseColor("#FF090D16"))
        )

        setContent {
            val settings by sunglassesApp.securityPreferences.settings.collectAsState()

            // Dynamically arm/disarm Flip-to-Escape whenever unlock state or toggle changes
            LaunchedEffect(isUnlocked, settings.flipToEscapeEnabled) {
                syncFlipToEscapeSensor()
            }

            SunglassesTheme {
                SunglassesApp(
                    isUnlocked = isUnlocked,
                    isDecoyMode = isDecoyMode,
                    authManager = sunglassesApp.authManager,
                    adBlocker = sunglassesApp.adBlockerEngine,
                    securityPreferences = sunglassesApp.securityPreferences,
                    bookmarkRepository = sunglassesApp.bookmarkRepository,
                    vaultRepository = sunglassesApp.vaultRepository,
                    notesRepository = sunglassesApp.secureNotesRepository,
                    intruderAlertStore = sunglassesApp.intruderAlertStore,
                    silentEmailConfigStore = sunglassesApp.silentEmailConfigStore,
                    browserTabStore = sunglassesApp.browserTabStore,
                    onUnlocked = { decoy ->
                        isDecoyMode = decoy
                        isUnlocked = true
                        syncFlipToEscapeSensor()
                    },
                    onManualLock = { lockAndOptionallyWipe() },
                    onQuickSwitchTriggered = { executeInstantQuickSwitch() },
                    onActiveWebViewChanged = { webView -> activeWebView = webView }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        SystemDialogGuard.clear()
        isActivityResumed = true
        syncFlipToEscapeSensor()
    }

    override fun onPause() {
        isActivityResumed = false
        flipToEscapeDetector.stop()
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        val settings = sunglassesApp.securityPreferences.settings.value
        val powerManager = getSystemService(PowerManager::class.java)
        val screenIsOff = powerManager != null && !powerManager.isInteractive

        if (screenIsOff && settings.panicSwitchOnScreenOff && !isChangingConfigurations) {
            handleScreenTurnedOff()
            return
        }

        if (settings.autoLockOnBackground &&
            !isChangingConfigurations &&
            isUnlocked &&
            !SystemDialogGuard.isSuppressedNow()
        ) {
            lockAndOptionallyWipe()
        }
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(screenOffReceiver)
        } catch (_: Exception) {
            // Already unregistered
        }
        flipToEscapeDetector.stop()
        if (!isChangingConfigurations) {
            BrowserPrivacyWiper.wipeAllBrowsingTraces(this, activeWebView)
            ExifMetadataCleaner.wipeCleanShareCache(cacheDir)
        }
        activeWebView = null
        super.onDestroy()
    }

    private fun handleScreenTurnedOff() {
        val settings = sunglassesApp.securityPreferences.settings.value
        if (!settings.panicSwitchOnScreenOff || isFinishing || isDestroyed) return
        executeInstantQuickSwitch()
    }

    private fun syncFlipToEscapeSensor() {
        val enabled = sunglassesApp.securityPreferences.settings.value.flipToEscapeEnabled
        if (isActivityResumed && isUnlocked && enabled) {
            flipToEscapeDetector.start()
        } else {
            flipToEscapeDetector.stop()
        }
    }

    private fun lockAndOptionallyWipe() {
        flipToEscapeDetector.stop()
        isUnlocked = false
        isDecoyMode = false
        ExifMetadataCleaner.wipeCleanShareCache(cacheDir)
        val settings = sunglassesApp.securityPreferences.settings.value
        if (settings.wipeTracesOnLock) {
            BrowserPrivacyWiper.wipeAllBrowsingTraces(this, activeWebView)
        }
    }

    private fun executeInstantQuickSwitch() {
        if (hasTriggeredPanicExit) return
        hasTriggeredPanicExit = true
        flipToEscapeDetector.stop()
        ExifMetadataCleaner.wipeCleanShareCache(cacheDir)
        val settings = sunglassesApp.securityPreferences.settings.value
        PanicSwitchManager.triggerInstantSwitch(
            activity = this,
            targetPackage = settings.quickSwitchPackage,
            activeWebView = activeWebView,
            wipeTraces = settings.wipeTracesOnLock,
            onLockSession = {
                isUnlocked = false
                isDecoyMode = false
            }
        )
    }
}
