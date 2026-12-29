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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kdeloach.homelibrary.data.Bin
import com.kdeloach.homelibrary.data.BinWithCount
import com.kdeloach.homelibrary.data.Item
import com.kdeloach.homelibrary.ui.theme.HomeLibraryTheme

/** The Bins tab: every scanned box or shelf code, with how many items are in it. The button scans a new one. */
@Composable
fun BinsListContent(
    bins: List<BinWithCount>,
    onOpen: (Bin) -> Unit,
    onScanBin: () -> Unit,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val query = rememberTextFieldState()
    val queryText = query.text.toString().trim()
    val shown = if (queryText.isEmpty()) {
        bins
    } else {
        bins.filter { entry ->
            entry.bin.code.contains(queryText, ignoreCase = true) ||
                entry.bin.name.orEmpty().contains(queryText, ignoreCase = true)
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
                        "Tap the scan button to add one, then put items in it.",
                )
                shown.isEmpty() -> BinMessage("No bins match “$queryText”.")
                else -> LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                    items(shown, key = { it.bin.id }) { entry ->
                        BinRow(entry, onClick = { onOpen(entry.bin) })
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
private fun BinRow(entry: BinWithCount, onClick: () -> Unit) {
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
                listOfNotNull(
                    entry.bin.code.takeIf { entry.bin.name != null },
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
 * A bin's page: its name (or code) and the items in it. A long press starts bulk mode, where
 * ⋮ › Move to bin moves items to another bin or out of this one.
 */
@Composable
fun BinDetailContent(
    bin: Bin,
    items: List<Item>,
    onBack: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onItemClick: (Item) -> Unit,
    modifier: Modifier = Modifier,
    onItemShown: (Item) -> Unit = {},
    /** What bulk mode can do; null turns it off (previews). */
    bulk: BulkActions? = null,
    /** Items as table rows instead of covers (the same setting as tag pages). */
    listView: Boolean = false,
    onListViewChange: (Boolean) -> Unit = {},
) {
    var renaming by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val selection = rememberItemSelection()
    val query = rememberTextFieldState()
    var sortKey by rememberSaveable { mutableStateOf(SortKey.Binned) }
    var ascending by rememberSaveable { mutableStateOf(false) }
    val queryText = query.text.toString()
    val shown = filterAndSort(items, queryText, sortKey, ascending)
    // The Year column only when something in the bin has a year.
    val showYear = items.any { it.year != null }
    val picking = selection.takeIf { bulk != null }

    Column(modifier = modifier.fillMaxSize()) {
        if (selection.active && bulk != null) {
            BulkTopBar(selection, all = items, shown = shown, actions = bulk)
        } else {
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
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 104.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(if (listView) 0.dp else 12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BinIcon(56.dp)
                        Spacer(Modifier.width(16.dp))
                        Text(
                            bin.code.takeIf { bin.name != null } ?: "Scanned code",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SectionLabel(itemCountLabel(items.size).replaceFirstChar { it.uppercase() })
                    if (items.isEmpty()) {
                        Text(
                            "Nothing in this bin yet. In any list, long-press items, then choose ⋮ › Move to bin.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    } else {
                        ItemSearchBar(
                            query = query,
                            placeholder = "Search ${bin.label}",
                            listView = listView,
                            onListViewChange = onListViewChange,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        if (shown.isEmpty()) {
                            Text(
                                "Nothing matches “${queryText.trim()}”.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 12.dp),
                            )
                        } else if (listView) {
                            Box(Modifier.padding(top = 8.dp)) {
                                ItemTableHeader(
                                    sortKey, ascending,
                                    onSort = { key ->
                                        if (key == sortKey) {
                                            ascending = !ascending
                                        } else {
                                            sortKey = key
                                            ascending = key == SortKey.Title
                                        }
                                    },
                                    dateKey = SortKey.Binned,
                                    showYear = showYear,
                                    selecting = selection.active,
                                    inset = 0.dp,
                                )
                            }
                        }
                    }
                }
            }
            if (listView) {
                items(shown, key = { it.id }, span = { GridItemSpan(maxLineSpan) }) { item ->
                    FetchArtworkWhenShown(item, onItemShown)
                    TableRow(
                        item,
                        picking?.pressModifier(item, onItemClick) ?: Modifier.clickable { onItemClick(item) },
                        inset = 0.dp,
                        selected = if (selection.active) item.id in selection.ids else null,
                        date = item.binnedAt ?: item.addedAt,
                        showYear = showYear,
                    )
                }
            } else {
                items(shown, key = { it.id }) { item ->
                    FetchArtworkWhenShown(item, onItemShown)
                    SelectableCover(if (picking?.active == true) item.id in picking.ids else null) { picked ->
                        Cover(
                            item = item,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(COVER_ASPECT)
                                .shadow(4.dp, RoundedCornerShape(4.dp))
                                .then(picked)
                                .then(picking?.pressModifier(item, onItemClick) ?: Modifier.clickable { onItemClick(item) }),
                        )
                    }
                }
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
            text = { Text("Its items stay in your library; they're just no longer in a bin.") },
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

@Preview(showBackground = true, widthDp = 412, heightDp = 800)
@Composable
private fun BinsListPreview() {
    HomeLibraryTheme {
        BinsListContent(
            bins = listOf(
                BinWithCount(Bin(id = 1, code = "BIN-0007", createdAt = 0), 14),
                BinWithCount(Bin(id = 2, code = "BIN-0003", name = "Hall closet", createdAt = 0), 9),
            ),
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
            items = emptyList(),
            onBack = {}, onRename = {}, onDelete = {}, onItemClick = {},
        )
    }
}

/**
 * Picks the bin for items: "No bin", each bin (the [current] one marked, if [highlightCurrent]),
 * or "Scan a bin's code" for one not added yet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BinPickerSheet(
    bins: List<BinWithCount>,
    current: Long?,
    onPick: (binId: Long?) -> Unit,
    onScanNew: () -> Unit,
    onDismiss: () -> Unit,
    highlightCurrent: Boolean = true,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            "Move to bin",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                BinPickerRow(
                    title = "Scan a bin's code",
                    subtitle = "Adds the bin if it's new",
                    icon = AppIcons.QrCode,
                    selected = null,
                    onClick = onScanNew,
                )
            }
            items(bins, key = { it.bin.id }) { entry ->
                BinPickerRow(
                    title = entry.bin.label,
                    subtitle = itemCountLabel(entry.itemCount),
                    icon = AppIcons.Bin,
                    selected = highlightCurrent && current == entry.bin.id,
                    onClick = { onPick(entry.bin.id) },
                )
            }
            item {
                BinPickerRow(
                    title = "No bin",
                    subtitle = "Take them out of their bin",
                    icon = AppIcons.Close,
                    selected = highlightCurrent && current == null,
                    onClick = { onPick(null) },
                )
            }
        }
    }
}

@Composable
private fun BinPickerRow(title: String, subtitle: String, icon: ImageVector, selected: Boolean?, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 10.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (selected == true) Icon(AppIcons.Check, contentDescription = "Current bin", tint = MaterialTheme.colorScheme.primary)
    }
}
