// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.ui.exif

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.officialmelock.sunglasses.i18n.LocalAppLang
import com.officialmelock.sunglasses.i18n.tr
import com.officialmelock.sunglasses.i18n.trNonCompose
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
import com.officialmelock.sunglasses.ui.vault.formatFileSize
import com.officialmelock.sunglasses.vault.ImageExifReport
import com.officialmelock.sunglasses.vault.VaultItem
import com.officialmelock.sunglasses.vault.VaultMediaType
import com.officialmelock.sunglasses.vault.VaultRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Modul 05: EXIF & GPS Photo Cleaner.
 * Inspects all images stored in the Sunglasses Vault, highlights GPS/camera/timestamp metadata,
 * allows cleaning selected images or all Vault images at once (re-encrypted in-place),
 * and supports sanitized metadata-free sharing.
 */
@Composable
fun ExifCleanerScreen(
    vaultRepository: VaultRepository,
    isDecoyMode: Boolean,
    onBack: () -> Unit,
    onQuickSwitchTriggered: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lang = LocalAppLang.current
    val allVaultItems by vaultRepository.items.collectAsState()

    val vaultImages = remember(allVaultItems, isDecoyMode) {
        if (isDecoyMode) emptyList() else allVaultItems.filter { it.mediaType == VaultMediaType.IMAGE }
    }

    var exifReports by remember { mutableStateOf<Map<String, ImageExifReport>>(emptyMap()) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isScanning by remember { mutableStateOf(false) }
    var isCleaning by remember { mutableStateOf(false) }
    var progressText by remember { mutableStateOf("") }

    fun scanAllVaultImages() {
        if (vaultImages.isEmpty()) {
            exifReports = emptyMap()
            return
        }
        isScanning = true
        scope.launch {
            val map = withContext(Dispatchers.IO) {
                val result = mutableMapOf<String, ImageExifReport>()
                vaultImages.forEach { item ->
                    vaultRepository.inspectVaultImageExif(item.id)?.let { report ->
                        result[item.id] = report
                    }
                }
                result
            }
            exifReports = map
            isScanning = false
        }
    }

    LaunchedEffect(vaultImages.map { it.id }, lang) {
        scanAllVaultImages()
    }

    fun cleanItems(idsToClean: Collection<String>) {
        if (idsToClean.isEmpty() || isCleaning) return
        isCleaning = true
        scope.launch {
            var cleanedCount = 0
            val list = idsToClean.toList()
            list.forEachIndexed { idx, id ->
                progressText = trNonCompose(
                    "Entferne EXIF & GPS (${idx + 1} / ${list.size})...",
                    "Stripping EXIF & GPS (${idx + 1} / ${list.size})..."
                )
                val res = withContext(Dispatchers.IO) { vaultRepository.cleanVaultImageMetadata(id) }
                if (res.isSuccess) cleanedCount++
            }
            isCleaning = false
            progressText = ""
            selectedIds = emptySet()
            scanAllVaultImages()
            onShowMessage(
                trNonCompose(
                    "$cleanedCount Bild(er) restlos von GPS-, Kamera- & Zeit-Metadaten befreit!",
                    "Completely stripped GPS, camera & timestamp metadata from $cleanedCount image(s)!"
                )
            )
        }
    }

    fun shareSanitized(item: VaultItem) {
        scope.launch {
            val result = withContext(Dispatchers.IO) { vaultRepository.createSanitizedShareCopy(item.id) }
            result.onSuccess { cleanFile ->
                try {
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        cleanFile
                    )
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/jpeg"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(
                        Intent.createChooser(
                            shareIntent,
                            trNonCompose("Metadaten-freies Foto teilen", "Share metadata-free photo")
                        )
                    )
                } catch (_: Exception) {
                    onShowMessage(trNonCompose("Teilen fehlgeschlagen.", "Sharing failed."))
                }
            }.onFailure {
                onShowMessage(
                    it.message ?: trNonCompose(
                        "Fehler beim Erstellen der sauberen Kopie.",
                        "Failed to create sanitized copy."
                    )
                )
            }
        }
    }

    val imagesWithMetadataCount = exifReports.values.count { it.hasSensitiveMetadata }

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
                            contentDescription = tr("Zurück zu Modulen", "Back to modules"),
                            tint = TextPrimary
                        )
                    }
                    Column {
                        Text(
                            text = tr("EXIF- & GPS-Foto-Wäscher", "EXIF & GPS Photo Cleaner"),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isScanning) {
                                tr(
                                    "Prüfe Vault-Bilder auf GPS & Kamera-Daten...",
                                    "Scanning Vault images for GPS & camera metadata..."
                                )
                            } else {
                                tr(
                                    "${vaultImages.size} Vault-Bilder · $imagesWithMetadataCount mit Metadaten",
                                    "${vaultImages.size} Vault photos · $imagesWithMetadataCount with metadata"
                                )
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (imagesWithMetadataCount > 0) AmberWarning else ShieldEmerald
                        )
                    }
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

        if (isCleaning) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianCard)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(progressText, style = MaterialTheme.typography.labelMedium, color = CyberCyan, fontWeight = FontWeight.Bold)
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(4.dp), color = CyberCyan)
            }
        }

        if (vaultImages.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(28.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOff,
                        contentDescription = null,
                        tint = CyberCyan.copy(alpha = 0.6f),
                        modifier = Modifier.size(56.dp)
                    )
                    Text(
                        text = tr("Keine Bilder im Vault vorhanden", "No photos in Vault yet"),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = tr(
                            "Lege zuerst Bilder in den Vault (oder speichere Bilder aus dem Browser), dann kannst du sie hier gezielt oder alle auf einmal von GPS-, Kamera- & Zeit-Metadaten befreien.",
                            "Import photos into the Vault first (or save images from the browser), then scrub GPS, camera & timestamp metadata individually or in batch right here."
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
            return
        }

        // Batch Actions Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { cleanItems(vaultImages.map { it.id }) },
                    enabled = !isCleaning && !isScanning,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberCyan,
                        contentColor = Color(0xFF041418)
                    )
                ) {
                    Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(tr("Alle bereinigen", "Clean All"), fontWeight = FontWeight.Bold, maxLines = 1)
                }

                OutlinedButton(
                    onClick = { cleanItems(selectedIds) },
                    enabled = selectedIds.isNotEmpty() && !isCleaning && !isScanning,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(tr("Auswahl (${selectedIds.size})", "Selected (${selectedIds.size})"), maxLines = 1)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tr(
                        "Wähle einzelne Fotos aus oder bereinige alle auf einmal:",
                        "Select individual photos or clean all at once:"
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Text(
                    text = if (selectedIds.size == vaultImages.size) {
                        tr("Keine", "None")
                    } else {
                        tr("Alle wählen", "Select All")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = CyberCyan,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable {
                        selectedIds = if (selectedIds.size == vaultImages.size) {
                            emptySet()
                        } else {
                            vaultImages.map { it.id }.toSet()
                        }
                    }
                )
            }
        }

        if (isScanning && exifReports.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = CyberCyan)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(vaultImages, key = { it.id }) { item ->
                    val report = exifReports[item.id]
                    val isChecked = item.id in selectedIds
                    ExifImageRow(
                        item = item,
                        report = report,
                        checked = isChecked,
                        vaultRepository = vaultRepository,
                        onToggleChecked = {
                            selectedIds = if (isChecked) selectedIds - item.id else selectedIds + item.id
                        },
                        onCleanSingle = { cleanItems(listOf(item.id)) },
                        onShareClean = { shareSanitized(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ExifImageRow(
    item: VaultItem,
    report: ImageExifReport?,
    checked: Boolean,
    vaultRepository: VaultRepository,
    onToggleChecked: () -> Unit,
    onCleanSingle: () -> Unit,
    onShareClean: () -> Unit
) {
    var thumb by remember(item.id) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(item.id) {
        thumb = withContext(Dispatchers.IO) { vaultRepository.loadDecryptedThumbnail(item.id) }
    }
    DisposableEffect(item.id) {
        onDispose {
            thumb?.recycle()
            thumb = null
        }
    }

    val hasSensitive = report?.hasSensitiveMetadata == true
    val accent = when {
        report == null -> ObsidianBorder
        report.hasGps -> PanicCrimson
        hasSensitive -> AmberWarning
        else -> ShieldEmerald
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ObsidianCard)
            .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .clickable { onToggleChecked() }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = { onToggleChecked() },
                colors = CheckboxDefaults.colors(checkedColor = CyberCyan, checkmarkColor = Color(0xFF041418))
            )

            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF09101C)),
                contentAlignment = Alignment.Center
            ) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb!!.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Default.Image, contentDescription = null, tint = TextMuted)
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatFileSize(item.sizeBytes),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = when {
                            report?.hasGps == true -> Icons.Default.LocationOn
                            hasSensitive -> Icons.Default.Warning
                            else -> Icons.Default.CheckCircle
                        },
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = when {
                            report == null -> tr("Wird geprüft...", "Scanning...")
                            report.hasGps -> tr("GPS-Standort & EXIF gefunden!", "GPS Location & EXIF Found!")
                            hasSensitive -> tr("Kamera-/Zeit-Metadaten gefunden", "Camera / Timestamp Metadata Found")
                            else -> tr("100 % EXIF- & GPS-frei", "100% EXIF & GPS Free")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (report != null && report.detectedTags.isNotEmpty()) {
            Text(
                text = report.detectedTags.joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (hasSensitive) {
                Button(
                    onClick = onCleanSingle,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberCyan,
                        contentColor = Color(0xFF041418)
                    )
                ) {
                    Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(tr("Bereinigen", "Clean"), fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
            OutlinedButton(
                onClick = onShareClean,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.size(4.dp))
                Text(tr("Sauber teilen", "Share Clean"), maxLines = 1)
            }
        }
    }
}
