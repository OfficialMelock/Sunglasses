// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.ui.network

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.officialmelock.sunglasses.network.InstalledTunnelStatus
import com.officialmelock.sunglasses.network.NetworkAnonymityInspector
import com.officialmelock.sunglasses.network.OrbotProxyEndpoint
import com.officialmelock.sunglasses.network.TorVpnAssistant
import com.officialmelock.sunglasses.security.SecurityPreferences
import com.officialmelock.sunglasses.security.SystemDialogGuard
import com.officialmelock.sunglasses.ui.theme.AmberWarning
import com.officialmelock.sunglasses.ui.theme.CyberCyan
import com.officialmelock.sunglasses.ui.theme.ObsidianBackground
import com.officialmelock.sunglasses.ui.theme.ObsidianBorder
import com.officialmelock.sunglasses.ui.theme.ObsidianCard
import com.officialmelock.sunglasses.ui.theme.ObsidianSurface
import com.officialmelock.sunglasses.ui.theme.PanicCrimson
import com.officialmelock.sunglasses.ui.theme.ShieldEmerald
import com.officialmelock.sunglasses.ui.theme.TextMuted
import com.officialmelock.sunglasses.ui.theme.TextPrimary
import com.officialmelock.sunglasses.ui.theme.TextSecondary
import com.officialmelock.sunglasses.vpn.SunglassesAdBlockVpnService
import com.officialmelock.sunglasses.vpn.VpnShieldController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun NetworkAnonymityScreen(
    securityPreferences: SecurityPreferences,
    onBack: () -> Unit,
    onQuickSwitchTriggered: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val inspector = remember(context) { NetworkAnonymityInspector(context) }
    val settings by securityPreferences.settings.collectAsState()
    val vpnState by VpnShieldController.state.collectAsState()

    var status by remember { mutableStateOf(inspector.inspectLocalNetwork()) }
    var orbotEndpoint by remember { mutableStateOf<OrbotProxyEndpoint?>(null) }
    var providers by remember {
        mutableStateOf(TorVpnAssistant.inspectProviders(context, null, status.isExternalVpnActive))
    }
    var publicIp by remember { mutableStateOf<String?>(null) }
    var publicIpError by remember { mutableStateOf<String?>(null) }
    var isCheckingIp by remember { mutableStateOf(false) }
    var showExpertDetails by remember { mutableStateOf(false) }

    fun refreshAll() {
        val local = inspector.inspectLocalNetwork()
        status = local
        scope.launch {
            val detectedOrbot = withContext(Dispatchers.IO) {
                TorVpnAssistant.detectActiveOrbotEndpoint()
            }
            orbotEndpoint = detectedOrbot
            providers = TorVpnAssistant.inspectProviders(context, detectedOrbot, local.isExternalVpnActive)

            // Keep Browser Tor-Proxy strictly synchronized with actual Orbot reachability (zero stale/contradictory state)
            if (settings.browserTorProxyEnabled && detectedOrbot != null) {
                TorVpnAssistant.applyBrowserTorProxy(true, detectedOrbot)
            } else if (settings.browserTorProxyEnabled && detectedOrbot == null) {
                TorVpnAssistant.applyBrowserTorProxy(false)
                securityPreferences.update { it.copy(browserTorProxyEnabled = false) }
            }
        }
    }

    // Always live-refresh when returning from Orbot, VPN app, or Android Settings!
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshAll()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(vpnState.isRunning) {
        refreshAll()
        delay(450L)
        refreshAll()
    }

    var vpnDialogLaunchedAtMs by remember { mutableLongStateOf(0L) }
    var vpnBlockedByAlwaysOnHint by remember { mutableStateOf(false) }
    var showExternalVpnSwitchDialog by remember { mutableStateOf(false) }

    // Android VpnService system consent launcher for 1-Click SUPER-SCHUTZ
    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        SystemDialogGuard.clear()
        val elapsedMs = System.currentTimeMillis() - vpnDialogLaunchedAtMs
        if (result.resultCode == Activity.RESULT_OK || VpnService.prepare(context) == null) {
            vpnBlockedByAlwaysOnHint = false
            SunglassesAdBlockVpnService.startService(context)
            onShowMessage("SUPER-SCHUTZ aktiviert: Werbung & Spam-Weiterleitungen werden jetzt systemweit blockiert!")
        } else if (elapsedMs < 900L) {
            // Android silently auto-canceled the consent dialog -> another app has "Always-On VPN" enabled!
            vpnBlockedByAlwaysOnHint = true
            onShowMessage("Android blockiert den VPN-Wechsel – bitte 'Immer aktives VPN' bei der anderen VPN-App (z. B. Orbot) deaktivieren.")
        } else {
            vpnBlockedByAlwaysOnHint = false
            onShowMessage("VPN-Berechtigung wurde abgelehnt.")
        }
    }

    val isSuperShieldActive = vpnState.isRunning || (status.isExternalVpnActive && status.isPrivateDnsActive)
    val isBrowserTorActive = settings.browserTorProxyEnabled && orbotEndpoint != null

    fun startSunglassesVpnFlow() {
        vpnBlockedByAlwaysOnHint = false
        // 1. Harden all in-app browser & anti-redirect settings immediately
        securityPreferences.update {
            it.copy(
                adBlockEnabled = true,
                autoLockOnBackground = true,
                wipeTracesOnLock = true
            )
        }

        // 2. Automatically hook Tor proxy for Sunglasses Browser if Orbot local proxy is running (:8118 or :9050)
        scope.launch {
            val detected = withContext(Dispatchers.IO) { TorVpnAssistant.detectActiveOrbotEndpoint() }
            orbotEndpoint = detected
            if (detected != null && TorVpnAssistant.isWebViewProxyOverrideSupported()) {
                TorVpnAssistant.applyBrowserTorProxy(true, detected) { ok ->
                    if (ok) {
                        securityPreferences.update { it.copy(browserTorProxyEnabled = true) }
                    }
                }
            }
        }

        // 3. Start system-wide Ad & Spam-Redirect DNS Shield VPN
        val prepareIntent = try {
            VpnService.prepare(context)
        } catch (_: Exception) {
            vpnBlockedByAlwaysOnHint = true
            onShowMessage("VPN-Anfrage von Android blockiert – prüfe die Android-VPN-Einstellungen.")
            return
        }
        if (prepareIntent != null) {
            SystemDialogGuard.allowTransientSystemDialog(durationMs = 30_000L)
            vpnDialogLaunchedAtMs = System.currentTimeMillis()
            try {
                vpnPermissionLauncher.launch(prepareIntent)
            } catch (_: Exception) {
                SystemDialogGuard.clear()
                vpnBlockedByAlwaysOnHint = true
                onShowMessage("VPN-Dialog konnte nicht geöffnet werden – prüfe Android-VPN-Einstellungen.")
            }
        } else {
            SunglassesAdBlockVpnService.startService(context)
            val torSuffix = if (orbotEndpoint != null) " + Tor-Browser-Proxy aktiv!" else "!"
            onShowMessage("SUPER-SCHUTZ aktiviert: Systemweiter Werbe- & Spam-Blocker läuft$torSuffix")
        }
    }

    fun toggleSuperProtection() {
        if (vpnState.isRunning) {
            // Turn off Sunglasses local DNS shield & Tor proxy override
            SunglassesAdBlockVpnService.stopService(context)
            TorVpnAssistant.applyBrowserTorProxy(false)
            securityPreferences.update { it.copy(browserTorProxyEnabled = false) }
            vpnBlockedByAlwaysOnHint = false
            onShowMessage("Sunglasses SUPER-SCHUTZ wurde ausgeschaltet.")
            return
        }

        // If an external VPN (e.g. Orbot / Proton VPN) is currently active, Android doesn't let Sunglasses
        // silently kill it — offer to open Android VPN settings OR explicitly switch to Sunglasses DNS Shield!
        if (status.isExternalVpnActive) {
            showExternalVpnSwitchDialog = true
            return
        }

        startSunglassesVpnFlow()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBackground)
    ) {
        // Header
        Surface(color = ObsidianSurface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Zurück zu Modulen",
                            tint = TextPrimary
                        )
                    }
                    Column {
                        Text(
                            text = "Netzwerk & Anonymität",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "1-Klick Super-Schutz · Werbung, Spam & Tor",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberCyan
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(onClick = { refreshAll() }) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Status aktualisieren",
                            tint = CyberCyan
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(PanicCrimson)
                            .clickable { onQuickSwitchTriggered() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.FlashOn,
                            contentDescription = "Sofort-Wechsel",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // =========================================================================
            // 1. ONE-CLICK MASTER POWER BUTTON: SUPER-SCHUTZ
            // =========================================================================
            val masterAccent = if (isSuperShieldActive) ShieldEmerald else CyberCyan
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = if (isSuperShieldActive) {
                                listOf(Color(0xFF0A2E25), ObsidianCard)
                            } else {
                                listOf(Color(0xFF0F213B), ObsidianCard)
                            }
                        )
                    )
                    .border(1.5.dp, masterAccent.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .clip(CircleShape)
                        .background(masterAccent.copy(alpha = 0.16f))
                        .border(3.dp, masterAccent, CircleShape)
                        .clickable { toggleSuperProtection() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PowerSettingsNew,
                        contentDescription = "Super-Schutz ein-/ausschalten",
                        tint = masterAccent,
                        modifier = Modifier.size(48.dp)
                    )
                }

                Text(
                    text = if (vpnState.isRunning) {
                        "SUPER-SCHUTZ AKTIV"
                    } else if (status.isExternalVpnActive && status.isPrivateDnsActive) {
                        "VOLL-ANONYM AKTIV (VPN + DNS)"
                    } else {
                        "SUPER-SCHUTZ AKTIVIEREN"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = if (vpnState.isRunning) {
                        "Blockiert Werbung, Tracker & Spam-Weiterleitungen systemweit in allen Apps (${vpnState.blockedQueries} Anfragen blockiert)."
                    } else if (status.isExternalVpnActive) {
                        "Ein externes VPN (z. B. Orbot) läuft aktiv. Tippe oben, um es über Android-VPN-Einstellungen zu verwalten oder auf das Sunglasses DNS-Schild umzuschalten."
                    } else {
                        "1 Tipp startet den App-übergreifenden Werbe- & Spam-Redirect-Blocker (IPv4+IPv6), härtet den Browser und koppelt automatisch Tor (falls Orbot läuft)."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )

                // Critical Lockdown Warning if user turned on "Block connections without VPN"
                if (vpnState.isLockdownBlockingInternet) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(PanicCrimson.copy(alpha = 0.18f))
                            .border(1.dp, PanicCrimson, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Achtung: 'Verbindungen ohne VPN blockieren' ist an!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = PanicCrimson,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Schalte in Android-VPN-Einstellungen 'Verbindungen ohne VPN blockieren' AUS, damit Chrome & andere Apps Internet haben!",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary
                        )
                        OutlinedButton(
                            onClick = { openSettingsIntent(context, Settings.ACTION_VPN_SETTINGS, onShowMessage) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PanicCrimson)
                        ) {
                            Text("Android-VPN-Einstellungen öffnen", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Helpful Auto-Block Banner when Android's "Always-On VPN" (e.g. Orbot) auto-cancels VpnService.prepare()
                if (vpnBlockedByAlwaysOnHint) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(AmberWarning.copy(alpha = 0.16f))
                            .border(1.dp, AmberWarning, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Android hat die VPN-Anfrage automatisch blockiert",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AmberWarning,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Wenn bei einer anderen App (z. B. Orbot / Proton VPN) in Android 'Immer aktives VPN' eingeschaltet ist, sperrt Android den Wechsel automatisch. Deaktiviere dort 'Immer aktives VPN' und tippe danach erneut.",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary
                        )
                        OutlinedButton(
                            onClick = { openSettingsIntent(context, Settings.ACTION_VPN_SETTINGS, onShowMessage) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberWarning)
                        ) {
                            Text("Android-VPN-Einstellungen öffnen", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Clear, Contradiction-Free 3-Pillar Live Status
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ObsidianSurface)
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PillarStatusRow(
                        label = "Werbung & Spam-Domains (Alle Apps + Chrome)",
                        value = when {
                            vpnState.isRunning -> "AKTIV · Sunglasses DNS-Schild (${vpnState.blockedQueries} blockiert)"
                            status.isPrivateDnsActive -> "AKTIV · Privates DNS (${status.privateDnsServerName ?: "Auto"})"
                            else -> "AUS · Oben auf Power-Button tippen oder Privates DNS setzen"
                        },
                        isGood = vpnState.isRunning || status.isPrivateDnsActive
                    )

                    PillarStatusRow(
                        label = "Browser-Anti-Redirect & Werbeblocker",
                        value = if (settings.adBlockEnabled) {
                            "AKTIV · Blockiert Werbung & automatische Spam-Weiterleitungen"
                        } else {
                            "AUS"
                        },
                        isGood = settings.adBlockEnabled
                    )

                    PillarStatusRow(
                        label = "IP-Anonymität (Tor / Externes VPN)",
                        value = when {
                            status.isExternalVpnActive -> "AKTIV · Externer VPN-/Tor-Tunnel für alle Apps"
                            isBrowserTorActive && orbotEndpoint != null ->
                                "AKTIV · Tor-Proxy im Sunglasses Browser (${orbotEndpoint!!.displayLabel})"
                            orbotEndpoint != null ->
                                "Orbot bereit (${orbotEndpoint!!.displayLabel}) · Tippe oben auf SUPER-SCHUTZ"
                            else -> "Lokal · Für fremde IP siehe Setup unten"
                        },
                        isGood = status.isExternalVpnActive || isBrowserTorActive
                    )
                }
            }

            // =========================================================================
            // 2. BEST SETUP FOR CHROME + ALL APPS + REAL ANONYMOUS IP (ZERO CONFLICT!)
            // =========================================================================
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(ObsidianCard)
                    .border(1.dp, CyberCyan.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Dns, contentDescription = null, tint = CyberCyan)
                    Text(
                        text = "Pro-Setup: Alle Apps + Chrome werbefrei UND Tor/VPN-IP",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = "Android erlaubt immer nur 1 VPN gleichzeitig (startest du Orbot-VPN, stoppt Android das Sunglasses-VPN – und umgekehrt). Für BEIDES gleichzeitig in ALLEN Apps (auch Chrome) genügt diese einmalige 2-Schritte-Kombi:",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )

                // Step 1: Private DNS (works in Chrome & ALL apps without taking the VPN slot!)
                Text(
                    text = "1. Einmalig Android 'Privates DNS' setzen (blockiert Werbung & Spam-Weiterleitungen in Chrome & allen Apps – ohne VPN-Slot!):",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ObsidianSurface)
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp))
                        .clickable {
                            copyToClipboard(context, "dns.adguard-dns.com")
                            onShowMessage("'dns.adguard-dns.com' kopiert!")
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "dns.adguard-dns.com",
                        color = CyberCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Kopieren", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Kopieren",
                            tint = CyberCyan,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                OutlinedButton(
                    onClick = { openSettingsIntent(context, Settings.ACTION_WIRELESS_SETTINGS, onShowMessage) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Android Privates-DNS-Menü öffnen")
                }

                Text(
                    text = "2. Danach Orbot (Tor) oder Proton VPN starten → deine IP ist in ALLEN Apps anonym UND Werbung/Spam bleiben überall blockiert!",
                    style = MaterialTheme.typography.labelMedium,
                    color = ShieldEmerald,
                    fontWeight = FontWeight.Medium
                )

                Text(
                    text = "Speed-Tipp (z. B. WhatsApp-Downloads): Tor/Orbot leitet Daten über 3 verschlüsselte Server und ist deshalb langsamer. Tippe in Orbot auf 'Apps für Tor auswählen' und wähle nur Sunglasses/Browser aus – dann laden WhatsApp & andere Apps wieder mit voller Geschwindigkeit!",
                    style = MaterialTheme.typography.labelMedium,
                    color = AmberWarning
                )

                HorizontalDivider(color = ObsidianBorder)

                providers.forEach { entry ->
                    TunnelProviderRow(
                        status = entry,
                        onAction = {
                            val ok = TorVpnAssistant.launchOrInstall(context, entry)
                            if (!ok) {
                                onShowMessage("Konnte App oder Store nicht öffnen.")
                            }
                        }
                    )
                }
            }

            // =========================================================================
            // 3. COLLAPSIBLE EXPERT DIAGNOSTICS & LIVE IP CHECK
            // =========================================================================
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(ObsidianCard)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showExpertDetails = !showExpertDetails },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Public, contentDescription = null, tint = CyberCyan)
                        Text(
                            text = "IP-Prüfung & Netzwerk-Details",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Icon(
                        imageVector = if (showExpertDetails) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = TextSecondary
                    )
                }

                AnimatedVisibility(visible = showExpertDetails) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (publicIp != null) {
                            Text(
                                text = "Aktuell sichtbare IP-Adresse: $publicIp",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (status.isExternalVpnActive) ShieldEmerald else AmberWarning,
                                fontWeight = FontWeight.Bold
                            )
                        } else if (publicIpError != null) {
                            Text(
                                text = publicIpError.orEmpty(),
                                style = MaterialTheme.typography.labelMedium,
                                color = PanicCrimson
                            )
                        }

                        Button(
                            onClick = {
                                isCheckingIp = true
                                publicIpError = null
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) { inspector.fetchCurrentPublicIp() }
                                    publicIp = res.publicIp
                                    publicIpError = res.errorMessage
                                    isCheckingIp = false
                                }
                            },
                            enabled = !isCheckingIp,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberCyan,
                                contentColor = Color(0xFF041418)
                            )
                        ) {
                            if (isCheckingIp) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(0xFF041418)
                                )
                            } else {
                                Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("Meine sichtbare IP prüfen", fontWeight = FontWeight.Bold)
                        }

                        PillarStatusRow(
                            label = "Verbindung & Proxy-Check",
                            value = "${status.transportLabel} · Proxy: ${status.httpProxyConfigured ?: "Keiner (Sauber)"}",
                            isGood = status.httpProxyConfigured == null
                        )
                        PillarStatusRow(
                            label = "Lokale IPv4 / DNS",
                            value = "${status.localIpv4 ?: "–"} · DNS: ${status.activeDnsServers.take(2).joinToString().ifBlank { "–" }}",
                            isGood = true
                        )
                        PillarStatusRow(
                            label = "WLAN-MAC-Randomisierung",
                            value = if (status.macRandomizationSupported) "Systemseitig unterstützt" else "Älteres Android",
                            isGood = status.macRandomizationSupported
                        )

                        if (vpnState.recentBlockedDomains.isNotEmpty()) {
                            Text(
                                text = "Zuletzt blockierte Werbe-/Spam-Domains:",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                            vpnState.recentBlockedDomains.take(6).forEach { domain ->
                                Text(
                                    text = "✕ $domain",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PanicCrimson
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { openSettingsIntent(context, Settings.ACTION_VPN_SETTINGS, onShowMessage) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.VpnKey, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("VPN")
                            }
                            OutlinedButton(
                                onClick = { openSettingsIntent(context, Settings.ACTION_WIFI_SETTINGS, onShowMessage) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("WLAN / MAC")
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(76.dp))
        }
    }

    if (showExternalVpnSwitchDialog) {
        AlertDialog(
            onDismissRequest = { showExternalVpnSwitchDialog = false },
            containerColor = ObsidianSurface,
            title = {
                Text(
                    text = "Externes VPN (z. B. Orbot) aktiv",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Android erlaubt Sunglasses aus Sicherheitsgründen nicht, das VPN einer anderen App (z. B. Orbot oder Proton VPN) direkt auszuschalten.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Text(
                        text = "Du kannst das externe VPN über die Android-VPN-Einstellungen trennen (und dort ggf. 'Immer aktives VPN' ausschalten) oder direkt auf das lokale Sunglasses DNS-Schild umschalten.",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = {
                            showExternalVpnSwitchDialog = false
                            openSettingsIntent(context, Settings.ACTION_VPN_SETTINGS, onShowMessage)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberCyan,
                            contentColor = Color(0xFF041418)
                        )
                    ) {
                        Text("Android-VPN-Einstellungen öffnen", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            showExternalVpnSwitchDialog = false
                            startSunglassesVpnFlow()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Auf Sunglasses DNS-Schild umschalten", color = ShieldEmerald, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showExternalVpnSwitchDialog = false }) {
                    Text("Abbrechen", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun PillarStatusRow(label: String, value: String, isGood: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (isGood) Icons.Default.CheckCircle else Icons.Default.Warning,
            contentDescription = null,
            tint = if (isGood) ShieldEmerald else AmberWarning,
            modifier = Modifier.padding(top = 2.dp).size(16.dp)
        )
        Column {
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = TextMuted)
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun TunnelProviderRow(
    status: InstalledTunnelStatus,
    onAction: () -> Unit
) {
    val provider = status.provider
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ObsidianSurface)
            .border(
                1.dp,
                when {
                    status.isActiveNow -> ShieldEmerald
                    status.isInstalled -> CyberCyan.copy(alpha = 0.45f)
                    else -> ObsidianBorder
                },
                RoundedCornerShape(12.dp)
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (status.isActiveNow) Icons.Default.Shield else Icons.Default.Security,
                    contentDescription = null,
                    tint = if (status.isActiveNow) ShieldEmerald else CyberCyan,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = provider.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (status.isActiveNow) "Aktiv verbunden ✓" else provider.badge,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (status.isActiveNow) ShieldEmerald else CyberCyan
                    )
                }
            }

            Button(
                onClick = onAction,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = when {
                        status.isActiveNow -> ShieldEmerald
                        status.isInstalled -> CyberCyan
                        else -> ObsidianCard
                    },
                    contentColor = if (status.isInstalled) Color(0xFF041418) else CyberCyan
                )
            ) {
                Text(
                    text = when {
                        status.isActiveNow -> "Aktiv ✓"
                        status.isInstalled -> "Öffnen"
                        else -> "Installieren"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Text(
            text = provider.description,
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary
        )
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText("DNS", text))
}

private fun openSettingsIntent(context: Context, action: String, onError: (String) -> Unit) {
    try {
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        try {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            onError("Einstellungen konnten nicht geöffnet werden.")
        }
    }
}
