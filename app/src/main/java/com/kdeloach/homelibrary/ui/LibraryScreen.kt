package com.kdeloach.homelibrary.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Surface
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.foundation.background
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.runtime.remember
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kdeloach.homelibrary.data.Category
import com.kdeloach.homelibrary.data.Item
import com.kdeloach.homelibrary.ui.theme.HomeLibraryTheme

/** Library home: toolbar with search and Shelf/List switch, the collection, and a + button to scan. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryContent(
    category: Category,
    items: List<Item>,
    listView: Boolean,
    onListViewChange: (Boolean) -> Unit,
    onScanClick: () -> Unit,
    onOpenSettings: () -> Unit,
    onItemClick: (Item) -> Unit,
    modifier: Modifier = Modifier,
    onItemShown: (Item) -> Unit = {},
    onPhotoClick: () -> Unit = {},
    onDeleteItem: (Item) -> Unit = {},
) {
    val query = rememberTextFieldState()
    // Long-pressing an item opens its menu; Delete asks first.
    var deletingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val onDeleteRequest: (Item) -> Unit = { deletingId = it.id }
    items.firstOrNull { it.id == deletingId }?.let { doomed ->
        RemoveItemDialog(
            doomed,
            onConfirm = {
                deletingId = null
                onDeleteItem(doomed)
            },
            onDismiss = { deletingId = null },
        )
    }
    var sortKey by rememberSaveable { mutableStateOf(SortKey.Added) }
    var ascending by rememberSaveable { mutableStateOf(false) }
    val queryText = query.text.toString()
    val shown = filterAndSort(items, queryText, sortKey, ascending)

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp),
            ) {
                Text(category.label, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = onOpenSettings) { Icon(AppIcons.Settings, contentDescription = "Settings") }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
            ) {
                TextField(
                    state = query,
                    placeholder = { Text(if (category == Category.Misc) "Search other items" else "Search ${category.label.lowercase()}") },
                    leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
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
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                SingleChoiceSegmentedButtonRow {
                    SegmentedButton(
                        selected = !listView,
                        onClick = { onListViewChange(false) },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        icon = {},
                    ) { Icon(AppIcons.GridView, contentDescription = "Shelf view", modifier = Modifier.size(20.dp)) }
                    SegmentedButton(
                        selected = listView,
                        onClick = { onListViewChange(true) },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        icon = {},
                    ) { Icon(AppIcons.ViewList, contentDescription = "List view", modifier = Modifier.size(20.dp)) }
                }
            }

            when {
                items.isEmpty() -> EmptyMessage(
                    when (category) {
                        Category.Movie -> "No movies yet. Tap + to add one."
                        Category.Book -> "No books yet. Tap + to add one."
                        Category.Misc -> "Nothing here yet. Tap + to add something."
                    },
                )
                shown.isEmpty() -> EmptyMessage("Nothing matches “${queryText.trim()}”.")
                listView -> LibraryTable(
                    items = shown,
                    sortKey = sortKey,
                    ascending = ascending,
                    onSort = { key ->
                        if (key == sortKey) {
                            ascending = !ascending
                        } else {
                            sortKey = key
                            ascending = key == SortKey.Title
                        }
                    },
                    onClick = onItemClick,
                    onShown = onItemShown,
                    onDelete = onDeleteRequest,
                )
                else -> LibraryShelf(
                    aspect = tileAspect(category),
                    items = shown,
                    onClick = onItemClick,
                    onShown = onItemShown,
                    onDelete = onDeleteRequest,
                )
            }
        }

        AddButton(
            onScanClick = onScanClick,
            onPhotoClick = onPhotoClick,
            modifier = Modifier.align(Alignment.BottomEnd),
        )
    }
}

/** The + speed dial on every tab: take a photo, scan a barcode and, on the Tags tab, create a tag. */
@Composable
fun AddButton(
    onScanClick: () -> Unit,
    onPhotoClick: () -> Unit,
    modifier: Modifier = Modifier,
    onNewTagClick: (() -> Unit)? = null,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    if (expanded) {
        BackHandler { expanded = false }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f))
                .pointerInput(Unit) { detectTapGestures { expanded = false } },
        )
    }
    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.padding(16.dp),
    ) {
        if (expanded) {
            if (onNewTagClick != null) {
                SpeedDialAction("New tag", AppIcons.Tag) {
                    expanded = false
                    onNewTagClick()
                }
            }
            SpeedDialAction("Take photo", AppIcons.Camera) {
                expanded = false
                onPhotoClick()
            }
            SpeedDialAction("Scan barcode", AppIcons.Barcode) {
                expanded = false
                onScanClick()
            }
        }
        FloatingActionButton(onClick = { expanded = !expanded }) {
            Icon(
                if (expanded) AppIcons.Close else AppIcons.Add,
                contentDescription = if (expanded) "Close" else "Add",
            )
        }
    }
}

