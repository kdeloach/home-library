package com.kdeloach.homelibrary.ui

import androidx.compose.ui.text.font.FontWeight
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kdeloach.homelibrary.data.Item
import com.kdeloach.homelibrary.data.TAG_COLOR_COUNT
import com.kdeloach.homelibrary.data.UNCATEGORIZED
import com.kdeloach.homelibrary.data.RECENT_SUB_TAGS
import com.kdeloach.homelibrary.data.Tag
import com.kdeloach.homelibrary.data.TagTree
import com.kdeloach.homelibrary.data.treeOrder
import com.kdeloach.homelibrary.data.TagWithCount
import com.kdeloach.homelibrary.ui.theme.HomeLibraryTheme

/** The Tags tab: every tag with its photo, item count and notes, plus a + button to create one. */
@Composable
fun TagsListContent(
    tags: List<TagWithCount>,
    onOpen: (Tag) -> Unit,
    /** The + button at the bottom right: asks for the new tag's name (see [naming]). */
    onAdd: () -> Unit,
    /** Asking for the new tag's name. */
    naming: Boolean,
    onCreate: (String) -> Unit,
    onCancelCreate: () -> Unit,
    /** ☰ in the search box: opens the sidebar. */
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier,
    /** Tags whose sub-tags are showing (collapsed by default); kept by the caller so it lasts while tag pages are open. */
    expanded: Set<Long> = emptySet(),
    onToggleExpanded: (Long) -> Unit = {},
    /**
     * If set, lists only this tag's sub-tags (the "All sub-tags" page): the search box gets a back
     * arrow ([onBack]) in place of ☰, and + makes a sub-tag of it.
     */
    parent: Tag? = null,
    onBack: () -> Unit = {},
) {
    val query = rememberTextFieldState()
    val queryText = query.text.toString().trim()
    // The tag tree, sub-tags hidden under collapsed parents; a search lists matches at any depth.
    val tree = remember(tags) { TagTree(tags.map { it.tag }) }
    // Under [parent], only its sub-tags, indented from it.
    fun inScope(tag: Tag) = parent == null || tree.isUnder(tag, parent.id)
    val baseDepth = parent?.let { tree.depth(it) + 1 } ?: 0
    val scoped = tags.filter { inScope(it.tag) }
    val subTagCounts = tags.mapNotNull { it.tag.parentId }.groupingBy { it }.eachCount()
    val tableColumns = LocalTableColumns.current
    val columns = tableColumns.shown(TAGS_TABLE, TAG_COLUMNS, listOf(TagSort.Items)) { it.name }
    // Tapping a heading sorts by it (sub-tags among their siblings); again flips the order.
    var sort by rememberSaveable { mutableStateOf(TagSort.Name) }
    var ascending by rememberSaveable { mutableStateOf(true) }
    val order = tagOrder(sort, ascending) { subTagCounts[it] ?: 0 }
    val shown = if (queryText.isEmpty()) {
        treeOrder(tags, order) { it.tag }.filter { entry ->
            inScope(entry.tag) && tree.ancestors(entry.tag).all { it.id in expanded || !inScope(it) }
        }
    } else {
        scoped.filter {
            it.tag.name.contains(queryText, ignoreCase = true) || it.tag.notes.orEmpty().contains(queryText, ignoreCase = true)
        }.sortedWith(order)
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            ) {
                TextField(
                    state = query,
                    placeholder = { Text("Search") },
                    leadingIcon = {
                        if (parent == null) {
                            MenuButton(onOpenMenu)
                        } else {
                            IconButton(onClick = onBack) { Icon(AppIcons.ArrowBack, contentDescription = "Back") }
                        }
                    },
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
                ColumnsButton(TAG_COLUMNS, columns, { it.label }) { picked -> tableColumns.set(TAGS_TABLE, picked) { it.name } }
            }
            when {
                parent != null && scoped.isEmpty() -> CenteredMessage("No sub-tags yet. Tap + to create one.")
                tags.isEmpty() -> CenteredMessage(
                    "No tags yet. Tags group items, for example by genre or room. Tap + to create one.",
                )
                shown.isEmpty() -> CenteredMessage("No tags match “$queryText”.")
                else -> LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                    item(key = "header") {
                        TagTableHeader(sort, ascending, columns, arrows = queryText.isEmpty()) { key ->
                            if (key == sort) {
                                ascending = !ascending
                            } else {
                                sort = key
                                ascending = key == TagSort.Name
                            }
                        }
                    }
                    items(shown, key = { it.tag.id }) { entry ->
                        val subTags = subTagCounts[entry.tag.id] ?: 0
                        if (queryText.isEmpty()) {
                            val indent = ((tree.depth(entry.tag) - baseDepth) * 24).dp
                            TagRow(
                                entry, title = entry.tag.name, subTags = subTags, onClick = { onOpen(entry.tag) }, columns = columns, indent = indent,
                                expanded = if (subTags > 0) entry.tag.id in expanded else null,
                                onToggleExpanded = { onToggleExpanded(entry.tag.id) },
                            )
                            HorizontalDivider(modifier = Modifier.padding(start = 80.dp + indent))
                        } else {
                            TagRow(entry, title = tree.label(entry.tag), subTags = subTags, onClick = { onOpen(entry.tag) }, columns = columns, arrows = false)
                            HorizontalDivider(modifier = Modifier.padding(start = 80.dp))
                        }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = onAdd,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
        ) {
            Icon(AppIcons.Add, contentDescription = if (parent == null) "New tag" else "New sub-tag")
        }
    }

    if (naming) {
        TagNameDialog(
            title = if (parent == null) "New tag" else "New sub-tag of ${parent.name}",
            confirmLabel = "Create",
            initial = "",
            error = null,
            onConfirm = onCreate,
            onDismiss = onCancelCreate,
        )
    }
}

@Composable
private fun TagRow(
    entry: TagWithCount,
    title: String,
    subTags: Int,
    onClick: () -> Unit,
    columns: List<TagSort>,
    indent: Dp = 0.dp,
    /** Leave room for the expand arrows at the row's end (the tree, not search results). */
    arrows: Boolean = true,
    /** Non-null for a tag with sub-tags in the tree: whether they're showing (an arrow toggles them). */
    expanded: Boolean? = null,
    onToggleExpanded: () -> Unit = {},
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp + indent, end = if (arrows) 4.dp else 16.dp, top = 12.dp, bottom = 12.dp),
    ) {
        TagThumbnail(entry.tag, size = 48.dp)
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                // Counts with their own column aren't repeated here.
                listOfNotNull(
                    itemCountLabel(entry.itemCount).takeIf { TagSort.Items !in columns },
                    subTagCountLabel(subTags).takeIf { TagSort.SubTags !in columns },
                    entry.tag.notes?.lineSequence()?.firstOrNull(),
                )
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        for (column in columns) {
            Text(
                when (column) {
                    TagSort.Items -> entry.itemCount.toString()
                    TagSort.SubTags -> subTags.toString()
                    else -> formatAddedDay(entry.tag.createdAt)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.width(column.width),
            )
        }
        if (expanded != null) {
            IconButton(onClick = onToggleExpanded) {
                Icon(
                    if (expanded) AppIcons.ExpandMore else AppIcons.ChevronRight,
                    contentDescription = if (expanded) "Hide sub-tags" else "Show sub-tags",
                )
            }
        } else if (arrows) {
            Spacer(Modifier.width(48.dp))
        }
    }
}

