package com.kdeloach.homelibrary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kdeloach.homelibrary.data.BinWithCount
import com.kdeloach.homelibrary.data.Item
import com.kdeloach.homelibrary.data.TagWithCount
import com.kdeloach.homelibrary.ui.theme.HomeLibraryTheme

/**
 * Which items are picked in bulk mode. A long press on an item starts it (with that item
 * picked); then taps pick and unpick; it ends when nothing is picked.
 */
@Stable
class ItemSelection internal constructor(initial: Set<Long>) {
    var ids by mutableStateOf(initial)
        private set

    /** Bulk mode is on while anything is picked. */
    val active: Boolean get() = ids.isNotEmpty()

    fun toggle(id: Long) {
        ids = if (id in ids) ids - id else ids + id
    }

    fun select(ids: Collection<Long>) {
        this.ids = this.ids + ids
    }

    fun clear() {
        ids = emptySet()
    }

    /** Drops picked ids that are no longer listed (deleted, or untagged from this page). */
    fun keepOnly(shown: Collection<Long>) {
        if (ids.any { it !in shown }) ids = ids.filter { it in shown }.toSet()
    }

    /**
     * The press handler for an item's tile or row: outside bulk mode a tap opens it and a
     * long press starts bulk mode; in bulk mode both pick or unpick it.
     */
    fun pressModifier(item: Item, onOpen: (Item) -> Unit): Modifier = Modifier.combinedClickable(
        onClick = { if (active) toggle(item.id) else onOpen(item) },
        onLongClick = { toggle(item.id) },
    )
}

private val ItemSelectionSaver = Saver<ItemSelection, LongArray>(
    save = { it.ids.toLongArray() },
    restore = { ItemSelection(it.toSet()) },
)

@Composable
fun rememberItemSelection(): ItemSelection = rememberSaveable(saver = ItemSelectionSaver) { ItemSelection(emptySet()) }

/**
 * The top bar while items are picked: ✕, "N selected", Add tags, Delete and a ⋮ menu with
 * Select all and, on a tag page, Move to tag and Untag.
 */
