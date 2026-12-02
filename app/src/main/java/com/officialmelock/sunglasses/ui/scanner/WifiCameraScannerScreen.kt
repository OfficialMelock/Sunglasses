// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.ui.scanner

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiFind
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.officialmelock.sunglasses.i18n.AppI18n
import com.officialmelock.sunglasses.i18n.LocalAppLang
import com.officialmelock.sunglasses.i18n.tr
import com.officialmelock.sunglasses.i18n.trNonCompose
import com.officialmelock.sunglasses.network.DiscoveredLanDevice
import com.officialmelock.sunglasses.network.HotspotRisk
import com.officialmelock.sunglasses.network.LanDeviceRisk
import com.officialmelock.sunglasses.network.NearbyWifiHotspot
import com.officialmelock.sunglasses.network.WifiCameraClassifier
import com.officialmelock.sunglasses.network.WifiLanScanner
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
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

private val ScannerSkyBlue = Color(0xFF0EA5E9)

private enum class RoomScannerTab {
    WLAN_DEVICES,
    CAMERA_HOTSPOTS,
    OFFLINE_CHECK;

    @Composable
    fun localizedTitle(): String = when (this) {
        WLAN_DEVICES -> tr("WLAN-Geräte", "Wi-Fi Devices")
        CAMERA_HOTSPOTS -> "Hotspots"
        OFFLINE_CHECK -> tr("Offline-Check", "Offline Check")
    }
}

/**
 * Modul 10: WLAN- & Versteckte-Kamera-Scanner (Anti-Spionage Raum-Check).
 * 1. WLAN-Geräte: Scans all hosts in the connected Wi-Fi subnet via physical Wi-Fi socket binding,
 *    TCP open/RST liveness, RTSP/HTTP/UPnP/mDNS fingerprinting & spy-camera risk classification.
 * 2. Hotspots: Flags standalone spy-camera Wi-Fi APs (V380 / LookCam / HDWiFiCam / ESP32 / hidden strong APs).
 * 3. Offline-Check: Real 3-axis Magnetometer EMF detector + CameraX optical lens-glint & front-cam IR check.
 */
