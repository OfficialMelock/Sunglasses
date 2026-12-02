// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.ui.tracker

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.officialmelock.sunglasses.i18n.LocalAppLang
import com.officialmelock.sunglasses.i18n.tr
import com.officialmelock.sunglasses.i18n.trNonCompose
import com.officialmelock.sunglasses.security.BleTrackerClassifier
import com.officialmelock.sunglasses.security.BleTrackerScanner
import com.officialmelock.sunglasses.security.DetectedBleTracker
import com.officialmelock.sunglasses.security.SecurityPreferences
import com.officialmelock.sunglasses.security.SignalTrend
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
import kotlinx.coroutines.delay

private val TrackerOrange = Color(0xFFF97316)

/**
 * Modul 09: Precision Bluetooth Tracker Scanner (AirTag / SmartTag / Tile / Google Find My).
 * Uses median + EMA RSSI smoothing, strict false-positive filtering (ignores phones/laptops/earbuds/Fast Pair),
 * BT 5.x Extended Advertising support (Galaxy Z Flip 6), and a live Geiger-counter Precision Homing mode.
 */
@Composable
fun BluetoothTrackerScreen(
    securityPreferences: SecurityPreferences,
    onBack: () -> Unit,
    onQuickSwitchTriggered: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val settings by securityPreferences.settings.collectAsState()
    val scanner = remember(context) { BleTrackerScanner(context) }

    val isScanning by scanner.isScanning.collectAsState()
    val detectedTrackers by scanner.trackers.collectAsState()
    val totalBleSeen by scanner.totalBleDevicesSeen.collectAsState()

    var homingTargetAddress by remember { mutableStateOf<String?>(null) }
    var hapticGeigerEnabled by remember { mutableStateOf(true) }
    var liveNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val requiredPermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun hasAllScanPermissions(): Boolean {
        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasBt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return hasFine && hasBt
    }

    var hasPermissions by remember { mutableStateOf(hasAllScanPermissions()) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        SystemDialogGuard.clear()
        val granted = hasAllScanPermissions()
        hasPermissions = granted
        if (granted) {
            if (!scanner.isBluetoothEnabled()) {
                onShowMessage(
                    trNonCompose(
                        "Bitte schalte Bluetooth ein, um nach Trackern zu scannen.",
                        "Please turn on Bluetooth to scan for trackers."
                    )
                )
            } else {
                scanner.startScan()
            }
        } else {
            onShowMessage(
                trNonCompose(
                    "Bluetooth- & Standort-Freigabe nötig (nur für ungefilterten BLE-Scan, kein GPS-Tracking!).",
                    "Bluetooth & Location permission required (only for unfiltered BLE scanning — no GPS tracking!)."
                )
            )
        }
    }

    // 1-second staleness / live age ticker
    LaunchedEffect(isScanning) {
        while (isScanning) {
            delay(1_000L)
            liveNowMs = System.currentTimeMillis()
            scanner.refreshStaleness(liveNowMs)
        }
    }

    DisposableEffect(scanner) {
        onDispose { scanner.stopScan() }
    }

    val ignoredIds = settings.ignoredTrackerIds
    val activeTrackers = remember(detectedTrackers, ignoredIds) {
        detectedTrackers.filterNot { it.address in ignoredIds }
    }
    val ignoredDetected = remember(detectedTrackers, ignoredIds) {
        detectedTrackers.filter { it.address in ignoredIds }
    }
    val highAlertCount = activeTrackers.count { it.isHighAlert && !it.isSignalStale(liveNowMs) }
    val homingTracker = remember(detectedTrackers, homingTargetAddress) {
        homingTargetAddress?.let { addr -> detectedTrackers.firstOrNull { it.address == addr } }
    }

    // Haptic Geiger-counter pulse loop while Precision Homing Mode is open
    LaunchedEffect(homingTracker?.address, homingTracker?.rssi, homingTracker?.lastSeenMs, hapticGeigerEnabled, isScanning) {
        val target = homingTracker ?: return@LaunchedEffect
        if (!hapticGeigerEnabled || !isScanning) return@LaunchedEffect
        val vibrator = getSystemVibrator(context) ?: return@LaunchedEffect

        while (true) {
            val now = System.currentTimeMillis()
            if (!target.isSignalStale(now)) {
                val prox = BleTrackerClassifier.estimateProximity(target.rssi, target.brand, target.txPowerDbm)
                // Pulse interval scales smoothly from 1050 ms (far) down to 160 ms (right next to tracker!)
                val intervalMs = (1050L - (prox.strengthFraction * 890f).toLong()).coerceIn(160L, 1050L)
                val pulseMs = (20L + (prox.strengthFraction * 45f).toLong()).coerceIn(20L, 65L)
                val amplitude = (70 + (prox.strengthFraction * 185f).toInt()).coerceIn(70, 255)
                vibratePulse(vibrator, pulseMs, amplitude)
                delay(intervalMs)
            } else {
                delay(900L)
            }
        }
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(onClick = {
                        if (homingTargetAddress != null) {
                            homingTargetAddress = null
                        } else {
                            scanner.stopScan()
                            onBack()
                        }
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = tr("Zurück", "Back"),
                            tint = TextPrimary
                        )
                    }
                    Column {
                        Text(
                            text = if (homingTracker != null) {
                                tr("Präzisions-Aufspürmodus", "Precision Homing Mode")
                            } else {
                                tr("Bluetooth-Tracker-Scanner", "Bluetooth Tracker Scanner")
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (homingTracker != null) {
                                tr(
                                    "${homingTracker.brand.displayName} · Live-Geigerzähler",
                                    "${homingTracker.brand.displayName} · Live Geiger Counter"
                                )
                            } else {
                                tr(
                                    "AirTag · SmartTag · Tile · Google Find My (Präzisions-Filter)",
                                    "AirTag · SmartTag · Tile · Google Find My (Precision Filter)"
                                )
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = TrackerOrange
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(PanicCrimson)
                        .clickable {
                            scanner.stopScan()
                            onQuickSwitchTriggered()
                        },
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

        if (homingTracker != null) {
            PrecisionHomingView(
                tracker = homingTracker,
                nowMs = liveNowMs,
                isScanning = isScanning,
                hapticEnabled = hapticGeigerEnabled,
                onToggleHaptic = { hapticGeigerEnabled = !hapticGeigerEnabled },
                onResetPeak = { scanner.resetPeakForTracker(homingTracker.address) },
                onRestartScan = {
                    if (!isScanning && hasPermissions && scanner.isBluetoothEnabled()) {
                        scanner.startScan()
                    }
                },
                onClose = { homingTargetAddress = null }
            )
            return@Column
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Main Scan Control & Status Hero Card
            val heroBorderColor = when {
                highAlertCount > 0 -> PanicCrimson
                activeTrackers.isNotEmpty() -> AmberWarning
                isScanning -> TrackerOrange
                else -> ShieldEmerald.copy(alpha = 0.5f)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(ObsidianCard)
                    .border(1.2.dp, heroBorderColor, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(heroBorderColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(
                                color = TrackerOrange,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(30.dp)
                            )
                        } else {
                            Icon(
                                imageVector = if (highAlertCount > 0) Icons.Default.Warning else Icons.AutoMirrored.Filled.BluetoothSearching,
                                contentDescription = null,
                                tint = heroBorderColor,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                highAlertCount > 0 -> tr(
                                    "$highAlertCount auffällige(r) Tracker erkannt!",
                                    "$highAlertCount suspicious tracker(s) detected!"
                                )
                                activeTrackers.isNotEmpty() -> tr(
                                    "${activeTrackers.size} Ortungs-Tracker in deiner Nähe",
                                    "${activeTrackers.size} location tracker(s) nearby"
                                )
                                isScanning -> tr(
                                    "Präzisions-Radar aktiv · $totalBleSeen Signale gefiltert",
                                    "Precision Radar active · $totalBleSeen signals filtered"
                                )
                                else -> tr("Präzisions-Tracker-Radar bereit", "Precision Tracker Radar Ready")
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when {
                                isScanning -> tr(
                                    "Filtert iPhones, MacBooks, AirPods & Fast-Pair-Geräte automatisch heraus. Tippe auf 'Aufspüren' für den Live-Geigerzähler.",
                                    "Automatically filters out iPhones, MacBooks, AirPods & Fast Pair devices. Tap 'Locate' for the live Geiger counter."
                                )
                                else -> tr(
                                    "Geglättete Signal-Filterung (Median + EMA) & BT-5.3-Extended-Scan gegen Signal-Schwankungen.",
                                    "Smoothed signal filtering (Median + EMA) & BT 5.3 Extended Scan against RSSI jitter."
                                )
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                    }
                }

                if (!scanner.isBluetoothEnabled()) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Bluetooth, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("Bluetooth zuerst einschalten", "Enable Bluetooth First"), color = CyberCyan, fontWeight = FontWeight.Bold)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            if (isScanning) {
                                scanner.stopScan()
                            } else if (!hasPermissions) {
                                SystemDialogGuard.allowTransientSystemDialog(durationMs = 30_000L)
                                permissionLauncher.launch(requiredPermissions)
                            } else if (!scanner.isBluetoothEnabled()) {
                                onShowMessage(
                                    trNonCompose(
                                        "Bluetooth ist ausgeschaltet – bitte zuerst aktivieren.",
                                        "Bluetooth is off — please enable it first."
                                    )
                                )
                            } else {
                                val started = scanner.startScan()
                                if (!started) {
                                    onShowMessage(
                                        trNonCompose(
                                            "Bluetooth-Scan konnte nicht gestartet werden.",
                                            "Could not start Bluetooth scan."
                                        )
                                    )
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isScanning) PanicCrimson else TrackerOrange,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            imageVector = if (isScanning) Icons.Default.Stop else Icons.Default.Radar,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isScanning) {
                                tr("Scan stoppen", "Stop Scan")
                            } else {
                                tr("Live-Radar starten", "Start Live Radar")
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (detectedTrackers.isNotEmpty() || totalBleSeen > 0) {
                        OutlinedButton(
                            onClick = { scanner.clearResults() },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = tr("Zurücksetzen", "Reset"), modifier = Modifier.size(18.dp))
                        }
                    }
                }

                // Practical Galaxy Z Flip / Antenna Homing Tip
                Text(
                    text = tr(
                        "Pro-Tipp (z. B. Galaxy Z Flip 6): Gerät beim Suchen aufgeklappt lassen und am unteren Rand halten (die Bluetooth-Antenne liegt im oberen Rahmen). Langsam um 360° drehen – dein Körper schirmt das Signal ab und zeigt die Richtung.",
                        "Pro Tip (e.g. Galaxy Z Flip 6): Keep your phone unfolded and hold it near the bottom edge (Bluetooth antenna is in the top frame). Slowly turn 360° — your body shields the signal and reveals direction."
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = CyberCyan
                )
            }

            // Detected Active Trackers List
            if (activeTrackers.isEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ShieldEmerald.copy(alpha = 0.1f))
                        .border(1.dp, ShieldEmerald.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ShieldEmerald, modifier = Modifier.size(22.dp))
                    Text(
                        text = if (isScanning) {
                            tr(
                                "Bisher kein echter Ortungs-Tracker erkannt ($totalBleSeen normale Bluetooth-Geräte wie Handys/Kopfhörer/TVs sauber herausgefiltert).",
                                "No real location tracker detected yet ($totalBleSeen ordinary Bluetooth devices like phones/earbuds/TVs cleanly filtered out)."
                            )
                        } else {
                            tr(
                                "Starte den Live-Radar für ca. 20–30 Sekunden, um versteckte AirTags, SmartTags, Tile oder Google-Find-My-Tracker aufzuspüren.",
                                "Run the Live Radar for about 20–30 seconds to detect hidden AirTags, SmartTags, Tile, or Google Find My trackers."
                            )
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            } else {
                Text(
                    text = tr(
                        "Erkannte Ortungs-Tracker (${activeTrackers.size})",
                        "Detected Location Trackers (${activeTrackers.size})"
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )

                activeTrackers.forEach { tracker ->
                    TrackerCard(
                        tracker = tracker,
                        nowMs = liveNowMs,
                        isIgnored = false,
                        onStartHoming = {
                            if (!isScanning && hasPermissions && scanner.isBluetoothEnabled()) {
                                scanner.startScan()
                            }
                            homingTargetAddress = tracker.address
                        },
                        onToggleIgnore = {
                            securityPreferences.update {
                                it.copy(ignoredTrackerIds = it.ignoredTrackerIds + tracker.address)
                            }
                            onShowMessage(
                                trNonCompose(
                                    "${tracker.brand.displayName} als eigener Tracker markiert.",
                                    "Marked ${tracker.brand.displayName} as your own tracker."
                                )
                            )
                        }
                    )
                }
            }

            // Ignored (Own) Trackers
            if (ignoredDetected.isNotEmpty()) {
                Text(
                    text = tr(
                        "Eigene / Ignorierte Tracker (${ignoredDetected.size})",
                        "Own / Ignored Trackers (${ignoredDetected.size})"
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = TextSecondary,
                    fontWeight = FontWeight.Bold
                )
                ignoredDetected.forEach { tracker ->
                    TrackerCard(
                        tracker = tracker,
                        nowMs = liveNowMs,
                        isIgnored = true,
                        onStartHoming = {
                            if (!isScanning && hasPermissions && scanner.isBluetoothEnabled()) {
                                scanner.startScan()
                            }
                            homingTargetAddress = tracker.address
                        },
                        onToggleIgnore = {
                            securityPreferences.update {
                                it.copy(ignoredTrackerIds = it.ignoredTrackerIds - tracker.address)
                            }
                            onShowMessage(trNonCompose("Tracker wird wieder überwacht.", "Tracker is being monitored again."))
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(76.dp))
        }
    }
}

@Composable
private fun PrecisionHomingView(
    tracker: DetectedBleTracker,
    nowMs: Long,
    isScanning: Boolean,
    hapticEnabled: Boolean,
    onToggleHaptic: () -> Unit,
    onResetPeak: () -> Unit,
    onRestartScan: () -> Unit,
    onClose: () -> Unit
) {
    val lang = LocalAppLang.current
    val stale = tracker.isSignalStale(nowMs)
    val proximity = remember(tracker.rssi, tracker.brand, tracker.txPowerDbm, lang) {
        BleTrackerClassifier.estimateProximity(tracker.rssi, tracker.brand, tracker.txPowerDbm)
    }
    val animatedStrength by animateFloatAsState(
        targetValue = if (stale) 0.05f else proximity.strengthFraction,
        animationSpec = tween(durationMillis = 320),
        label = "homing_ring"
    )
    val ringColor = when {
        stale -> TextMuted
        proximity.percent >= 78 -> PanicCrimson
        proximity.percent >= 52 -> TrackerOrange
        else -> CyberCyan
    }
    val ageSec = ((nowMs - tracker.lastSeenMs) / 1000L).coerceAtLeast(0L)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Giant Animated Circular Proximity Gauge
        Box(
            modifier = Modifier
                .size(216.dp)
                .clip(CircleShape)
                .background(ObsidianCard)
                .border(1.dp, ringColor.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                val strokeWidth = 14.dp.toPx()
                val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)

                drawArc(
                    color = ObsidianSurface,
                    startAngle = 135f,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
                drawArc(
                    color = ringColor,
                    startAngle = 135f,
                    sweepAngle = 270f * animatedStrength,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (stale) "–" else "${proximity.percent}%",
                    style = MaterialTheme.typography.displaySmall,
                    color = ringColor,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = if (stale) {
                        tr("Signal verloren (${ageSec}s)", "Signal lost (${ageSec}s)")
                    } else {
                        proximity.distanceText
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                val trendBg = when (tracker.trend) {
                    SignalTrend.APPROACHING -> ShieldEmerald
                    SignalTrend.MOVING_AWAY -> AmberWarning
                    SignalTrend.STEADY -> CyberCyan
                    SignalTrend.SIGNAL_LOST -> TextMuted
                }
                Text(
                    text = tracker.trend.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF041418),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(trendBg)
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }

        // Live Signal Metrics + Sparkline Graph
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(ObsidianCard)
                .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = tr(
                            "Geglättet: ${tracker.rssi} dBm (Roh: ${tracker.rawRssi} dBm)",
                            "Smoothed: ${tracker.rssi} dBm (Raw: ${tracker.rawRssi} dBm)"
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = tr(
                            "Peak: ${tracker.peakRssi} dBm · Letztes Signal vor ${ageSec}s · ${tracker.sightingCount} Pakete",
                            "Peak: ${tracker.peakRssi} dBm · Last seen ${ageSec}s ago · ${tracker.sightingCount} packets"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                OutlinedButton(
                    onClick = onResetPeak,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(tr("Peak 0", "Reset Peak"), style = MaterialTheme.typography.labelSmall)
                }
            }

            // Sparkline of last 30 filtered RSSI readings
            SignalSparkline(
                samples = tracker.rssiHistory,
                lineColor = ringColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ObsidianSurface)
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            )

            Text(
                text = tr(
                    "Kurve steigt = du gehst direkt auf den Tracker zu. Kurve fällt = Richtung wechseln.",
                    "Curve rising = walking toward the tracker. Curve falling = change direction."
                ),
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Controls: Haptic Geiger-Counter + Close
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onToggleHaptic,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (hapticEnabled) ShieldEmerald else ObsidianCard,
                    contentColor = if (hapticEnabled) Color(0xFF041418) else TextPrimary
                )
            ) {
                Icon(Icons.Default.Vibration, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (hapticEnabled) {
                        tr("Geiger-Haptik AN", "Geiger Haptics ON")
                    } else {
                        tr("Geiger-Haptik AUS", "Geiger Haptics OFF")
                    },
                    fontWeight = FontWeight.Bold
                )
            }

            OutlinedButton(
                onClick = onClose,
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(tr("Liste", "List"))
            }
        }

        if (!isScanning) {
            Button(
                onClick = onRestartScan,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = TrackerOrange, contentColor = Color.White)
            ) {
                Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(tr("Live-Scan wieder starten", "Resume Live Scan"), fontWeight = FontWeight.Bold)
            }
        }

        Text(
            text = tr(
                "Hinweis: BLE-Abstandsmessung hängt von Wänden, Metall und Körperabschirmung ab. Nutze für die exakte Ortung den Trend (↑ Näher) und den Peak-Wert an Taschen, Jacken oder unter Autositzen.",
                "Note: BLE distance estimates depend on walls, metal, and body shielding. For pinpoint locating, follow the trend (↑ Closer) and peak RSSI near bags, jackets, or under car seats."
            ),
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(72.dp))
    }
}

@Composable
private fun SignalSparkline(
    samples: List<Int>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (samples.size < 2) return@Canvas
        val minVal = -98f
        val maxVal = -38f
        val range = (maxVal - minVal).coerceAtLeast(1f)
        val stepX = size.width / (samples.size - 1).coerceAtLeast(1)

        val path = Path()
        samples.forEachIndexed { idx, rssi ->
            val norm = ((rssi - minVal) / range).coerceIn(0f, 1f)
            val x = idx * stepX
            val y = size.height * (1f - norm)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun TrackerCard(
    tracker: DetectedBleTracker,
    nowMs: Long,
    isIgnored: Boolean,
    onStartHoming: () -> Unit,
    onToggleIgnore: () -> Unit
) {
    val lang = LocalAppLang.current
    val stale = tracker.isSignalStale(nowMs)
    val proximity = remember(tracker.rssi, tracker.brand, tracker.txPowerDbm, lang) {
        BleTrackerClassifier.estimateProximity(tracker.rssi, tracker.brand, tracker.txPowerDbm)
    }
    val animatedBar by animateFloatAsState(
        targetValue = if (stale) 0.05f else proximity.strengthFraction,
        animationSpec = tween(durationMillis = 300),
        label = "tracker_bar"
    )
    val accent = when {
        isIgnored || stale -> TextMuted
        tracker.isHighAlert -> PanicCrimson
        else -> AmberWarning
    }
    val elapsedSec = ((tracker.lastSeenMs - tracker.firstSeenMs) / 1000L).coerceAtLeast(0L)
    val ageSec = ((nowMs - tracker.lastSeenMs) / 1000L).coerceAtLeast(0L)
    val durationLabel = if (elapsedSec >= 60L) {
        tr(
            "${elapsedSec / 60L} Min. ${elapsedSec % 60L} Sek.",
            "${elapsedSec / 60L}m ${elapsedSec % 60L}s"
        )
    } else {
        tr("${elapsedSec} Sek.", "${elapsedSec}s")
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ObsidianCard)
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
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
                    imageVector = if (tracker.isHighAlert && !isIgnored && !stale) Icons.Default.Warning else Icons.AutoMirrored.Filled.BluetoothSearching,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = tracker.brand.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = tr(
                            "ID: ${tracker.address} · ${tracker.sightingCount}× ($durationLabel · vor ${ageSec}s)",
                            "ID: ${tracker.address} · ${tracker.sightingCount}× ($durationLabel · ${ageSec}s ago)"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }

            Text(
                text = when {
                    isIgnored -> tr("Eigener", "Owned")
                    stale -> tr("INAKTIV", "INACTIVE")
                    tracker.isPersistentFollowing -> tr("BEGLEITET DICH", "FOLLOWING YOU")
                    tracker.isSeparatedFromOwner -> tr("FREMD / GETRENNT", "FOREIGN / AWAY")
                    else -> tr("ERKANNT", "DETECTED")
                },
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(accent)
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            )
        }

        Text(
            text = tracker.detailNote,
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary
        )

        // Smoothed Distance + Trend + Radar Bar
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (stale) {
                        tr("Signal verloren (vor ${ageSec}s)", "Signal lost (${ageSec}s ago)")
                    } else {
                        "${proximity.label} · ${tracker.trend.label}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${tracker.rssi} dBm (Peak ${tracker.peakRssi})",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            LinearProgressIndicator(
                progress = { animatedBar },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = accent,
                trackColor = ObsidianSurface
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onStartHoming,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TrackerOrange,
                    contentColor = Color.White
                )
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(tr("Aufspüren", "Locate"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = onToggleIgnore,
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.GppGood, contentDescription = null, tint = ShieldEmerald, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = if (isIgnored) tr("Überwachen", "Monitor") else tr("Eigener", "Mine"),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary
                )
            }
        }
    }
}

@Suppress("DEPRECATION")
private fun getSystemVibrator(context: Context): Vibrator? {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Exception) {
        null
    }
}

private fun vibratePulse(vibrator: Vibrator, durationMs: Long, amplitude: Int) {
    try {
        if (!vibrator.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val effect = VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255))
            vibrator.vibrate(effect)
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(durationMs)
        }
    } catch (_: Exception) {
        // Ignore restricted haptic policy
    }
}
