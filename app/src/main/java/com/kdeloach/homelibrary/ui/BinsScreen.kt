package com.kdeloach.homelibrary.ui

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.border
import com.kdeloach.homelibrary.data.nextBinCode
import com.kdeloach.homelibrary.bins.qrBitmap
import java.io.File
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.Image
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.combinedClickable
import androidx.activity.compose.BackHandler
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

/**
 * The Bins tab: every bin, with how many items are in it. + adds one by name or by scanning
 * its code; a long press picks bins to rename together.
 */
@Composable
fun BinsListContent(
    bins: List<BinWithCount>,
    onOpen: (Bin) -> Unit,
    onScanBin: () -> Unit,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier,
    /** Adds a bin with no code, by name. */
    onCreateBin: (String) -> Unit = {},
    /** Names the picked bins (bin id to name). */
    onRenameBins: (Map<Long, String>) -> Unit = {},
    /** Prints the picked bins' QR codes, each with its name under it. */
    onPrint: (List<Bin>) -> Unit = {},
    /** How many items are in no bin; the "Not in a bin" row below the bins opens them. */
    unbinnedCount: Int = 0,
    onOpenUnbinned: () -> Unit = {},
    /** The highest bin number given out so far: New bin's code comes after it. */
    lastBinNumber: Int = 0,
    /** The columns shown after Name, chosen with the columns button (kept in settings). */
    columns: Set<BinSort> = setOf(BinSort.Updated),
    onColumnsChange: (Set<BinSort>) -> Unit = {},
) {
    val query = rememberTextFieldState()
    val queryText = query.text.toString().trim()
    var sort by rememberSaveable { mutableStateOf(BinSort.Updated) }
    var ascending by rememberSaveable { mutableStateOf(false) }
    var columnsMenu by remember { mutableStateOf(false) }
    // Tapping a heading sorts by it; tapping it again flips the order. Names start A→Z, the rest highest first.
    fun sortBy(option: BinSort) {
        if (option == sort) {
            ascending = !ascending
        } else {
            sort = option
            ascending = option == BinSort.Name
        }
    }
    val matching = if (queryText.isEmpty()) {
        bins
    } else {
        bins.filter { entry ->
            entry.bin.code?.contains(queryText, ignoreCase = true) == true ||
                entry.bin.name.orEmpty().contains(queryText, ignoreCase = true)
        }
    }
    val shown = sortBins(matching, sort, ascending)
    var picked by rememberSaveable { mutableStateOf(LongArray(0)) }
    // Bins deleted elsewhere drop out of the selection.
    val pickedIds = picked.toSet().intersect(bins.map { it.bin.id }.toSet())
    val selecting = pickedIds.isNotEmpty()
    fun toggle(id: Long) {
        picked = (if (id in pickedIds) pickedIds - id else pickedIds + id).toLongArray()
    }
    var addMenu by remember { mutableStateOf(false) }
    var naming by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = selecting) { picked = LongArray(0) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (selecting) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(4.dp),
                ) {
                    IconButton(onClick = { picked = LongArray(0) }) { Icon(AppIcons.Close, contentDescription = "Done") }
                    Text(
                        "${pickedIds.size} selected",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = {
                        onPrint(bins.map { it.bin }.filter { it.id in pickedIds })
                    }) { Icon(AppIcons.Print, contentDescription = "Print codes") }
                    IconButton(onClick = { renaming = true }) { Icon(AppIcons.Edit, contentDescription = "Rename") }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                ) {
                    TextField(
                        state = query,
                        placeholder = { Text("Search") },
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
                        modifier = Modifier.weight(1f),
                    )
                    // Which columns follow Name.
                    Box {
                        IconButton(onClick = { columnsMenu = true }) { Icon(AppIcons.ViewColumn, contentDescription = "Columns") }
                        DropdownMenu(expanded = columnsMenu, onDismissRequest = { columnsMenu = false }) {
                            for (option in BIN_COLUMNS) {
                                val shownColumn = option in columns
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    leadingIcon = { Checkbox(checked = shownColumn, onCheckedChange = null) },
                                    onClick = { onColumnsChange(if (shownColumn) columns - option else columns + option) },
                                )
                            }
                        }
                    }
                }
            }
            when {
                bins.isEmpty() -> BinMessage(
                    "No bins yet. A bin is a box or shelf, usually with a QR code or barcode stuck on it. " +
                        "Tap + to add one, then put items in it.",
                )
                shown.isEmpty() -> BinMessage("No bins match “$queryText”.")
                else -> LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                    item(key = "header") {
                        BinTableHeader(sort, ascending, BIN_COLUMNS.filter { it in columns }, selecting, onSort = ::sortBy)
                    }
                    items(shown, key = { it.bin.id }) { entry ->
                        val id = entry.bin.id
                        BinRow(
                            entry,
                            columns = BIN_COLUMNS.filter { it in columns },
                            selected = if (selecting) id in pickedIds else null,
                            onClick = { if (selecting) toggle(id) else onOpen(entry.bin) },
                            onLongClick = { toggle(id) },
                        )
                        HorizontalDivider(modifier = Modifier.padding(start = 80.dp))
                    }
                    if (queryText.isEmpty() && !selecting) {
                        item(key = "unbinned") { UnbinnedRow(unbinnedCount, onOpenUnbinned) }
                    }
                }
            }
        }
        if (!selecting) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
            ) {
                FloatingActionButton(onClick = { addMenu = true }) {
                    Icon(AppIcons.Add, contentDescription = "Add a bin")
                }
                DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("New bin") },
                        leadingIcon = { Icon(AppIcons.Add, contentDescription = null) },
                        onClick = {
                            addMenu = false
                            naming = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Scan a code") },
                        leadingIcon = { Icon(AppIcons.QrCode, contentDescription = null) },
                        onClick = {
                            addMenu = false
                            onScanBin()
                        },
                    )
                }
            }
        }
    }

    if (naming) {
        // The new bin's code (what its printed QR holds) is the next BIN-NNN; the name starts as it.
        val code = remember { nextBinCode(bins.map { it.bin.code }, lastBinNumber) }
        val name = rememberTextFieldState(initialText = code)
        AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text("New bin") },
            text = {
                OutlinedTextField(
                    state = name,
                    label = { Text("Name") },
                    supportingText = { Text("Code $code") },
                    lineLimits = TextFieldLineLimits.SingleLine,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        naming = false
                        onCreateBin(name.text.toString())
                    },
                ) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { naming = false }) { Text("Cancel") } },
        )
    }
    if (renaming && selecting) {
        val toRename = bins.map { it.bin }.filter { it.id in pickedIds }
        RenameBinsDialog(
            bins = toRename,
            onSave = { names ->
                renaming = false
                picked = LongArray(0)
                onRenameBins(names)
            },
            onDismiss = { renaming = false },
        )
    }
}

