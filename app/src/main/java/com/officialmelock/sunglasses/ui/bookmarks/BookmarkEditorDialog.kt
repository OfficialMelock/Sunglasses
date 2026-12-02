// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.ui.bookmarks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.officialmelock.sunglasses.data.BookmarkRepository
import com.officialmelock.sunglasses.i18n.tr
import com.officialmelock.sunglasses.i18n.trFolder
import com.officialmelock.sunglasses.ui.theme.CyberCyan
import com.officialmelock.sunglasses.ui.theme.ObsidianBorder
import com.officialmelock.sunglasses.ui.theme.ObsidianCard
import com.officialmelock.sunglasses.ui.theme.ObsidianSurface
import com.officialmelock.sunglasses.ui.theme.PanicCrimson
import com.officialmelock.sunglasses.ui.theme.ShieldEmerald
import com.officialmelock.sunglasses.ui.theme.TextMuted
import com.officialmelock.sunglasses.ui.theme.TextPrimary
import com.officialmelock.sunglasses.ui.theme.TextSecondary

/**
 * Shared popup dialog used in both the Secure Browser and the Bookmarks screen to
 * save or edit a link, pick its category, or create a brand-new category on the fly.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookmarkEditorDialog(
    dialogTitle: String,
    initialTitle: String,
    initialUrl: String,
    initialCategory: String = BookmarkRepository.DEFAULT_FOLDER,
    categories: List<String>,
    urlEditable: Boolean = false,
    showRemoveButton: Boolean = false,
    onRemove: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (title: String, url: String, category: String) -> Unit
) {
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var url by remember(initialUrl) { mutableStateOf(initialUrl) }
    var selectedCategory by remember(initialCategory) {
        mutableStateOf(initialCategory.ifBlank { BookmarkRepository.DEFAULT_FOLDER })
    }
    var newCategoryInput by remember { mutableStateOf("") }

    val availableCategories = remember(categories, selectedCategory) {
        (categories + selectedCategory).distinct()
    }
    val effectiveCategory = newCategoryInput.trim().ifBlank { selectedCategory }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        icon = {
            Icon(
                imageVector = Icons.Default.Bookmark,
                contentDescription = null,
                tint = CyberCyan,
                modifier = Modifier.size(26.dp)
            )
        },
        title = {
            Text(
                text = dialogTitle,
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    label = { Text(tr("Titel", "Title")) },
                    modifier = Modifier.fillMaxWidth()
                )

                if (urlEditable) {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        singleLine = true,
                        label = { Text(tr("HTTPS-Adresse (z. B. example.com)", "HTTPS URL (e.g. example.com)")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        text = url,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(ObsidianCard)
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }

                Text(
                    text = tr("Kategorie wählen:", "Select category:"),
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    availableCategories.forEach { cat ->
                        val isSelected = newCategoryInput.isBlank() && selectedCategory == cat
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedCategory = cat
                                newCategoryInput = ""
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = { Text(trFolder(cat)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyberCyan.copy(alpha = 0.22f),
                                selectedLabelColor = CyberCyan,
                                selectedLeadingIconColor = CyberCyan,
                                containerColor = ObsidianCard,
                                labelColor = TextSecondary,
                                iconColor = TextMuted
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = newCategoryInput,
                    onValueChange = { newCategoryInput = it.take(32) },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.CreateNewFolder,
                            contentDescription = null,
                            tint = ShieldEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    label = { Text(tr("Oder neue Kategorie erstellen...", "Or create new category...")) },
                    modifier = Modifier.fillMaxWidth()
                )

                if (showRemoveButton && onRemove != null) {
                    OutlinedButton(
                        onClick = onRemove,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PanicCrimson)
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(tr("Aus gespeicherten Links entfernen", "Remove from Saved Links"), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanUrl = url.trim()
                    if (cleanUrl.isNotEmpty()) {
                        onSave(title.trim(), cleanUrl, effectiveCategory)
                    }
                },
                enabled = url.isNotBlank(),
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
