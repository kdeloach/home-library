package com.kdeloach.homelibrary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kdeloach.homelibrary.data.Category
import com.kdeloach.homelibrary.data.Item
import com.kdeloach.homelibrary.data.Tag
import com.kdeloach.homelibrary.data.TagTree
import com.kdeloach.homelibrary.data.TagWithCount
import com.kdeloach.homelibrary.data.UNCATEGORIZED
import com.kdeloach.homelibrary.data.treeOrder
import com.kdeloach.homelibrary.ui.theme.HomeLibraryTheme

/**
 * The Edit item screen: the item's title, and its tags as rows (✕ removes one,
 * "Add tag" opens the picker). Nothing is saved until Save; ✕ in the top bar discards.
 */
@Composable
fun ItemEditContent(
    item: Item,
    /** Every tag, for the picker and to show the chosen ones. */
    tags: List<TagWithCount>,
    /** The item's tags when the screen opened. */
    initialTagIds: Set<Long>,
    onClose: () -> Unit,
    onSave: (title: String, tagIds: Set<Long>) -> Unit,
    /** Creates a tag from the picker and passes its id on. */
    onCreateTag: (name: String, parentId: Long?, onReady: (Long) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = rememberTextFieldState(initialText = item.title ?: item.barcode)
    var selected by rememberSaveable { mutableStateOf(initialTagIds.toLongArray()) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val all = remember(tags) { tags.map { it.tag } }
    val tree = remember(all) { TagTree(all) }
    val chosen = remember(all, selected) { treeOrder(all.filter { it.id in selected }) { it } }
    val canSave = title.text.isNotBlank()

    Column(modifier = modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
            IconButton(onClick = onClose) { Icon(AppIcons.Close, contentDescription = "Discard changes") }
            Text("Edit item", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(enabled = canSave, onClick = { onSave(title.text.toString(), selected.toSet()) }) { Text("Save") }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            OutlinedTextField(
                state = title,
                label = { Text("Title") },
                lineLimits = TextFieldLineLimits.SingleLine,
                isError = !canSave,
                modifier = Modifier.fillMaxWidth(),
            )
            SectionLabel("Tags")
            chosen.forEach { tag ->
                EditTagRow(
                    tag = tag,
                    detail = tagDetail(tag, tree),
                    onRemove = { selected = selected.filter { it != tag.id }.toLongArray() },
                )
                HorizontalDivider()
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { picking = true }
                    .padding(vertical = 14.dp),
            ) {
                Icon(AppIcons.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(16.dp))
                Text("Add tag", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
    }

    if (picking) {
        TagPickerSheet(
            tags = tags,
            selected = selected.toSet(),
            onToggle = { tagId, on ->
                selected = if (on) (selected.toSet() + tagId).toLongArray() else selected.filter { it != tagId }.toLongArray()
            },
            onCreate = { name, parentId -> onCreateTag(name, parentId) { id -> selected = (selected.toSet() + id).toLongArray() } },
            onDismiss = { picking = false },
        )
    }
}

/** What a row says under a tag's name: what auto-generated tags mean, a sub-tag's parent, or the tag's notes. */
private fun tagDetail(tag: Tag, tree: TagTree): String? = when {
    tag.reserved == UNCATEGORIZED -> "Auto-generated · Claude couldn't tell what it is"
    tag.reserved != null -> "Auto-generated · files it under ${Category.of(tag.reserved).label}"
    tree.ancestors(tag).isNotEmpty() -> "Under ${tree.ancestors(tag).joinToString(" › ") { it.name }}"
    else -> tag.notes?.lineSequence()?.firstOrNull()?.takeIf { it.isNotBlank() }
}

@Composable
private fun EditTagRow(tag: Tag, detail: String?, onRemove: () -> Unit) {
    val color = tagColor(tag)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(color.container),
        ) { Icon(AppIcons.Tag, contentDescription = null, tint = color.content, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
            Text(tag.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            detail?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onRemove) { Icon(AppIcons.Close, contentDescription = "Remove ${tag.name}") }
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 800)
@Composable
private fun ItemEditPreview() {
    val tags = listOf(
        Tag(id = 1, name = "movie", reserved = "movie", createdAt = 0, color = 1),
        Tag(id = 2, name = "sci-fi", parentId = 1, createdAt = 0, color = 3),
        Tag(id = 3, name = "box 3", notes = "Garage, top shelf", createdAt = 0, color = 7),
        Tag(id = 4, name = "lent to sam", createdAt = 0, color = 9),
    ).map { TagWithCount(it, 1) }
    HomeLibraryTheme {
        ItemEditContent(
            item = Item(barcode = "883929140855", barcodeFormat = "UPC-A", barcodeType = "Product", addedAt = 0, title = "The Matrix"),
            tags = tags,
            initialTagIds = setOf(1, 2, 3, 4),
            onClose = {},
            onSave = { _, _ -> },
            onCreateTag = { _, _, _ -> },
        )
    }
}