@Composable
fun BulkBar(
    count: Int,
    onClose: () -> Unit,
    onAddTags: () -> Unit,
    onDelete: () -> Unit,
    onSelectAll: () -> Unit,
    modifier: Modifier = Modifier,
    /** Shown on a tag page: takes that tag off the picked items. */
    onUntag: (() -> Unit)? = null,
    /** Shown on a tag page: moves the picked items from that tag to others. */
    onMoveToTag: (() -> Unit)? = null,
    /** Puts the picked items in a bin. */
    onMoveToBin: (() -> Unit)? = null,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 4.dp),
    ) {
        IconButton(onClick = onClose) { Icon(AppIcons.Close, contentDescription = "Done selecting") }
        Text(
            "$count selected",
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp),
        )
        IconButton(onClick = onAddTags) { Icon(AppIcons.Tag, contentDescription = "Add tags") }
        IconButton(onClick = onDelete) { Icon(AppIcons.Delete, contentDescription = "Delete") }
        Box {
            IconButton(onClick = { menu = true }) { Icon(AppIcons.MoreVert, contentDescription = "More") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Select all") },
                    leadingIcon = { Icon(AppIcons.SelectAll, contentDescription = null) },
                    onClick = {
                        menu = false
                        onSelectAll()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Add tags…") },
                    leadingIcon = { Icon(AppIcons.Tag, contentDescription = null) },
                    onClick = {
                        menu = false
                        onAddTags()
                    },
                )
                if (onMoveToTag != null) {
                    DropdownMenuItem(
                        text = { Text("Move to tag…") },
                        leadingIcon = { Icon(AppIcons.MoveTag, contentDescription = null) },
                        onClick = {
                            menu = false
                            onMoveToTag()
                        },
                    )
                }
                if (onMoveToBin != null) {
                    DropdownMenuItem(
                        text = { Text("Move to bin…") },
                        leadingIcon = { Icon(AppIcons.Bin, contentDescription = null) },
                        onClick = {
                            menu = false
                            onMoveToBin()
                        },
                    )
                }
                if (onUntag != null) {
                    DropdownMenuItem(
                        text = { Text("Untag") },
                        leadingIcon = { Icon(AppIcons.LabelOff, contentDescription = null) },
                        onClick = {
                            menu = false
                            onUntag()
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(AppIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                    onClick = {
                        menu = false
                        onDelete()
                    },
                )
            }
        }
    }
}

/** What bulk mode can do; the same on every list of items. */
class BulkActions(
    /** Every tag, for the Add tags picker. */
    val tags: List<TagWithCount>,
    /** Adds tag [tagId] to (or removes it from) every item in [itemIds]. */
    val setTag: (itemIds: Set<Long>, tagId: Long, on: Boolean) -> Unit,
    /** Creates a tag; [onReady] gets its id. */
    val createTag: (name: String, parentId: Long?, onReady: (Long) -> Unit) -> Unit,
    val delete: (List<Item>) -> Unit,
    /** Every bin, for Move to bin. */
    val bins: List<BinWithCount> = emptyList(),
    /** Puts every item in [itemIds] in bin [binId] (null: no bin). */
    val moveToBin: (itemIds: Set<Long>, binId: Long?) -> Unit = { _, _ -> },
    /** Scans a code for a new (or existing) bin and passes its id to [onBin]. */
    val scanBin: (onBin: (Long) -> Unit) -> Unit = {},
)

/**
 * The bulk-mode top bar with what it opens (the tag picker, the delete question), and Back
 * to leave bulk mode. [all] is every item on the page (picks of items that disappear are
 * dropped); [shown] is what Select all picks (the search may hide some).
 */
@Composable
fun BulkTopBar(
    selection: ItemSelection,
    all: List<Item>,
    shown: List<Item>,
    actions: BulkActions,
    modifier: Modifier = Modifier,
    /** On a tag page: takes that tag (and its sub-tags) off the picked items. Null hides Untag. */
    onUntag: ((Set<Long>) -> Unit)? = null,
    /**
     * On a tag page: takes that tag off the picked items and puts the chosen tags on instead.
     * Null hides Move to tag.
     */
    onMoveToTag: ((itemIds: Set<Long>, toTagIds: Set<Long>) -> Unit)? = null,
) {
    var pickingTags by rememberSaveable { mutableStateOf(false) }
    var moving by rememberSaveable { mutableStateOf(false) }
    var movingToBin by rememberSaveable { mutableStateOf(false) }
    // Tags picked to move or copy to; nothing changes until Move or Copy is pressed.
    var targets by remember { mutableStateOf(emptySet<Long>()) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    // Tags ticked in this picker session: ticked ones were added to every picked item.
    var ticked by remember { mutableStateOf(emptySet<Long>()) }
    LaunchedEffect(all) { selection.keepOnly(all.map { it.id }.toSet()) }
    BackHandler(onBack = selection::clear)

    BulkBar(
        count = selection.ids.size,
        onClose = selection::clear,
        onAddTags = {
            ticked = emptySet()
            pickingTags = true
        },
        onDelete = { confirmDelete = true },
        onSelectAll = { selection.select(shown.map { it.id }) },
        modifier = modifier,
        onUntag = onUntag?.let { untag ->
            {
                untag(selection.ids)
                selection.clear()
            }
        },
        onMoveToTag = onMoveToTag?.let {
            {
                targets = emptySet()
                moving = true
            }
        },
        onMoveToBin = { movingToBin = true },
    )
    if (movingToBin) {
        // Highlight the bin only when every picked item is already in it.
        val binIds = all.filter { it.id in selection.ids }.map { it.binId }.distinct()
        fun moveTo(binId: Long?) {
            movingToBin = false
            actions.moveToBin(selection.ids, binId)
            selection.clear()
        }
        BinPickerSheet(
            bins = actions.bins,
            current = binIds.singleOrNull(),
            highlightCurrent = binIds.size == 1,
            onPick = ::moveTo,
            onScanNew = {
                val ids = selection.ids
                movingToBin = false
                actions.scanBin { binId ->
                    actions.moveToBin(ids, binId)
                    selection.clear()
                }
            },
            onDismiss = { movingToBin = false },
        )
    }
    if (moving && onMoveToTag != null) {
        TagPickerSheet(
            tags = actions.tags,
            selected = targets,
            onToggle = { tagId, on -> targets = if (on) targets + tagId else targets - tagId },
            onCreate = { name, parentId -> actions.createTag(name, parentId) { targets = targets + it } },
            onDismiss = { moving = false },
            title = "Move to",
            doneLabel = "Move",
            onDone = {
                moving = false
                if (targets.isNotEmpty()) {
                    onMoveToTag(selection.ids, targets)
                    selection.clear()
                }
            },
            // Copy: add the tags and keep this one.
            secondaryLabel = "Copy",
            onSecondary = {
                moving = false
                if (targets.isNotEmpty()) {
                    val ids = selection.ids
                    targets.forEach { actions.setTag(ids, it, true) }
                    selection.clear()
                }
            },
        )
    }
    if (pickingTags) {
        TagPickerSheet(
            tags = actions.tags,
            selected = ticked,
            onToggle = { tagId, on ->
                ticked = if (on) ticked + tagId else ticked - tagId
                actions.setTag(selection.ids, tagId, on)
            },
            onCreate = { name, parentId ->
                val ids = selection.ids
                actions.createTag(name, parentId) { id ->
                    ticked = ticked + id
                    actions.setTag(ids, id, true)
                }
            },
            onDismiss = { pickingTags = false },
        )
    }
    if (confirmDelete) {
        BulkDeleteDialog(
            count = selection.ids.size,
            onConfirm = {
                confirmDelete = false
                actions.delete(all.filter { it.id in selection.ids })
                selection.clear()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

/** Asks before deleting [count] picked items. */
@Composable
fun BulkDeleteDialog(count: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (count == 1) "Remove 1 item?" else "Remove $count items?") },
        text = { Text("Their notes and artwork will be removed from your library.") },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Remove", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** In bulk mode, a cover gets a check circle in its corner and an outline when picked. */
@Composable
fun SelectableCover(selected: Boolean?, content: @Composable (Modifier) -> Unit) {
    if (selected == null) {
        content(Modifier)
        return
    }
    Box {
        content(
            if (selected) {
                Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
            } else {
                Modifier
            },
        )
        SelectionCircle(selected, Modifier.padding(6.dp))
    }
}

/** The check circle on a picked (or pickable) cover. */
@Composable
private fun SelectionCircle(selected: Boolean, modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (selected) primary else Color.Black.copy(alpha = 0.3f))
            .border(2.dp, if (selected) primary else Color.White, CircleShape),
    ) {
        if (selected) {
            Icon(AppIcons.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
        }
    }
}

@Preview(showBackground = true, widthDp = 412)
@Composable
private fun BulkBarPreview() {
    HomeLibraryTheme {
        BulkBar(count = 3, onClose = {}, onAddTags = {}, onDelete = {}, onSelectAll = {}, onUntag = {}, onMoveToTag = {}, onMoveToBin = {})
    }
}
