// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.ui.health

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.officialmelock.sunglasses.browser.BrowserPrivacyWiper
import com.officialmelock.sunglasses.health.AutoFixPlanBuilder
import com.officialmelock.sunglasses.health.CheckSeverity
import com.officialmelock.sunglasses.health.HealthCheckFinding
import com.officialmelock.sunglasses.health.RecentInstalledApp
import com.officialmelock.sunglasses.health.RemediationAction
import com.officialmelock.sunglasses.health.SuspiciousAppFinding
import com.officialmelock.sunglasses.health.SystemHealthReport
import com.officialmelock.sunglasses.health.SystemHealthScanner
import com.officialmelock.sunglasses.i18n.AppI18n
import com.officialmelock.sunglasses.i18n.LocalAppLang
import com.officialmelock.sunglasses.i18n.tr
import com.officialmelock.sunglasses.i18n.trNonCompose
import com.officialmelock.sunglasses.network.TorVpnAssistant
import com.officialmelock.sunglasses.security.SecurityPreferences
import com.officialmelock.sunglasses.ui.theme.AmberWarning
import com.officialmelock.sunglasses.ui.theme.CyberCyan
import com.officialmelock.sunglasses.ui.theme.ElectricBlue
import com.officialmelock.sunglasses.ui.theme.ObsidianBackground
import com.officialmelock.sunglasses.ui.theme.ObsidianBorder
import com.officialmelock.sunglasses.ui.theme.ObsidianCard
import com.officialmelock.sunglasses.ui.theme.ObsidianSurface
import com.officialmelock.sunglasses.ui.theme.PanicCrimson
import com.officialmelock.sunglasses.ui.theme.ShieldEmerald
import com.officialmelock.sunglasses.ui.theme.TextMuted
import com.officialmelock.sunglasses.ui.theme.TextPrimary
import com.officialmelock.sunglasses.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SystemHealthScreen(
    securityPreferences: SecurityPreferences,
    onBack: () -> Unit,
    onQuickSwitchTriggered: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val lang = LocalAppLang.current
    val scanner = remember(context) { SystemHealthScanner(context) }
    val settings by securityPreferences.settings.collectAsState()

    var report by remember { mutableStateOf<SystemHealthReport?>(null) }
    var isScanning by remember { mutableStateOf(true) }
    var showSignatureInspector by remember { mutableStateOf(false) }
    var showAutoFixSheet by remember { mutableStateOf(false) }
    var autoHardeningDone by remember { mutableStateOf(false) }
    var awaitingRemediationReturn by remember { mutableStateOf(false) }

    fun triggerScan(trustedOverride: Set<String> = settings.trustedPackages) {
        isScanning = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { scanner.runFullScan(trustedOverride) }
            report = result
            isScanning = false
        }
    }

    fun runAutomaticHardening() {
        securityPreferences.update {
            it.copy(
                adBlockEnabled = true,
                autoLockOnBackground = true,
                wipeTracesOnLock = true
            )
        }
        BrowserPrivacyWiper.wipeAllBrowsingTraces(context)
        scope.launch {
            if (settings.browserTorProxyEnabled) {
                val reachable = withContext(Dispatchers.IO) { TorVpnAssistant.isOrbotLocalProxyReachable() }
                if (!reachable) {
                    TorVpnAssistant.applyBrowserTorProxy(false)
                    securityPreferences.update { it.copy(browserTorProxyEnabled = false) }
                }
            }
            autoHardeningDone = true
            onShowMessage(
                trNonCompose(
                    "Sofort-Härtung aktiv: Werbeblocker, Auto-Lock & Auto-Wipe eingeschaltet, alle Spuren gelöscht.",
                    "Instant hardening active: Ad-Blocker, Auto-Lock & Auto-Wipe enabled; all traces cleared."
                )
            )
        }
    }

    // Automatically re-scan when returning from Android Uninstall Dialog or System Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && awaitingRemediationReturn) {
                awaitingRemediationReturn = false
                triggerScan()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(lang) {
        triggerScan()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBackground)
    ) {
        // Top Header with Back + Re-scan + Instant Quick-Switch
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
                            contentDescription = tr("Zurück zu Modulen", "Back to modules"),
                            tint = TextPrimary
                        )
                    }
                    Column {
                        Text(
                            text = "System Health & Backdoor Check",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = tr(
                                "Tiefen-Scan · Persistenz, System & Dropper",
                                "Deep Scan · Persistence, System & Droppers"
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberCyan
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { if (!isScanning) triggerScan() },
                        enabled = !isScanning
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = tr("Erneut scannen", "Scan again"),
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
                            contentDescription = tr("Sofort-Wechsel", "Instant Quick-Switch"),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        if (isScanning && report == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator(color = CyberCyan)
                    Text(
                        text = tr(
                            "Prüfe ADB, System-Updates, Keylogger, Listener, Root & Apps...",
                            "Checking ADB, system updates, keyloggers, listeners, root & apps..."
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
            return
        }

        val currentReport = report ?: return

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (isScanning) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = CyberCyan,
                    trackColor = ObsidianCard
                )
            }

            // Score Summary Card
            val scoreColor = severityColor(currentReport.overallSeverity)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(ObsidianCard)
                    .border(1.dp, scoreColor.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(scoreColor.copy(alpha = 0.16f))
                            .border(2.dp, scoreColor, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${currentReport.score}",
                            style = MaterialTheme.typography.titleMedium,
                            color = scoreColor,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (currentReport.overallSeverity) {
                                CheckSeverity.OK -> tr("System & Persistenz sauber", "System & Persistence Clean")
                                CheckSeverity.INFO -> tr("Weitgehend sicher", "Mostly Secure")
                                CheckSeverity.WARNING -> tr("Hinweise prüfen", "Review Notices")
                                CheckSeverity.CRITICAL -> tr("Kritische Risiken erkannt!", "Critical Risks Detected!")
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = tr(
                                "${currentReport.totalUserAppsScanned} Benutzer-Apps · ${currentReport.totalSystemAppsAudited} System-Pakete · ${currentReport.findings.size} Prüfungen",
                                "${currentReport.totalUserAppsScanned} user apps · ${currentReport.totalSystemAppsAudited} system packages · ${currentReport.findings.size} checks"
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { currentReport.score / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(6.dp)),
                    color = scoreColor,
                    trackColor = ObsidianBackground
                )

                val actionableCount = remember(currentReport, settings) {
                    AutoFixPlanBuilder.countActionableIssues(currentReport, settings)
                }

                Button(
                    onClick = { showAutoFixSheet = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (actionableCount > 0) PanicCrimson else ShieldEmerald,
                        contentColor = if (actionableCount > 0) Color.White else Color(0xFF041B12)
                    )
                ) {
                    Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = if (actionableCount > 0) {
                            tr(
                                "Auto-Fix Assistent ($actionableCount Problem${if (actionableCount == 1) "" else "e"} beheben)",
                                "Auto-Fix Assistant (Fix $actionableCount issue${if (actionableCount == 1) "" else "s"})"
                            )
                        } else {
                            tr("Auto-Fix & Sofort-Härtung", "Auto-Fix & Instant Hardening")
                        },
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = { triggerScan() },
                    enabled = !isScanning,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.HealthAndSafety, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(tr("Tiefen-Scan erneut ausführen", "Run Deep Scan Again"), fontWeight = FontWeight.SemiBold)
                }
            }

            // Sub-view switcher: Security Scan vs. Interactive checkSignatures Certificate Inspector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !showSignatureInspector,
                    onClick = { showSignatureInspector = false },
                    label = { Text(tr("Sicherheits-Scan", "Security Scan")) },
                    modifier = Modifier.weight(1f),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyberCyan.copy(alpha = 0.2f),
                        selectedLabelColor = CyberCyan,
                        containerColor = ObsidianCard,
                        labelColor = TextSecondary
                    )
                )
                FilterChip(
                    selected = showSignatureInspector,
                    onClick = { showSignatureInspector = true },
                    label = {
                        Text(
                            tr(
                                "Signatur-Prüfer (${currentReport.signatureReports.size})",
                                "Signature Inspector (${currentReport.signatureReports.size})"
                            )
                        )
                    },
                    modifier = Modifier.weight(1f),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyberCyan.copy(alpha = 0.2f),
                        selectedLabelColor = CyberCyan,
                        containerColor = ObsidianCard,
                        labelColor = TextSecondary
                    )
                )
            }

            if (showSignatureInspector) {
                SignatureInspectorSection(
                    reports = currentReport.signatureReports,
                    onOpenAppDetails = { pkg ->
                        openSystemAction(
                            context = context,
                            action = RemediationAction.OPEN_APP_DETAILS,
                            targetPackage = pkg,
                            onError = onShowMessage
                        )
                    },
                    onShowMessage = onShowMessage
                )
                Spacer(modifier = Modifier.height(76.dp))
                return@Column
            }

            // Suspicious Apps Section (if any found)
            if (currentReport.suspiciousApps.isNotEmpty()) {
                Text(
                    text = tr(
                        "Auffällige Apps / Backdoor-Indikatoren (${currentReport.suspiciousApps.size})",
                        "Suspicious Apps / Backdoor Indicators (${currentReport.suspiciousApps.size})"
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = PanicCrimson,
                    fontWeight = FontWeight.Bold
                )

                currentReport.suspiciousApps.forEach { app ->
                    SuspiciousAppCard(
                        app = app,
                        onDirectUninstall = {
                            awaitingRemediationReturn = true
                            launchDirectUninstall(context, app.packageName, onShowMessage)
                        },
                        onTrustApp = {
                            val updatedTrusted = settings.trustedPackages + app.packageName
                            securityPreferences.update { it.copy(trustedPackages = updatedTrusted) }
                            onShowMessage(
                                trNonCompose(
                                    "'${app.appName}' zur Vertrauensliste hinzugefügt.",
                                    "Added '${app.appName}' to trusted list."
                                )
                            )
                            triggerScan(updatedTrusted)
                        },
                        onInspectApp = {
                            awaitingRemediationReturn = true
                            openSystemAction(
                                context = context,
                                action = RemediationAction.OPEN_APP_DETAILS,
                                targetPackage = app.packageName,
                                onError = onShowMessage
                            )
                        }
                    )
                }
            }

            // Recently Installed Apps Timeline (Last 14 Days — Dropper Check)
            if (currentReport.recentInstalledApps.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.History, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(20.dp))
                    Text(
                        text = tr(
                            "Kürzlich installiert (14 Tage) · Dropper-Check",
                            "Recently Installed (14 Days) · Dropper Check"
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }

                currentReport.recentInstalledApps.take(10).forEach { recent ->
                    RecentAppCard(
                        app = recent,
                        onInspect = {
                            openSystemAction(
                                context = context,
                                action = RemediationAction.OPEN_APP_DETAILS,
                                targetPackage = recent.packageName,
                                onError = onShowMessage
                            )
                        }
                    )
                }
            }

            // System Audit Findings
            Text(
                text = tr(
                    "Erweiterte System- & Persistenz-Prüfungen",
                    "Advanced System & Persistence Checks"
                ),
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )

            currentReport.findings.forEach { finding ->
                FindingCard(
                    finding = finding,
                    onRemediation = {
                        awaitingRemediationReturn = true
                        openSystemAction(
                            context = context,
                            action = finding.remediationAction,
                            targetPackage = finding.targetPackage,
                            onError = onShowMessage
                        )
                    }
                )
            }

            // Honest Sandbox Capability Note
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ObsidianSurface)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = tr(
                        "Hinweis zu Deinstallation & System-Verlagerung",
                        "Note on Uninstall & System Persistence"
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = CyberCyan,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = tr(
                        "Auf einem nicht-gerooteten Android-Gerät sind Systempartitionen schreibgeschützt (Verified Boot / dm-verity). Deinstallierte Benutzer-Apps werden samt ihren Daten entfernt und können sich nicht selbst ins System verschieben. Prüfe dennoch alle obigen Persistenz-Kanäle (Bedienungshilfen, Benachrichtigungs-Zugriff, Tastaturen, Zertifikate, kürzlich installierte Dropper-Apps) und ändere bei echtem Spyware-Verdacht wichtige Passwörter.",
                        "On a non-rooted Android device, system partitions are read-only (Verified Boot / dm-verity). Uninstalled user apps are removed along with their data and cannot move themselves into the system partition. Still verify all persistence channels above (Accessibility, Notification access, keyboards, certificates, recent dropper apps) and rotate important passwords if spyware is suspected."
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted
                )
            }

            Spacer(modifier = Modifier.height(76.dp))
        }
    }

    val activeReport = report
    if (showAutoFixSheet && activeReport != null) {
        val fixSteps = remember(activeReport, settings, lang) {
            AutoFixPlanBuilder.buildPlan(activeReport, settings)
        }
        AutoFixAssistantSheet(
            score = activeReport.score,
            steps = fixSteps,
            autoHardeningDone = autoHardeningDone,
            isRescanning = isScanning,
            onRunAutoHardening = { runAutomaticHardening() },
            onRequestUninstall = { pkg ->
                awaitingRemediationReturn = true
                launchDirectUninstall(context, pkg, onShowMessage)
            },
            onRunSystemRemediation = { action, targetPkg ->
                awaitingRemediationReturn = true
                openSystemAction(context, action, targetPkg, onShowMessage)
            },
            onManualRescan = { triggerScan() },
            onDismiss = { showAutoFixSheet = false }
        )
    }
}

