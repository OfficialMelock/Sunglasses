// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.ui.modules

import android.graphics.Bitmap
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.HideImage
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.officialmelock.sunglasses.BuildConfig
import com.officialmelock.sunglasses.browser.AdBlockerEngine
import com.officialmelock.sunglasses.data.BookmarkRepository
import com.officialmelock.sunglasses.data.SecureNotesRepository
import com.officialmelock.sunglasses.i18n.AppI18n
import com.officialmelock.sunglasses.i18n.LocalAppLang
import com.officialmelock.sunglasses.i18n.tr
import com.officialmelock.sunglasses.i18n.trFolder
import com.officialmelock.sunglasses.i18n.trNonCompose
import com.officialmelock.sunglasses.modules.ModuleId
import com.officialmelock.sunglasses.modules.SecurityModuleDescriptor
import com.officialmelock.sunglasses.modules.SecurityModuleRegistry
import com.officialmelock.sunglasses.security.IntruderAlertEvent
import com.officialmelock.sunglasses.security.IntruderAlertStore
import com.officialmelock.sunglasses.security.SecurityPreferences
import com.officialmelock.sunglasses.ui.components.SunglassesBrandMark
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
import com.officialmelock.sunglasses.vault.VaultMediaType
import com.officialmelock.sunglasses.vault.VaultRepository
import com.officialmelock.sunglasses.vpn.VpnShieldController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ExifTeal = Color(0xFF14B8A6)
private val GhostPurple = Color(0xFFA855F7)
private val PhishingCoral = Color(0xFFFB7185)
private val NotesIndigo = Color(0xFF818CF8)
private val TrackerOrange = Color(0xFFF97316)
private val ScannerSkyBlue = Color(0xFF0EA5E9)

/**
 * Primary home screen shown immediately after unlocking Sunglasses.
 * Presents all 10 security modules with distinct color-coded icons and optional Intruder Alert banner.
 * Strictly hides real counts & Intruder Alerts in Decoy Mode.
 */
