package com.kdeloach.homelibrary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kdeloach.homelibrary.data.Bin
import com.kdeloach.homelibrary.data.BinWithCount
import com.kdeloach.homelibrary.data.Item
import com.kdeloach.homelibrary.data.Tag
import com.kdeloach.homelibrary.data.TagTree
import com.kdeloach.homelibrary.data.TagWithCount
import com.kdeloach.homelibrary.ui.theme.HomeLibraryTheme

/** The Bins tab: every scanned box or shelf code, with the tags in it. The button scans a new one. */
@Composable
fun BinsListContent(
    bins: List<BinWithCount>,
    tags: List<TagWithCount>,
    onOpen: (Bin) -> Unit,
    onScanBin: () -> Unit,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val query = rememberTextFieldState()
    val queryText = query.text.toString().trim()
    val tree = remember(tags) { TagTree(tags.map { it.tag }) }
    val tagsByCode = remember(tags) { tags.map { it.tag }.filter { it.code != null }.groupBy { it.code } }
    fun tagNames(bin: Bin) = tagsByCode[bin.code].orEmpty().map { tree.label(it) }.sorted()
    val shown = if (queryText.isEmpty()) {
        bins
    } else {
        bins.filter { entry ->
            entry.bin.code.contains(queryText, ignoreCase = true) ||
                entry.bin.name.orEmpty().contains(queryText, ignoreCase = true) ||
                tagNames(entry.bin).any { it.contains(queryText, ignoreCase = true) }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            TextField(
                state = query,
                placeholder = { Text("Search bins") },
                leadingIcon = { MenuButton(onOpenMenu) },
                trailingIcon = if (queryText.isNotEmpty()) {
                    { IconButton(onClick = { query.clearText() }) { Icon(AppIcons.Close, contentDescription = "Clear search") } }
                } else {
                    null
                },
                lineLimits = TextFieldLineLimits.SingleLine,
                shape = RoundedCornerShape(28.dp),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            )
            when {
                bins.isEmpty() -> BinMessage(
                    "No bins yet. A bin is a QR code or barcode stuck on a box or shelf. " +
                        "Tap the scan button to add one, then link tags to it.",
                )
                shown.isEmpty() -> BinMessage("No bins match “$queryText”.")
                else -> LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                    items(shown, key = { it.bin.id }) { entry ->
                        BinRow(entry, tagNames(entry.bin), onClick = { onOpen(entry.bin) })
                        HorizontalDivider(modifier = Modifier.padding(start = 80.dp))
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = onScanBin,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
        ) {
            Icon(AppIcons.QrCode, contentDescription = "Add a bin by scanning its code")
        }
    }
}

@Composable
private fun BinRow(entry: BinWithCount, tagNames: List<String>, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        BinIcon(48.dp)
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                entry.bin.label,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOf(
                    tagNames.joinToString(", ").ifEmpty { "No tags" },
                    itemCountLabel(entry.itemCount),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BinIcon(size: Dp) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Icon(AppIcons.QrCode, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

@Composable
private fun BinMessage(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
    )
}

/**
 * A bin's page: its name (or code), the tags in it (tap to open, long press to take one
 * out, Add tag to put more in), then every item on those tags.
 */
@Composable
fun BinDetailContent(
    bin: Bin,
    binTags: List<Tag>,
    items: List<Item>,
    onBack: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onAddTags: () -> Unit,
    onOpenTag: (Tag) -> Unit,
    onRemoveTag: (Tag) -> Unit,
    onItemClick: (Item) -> Unit,
    modifier: Modifier = Modifier,
    onItemShown: (Item) -> Unit = {},
) {
    var renaming by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
            IconButton(onClick = onBack) { Icon(AppIcons.ArrowBack, contentDescription = "Back") }
            Text(
                bin.label,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { renaming = true }) { Icon(AppIcons.Edit, contentDescription = "Rename bin") }
            Box {
                IconButton(onClick = { menuOpen = true }) { Icon(AppIcons.MoreVert, contentDescription = "More") }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Delete bin", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(AppIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        onClick = {
                            menuOpen = false
                            confirmDelete = true
                        },
                    )
                }
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 104.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BinIcon(56.dp)
                        Spacer(Modifier.width(16.dp))
                        Text(
                            listOfNotNull(
                                bin.code.takeIf { bin.name != null },
                                if (binTags.size == 1) "1 tag" else "${binTags.size} tags",
                                itemCountLabel(items.size),
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SectionLabel("Tags")
                    TagChips(
                        tags = binTags,
                        onAdd = onAddTags,
                        onClick = onOpenTag,
                        addLabel = "Add tag",
                        onRemove = onRemoveTag,
                        removeLabel = "Take out of this bin",
                    )
                    SectionLabel("Items")
                    if (items.isEmpty()) {
                        Text(
                            if (binTags.isEmpty()) "Add tags to this bin to see their items here." else "Its tags have no items yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            items(items, key = { it.id }) { item ->
                FetchArtworkWhenShown(item, onItemShown)
                Cover(
                    item = item,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(COVER_ASPECT)
                        .shadow(4.dp, RoundedCornerShape(4.dp))
                        .clickable { onItemClick(item) },
                )
            }
        }
    }

    if (renaming) {
        val name = rememberTextFieldState(initialText = bin.name.orEmpty())
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Name this bin") },
            text = {
                OutlinedTextField(
                    state = name,
                    label = { Text("Name") },
                    placeholder = { Text(bin.code) },
                    lineLimits = TextFieldLineLimits.SingleLine,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    renaming = false
                    onRename(name.text.toString())
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete “${bin.label}”?") },
            text = { Text("Its tags and items stay; they're just no longer in this bin.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

private val previewTags = listOf(
    Tag(id = 1, name = "garage", createdAt = 0, color = 2),
    Tag(id = 2, name = "tools", parentId = 1, createdAt = 0, code = "BIN-0007", color = 4),
    Tag(id = 3, name = "cables", parentId = 1, createdAt = 0, code = "BIN-0007", color = 6),
    Tag(id = 4, name = "winter clothes", createdAt = 0, code = "BIN-0003", color = 8),
)

@Preview(showBackground = true, widthDp = 412, heightDp = 800)
@Composable
private fun BinsListPreview() {
    HomeLibraryTheme {
        BinsListContent(
            bins = listOf(
                BinWithCount(Bin(id = 1, code = "BIN-0007", createdAt = 0), 14),
                BinWithCount(Bin(id = 2, code = "BIN-0003", name = "Hall closet", createdAt = 0), 9),
            ),
            tags = previewTags.map { TagWithCount(it, 3) },
            onOpen = {},
            onScanBin = {},
            onOpenMenu = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 800)
@Composable
private fun BinDetailPreview() {
    HomeLibraryTheme {
        BinDetailContent(
            bin = Bin(id = 1, code = "BIN-0007", createdAt = 0),
            binTags = previewTags.filter { it.code == "BIN-0007" },
            items = emptyList(),
            onBack = {}, onRename = {}, onDelete = {}, onAddTags = {}, onOpenTag = {}, onRemoveTag = {}, onItemClick = {},
        )
    }
}