@Composable
private fun SpeedDialAction(label: String, icon: ImageVector, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 4.dp)) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            shadowElevation = 2.dp,
            onClick = onClick,
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
        }
        Spacer(Modifier.width(12.dp))
        SmallFloatingActionButton(onClick = onClick) { Icon(icon, contentDescription = label) }
    }
}

@Composable
private fun EmptyMessage(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
    )
}

/** Room at the bottom so the + button doesn't cover the last row. */
private val FabClearance = 88.dp

/**
 * Wraps an item's tile or row: a tap opens it, a long press opens its menu
 * (Delete). [content] gets the modifier that handles the presses.
 */
@Composable
private fun ItemMenuBox(
    item: Item,
    onClick: (Item) -> Unit,
    onDelete: (Item) -> Unit,
    content: @Composable (press: Modifier) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        content(Modifier.combinedClickable(onClick = { onClick(item) }, onLongClick = { menuOpen = true }))
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(AppIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                onClick = {
                    menuOpen = false
                    onDelete(item)
                },
            )
        }
    }
}

@Composable
private fun LibraryShelf(
    aspect: Float,
    items: List<Item>,
    onClick: (Item) -> Unit,
    onShown: (Item) -> Unit,
    onDelete: (Item) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 104.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = FabClearance),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(items, key = { it.id }) { item ->
            FetchArtworkWhenShown(item, onShown)
            ItemMenuBox(item, onClick, onDelete) { press ->
                Cover(
                    item = item,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(aspect)
                        .shadow(4.dp, RoundedCornerShape(4.dp))
                        .then(press),
                )
            }
        }
    }
}

@Composable
private fun LibraryTable(
    items: List<Item>,
    sortKey: SortKey,
    ascending: Boolean,
    onSort: (SortKey) -> Unit,
    onClick: (Item) -> Unit,
    onShown: (Item) -> Unit,
    onDelete: (Item) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(bottom = FabClearance),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Spacer(Modifier.width(48.dp))
                HeaderCell("Title", SortKey.Title, sortKey, ascending, onSort, Modifier.weight(1f))
                HeaderCell("Year", SortKey.Year, sortKey, ascending, onSort, Modifier.width(56.dp))
                HeaderCell("Added", SortKey.Added, sortKey, ascending, onSort, Modifier.width(72.dp), TextAlign.End)
            }
            HorizontalDivider()
        }
        items(items, key = { it.id }) { item ->
            FetchArtworkWhenShown(item, onShown)
            ItemMenuBox(item, onClick, onDelete) { press -> TableRow(item, press) }
        }
    }
}

@Composable
private fun TableRow(item: Item, press: Modifier) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .then(press)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Cover(item, Modifier.size(width = 36.dp, height = 50.dp), placeholder = "")
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    item.title ?: item.barcode,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    when {
                        item.title == null -> item.barcodeFormat
                        item.author != null -> item.author
                        else -> item.barcode
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(item.year?.toString().orEmpty(), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(56.dp))
            Text(
                formatAddedDay(item.addedAt),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.width(72.dp),
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
    }
}

/**
 * Lazy lists only compose what's on (or about to come on) screen, so this asks
 * for missing artwork just as an item scrolls into view.
 */
@Composable
internal fun FetchArtworkWhenShown(item: Item, onShown: (Item) -> Unit) {
    val currentOnShown by rememberUpdatedState(onShown)
    LaunchedEffect(item.id, item.coverUrl, item.boxArtUrl, item.coverPath, item.boxArtPath, item.tmdbId) {
        currentOnShown(item)
    }
}

@Composable
private fun HeaderCell(
    label: String,
    key: SortKey,
    current: SortKey,
    ascending: Boolean,
    onSort: (SortKey) -> Unit,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Start,
) {
    val active = key == current
    Text(
        text = if (active) "$label ${if (ascending) "▴" else "▾"}" else label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = textAlign,
        modifier = modifier
            .clickable { onSort(key) }
            .padding(vertical = 8.dp),
    )
}

private val previewItems = listOf("The Matrix" to 1999, "Inception" to 2010, "Jaws" to 1975, "Alien" to 1979, "Heat" to 1995)
    .mapIndexed { i, (title, year) ->
        Item(
            id = i + 1L, barcode = "88392914085$i", barcodeFormat = "UPC-A", barcodeType = "Product",
            addedAt = 1_764_900_000_000L - i * 86_400_000L, title = title, year = year,
        )
    }

@Preview(showBackground = true, widthDp = 412, heightDp = 800)
@Composable
private fun ShelfPreview() {
    HomeLibraryTheme {
        LibraryContent(Category.Movie, previewItems, listView = false, {}, {}, {}, onItemClick = {})
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 800)
@Composable
private fun ListPreview() {
    HomeLibraryTheme {
        LibraryContent(Category.Movie, previewItems, listView = true, {}, {}, {}, onItemClick = {})
    }
}
