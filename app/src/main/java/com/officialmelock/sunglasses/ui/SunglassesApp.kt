// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.ui

import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.officialmelock.sunglasses.browser.AdBlockerEngine
import com.officialmelock.sunglasses.browser.BrowserTabStore
import com.officialmelock.sunglasses.data.BookmarkRepository
import com.officialmelock.sunglasses.data.SecureNotesRepository
import com.officialmelock.sunglasses.i18n.AppI18n
import com.officialmelock.sunglasses.i18n.LocalAppLang
import com.officialmelock.sunglasses.i18n.tr
import com.officialmelock.sunglasses.modules.ModuleId
import com.officialmelock.sunglasses.security.AuthManager
import com.officialmelock.sunglasses.security.IntruderAlertStore
import com.officialmelock.sunglasses.security.SecurityPreferences
import com.officialmelock.sunglasses.security.SilentEmailConfigStore
import com.officialmelock.sunglasses.ui.bookmarks.BookmarksScreen
import com.officialmelock.sunglasses.ui.browser.BrowserScreen
import com.officialmelock.sunglasses.ui.components.FloatingPanicButton
import com.officialmelock.sunglasses.ui.exif.ExifCleanerScreen
import com.officialmelock.sunglasses.ui.ghostcam.GhostCamScreen
import com.officialmelock.sunglasses.ui.health.SystemHealthScreen
import com.officialmelock.sunglasses.ui.linkcheck.LinkCheckerScreen
import com.officialmelock.sunglasses.ui.lock.LockScreen
import com.officialmelock.sunglasses.ui.modules.ModulesScreen
import com.officialmelock.sunglasses.ui.network.NetworkAnonymityScreen
import com.officialmelock.sunglasses.ui.notes.SecureNotesScreen
import com.officialmelock.sunglasses.ui.scanner.WifiCameraScannerScreen
import com.officialmelock.sunglasses.ui.settings.SettingsScreen
import com.officialmelock.sunglasses.ui.theme.CyberCyan
import com.officialmelock.sunglasses.ui.theme.ObsidianBackground
import com.officialmelock.sunglasses.ui.theme.ObsidianSurface
import com.officialmelock.sunglasses.ui.theme.ObsidianSurfaceVariant
import com.officialmelock.sunglasses.ui.theme.TextMuted
import com.officialmelock.sunglasses.ui.tracker.BluetoothTrackerScreen
import com.officialmelock.sunglasses.ui.vault.VaultScreen
import com.officialmelock.sunglasses.vault.VaultRepository
import kotlinx.coroutines.launch

enum class SunglassesTab(val labelDe: String, val labelEn: String, val icon: ImageVector) {
    MODULES("Module", "Modules", Icons.Default.GridView),
    BROWSER("Browser", "Browser", Icons.Default.Public),
    VAULT("Vault", "Vault", Icons.Default.EnhancedEncryption),
    BOOKMARKS("Links", "Links", Icons.Default.Bookmark),
    SETTINGS("Optionen", "Settings", Icons.Default.Settings);

    @Composable
    fun localizedLabel(): String = tr(labelDe, labelEn)
}

private enum class ActiveSubModule {
    NONE,
    SYSTEM_HEALTH,
    NETWORK_ANONYMITY,
    EXIF_CLEANER,
    GHOST_CAM,
    PHISHING_CHECKER,
    SECURE_NOTES,
    BLUETOOTH_TRACKER_SCANNER,
    WIFI_CAMERA_SCANNER
}