@Composable
fun WifiCameraScannerScreen(
    onBack: () -> Unit,
    onQuickSwitchTriggered: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lanScanner = remember(context) { WifiLanScanner(context) }
    val scanState by lanScanner.state.collectAsState()

    var selectedTab by remember { mutableStateOf(RoomScannerTab.WLAN_DEVICES) }
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        SystemDialogGuard.clear()
        hasLocationPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (hasLocationPermission) {
            lanScanner.scanNearbyCameraHotspots()
            if (selectedTab == RoomScannerTab.WLAN_DEVICES) {
                lanScanner.startLanScan(scope)
            }
        } else {
            onShowMessage(
                trNonCompose(
                    "Standort-Freigabe wird von Android nur für WLAN-Namen & Kamera-Hotspots verlangt.",
                    "Android requires Location permission solely to read Wi-Fi names & nearby camera hotspots."
                )
            )
        }
    }

    LaunchedEffect(Unit) {
        if (hasLocationPermission) {
            lanScanner.scanNearbyCameraHotspots()
        }
    }

    DisposableEffect(lanScanner) {
        onDispose { lanScanner.stopScan() }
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
                        lanScanner.stopScan()
                        onBack()
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = tr("Zurück zu Modulen", "Back to modules"),
                            tint = TextPrimary
                        )
                    }
                    Column {
                        Text(
                            text = tr("WLAN- & Kamera-Scanner", "Wi-Fi & Camera Scanner"),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = tr(
                                "IP-Kameras · Hotspots · Magnetfeld · IR/Linsen",
                                "IP Cameras · Hotspots · EMF · IR/Lens Glint"
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = ScannerSkyBlue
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
                            lanScanner.stopScan()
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

        // 3-Tab Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianSurface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RoomScannerTab.entries.forEach { tab ->
                val isSelected = selectedTab == tab
                val badgeCount = when (tab) {
                    RoomScannerTab.WLAN_DEVICES -> scanState.devices.count { it.risk == LanDeviceRisk.SUSPICIOUS_CAMERA }
                    RoomScannerTab.CAMERA_HOTSPOTS -> scanState.nearbyHotspots.count { it.risk != HotspotRisk.NORMAL_AP }
                    RoomScannerTab.OFFLINE_CHECK -> 0
                }
                val tabLabel = tab.localizedTitle()
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) ScannerSkyBlue else ObsidianCard)
                        .border(
                            1.dp,
                            if (isSelected) ScannerSkyBlue else ObsidianBorder,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { selectedTab = tab }
                        .padding(vertical = 9.dp, horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (badgeCount > 0) "$tabLabel ($badgeCount)" else tabLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) Color(0xFF041418) else TextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        when (selectedTab) {
            RoomScannerTab.WLAN_DEVICES -> WifiLanDevicesTab(
                scanState = scanState,
                hasLocationPermission = hasLocationPermission,
                onRequestLocation = {
                    SystemDialogGuard.allowTransientSystemDialog(durationMs = 30_000L)
                    locationPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                },
                onStartScan = { lanScanner.startLanScan(scope) },
                onStopScan = { lanScanner.stopScan() },
                onOpenWifiSettings = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
                }
            )

            RoomScannerTab.CAMERA_HOTSPOTS -> CameraHotspotsTab(
                hotspots = scanState.nearbyHotspots,
                hasLocationPermission = hasLocationPermission,
                onRequestLocation = {
                    SystemDialogGuard.allowTransientSystemDialog(durationMs = 30_000L)
                    locationPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                },
                onRefresh = {
                    val found = lanScanner.scanNearbyCameraHotspots()
                    onShowMessage(
                        trNonCompose(
                            "${found.size} WLAN-Hotspots in Umgebung geprüft.",
                            "Checked ${found.size} nearby Wi-Fi hotspots."
                        )
                    )
                }
            )

            RoomScannerTab.OFFLINE_CHECK -> OfflineCameraCheckTab(
                onShowMessage = onShowMessage
            )
        }
    }
}

