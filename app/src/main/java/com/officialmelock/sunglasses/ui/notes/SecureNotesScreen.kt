// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.ui.notes

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.officialmelock.sunglasses.data.SecureNote
import com.officialmelock.sunglasses.data.SecureNotesRepository
import com.officialmelock.sunglasses.i18n.AppI18n
import com.officialmelock.sunglasses.i18n.LocalAppLang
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private val NotesIndigo = Color(0xFF818CF8)

/**
 * Modul 08: Encrypted Secret Notes & Vault Texts.
 * Ideal for PINs, seed/recovery phrases, ID numbers, and private texts.
 * Strictly isolated & empty when unlocked with the Decoy Password.
 */
@Composable
fun SecureNotesScreen(
    notesRepository: SecureNotesRepository,
    isDecoyMode: Boolean,
    onBack: () -> Unit,
    onQuickSwitchTriggered: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val realNotes by notesRepository.notes.collectAsState()
    var decoyNotes by remember(isDecoyMode) { mutableStateOf<List<SecureNote>>(emptyList()) }
    val notes = if (isDecoyMode) decoyNotes else realNotes

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Alle") }
    var revealedNoteIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var editingNote by remember { mutableStateOf<SecureNote?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<SecureNote?>(null) }

    val categories = remember(notes) {
        listOf("Alle") + (SecureNotesRepository.DEFAULT_CATEGORIES + notes.map { it.category }).distinct()
    }

    val filteredNotes = remember(notes, searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase()
        notes.filter { note ->
            val matchCat = selectedCategory == "Alle" || note.category == selectedCategory
            val matchQ = q.isEmpty() ||
                note.title.lowercase().contains(q) ||
                note.content.lowercase().contains(q) ||
                note.category.lowercase().contains(q)
            matchCat && matchQ
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBackground)
    ) {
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
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = tr("Zurück zu Modulen", "Back to modules"),
                            tint = TextPrimary
                        )
                    }
                    Column {
                        Text(
                            text = tr("Geheime Notizen", "Secret Notes"),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = tr(
                                "${notes.size} Einträge · AES-256-GCM geschützt",
                                "${notes.size} entries · AES-256-GCM protected"
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = NotesIndigo
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = { showCreateDialog = true },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(NotesIndigo.copy(alpha = 0.18f))
                            .border(1.dp, NotesIndigo.copy(alpha = 0.55f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = tr("Neue geheime Notiz", "New secret note"),
                            tint = NotesIndigo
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

        // Search
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            singleLine = true,
            placeholder = {
                Text(
                    tr("Notizen, PINs oder Phrasen durchsuchen...", "Search notes, PINs, or phrases..."),
                    color = TextMuted
                )
            },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextSecondary) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = NotesIndigo,
                unfocusedBorderColor = ObsidianBorder,
                focusedContainerColor = ObsidianCard,
                unfocusedContainerColor = ObsidianCard,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            )
        )

        // Category Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(trFolder(cat)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = NotesIndigo.copy(alpha = 0.22f),
                        selectedLabelColor = NotesIndigo,
                        containerColor = ObsidianCard,
                        labelColor = TextSecondary
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (filteredNotes.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.EditNote,
                        contentDescription = null,
                        tint = ObsidianBorder,
                        modifier = Modifier.size(60.dp)
                    )
                    Text(
                        text = if (notes.isEmpty()) {
                            tr("Noch keine geheimen Notizen", "No secret notes yet")
                        } else {
                            tr("Keine Treffer", "No matches")
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = tr(
                            "Speichere PINs, Recovery-Phrasen, Ausweisdaten oder private Texte hardware-verschlüsselt mit AES-256-GCM.",
                            "Store PINs, recovery phrases, ID numbers, or private notes hardware-encrypted with AES-256-GCM."
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Button(
                        onClick = { showCreateDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NotesIndigo,
                            contentColor = Color(0xFF0A0D1E)
                        )
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(tr("Erste Notiz anlegen", "Create First Note"), fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredNotes, key = { it.id }) { note ->
                    val isRevealed = note.id in revealedNoteIds
                    SecretNoteCard(
                        note = note,
                        isRevealed = isRevealed,
                        onToggleReveal = {
                            revealedNoteIds = if (isRevealed) revealedNoteIds - note.id else revealedNoteIds + note.id
                        },
                        onCopy = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cb?.setPrimaryClip(ClipData.newPlainText(note.title, note.content))
                            onShowMessage(
                                trNonCompose(
                                    "Inhalt von '${note.title}' kopiert.",
                                    "Copied content of '${note.title}'."
                                )
                            )
                        },
                        onEdit = { editingNote = note },
                        onDelete = { deleteTarget = note }
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        NoteEditorDialog(
            initial = null,
            onDismiss = { showCreateDialog = false },
            onSave = { title, content, category ->
                if (isDecoyMode) {
                    val temp = SecureNote(
                        id = UUID.randomUUID().toString(),
                        title = title.ifBlank { trNonCompose("Notiz", "Note") },
                        content = content,
                        category = category,
                        updatedAt = System.currentTimeMillis()
                    )
                    decoyNotes = listOf(temp) + decoyNotes
                } else {
                    notesRepository.addOrUpdate(null, title, content, category)
                }
                showCreateDialog = false
                onShowMessage(trNonCompose("Notiz verschlüsselt gespeichert.", "Note encrypted & saved."))
            }
        )
    }

    editingNote?.let { existing ->
        NoteEditorDialog(
            initial = existing,
            onDismiss = { editingNote = null },
            onSave = { title, content, category ->
                if (isDecoyMode) {
                    decoyNotes = decoyNotes.map {
                        if (it.id == existing.id) {
                            it.copy(
                                title = title.ifBlank { trNonCompose("Notiz", "Note") },
                                content = content,
                                category = category,
                                updatedAt = System.currentTimeMillis()
                            )
                        } else {
                            it
                        }
                    }
                } else {
                    notesRepository.addOrUpdate(existing.id, title, content, category)
                }
                editingNote = null
                onShowMessage(trNonCompose("Notiz aktualisiert.", "Note updated."))
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = ObsidianSurface,
            title = { Text(tr("Notiz löschen?", "Delete Note?"), color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    tr(
                        "\"${target.title}\" wird unwiderruflich aus dem verschlüsselten Tresor gelöscht.",
                        "\"${target.title}\" will be permanently deleted from the encrypted vault."
                    ),
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isDecoyMode) {
                            decoyNotes = decoyNotes.filterNot { it.id == target.id }
                        } else {
                            notesRepository.delete(target.id)
                        }
                        deleteTarget = null
                        onShowMessage(trNonCompose("Notiz gelöscht.", "Note deleted."))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PanicCrimson)
                ) {
                    Text(tr("Löschen", "Delete"), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(tr("Abbrechen", "Cancel"), color = TextSecondary) }
            }
        )
    }
}

@Composable
private fun SecretNoteCard(
    note: SecureNote,
    isRevealed: Boolean,
    onToggleReveal: () -> Unit,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val lang = LocalAppLang.current
    val dateLabel = remember(note.updatedAt, lang) {
        val pattern = if (lang == AppI18n.LANG_DE) "dd.MM.yyyy · HH:mm" else "yyyy-MM-dd · HH:mm"
        SimpleDateFormat(pattern, AppI18n.activeLocale(lang)).format(Date(note.updatedAt))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ObsidianCard)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
            .clickable { onToggleReveal() }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = trFolder(note.category),
                        style = MaterialTheme.typography.labelSmall,
                        color = NotesIndigo,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(NotesIndigo.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = note.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onToggleReveal, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = if (isRevealed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (isRevealed) tr("Verbergen", "Hide") else tr("Anzeigen", "Show"),
                    tint = if (isRevealed) CyberCyan else TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(ObsidianSurface)
                .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp))
                .padding(10.dp)
        ) {
            Text(
                text = if (isRevealed) {
                    note.content.ifBlank { tr("(Leer)", "(Empty)") }
                } else {
                    tr("••••••••••••  (Tippen zum Anzeigen)", "••••••••••••  (Tap to reveal)")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (isRevealed) TextPrimary else TextMuted
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onCopy) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = ShieldEmerald, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(4.dp))
                Text(tr("Kopieren", "Copy"), color = ShieldEmerald)
            }
            TextButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(4.dp))
                Text(tr("Bearbeiten", "Edit"), color = CyberCyan)
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.DeleteOutline, contentDescription = tr("Löschen", "Delete"), tint = PanicCrimson, modifier = Modifier.size(19.dp))
            }
        }
    }
}

@Composable
private fun NoteEditorDialog(
    initial: SecureNote?,
    onDismiss: () -> Unit,
    onSave: (title: String, content: String, category: String) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var content by remember { mutableStateOf(initial?.content ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: SecureNotesRepository.DEFAULT_CATEGORY) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = {
            Text(
                text = if (initial == null) {
                    tr("Neue geheime Notiz", "New Secret Note")
                } else {
                    tr("Notiz bearbeiten", "Edit Note")
                },
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    label = { Text(tr("Titel (z. B. Bank-PIN, Seed-Phrase)", "Title (e.g. Bank PIN, Seed Phrase)")) },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SecureNotesRepository.DEFAULT_CATEGORIES.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(trFolder(cat)) }
                        )
                    }
                }
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    minLines = 4,
                    maxLines = 8,
                    label = { Text(tr("Geheimer Inhalt", "Secret Content")) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank() || content.isNotBlank()) {
                        onSave(title, content, category)
                    }
                },
                enabled = title.isNotBlank() || content.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NotesIndigo,
                    contentColor = Color(0xFF0A0D1E)
                )
            ) {
                Text(tr("Verschlüsselt speichern", "Save Encrypted"), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel"), color = TextSecondary) }
        }
    )
}