@Composable
private fun RecentAppCard(
    app: RecentInstalledApp,
    onInspect: () -> Unit
) {
    val lang = LocalAppLang.current
    val accent = when {
        app.canInstallPackages && app.isSideloaded -> PanicCrimson
        app.isSideloaded || !app.hasLauncherIcon -> AmberWarning
        else -> ShieldEmerald
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianCard)
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .clickable { onInspect() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = app.appName,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = tr(
                    "${formatDate(app.firstInstallTimeMs, lang)} · Quelle: ${app.installerPackage ?: "Sideload / Unbekannt"}",
                    "${formatDate(app.firstInstallTimeMs, lang)} · Source: ${app.installerPackage ?: "Sideload / Unknown"}"
                ),
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
            if (app.canInstallPackages || !app.hasLauncherIcon) {
                val flags = buildList {
                    if (app.canInstallPackages) add(tr("Darf APKs nachinstallieren", "Can install APKs"))
                    if (!app.hasLauncherIcon) add(tr("Kein App-Icon", "No launcher icon"))
                }.joinToString(" · ")
                Text(
                    text = flags,
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = tr("App-Details", "App details"),
            tint = accent,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun FindingCard(
    finding: HealthCheckFinding,
    onRemediation: () -> Unit
) {
    val accent = severityColor(finding.severity)
    val icon = when (finding.severity) {
        CheckSeverity.OK -> Icons.Default.CheckCircle
        CheckSeverity.INFO -> Icons.Default.Info
        CheckSeverity.WARNING -> Icons.Default.Warning
        CheckSeverity.CRITICAL -> Icons.Default.Error
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ObsidianCard)
            .border(
                1.dp,
                if (finding.severity == CheckSeverity.OK) ObsidianBorder else accent.copy(alpha = 0.5f),
                RoundedCornerShape(16.dp)
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = finding.category.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = finding.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Text(
            text = finding.summary,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary
        )
        Text(
            text = finding.details,
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary
        )

        if (finding.remediationAction != RemediationAction.NONE) {
            OutlinedButton(
                onClick = onRemediation,
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text(
                    text = when (finding.remediationAction) {
                        RemediationAction.OPEN_DEVELOPER_SETTINGS -> tr("Entwickleroptionen öffnen", "Open Developer Options")
                        RemediationAction.OPEN_ACCESSIBILITY_SETTINGS -> tr("Bedienungshilfen prüfen", "Review Accessibility")
                        RemediationAction.OPEN_NOTIFICATION_LISTENER_SETTINGS -> tr("Benachrichtigungs-Zugriff prüfen", "Review Notification Access")
                        RemediationAction.OPEN_INPUT_METHOD_SETTINGS -> tr("Tastaturen prüfen", "Review Keyboards")
                        RemediationAction.OPEN_SECURITY_SETTINGS -> tr("Sicherheitseinstellungen öffnen", "Open Security Settings")
                        RemediationAction.OPEN_APP_DETAILS -> tr("App-Info öffnen", "Open App Info")
                        RemediationAction.NONE -> ""
                    }
                )
            }
        }
    }
}

@Composable
private fun SuspiciousAppCard(
    app: SuspiciousAppFinding,
    onDirectUninstall: () -> Unit,
    onTrustApp: () -> Unit,
    onInspectApp: () -> Unit
) {
    val lang = LocalAppLang.current
    val accent = severityColor(app.severity)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ObsidianCard)
            .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    imageVector = Icons.Default.GppBad,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = app.appName,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = app.packageName,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                }
            }
            Text(
                text = tr("Risiko ${app.riskScore}", "Risk ${app.riskScore}"),
                style = MaterialTheme.typography.labelMedium,
                color = accent,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = 0.16f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        app.reasons.forEach { reason ->
            Text(
                text = "• $reason",
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )
        }

        if (app.grantedSensitiveLabels.isNotEmpty()) {
            Text(
                text = tr(
                    "Erteilte Rechte: ${app.grantedSensitiveLabels.joinToString(", ")}",
                    "Granted Permissions: ${app.grantedSensitiveLabels.joinToString(", ")}"
                ),
                style = MaterialTheme.typography.labelMedium,
                color = AmberWarning
            )
        }

        if (app.signatureSummary.isNotBlank()) {
            Text(
                text = tr("Signatur: ${app.signatureSummary}", "Signature: ${app.signatureSummary}"),
                style = MaterialTheme.typography.labelMedium,
                color = CyberCyan
            )
        }

        if (app.sha256Short.isNotBlank()) {
            Text(
                text = "SHA-256: ${app.sha256Short}",
                style = MaterialTheme.typography.labelMedium,
                color = TextMuted
            )
        }

        Text(
            text = tr(
                "Installiert: ${formatDate(app.firstInstallTimeMs, lang)} · Quelle: ${app.installerPackage ?: "Unbekannt / Sideload (APK)"}",
                "Installed: ${formatDate(app.firstInstallTimeMs, lang)} · Source: ${app.installerPackage ?: "Unknown / Sideload (APK)"}"
            ),
            style = MaterialTheme.typography.labelMedium,
            color = TextMuted
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Button(
                onClick = onDirectUninstall,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = if (accent == AmberWarning) Color(0xFF1A1200) else Color.White
                )
            ) {
                Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.size(4.dp))
                Text(tr("Entfernen", "Remove"), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                onClick = onTrustApp,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ShieldEmerald)
            ) {
                Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.size(4.dp))
                Text(tr("Vertrauen", "Trust"), maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                onClick = onInspectApp,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary)
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = tr("App-Info", "App Info"), modifier = Modifier.size(15.dp))
            }
        }
    }
}

