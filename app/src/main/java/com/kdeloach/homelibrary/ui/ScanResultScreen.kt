package com.kdeloach.homelibrary.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kdeloach.homelibrary.data.Category
import com.kdeloach.homelibrary.data.Item
import com.kdeloach.homelibrary.data.kind
import com.kdeloach.homelibrary.data.Tag
import com.kdeloach.homelibrary.ui.theme.HomeLibraryTheme

/** Dedicated screen for the result of a scan: the item, lookup progress and next actions. */
@Composable
fun ScanResultContent(
    status: ScanStatus,
    canPickMatch: Boolean,
    onPickMatch: () -> Unit,
    onOpenSettings: () -> Unit,
    onSave: () -> Unit,
    onScanAnother: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    tags: List<Tag> = emptyList(),
    onAddTag: () -> Unit = {},
    onRemoveTag: (Tag) -> Unit = {},
    onNotesChange: (notes: String) -> Unit = {},
    onTypeChange: (Category) -> Unit = {},
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
            IconButton(onClick = onBack) { Icon(AppIcons.ArrowBack, contentDescription = "Back to library") }
            Text(
                if (status is ScanStatus.Scanned && !status.saved) "New item" else "Scanned item",
                style = MaterialTheme.typography.titleLarge,
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
        ) {
            when (status) {
                is ScanStatus.Scanned -> {
                    ScannedItem(status, canPickMatch, onPickMatch, onOpenSettings)
                    if (!status.saved) {
                        TypePicker(
                            selected = status.item.category?.let { Category.of(it) },
                            onSelect = onTypeChange,
                            enabled = !status.saving && status.lookup != LookupState.InProgress,
                            prompt = typePrompt(status.item.category == null, status.typeUnsure)
                                .takeIf { status.lookup != LookupState.InProgress },
                        )
                    }
                    TagsField(tags, onAddTag, onRemoveTag)
                    key(status.key) {
                        val notes = rememberTextFieldState(initialText = status.item.notes.orEmpty())
                        SaveWhenEdited(notes, onNotesChange)
                        OutlinedTextField(
                            state = notes,
                            label = { Text("Notes") },
                            placeholder = { Text("Add a note\u2026") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                is ScanStatus.Failed -> {
                    Chip("Scan failed", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                    Text(status.message, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                }
                ScanStatus.Cancelled -> Text("Scan cancelled", style = MaterialTheme.typography.bodyLarge)
            }
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            if (status is ScanStatus.Scanned && !status.saved) {
                // Nothing is added to the library until one of the save buttons.
                Button(onClick = onScanAnother, enabled = !status.saving, modifier = Modifier.fillMaxWidth()) {
                    Text("Save and scan another")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onSave, enabled = !status.saving, modifier = Modifier.weight(1f)) {
                        Text("Save")
                    }
                    TextButton(onClick = onBack, enabled = !status.saving, modifier = Modifier.weight(1f)) {
                        Text("Discard")
                    }
                }
            } else {
                Button(onClick = onScanAnother, modifier = Modifier.fillMaxWidth()) {
                    Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (status is ScanStatus.Failed) "Try again" else "Scan another")
                }
                TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Back to library") }
            }
        }
    }
}

@Composable
private fun ScannedItem(
    status: ScanStatus.Scanned,
    canPickMatch: Boolean,
    onPickMatch: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val item = status.item
    if (!status.saved) {
        Chip("Not in your library yet", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
    } else if (status.isNew) {
        Chip("Added to your library", Color(0xFFC4EED0), Color(0xFF0B3D1E))
    } else {
        Chip("Already in your library", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Cover(
        item = item,
        placeholder = if (status.lookup == LookupState.InProgress) "Finding cover art…" else "No cover art",
        modifier = Modifier
            .width(if (item.kind == Category.Misc) 220.dp else 200.dp)
            .aspectRatio(tileAspect(item.kind))
            .shadow(6.dp, RoundedCornerShape(4.dp)),
    )
    if (item.title != null) {
        Text(titleWithYear(item), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        item.author?.let { Text(it, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
        SelectionContainer {
            Text(
                listOfNotNull(
                    item.barcode,
                    item.barcodeFormat,
                    if (status.isNew) null else "Added ${formatAddedDay(item.addedAt)}",
                ).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        SelectionContainer { Text(item.barcode, style = MaterialTheme.typography.headlineSmall) }
        Text(
            "${item.barcodeFormat} · ${item.barcodeType}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    when (val lookup = status.lookup) {
        LookupState.InProgress -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text("Identifying…", style = MaterialTheme.typography.bodyMedium)
        }
        LookupState.Disabled -> {
            Note("Want to know what this is? Turn on online lookup in Settings.")
            OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) { Text("Open settings") }
        }
        is LookupState.Done -> if (canPickMatch) {
            OutlinedButton(onClick = onPickMatch, modifier = Modifier.fillMaxWidth()) {
                Text(if (item.tmdbId != null) "Wrong match? Choose another" else "Find on TMDB")
            }
        }
        is LookupState.NotFound -> Note(lookup.message)
        is LookupState.Failed -> Note(lookup.message, MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun Chip(text: String, container: Color, content: Color) {
    Surface(color = container, contentColor = content, shape = RoundedCornerShape(8.dp)) {
        Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
    }
}

@Composable
private fun Note(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = color, textAlign = TextAlign.Center)
}

@Preview(showBackground = true, widthDp = 412, heightDp = 860)
@Composable
private fun ScanResultPreview() {
    val item = Item(
        id = 1, barcode = "883929140855", barcodeFormat = "UPC-A", barcodeType = "Product",
        addedAt = 0, title = "The Matrix", year = 1999, tmdbId = 603, tmdbType = "movie",
    )
    HomeLibraryTheme {
        ScanResultContent(
            status = ScanStatus.Scanned(item.copy(id = 0), isNew = true, LookupState.Done(), saved = false, key = -1),
            canPickMatch = true,
            onPickMatch = {},
            onOpenSettings = {},
            onSave = {},
            onScanAnother = {},
            onBack = {},
            tags = listOf(Tag(id = 1, name = "Bin 3", createdAt = 0)),
        )
    }
}
