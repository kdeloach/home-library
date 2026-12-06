@file:OptIn(ExperimentalMaterial3Api::class)

package com.kdeloach.homelibrary.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kdeloach.homelibrary.data.Tag
import com.kdeloach.homelibrary.data.TagWithCount
import com.kdeloach.homelibrary.ui.theme.HomeLibraryTheme

/**
 * Opened by tapping a tag on an item: swap it for one of its sub-tags, create a
 * new sub-tag (which replaces it), open the tag's page, or remove it from the item.
 * [onCreateSubTag] and [onOpenTag] are null where they don't apply (a tag that
 * will only be created on save; an unsaved item).
 */
@Composable
fun TagEditSheet(
    tag: Tag,
    /** [tag]'s direct sub-tags. */
    subTags: List<TagWithCount>,
    onUseSubTag: (Tag) -> Unit,
    onCreateSubTag: ((name: String) -> Unit)?,
    onOpenTag: (() -> Unit)?,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        TagEditContent(tag, subTags, onUseSubTag, onCreateSubTag, onOpenTag, onRemove)
    }
}

@Composable
private fun TagEditContent(
    tag: Tag,
    subTags: List<TagWithCount>,
    onUseSubTag: (Tag) -> Unit,
    onCreateSubTag: ((name: String) -> Unit)?,
    onOpenTag: (() -> Unit)?,
    onRemove: () -> Unit,
) {
    var creating by rememberSaveable { mutableStateOf(false) }
    Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
        Text(tag.name, style = MaterialTheme.typography.headlineSmall)
        Text("Tag on this item", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (subTags.isNotEmpty() || onCreateSubTag != null) {
            Text(
                "Use a sub-tag instead",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
            )
        }
        if (subTags.isNotEmpty()) {
            LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                item(key = "self") { ChoiceRow(tag.name, "just ${tag.name}", selected = true) {} }
                items(subTags.sortedBy { it.tag.name.lowercase() }, key = { it.tag.id }) { entry ->
                    ChoiceRow(entry.tag.name, itemCountLabel(entry.itemCount), selected = false) { onUseSubTag(entry.tag) }
                }
            }
        }
        if (onCreateSubTag == null) {
            Spacer(Modifier.height(8.dp))
        } else if (creating) {
            val name = rememberTextFieldState()
            val create = {
                val text = name.text.toString().trim()
                if (text.isNotEmpty()) onCreateSubTag(text)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    state = name,
                    label = { Text("New sub-tag of ${tag.name}") },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    onKeyboardAction = { create() },
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = create) { Text("Add") }
            }
        } else {
            ActionRow(AppIcons.Add, "New sub-tag…", MaterialTheme.colorScheme.primary) { creating = true }
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        if (onOpenTag != null) ActionRow(AppIcons.Tag, "Open tag page", MaterialTheme.colorScheme.primary, onOpenTag)
        ActionRow(AppIcons.Delete, "Remove from this item", MaterialTheme.colorScheme.error, onRemove)
    }
}

@Composable
private fun ChoiceRow(name: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ActionRow(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = color)
        Spacer(Modifier.width(16.dp))
        Text(label, color = color, style = MaterialTheme.typography.titleSmall)
    }
}

@Preview(showBackground = true, widthDp = 412)
@Composable
private fun TagEditPreview() {
    val movie = Tag(id = 1, name = "movie", reserved = "movie", createdAt = 0)
    HomeLibraryTheme {
        TagEditContent(
            tag = movie,
            subTags = listOf(
                TagWithCount(Tag(id = 3, name = "Fiction", parentId = 1, createdAt = 0), 22),
                TagWithCount(Tag(id = 4, name = "Kids", parentId = 1, createdAt = 0), 6),
            ),
            onUseSubTag = {}, onCreateSubTag = {}, onOpenTag = {}, onRemove = {},
        )
    }
}