/** The Tags list's columns and sort orders. */
enum class TagSort(val label: String, val width: Dp) {
    Name("Name", 0.dp),
    Items("Items", 56.dp),
    SubTags("Sub-tags", 64.dp),
    Created("Created", 80.dp),
}

/** The columns that can follow Name, in the order they're shown. */
val TAG_COLUMNS = listOf(TagSort.Items, TagSort.SubTags, TagSort.Created)

private const val TAGS_TABLE = "tags"

/** Orders tags by [sort] ([ascending]: names A→Z, counts and dates lowest first), ties by name; [subTags] counts a tag's direct sub-tags. */
fun tagOrder(sort: TagSort, ascending: Boolean, subTags: (Long) -> Int): Comparator<TagWithCount> {
    val byName = compareBy<TagWithCount>({ it.tag.name.lowercase() }, { it.tag.id })
    val key: Comparator<TagWithCount> = when (sort) {
        TagSort.Name -> byName
        TagSort.Items -> compareBy { it.itemCount }
        TagSort.SubTags -> compareBy { subTags(it.tag.id) }
        TagSort.Created -> compareBy { it.tag.createdAt }
    }
    // Ties stay A→Z whichever way the column is sorted.
    return (if (ascending) key else key.reversed()).then(byName)
}

/** The Tags list's headings: Name and the chosen columns; tapping one sorts by it, again flips the order. */
@Composable
private fun TagTableHeader(sort: TagSort, ascending: Boolean, columns: List<TagSort>, arrows: Boolean, onSort: (TagSort) -> Unit) {
    @Composable
    fun Cell(column: TagSort, modifier: Modifier, align: TextAlign) {
        val active = column == sort
        Text(
            text = if (active) "${column.label} ${if (ascending) "▴" else "▾"}" else column.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = align,
            modifier = modifier
                .clickable { onSort(column) }
                .padding(vertical = 8.dp),
        )
    }
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = if (arrows) 4.dp else 16.dp),
        ) {
            Spacer(Modifier.width(64.dp))
            Cell(TagSort.Name, Modifier.weight(1f), TextAlign.Start)
            for (column in columns) Cell(column, Modifier.width(column.width), TextAlign.End)
            if (arrows) Spacer(Modifier.width(48.dp))
        }
        HorizontalDivider()
    }
}

