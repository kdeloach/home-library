package com.kdeloach.homelibrary.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import com.kdeloach.homelibrary.data.Item
import com.kdeloach.homelibrary.data.Tag
import kotlinx.coroutines.flow.drop

/** Full-screen details for one item: artwork, tags, notes and actions. */
@Composable
fun ItemContent(
    item: Item,
    tags: List<Tag>,
    canPickMatch: Boolean,
    onBack: () -> Unit,
    onAddTag: () -> Unit,
    onRemoveTag: (Tag) -> Unit,
    onNotesChange: (String) -> Unit,
    onPickMatch: () -> Unit,
    onChooseArtwork: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    val notes = rememberTextFieldState(initialText = item.notes.orEmpty())
    SaveWhenEdited(notes, onNotesChange)

    Column(modifier = modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
            IconButton(onClick = onBack) { Icon(AppIcons.ArrowBack, contentDescription = "Back") }
            Text("Item", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Box {
                IconButton(onClick = { menuOpen = true }) { Icon(AppIcons.MoreVert, contentDescription = "More options") }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (canPickMatch) {
                        DropdownMenuItem(
                            text = { Text(if (item.tmdbId != null) "Change match" else "Find on TMDB") },
                            leadingIcon = { Icon(AppIcons.SwapHoriz, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onPickMatch()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Choose artwork") },
                            leadingIcon = { Icon(AppIcons.Image, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onChooseArtwork()
                            },
                        )
                        HorizontalDivider()
                    }
                    DropdownMenuItem(
                        text = { Text("Remove from library", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            menuOpen = false
                            confirmDelete = true
                        },
                    )
                }
            }
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Row {
                Cover(item, Modifier.size(width = 120.dp, height = 167.dp).shadow(4.dp, RoundedCornerShape(4.dp)))
                Spacer(Modifier.width(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(item.title ?: item.barcode, style = MaterialTheme.typography.headlineSmall)
                    listOfNotNull(
                        item.year?.toString(),
                        when (item.tmdbType) {
                            "movie" -> "Movie"
                            "tv" -> "TV series"
                            else -> null
                        },
                    ).takeIf { it.isNotEmpty() }?.let {
                        Text(it.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.size(4.dp))
                    SelectionContainer {
                        Text(
                            "${item.barcode} · ${item.barcodeFormat}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        "Added ${formatAddedDay(item.addedAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            SectionLabel("Tags")
            TagChips(tags = tags, onAdd = onAddTag, onRemove = onRemoveTag)

            SectionLabel("Notes")
            OutlinedTextField(
                state = notes,
                placeholder = { Text("Add a note…") },
                modifier = Modifier.fillMaxWidth(),
            )

        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Remove from library?") },
            text = { Text("“${item.title ?: item.barcode}”, its notes and its artwork will be removed.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 12.dp),
    )
}

/** Calls [onChange] whenever the user edits [state] (not for its initial text). */
@Composable
fun SaveWhenEdited(state: TextFieldState, onChange: (String) -> Unit) {
    val current by rememberUpdatedState(onChange)
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.drop(1).collect { current(it) }
    }
}
