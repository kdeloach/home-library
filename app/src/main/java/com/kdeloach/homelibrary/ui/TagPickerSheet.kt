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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kdeloach.homelibrary.data.TagWithCount
import com.kdeloach.homelibrary.data.depth
import com.kdeloach.homelibrary.data.displayName
import com.kdeloach.homelibrary.data.leafName
import com.kdeloach.homelibrary.data.normalizeTagPath
import com.kdeloach.homelibrary.data.treeOrder

/**
 * Bottom sheet for choosing tags: search, tick existing tags, or create one
 * from what's typed. Changes apply immediately; Done closes the sheet.
 */
@Composable
fun TagPickerSheet(
    tags: List<TagWithCount>,
    selected: Set<Long>,
    onToggle: (tagId: Long, on: Boolean) -> Unit,
    onCreate: (name: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val query = rememberTextFieldState()
    val text = query.text.toString().trim()
    val path = normalizeTagPath(text)
    // No search: the whole tree. Searching: matching tags at any depth, with their paths.
    val shown = if (text.isEmpty()) {
        treeOrder(tags) { it.tag }
    } else {
        tags.filter { it.tag.name.contains(text, ignoreCase = true) || it.tag.displayName.contains(text, ignoreCase = true) }
    }
    val exactExists = path == null || tags.any { it.tag.name.equals(path, ignoreCase = true) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Tags", style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(
                state = query,
                placeholder = { Text("Search or create a tag") },
                leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
                lineLimits = TextFieldLineLimits.SingleLine,
                supportingText = { Text("Use / for a sub-tag, like Movies/Fiction.") },
                modifier = Modifier.fillMaxWidth(),
            )
            if (text.isNotEmpty() && !exactExists) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onCreate(path ?: text)
                            query.clearText()
                        }
                        .padding(vertical = 12.dp),
                ) {
                    Icon(AppIcons.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text("Create tag “${path ?: text}”", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
                }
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
                        Spacer(Modifier.width(if (text.isEmpty()) (entry.tag.depth * 24).dp else 0.dp))
                        Checkbox(checked = isOn, onCheckedChange = { onToggle(entry.tag.id, it) })
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.tag.leafName, style = MaterialTheme.typography.bodyLarge)
                            if (text.isNotEmpty() && entry.tag.depth > 0) {
                                Text(
                                    entry.tag.displayName,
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
            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.End) {
                Button(onClick = onDismiss) { Text("Done") }
            }
        }
    }
}

fun itemCountLabel(count: Int) = if (count == 1) "1 item" else "$count items"
