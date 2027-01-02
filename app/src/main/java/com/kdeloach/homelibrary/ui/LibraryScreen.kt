package com.kdeloach.homelibrary.ui

import kotlin.math.abs
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Surface
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.foundation.background
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.runtime.remember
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
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.unit.Dp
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
    /** The + button: opens the camera (scan a barcode or take a photo). */
    onAddClick: () -> Unit,
    /** ☰ in the search box: opens the sidebar. */
    onOpenMenu: () -> Unit,
    onItemClick: (Item) -> Unit,
    modifier: Modifier = Modifier,
    onItemShown: (Item) -> Unit = {},
    /** What bulk mode (a long press on an item) can do; null turns it off (previews). */
    bulk: BulkActions? = null,
    /** Picks another kind with the chips under the search box. */
    onCategoryChange: (Category) -> Unit = {},
) {
    val query = rememberTextFieldState()
    val selection = rememberItemSelection()
    val sort = itemSort(ItemTable.Library, SortKey.Added)
    val queryText = query.text.toString()
    val shown = filterAndSort(items, queryText, sort.key, sort.ascending)

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (selection.active && bulk != null) {
                BulkTopBar(selection, all = items, shown = shown, actions = bulk)
            }
            ItemSearchBar(
                query = query,
                listView = listView,
                onListViewChange = onListViewChange,
                leadingIcon = { MenuButton(onOpenMenu) },
                table = ItemTable.Library,
                sort = sort,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            )
            // Which kind of item the Library shows.
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            ) {
                for (kind in Category.entries) {
                    FilterChip(selected = kind == category, onClick = { onCategoryChange(kind) }, label = { Text(kind.label) })
                }
            }

            // A swipe left or right over the items moves to the next or previous chip.
            val swipe = with(LocalDensity.current) { 64.dp.toPx() }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(category, selection.active) {
                        if (selection.active) return@pointerInput
                        var dragged = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { dragged = 0f },
                            onDragEnd = {
                                val next = Category.entries.indexOf(category) + if (dragged < 0) 1 else -1
                                if (abs(dragged) > swipe && next in Category.entries.indices) {
                                    onCategoryChange(Category.entries[next])
                                }
                            },
                        ) { _, dx -> dragged += dx }
                    },
            ) {
            when {
                items.isEmpty() -> EmptyMessage(
                    when (category) {
                        Category.Movie -> "No movies yet. Tap + to add one."
                        Category.Book -> "No books yet. Tap + to add one."
                        Category.Music -> "No music yet. Tap + to add an album."
                        Category.Game -> "No games yet. Tap + to add one."
                        Category.Misc -> "Nothing here yet. Tap + to add something."
                    },
                )
                shown.isEmpty() -> EmptyMessage("Nothing matches “${queryText.trim()}”.")
                listView -> LibraryTable(
                    items = shown,
                    sortKey = sort.key,
                    ascending = sort.ascending,
                    onSort = sort.sortBy,
                    onClick = onItemClick,
                    onShown = onItemShown,
                    selection = selection.takeIf { bulk != null },
                    // Year only when something here has a year (movies and books usually do).
                    columns = itemColumns(ItemTable.Library).filter { it != SortKey.Year || items.any { item -> item.year != null } },
                )
                else -> LibraryShelf(
                    aspect = tileAspect(category),
                    items = shown,
                    onClick = onItemClick,
                    onShown = onItemShown,
                    selection = selection.takeIf { bulk != null },
                )
            }
            }
        }

        if (!selection.active) {
            AddButton(
                onClick = onAddClick,
                modifier = Modifier.align(Alignment.BottomEnd),
            )
        }
    }
}

/**
 * The search box with the Shelf/List switch beside it, over every list of items
 * (library tabs, tag pages, bin pages).
 */
@Composable
internal fun ItemSearchBar(
    query: TextFieldState,
    listView: Boolean,
    onListViewChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable () -> Unit = { Icon(AppIcons.Search, contentDescription = null) },
    /** The table whose columns button shows beside the switch in list view; null for none. */
    table: ItemTable? = null,
    /** The list's sort: in shelf view (no headings) a sort button shows beside the switch. */
    sort: ItemSort? = null,
) {
    val queryText = query.text.toString()
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        TextField(
            state = query,
            placeholder = { Text("Search") },
            leadingIcon = leadingIcon,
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
        if (listView && table != null) {
            ItemColumnsButton(table)
        } else if (!listView && sort != null) {
            SortButton(sort)
        } else {
            Spacer(Modifier.width(8.dp))
        }
        ViewToggle(listView, onListViewChange)
    }
}