/** A tag icon in the tag's color. */
@Composable
private fun TagThumbnail(tag: Tag, size: Dp) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(8.dp))
            .background(tagColor(tag).container),
    ) {
        Icon(AppIcons.Tag, contentDescription = null, tint = tagColor(tag).content)
    }
}

/** One tag: its sub-tags, notes and the items carrying it. */
@Composable
fun TagDetailContent(
    tag: Tag,
    /** Items with this tag or any of its sub-tags. */
    items: List<Item>,
    /** Direct sub-tags, with their counts. */
    subTags: List<TagWithCount>,
    /** Sub-tags at any depth, deleted along with this tag. */
    allSubTagCount: Int,
    onOpenTag: (Tag) -> Unit,
    onAddSubTag: (name: String) -> Unit,
    onBack: () -> Unit,
    onRename: (name: String, onResult: (Boolean) -> Unit) -> Unit,
    onDelete: () -> Unit,
    onNotesChange: (String) -> Unit,
    /** Scans a QR code or barcode to link to this tag (replacing any linked one). */
    /** Sets the tag's color (an index into the tag palette). */
    onColorChange: (Int) -> Unit = {},
    onItemClick: (Item) -> Unit,
    modifier: Modifier = Modifier,
    onItemShown: (Item) -> Unit = {},
    /** Opens the table of all direct sub-tags (offered when there are more than [RECENT_SUB_TAGS]). */
    onShowAllSubTags: () -> Unit = {},
    /** The tag's parents, top level first; shown as breadcrumbs that open them. */
    ancestors: List<Tag> = emptyList(),
    /** Items as a list (table rows) instead of a grid of covers; its own setting, apart from the library tabs'. */
    listView: Boolean = false,
    onListViewChange: (Boolean) -> Unit = {},
    /** What bulk mode (a long press on an item) can do; null turns it off (previews). */
    bulk: BulkActions? = null,
    /** Bulk mode: takes this tag (and its sub-tags) off the picked items. */
    onRemoveFromTag: (itemIds: Set<Long>) -> Unit = {},
    /** Bulk mode: moves the picked items from this tag (and its sub-tags) to another tag. */
    onMoveToTag: (itemIds: Set<Long>, toTagIds: Set<Long>) -> Unit = { _, _ -> },
    /** When each item (by id) was put on this tag or a sub-tag: the Tagged column and default order. */
    taggedAt: Map<Long, Long> = emptyMap(),
) {
    val selection = rememberItemSelection()
    val query = rememberTextFieldState()
    var sortKey by rememberSaveable { mutableStateOf(SortKey.Tagged) }
    var ascending by rememberSaveable { mutableStateOf(false) }
    val queryText = query.text.toString()
    val shown = filterAndSort(items, queryText, sortKey, ascending, taggedAt)
    // The Year column only when something on this tag has a year (movies and books usually do).
    val columns = itemColumns(ItemTable.Tag).filter { it != SortKey.Year || items.any { item -> item.year != null } }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var renameError by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var addingSubTag by rememberSaveable { mutableStateOf(false) }
    var choosingColor by rememberSaveable { mutableStateOf(false) }
    val notes = rememberTextFieldState(initialText = tag.notes.orEmpty())
    SaveWhenEdited(notes, onNotesChange)

    Column(modifier = modifier.fillMaxSize()) {
        if (selection.active && bulk != null) {
            BulkTopBar(
                selection, all = items, shown = shown, actions = bulk,
                onUntag = onRemoveFromTag,
                onMoveToTag = onMoveToTag,
            )
        } else Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
            IconButton(onClick = onBack) { Icon(AppIcons.ArrowBack, contentDescription = "Back") }
            Text(
                tag.name,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { choosingColor = true }) {
                Icon(AppIcons.Palette, contentDescription = "Tag color", tint = tagColor(tag).content)
            }
            IconButton(onClick = {
                renameError = null
                renaming = true
            }) { Icon(AppIcons.Edit, contentDescription = "Rename tag") }
            // Only ask when something is tagged; an unused tag just goes.
            IconButton(onClick = { if (items.isEmpty()) onDelete() else confirmDelete = true }) {
                Icon(AppIcons.Delete, contentDescription = "Delete tag")
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(104.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(if (listView) 0.dp else 12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    if (ancestors.isNotEmpty()) TagBreadcrumbs(ancestors, onOpenTag)
                    SectionLabel("Sub-tags")
                    SubTagChips(subTags, onOpenTag, onAdd = { addingSubTag = true }, onShowAll = onShowAllSubTags)
                    SectionLabel("Notes")
                    OutlinedTextField(
                        state = notes,
                        placeholder = { Text("Where it's kept, what's in it…") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    )
                    SectionLabel(itemCountLabel(items.size).replaceFirstChar { it.uppercase() })
                    if (items.isEmpty()) {
                        Text(
                            "Nothing tagged yet. Add this tag from an item, or while scanning.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    } else {
                        ItemSearchBar(
                            query = query,
                            listView = listView,
                            onListViewChange = onListViewChange,
                            table = ItemTable.Tag,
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
                                    columns = columns,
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
                        selection.takeIf { bulk != null }?.pressModifier(item, onItemClick) ?: Modifier.clickable { onItemClick(item) },
                        inset = 0.dp,
                        selected = if (selection.active) item.id in selection.ids else null,
                        columns = columns,
                        taggedAt = taggedAt[item.id],
                    )
                }
            } else {
                items(shown, key = { it.id }) { item ->
                    FetchArtworkWhenShown(item, onItemShown)
                    SelectableCover(if (selection.active) item.id in selection.ids else null) { picked ->
                        Cover(
                            item = item,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(COVER_ASPECT)
                                .then(picked)
                                .then(
                                    selection.takeIf { bulk != null }?.pressModifier(item, onItemClick)
                                        ?: Modifier.clickable { onItemClick(item) },
                                ),
                        )
                    }
                }
            }
        }
    }

    if (choosingColor) {
        TagColorDialog(
            selected = tag.color,
            onSelect = {
                choosingColor = false
                onColorChange(it)
            },
            onDismiss = { choosingColor = false },
        )
    }
    if (addingSubTag) {
        TagNameDialog(
            title = "New sub-tag of ${tag.name}",
            confirmLabel = "Create",
            initial = "",
            error = null,
            onConfirm = {
                addingSubTag = false
                onAddSubTag(it)
            },
            onDismiss = { addingSubTag = false },
        )
    }
    if (renaming) {
        TagNameDialog(
            title = "Rename tag",
            confirmLabel = "Rename",
            initial = tag.name,
            error = renameError,
            onConfirm = { name ->
                onRename(name) { ok ->
                    if (ok) renaming = false else renameError = "A tag with that name is already here."
                }
            },
            onDismiss = { renaming = false },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete “${tag.name}”?") },
            text = {
                val what = if (allSubTagCount == 0) "The tag" else "The tag and its ${subTagCountLabel(allSubTagCount)}"
                Text(
                    "${itemCountLabel(items.size).replaceFirstChar { it.uppercase() }} " +
                        "${if (items.size == 1) "is" else "are"} tagged. $what will be deleted; " +
                        "the items stay in your library." +
                        // The auto-generated movie/book tag says what its items are.
                        tag.reserved?.takeIf { it != UNCATEGORIZED }?.let { " They'll no longer count as ${it}s until tagged again." }.orEmpty(),
                )
            },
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

@Composable
private fun TagNameDialog(
    title: String,
    confirmLabel: String,
    initial: String,
    error: String?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    /** A line above the name field. */
    message: String? = null,
) {
    val name = rememberTextFieldState(initialText = initial)
    val valid = name.text.isNotBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                OutlinedTextField(
                    state = name,
                    label = { Text("Name") },
                    placeholder = { Text("box 1") },
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onConfirm(name.text.toString()) }) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** The tag palette as a grid of swatches; [selected] is checked. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagColorDialog(selected: Int?, onSelect: (Int) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tag color") },
        text = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                maxItemsInEachRow = 4,
            ) {
                repeat(TAG_COLOR_COUNT) { index ->
                    val color = tagColor(index)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(color.container)
                            .clickable(onClickLabel = "Color ${index + 1}") { onSelect(index) },
                    ) {
                        if (index == selected) Icon(AppIcons.Check, contentDescription = "Selected", tint = color.content)
                        else Icon(AppIcons.Tag, contentDescription = null, tint = color.content, modifier = Modifier.size(20.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** A tag's direct sub-tags (tap to open) and an "Add sub-tag" chip. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubTagChips(subTags: List<TagWithCount>, onOpen: (Tag) -> Unit, onAdd: () -> Unit, onShowAll: () -> Unit) {
    // Only the few with the most items; the rest are on the "All sub-tags" page.
    val shown = subTags.sortedWith(compareByDescending<TagWithCount> { it.itemCount }.thenBy { it.tag.name })
        .take(RECENT_SUB_TAGS)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
        shown.forEach { entry ->
            val color = tagColor(entry.tag)
            AssistChip(
                onClick = { onOpen(entry.tag) },
                label = { Text("${entry.tag.name} · ${entry.itemCount}") },
                leadingIcon = { Icon(AppIcons.Tag, contentDescription = null, modifier = Modifier.size(18.dp)) },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = color.container,
                    labelColor = color.content,
                    leadingIconContentColor = color.content,
                ),
                border = null,
            )
        }
        if (subTags.size > shown.size) {
            AssistChip(
                onClick = onShowAll,
                label = { Text("All ${subTags.size} sub-tags ›") },
                colors = AssistChipDefaults.assistChipColors(labelColor = MaterialTheme.colorScheme.primary),
            )
        }
        AssistChip(
            onClick = onAdd,
            label = { Text("Add sub-tag") },
            leadingIcon = { Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
        )
    }
}

/** A sub-tag's parents as chips in their own colors, top level first; each opens its page. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagBreadcrumbs(ancestors: List<Tag>, onOpen: (Tag) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(top = 12.dp),
    ) {
        ancestors.forEachIndexed { index, parent ->
            if (index > 0) {
                Text(
                    "›",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
            }
            val color = tagColor(parent)
            AssistChip(
                onClick = { onOpen(parent) },
                label = { Text(parent.name) },
                leadingIcon = { Icon(AppIcons.Tag, contentDescription = null, modifier = Modifier.size(18.dp)) },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = color.container,
                    labelColor = color.content,
                    leadingIconContentColor = color.content,
                ),
                border = null,
            )
        }
    }
}

fun subTagCountLabel(count: Int): String? = when (count) {
    0 -> null
    1 -> "1 sub-tag"
    else -> "$count sub-tags"
}

@Composable
private fun CenteredMessage(text: String) {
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

@Preview(showBackground = true, widthDp = 412, heightDp = 800)
@Composable
private fun TagsListPreview() {
    val tags = listOf(
        TagWithCount(Tag(id = 1, name = "Bin 1", notes = "Garage, top shelf", createdAt = 0, color = 7), 24),
        TagWithCount(Tag(id = 2, name = "Bin 2", createdAt = 0, color = 4), 1),
        TagWithCount(Tag(id = 3, name = "Lent to Sam", createdAt = 0, color = 9), 3),
    )
    HomeLibraryTheme { TagsListContent(
        tags,
        onOpen = {},
        onAdd = {},
        naming = false,
        onCreate = {},
        onCancelCreate = {},
        onOpenMenu = {},
    ) }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 800)
@Composable
private fun TagDetailPreview() {
    val items = (1..5).map {
        Item(id = it.toLong(), barcode = "$it", barcodeFormat = "UPC-A", barcodeType = "Product", addedAt = 0, title = "Movie $it")
    }
    HomeLibraryTheme {
        TagDetailContent(
            tag = Tag(id = 1, name = "box 3", notes = "Garage, top shelf", createdAt = 0, code = "BOX-3", color = 7),
            items = items,
            subTags = listOf(
                TagWithCount(Tag(id = 2, name = "Fiction", parentId = 1, createdAt = 0, color = 2), 3),
                TagWithCount(Tag(id = 3, name = "Kids", parentId = 1, createdAt = 0, color = 10), 2),
            ),
            allSubTagCount = 2,
            ancestors = listOf(
                Tag(id = 8, name = "home", createdAt = 0, color = 3),
                Tag(id = 9, name = "garage", parentId = 8, createdAt = 0, color = 4),
            ),
            onOpenTag = {},
            onAddSubTag = {},
            onBack = {}, onRename = { _, _ -> }, onDelete = {},
            onNotesChange = {}, onItemClick = {},
        )
    }
}
