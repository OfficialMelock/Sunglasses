// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.ui.settings

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CameraFront
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.officialmelock.sunglasses.BuildConfig
import com.officialmelock.sunglasses.browser.SearchEngine
import com.officialmelock.sunglasses.data.BookmarkRepository
import com.officialmelock.sunglasses.data.SecureNotesRepository
import com.officialmelock.sunglasses.i18n.AppI18n
import com.officialmelock.sunglasses.i18n.LocalAppLang
import com.officialmelock.sunglasses.i18n.tr
import com.officialmelock.sunglasses.i18n.trFolder
import com.officialmelock.sunglasses.i18n.trNonCompose
import com.officialmelock.sunglasses.security.AuthManager
import com.officialmelock.sunglasses.security.IntruderAlertStore
import com.officialmelock.sunglasses.security.PanicSwitchManager
import com.officialmelock.sunglasses.security.SecurityPreferences
import com.officialmelock.sunglasses.security.SilentEmailConfig
import com.officialmelock.sunglasses.security.SilentEmailConfigStore
import com.officialmelock.sunglasses.security.SilentEmailSender
import com.officialmelock.sunglasses.security.SmtpProviderPreset
import com.officialmelock.sunglasses.security.SwitchTargetApp
import com.officialmelock.sunglasses.security.SystemDialogGuard
import com.officialmelock.sunglasses.ui.components.SunglassesBrandMark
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
import com.officialmelock.sunglasses.vault.BackupCrypto
import com.officialmelock.sunglasses.vault.VaultBackupManager
import com.officialmelock.sunglasses.vault.VaultRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    authManager: AuthManager,
    securityPreferences: SecurityPreferences,
    bookmarkRepository: BookmarkRepository,
    vaultRepository: VaultRepository,
    notesRepository: SecureNotesRepository,
    silentEmailConfigStore: SilentEmailConfigStore,
    isDecoyMode: Boolean,
    onQuickSwitchTriggered: () -> Unit,
    onManualLock: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lang = LocalAppLang.current
    val settings by securityPreferences.settings.collectAsState()
    val silentEmailConfig by silentEmailConfigStore.config.collectAsState()

    var showTargetAppDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showDecoyPasswordDialog by remember { mutableStateOf(false) }
    var isDecoyConfigured by remember { mutableStateOf(authManager.isDecoyPasswordConfigured()) }
    var showClearBookmarksDialog by remember { mutableStateOf(false) }
    var showWhatsAppContactDialog by remember { mutableStateOf(false) }
    var showSilentEmailDialog by remember { mutableStateOf(false) }

    // Backup export / restore UI states
    var showBackupExportPwDialog by remember { mutableStateOf(false) }
    var pendingExportPassword by remember { mutableStateOf<String?>(null) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var backupBusyText by remember { mutableStateOf<String?>(null) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        SystemDialogGuard.clear()
        if (granted) {
            securityPreferences.update { it.copy(intruderSelfieEnabled = true) }
            onShowMessage(trNonCompose("Einbrecher-Selfie aktiviert!", "Intruder Selfie enabled!"))
        } else {
            securityPreferences.update { it.copy(intruderSelfieEnabled = false) }
            onShowMessage(
                trNonCompose(
                    "Kamera-Berechtigung erforderlich für Einbrecher-Selfie.",
                    "Camera permission required for Intruder Selfie."
                )
            )
        }
    }

    val createBackupDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        SystemDialogGuard.clear()
        val pw = pendingExportPassword
        pendingExportPassword = null
        if (uri == null || pw.isNullOrEmpty() || isDecoyMode) return@rememberLauncherForActivityResult
        backupBusyText = trNonCompose(
            "Starte verschlüsselten Export (.sgbackup)...",
            "Starting encrypted export (.sgbackup)..."
        )
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                VaultBackupManager.exportEncryptedBackup(
                    context = context,
                    destinationUri = uri,
                    backupPassword = pw,
                    vaultRepository = vaultRepository,
                    bookmarkRepository = bookmarkRepository,
                    notesRepository = notesRepository,
                    onStatus = { status -> scope.launch { backupBusyText = status } }
                )
            }
            backupBusyText = null
            res.onSuccess { rep ->
                onShowMessage(
                    trNonCompose(
                        "Backup gespeichert: ${rep.vaultCount} Vault-Dateien, ${rep.bookmarkCount} Links & ${rep.noteCount} Notizen.",
                        "Backup saved: ${rep.vaultCount} vault files, ${rep.bookmarkCount} links & ${rep.noteCount} notes."
                    )
                )
            }.onFailure { err ->
                onShowMessage(
                    err.message ?: trNonCompose(
                        "Backup-Export fehlgeschlagen.",
                        "Backup export failed."
                    )
                )
            }
        }
    }

    val openBackupDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        SystemDialogGuard.clear()
        if (uri != null && !isDecoyMode) {
            pendingRestoreUri = uri
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBackground)
    ) {
        // Header with Quick-Switch
        Surface(color = ObsidianSurface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = tr("Einstellungen", "Settings"),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = tr(
                            "Sicherheit, Sprache, Schnellwechsel & Privatsphäre",
                            "Security, Language, Quick-Switch & Privacy"
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = CyberCyan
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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Section 0: Language / Sprache selector
            SettingsSectionCard(title = tr("Sprache / Language", "Language / Sprache")) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = CyberCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    val resolvedName = if (lang == AppI18n.LANG_DE) "Deutsch" else "English"
                    Text(
                        text = if (settings.appLanguage == AppI18n.PREF_AUTO) {
                            tr(
                                "Automatisch erkannt: $resolvedName",
                                "Auto-detected from device: $resolvedName"
                            )
                        } else {
                            tr("Aktive Sprache: $resolvedName", "Active language: $resolvedName")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val languageOptions = listOf(
                        AppI18n.PREF_AUTO to tr("Auto (System)", "Auto (System)"),
                        AppI18n.LANG_DE to "Deutsch",
                        AppI18n.LANG_EN to "English"
                    )
                    languageOptions.forEach { (prefKey, label) ->
                        val selected = settings.appLanguage == prefKey
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) CyberCyan.copy(alpha = 0.16f) else ObsidianSurface)
                                .border(
                                    1.dp,
                                    if (selected) CyberCyan else ObsidianBorder,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    securityPreferences.update { it.copy(appLanguage = prefKey) }
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) CyberCyan else TextPrimary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Section 1: Instant Quick-Switch (Panic Escape)
            SettingsSectionCard(title = tr("Sofort-Wechsel (App-Tarnung)", "Instant Quick-Switch (Disguise)")) {
                val localizedSwitchLabel = remember(settings.quickSwitchPackage, settings.quickSwitchLabel, lang) {
                    PanicSwitchManager.localizedTargetLabel(
                        settings.quickSwitchPackage,
                        settings.quickSwitchLabel
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianSurface)
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                        .clickable { showTargetAppDialog = true }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Apps,
                            contentDescription = null,
                            tint = CyberCyan
                        )
                        Column {
                            Text(
                                text = tr("Ziel-App für Sofort-Wechsel", "Quick-Switch Target App"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = localizedSwitchLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = CyberCyan
                            )
                        }
                    }
                    Text(
                        text = tr("Ändern", "Change"),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                SettingSwitchRow(
                    title = tr(
                        "Display aus (Timeout / Power-Taste) = Blitz-Wechsel",
                        "Screen Off (Timeout / Power Key) = Instant Escape"
                    ),
                    subtitle = tr(
                        "Schließt & versteckt Sunglasses automatisch, sobald der Bildschirm ausgeht – beim Wiedereinschalten nicht mehr sichtbar",
                        "Automatically locks & hides Sunglasses as soon as the screen turns off – gone when unlocked again"
                    ),
                    checked = settings.panicSwitchOnScreenOff,
                    onCheckedChange = { enabled ->
                        securityPreferences.update { it.copy(panicSwitchOnScreenOff = enabled) }
                    }
                )

                SettingSwitchRow(
                    title = tr(
                        "Handy umdrehen = Sofort-Wechsel (Flip-to-Escape)",
                        "Flip Phone Face-Down = Quick-Switch (Flip-to-Escape)"
                    ),
                    subtitle = tr(
                        "Display nach unten umdrehen sperrt Sunglasses sofort & startet deine Ziel-App",
                        "Flipping the phone face-down immediately locks Sunglasses & opens your target app"
                    ),
                    checked = settings.flipToEscapeEnabled,
                    onCheckedChange = { enabled ->
                        securityPreferences.update { it.copy(flipToEscapeEnabled = enabled) }
                    }
                )

                SettingSwitchRow(
                    title = tr(
                        "Fester Schnellwechsel-Button (WEG)",
                        "Docked Quick-Escape Button (EXIT)"
                    ),
                    subtitle = tr(
                        "Immer fest verankert & blind erreichbar am rechten Rand über allen Ansichten",
                        "Always anchored on the right edge across all screens for instant blind tap"
                    ),
                    checked = settings.floatingPanicButtonEnabled,
                    onCheckedChange = { enabled ->
                        securityPreferences.update { it.copy(floatingPanicButtonEnabled = enabled) }
                    }
                )

                Button(
                    onClick = onQuickSwitchTriggered,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PanicCrimson,
                        contentColor = Color.White
                    )
                ) {
                    Icon(Icons.Default.FlashOn, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(tr("Sofort-Wechsel jetzt testen", "Test Quick-Switch Now"), fontWeight = FontWeight.Bold)
                }
            }

            // Section 2: Lock & Access Security
            SettingsSectionCard(title = tr("Passwort & Zugriffsschutz", "Password & Access Protection")) {
                SettingSwitchRow(
                    title = tr("Automatisch sperren im Hintergrund", "Auto-Lock in Background"),
                    subtitle = tr(
                        "App sofort sperren, sobald du sie verlässt oder den Bildschirm ausschaltest",
                        "Lock the app immediately when you leave it or turn off the screen"
                    ),
                    checked = settings.autoLockOnBackground,
                    onCheckedChange = { enabled ->
                        securityPreferences.update { it.copy(autoLockOnBackground = enabled) }
                    }
                )

                SettingSwitchRow(
                    title = tr("Spuren beim Sperren/Wechsel löschen", "Wipe Traces on Lock / Switch"),
                    subtitle = tr(
                        "Löscht Cookies, Cache & Browserverlauf automatisch",
                        "Automatically clears cookies, cache & browsing history"
                    ),
                    checked = settings.wipeTracesOnLock,
                    onCheckedChange = { enabled ->
                        securityPreferences.update { it.copy(wipeTracesOnLock = enabled) }
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showChangePasswordDialog = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(tr("Passwort ändern", "Change Password"))
                    }

                    OutlinedButton(
                        onClick = onManualLock,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(tr("Jetzt sperren", "Lock Now"))
                    }
                }

                // Decoy Password configuration — strictly hidden while inside Decoy Mode!
                if (!isDecoyMode) {
                    HorizontalDivider(color = ObsidianBorder)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ObsidianSurface)
                            .border(
                                1.dp,
                                if (isDecoyConfigured) ShieldEmerald.copy(alpha = 0.45f) else ObsidianBorder,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { showDecoyPasswordDialog = true }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = if (isDecoyConfigured) ShieldEmerald else CyberCyan
                            )
                            Column {
                                Text(
                                    text = tr("Köder-Passwort (Decoy Vault)", "Decoy Password (Decoy Vault)"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (isDecoyConfigured) {
                                        tr(
                                            "AKTIV · Öffnet leeren Tresor ohne Links & Tabs",
                                            "ACTIVE · Opens an empty vault with no links or tabs"
                                        )
                                    } else {
                                        tr(
                                            "Zweit-Passwort einrichten: zeigt komplett leere App",
                                            "Set a secondary password that opens a completely empty app"
                                        )
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isDecoyConfigured) ShieldEmerald else TextSecondary
                                )
                            }
                        }
                        Text(
                            text = if (isDecoyConfigured) {
                                tr("Verwalten", "Manage")
                            } else {
                                tr("Einrichten", "Set Up")
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Section 2b: Intruder Selfie & WhatsApp Emergency Contact (strictly hidden in Decoy Mode!)
            if (!isDecoyMode) {
                val intruderFolderLabel = trFolder("Einbrecher-Log")
                SettingsSectionCard(title = tr("Einbrecher-Selfie (Intruder Alert)", "Intruder Selfie (Intruder Alert)")) {
                    SettingSwitchRow(
                        title = tr(
                            "Lautloses Einbrecher-Foto per Frontkamera",
                            "Silent Intruder Photo via Front Camera"
                        ),
                        subtitle = tr(
                            "Knipst bei wiederholtem falschem Passwort lautlos ein Foto direkt in den Vault ('$intruderFolderLabel')",
                            "Silently snaps a front-camera photo straight into the Vault ('$intruderFolderLabel') on repeated wrong passwords"
                        ),
                        checked = settings.intruderSelfieEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                val hasCam = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasCam) {
                                    securityPreferences.update { it.copy(intruderSelfieEnabled = true) }
                                } else {
                                    SystemDialogGuard.allowTransientSystemDialog(durationMs = 30_000L)
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            } else {
                                securityPreferences.update { it.copy(intruderSelfieEnabled = false) }
                            }
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = tr("Auslösen nach:", "Trigger after:"),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        listOf(2, 3).forEach { count ->
                            FilterChip(
                                selected = settings.intruderTriggerAttempts == count,
                                onClick = {
                                    securityPreferences.update { it.copy(intruderTriggerAttempts = count) }
                                },
                                label = {
                                    Text(tr("$count Fehlversuchen", "$count failed attempts"))
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyberCyan.copy(alpha = 0.2f),
                                    selectedLabelColor = CyberCyan,
                                    containerColor = ObsidianSurface,
                                    labelColor = TextSecondary
                                )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ObsidianSurface)
                            .border(
                                1.dp,
                                if (silentEmailConfig.enabled && silentEmailConfig.isComplete) {
                                    ShieldEmerald.copy(alpha = 0.55f)
                                } else {
                                    ObsidianBorder
                                },
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { showSilentEmailDialog = true }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mail,
                                contentDescription = null,
                                tint = if (silentEmailConfig.enabled && silentEmailConfig.isComplete) {
                                    ShieldEmerald
                                } else {
                                    CyberCyan
                                }
                            )
                            Column {
                                Text(
                                    text = tr(
                                        "Stiller E-Mail-Versand (sofort & unsichtbar)",
                                        "Silent Email Dispatch (Instant & Invisible)"
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (silentEmailConfig.enabled && silentEmailConfig.isComplete) {
                                        tr(
                                            "AKTIV · Sendet Beweisfoto still an ${silentEmailConfig.effectiveRecipient}",
                                            "ACTIVE · Silently emails proof photo to ${silentEmailConfig.effectiveRecipient}"
                                        )
                                    } else {
                                        tr(
                                            "Einrichten · Schickt Foto sofort per TLS-E-Mail im Hintergrund",
                                            "Set Up · Instantly sends photo via background TLS email"
                                        )
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (silentEmailConfig.enabled && silentEmailConfig.isComplete) {
                                        ShieldEmerald
                                    } else {
                                        TextSecondary
                                    }
                                )
                            }
                        }
                        Text(
                            text = if (silentEmailConfig.isComplete) {
                                tr("Ändern", "Edit")
                            } else {
                                tr("Einrichten", "Set Up")
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ObsidianSurface)
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                            .clickable { showWhatsAppContactDialog = true }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraFront,
                                contentDescription = null,
                                tint = if (settings.intruderWhatsappPhone.isNotBlank()) ShieldEmerald else CyberCyan
                            )
                            Column {
                                Text(
                                    text = tr(
                                        "Zusätzlich: WhatsApp-Notfallkontakt (1-Tipp)",
                                        "Optional: WhatsApp Emergency Contact (1-Tap)"
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (settings.intruderWhatsappPhone.isNotBlank()) {
                                        listOf(settings.intruderWhatsappName, settings.intruderWhatsappPhone)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" · ")
                                    } else {
                                        tr(
                                            "Optionaler Kontakt für schnelles Weiterleiten nach Login",
                                            "Optional contact for fast forwarding after unlock"
                                        )
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (settings.intruderWhatsappPhone.isNotBlank()) ShieldEmerald else TextSecondary
                                )
                            }
                        }
                        Text(
                            text = if (settings.intruderWhatsappPhone.isNotBlank()) {
                                tr("Ändern", "Edit")
                            } else {
                                tr("Wählen", "Select")
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = tr(
                            "Sofort-Versand: Ist der stille E-Mail-Versand eingerichtet, sendet Sunglasses das Frontkamera-Foto sofort nach dem Fehlversuch komplett unsichtbar per TLS-SMTP im Hintergrund – der Einbrecher bemerkt nichts.",
                            "Instant Dispatch: When Silent Email is configured, Sunglasses sends the front-camera photo invisibly via TLS-SMTP immediately after failed attempts — the intruder notices nothing."
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }

                // Section 2c: Encrypted Offline Backup (.sgbackup) — strictly hidden in Decoy Mode!
                SettingsSectionCard(title = tr("Verschlüsseltes Backup (.sgbackup)", "Encrypted Backup (.sgbackup)")) {
                    Text(
                        text = tr(
                            "Exportiert alle Vault-Medien (inkl. Ordner), gespeicherten Links und geheimen Notizen in eine passwortgeschützte AES-256-GCM-Datei – ideal für den Handywechsel.",
                            "Exports all Vault media (including folders), saved links, and encrypted notes into a password-protected AES-256-GCM archive — ideal when switching devices."
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )

                    backupBusyText?.let { status ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(status, style = MaterialTheme.typography.labelMedium, color = CyberCyan, fontWeight = FontWeight.SemiBold)
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(5.dp),
                                color = CyberCyan,
                                trackColor = ObsidianSurface
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { showBackupExportPwDialog = true },
                            enabled = backupBusyText == null,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberCyan,
                                contentColor = Color(0xFF041418)
                            )
                        ) {
                            Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(tr("Exportieren", "Export"), fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                SystemDialogGuard.allowTransientSystemDialog(durationMs = 120_000L)
                                openBackupDocLauncher.launch(arrayOf("*/*"))
                            },
                            enabled = backupBusyText == null,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(tr("Importieren", "Import"))
                        }
                    }
                }
            }

            // Section 3: Anonymous Search Engine & Bookmarks
            SettingsSectionCard(title = tr("Anonyme Suche & Daten", "Private Search & Data")) {
                Text(
                    text = tr("Standard-Suchmaschine", "Default Search Engine"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                SearchEngine.entries.forEach { engine ->
                    val selected = settings.searchEngine == engine
                    val engineLabel = engine.displayName
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) CyberCyan.copy(alpha = 0.12f) else ObsidianSurface)
                            .border(
                                1.dp,
                                if (selected) CyberCyan else ObsidianBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                securityPreferences.update { it.copy(searchEngine = engine) }
                                onShowMessage(
                                    trNonCompose(
                                        "Suchmaschine auf ${engine.displayName} geändert.",
                                        "Search engine changed to ${engine.displayName}."
                                    )
                                )
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = engineLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (selected) CyberCyan else TextPrimary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                        )
                        if (selected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = CyberCyan,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(color = ObsidianBorder)

                OutlinedButton(
                    onClick = { showClearBookmarksDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PanicCrimson)
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(tr("Alle gespeicherten Links löschen", "Delete All Saved Links"))
                }
            }

            // Section 4: About Sunglasses, Publisher & Copyright (OfficialMelock)
            SettingsSectionCard(title = tr("Über Sunglasses", "About Sunglasses")) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    SunglassesBrandMark(size = 56.dp)
                    Column {
                        Text(
                            text = "Sunglasses",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Version ${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberCyan
                        )
                        Text(
                            text = "Publisher: ${BuildConfig.PUBLISHER_NAME}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Text(
                    text = BuildConfig.COPYRIGHT_NOTICE,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    fontWeight = FontWeight.SemiBold
                )

                if (BuildConfig.ENABLE_EXTERNAL_DONATIONS) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://ko-fi.com/officialmelock"))
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CyberCyan)
                    ) {
                        Text(
                            text = tr(
                                "☕ Projekt freiwillig auf Ko-fi unterstützen",
                                "☕ Voluntarily support this project on Ko-fi"
                            ),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Text(
                    text = tr(
                        "Hinweis zur Anonymität: Sunglasses blockiert Tracker, Werbung, Downloads, Skript-Redirects und löscht lokale Spuren vollständig. Um zusätzlich deine öffentliche IP-Adresse vor Websites und dem Internetanbieter zu verbergen, empfiehlt sich die Kombination mit einem vertrauenswürdigen VPN oder Orbot (Tor).",
                        "Privacy Notice: Sunglasses blocks trackers, ads, unsolicited downloads, and script redirects while wiping local traces completely. To also hide your public IP address from websites and your ISP, pair Sunglasses with a trusted VPN or Orbot (Tor)."
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted
                )
            }

            Spacer(modifier = Modifier.height(72.dp))
        }
    }

    if (showTargetAppDialog) {
        val installedApps = remember(lang) { PanicSwitchManager.listInstalledSwitchTargets(context) }
        SwitchTargetPickerDialog(
            apps = installedApps,
            selectedPackage = settings.quickSwitchPackage,
            onSelect = { target ->
                securityPreferences.update {
                    it.copy(
                        quickSwitchPackage = target.packageName,
                        quickSwitchLabel = target.label
                    )
                }
                showTargetAppDialog = false
                onShowMessage(
                    trNonCompose(
                        "Sofort-Wechsel-Ziel: ${target.label}",
                        "Quick-Switch target: ${target.label}"
                    )
                )
            },
            onDismiss = { showTargetAppDialog = false }
        )
    }

    if (showChangePasswordDialog) {
        ChangePasswordDialog(
            authManager = authManager,
            onDismiss = { showChangePasswordDialog = false },
            onPasswordChanged = {
                showChangePasswordDialog = false
                onShowMessage(
                    trNonCompose(
                        "Master-Passwort erfolgreich geändert.",
                        "Master password updated successfully."
                    )
                )
            }
        )
    }

    if (showDecoyPasswordDialog && !isDecoyMode) {
        DecoyPasswordDialog(
            authManager = authManager,
            isCurrentlyConfigured = isDecoyConfigured,
            onDismiss = { showDecoyPasswordDialog = false },
            onSaved = {
                isDecoyConfigured = authManager.isDecoyPasswordConfigured()
                showDecoyPasswordDialog = false
                onShowMessage(
                    trNonCompose(
                        "Köder-Passwort sicher gespeichert.",
                        "Decoy password saved securely."
                    )
                )
            },
            onRemoved = {
                isDecoyConfigured = authManager.isDecoyPasswordConfigured()
                showDecoyPasswordDialog = false
                onShowMessage(
                    trNonCompose(
                        "Köder-Passwort entfernt.",
                        "Decoy password removed."
                    )
                )
            }
        )
    }

    if (showSilentEmailDialog && !isDecoyMode) {
        SilentEmailSetupDialog(
            initial = silentEmailConfig,
            onDismiss = { showSilentEmailDialog = false },
            onSave = { updated ->
                silentEmailConfigStore.saveConfig(updated)
                if (updated.enabled && updated.isComplete && !settings.intruderSelfieEnabled) {
                    val hasCam = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.CAMERA
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasCam) {
                        securityPreferences.update { it.copy(intruderSelfieEnabled = true) }
                    }
                }
                showSilentEmailDialog = false
                onShowMessage(
                    if (updated.enabled) {
                        trNonCompose(
                            "Stiller E-Mail-Alarm gespeichert (${updated.effectiveRecipient}).",
                            "Silent email alert saved (${updated.effectiveRecipient})."
                        )
                    } else {
                        trNonCompose(
                            "E-Mail-Einstellungen gespeichert (derzeit deaktiviert).",
                            "Email settings saved (currently disabled)."
                        )
                    }
                )
            }
        )
    }

    if (showWhatsAppContactDialog && !isDecoyMode) {
        WhatsAppContactDialog(
            initialName = settings.intruderWhatsappName,
            initialPhone = settings.intruderWhatsappPhone,
            onDismiss = { showWhatsAppContactDialog = false },
            onSave = { name, phone ->
                securityPreferences.update {
                    it.copy(
                        intruderWhatsappName = name.trim(),
                        intruderWhatsappPhone = phone.trim()
                    )
                }
                showWhatsAppContactDialog = false
                onShowMessage(
                    if (phone.isBlank()) {
                        trNonCompose("WhatsApp-Notfallkontakt entfernt.", "WhatsApp emergency contact removed.")
                    } else {
                        trNonCompose("WhatsApp-Kontakt gespeichert.", "WhatsApp contact saved.")
                    }
                )
            }
        )
    }

    if (showBackupExportPwDialog && !isDecoyMode) {
        BackupPasswordDialog(
            isRestoreMode = false,
            onDismiss = { showBackupExportPwDialog = false },
            onConfirm = { pw ->
                showBackupExportPwDialog = false
                pendingExportPassword = pw
                val dateTag = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
                SystemDialogGuard.allowTransientSystemDialog(durationMs = 120_000L)
                createBackupDocLauncher.launch("Sunglasses_Backup_$dateTag.sgbackup")
            }
        )
    }

    pendingRestoreUri?.let { restoreUri ->
        BackupPasswordDialog(
            isRestoreMode = true,
            onDismiss = { pendingRestoreUri = null },
            onConfirm = { pw ->
                pendingRestoreUri = null
                backupBusyText = trNonCompose(
                    "Entschlüssle & prüfe Backup...",
                    "Decrypting & verifying backup..."
                )
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        VaultBackupManager.restoreEncryptedBackup(
                            context = context,
                            sourceUri = restoreUri,
                            backupPassword = pw,
                            vaultRepository = vaultRepository,
                            bookmarkRepository = bookmarkRepository,
                            notesRepository = notesRepository,
                            onStatus = { status -> scope.launch { backupBusyText = status } }
                        )
                    }
                    backupBusyText = null
                    res.onSuccess { rep ->
                        onShowMessage(
                            trNonCompose(
                                "Wiederhergestellt: ${rep.vaultCount} Vault-Dateien, ${rep.bookmarkCount} Links & ${rep.noteCount} Notizen.",
                                "Restored: ${rep.vaultCount} vault files, ${rep.bookmarkCount} links & ${rep.noteCount} notes."
                            )
                        )
                    }.onFailure { err ->
                        onShowMessage(
                            err.message ?: trNonCompose(
                                "Backup-Wiederherstellung fehlgeschlagen.",
                                "Backup restore failed."
                            )
                        )
                    }
                }
            }
        )
    }

    if (showClearBookmarksDialog) {
        AlertDialog(
            onDismissRequest = { showClearBookmarksDialog = false },
            containerColor = ObsidianSurface,
            title = { Text(tr("Alle Links löschen?", "Delete All Links?"), color = TextPrimary) },
            text = {
                Text(
                    tr(
                        "Möchtest du alle gespeicherten Links unwiderruflich aus dem verschlüsselten Tresor entfernen?",
                        "Do you want to permanently remove all saved links from the encrypted vault?"
                    ),
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!isDecoyMode) {
                            bookmarkRepository.clearAll()
                        }
                        showClearBookmarksDialog = false
                        onShowMessage(
                            trNonCompose(
                                "Alle gespeicherten Links gelöscht.",
                                "All saved links deleted."
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PanicCrimson)
                ) {
                    Text(tr("Löschen", "Delete"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearBookmarksDialog = false }) {
                    Text(tr("Abbrechen", "Cancel"), color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(ObsidianCard)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = CyberCyan,
            fontWeight = FontWeight.Bold
        )
        content()
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF041418),
                checkedTrackColor = CyberCyan
            )
        )
    }
}

@Composable
private fun SwitchTargetPickerDialog(
    apps: List<SwitchTargetApp>,
    selectedPackage: String,
    onSelect: (SwitchTargetApp) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) apps else apps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text(tr("Ziel-App wählen", "Select Target App"), color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(tr("App suchen...", "Search app...")) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        val isSelected = app.packageName == selectedPackage
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) CyberCyan.copy(alpha = 0.16f) else ObsidianCard)
                                .clickable { onSelect(app) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.label,
                                    color = if (isSelected) CyberCyan else TextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                if (!app.packageName.startsWith("__")) {
                                    Text(
                                        text = app.packageName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextMuted
                                    )
                                }
                            }
                            if (isSelected) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = CyberCyan)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Schließen", "Close"), color = CyberCyan)
            }
        }
    )
}

@Composable
private fun ChangePasswordDialog(
    authManager: AuthManager,
    onDismiss: () -> Unit,
    onPasswordChanged: () -> Unit
) {
    var currentPw by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    var confirmPw by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text(tr("Master-Passwort ändern", "Change Master Password"), color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = currentPw,
                    onValueChange = { currentPw = it; error = null },
                    singleLine = true,
                    label = { Text(tr("Aktuelles Passwort", "Current Password")) },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newPw,
                    onValueChange = { newPw = it; error = null },
                    singleLine = true,
                    label = { Text(tr("Neues Passwort", "New Password")) },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPw,
                    onValueChange = { confirmPw = it; error = null },
                    singleLine = true,
                    label = { Text(tr("Neues Passwort bestätigen", "Confirm New Password")) },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Text(it, color = PanicCrimson, style = MaterialTheme.typography.labelMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (newPw != confirmPw) {
                        error = trNonCompose(
                            "Die neuen Passwörter stimmen nicht überein.",
                            "The new passwords do not match."
                        )
                        return@Button
                    }
                    authManager.changePassword(currentPw, newPw)
                        .onSuccess { onPasswordChanged() }
                        .onFailure {
                            error = it.message ?: trNonCompose(
                                "Fehler beim Ändern.",
                                "Failed to change password."
                            )
                        }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyberCyan,
                    contentColor = Color(0xFF041418)
                )
            ) {
                Text(tr("Speichern", "Save"), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Abbrechen", "Cancel"), color = TextSecondary)
            }
        }
    )
}

@Composable
private fun DecoyPasswordDialog(
    authManager: AuthManager,
    isCurrentlyConfigured: Boolean,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    onRemoved: () -> Unit
) {
    var realPw by remember { mutableStateOf("") }
    var decoyPw by remember { mutableStateOf("") }
    var confirmDecoyPw by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = {
            Text(
                text = if (isCurrentlyConfigured) {
                    tr("Köder-Passwort verwalten", "Manage Decoy Password")
                } else {
                    tr("Köder-Passwort einrichten", "Set Up Decoy Password")
                },
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = tr(
                        "Gibst du beim Entsperren dieses Zweit-Passwort ein, öffnet sich Sunglasses ganz normal – aber mit leerem Vault, 0 gespeicherten Links und ohne deine offenen Browser-Tabs.",
                        "Unlocking with this secondary password opens Sunglasses normally — but with an empty Vault, 0 saved links, and none of your real browser tabs."
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = realPw,
                    onValueChange = { realPw = it; error = null },
                    singleLine = true,
                    label = { Text(tr("Echtes Master-Passwort", "Real Master Password")) },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = decoyPw,
                    onValueChange = { decoyPw = it; error = null },
                    singleLine = true,
                    label = { Text(tr("Neues Köder-Passwort (mind. 6 Zeichen)", "New Decoy Password (min. 6 chars)")) },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmDecoyPw,
                    onValueChange = { confirmDecoyPw = it; error = null },
                    singleLine = true,
                    label = { Text(tr("Köder-Passwort bestätigen", "Confirm Decoy Password")) },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Text(it, color = PanicCrimson, style = MaterialTheme.typography.labelMedium)
                }
                if (isCurrentlyConfigured) {
                    OutlinedButton(
                        onClick = {
                            authManager.removeDecoyPassword(realPw)
                                .onSuccess { onRemoved() }
                                .onFailure {
                                    error = it.message ?: trNonCompose(
                                        "Entfernen fehlgeschlagen.",
                                        "Failed to remove decoy password."
                                    )
                                }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PanicCrimson)
                    ) {
                        Text(tr("Köder-Passwort deaktivieren", "Disable Decoy Password"), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (decoyPw != confirmDecoyPw) {
                        error = trNonCompose(
                            "Die Köder-Passwörter stimmen nicht überein.",
                            "Decoy passwords do not match."
                        )
                        return@Button
                    }
                    authManager.setupDecoyPassword(realPw, decoyPw)
                        .onSuccess { onSaved() }
                        .onFailure {
                            error = it.message ?: trNonCompose(
                                "Speichern fehlgeschlagen.",
                                "Failed to save decoy password."
                            )
                        }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyberCyan,
                    contentColor = Color(0xFF041418)
                )
            ) {
                Text(tr("Speichern", "Save"), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Abbrechen", "Cancel"), color = TextSecondary)
            }
        }
    )
}

@Composable
private fun WhatsAppContactDialog(
    initialName: String,
    initialPhone: String,
    onDismiss: () -> Unit,
    onSave: (name: String, phone: String) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initialName) }
    var phone by remember { mutableStateOf(initialPhone) }
    var error by remember { mutableStateOf<String?>(null) }

    // System phone picker needs ZERO READ_CONTACTS permission (temporary single-URI grant by Android!)
    val contactPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        SystemDialogGuard.clear()
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        try {
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx).orEmpty()
                    if (numIdx >= 0) phone = cursor.getString(numIdx).orEmpty()
                    error = null
                }
            }
        } catch (_: Exception) {
            error = trNonCompose(
                "Kontakt konnte nicht ausgelesen werden – Nummer bitte manuell eingeben.",
                "Could not read contact — please enter the number manually."
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text(tr("WhatsApp-Notfallkontakt", "WhatsApp Emergency Contact"), color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        val pickIntent = Intent(
                            Intent.ACTION_PICK,
                            ContactsContract.CommonDataKinds.Phone.CONTENT_URI
                        )
                        SystemDialogGuard.allowTransientSystemDialog(durationMs = 90_000L)
                        contactPicker.launch(pickIntent)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Contacts, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(tr("Aus Kontakten auswählen", "Pick from Contacts"), color = CyberCyan, fontWeight = FontWeight.SemiBold)
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text(tr("Name (z. B. Zweithandy / Partner)", "Name (e.g. Spare Phone / Partner)")) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it; error = null },
                    singleLine = true,
                    label = { Text(tr("WhatsApp-Nummer (z. B. +49 170 ...)", "WhatsApp Number (e.g. +1 555 ...)")) },
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(it, color = PanicCrimson, style = MaterialTheme.typography.labelMedium) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (phone.isNotBlank() && IntruderAlertStore.formatWhatsappJid(phone) == null) {
                        error = trNonCompose(
                            "Bitte gültige Telefonnummer (mind. 7 Ziffern) eingeben.",
                            "Please enter a valid phone number (at least 7 digits)."
                        )
                        return@Button
                    }
                    onSave(name, phone)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ShieldEmerald,
                    contentColor = Color(0xFF041B12)
                )
            ) {
                Text(tr("Speichern", "Save"), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel"), color = TextSecondary) }
        }
    )
}

@Composable
private fun BackupPasswordDialog(
    isRestoreMode: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var pw by remember { mutableStateOf("") }
    var confirmPw by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = {
            Text(
                text = if (isRestoreMode) {
                    tr("Backup entschlüsseln", "Decrypt Backup")
                } else {
                    tr("Backup-Passwort festlegen", "Set Backup Password")
                },
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isRestoreMode) {
                        tr(
                            "Gib das Passwort ein, mit dem diese .sgbackup-Datei verschlüsselt wurde.",
                            "Enter the password used to encrypt this .sgbackup file."
                        )
                    } else {
                        tr(
                            "Merke dir dieses Backup-Passwort gut – nur damit kannst du deine Daten auf einem neuen Handy wiederherstellen!",
                            "Remember this backup password carefully — you can only restore your data on a new device with it!"
                        )
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = pw,
                    onValueChange = { pw = it; error = null },
                    singleLine = true,
                    label = {
                        Text(
                            tr(
                                "Backup-Passwort (mind. ${BackupCrypto.MIN_BACKUP_PASSWORD_LENGTH} Zeichen)",
                                "Backup Password (min. ${BackupCrypto.MIN_BACKUP_PASSWORD_LENGTH} chars)"
                            )
                        )
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (!isRestoreMode) {
                    OutlinedTextField(
                        value = confirmPw,
                        onValueChange = { confirmPw = it; error = null },
                        singleLine = true,
                        label = { Text(tr("Backup-Passwort bestätigen", "Confirm Backup Password")) },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                error?.let { Text(it, color = PanicCrimson, style = MaterialTheme.typography.labelMedium) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!isRestoreMode && pw.length < BackupCrypto.MIN_BACKUP_PASSWORD_LENGTH) {
                        error = trNonCompose(
                            "Mindestens ${BackupCrypto.MIN_BACKUP_PASSWORD_LENGTH} Zeichen erforderlich.",
                            "At least ${BackupCrypto.MIN_BACKUP_PASSWORD_LENGTH} characters required."
                        )
                        return@Button
                    }
                    if (!isRestoreMode && pw != confirmPw) {
                        error = trNonCompose(
                            "Die Backup-Passwörter stimmen nicht überein.",
                            "Backup passwords do not match."
                        )
                        return@Button
                    }
                    if (isRestoreMode && pw.isEmpty()) {
                        error = trNonCompose("Bitte Passwort eingeben.", "Please enter password.")
                        return@Button
                    }
                    onConfirm(pw)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyberCyan,
                    contentColor = Color(0xFF041418)
                )
            ) {
                Text(
                    if (isRestoreMode) tr("Wiederherstellen", "Restore") else tr("Weiter & speichern", "Continue & Save"),
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel"), color = TextSecondary) }
        }
    )
}

@Composable
private fun SilentEmailSetupDialog(
    initial: SilentEmailConfig,
    onDismiss: () -> Unit,
    onSave: (SilentEmailConfig) -> Unit
) {
    val scope = rememberCoroutineScope()
    val initialPreset = SmtpProviderPreset.entries.firstOrNull {
        it.host.equals(initial.smtpHost, ignoreCase = true) && it.host.isNotEmpty()
    } ?: SmtpProviderPreset.GMAIL

    var enabled by remember { mutableStateOf(if (initial.isComplete) initial.enabled else true) }
    var selectedPreset by remember { mutableStateOf(initialPreset) }
    var host by remember { mutableStateOf(initial.smtpHost.ifBlank { initialPreset.host }) }
    var portText by remember { mutableStateOf(initial.smtpPort.toString()) }
    var useImplicitTls by remember { mutableStateOf(initial.useImplicitTls) }
    var username by remember { mutableStateOf(initial.username) }
    var password by remember { mutableStateOf(initial.password) }
    var recipient by remember { mutableStateOf(initial.recipientEmail) }

    var isTesting by remember { mutableStateOf(false) }
    var testMessage by remember { mutableStateOf<String?>(null) }
    var testSuccess by remember { mutableStateOf(false) }

    fun buildDraftConfig(): SilentEmailConfig {
        return SilentEmailConfig(
            enabled = enabled,
            smtpHost = host.trim(),
            smtpPort = portText.trim().toIntOrNull() ?: 465,
            useImplicitTls = useImplicitTls,
            username = username.trim(),
            password = password,
            recipientEmail = recipient.trim()
        )
    }

    AlertDialog(
        onDismissRequest = { if (!isTesting) onDismiss() },
        containerColor = ObsidianSurface,
        title = {
            Text(
                text = tr("Stiller Einbrecher-E-Mail-Versand", "Silent Intruder Email Dispatch"),
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingSwitchRow(
                    title = tr("Foto sofort still per E-Mail senden", "Email photo silently & immediately"),
                    subtitle = tr(
                        "Verschickt das Selfie unsichtbar per TLS-SMTP im Hintergrund",
                        "Sends the selfie invisibly via TLS-SMTP in the background"
                    ),
                    checked = enabled,
                    onCheckedChange = { enabled = it }
                )

                Text(
                    text = tr("E-Mail-Anbieter (Vorlage wählen):", "Email Provider (choose preset):"),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    fontWeight = FontWeight.SemiBold
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SmtpProviderPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = selectedPreset == preset,
                            onClick = {
                                selectedPreset = preset
                                if (preset.host.isNotEmpty()) {
                                    host = preset.host
                                    portText = preset.port.toString()
                                    useImplicitTls = preset.useImplicitTls
                                }
                                testMessage = null
                            },
                            label = { Text(preset.displayName) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyberCyan.copy(alpha = 0.2f),
                                selectedLabelColor = CyberCyan,
                                containerColor = ObsidianCard,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }

                Text(
                    text = selectedPreset.setupHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = CyberCyan
                )

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it; testMessage = null },
                    singleLine = true,
                    label = { Text(tr("Absender-E-Mail (dein Konto)", "Sender Email (your account)")) },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; testMessage = null },
                    singleLine = true,
                    label = { Text(tr("SMTP- / App-Passwort (verschlüsselt)", "SMTP / App Password (encrypted)")) },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = recipient,
                    onValueChange = { recipient = it; testMessage = null },
                    singleLine = true,
                    label = { Text(tr("Empfänger-E-Mail (leer = an dich selbst)", "Recipient Email (blank = yourself)")) },
                    modifier = Modifier.fillMaxWidth()
                )

                if (selectedPreset == SmtpProviderPreset.CUSTOM) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = host,
                            onValueChange = { host = it },
                            singleLine = true,
                            label = { Text(tr("SMTP-Host", "SMTP Host")) },
                            modifier = Modifier.weight(1.7f)
                        )
                        OutlinedTextField(
                            value = portText,
                            onValueChange = {
                                portText = it.filter { ch -> ch.isDigit() }.take(5)
                                if (portText == "465") useImplicitTls = true
                                if (portText == "587") useImplicitTls = false
                            },
                            singleLine = true,
                            label = { Text("Port") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Live Test Email Button
                OutlinedButton(
                    onClick = {
                        val draft = buildDraftConfig()
                        if (!draft.isComplete) {
                            testSuccess = false
                            testMessage = trNonCompose(
                                "Bitte zuerst Absender-E-Mail, Passwort und SMTP-Host ausfüllen.",
                                "Please fill in sender email, password, and SMTP host first."
                            )
                            return@OutlinedButton
                        }
                        isTesting = true
                        testMessage = trNonCompose(
                            "Verbinde verschlüsselt mit ${draft.smtpHost}:${draft.smtpPort}...",
                            "Connecting securely to ${draft.smtpHost}:${draft.smtpPort}..."
                        )
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                SilentEmailSender.sendEmail(
                                    config = draft,
                                    subject = trNonCompose(
                                        "✓ Sunglasses Test-Alarm erfolgreich",
                                        "✓ Sunglasses Test Alert Successful"
                                    ),
                                    bodyText = trNonCompose(
                                        "Hallo!\n\nDein stiller Einbrecher-E-Mail-Versand in Sunglasses funktioniert einwandfrei.\nAb sofort wird bei ausgelöstem Einbrecher-Selfie automatisch & lautlos das Beweisfoto im Anhang an diese Adresse gesendet.\n\n— Sunglasses Security (OfficialMelock)",
                                        "Hello!\n\nYour silent Intruder Email dispatch in Sunglasses is working properly.\nFrom now on, whenever an Intruder Selfie is triggered, the evidence photo will automatically be emailed silently as an attachment to this address.\n\n— Sunglasses Security (OfficialMelock)"
                                    )
                                )
                            }
                            isTesting = false
                            res.onSuccess {
                                testSuccess = true
                                testMessage = trNonCompose(
                                    "✓ Test-E-Mail erfolgreich an ${draft.effectiveRecipient} gesendet!",
                                    "✓ Test email successfully sent to ${draft.effectiveRecipient}!"
                                )
                            }.onFailure { err ->
                                testSuccess = false
                                testMessage = err.message ?: trNonCompose(
                                    "Versand fehlgeschlagen.",
                                    "Delivery failed."
                                )
                            }
                        }
                    },
                    enabled = !isTesting,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Send, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = if (isTesting) {
                            tr("Sende Test-E-Mail...", "Sending test email...")
                        } else {
                            tr("Test-E-Mail jetzt senden", "Send Test Email Now")
                        },
                        color = CyberCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (isTesting) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(4.dp),
                        color = CyberCyan,
                        trackColor = ObsidianCard
                    )
                }

                testMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (testSuccess) ShieldEmerald else PanicCrimson,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val draft = buildDraftConfig()
                    if (draft.enabled && !draft.isComplete) {
                        testSuccess = false
                        testMessage = trNonCompose(
                            "Bitte Absender-E-Mail, App-Passwort und gültigen Server eingeben.",
                            "Please enter sender email, app password, and a valid server."
                        )
                        return@Button
                    }
                    onSave(draft)
                },
                enabled = !isTesting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ShieldEmerald,
                    contentColor = Color(0xFF041B12)
                )
            ) {
                Text(tr("Speichern", "Save"), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isTesting) {
                Text(tr("Abbrechen", "Cancel"), color = TextSecondary)
            }
        }
    )
}