/** ☰ at the start of each tab's search box: opens the sidebar. */
@Composable
internal fun MenuButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(AppIcons.Menu, contentDescription = "Open menu") }
}

/** The + button on every tab, for adding items: opens the in-app camera. */
@Composable
fun AddButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    FloatingActionButton(onClick = onClick, modifier = modifier.padding(16.dp)) {
        Icon(AppIcons.AddAPhoto, contentDescription = "Add items with the camera")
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

@Composable
private fun LibraryShelf(
    aspect: Float,
    items: List<Item>,
    onClick: (Item) -> Unit,
    onShown: (Item) -> Unit,
    selection: ItemSelection?,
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
            SelectableCover(if (selection?.active == true) item.id in selection.ids else null) { picked ->
                Cover(
                    item = item,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(aspect)
                        .shadow(4.dp, RoundedCornerShape(4.dp))
                        .then(picked)
                        .then(selection?.pressModifier(item, onClick) ?: Modifier.clickable { onClick(item) }),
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
    selection: ItemSelection?,
    columns: List<SortKey>,
) {
    LazyColumn(
        contentPadding = PaddingValues(bottom = FabClearance),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            ItemTableHeader(sortKey, ascending, onSort, columns, selecting = selection?.active == true)
        }
        items(items, key = { it.id }) { item ->
            FetchArtworkWhenShown(item, onShown)
            TableRow(
                item,
                selection?.pressModifier(item, onClick) ?: Modifier.clickable { onClick(item) },
                selected = if (selection?.active == true) item.id in selection.ids else null,
                columns = columns,
            )
        }
    }
}

/**
 * The sortable column headings over item table rows: Title, then [columns] (picked with the
 * columns button: Year, Scanned, Tagged, Binned). Tapping one sorts by it; again flips the order.
 */
@Composable
internal fun ItemTableHeader(
    sortKey: SortKey,
    ascending: Boolean,
    onSort: (SortKey) -> Unit,
    columns: List<SortKey>,
    selecting: Boolean = false,
    inset: Dp = 16.dp,
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = inset, vertical = 4.dp),
        ) {
            Spacer(Modifier.width(if (selecting) 92.dp else 48.dp))
            HeaderCell("Title", SortKey.Title, sortKey, ascending, onSort, Modifier.weight(1f))
            for (column in columns) {
                HeaderCell(
                    column.columnLabel, column, sortKey, ascending, onSort, Modifier.width(column.columnWidth),
                    if (column == SortKey.Year) TextAlign.Start else TextAlign.End,
                )
            }
        }
        HorizontalDivider()
    }
}

/** The Shelf/List switch, on the library tabs and on tag pages (each with its own setting). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ViewToggle(listView: Boolean, onListViewChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    SingleChoiceSegmentedButtonRow(modifier = modifier) {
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

/** One item as a table row: cover, title and author, year, day added. [inset] is the side padding; [selected] non-null adds a checkbox (bulk mode). */
@Composable
internal fun TableRow(
    item: Item,
    press: Modifier,
    inset: Dp = 16.dp,
    selected: Boolean? = null,
    columns: List<SortKey> = listOf(SortKey.Year, SortKey.Added),
    /** When it got the tag whose page this is: the Tagged column. */
    taggedAt: Long? = null,
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(if (selected == true) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f) else Color.Transparent)
                .then(press)
                .padding(horizontal = inset, vertical = 8.dp),
        ) {
            // In bulk mode: whether this row is picked (the row's press picks it).
            if (selected != null) {
                Checkbox(checked = selected, onCheckedChange = null, modifier = Modifier.padding(end = 20.dp))
            }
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
            for (column in columns) {
                if (column == SortKey.Year) {
                    Text(item.year?.toString().orEmpty(), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(column.columnWidth))
                } else {
                    val date = when (column) {
                        SortKey.Tagged -> taggedAt
                        SortKey.Binned -> item.binnedAt
                        else -> item.addedAt
                    }
                    Text(
                        date?.let(::formatAddedDay).orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(column.columnWidth),
                    )
                }
            }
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
