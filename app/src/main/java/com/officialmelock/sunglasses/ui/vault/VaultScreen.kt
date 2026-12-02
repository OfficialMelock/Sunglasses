// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.ui.vault

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.officialmelock.sunglasses.i18n.AppI18n
import com.officialmelock.sunglasses.i18n.tr
import com.officialmelock.sunglasses.i18n.trFolder
import com.officialmelock.sunglasses.i18n.trNonCompose
import com.officialmelock.sunglasses.security.SystemDialogGuard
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
import com.officialmelock.sunglasses.vault.VaultItem
import com.officialmelock.sunglasses.vault.VaultMediaType
import com.officialmelock.sunglasses.vault.VaultRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private enum class VaultFilter {
    ALL,
    IMAGES,
    VIDEOS;

    @Composable
    fun localizedLabel(): String = when (this) {
        ALL -> tr("Alle", "All")
        IMAGES -> tr("Bilder", "Images")
        VIDEOS -> "Videos"
    }
}

@Composable
fun VaultScreen(
    vaultRepository: VaultRepository,
    isDecoyMode: Boolean,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onQuickSwitchTriggered: () -> Unit,
    onViewerFullscreenChanged: (Boolean) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val realItems by vaultRepository.items.collectAsState()
    val realFolders by vaultRepository.folders.collectAsState()

    val items = remember(realItems, isDecoyMode) {
        if (isDecoyMode) emptyList() else realItems
    }
    val folders = remember(realFolders, isDecoyMode) {
        if (isDecoyMode) VaultRepository.DEFAULT_FOLDERS else realFolders
    }
    val scope = rememberCoroutineScope()

    var filter by remember { mutableStateOf(VaultFilter.ALL) }
    var selectedFolder by remember { mutableStateOf("Alle") }
    var searchQuery by remember { mutableStateOf("") }
    var isImporting by remember { mutableStateOf(false) }
    var importStatusText by remember { mutableStateOf("") }
    var activeViewerItem by remember { mutableStateOf<VaultItem?>(null) }
    var renameTarget by remember { mutableStateOf<VaultItem?>(null) }
    var deleteTarget by remember { mutableStateOf<VaultItem?>(null) }

    // Multi-selection & folder management states
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }

    LaunchedEffect(activeViewerItem) {
        onViewerFullscreenChanged(activeViewerItem != null)
    }

    DisposableEffect(Unit) {
        onDispose { onViewerFullscreenChanged(false) }
    }

    val targetImportFolder = if (selectedFolder == "Alle") VaultRepository.DEFAULT_FOLDER else selectedFolder

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        SystemDialogGuard.clear()
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        if (isDecoyMode) {
            onShowMessage(
                trNonCompose(
                    "Vault-Speicher steht in dieser Sitzung nicht zur Verfügung.",
                    "Vault storage is not available in this session."
                )
            )
            return@rememberLauncherForActivityResult
        }
        isImporting = true
        scope.launch {
            var successCount = 0
            uris.forEachIndexed { idx, uri ->
                importStatusText = trNonCompose(
                    "Verschlüssele Datei ${idx + 1} von ${uris.size} (AES-256-GCM)...",
                    "Encrypting file ${idx + 1} of ${uris.size} (AES-256-GCM)..."
                )
                val res = withContext(Dispatchers.IO) {
                    vaultRepository.importFromUri(uri, folder = targetImportFolder)
                }
                if (res.isSuccess) successCount++
            }
            isImporting = false
            importStatusText = ""
            val folderLabel = AppI18n.displayFolder(targetImportFolder)
            onShowMessage(
                if (successCount > 0) {
                    trNonCompose(
                        "$successCount Datei(en) verschlüsselt in '$folderLabel' gespeichert.",
                        "Encrypted & saved $successCount file(s) to '$folderLabel'."
                    )
                } else {
                    trNonCompose("Import fehlgeschlagen.", "Import failed.")
                }
            )
        }
    }

    if (activeViewerItem != null) {
        VaultMediaViewer(
            item = activeViewerItem!!,
            vaultRepository = vaultRepository,
            onClose = { activeViewerItem = null },
            onQuickSwitchTriggered = onQuickSwitchTriggered
        )
        return
    }

    val filteredItems = remember(items, filter, selectedFolder, searchQuery) {
        val q = searchQuery.trim().lowercase()
        items.filter { item ->
            val matchesFilter = when (filter) {
                VaultFilter.ALL -> true
                VaultFilter.IMAGES -> item.mediaType == VaultMediaType.IMAGE
                VaultFilter.VIDEOS -> item.mediaType == VaultMediaType.VIDEO
            }
            val matchesFolder = selectedFolder == "Alle" || item.folder == selectedFolder
            val matchesQuery = q.isEmpty() ||
                item.displayName.lowercase().contains(q) ||
                item.folder.lowercase().contains(q)
            matchesFilter && matchesFolder && matchesQuery
        }
    }

    val totalSizeLabel = remember(items) { formatFileSize(items.sumOf { it.sizeBytes }) }

    fun exitSelectionMode() {
        isSelectionMode = false
        selectedIds = emptySet()
    }

    fun toggleSelect(id: String) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
        if (selectedIds.isEmpty()) {
            isSelectionMode = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBackground)
    ) {
        // Header: switches cleanly between normal mode and multi-select action bar
        Surface(color = ObsidianSurface, modifier = Modifier.fillMaxWidth()) {
            if (isSelectionMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(onClick = { exitSelectionMode() }) {
                            Icon(Icons.Default.Close, contentDescription = tr("Auswahl beenden", "Exit selection"), tint = TextPrimary)
                        }
                        Text(
                            text = tr("${selectedIds.size} ausgewählt", "${selectedIds.size} selected"),
                            style = MaterialTheme.typography.titleMedium,
                            color = CyberCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val allVisible = filteredItems.map { it.id }.toSet()
                                selectedIds = if (selectedIds.size == allVisible.size && allVisible.isNotEmpty()) {
                                    emptySet()
                                } else {
                                    allVisible
                                }
                            }
                        ) {
                            Icon(Icons.Default.SelectAll, contentDescription = tr("Alle auswählen", "Select all"), tint = TextPrimary)
                        }
                        IconButton(
                            onClick = { if (selectedIds.isNotEmpty()) showMoveDialog = true },
                            enabled = selectedIds.isNotEmpty()
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.DriveFileMove,
                                contentDescription = tr("In Ordner verschieben", "Move to folder"),
                                tint = if (selectedIds.isNotEmpty()) CyberCyan else TextMuted
                            )
                        }
                        IconButton(
                            onClick = { if (selectedIds.isNotEmpty()) showBatchDeleteDialog = true },
                            enabled = selectedIds.isNotEmpty()
                        ) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = tr("Auswahl schreddern", "Shred selection"),
                                tint = if (selectedIds.isNotEmpty()) PanicCrimson else TextMuted
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (showBackButton) 8.dp else 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (showBackButton) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = tr("Zurück zu Modulen", "Back to modules"),
                                    tint = TextPrimary
                                )
                            }
                        }
                        Column {
                            Text(
                                text = tr("Vault · Verschlüsselter Tresor", "Vault · Encrypted Storage"),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = tr(
                                    "${items.size} Dateien · $totalSizeLabel · AES-256-GCM",
                                    "${items.size} files · $totalSizeLabel · AES-256-GCM"
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = ShieldEmerald
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (items.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    isSelectionMode = true
                                    selectedIds = emptySet()
                                },
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(ObsidianCard)
                                    .border(1.dp, ObsidianBorder, CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Checklist,
                                    contentDescription = tr("Mehrfachauswahl", "Multi-select"),
                                    tint = TextSecondary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                SystemDialogGuard.allowTransientSystemDialog(durationMs = 120_000L)
                                pickerLauncher.launch(arrayOf("image/*", "video/*"))
                            },
                            enabled = !isImporting,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(CyberCyan.copy(alpha = 0.16f))
                                .border(1.dp, CyberCyan.copy(alpha = 0.5f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = tr("Bilder oder Videos in Vault legen", "Import images or videos to Vault"),
                                tint = CyberCyan,
                                modifier = Modifier.size(20.dp)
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
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }

        if (isImporting) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianCard)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = importStatusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = CyberCyan,
                    fontWeight = FontWeight.SemiBold
                )
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                    color = CyberCyan,
                    trackColor = ObsidianBackground
                )
            }
        }

        // Folder / Album Filter Strip + Create New Folder
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val allFolderChips = listOf("Alle") + folders
            allFolderChips.forEach { folderName ->
                val count = if (folderName == "Alle") items.size else items.count { it.folder == folderName }
                val isSelected = selectedFolder == folderName
                val displayLabel = trFolder(folderName)
                FilterChip(
                    selected = isSelected,
                    onClick = { selectedFolder = folderName },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(if (count > 0 && folderName != "Alle") "$displayLabel ($count)" else displayLabel)
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyberCyan.copy(alpha = 0.2f),
                        selectedLabelColor = CyberCyan,
                        selectedLeadingIconColor = CyberCyan,
                        containerColor = ObsidianCard,
                        labelColor = TextSecondary,
                        iconColor = TextMuted
                    )
                )
            }

            if (!isDecoyMode) {
                FilterChip(
                    selected = false,
                    onClick = { showCreateFolderDialog = true },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.CreateNewFolder,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(tr("+ Ordner", "+ Folder")) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = ObsidianCard,
                        labelColor = ShieldEmerald,
                        iconColor = ShieldEmerald
                    )
                )
            }
        }

        // Search + Media Type Filter Chips
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            singleLine = true,
            placeholder = { Text(tr("Im Vault suchen...", "Search Vault..."), color = TextMuted) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextSecondary) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CyberCyan,
                unfocusedBorderColor = ObsidianBorder,
                focusedContainerColor = ObsidianCard,
                unfocusedContainerColor = ObsidianCard,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VaultFilter.entries.forEach { candidate ->
                FilterChip(
                    selected = filter == candidate,
                    onClick = { filter = candidate },
                    label = { Text(candidate.localizedLabel()) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyberCyan.copy(alpha = 0.2f),
                        selectedLabelColor = CyberCyan,
                        containerColor = ObsidianCard,
                        labelColor = TextSecondary
                    )
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            if (!isSelectionMode && items.isNotEmpty()) {
                Text(
                    text = tr("Lang drücken = Auswahl", "Long press = Select"),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }

        if (filteredItems.isEmpty()) {
            val activeFolderDisplay = trFolder(selectedFolder)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(28.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = ObsidianBorder,
                        modifier = Modifier.size(60.dp)
                    )
                    Text(
                        text = if (items.isEmpty()) {
                            tr("Dein Vault ist noch leer", "Your Vault is empty")
                        } else {
                            tr("Keine Dateien in '$activeFolderDisplay'", "No files in '$activeFolderDisplay'")
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = tr(
                            "Lege Bilder oder Videos hinein, nutze die Ghost-Cam oder speichere Medien direkt aus dem Secure Browser verschlüsselt im Vault.",
                            "Import photos or videos, shoot with Ghost-Cam, or save online media directly from the Secure Browser encrypted into your Vault."
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = {
                            SystemDialogGuard.allowTransientSystemDialog(durationMs = 120_000L)
                            pickerLauncher.launch(arrayOf("image/*", "video/*"))
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberCyan,
                            contentColor = Color(0xFF041418)
                        )
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(tr("Bilder / Videos importieren", "Import Photos / Videos"), fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 92.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredItems, key = { it.id }) { item ->
                    val isSelected = item.id in selectedIds
                    VaultItemTile(
                        item = item,
                        vaultRepository = vaultRepository,
                        isSelectionMode = isSelectionMode,
                        isSelected = isSelected,
                        onOpen = {
                            if (isSelectionMode) {
                                toggleSelect(item.id)
                            } else {
                                activeViewerItem = item
                            }
                        },
                        onLongPress = {
                            if (!isSelectionMode) {
                                isSelectionMode = true
                                selectedIds = setOf(item.id)
                            } else {
                                toggleSelect(item.id)
                            }
                        },
                        onRename = { renameTarget = item },
                        onDelete = { deleteTarget = item }
                    )
                }
            }
        }
    }

    if (showCreateFolderDialog && !isDecoyMode) {
        CreateFolderDialog(
            onDismiss = { showCreateFolderDialog = false },
            onCreate = { folderName ->
                val created = vaultRepository.createFolder(folderName)
                showCreateFolderDialog = false
                if (created != null) {
                    selectedFolder = created
                    onShowMessage(trNonCompose("Ordner '$created' erstellt.", "Folder '$created' created."))
                }
            }
        )
    }

    if (showMoveDialog && !isDecoyMode) {
        MoveToFolderDialog(
            folders = folders,
            selectedCount = selectedIds.size,
            onDismiss = { showMoveDialog = false },
            onMove = { target ->
                val moved = vaultRepository.moveItemsToFolder(selectedIds, target)
                showMoveDialog = false
                exitSelectionMode()
                val label = AppI18n.displayFolder(target)
                onShowMessage(
                    trNonCompose(
                        "$moved Datei(en) in '$label' verschoben.",
                        "Moved $moved file(s) to '$label'."
                    )
                )
            }
        )
    }

    if (showBatchDeleteDialog && !isDecoyMode) {
        AlertDialog(
            onDismissRequest = { showBatchDeleteDialog = false },
            containerColor = ObsidianSurface,
            title = {
                Text(
                    tr("${selectedIds.size} Dateien schreddern?", "Shred ${selectedIds.size} files?"),
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    tr(
                        "Alle ${selectedIds.size} ausgewählten Dateien und ihre AES-256-Schlüssel werden unwiderruflich vernichtet.",
                        "All ${selectedIds.size} selected files and their AES-256 keys will be permanently destroyed."
                    ),
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val deleted = vaultRepository.deleteItems(selectedIds)
                        showBatchDeleteDialog = false
                        exitSelectionMode()
                        onShowMessage(
                            trNonCompose(
                                "$deleted Datei(en) sicher geschreddert.",
                                "Securely shredded $deleted file(s)."
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PanicCrimson)
                ) {
                    Text(tr("Alle vernichten", "Shred All"), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteDialog = false }) {
                    Text(tr("Abbrechen", "Cancel"), color = TextSecondary)
                }
            }
        )
    }

    renameTarget?.let { target ->
        RenameVaultItemDialog(
            currentName = target.displayName,
            onDismiss = { renameTarget = null },
            onSave = { newName ->
                vaultRepository.renameItem(target.id, newName)
                renameTarget = null
                onShowMessage(trNonCompose("Dateiname aktualisiert.", "Filename updated."))
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = ObsidianSurface,
            title = { Text(tr("Sicher löschen?", "Delete Securely?"), color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    tr(
                        "\"${target.displayName}\" wird kryptografisch geschreddert (Schlüssel & Datei unwiderruflich vernichtet).",
                        "\"${target.displayName}\" will be cryptographically shredded (key & file permanently destroyed)."
                    ),
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vaultRepository.deleteItem(target.id)
                        deleteTarget = null
                        onShowMessage(trNonCompose("Datei sicher vernichtet.", "File securely destroyed."))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PanicCrimson)
                ) {
                    Text(tr("Vernichten", "Shred"), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(tr("Abbrechen", "Cancel"), color = TextSecondary)
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VaultItemTile(
    item: VaultItem,
    vaultRepository: VaultRepository,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var thumbBitmap by remember(item.id) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(item.id) {
        thumbBitmap = withContext(Dispatchers.IO) {
            vaultRepository.loadDecryptedThumbnail(item.id)
        }
    }

    DisposableEffect(item.id) {
        onDispose { thumbBitmap = null }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (isSelected) CyberCyan.copy(alpha = 0.14f) else ObsidianCard)
            .border(
                if (isSelected) 2.dp else 1.dp,
                if (isSelected) CyberCyan else ObsidianBorder,
                RoundedCornerShape(16.dp)
            )
            .combinedClickable(
                onClick = onOpen,
                onLongClick = onLongPress
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.15f)
                .background(Color(0xFF0A101C)),
            contentAlignment = Alignment.Center
        ) {
            if (thumbBitmap != null) {
                Image(
                    bitmap = thumbBitmap!!.asImageBitmap(),
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = if (item.mediaType == VaultMediaType.VIDEO) Icons.Default.Videocam else Icons.Default.Image,
                    contentDescription = null,
                    tint = CyberCyan.copy(alpha = 0.5f),
                    modifier = Modifier.size(40.dp)
                )
            }

            if (item.mediaType == VaultMediaType.VIDEO) {
                Icon(
                    imageVector = Icons.Default.PlayCircleFilled,
                    contentDescription = tr("Video abspielen", "Play video"),
                    tint = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(40.dp)
                )
            }

            // Media type / duration pill
            Text(
                text = if (item.mediaType == VaultMediaType.VIDEO) {
                    if (item.durationMs > 0L) formatDurationMs(item.durationMs) else "VIDEO"
                } else {
                    tr("BILD", "IMAGE")
                },
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.68f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )

            // Selection checkbox OR encrypted lock indicator
            if (isSelectionMode) {
                Icon(
                    imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (isSelected) CyberCyan else Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = tr("Verschlüsselt", "Encrypted"),
                    tint = ShieldEmerald,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(16.dp)
                )
            }

            // Folder tag bottom-left
            Text(
                text = trFolder(item.folder),
                style = MaterialTheme.typography.labelSmall,
                color = CyberCyan,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }

        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = item.displayName,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatFileSize(item.sizeBytes),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                if (!isSelectionMode) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = tr("Umbenennen", "Rename"),
                            tint = TextSecondary,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable { onRename() }
                                .padding(2.dp)
                        )
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = tr("Löschen", "Delete"),
                            tint = PanicCrimson,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable { onDelete() }
                                .padding(2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateFolderDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = {
            Text(
                tr("Neuen Vault-Ordner erstellen", "Create New Vault Folder"),
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text(tr("Ordnername (z. B. Verträge, Urlaub)", "Folder Name (e.g. Contracts, Travel)")) },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onCreate(name.trim()) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyberCyan,
                    contentColor = Color(0xFF041418)
                )
            ) {
                Text(tr("Erstellen", "Create"), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel"), color = TextSecondary) }
        }
    )
}

@Composable
private fun MoveToFolderDialog(
    folders: List<String>,
    selectedCount: Int,
    onDismiss: () -> Unit,
    onMove: (String) -> Unit
) {
    var customFolder by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = {
            Text(
                tr("$selectedCount Datei(en) verschieben", "Move $selectedCount file(s)"),
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                folders.forEach { folder ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(ObsidianCard)
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp))
                            .clickable { onMove(folder) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Folder, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(18.dp))
                        Text(trFolder(folder), color = TextPrimary, fontWeight = FontWeight.Medium)
                    }
                }
                OutlinedTextField(
                    value = customFolder,
                    onValueChange = { customFolder = it },
                    singleLine = true,
                    label = { Text(tr("Oder neuen Ordner anlegen...", "Or create new folder...")) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            if (customFolder.isNotBlank()) {
                Button(
                    onClick = { onMove(customFolder.trim()) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberCyan,
                        contentColor = Color(0xFF041418)
                    )
                ) {
                    Text(tr("Verschieben", "Move"), fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel"), color = TextSecondary) }
        }
    )
}

@Composable
private fun RenameVaultItemDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var name by remember { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text(tr("Datei umbenennen", "Rename File"), color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text(tr("Neuer Name", "New Name")) },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onSave(name) },
                enabled = name.isNotBlank(),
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

internal fun formatFileSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.ROOT, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.ROOT, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.ROOT, "%.2f GB", gb)
}
