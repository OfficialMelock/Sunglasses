// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.ui.bookmarks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.officialmelock.sunglasses.browser.UrlSecurityPolicy
import com.officialmelock.sunglasses.data.Bookmark
import com.officialmelock.sunglasses.data.BookmarkRepository
import com.officialmelock.sunglasses.i18n.AppI18n
import com.officialmelock.sunglasses.i18n.tr
import com.officialmelock.sunglasses.i18n.trFolder
import com.officialmelock.sunglasses.i18n.trNonCompose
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
import java.util.UUID

@Composable
fun BookmarksScreen(
    bookmarkRepository: BookmarkRepository,
    isDecoyMode: Boolean,
    onOpenUrl: (String) -> Unit,
    onQuickSwitchTriggered: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val realBookmarks by bookmarkRepository.bookmarks.collectAsState()
    val realCategories by bookmarkRepository.categories.collectAsState()

    var decoyBookmarks by remember(isDecoyMode) { mutableStateOf<List<Bookmark>>(emptyList()) }
    var decoyCategories by remember(isDecoyMode) { mutableStateOf(BookmarkRepository.DEFAULT_FOLDERS) }

    val bookmarks = if (isDecoyMode) decoyBookmarks else realBookmarks
    val baseCategories = if (isDecoyMode) decoyCategories else realCategories

    var searchQuery by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf("Alle") }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingBookmark by remember { mutableStateOf<Bookmark?>(null) }
    var showCreateCategoryDialog by remember { mutableStateOf(false) }
    var categoryToDelete by remember { mutableStateOf<String?>(null) }

    val folders = remember(baseCategories) {
        listOf("Alle") + baseCategories.distinct()
    }

    // If user deleted the currently selected custom category, smoothly snap back to "Alle"
    val effectiveSelectedFolder = if (selectedFolder in folders) selectedFolder else "Alle"

    val filteredBookmarks = remember(bookmarks, searchQuery, effectiveSelectedFolder) {
        bookmarks.filter { item ->
            val matchesFolder = effectiveSelectedFolder == "Alle" || item.folder == effectiveSelectedFolder
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                item.title.lowercase().contains(q) ||
                item.url.lowercase().contains(q) ||
                item.folder.lowercase().contains(q)
            matchesFolder && matchesQuery
        }
    }

    fun normalizeHttps(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        return if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed.replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
        } else {
            "https://$trimmed"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBackground)
    ) {
        // Top Header with Add Category + Add Link + Instant Quick-Switch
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
                        text = tr("Gespeicherte Links", "Saved Links"),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = tr(
                            "${bookmarks.size} verschlüsselte Links · ${baseCategories.size} Kategorien",
                            "${bookmarks.size} encrypted links · ${baseCategories.size} categories"
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = CyberCyan
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = { showCreateCategoryDialog = true },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(ShieldEmerald.copy(alpha = 0.16f))
                            .border(1.dp, ShieldEmerald.copy(alpha = 0.45f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CreateNewFolder,
                            contentDescription = tr("Neue Kategorie erstellen", "Create new category"),
                            tint = ShieldEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = { showAddDialog = true },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(CyberCyan.copy(alpha = 0.16f))
                            .border(1.dp, CyberCyan.copy(alpha = 0.45f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = tr("Link manuell hinzufügen", "Add link manually"),
                            tint = CyberCyan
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

        // Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            singleLine = true,
            placeholder = {
                Text(
                    tr("Links oder Kategorien durchsuchen...", "Search links or categories..."),
                    color = TextMuted
                )
            },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null, tint = TextSecondary)
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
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

        // Category Filter Chips + "+ Kategorie / Category"
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            folders.forEach { folder ->
                val count = if (folder == "Alle") bookmarks.size else bookmarks.count { it.folder == folder }
                val isCustom = folder != "Alle" && folder !in BookmarkRepository.DEFAULT_FOLDERS
                val isSelected = effectiveSelectedFolder == folder
                val displayLabel = trFolder(folder)
                FilterChip(
                    selected = isSelected,
                    onClick = { selectedFolder = folder },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    trailingIcon = if (isCustom && isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = tr("Kategorie entfernen", "Remove category"),
                                modifier = Modifier
                                    .size(15.dp)
                                    .clickable { categoryToDelete = folder }
                            )
                        }
                    } else {
                        null
                    },
                    label = {
                        Text(if (count > 0 && folder != "Alle") "$displayLabel ($count)" else displayLabel)
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyberCyan.copy(alpha = 0.2f),
                        selectedLabelColor = CyberCyan,
                        selectedLeadingIconColor = CyberCyan,
                        selectedTrailingIconColor = PanicCrimson,
                        containerColor = ObsidianCard,
                        labelColor = TextSecondary,
                        iconColor = TextMuted
                    )
                )
            }

            FilterChip(
                selected = false,
                onClick = { showCreateCategoryDialog = true },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.CreateNewFolder,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                },
                label = { Text(tr("+ Kategorie", "+ Category")) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = ObsidianCard,
                    labelColor = ShieldEmerald,
                    iconColor = ShieldEmerald
                )
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (filteredBookmarks.isEmpty()) {
            val activeFolderDisplay = trFolder(effectiveSelectedFolder)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Bookmark,
                        contentDescription = null,
                        tint = ObsidianBorder,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (bookmarks.isEmpty()) {
                            tr("Noch keine Links gespeichert", "No saved links yet")
                        } else {
                            tr("Keine Links in '$activeFolderDisplay'", "No links in '$activeFolderDisplay'")
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = tr(
                            "Tippe im Browser auf das Lesezeichen-Symbol, wähle eine Kategorie aus oder lege hier eigene Kategorien & Links an.",
                            "Tap the bookmark icon in the browser, pick a category, or create custom categories & links here."
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredBookmarks, key = { it.id }) { item ->
                    BookmarkCard(
                        bookmark = item,
                        onOpen = { onOpenUrl(item.url) },
                        onEdit = { editingBookmark = item },
                        onDelete = {
                            if (isDecoyMode) {
                                decoyBookmarks = decoyBookmarks.filterNot { it.id == item.id }
                            } else {
                                bookmarkRepository.removeById(item.id)
                            }
                            onShowMessage(trNonCompose("Link gelöscht.", "Link deleted."))
                        }
                    )
                }
                item { Spacer(modifier = Modifier.height(72.dp)) }
            }
        }
    }

    if (showAddDialog) {
        BookmarkEditorDialog(
            dialogTitle = tr("Neuen Link speichern", "Save New Link"),
            initialTitle = "",
            initialUrl = "",
            initialCategory = if (effectiveSelectedFolder == "Alle") {
                BookmarkRepository.DEFAULT_FOLDER
            } else {
                effectiveSelectedFolder
            },
            categories = baseCategories,
            urlEditable = true,
            onDismiss = { showAddDialog = false },
            onSave = { title, rawUrl, category ->
                val cleanUrl = normalizeHttps(rawUrl)
                val cleanTitle = title.ifBlank { UrlSecurityPolicy.extractDisplayHost(cleanUrl) }
                if (isDecoyMode) {
                    if (category !in decoyCategories) decoyCategories = decoyCategories + category
                    val tempItem = Bookmark(
                        id = UUID.randomUUID().toString(),
                        title = cleanTitle,
                        url = cleanUrl,
                        folder = category,
                        createdAt = System.currentTimeMillis()
                    )
                    decoyBookmarks = listOf(tempItem) + decoyBookmarks
                } else {
                    bookmarkRepository.addOrUpdate(
                        title = cleanTitle,
                        url = cleanUrl,
                        folder = category
                    )
                }
                showAddDialog = false
                val catLabel = AppI18n.displayFolder(category)
                onShowMessage(trNonCompose("Link in '$catLabel' gespeichert.", "Link saved to '$catLabel'."))
            }
        )
    }

    editingBookmark?.let { target ->
        BookmarkEditorDialog(
            dialogTitle = tr("Link & Kategorie bearbeiten", "Edit Link & Category"),
            initialTitle = target.title,
            initialUrl = target.url,
            initialCategory = target.folder,
            categories = baseCategories,
            urlEditable = true,
            onDismiss = { editingBookmark = null },
            onSave = { newTitle, rawUrl, newCategory ->
                val cleanUrl = normalizeHttps(rawUrl)
                val cleanTitle = newTitle.ifBlank { UrlSecurityPolicy.extractDisplayHost(cleanUrl) }
                if (isDecoyMode) {
                    if (newCategory !in decoyCategories) decoyCategories = decoyCategories + newCategory
                    decoyBookmarks = decoyBookmarks.map {
                        if (it.id == target.id) {
                            it.copy(title = cleanTitle, url = cleanUrl, folder = newCategory)
                        } else {
                            it
                        }
                    }
                } else {
                    bookmarkRepository.updateBookmark(
                        id = target.id,
                        title = cleanTitle,
                        url = cleanUrl,
                        folder = newCategory
                    )
                }
                editingBookmark = null
                val catLabel = AppI18n.displayFolder(newCategory)
                onShowMessage(trNonCompose("Link aktualisiert ('$catLabel').", "Link updated ('$catLabel')."))
            }
        )
    }

    if (showCreateCategoryDialog) {
        CreateCategoryDialog(
            onDismiss = { showCreateCategoryDialog = false },
            onCreate = { name ->
                val clean = name.trim().take(32)
                showCreateCategoryDialog = false
                if (clean.isNotEmpty() && !clean.equals("Alle", ignoreCase = true) && !clean.equals("All", ignoreCase = true)) {
                    if (isDecoyMode) {
                        if (clean !in decoyCategories) decoyCategories = decoyCategories + clean
                        selectedFolder = clean
                        onShowMessage(trNonCompose("Kategorie '$clean' erstellt.", "Category '$clean' created."))
                    } else {
                        val created = bookmarkRepository.createCategory(clean)
                        if (created != null) {
                            selectedFolder = created
                            onShowMessage(trNonCompose("Kategorie '$created' erstellt.", "Category '$created' created."))
                        }
                    }
                }
            }
        )
    }

    categoryToDelete?.let { catName ->
        val defaultFolderLabel = trFolder(BookmarkRepository.DEFAULT_FOLDER)
        AlertDialog(
            onDismissRequest = { categoryToDelete = null },
            containerColor = ObsidianSurface,
            title = {
                Text(
                    tr("Kategorie '$catName' entfernen?", "Remove category '$catName'?"),
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    tr(
                        "Die Kategorie wird entfernt. Alle darin enthaltenen Links bleiben sicher erhalten und werden in '$defaultFolderLabel' einsortiert.",
                        "The category will be removed. All links inside remain safely preserved and will be moved to '$defaultFolderLabel'."
                    ),
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isDecoyMode) {
                            decoyCategories = decoyCategories.filterNot { it == catName }
                            decoyBookmarks = decoyBookmarks.map {
                                if (it.folder == catName) it.copy(folder = BookmarkRepository.DEFAULT_FOLDER) else it
                            }
                        } else {
                            bookmarkRepository.deleteCategory(catName)
                        }
                        selectedFolder = "Alle"
                        categoryToDelete = null
                        onShowMessage(trNonCompose("Kategorie '$catName' entfernt.", "Category '$catName' removed."))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PanicCrimson)
                ) {
                    Text(tr("Entfernen", "Remove"), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { categoryToDelete = null }) {
                    Text(tr("Abbrechen", "Cancel"), color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun BookmarkCard(
    bookmark: Bookmark,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianCard)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
            .clickable { onOpen() }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(CyberCyan.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Language,
                contentDescription = null,
                tint = CyberCyan,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = bookmark.title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = bookmark.url,
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = trFolder(bookmark.folder),
                style = MaterialTheme.typography.labelSmall,
                color = CyberCyan,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(CyberCyan.copy(alpha = 0.14f))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }

        IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = tr("Link & Kategorie bearbeiten", "Edit link & category"),
                tint = CyberCyan,
                modifier = Modifier.size(20.dp)
            )
        }

        IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = tr("Link löschen", "Delete link"),
                tint = PanicCrimson,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun CreateCategoryDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = {
            Text(
                tr("Neue Link-Kategorie erstellen", "Create New Link Category"),
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(32) },
                singleLine = true,
                label = {
                    Text(
                        tr(
                            "Kategoriename (z. B. Musik, Nachrichten, Shop)",
                            "Category Name (e.g. Music, News, Shopping)"
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onCreate(name.trim()) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ShieldEmerald,
                    contentColor = Color(0xFF041B12)
                )
            ) {
                Text(tr("Erstellen", "Create"), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Abbrechen", "Cancel"), color = TextSecondary)
            }
        }
    )
}