private fun launchDirectUninstall(
    context: Context,
    packageName: String,
    onError: (String) -> Unit
) {
    try {
        val uninstallIntent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(uninstallIntent)
    } catch (_: Exception) {
        // Fallback to App Details page if system refuses ACTION_DELETE
        openSystemAction(context, RemediationAction.OPEN_APP_DETAILS, packageName, onError)
    }
}

private fun formatDate(timestampMs: Long, lang: String): String {
    if (timestampMs <= 0L) return trNonCompose("Unbekannt", "Unknown")
    val pattern = if (lang == AppI18n.LANG_DE) "dd.MM.yyyy HH:mm" else "yyyy-MM-dd HH:mm"
    return SimpleDateFormat(pattern, AppI18n.activeLocale(lang)).format(Date(timestampMs))
}

private fun severityColor(severity: CheckSeverity): Color = when (severity) {
    CheckSeverity.OK -> ShieldEmerald
    CheckSeverity.INFO -> ElectricBlue
    CheckSeverity.WARNING -> AmberWarning
    CheckSeverity.CRITICAL -> PanicCrimson
}

private fun openSystemAction(
    context: Context,
    action: RemediationAction,
    targetPackage: String?,
    onError: (String) -> Unit
) {
    val intent = when (action) {
        RemediationAction.OPEN_DEVELOPER_SETTINGS -> Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        RemediationAction.OPEN_ACCESSIBILITY_SETTINGS -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        RemediationAction.OPEN_NOTIFICATION_LISTENER_SETTINGS -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        RemediationAction.OPEN_INPUT_METHOD_SETTINGS -> Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)
        RemediationAction.OPEN_SECURITY_SETTINGS -> Intent(Settings.ACTION_SECURITY_SETTINGS)
        RemediationAction.OPEN_APP_DETAILS -> Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", targetPackage ?: context.packageName, null)
        )
        RemediationAction.NONE -> return
    }
    try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            onError(
                trNonCompose(
                    "Systemeinstellungen konnten nicht geöffnet werden.",
                    "Could not open system settings."
                )
            )
        }
    }
}