@Composable
fun SunglassesApp(
    isUnlocked: Boolean,
    isDecoyMode: Boolean,
    authManager: AuthManager,
    adBlocker: AdBlockerEngine,
    securityPreferences: SecurityPreferences,
    bookmarkRepository: BookmarkRepository,
    vaultRepository: VaultRepository,
    notesRepository: SecureNotesRepository,
    intruderAlertStore: IntruderAlertStore,
    silentEmailConfigStore: SilentEmailConfigStore,
    browserTabStore: BrowserTabStore,
    onUnlocked: (isDecoyMode: Boolean) -> Unit,
    onManualLock: () -> Unit,
    onQuickSwitchTriggered: () -> Unit,
    onActiveWebViewChanged: (WebView?) -> Unit
) {
    val settings by securityPreferences.settings.collectAsState()
    val activeLang = AppI18n.resolveLang(settings.appLanguage)
    SideEffect {
        AppI18n.setActiveLang(activeLang)
    }

    CompositionLocalProvider(LocalAppLang provides activeLang) {
        if (!isUnlocked) {
            // Strict lock gate: no module, browser, vault, bookmark, or settings composable is mounted while locked
            LockScreen(
                authManager = authManager,
                securityPreferences = securityPreferences,
                vaultRepository = vaultRepository,
                intruderAlertStore = intruderAlertStore,
                silentEmailConfigStore = silentEmailConfigStore,
                onUnlocked = onUnlocked
            )
            return@CompositionLocalProvider
        }

        // Start on the Module Hub list (NOT straight into the browser!)
    var selectedTab by remember(isDecoyMode) { mutableStateOf(SunglassesTab.MODULES) }
    var activeSubModule by remember(isDecoyMode) { mutableStateOf(ActiveSubModule.NONE) }
    var hasOpenedBrowserInSession by remember(isDecoyMode) { mutableStateOf(false) }
    var pendingBrowserUrl by remember(isDecoyMode) { mutableStateOf<String?>(null) }
    var isMediaFullscreen by remember(isDecoyMode) { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun showMessage(msg: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun openModule(moduleId: ModuleId) {
        when (moduleId) {
            ModuleId.SECURE_BROWSER -> {
                hasOpenedBrowserInSession = true
                activeSubModule = ActiveSubModule.NONE
                selectedTab = SunglassesTab.BROWSER
            }
            ModuleId.SYSTEM_HEALTH_CHECK -> {
                selectedTab = SunglassesTab.MODULES
                activeSubModule = ActiveSubModule.SYSTEM_HEALTH
            }
            ModuleId.NETWORK_ANONYMITY_CHECK -> {
                selectedTab = SunglassesTab.MODULES
                activeSubModule = ActiveSubModule.NETWORK_ANONYMITY
            }
            ModuleId.ENCRYPTED_VAULT -> {
                activeSubModule = ActiveSubModule.NONE
                selectedTab = SunglassesTab.VAULT
            }
            ModuleId.EXIF_CLEANER -> {
                selectedTab = SunglassesTab.MODULES
                activeSubModule = ActiveSubModule.EXIF_CLEANER
            }
            ModuleId.GHOST_CAM -> {
                selectedTab = SunglassesTab.MODULES
                activeSubModule = ActiveSubModule.GHOST_CAM
            }
            ModuleId.PHISHING_CHECKER -> {
                selectedTab = SunglassesTab.MODULES
                activeSubModule = ActiveSubModule.PHISHING_CHECKER
            }
            ModuleId.SECURE_NOTES -> {
                selectedTab = SunglassesTab.MODULES
                activeSubModule = ActiveSubModule.SECURE_NOTES
            }
            ModuleId.BLUETOOTH_TRACKER_SCANNER -> {
                selectedTab = SunglassesTab.MODULES
                activeSubModule = ActiveSubModule.BLUETOOTH_TRACKER_SCANNER
            }
            ModuleId.WIFI_CAMERA_SCANNER -> {
                selectedTab = SunglassesTab.MODULES
                activeSubModule = ActiveSubModule.WIFI_CAMERA_SCANNER
            }
        }
    }

    fun openUrlInSecureBrowser(url: String) {
        hasOpenedBrowserInSession = true
        pendingBrowserUrl = url
        activeSubModule = ActiveSubModule.NONE
        selectedTab = SunglassesTab.BROWSER
    }

    // Back from sub-module or secondary tab cleanly returns to the Module Hub
    BackHandler(enabled = activeSubModule != ActiveSubModule.NONE || selectedTab != SunglassesTab.MODULES) {
        if (activeSubModule != ActiveSubModule.NONE) {
            activeSubModule = ActiveSubModule.NONE
        } else {
            selectedTab = SunglassesTab.MODULES
        }
    }

    val hideBottomBar = isMediaFullscreen ||
        (selectedTab == SunglassesTab.MODULES && activeSubModule == ActiveSubModule.GHOST_CAM)

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBackground)) {
        Scaffold(
            containerColor = ObsidianBackground,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!hideBottomBar) {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        tonalElevation = 0.dp
                    ) {
                        SunglassesTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            val tabLabel = tab.localizedLabel()
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (tab == SunglassesTab.MODULES) {
                                        activeSubModule = ActiveSubModule.NONE
                                    }
                                    if (tab == SunglassesTab.BROWSER) {
                                        hasOpenedBrowserInSession = true
                                    }
                                    selectedTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tabLabel
                                    )
                                },
                                label = { Text(tabLabel) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CyberCyan,
                                    selectedTextColor = CyberCyan,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted,
                                    indicatorColor = ObsidianSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Only mount WebView once the user actually opens Modul 01 (Secure Browser)
                if (hasOpenedBrowserInSession) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        BrowserScreen(
                            isVisible = selectedTab == SunglassesTab.BROWSER && activeSubModule == ActiveSubModule.NONE,
                            adBlocker = adBlocker,
                            securityPreferences = securityPreferences,
                            bookmarkRepository = bookmarkRepository,
                            vaultRepository = vaultRepository,
                            browserTabStore = browserTabStore,
                            isDecoyMode = isDecoyMode,
                            pendingUrlToLoad = pendingBrowserUrl,
                            onPendingUrlConsumed = { pendingBrowserUrl = null },
                            onWebViewReady = onActiveWebViewChanged,
                            onFullscreenChanged = { isMediaFullscreen = it },
                            onOpenVault = {
                                activeSubModule = ActiveSubModule.NONE
                                selectedTab = SunglassesTab.VAULT
                            },
                            onQuickSwitchTriggered = onQuickSwitchTriggered,
                            onShowMessage = ::showMessage
                        )
                    }
                }

                if (selectedTab != SunglassesTab.BROWSER) {
                    Box(modifier = Modifier.fillMaxSize().background(ObsidianBackground)) {
                        when (selectedTab) {
                            SunglassesTab.MODULES -> when (activeSubModule) {
                                ActiveSubModule.NONE -> ModulesScreen(
                                    adBlocker = adBlocker,
                                    bookmarkRepository = bookmarkRepository,
                                    vaultRepository = vaultRepository,
                                    notesRepository = notesRepository,
                                    intruderAlertStore = intruderAlertStore,
                                    securityPreferences = securityPreferences,
                                    isDecoyMode = isDecoyMode,
                                    onOpenModule = ::openModule,
                                    onOpenBookmarks = { selectedTab = SunglassesTab.BOOKMARKS },
                                    onOpenSettings = { selectedTab = SunglassesTab.SETTINGS },
                                    onManualLock = onManualLock,
                                    onQuickSwitchTriggered = onQuickSwitchTriggered,
                                    onShowMessage = ::showMessage
                                )

                                ActiveSubModule.SYSTEM_HEALTH -> SystemHealthScreen(
                                    securityPreferences = securityPreferences,
                                    onBack = { activeSubModule = ActiveSubModule.NONE },
                                    onQuickSwitchTriggered = onQuickSwitchTriggered,
                                    onShowMessage = ::showMessage
                                )

                                ActiveSubModule.NETWORK_ANONYMITY -> NetworkAnonymityScreen(
                                    securityPreferences = securityPreferences,
                                    onBack = { activeSubModule = ActiveSubModule.NONE },
                                    onQuickSwitchTriggered = onQuickSwitchTriggered,
                                    onShowMessage = ::showMessage
                                )

                                ActiveSubModule.EXIF_CLEANER -> ExifCleanerScreen(
                                    vaultRepository = vaultRepository,
                                    isDecoyMode = isDecoyMode,
                                    onBack = { activeSubModule = ActiveSubModule.NONE },
                                    onQuickSwitchTriggered = onQuickSwitchTriggered,
                                    onShowMessage = ::showMessage
                                )

                                ActiveSubModule.GHOST_CAM -> GhostCamScreen(
                                    vaultRepository = vaultRepository,
                                    isDecoyMode = isDecoyMode,
                                    onBack = { activeSubModule = ActiveSubModule.NONE },
                                    onOpenVault = {
                                        activeSubModule = ActiveSubModule.NONE
                                        selectedTab = SunglassesTab.VAULT
                                    },
                                    onQuickSwitchTriggered = onQuickSwitchTriggered,
                                    onShowMessage = ::showMessage
                                )

                                ActiveSubModule.PHISHING_CHECKER -> LinkCheckerScreen(
                                    adBlocker = adBlocker,
                                    onBack = { activeSubModule = ActiveSubModule.NONE },
                                    onOpenInSecureBrowser = ::openUrlInSecureBrowser,
                                    onQuickSwitchTriggered = onQuickSwitchTriggered,
                                    onShowMessage = ::showMessage
                                )

                                ActiveSubModule.SECURE_NOTES -> SecureNotesScreen(
                                    notesRepository = notesRepository,
                                    isDecoyMode = isDecoyMode,
                                    onBack = { activeSubModule = ActiveSubModule.NONE },
                                    onQuickSwitchTriggered = onQuickSwitchTriggered,
                                    onShowMessage = ::showMessage
                                )

                                ActiveSubModule.BLUETOOTH_TRACKER_SCANNER -> BluetoothTrackerScreen(
                                    securityPreferences = securityPreferences,
                                    onBack = { activeSubModule = ActiveSubModule.NONE },
                                    onQuickSwitchTriggered = onQuickSwitchTriggered,
                                    onShowMessage = ::showMessage
                                )

                                ActiveSubModule.WIFI_CAMERA_SCANNER -> WifiCameraScannerScreen(
                                    onBack = { activeSubModule = ActiveSubModule.NONE },
                                    onQuickSwitchTriggered = onQuickSwitchTriggered,
                                    onShowMessage = ::showMessage
                                )
                            }

                            SunglassesTab.VAULT -> VaultScreen(
                                vaultRepository = vaultRepository,
                                isDecoyMode = isDecoyMode,
                                showBackButton = true,
                                onBack = { selectedTab = SunglassesTab.MODULES },
                                onQuickSwitchTriggered = onQuickSwitchTriggered,
                                onViewerFullscreenChanged = { isMediaFullscreen = it },
                                onShowMessage = ::showMessage
                            )

                            SunglassesTab.BOOKMARKS -> BookmarksScreen(
                                bookmarkRepository = bookmarkRepository,
                                isDecoyMode = isDecoyMode,
                                onOpenUrl = ::openUrlInSecureBrowser,
                                onQuickSwitchTriggered = onQuickSwitchTriggered,
                                onShowMessage = ::showMessage
                            )

                            SunglassesTab.SETTINGS -> SettingsScreen(
                                authManager = authManager,
                                securityPreferences = securityPreferences,
                                bookmarkRepository = bookmarkRepository,
                                vaultRepository = vaultRepository,
                                notesRepository = notesRepository,
                                silentEmailConfigStore = silentEmailConfigStore,
                                isDecoyMode = isDecoyMode,
                                onQuickSwitchTriggered = onQuickSwitchTriggered,
                                onManualLock = onManualLock,
                                onShowMessage = ::showMessage
                            )

                            SunglassesTab.BROWSER -> Unit
                        }
                    }
                }
            }
        }

        // Always-reachable floating draggable Quick-Switch escape pill
        // Positioned well above the Browser controls bar (Download / Tabs / Wipe) so nothing is obscured
        if (settings.floatingPanicButtonEnabled && activeSubModule != ActiveSubModule.GHOST_CAM) {
            val panicBottomPadding = when {
                isMediaFullscreen -> 28.dp
                selectedTab == SunglassesTab.BROWSER -> 228.dp
                else -> 112.dp
            }
            FloatingPanicButton(
                onTriggerSwitch = onQuickSwitchTriggered,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 12.dp, bottom = panicBottomPadding)
            )
        }
    }
    }
}