/** A text box per bin, all saved together. */
@Composable
private fun RenameBinsDialog(bins: List<Bin>, onSave: (Map<Long, String>) -> Unit, onDismiss: () -> Unit) {
    val fields = remember(bins.map { it.id }) { bins.map { it to TextFieldState(it.name.orEmpty()) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (bins.size == 1) "Rename bin" else "Rename ${bins.size} bins") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                for ((bin, state) in fields) {
                    OutlinedTextField(
                        state = state,
                        label = { Text(bin.code ?: "No code", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        placeholder = { Text("Name") },
                        lineLimits = TextFieldLineLimits.SingleLine,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(fields.associate { (bin, state) -> bin.id to state.text.toString() }) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun BinRow(entry: BinWithCount, columns: List<BinSort>, selected: Boolean?, onClick: () -> Unit, onLongClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        if (selected != null) {
            Checkbox(checked = selected, onCheckedChange = null)
            Spacer(Modifier.width(12.dp))
        }
        BinThumbnail(entry.bin, 48.dp)
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                entry.bin.label,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // The item count is here unless it has its own column.
            val countLine = itemCountLabel(entry.itemCount).takeIf { BinSort.Items !in columns }
            Text(
                listOfNotNull(binCodeLine(entry.bin), countLine).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        for (column in columns) {
            Text(
                when (column) {
                    BinSort.Created -> formatAddedDay(entry.bin.createdAt)
                    BinSort.Updated -> formatAddedDay(entry.bin.updatedAt)
                    else -> entry.itemCount.toString()
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.width(column.width),
            )
        }
    }
}

/** The columns that can follow Name, in the order they're shown. */
val BIN_COLUMNS = listOf(BinSort.Items, BinSort.Created, BinSort.Updated)

/** The Bins tab's column headings: Name and the chosen columns; tapping one sorts by it, again flips the order. */
@Composable
private fun BinTableHeader(sort: BinSort, ascending: Boolean, columns: List<BinSort>, selecting: Boolean, onSort: (BinSort) -> Unit) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp),
        ) {
            // Over the checkbox (when picking) and the thumbnail.
            Spacer(Modifier.width(if (selecting) 100.dp else 64.dp))
            BinHeaderCell("Name", BinSort.Name, sort, ascending, onSort, Modifier.weight(1f))
            for (column in columns) {
                BinHeaderCell(column.label, column, sort, ascending, onSort, Modifier.width(column.width), TextAlign.End)
            }
        }
        HorizontalDivider()
    }
}

@Composable
private fun BinHeaderCell(
    label: String,
    key: BinSort,
    current: BinSort,
    ascending: Boolean,
    onSort: (BinSort) -> Unit,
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

/** How the Bins tab is ordered. */
enum class BinSort(val label: String, val key: String, val width: Dp) {
    Name("Name", "name", 0.dp),
    Items("Items", "items", 56.dp),
    Created("Created", "created", 80.dp),
    Updated("Updated", "updated", 80.dp),
}

/** [bins] in [sort] order (Name: by label, ignoring case; dates: by time, then id). */
fun sortBins(bins: List<BinWithCount>, sort: BinSort, ascending: Boolean): List<BinWithCount> {
    val comparator: Comparator<BinWithCount> = when (sort) {
        BinSort.Name -> compareBy<BinWithCount>({ it.bin.label.lowercase() }, { it.bin.id })
        BinSort.Created -> compareBy<BinWithCount>({ it.bin.createdAt }, { it.bin.id })
        BinSort.Updated -> compareBy<BinWithCount>({ it.bin.updatedAt }, { it.bin.id })
        BinSort.Items -> compareBy<BinWithCount>({ it.itemCount }, { it.bin.id })
    }
    return bins.sortedWith(if (ascending) comparator else comparator.reversed())
}

/** The last row of the Bins tab: items that aren't in any bin. */
@Composable
private fun UnbinnedRow(count: Int, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp)),
        ) {
            Icon(AppIcons.Bin, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(NOT_IN_A_BIN, style = MaterialTheme.typography.titleMedium)
            Text(
                itemCountLabel(count),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The title of the page listing items that aren't in any bin. */
const val NOT_IN_A_BIN = "Not in a bin"

/** The code under a bin's name: "No code", the code, or nothing when the code is already its label. */
private fun binCodeLine(bin: Bin): String? = when {
    bin.code == null -> "No code"
    bin.name.isNullOrBlank() -> null
    else -> bin.code
}

/** A bin's photo, cropped square, or the bin icon when it has none. */
@Composable
internal fun BinThumbnail(bin: Bin, size: Dp) {
    if (bin.photoPath == null) return BinIcon(size)
    AsyncImage(
        model = File(bin.photoPath),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size / 6)),
    )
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
        Icon(
            AppIcons.Bin,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(size * 0.5f),
        )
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
    /** Null: the "Not in a bin" page, listing items in no bin (no photo, code, notes or menu). */
    bin: Bin?,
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
    /** Scans a code to link to this bin, replacing its old one. */
    onLinkCode: () -> Unit = {},
    onRemoveCode: () -> Unit = {},
    onTakePhoto: () -> Unit = {},
    onChoosePhoto: () -> Unit = {},
    onRemovePhoto: () -> Unit = {},
    onNotesChange: (String) -> Unit = {},
    /** Prints this bin's QR code with its name under it. */
    onPrint: () -> Unit = {},
) {
    var photoMenu by rememberSaveable { mutableStateOf(false) }
    var showingCode by rememberSaveable { mutableStateOf(false) }
    val notes = rememberTextFieldState(initialText = bin?.notes.orEmpty())
    SaveWhenEdited(notes, onNotesChange)
    var renaming by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val selection = rememberItemSelection()
    val query = rememberTextFieldState()
    // Items in no bin have no Binned date, so that page sorts and shows by Scanned.
    val dateKey = if (bin == null) SortKey.Added else SortKey.Binned
    var sortKey by rememberSaveable { mutableStateOf(dateKey) }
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
                    bin?.label ?: NOT_IN_A_BIN,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (bin != null) IconButton(onClick = { renaming = true }) { Icon(AppIcons.Edit, contentDescription = "Rename bin") }
                if (bin != null) Box {
                    IconButton(onClick = { menuOpen = true }) { Icon(AppIcons.MoreVert, contentDescription = "More") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(if (bin.code == null) "Link a code" else "Change code") },
                            leadingIcon = { Icon(AppIcons.QrCode, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onLinkCode()
                            },
                        )
                        if (bin.code != null) {
                            DropdownMenuItem(
                                text = { Text("Remove code") },
                                leadingIcon = { Icon(AppIcons.Close, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    onRemoveCode()
                                },
                            )
                        }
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
                    if (bin != null) Box {
                        BinPhoto(bin, onClick = { photoMenu = true })
                        DropdownMenu(expanded = photoMenu, onDismissRequest = { photoMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Take photo") },
                                leadingIcon = { Icon(AppIcons.Camera, contentDescription = null) },
                                onClick = {
                                    photoMenu = false
                                    onTakePhoto()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Choose from gallery") },
                                leadingIcon = { Icon(AppIcons.GridView, contentDescription = null) },
                                onClick = {
                                    photoMenu = false
                                    onChoosePhoto()
                                },
                            )
                            if (bin.photoPath != null) {
                                DropdownMenuItem(
                                    text = { Text("Remove photo") },
                                    leadingIcon = { Icon(AppIcons.Delete, contentDescription = null) },
                                    onClick = {
                                        photoMenu = false
                                        onRemovePhoto()
                                    },
                                )
                            }
                        }
                    }
                    val code = bin?.code
                    if (bin != null) OutlinedButton(
                        onClick = { if (code != null) showingCode = true else onLinkCode() },
                        modifier = Modifier.padding(top = 12.dp),
                    ) {
                        Icon(AppIcons.QrCode, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(code ?: "Link a code", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (bin != null) SectionLabel("Notes")
                    if (bin != null) OutlinedTextField(
                        state = notes,
                        placeholder = { Text("Where it is, what's in it…") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    )
                    SectionLabel(itemCountLabel(items.size).replaceFirstChar { it.uppercase() })
                    if (items.isEmpty()) {
                        Text(
                            if (bin == null) {
                                "Every item is in a bin."
                            } else {
                                "Nothing in this bin yet. In any list, long-press items, then choose ⋮ › Move to bin."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    } else {
                        ItemSearchBar(
                            query = query,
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
                                    dateKey = dateKey,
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
                        date = if (bin == null) item.addedAt else item.binnedAt ?: item.addedAt,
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

    if (bin == null) return
    val shownCode = bin.code
    if (showingCode && shownCode != null) {
        QrCodeDialog(bin.label, shownCode, onPrint = onPrint, onDismiss = { showingCode = false })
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
                    placeholder = { Text(bin.code ?: "Name") },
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

/** The bin's photo, or a prompt to add one; tapping offers take, choose or remove. */
@Composable
private fun BinPhoto(bin: Bin, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(onClick = onClick),
    ) {
        if (bin.photoPath != null) {
            AsyncImage(
                model = File(bin.photoPath),
                contentDescription = "Photo of ${bin.label}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(AppIcons.Camera, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Add a photo of the box or shelf",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

/** The bin's QR code, big enough to scan from the screen, with its name under it. */
@Composable
private fun QrCodeDialog(name: String, code: String, onPrint: () -> Unit, onDismiss: () -> Unit) {
    val qr = remember(code) { qrBitmap(code, 600).asImageBitmap() }
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Image(
                    bitmap = qr,
                    contentDescription = "QR code $code",
                    filterQuality = FilterQuality.None,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White),
                )
                Spacer(Modifier.height(12.dp))
                Text(name, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                if (name != code) {
                    Text(
                        code,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = {
            TextButton(onClick = {
                onDismiss()
                onPrint()
            }) { Text("Print") }
        },
    )
}
