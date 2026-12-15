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
    onTagClick: (Tag) -> Unit = {},
    onNotesChange: (notes: String) -> Unit = {},
    onTakePhoto: () -> Unit = {},
    onChoosePhoto: () -> Unit = {},
) {
    // A barcode nothing was found for: offer a photo instead of an empty add form.
    val notFound = (status as? ScanStatus.Scanned)?.takeIf { it.notFound }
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
            when {
                notFound != null -> NotFound(notFound)
                status is ScanStatus.Scanned -> {
                    ScannedItem(status, canPickMatch, onPickMatch, onOpenSettings)
                    if (!status.saved && status.lookup != LookupState.InProgress) {
                        TypeHint(noGuess = status.item.category == null)
                    }
                    TagsField(tags, onAddTag, onTagClick)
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
                status is ScanStatus.Failed -> {
                    Chip("Scan failed", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                    Text(status.message, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                }
                else -> Text("Scan cancelled", style = MaterialTheme.typography.bodyLarge)
            }
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            if (notFound != null) {
                Button(onClick = onTakePhoto, modifier = Modifier.fillMaxWidth()) {
                    Icon(AppIcons.Camera, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Take a photo")
                }
                OutlinedButton(onClick = onChoosePhoto, modifier = Modifier.fillMaxWidth()) {
                    Icon(AppIcons.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Choose a photo")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onScanAnother, modifier = Modifier.weight(1f)) { Text("Scan another") }
                    TextButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("Discard") }
                }
            } else if (status is ScanStatus.Scanned && !status.saved) {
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
    if (status.saved && status.isNew) {
        Chip("Added to your library", Color(0xFFC4EED0), Color(0xFF0B3D1E))
    } else if (status.saved) {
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
        (item.author ?: item.director)?.let { Text(it, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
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
        // Only a TMDB match can be swapped; a fresh search is what the lookup just did.
        is LookupState.Done -> if (canPickMatch && item.tmdbId != null) {
            OutlinedButton(onClick = onPickMatch, modifier = Modifier.fillMaxWidth()) {
                Text("Wrong match? Choose another")
            }
        }
        is LookupState.NotFound -> Note(lookup.message)
        is LookupState.Failed -> Note(lookup.message, MaterialTheme.colorScheme.error)
    }
}

/** The barcode wasn't found: what was scanned, why, and (below) the photo option. */
@Composable
private fun NotFound(status: ScanStatus.Scanned) {
    val item = status.item
    SelectionContainer { Text(item.barcode, style = MaterialTheme.typography.headlineSmall) }
    Text(
        "${item.barcodeFormat} · ${item.barcodeType}",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    when (val lookup = status.lookup) {
        is LookupState.NotFound -> Note(lookup.message)
        is LookupState.Failed -> Note(lookup.message, MaterialTheme.colorScheme.error)
        else -> Unit
    }
    Note("Take or choose a photo of it instead. The barcode is kept, so scanning it later finds the item.")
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
private fun ScanNotFoundPreview() {
    val item = Item(barcode = "0123456789012", barcodeFormat = "EAN-13", barcodeType = "Product", addedAt = 0)
    HomeLibraryTheme {
        ScanResultContent(
            status = ScanStatus.Scanned(
                item, isNew = true, LookupState.NotFound("This barcode isn't in the barcode database."), saved = false, key = -1,
            ),
            canPickMatch = false,
            onPickMatch = {},
            onOpenSettings = {},
            onSave = {},
            onScanAnother = {},
            onBack = {},
        )
    }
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