@Composable
private fun WifiLanDevicesTab(
    scanState: com.officialmelock.sunglasses.network.WifiScanState,
    hasLocationPermission: Boolean,
    onRequestLocation: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onOpenWifiSettings: () -> Unit
) {
    val camCount = scanState.devices.count { it.risk == LanDeviceRisk.SUSPICIOUS_CAMERA }
    val iotCount = scanState.devices.count { it.risk == LanDeviceRisk.UNKNOWN_IOT }
    val heroAccent = when {
        camCount > 0 -> PanicCrimson
        iotCount > 0 -> AmberWarning
        scanState.isScanning -> ScannerSkyBlue
        else -> ShieldEmerald
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Control & Live Progress Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(ObsidianCard)
                .border(1.2.dp, heroAccent.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(heroAccent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (scanState.isScanning) {
                        CircularProgressIndicator(
                            color = ScannerSkyBlue,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(28.dp)
                        )
                    } else {
                        Icon(
                            imageVector = if (camCount > 0) Icons.Default.Videocam else Icons.Default.WifiFind,
                            contentDescription = null,
                            tint = heroAccent,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = scanState.statusText.ifBlank {
                            tr("Bereit für WLAN- & Kamera-Scan", "Ready for Wi-Fi & Camera Scan")
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    val wifiMeta = scanState.wifiInfo?.let { info ->
                        if (info.isWifiConnected) {
                            tr(
                                "WLAN: ${info.ssid ?: "Verbunden"} · Eigene IP: ${info.localIpv4 ?: "–"}",
                                "Wi-Fi: ${info.ssid ?: "Connected"} · Local IP: ${info.localIpv4 ?: "–"}"
                            )
                        } else {
                            tr(
                                "Kein WLAN aktiv – verbinde dich mit dem zu prüfenden WLAN.",
                                "No Wi-Fi active — connect to the Wi-Fi network you want to inspect."
                            )
                        }
                    } ?: tr(
                        "Prüft alle Geräte im aktuellen WLAN auf RTSP-Streams, Kamera-Ports (554/34567/37777/8000), UPnP & mDNS.",
                        "Scans all devices on the current Wi-Fi for RTSP streams, camera ports (554/34567/37777/8000), UPnP & mDNS."
                    )
                    Text(
                        text = wifiMeta,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                }
            }

            if (scanState.isScanning && scanState.totalHosts > 0) {
                val progress = (scanState.scannedHosts.toFloat() / scanState.totalHosts.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = ScannerSkyBlue,
                    trackColor = ObsidianSurface
                )
            }

            if (scanState.errorMessage != null) {
                Text(
                    text = scanState.errorMessage,
                    style = MaterialTheme.typography.labelMedium,
                    color = AmberWarning
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { if (scanState.isScanning) onStopScan() else onStartScan() },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (scanState.isScanning) PanicCrimson else ScannerSkyBlue,
                        contentColor = if (scanState.isScanning) Color.White else Color(0xFF041418)
                    )
                ) {
                    Icon(
                        imageVector = if (scanState.isScanning) Icons.Default.Stop else Icons.Default.Radar,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (scanState.isScanning) {
                            tr("Scan stoppen", "Stop Scan")
                        } else {
                            tr("WLAN jetzt scannen", "Scan Wi-Fi Now")
                        },
                        fontWeight = FontWeight.Bold
                    )
                }

                if (scanState.wifiInfo?.isWifiConnected == false) {
                    OutlinedButton(
                        onClick = onOpenWifiSettings,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (!hasLocationPermission) {
                OutlinedButton(
                    onClick = onRequestLocation,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = tr(
                            "Optional: WLAN-Namen & Kamera-Hotspots freigeben",
                            "Optional: Allow Wi-Fi Names & Camera Hotspots"
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = CyberCyan
                    )
                }
            }
        }

        // Device Summary Row
        if (scanState.devices.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryStatChip(
                    label = tr("Kameras", "Cameras"),
                    count = camCount,
                    accent = if (camCount > 0) PanicCrimson else ShieldEmerald,
                    modifier = Modifier.weight(1f)
                )
                SummaryStatChip(
                    label = tr("Prüfen/IoT", "Inspect/IoT"),
                    count = iotCount,
                    accent = if (iotCount > 0) AmberWarning else TextMuted,
                    modifier = Modifier.weight(1f)
                )
                SummaryStatChip(
                    label = tr("Gesamt", "Total"),
                    count = scanState.devices.size,
                    accent = ScannerSkyBlue,
                    modifier = Modifier.weight(1f)
                )
            }

            scanState.devices.forEach { device ->
                LanDeviceCard(device = device)
            }
        } else if (!scanState.isScanning) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ObsidianCard)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.Devices, contentDescription = null, tint = ScannerSkyBlue, modifier = Modifier.size(22.dp))
                Text(
                    text = tr(
                        "Tippe auf „WLAN jetzt scannen“, um alle Geräte im verbundenen WLAN (z. B. Hotel, Airbnb, Wohnung) zu finden und auf IP-Kameras & Videostreams zu prüfen. Funktioniert auch bei aktivem Sunglasses DNS-Schild!",
                        "Tap \"Scan Wi-Fi Now\" to discover all devices on your connected Wi-Fi (e.g. hotel, Airbnb, apartment) and inspect them for IP cameras & video streams. Works even while Sunglasses DNS Shield is active!"
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }

        // Honest technical note about Hotel AP Isolation
        Text(
            text = tr(
                "Hinweis: Manche Hotel-WLANs trennen Geräte per „Client Isolation“, sodass dort nur Router & dein Handy sichtbar sind. Prüfe in Hotels deshalb zusätzlich die Tabs „Hotspots“ und „Offline-Check“ (Magnetfeld + Linsen-Sucher).",
                "Note: Some hotel Wi-Fi networks enforce \"Client Isolation\", showing only the router and your phone. In hotels, also check the \"Hotspots\" and \"Offline Check\" tabs (EMF + Lens Glint Finder)."
            ),
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )

        Spacer(modifier = Modifier.height(76.dp))
    }
}

@Composable
private fun SummaryStatChip(
    label: String,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ObsidianCard)
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleMedium,
            color = accent,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
    }
}

@Composable
private fun LanDeviceCard(device: DiscoveredLanDevice) {
    var expanded by remember(device.ip) {
        mutableStateOf(device.risk == LanDeviceRisk.SUSPICIOUS_CAMERA || device.risk == LanDeviceRisk.UNKNOWN_IOT)
    }
    val accent = when (device.risk) {
        LanDeviceRisk.SUSPICIOUS_CAMERA -> PanicCrimson
        LanDeviceRisk.UNKNOWN_IOT -> AmberWarning
        LanDeviceRisk.ROUTER_GATEWAY -> CyberCyan
        LanDeviceRisk.THIS_DEVICE -> ShieldEmerald
        LanDeviceRisk.NORMAL_DEVICE -> TextSecondary
    }
    val icon = when (device.risk) {
        LanDeviceRisk.SUSPICIOUS_CAMERA -> Icons.Default.Videocam
        LanDeviceRisk.UNKNOWN_IOT -> Icons.Default.Memory
        LanDeviceRisk.ROUTER_GATEWAY -> Icons.Default.Router
        LanDeviceRisk.THIS_DEVICE -> Icons.Default.Smartphone
        LanDeviceRisk.NORMAL_DEVICE -> Icons.Default.Devices
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(ObsidianCard)
            .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(15.dp))
            .clickable { expanded = !expanded }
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
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                Column {
                    Text(
                        text = device.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${device.ip} · ${device.categoryLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = device.risk.badgeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (device.risk == LanDeviceRisk.NORMAL_DEVICE) TextPrimary else Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (device.risk == LanDeviceRisk.NORMAL_DEVICE) ObsidianSurface else accent)
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                device.reasons.forEach { reason ->
                    Text(
                        text = "• $reason",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (device.risk == LanDeviceRisk.SUSPICIOUS_CAMERA) PanicCrimson else TextSecondary
                    )
                }
                if (device.openPorts.isNotEmpty()) {
                    val portsText = device.openPorts.joinToString(", ") { port ->
                        WifiCameraClassifier.PORT_LABELS[port] ?: "Port $port"
                    }
                    Text(
                        text = tr("Offene Ports: $portsText", "Open Ports: $portsText"),
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberCyan
                    )
                }
                if (!device.bannerSummary.isNullOrBlank()) {
                    Text(
                        text = tr("Signatur: ${device.bannerSummary}", "Signature: ${device.bannerSummary}"),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun CameraHotspotsTab(
    hotspots: List<NearbyWifiHotspot>,
    hasLocationPermission: Boolean,
    onRequestLocation: () -> Unit,
    onRefresh: () -> Unit
) {
    val suspiciousCount = hotspots.count { it.risk != HotspotRisk.NORMAL_AP }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(ObsidianCard)
                .border(
                    1.dp,
                    if (suspiciousCount > 0) PanicCrimson else ScannerSkyBlue.copy(alpha = 0.5f),
                    RoundedCornerShape(16.dp)
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (suspiciousCount > 0) {
                    tr(
                        "$suspiciousCount verdächtige(r) Kamera-Hotspot(s) gefunden!",
                        "$suspiciousCount suspicious camera hotspot(s) found!"
                    )
                } else {
                    tr("Eigenständige Kamera-Hotspots prüfen", "Check Standalone Camera Hotspots")
                },
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = tr(
                    "Viele Mini-Spionagekameras (z. B. V380, LookCam, HDWiFiCam, ESP32) senden ein eigenes WLAN-Signal direkt im Raum – auch wenn sie NICHT mit dem Hotel-Router verbunden sind.",
                    "Many mini spy cameras (e.g. V380, LookCam, HDWiFiCam, ESP32) broadcast their own Wi-Fi hotspot directly in the room — even when NOT connected to the hotel router."
                ),
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )

            if (!hasLocationPermission) {
                Button(
                    onClick = onRequestLocation,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ScannerSkyBlue, contentColor = Color(0xFF041418))
                ) {
                    Text(
                        tr("Standort für WLAN-Hotspot-Scan erlauben", "Allow Location for Wi-Fi Hotspot Scan"),
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Button(
                    onClick = onRefresh,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ScannerSkyBlue, contentColor = Color(0xFF041418))
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(tr("Umgebungs-Hotspots neu scannen", "Rescan Nearby Hotspots"), fontWeight = FontWeight.Bold)
                }
            }
        }

        if (hotspots.isEmpty() && hasLocationPermission) {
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
                    text = tr(
                        "Noch keine WLAN-Scan-Ergebnisse vorhanden. Tippe oben auf „Umgebungs-Hotspots neu scannen“ (WLAN am Handy muss an sein).",
                        "No Wi-Fi scan results yet. Tap \"Rescan Nearby Hotspots\" above (make sure phone Wi-Fi is turned on)."
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        } else {
            hotspots.forEach { ap ->
                val accent = when (ap.risk) {
                    HotspotRisk.SUSPICIOUS_CAMERA_AP -> PanicCrimson
                    HotspotRisk.HIDDEN_STRONG_AP -> AmberWarning
                    HotspotRisk.NORMAL_AP -> TextMuted
                }
                val signalFraction = ((ap.rssi + 95f) / 55f).coerceIn(0.05f, 1.0f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ObsidianCard)
                        .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ap.ssid,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${ap.bssid} · ${if (ap.frequencyMhz >= 5000) "5 GHz" else tr("2,4 GHz", "2.4 GHz")} · ${ap.rssi} dBm",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                        Text(
                            text = ap.risk.badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (ap.risk == HotspotRisk.NORMAL_AP) TextSecondary else Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (ap.risk == HotspotRisk.NORMAL_AP) ObsidianSurface else accent)
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = ap.reason,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (ap.risk == HotspotRisk.NORMAL_AP) TextSecondary else accent
                    )
                    LinearProgressIndicator(
                        progress = { signalFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = if (ap.risk == HotspotRisk.NORMAL_AP) ScannerSkyBlue else accent,
                        trackColor = ObsidianSurface
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(76.dp))
    }
}

@Composable
private fun OfflineCameraCheckTab(
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val lang = LocalAppLang.current
    val activeLocale = AppI18n.activeLocale(lang)

    // 1. Real 3-Axis Magnetometer Sensor (EMF / hidden electronics detector)
    var magneticFieldUt by remember { mutableFloatStateOf(0f) }
    var baselineUt by remember { mutableFloatStateOf(0f) }
    var peakDeltaUt by remember { mutableFloatStateOf(0f) }
    var sensorAvailable by remember { mutableStateOf(true) }
    var lastAlertBuzzMs by remember { mutableLongStateOf(0L) }

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val magSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        if (sensorManager == null || magSensor == null) {
            sensorAvailable = false
            onDispose { }
        } else {
            var smoothed = 0f
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val x = event.values[0]
                    val y = event.values[1]
                    val z = event.values[2]
                    val magnitude = sqrt(x * x + y * y + z * z)
                    smoothed = if (smoothed == 0f) magnitude else smoothed + 0.25f * (magnitude - smoothed)
                    magneticFieldUt = smoothed
                    if (baselineUt == 0f) {
                        baselineUt = smoothed
                    }
                    val delta = abs(smoothed - baselineUt)
                    if (delta > peakDeltaUt) {
                        peakDeltaUt = delta
                    }
                    val now = System.currentTimeMillis()
                    if (delta >= 55f && now - lastAlertBuzzMs > 700L) {
                        lastAlertBuzzMs = now
                        triggerAlertBuzz(context)
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            sensorManager.registerListener(listener, magSensor, SensorManager.SENSOR_DELAY_UI)
            onDispose {
                sensorManager.unregisterListener(listener)
            }
        }
    }

    // 2. Optical Lens-Glint & Front-Camera IR Night-Vision Helper
    var cameraFinderActive by remember { mutableStateOf(false) }
    var useFrontCameraForIr by remember { mutableStateOf(false) }
    var torchEnabled by remember { mutableStateOf(true) }
    var activeCameraRef by remember { mutableStateOf<Camera?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        SystemDialogGuard.clear()
        hasCameraPermission = granted
        if (granted) {
            cameraFinderActive = true
        } else {
            onShowMessage(
                trNonCompose(
                    "Kamera-Berechtigung erforderlich für den Linsen- & IR-Sucher.",
                    "Camera permission required for the Lens & IR Finder."
                )
            )
        }
    }

    // Bind CameraX whenever finder is active & lens/torch toggles change
    LaunchedEffect(cameraFinderActive, hasCameraPermission, useFrontCameraForIr, previewViewRef) {
        if (!cameraFinderActive || !hasCameraPermission) return@LaunchedEffect
        val pv = previewViewRef ?: return@LaunchedEffect
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener(
            {
                try {
                    val provider = providerFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(pv.surfaceProvider)
                    }
                    val selector = if (useFrontCameraForIr) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    }
                    provider.unbindAll()
                    val cam = provider.bindToLifecycle(lifecycleOwner, selector, preview)
                    activeCameraRef = cam
                    if (!useFrontCameraForIr) {
                        runCatching { cam.cameraControl.enableTorch(torchEnabled) }
                        runCatching { cam.cameraControl.setZoomRatio(2.0f) }
                    } else {
                        runCatching { cam.cameraControl.enableTorch(false) }
                    }
                } catch (_: Exception) {
                    onShowMessage(
                        trNonCompose(
                            "Kamera-Sucher konnte nicht gestartet werden.",
                            "Could not start camera finder."
                        )
                    )
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    LaunchedEffect(torchEnabled, useFrontCameraForIr, activeCameraRef) {
        val cam = activeCameraRef ?: return@LaunchedEffect
        if (!useFrontCameraForIr) {
            runCatching { cam.cameraControl.enableTorch(torchEnabled) }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                activeCameraRef?.cameraControl?.enableTorch(false)
                ProcessCameraProvider.getInstance(context).get().unbindAll()
            }
        }
    }

    val deltaUt = abs(magneticFieldUt - baselineUt)
    val magColor = when {
        deltaUt >= 55f -> PanicCrimson
        deltaUt >= 28f -> AmberWarning
        else -> ShieldEmerald
    }
    val magFraction = (deltaUt / 100f).coerceIn(0.03f, 1.0f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // SECTION 1: Magnetometer EMF Detector
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(ObsidianCard)
                .border(1.2.dp, magColor.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.Sensors, contentDescription = null, tint = magColor, modifier = Modifier.size(26.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Magnetfeld- & Elektronik-Detektor", "EMF & Electronics Detector"),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = tr(
                            "Findet versteckte Offline-Kameras & Wanzen (SD-Karte/SIM) hinter Spiegeln, Rauchmeldern, Weckern & Steckdosen.",
                            "Detects hidden offline cameras & bugs (SD card/SIM) behind mirrors, smoke detectors, alarm clocks & outlets."
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            if (!sensorAvailable) {
                Text(
                    text = tr(
                        "Kein Magnetometer-Sensor auf diesem Gerät verfügbar.",
                        "No magnetometer sensor available on this device."
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AmberWarning
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text(
                            text = String.format(activeLocale, "%.0f µT", magneticFieldUt),
                            style = MaterialTheme.typography.headlineMedium,
                            color = magColor,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = String.format(
                                activeLocale,
                                tr("Abweichung: +%.0f µT · Peak: +%.0f µT", "Delta: +%.0f µT · Peak: +%.0f µT"),
                                deltaUt,
                                peakDeltaUt
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            baselineUt = magneticFieldUt
                            peakDeltaUt = 0f
                            onShowMessage(
                                trNonCompose(
                                    "Magnet-Nullpunkt auf aktuelle Raum-Basis kalibriert.",
                                    "Magnetic baseline calibrated to current room level."
                                )
                            )
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(tr("Nullpunkt setzen", "Zero Baseline"), style = MaterialTheme.typography.labelMedium)
                    }
                }

                LinearProgressIndicator(
                    progress = { magFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp)),
                    color = magColor,
                    trackColor = ObsidianSurface
                )

                Text(
                    text = when {
                        deltaUt >= 55f -> tr(
                            "STARKER AUSSCHLAG! Objekt genau untersuchen (Elektronik, Spule oder Magnet erkannt).",
                            "STRONG SPIKE! Inspect object closely (electronics, coil, or magnet detected)."
                        )
                        deltaUt >= 28f -> tr(
                            "Erhöhtes Magnetfeld – langsam näher heranführen.",
                            "Elevated magnetic field — move slowly closer."
                        )
                        else -> tr(
                            "Normaler Raumwert. Fahre langsam (1–3 cm Abstand) mit der oberen Handykante über verdächtige Stellen.",
                            "Normal room baseline. Sweep slowly (1–3 cm distance) with the top edge of your phone over suspect spots."
                        )
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = magColor,
                    fontWeight = FontWeight.SemiBold
                )

                Text(
                    text = tr(
                        "Galaxy-Z-Flip-Tipp: Aufgeklappt in der Raummitte auf „Nullpunkt setzen“ tippen (Scharnier-Magnete werden so herausgerechnet) und dann mit dem oberen Rand scannen. Hinweis: Auch normale Metallschrauben/Lautsprecher lösen aus.",
                        "Galaxy Z Flip Tip: Unfolded in the center of the room, tap \"Zero Baseline\" (cancels hinge magnets) and scan using the top edge. Note: Normal metal screws or speakers also trigger readings."
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }

        // SECTION 2: Optical Lens-Glint & Infrared Night-Vision Finder
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(ObsidianCard)
                .border(1.dp, ScannerSkyBlue.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.Videocam, contentDescription = null, tint = ScannerSkyBlue, modifier = Modifier.size(26.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Linsen-Reflexions- & Infrarot-Sucher", "Lens-Glint & Infrared Finder"),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = tr(
                            "Spürt winzige Kameralinsen per Blitz-Reflexion (Rückkamera 2×) oder 850-nm-Nachtsicht-LEDs im Dunkeln (Frontkamera) auf.",
                            "Spots tiny camera lenses via torch glint (rear camera 2×) or 850nm night-vision IR LEDs in darkness (front camera)."
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            if (!cameraFinderActive) {
                Button(
                    onClick = {
                        if (hasCameraPermission) {
                            cameraFinderActive = true
                        } else {
                            SystemDialogGuard.allowTransientSystemDialog(durationMs = 30_000L)
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ScannerSkyBlue,
                        contentColor = Color(0xFF041418)
                    )
                ) {
                    Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(tr("Linsen- & IR-Sucher starten", "Launch Lens & IR Finder"), fontWeight = FontWeight.Bold)
                }
            } else {
                // Live CameraX Preview with High-Contrast Targeting Reticle
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(270.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black)
                        .border(1.5.dp, if (useFrontCameraForIr) Color(0xFFA855F7) else ScannerSkyBlue, RoundedCornerShape(14.dp))
                ) {
                    AndroidView(
                        factory = { ctx ->
                            PreviewView(ctx).apply {
                                scaleType = PreviewView.ScaleType.FILL_CENTER
                                previewViewRef = this
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    // Subtle high-contrast optical scan reticle overlay
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val tintColor = if (useFrontCameraForIr) {
                            Color(0x44581C87) // Dark purple tint highlights bright IR dots
                        } else {
                            Color(0x1800E5FF)
                        }
                        drawRect(color = tintColor)
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val r = minOf(size.width, size.height) * 0.22f
                        drawCircle(
                            color = Color.White.copy(alpha = 0.65f),
                            radius = r,
                            center = Offset(cx, cy),
                            style = Stroke(width = 2.dp.toPx())
                        )
                        drawLine(
                            color = Color.White.copy(alpha = 0.65f),
                            start = Offset(cx - r - 18f, cy),
                            end = Offset(cx - r + 10f, cy),
                            strokeWidth = 2.dp.toPx()
                        )
                        drawLine(
                            color = Color.White.copy(alpha = 0.65f),
                            start = Offset(cx + r - 10f, cy),
                            end = Offset(cx + r + 18f, cy),
                            strokeWidth = 2.dp.toPx()
                        )
                    }

                    Text(
                        text = if (useFrontCameraForIr) {
                            tr("IR-NACHTSICHT (FRONTKAMERA)", "IR NIGHT-VISION (FRONT CAM)")
                        } else {
                            tr("LINSEN-GLINT (2× ZOOM + LICHT)", "LENS GLINT (2× ZOOM + TORCH)")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { useFrontCameraForIr = !useFrontCameraForIr },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Cameraswitch, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (useFrontCameraForIr) {
                                tr("Rück-Kamera (Glint)", "Rear Cam (Glint)")
                            } else {
                                tr("Front-Kamera (IR)", "Front Cam (IR)")
                            },
                            style = MaterialTheme.typography.labelMedium
                        )
                    }

                    if (!useFrontCameraForIr) {
                        OutlinedButton(
                            onClick = { torchEnabled = !torchEnabled },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                imageVector = if (torchEnabled) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
                                contentDescription = tr("Blitzlicht", "Flashlight"),
                                tint = if (torchEnabled) AmberWarning else TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            runCatching {
                                activeCameraRef?.cameraControl?.enableTorch(false)
                                ProcessCameraProvider.getInstance(context).get().unbindAll()
                            }
                            activeCameraRef = null
                            cameraFinderActive = false
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = tr("Stoppen", "Stop"), tint = PanicCrimson, modifier = Modifier.size(18.dp))
                    }
                }

                Text(
                    text = if (useFrontCameraForIr) {
                        tr(
                            "Raum komplett abdunkeln und langsam schwenken: 850-nm-Infrarot-LEDs leuchten oft als heller weiß-violetter Punkt auf (sofort testbar mit jeder TV-Fernbedienung!).",
                            "Darken the room completely and pan slowly: 850nm infrared LEDs often glow as a bright white-violet dot (instantly testable with any TV remote!)."
                        )
                    } else {
                        tr(
                            "Licht dimmen und langsam aus verschiedenen Winkeln scannen: Winzige Kameralinsen blitzen als klarer heller Lichtpunkt zurück.",
                            "Dim the lights and scan slowly from different angles: tiny camera lenses glint back as a sharp bright pinpoint."
                        )
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = CyberCyan,
                    textAlign = TextAlign.Start
                )
            }
        }

        Spacer(modifier = Modifier.height(76.dp))
    }
}

@Suppress("DEPRECATION")
private fun triggerAlertBuzz(context: Context) {
    try {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return
        if (!vibrator.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(45L, 200))
        } else {
            vibrator.vibrate(45L)
        }
    } catch (_: Exception) {
        // Ignore haptic restriction
    }
}
