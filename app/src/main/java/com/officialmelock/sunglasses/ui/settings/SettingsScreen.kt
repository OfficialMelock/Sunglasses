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
            onShowMessage("Einbrecher-Selfie aktiviert!")
        } else {
            securityPreferences.update { it.copy(intruderSelfieEnabled = false) }
            onShowMessage("Kamera-Berechtigung erforderlich für Einbrecher-Selfie.")
        }
    }

    val createBackupDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        SystemDialogGuard.clear()
        val pw = pendingExportPassword
        pendingExportPassword = null
        if (uri == null || pw.isNullOrEmpty() || isDecoyMode) return@rememberLauncherForActivityResult
        backupBusyText = "Starte verschlüsselten Export (.sgbackup)..."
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
                    "Backup gespeichert: ${rep.vaultCount} Vault-Dateien, ${rep.bookmarkCount} Links & ${rep.noteCount} Notizen."
                )
            }.onFailure { err ->
                onShowMessage(err.message ?: "Backup-Export fehlgeschlagen.")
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
                        text = "Einstellungen",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Sicherheit, Schnellwechsel & Privatsphäre",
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
                        contentDescription = "Sofort-Wechsel",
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
            // Section 1: Instant Quick-Switch (Panic Escape)
            SettingsSectionCard(title = "Sofort-Wechsel (App-Tarnung)") {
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
                                text = "Ziel-App für Sofort-Wechsel",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = settings.quickSwitchLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = CyberCyan
                            )
                        }
                    }
                    Text(
                        text = "Ändern",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                SettingSwitchRow(
                    title = "Display aus (Timeout / Power-Taste) = Blitz-Wechsel",
                    subtitle = "Schließt & versteckt Sunglasses automatisch, sobald der Bildschirm ausgeht – beim Wiedereinschalten nicht mehr sichtbar",
                    checked = settings.panicSwitchOnScreenOff,
                    onCheckedChange = { enabled ->
                        securityPreferences.update { it.copy(panicSwitchOnScreenOff = enabled) }
                    }
                )

                SettingSwitchRow(
                    title = "Handy umdrehen = Sofort-Wechsel (Flip-to-Escape)",
                    subtitle = "Display nach unten umdrehen sperrt Sunglasses sofort & startet deine Ziel-App",
                    checked = settings.flipToEscapeEnabled,
                    onCheckedChange = { enabled ->
                        securityPreferences.update { it.copy(flipToEscapeEnabled = enabled) }
                    }
                )

                SettingSwitchRow(
                    title = "Fester Schnellwechsel-Button (WEG)",
                    subtitle = "Immer fest verankert & blind erreichbar am rechten Rand über allen Ansichten",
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
                    Text("Sofort-Wechsel jetzt testen", fontWeight = FontWeight.Bold)
                }
            }

            // Section 2: Lock & Access Security
            SettingsSectionCard(title = "Passwort & Zugriffsschutz") {
                SettingSwitchRow(
                    title = "Automatisch sperren im Hintergrund",
                    subtitle = "App sofort sperren, sobald du sie verlässt oder den Bildschirm ausschaltest",
                    checked = settings.autoLockOnBackground,
                    onCheckedChange = { enabled ->
                        securityPreferences.update { it.copy(autoLockOnBackground = enabled) }
                    }
                )

                SettingSwitchRow(
                    title = "Spuren beim Sperren/Wechsel löschen",
                    subtitle = "Löscht Cookies, Cache & Browserverlauf automatisch",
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
                        Text("Passwort ändern")
                    }

                    OutlinedButton(
                        onClick = onManualLock,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Jetzt sperren")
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
                                    text = "Köder-Passwort (Decoy Vault)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (isDecoyConfigured) {
                                        "AKTIV · Öffnet leeren Tresor ohne Links & Tabs"
                                    } else {
                                        "Zweit-Passwort einrichten: zeigt komplett leere App"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isDecoyConfigured) ShieldEmerald else TextSecondary
                                )
                            }
                        }
                        Text(
                            text = if (isDecoyConfigured) "Verwalten" else "Einrichten",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Section 2b: Intruder Selfie & WhatsApp Emergency Contact (strictly hidden in Decoy Mode!)
            if (!isDecoyMode) {
                SettingsSectionCard(title = "Einbrecher-Selfie (Intruder Alert)") {
                    SettingSwitchRow(
                        title = "Lautloses Einbrecher-Foto per Frontkamera",
                        subtitle = "Knipst bei wiederholtem falschem Passwort lautlos ein Foto direkt in den Vault ('Einbrecher-Log')",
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
                            text = "Auslösen nach:",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        listOf(2, 3).forEach { count ->
                            FilterChip(
                                selected = settings.intruderTriggerAttempts == count,
                                onClick = {
                                    securityPreferences.update { it.copy(intruderTriggerAttempts = count) }
                                },
                                label = { Text("$count Fehlversuchen") },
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
                                    text = "Stiller E-Mail-Versand (sofort & unsichtbar)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (silentEmailConfig.enabled && silentEmailConfig.isComplete) {
                                        "AKTIV · Sendet Beweisfoto still an ${silentEmailConfig.effectiveRecipient}"
                                    } else {
                                        "Einrichten · Schickt Foto sofort per TLS-E-Mail im Hintergrund"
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
                            text = if (silentEmailConfig.isComplete) "Ändern" else "Einrichten",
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
                                    text = "Zusätzlich: WhatsApp-Notfallkontakt (1-Tipp)",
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
                                        "Optionaler Kontakt für schnelles Weiterleiten nach Login"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (settings.intruderWhatsappPhone.isNotBlank()) ShieldEmerald else TextSecondary
                                )
                            }
                        }
                        Text(
                            text = if (settings.intruderWhatsappPhone.isNotBlank()) "Ändern" else "Wählen",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = "Sofort-Versand: Ist der stille E-Mail-Versand eingerichtet, sendet Sunglasses das Frontkamera-Foto sofort nach dem Fehlversuch komplett unsichtbar per TLS-SMTP im Hintergrund – der Einbrecher bemerkt nichts.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }

                // Section 2c: Encrypted Offline Backup (.sgbackup) — strictly hidden in Decoy Mode!
                SettingsSectionCard(title = "Verschlüsseltes Backup (.sgbackup)") {
                    Text(
                        text = "Exportiert alle Vault-Medien (inkl. Ordner), gespeicherten Links und geheimen Notizen in eine passwortgeschützte AES-256-GCM-Datei – ideal für den Handywechsel.",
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
                            Text("Exportieren", fontWeight = FontWeight.Bold)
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
                            Text("Importieren")
                        }
                    }
                }
            }

            // Section 3: Anonymous Search Engine & Bookmarks
            SettingsSectionCard(title = "Anonyme Suche & Daten") {
                Text(
                    text = "Standard-Suchmaschine",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                SearchEngine.entries.forEach { engine ->
                    val selected = settings.searchEngine == engine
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
                                onShowMessage("Suchmaschine auf ${engine.displayName} geändert.")
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = engine.displayName,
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
                    Text("Alle gespeicherten Links löschen")
                }
            }

            // Section 4: About Sunglasses, Publisher & Copyright (OfficialMelock)
            SettingsSectionCard(title = "Über Sunglasses") {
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
                        text = "☕ Projekt freiwillig auf Ko-fi unterstützen",
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Text(
                    text = "Hinweis zur Anonymität: Sunglasses blockiert Tracker, Werbung, Downloads, Skript-Redirects und löscht lokale Spuren vollständig. Um zusätzlich deine öffentliche IP-Adresse vor Websites und dem Internetanbieter zu verbergen, empfiehlt sich die Kombination mit einem vertrauenswürdigen VPN oder Orbot (Tor).",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted
                )
            }

            Spacer(modifier = Modifier.height(72.dp))
        }
    }

    if (showTargetAppDialog) {
        val installedApps = remember { PanicSwitchManager.listInstalledSwitchTargets(context) }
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
                onShowMessage("Sofort-Wechsel-Ziel: ${target.label}")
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
                onShowMessage("Master-Passwort erfolgreich geändert.")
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
                onShowMessage("Köder-Passwort sicher gespeichert.")
            },
            onRemoved = {
                isDecoyConfigured = authManager.isDecoyPasswordConfigured()
                showDecoyPasswordDialog = false
                onShowMessage("Köder-Passwort entfernt.")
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
                        "Stiller E-Mail-Alarm gespeichert (${updated.effectiveRecipient})."
                    } else {
                        "E-Mail-Einstellungen gespeichert (derzeit deaktiviert)."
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
                    if (phone.isBlank()) "WhatsApp-Notfallkontakt entfernt." else "WhatsApp-Kontakt gespeichert."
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
                backupBusyText = "Entschlüssle & prüfe Backup..."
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
                            "Wiederhergestellt: ${rep.vaultCount} Vault-Dateien, ${rep.bookmarkCount} Links & ${rep.noteCount} Notizen."
                        )
                    }.onFailure { err ->
                        onShowMessage(err.message ?: "Backup-Wiederherstellung fehlgeschlagen.")
                    }
                }
            }
        )
    }

    if (showClearBookmarksDialog) {
        AlertDialog(
            onDismissRequest = { showClearBookmarksDialog = false },
            containerColor = ObsidianSurface,
            title = { Text("Alle Links löschen?", color = TextPrimary) },
            text = {
                Text(
                    "Möchtest du alle gespeicherten Links unwiderruflich aus dem verschlüsselten Tresor entfernen?",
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
                        onShowMessage("Alle gespeicherten Links gelöscht.")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PanicCrimson)
                ) {
                    Text("Löschen")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearBookmarksDialog = false }) {
                    Text("Abbrechen", color = TextSecondary)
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
        title = { Text("Ziel-App wählen", color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("App suchen...") },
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
                Text("Schließen", color = CyberCyan)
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
        title = { Text("Master-Passwort ändern", color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = currentPw,
                    onValueChange = { currentPw = it; error = null },
                    singleLine = true,
                    label = { Text("Aktuelles Passwort") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newPw,
                    onValueChange = { newPw = it; error = null },
                    singleLine = true,
                    label = { Text("Neues Passwort") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPw,
                    onValueChange = { confirmPw = it; error = null },
                    singleLine = true,
                    label = { Text("Neues Passwort bestätigen") },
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
                        error = "Die neuen Passwörter stimmen nicht überein."
                        return@Button
                    }
                    authManager.changePassword(currentPw, newPw)
                        .onSuccess { onPasswordChanged() }
                        .onFailure { error = it.message ?: "Fehler beim Ändern." }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyberCyan,
                    contentColor = Color(0xFF041418)
                )
            ) {
                Text("Speichern", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Abbrechen", color = TextSecondary)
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
                text = if (isCurrentlyConfigured) "Köder-Passwort verwalten" else "Köder-Passwort einrichten",
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Gibst du beim Entsperren dieses Zweit-Passwort ein, öffnet sich Sunglasses ganz normal – aber mit leerem Vault, 0 gespeicherten Links und ohne deine offenen Browser-Tabs.",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = realPw,
                    onValueChange = { realPw = it; error = null },
                    singleLine = true,
                    label = { Text("Echtes Master-Passwort") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = decoyPw,
                    onValueChange = { decoyPw = it; error = null },
                    singleLine = true,
                    label = { Text("Neues Köder-Passwort (mind. 6 Zeichen)") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmDecoyPw,
                    onValueChange = { confirmDecoyPw = it; error = null },
                    singleLine = true,
                    label = { Text("Köder-Passwort bestätigen") },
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
                                .onFailure { error = it.message ?: "Entfernen fehlgeschlagen." }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PanicCrimson)
                    ) {
                        Text("Köder-Passwort deaktivieren", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (decoyPw != confirmDecoyPw) {
                        error = "Die Köder-Passwörter stimmen nicht überein."
                        return@Button
                    }
                    authManager.setupDecoyPassword(realPw, decoyPw)
                        .onSuccess { onSaved() }
                        .onFailure { error = it.message ?: "Speichern fehlgeschlagen." }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyberCyan,
                    contentColor = Color(0xFF041418)
                )
            ) {
                Text("Speichern", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Abbrechen", color = TextSecondary)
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
            error = "Kontakt konnte nicht ausgelesen werden – Nummer bitte manuell eingeben."
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text("WhatsApp-Notfallkontakt", color = TextPrimary, fontWeight = FontWeight.Bold) },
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
                    Text("Aus Kontakten auswählen", color = CyberCyan, fontWeight = FontWeight.SemiBold)
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Name (z. B. Zweithandy / Partner)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it; error = null },
                    singleLine = true,
                    label = { Text("WhatsApp-Nummer (z. B. +49 170 ...)") },
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(it, color = PanicCrimson, style = MaterialTheme.typography.labelMedium) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (phone.isNotBlank() && IntruderAlertStore.formatWhatsappJid(phone) == null) {
                        error = "Bitte gültige Telefonnummer (mind. 7 Ziffern) eingeben."
                        return@Button
                    }
                    onSave(name, phone)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ShieldEmerald,
                    contentColor = Color(0xFF041B12)
                )
            ) {
                Text("Speichern", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen", color = TextSecondary) }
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
                text = if (isRestoreMode) "Backup entschlüsseln" else "Backup-Passwort festlegen",
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isRestoreMode) {
                        "Gib das Passwort ein, mit dem diese .sgbackup-Datei verschlüsselt wurde."
                    } else {
                        "Merke dir dieses Backup-Passwort gut – nur damit kannst du deine Daten auf einem neuen Handy wiederherstellen!"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = pw,
                    onValueChange = { pw = it; error = null },
                    singleLine = true,
                    label = { Text("Backup-Passwort (mind. ${BackupCrypto.MIN_BACKUP_PASSWORD_LENGTH} Zeichen)") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (!isRestoreMode) {
                    OutlinedTextField(
                        value = confirmPw,
                        onValueChange = { confirmPw = it; error = null },
                        singleLine = true,
                        label = { Text("Backup-Passwort bestätigen") },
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
                        error = "Mindestens ${BackupCrypto.MIN_BACKUP_PASSWORD_LENGTH} Zeichen erforderlich."
                        return@Button
                    }
                    if (!isRestoreMode && pw != confirmPw) {
                        error = "Die Backup-Passwörter stimmen nicht überein."
                        return@Button
                    }
                    if (isRestoreMode && pw.isEmpty()) {
                        error = "Bitte Passwort eingeben."
                        return@Button
                    }
                    onConfirm(pw)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyberCyan,
                    contentColor = Color(0xFF041418)
                )
            ) {
                Text(if (isRestoreMode) "Wiederherstellen" else "Weiter & speichern", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen", color = TextSecondary) }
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
                text = "Stiller Einbrecher-E-Mail-Versand",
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
                    title = "Foto sofort still per E-Mail senden",
                    subtitle = "Verschickt das Selfie unsichtbar per TLS-SMTP im Hintergrund",
                    checked = enabled,
                    onCheckedChange = { enabled = it }
                )

                Text(
                    text = "E-Mail-Anbieter (Vorlage wählen):",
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
                    label = { Text("Absender-E-Mail (dein Konto)") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; testMessage = null },
                    singleLine = true,
                    label = { Text("SMTP- / App-Passwort (verschlüsselt)") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = recipient,
                    onValueChange = { recipient = it; testMessage = null },
                    singleLine = true,
                    label = { Text("Empfänger-E-Mail (leer = an dich selbst)") },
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
                            label = { Text("SMTP-Host") },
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
                            testMessage = "Bitte zuerst Absender-E-Mail, Passwort und SMTP-Host ausfüllen."
                            return@OutlinedButton
                        }
                        isTesting = true
                        testMessage = "Verbinde verschlüsselt mit ${draft.smtpHost}:${draft.smtpPort}..."
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                SilentEmailSender.sendEmail(
                                    config = draft,
                                    subject = "✓ Sunglasses Test-Alarm erfolgreich",
                                    bodyText = "Hallo!\n\nDein stiller Einbrecher-E-Mail-Versand in Sunglasses funktioniert einwandfrei.\nAb sofort wird bei ausgelöstem Einbrecher-Selfie automatisch & lautlos das Beweisfoto im Anhang an diese Adresse gesendet.\n\n— Sunglasses Security (OfficialMelock)"
                                )
                            }
                            isTesting = false
                            res.onSuccess {
                                testSuccess = true
                                testMessage = "✓ Test-E-Mail erfolgreich an ${draft.effectiveRecipient} gesendet!"
                            }.onFailure { err ->
                                testSuccess = false
                                testMessage = err.message ?: "Versand fehlgeschlagen."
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
                        text = if (isTesting) "Sende Test-E-Mail..." else "Test-E-Mail jetzt senden",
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
                        testMessage = "Bitte Absender-E-Mail, App-Passwort und gültigen Server eingeben."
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
                Text("Speichern", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isTesting) {
                Text("Abbrechen", color = TextSecondary)
            }
        }
    )
}
