@file:OptIn(ExperimentalMaterial3Api::class)

package com.kdeloach.homelibrary.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.size
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kdeloach.homelibrary.data.Tag
import com.kdeloach.homelibrary.data.TagWithCount
import com.kdeloach.homelibrary.data.TagTree
import com.kdeloach.homelibrary.data.treeOrder
import com.kdeloach.homelibrary.ui.theme.HomeLibraryTheme

/**
 * Bottom sheet for choosing tags: search, tick existing tags, or create one
 * from what's typed, at the top level or under a parent ("Create under…").
 * Changes apply immediately; Done closes the sheet. Sub-tags are collapsed under their
 * parent (except parents of [selected] tags) until its arrow is tapped.
 *
 * For a choice applied all at once (bulk Move to tag), give [onDone] ([doneLabel]) and
 * optionally a second button ([secondaryLabel]); dismissing the sheet then cancels.
 */
@Composable
fun TagPickerSheet(
    tags: List<TagWithCount>,
    selected: Set<Long>,
    onToggle: (tagId: Long, on: Boolean) -> Unit,
    onCreate: (name: String, parentId: Long?) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Tags",
    doneLabel: String = "Done",
    onDone: () -> Unit = onDismiss,
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {},
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        TagPickerContent(tags, selected, onToggle, onCreate, onDone, title = title, doneLabel = doneLabel,
            secondaryLabel = secondaryLabel, onSecondary = onSecondary)
    }
}

