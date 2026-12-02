// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.security

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.webkit.WebView
import com.officialmelock.sunglasses.browser.BrowserPrivacyWiper
import com.officialmelock.sunglasses.i18n.trNonCompose

data class SwitchTargetApp(
    val packageName: String,
    val label: String
)

/**
 * Handles instantaneous focus-switching away from Sunglasses when someone tries
 * to look at the phone: locks the session, wipes ephemeral browser data, launches
 * a benign target app (or Home screen) with zero transition animation, and removes
 * Sunglasses from Android Recents.
 */
object PanicSwitchManager {

    const val TARGET_AUTO_DECOY = "__AUTO_DECOY__"
    const val TARGET_HOME_SCREEN = "__HOME_SCREEN__"

    // Common innocuous system apps preferred for instant decoy switching
    private val PREFERRED_DECOY_PACKAGES = listOf(
        "com.google.android.calculator",
        "com.sec.android.app.popupcalculator",
        "com.android.calculator2",
        "com.miui.calculator",
        "com.oneplus.calculator",
        "com.google.android.calendar",
        "com.samsung.android.calendar",
        "com.android.calendar",
        "com.google.android.deskclock",
        "com.sec.android.app.clockpackage",
        "com.android.deskclock",
        "com.android.settings"
    )

    fun triggerInstantSwitch(
        activity: Activity,
        targetPackage: String,
        activeWebView: WebView?,
        wipeTraces: Boolean,
        onLockSession: () -> Unit
    ) {
        // 1. Immediately lock in-memory session state
        onLockSession()

        // 2. Wipe active browsing traces (cookies, cache, history, DOM storage)
        if (wipeTraces) {
            BrowserPrivacyWiper.wipeAllBrowsingTraces(activity, activeWebView)
        }

        // 3. Build instant launch intent for target app or Home screen
        val switchIntent = resolveTargetIntent(activity, targetPackage).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
        }

        try {
            activity.startActivity(switchIntent)
        } catch (_: Exception) {
            // Guaranteed fallback to Android Home screen (wrapped in try/catch for screen-off launches)
            try {
                val homeFallback = createHomeIntent().apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                }
                activity.startActivity(homeFallback)
            } catch (_: Exception) {
                // Even if OS defers launch while screen is off, finishAndRemoveTask() completely removes Sunglasses!
            }
        }

        // 4. Immediately close & erase Sunglasses from Recent Apps switcher with zero animation
        activity.finishAndRemoveTask()
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            activity.overridePendingTransition(0, 0)
        }
    }

    private fun resolveTargetIntent(context: Context, targetPackage: String): Intent {
        val pm = context.packageManager

        if (targetPackage == TARGET_HOME_SCREEN) {
            return createHomeIntent()
        }

        if (targetPackage != TARGET_AUTO_DECOY && targetPackage.isNotBlank()) {
            pm.getLaunchIntentForPackage(targetPackage)?.let { return it }
        }

        // Auto-Decoy: pick first available innocuous system app (Calculator / Calendar / Clock / Settings)
        for (pkg in PREFERRED_DECOY_PACKAGES) {
            pm.getLaunchIntentForPackage(pkg)?.let { return it }
        }

        return createHomeIntent()
    }

    private fun createHomeIntent(): Intent {
        return Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
        }
    }

    fun listInstalledSwitchTargets(context: Context): List<SwitchTargetApp> {
        val pm = context.packageManager
        val selfPackage = context.packageName
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
                mainIntent,
                PackageManager.ResolveInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }

        val apps = resolved
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == selfPackage) return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
                if (label.isEmpty()) null else SwitchTargetApp(pkg, label)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }

        return listOf(
            SwitchTargetApp(
                packageName = TARGET_AUTO_DECOY,
                label = trNonCompose(
                    "Automatisch (Rechner / Startbildschirm)",
                    "Automatic (Calculator / Home Screen)"
                )
            ),
            SwitchTargetApp(
                packageName = TARGET_HOME_SCREEN,
                label = trNonCompose("Startbildschirm (Home)", "Home Screen")
            )
        ) + apps
    }

    fun localizedTargetLabel(targetPackage: String, savedLabel: String): String {
        return when (targetPackage) {
            TARGET_AUTO_DECOY -> trNonCompose(
                "Automatisch (Rechner / Startbildschirm)",
                "Automatic (Calculator / Home Screen)"
            )
            TARGET_HOME_SCREEN -> trNonCompose("Startbildschirm (Home)", "Home Screen")
            else -> savedLabel
        }
    }
}
