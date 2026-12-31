package com.kdeloach.homelibrary.ui

import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Surface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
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
import com.kdeloach.homelibrary.data.Bin
import androidx.compose.material3.AssistChip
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kdeloach.homelibrary.data.Category
import com.kdeloach.homelibrary.data.Item
import com.kdeloach.homelibrary.data.kind
import com.kdeloach.homelibrary.data.Tag
import com.kdeloach.homelibrary.ui.theme.HomeLibraryTheme
import kotlinx.coroutines.flow.drop

/** Full-screen details for one item: artwork, tags, notes and actions. */
@Composable
fun ItemContent(
    item: Item,
    tags: List<Tag>,
    canChooseArtwork: Boolean,
    onBack: () -> Unit,
    onAddTag: () -> Unit,
    /** Tapping a tag (opens its page). */
    onTagClick: (Tag) -> Unit,
    /** "Untag", from a long press on a tag. */
    onRemoveTag: (Tag) -> Unit,
    /** The pencil: opens the Edit item screen (title and tags). */
    onEdit: () -> Unit,
    onNotesChange: (String) -> Unit,
    onChooseArtwork: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    /** The bin the item is in, if any: tapping it opens the bin; a long press offers Move ([onChooseBin]) and Take out. */
    bin: Bin? = null,
    onOpenBin: () -> Unit = {},
    onChooseBin: () -> Unit = {},
    onTakeOutOfBin: () -> Unit = {},
) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var artMenuOpen by rememberSaveable { mutableStateOf(false) }
    var viewingArt by rememberSaveable { mutableStateOf(false) }
    if (viewingArt) FullImageDialog(item, onDismiss = { viewingArt = false })
    val notes = rememberTextFieldState(initialText = item.notes.orEmpty())
    SaveWhenEdited(notes, onNotesChange)

    Column(modifier = modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
            IconButton(onClick = onBack) { Icon(AppIcons.ArrowBack, contentDescription = "Back") }
            Text("Item", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = onEdit) { Icon(AppIcons.Edit, contentDescription = "Edit item") }
            Box {
                IconButton(onClick = { menuOpen = true }) { Icon(AppIcons.MoreVert, contentDescription = "More options") }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    // Also a long press on the artwork.
                    if (canChooseArtwork) {
                        DropdownMenuItem(
                            text = { Text("Change artwork") },
                            leadingIcon = { Icon(AppIcons.Image, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onChooseArtwork()
                            },
                        )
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
                // Tap the artwork to see it full screen; long-press for its options.
                Box {
                    Cover(
                        item,
                        Modifier
                            .width(120.dp)
                            .aspectRatio(tileAspect(item.kind))
                            .shadow(4.dp, RoundedCornerShape(4.dp))
                            .combinedClickable(
                                onClick = { if (coverImageModel(item) != null) viewingArt = true },
                                onLongClick = if (canChooseArtwork) {
                                    { artMenuOpen = true }
                                } else {
                                    null
                                },
                            ),
                    )
                    DropdownMenu(expanded = artMenuOpen, onDismissRequest = { artMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Change artwork") },
                            leadingIcon = { Icon(AppIcons.Image, contentDescription = null) },
                            onClick = {
                                artMenuOpen = false
                                onChooseArtwork()
                            },
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(item.title ?: item.barcode, style = MaterialTheme.typography.headlineSmall)
                    // Author for books, artist for music, director (or a show's creators) for movies, developer for games.
                    (item.author ?: item.director)?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                    listOfNotNull(
                        item.year?.toString(),
                        when {
                            item.kind == Category.Book -> "Book"
                            item.kind == Category.Music -> "Album"
                            item.kind == Category.Game -> "Game"
                            item.tmdbType == "movie" -> "Movie"
                            item.tmdbType == "tv" -> "TV series"
                            else -> null
                        },
                        item.runtimeMinutes?.let(::formatRuntime),
                        item.pageCount?.let { "$it pages" },
                        item.platforms,
                    ).takeIf { it.isNotEmpty() }?.let {
                        Text(it.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
                    }
                    listOfNotNull(item.publisher, item.genres).takeIf { it.isNotEmpty() }?.let {
                        Text(
                            it.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.size(4.dp))
                    // Items added from a photo have no barcode.
                    if (item.barcode.isNotBlank()) {
                        SelectionContainer {
                            Text(
                                "${item.barcode} · ${item.barcodeFormat}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        "Scanned ${formatAddedDay(item.addedAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item.overview?.let { Summary(it) }
            item.cast?.let { cast ->
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) { append("Starring ") }
                        append(cast)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            SectionLabel("Tags")
            TagChips(tags = tags, onAdd = onAddTag, onClick = onTagClick, onRemove = onRemoveTag)

            SectionLabel("Bin")
            if (bin != null) {
                BinChip(bin, onOpen = onOpenBin, onMove = onChooseBin, onTakeOut = onTakeOutOfBin)
            } else {
                AssistChip(
                    onClick = onChooseBin,
                    label = { Text("Put in a bin") },
                    leadingIcon = { Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
            }

            SectionLabel("Notes")
            OutlinedTextField(
                state = notes,
                placeholder = { Text("Add a note…") },
                modifier = Modifier.fillMaxWidth(),
            )

        }
    }

    if (confirmDelete) {
        RemoveItemDialog(
            item,
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

/** The plot summary or book description, cut to a few lines with More/Less when long. */
@Composable
private fun Summary(text: String) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var overflows by remember { mutableStateOf(false) }
    Column {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (expanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
        )
        if (overflows || expanded) {
            Text(
                if (expanded) "Less" else "More",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { expanded = !expanded }.padding(vertical = 6.dp),
            )
        }
    }
}

/** "2 h 16 min", or "47 min" under an hour. */
fun formatRuntime(minutes: Int): String =
    if (minutes < 60) "$minutes min" else "${minutes / 60} h" + (minutes % 60).let { if (it == 0) "" else " $it min" }

@Preview(showBackground = true, widthDp = 412, heightDp = 800)
@Composable
private fun ItemDetailsPreview() {
    HomeLibraryTheme {
        ItemContent(
            item = Item(
                barcode = "883929140855", barcodeFormat = "UPC-A", barcodeType = "Product", addedAt = 0,
                title = "The Matrix", year = 1999, tmdbId = 603, tmdbType = "movie", category = "movie",
                director = "Lana Wachowski, Lilly Wachowski",
                cast = "Keanu Reeves, Laurence Fishburne, Carrie-Anne Moss, Hugo Weaving",
                genres = "Action, Science Fiction", runtimeMinutes = 136,
                overview = "A hacker learns that the world he lives in is a simulation run by machines, " +
                    "and joins the rebels fighting them. Set in a bleak future, it follows Neo as he " +
                    "discovers what the Matrix is and what he can do inside it.",
            ),
            tags = listOf(Tag(id = 1, name = "movie", reserved = "movie", createdAt = 0)),
            canChooseArtwork = true,
            onBack = {}, onAddTag = {}, onTagClick = {}, onRemoveTag = {}, onEdit = {}, onNotesChange = {}, onChooseArtwork = {}, onDelete = {},
        )
    }
}

/** Asks before removing [item] from the library. */
@Composable
fun RemoveItemDialog(item: Item, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remove from library?") },
        text = { Text("“${item.title ?: item.barcode}”, its notes and its artwork will be removed.") },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Remove", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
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

/** The item's bin: a tap opens it; a long press offers Open bin, Move to another bin… and Take out of bin. */
@Composable
private fun BinChip(bin: Bin, onOpen: () -> Unit, onMove: () -> Unit, onTakeOut: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    // Same size as the other chips, including their 48dp touch height.
    Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.height(48.dp)) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .combinedClickable(onClick = onOpen, onLongClick = { menuOpen = true }),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .height(32.dp)
                    .padding(start = if (bin.photoPath != null) 4.dp else 8.dp, end = 12.dp),
            ) {
                // The bin's photo when it has one.
                if (bin.photoPath != null) {
                    BinThumbnail(bin, 24.dp)
                } else {
                    Icon(AppIcons.Bin, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(bin.label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text("Open bin") },
                leadingIcon = { Icon(AppIcons.Bin, contentDescription = null) },
                onClick = {
                    menuOpen = false
                    onOpen()
                },
            )
            DropdownMenuItem(
                text = { Text("Move to another bin…") },
                leadingIcon = { Icon(AppIcons.MoveTag, contentDescription = null) },
                onClick = {
                    menuOpen = false
                    onMove()
                },
            )
            DropdownMenuItem(
                text = { Text("Take out of bin") },
                leadingIcon = { Icon(AppIcons.Close, contentDescription = null) },
                onClick = {
                    menuOpen = false
                    onTakeOut()
                },
            )
        }
    }
}