@Composable
fun ModulesScreen(
    adBlocker: AdBlockerEngine,
    bookmarkRepository: BookmarkRepository,
    vaultRepository: VaultRepository,
    notesRepository: SecureNotesRepository,
    intruderAlertStore: IntruderAlertStore,
    securityPreferences: SecurityPreferences,
    isDecoyMode: Boolean,
    onOpenModule: (ModuleId) -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenSettings: () -> Unit,
    onManualLock: () -> Unit,
    onQuickSwitchTriggered: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lang = LocalAppLang.current
    val modules = remember(lang) { SecurityModuleRegistry.getModules(lang) }
    val settings by securityPreferences.settings.collectAsState()
    val realBookmarks by bookmarkRepository.bookmarks.collectAsState()
    val realVaultItems by vaultRepository.items.collectAsState()
    val realNotes by notesRepository.notes.collectAsState()
    val realAlerts by intruderAlertStore.alerts.collectAsState()
    val vpnState by VpnShieldController.state.collectAsState()
    val posture = remember(adBlocker.getBlockedDomainCount(), lang) {
        SecurityModuleRegistry.inspectLivePosture(context, adBlocker.getBlockedDomainCount())
    }

    val visibleBookmarkCount = if (isDecoyMode) 0 else realBookmarks.size
    val visibleVaultCount = if (isDecoyMode) 0 else realVaultItems.size
    val visibleNotesCount = if (isDecoyMode) 0 else realNotes.size
    val visibleVaultImageCount = if (isDecoyMode) {
        0
    } else {
        realVaultItems.count { it.mediaType == VaultMediaType.IMAGE }
    }
    val visibleIntruderAlerts = if (isDecoyMode) emptyList() else realAlerts

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBackground)
    ) {
        // Branded Top Bar with Lock + Instant Quick-Switch
        Surface(color = ObsidianSurface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SunglassesBrandMark(size = 42.dp)
                    Column {
                        Text(
                            text = "SUNGLASSES",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = tr(
                                "Sicherheits- & Privacy-Suite · 10 Module",
                                "Security & Privacy Suite · 10 Modules"
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberCyan
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onManualLock,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(ObsidianCard)
                            .border(1.dp, ObsidianBorder, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = tr("App sperren", "Lock app"),
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(38.dp)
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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Intruder Alert Banner (ONLY in Real Mode when failed unlock photo/attempt was recorded!)
            if (visibleIntruderAlerts.isNotEmpty()) {
                IntruderAlertBannerCard(
                    latestAlert = visibleIntruderAlerts.first(),
                    totalAlertCount = visibleIntruderAlerts.size,
                    vaultRepository = vaultRepository,
                    whatsappContactName = settings.intruderWhatsappName,
                    whatsappPhone = settings.intruderWhatsappPhone,
                    onSendWhatsApp = { event ->
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                IntruderAlertStore.shareIntruderAlertViaWhatsApp(
                                    context = context,
                                    vaultRepository = vaultRepository,
                                    event = event,
                                    phoneNumber = settings.intruderWhatsappPhone
                                )
                            }
                            res.onFailure { err ->
                                onShowMessage(
                                    err.message ?: trNonCompose(
                                        "WhatsApp konnte nicht geöffnet werden.",
                                        "Could not open WhatsApp."
                                    )
                                )
                            }
                        }
                    },
                    onOpenVault = { onOpenModule(ModuleId.ENCRYPTED_VAULT) },
                    onDismissAlerts = {
                        intruderAlertStore.dismissAll()
                        onShowMessage(
                            trNonCompose(
                                "Einbrecher-Alarm quittiert (Foto bleibt sicher im Vault).",
                                "Intruder alert dismissed (photo remains safely in Vault)."
                            )
                        )
                    }
                )
            }

            // Live Quick-Status Banner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color(0xFF0E2238), ObsidianCard)
                        )
                    )
                    .border(
                        1.dp,
                        if (vpnState.isRunning) ShieldEmerald.copy(alpha = 0.55f) else ObsidianBorder,
                        RoundedCornerShape(16.dp)
                    )
                    .clickable { onOpenModule(ModuleId.NETWORK_ANONYMITY_CHECK) }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = if (vpnState.isRunning) ShieldEmerald else CyberCyan,
                        modifier = Modifier.size(24.dp)
                    )
                    Column {
                        Text(
                            text = if (vpnState.isRunning) {
                                tr(
                                    "System-Werbeblocker AKTIV (${vpnState.blockedQueries} blockiert)",
                                    "System Ad-Blocker ACTIVE (${vpnState.blockedQueries} blocked)"
                                )
                            } else {
                                tr(
                                    "Schutz bereit · ${posture.adBlockDomainsCount}+ Filter-Domains",
                                    "Shield Ready · ${posture.adBlockDomainsCount}+ Filter Domains"
                                )
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (vpnState.isRunning) {
                                tr(
                                    "Blockiert Werbung app-übergreifend im Hintergrund",
                                    "Blocking ads across all apps in the background"
                                )
                            } else {
                                tr(
                                    "Tippe hier für 1-Klick Super-Schutz & Netzwerk-Check",
                                    "Tap here for 1-Click Super-Shield & Network Audit"
                                )
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (vpnState.isRunning) ShieldEmerald else TextSecondary
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = TextSecondary
                )
            }

            // Section Title
            Text(
                text = tr("Sicherheits-Module", "Security Modules"),
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )

            // All 10 Modules with distinctive, color-coded visual icons
            modules.forEach { module ->
                val (icon, accentColor) = when (module.id) {
                    ModuleId.SECURE_BROWSER -> Pair(Icons.Default.TravelExplore, CyberCyan)
                    ModuleId.SYSTEM_HEALTH_CHECK -> Pair(Icons.Default.HealthAndSafety, ShieldEmerald)
                    ModuleId.NETWORK_ANONYMITY_CHECK -> Pair(Icons.Default.VpnLock, ElectricBlue)
                    ModuleId.ENCRYPTED_VAULT -> Pair(Icons.Default.EnhancedEncryption, AmberWarning)
                    ModuleId.EXIF_CLEANER -> Pair(Icons.Default.HideImage, ExifTeal)
                    ModuleId.GHOST_CAM -> Pair(Icons.Default.PhotoCamera, GhostPurple)
                    ModuleId.PHISHING_CHECKER -> Pair(Icons.Default.Policy, PhishingCoral)
                    ModuleId.SECURE_NOTES -> Pair(Icons.Default.EditNote, NotesIndigo)
                    ModuleId.BLUETOOTH_TRACKER_SCANNER -> Pair(Icons.AutoMirrored.Filled.BluetoothSearching, TrackerOrange)
                    ModuleId.WIFI_CAMERA_SCANNER -> Pair(Icons.Default.WifiFind, ScannerSkyBlue)
                }

                val dynamicBadge = when {
                    module.id == ModuleId.NETWORK_ANONYMITY_CHECK && vpnState.isRunning ->
                        tr("DNS-Schild AN", "DNS Shield ON")
                    module.id == ModuleId.ENCRYPTED_VAULT && visibleVaultCount > 0 ->
                        tr("$visibleVaultCount Dateien", "$visibleVaultCount files")
                    module.id == ModuleId.EXIF_CLEANER && visibleVaultImageCount > 0 ->
                        tr("$visibleVaultImageCount Fotos", "$visibleVaultImageCount photos")
                    module.id == ModuleId.SECURE_NOTES && visibleNotesCount > 0 ->
                        tr("$visibleNotesCount Notizen", "$visibleNotesCount notes")
                    else -> module.highlightTag
                }

                ModuleLaunchCard(
                    module = module,
                    icon = icon,
                    accent = accentColor,
                    badgeText = dynamicBadge,
                    onClick = { onOpenModule(module.id) }
                )
            }

            // Quick Vault & Settings Row
            Text(
                text = tr("Tresor & Steuerung", "Vault & Controls"),
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickTile(
                    icon = Icons.Default.Bookmark,
                    title = tr("Gespeicherte Links", "Saved Links"),
                    subtitle = tr("$visibleBookmarkCount verschlüsselt", "$visibleBookmarkCount encrypted"),
                    accent = CyberCyan,
                    onClick = onOpenBookmarks,
                    modifier = Modifier.weight(1f)
                )
                QuickTile(
                    icon = Icons.Default.Settings,
                    title = tr("Optionen", "Settings"),
                    subtitle = tr("Backup, Selfie & Switch", "Backup, Selfie & Switch"),
                    accent = ElectricBlue,
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f)
                )
            }

            // Footer: Publisher & Copyright
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "${posture.androidVersionLabel} · WebView ${posture.webViewVersion}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${BuildConfig.COPYRIGHT_NOTICE}  ·  Publisher: ${BuildConfig.PUBLISHER_NAME}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
            }

            Spacer(modifier = Modifier.height(76.dp))
        }
    }
}