@Composable
private fun TagPickerContent(
    tags: List<TagWithCount>,
    selected: Set<Long>,
    onToggle: (tagId: Long, on: Boolean) -> Unit,
    onCreate: (name: String, parentId: Long?) -> Unit,
    onDone: () -> Unit,
    /** A new tag's name while its parent is being picked; for previews. */
    initialPlacing: String? = null,
    title: String = "Tags",
    doneLabel: String = "Done",
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {},
) {
    val query = rememberTextFieldState()
    // Tags are saved lowercase, so offer what will be created.
    val text = normalTagName(query.text.toString())
    val tree = remember(tags) { TagTree(tags.map { it.tag }) }
    var placing by rememberSaveable { mutableStateOf(initialPlacing) }
    // Tags whose sub-tags are showing: none at first, except the parents of ticked tags.
    var expanded by rememberSaveable {
        mutableStateOf(selected.flatMap { id -> tags.firstOrNull { it.tag.id == id }?.let { tree.ancestors(it.tag) }.orEmpty() }.map { it.id }.toLongArray())
    }
    val parentIds = remember(tags) { tags.mapNotNull { it.tag.parentId }.toSet() }
    val toggleExpanded: (Long) -> Unit = { id ->
        expanded = if (id in expanded) expanded.filter { it != id }.toLongArray() else expanded + id
    }
    // A tag shows when all its parents are expanded.
    val visible: (TagWithCount) -> Boolean = { entry -> tree.ancestors(entry.tag).all { it.id in expanded } }
    // No search: the tree, collapsed below unexpanded tags. Searching: matching tags at any depth.
    val shown = if (text.isEmpty()) {
        treeOrder(tags) { it.tag }.filter(visible)
    } else {
        tags.filter { it.tag.name.contains(text, ignoreCase = true) }
    }
    val exactExists = tags.any { tree.isTopLevel(it.tag) && it.tag.name.equals(text, ignoreCase = true) }

    Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        val name = placing
        if (name != null) {
            // Second step of "Create under…": pick where the new tag goes.
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { placing = null }) { Icon(AppIcons.ArrowBack, contentDescription = "Back") }
                Text("Put “$name” under", style = MaterialTheme.typography.titleMedium)
            }
            val place: (Long?) -> Unit = { parentId ->
                onCreate(name, parentId)
                placing = null
                query.clearText()
            }
            LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                item(key = "top") {
                    Text(
                        "Top level",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().clickable { place(null) }.padding(vertical = 14.dp),
                    )
                }
                items(treeOrder(tags) { it.tag }.filter(visible), key = { it.tag.id }) { entry ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { place(entry.tag.id) }
                            .padding(start = (tree.depth(entry.tag) * 24).dp),
                    ) {
                        ExpandArrow(entry.tag.id in parentIds, entry.tag.id in expanded) { toggleExpanded(entry.tag.id) }
                        Text(
                            entry.tag.name,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(vertical = 14.dp),
                        )
                    }
                }
            }
        } else {
            OutlinedTextField(
                state = query,
                placeholder = { Text("Search or create a tag") },
                leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier.fillMaxWidth(),
            )
            if (text.isNotEmpty()) {
                if (!exactExists) {
                    CreateRow("Create tag “$text”") {
                        onCreate(text, null)
                        query.clearText()
                    }
                }
                if (tags.isNotEmpty()) CreateRow("Create “$text” under\u2026", "Pick a parent tag") { placing = text }
                HorizontalDivider()
            }
            if (tags.isEmpty() && text.isEmpty()) {
                Text(
                    "No tags yet. Type a name to create one, for example “Box 1”.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
            LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                items(shown, key = { it.tag.id }) { entry ->
                    val isOn = entry.tag.id in selected
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggle(entry.tag.id, !isOn) },
                    ) {
                        if (text.isEmpty()) {
                            Spacer(Modifier.width((tree.depth(entry.tag) * 24).dp))
                            ExpandArrow(entry.tag.id in parentIds, entry.tag.id in expanded) { toggleExpanded(entry.tag.id) }
                        }
                        Checkbox(checked = isOn, onCheckedChange = { onToggle(entry.tag.id, it) })
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.tag.name, style = MaterialTheme.typography.bodyLarge)
                            if (text.isNotEmpty() && !tree.isTopLevel(entry.tag)) {
                                Text(
                                    tree.label(entry.tag),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Text(
                            itemCountLabel(entry.itemCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            if (secondaryLabel != null) OutlinedButton(onClick = onSecondary) { Text(secondaryLabel) }
            Button(onClick = onDone) { Text(doneLabel) }
        }
    }
}

/** The arrow that shows or hides a tag's sub-tags; blank space for tags without any, to keep rows aligned. */
@Composable
private fun ExpandArrow(hasChildren: Boolean, expanded: Boolean, onClick: () -> Unit) {
    if (hasChildren) {
        IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
            Icon(
                if (expanded) AppIcons.ExpandMore else AppIcons.ChevronRight,
                contentDescription = if (expanded) "Hide sub-tags" else "Show sub-tags",
            )
        }
    } else {
        Spacer(Modifier.width(40.dp))
    }
}

@Composable
private fun CreateRow(label: String, detail: String? = null, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
    ) {
        Icon(AppIcons.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(label, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private val previewTags = listOf(
    TagWithCount(Tag(id = 1, name = "movie", reserved = "movie", createdAt = 0), 40),
    TagWithCount(Tag(id = 2, name = "book", reserved = "book", createdAt = 0), 12),
    TagWithCount(Tag(id = 3, name = "Fiction", parentId = 1, createdAt = 0), 22),
    TagWithCount(Tag(id = 4, name = "Bin 3", createdAt = 0), 14),
)

@Preview(showBackground = true, widthDp = 412)
@Composable
private fun TagPickerPreview() {
    HomeLibraryTheme { TagPickerContent(previewTags, setOf(1L), { _, _ -> }, { _, _ -> }, {}) }
}

@Preview(showBackground = true, widthDp = 412)
@Composable
private fun TagPickerPlacingPreview() {
    HomeLibraryTheme { TagPickerContent(previewTags, setOf(1L), { _, _ -> }, { _, _ -> }, {}, initialPlacing = "Sci-fi") }
}

fun itemCountLabel(count: Int) = if (count == 1) "1 item" else "$count items"