@Composable
private fun IntruderAlertBannerCard(
    latestAlert: IntruderAlertEvent,
    totalAlertCount: Int,
    vaultRepository: VaultRepository,
    whatsappContactName: String,
    whatsappPhone: String,
    onSendWhatsApp: (IntruderAlertEvent) -> Unit,
    onOpenVault: () -> Unit,
    onDismissAlerts: () -> Unit
) {
    val lang = LocalAppLang.current
    var thumb by remember(latestAlert.vaultItemId) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(latestAlert.vaultItemId) {
        val id = latestAlert.vaultItemId
        if (!id.isNullOrBlank()) {
            thumb = withContext(Dispatchers.IO) { vaultRepository.loadDecryptedThumbnail(id) }
        }
    }
    DisposableEffect(latestAlert.vaultItemId) {
        onDispose { thumb = null }
    }

    val dateStr = remember(latestAlert.timestampMs, lang) {
        val pattern = if (lang == AppI18n.LANG_DE) "dd.MM.yyyy · HH:mm" else "yyyy-MM-dd · HH:mm"
        SimpleDateFormat(pattern, AppI18n.activeLocale(lang)).format(Date(latestAlert.timestampMs))
    }
    val contactDisplay = whatsappContactName.ifBlank { whatsappPhone.ifBlank { "WhatsApp" } }
    val intruderFolderLabel = trFolder("Einbrecher-Log")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(PanicCrimson.copy(alpha = 0.14f))
            .border(1.5.dp, PanicCrimson, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb!!.asImageBitmap(),
                    contentDescription = tr("Einbrecher-Selfie", "Intruder selfie"),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, PanicCrimson, RoundedCornerShape(12.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(PanicCrimson.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = PanicCrimson, modifier = Modifier.size(26.dp))
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (totalAlertCount > 1) {
                        tr(
                            "Einbrecher-Alarm ($totalAlertCount Vorfälle)",
                            "Intruder Alert ($totalAlertCount incidents)"
                        )
                    } else {
                        tr("Einbrecher-Alarm erkannt!", "Intruder Alert Detected!")
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = PanicCrimson,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = tr(
                        "$dateStr · ${latestAlert.failedAttempts} falsche Passwort-Versuche" +
                            if (latestAlert.vaultItemId != null) " · Foto im Vault ('$intruderFolderLabel')" else "",
                        "$dateStr · ${latestAlert.failedAttempts} failed password attempts" +
                            if (latestAlert.vaultItemId != null) " · Photo in Vault ('$intruderFolderLabel')" else ""
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary
                )
                if (latestAlert.emailStatus.isNotBlank()) {
                    val localizedEmailStatus = AppI18n.translate(latestAlert.emailStatus, lang)
                    Text(
                        text = localizedEmailStatus,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (latestAlert.emailStatus.startsWith("✓")) ShieldEmerald else AmberWarning,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Button(
            onClick = { onSendWhatsApp(latestAlert) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ShieldEmerald,
                contentColor = Color(0xFF041B12)
            )
        ) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = tr(
                    "Foto per WhatsApp an $contactDisplay senden",
                    "Send photo via WhatsApp to $contactDisplay"
                ),
                fontWeight = FontWeight.Bold
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onOpenVault,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(tr("Im Vault ansehen", "View in Vault"), color = TextPrimary)
            }
            OutlinedButton(
                onClick = onDismissAlerts,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(tr("Quittieren", "Dismiss"), color = TextSecondary)
            }
        }
    }
}

@Composable
private fun ModuleLaunchCard(
    module: SecurityModuleDescriptor,
    icon: ImageVector,
    accent: Color,
    badgeText: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(ObsidianCard)
            .border(1.dp, accent.copy(alpha = 0.38f), RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(accent.copy(alpha = 0.16f))
                .border(1.2.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(15.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(28.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = module.numberLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(accent.copy(alpha = 0.18f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            Text(
                text = module.title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = module.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = tr("Modul öffnen", "Open module"),
            tint = accent,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun QuickTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(ObsidianCard)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary
        )
    }
}
