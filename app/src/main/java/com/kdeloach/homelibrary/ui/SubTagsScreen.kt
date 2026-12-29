package com.kdeloach.homelibrary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kdeloach.homelibrary.data.Tag
import com.kdeloach.homelibrary.data.TagWithCount
import com.kdeloach.homelibrary.ui.theme.HomeLibraryTheme

/** How the sub-tag table is sorted: by name or by item count; tapping the active heading again reverses it. */
private enum class SubTagSort { Name, Items }

/** Every direct sub-tag of [tag] as a table (name, items), with a filter. Tapping a row opens it. */
@Composable
fun SubTagsContent(
    tag: Tag,
    subTags: List<TagWithCount>,
    onOpen: (Tag) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val filter = rememberTextFieldState()
    var sort by rememberSaveable { mutableStateOf(SubTagSort.Name) }
    var ascending by rememberSaveable { mutableStateOf(true) }
    val query = filter.text.toString().trim()
    val rows = subTags
        .filter { query.isEmpty() || it.tag.name.contains(query, ignoreCase = true) }
        .let { list ->
            val order = when (sort) {
                SubTagSort.Name -> compareBy<TagWithCount> { it.tag.name }
                SubTagSort.Items -> compareBy<TagWithCount> { it.itemCount }.thenBy { it.tag.name }
            }
            list.sortedWith(if (ascending) order else order.reversed())
        }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val onSort: (SubTagSort) -> Unit = { key ->
        if (key == sort) {
            ascending = !ascending
        } else {
            sort = key
            ascending = key == SubTagSort.Name
        }
        // A keyed list keeps its first row in view when rows reorder, which hid the new order: go back to the top.
        scope.launch { listState.scrollToItem(0) }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
            IconButton(onClick = onBack) { Icon(AppIcons.ArrowBack, contentDescription = "Back") }
            Text(
                "${tag.name} · ${subTagCountLabel(subTags.size) ?: "no sub-tags"}",
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        OutlinedTextField(
            state = filter,
            placeholder = { Text("Filter sub-tags") },
            leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
            lineLimits = TextFieldLineLimits.SingleLine,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        )
        Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            HeaderCell("Name", sort == SubTagSort.Name, ascending, Modifier.weight(1f)) { onSort(SubTagSort.Name) }
            HeaderCell("Items", sort == SubTagSort.Items, ascending, Modifier.width(80.dp), TextAlign.End) { onSort(SubTagSort.Items) }
        }
        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            items(rows, key = { it.tag.id }) { entry ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(entry.tag) }
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                ) {
                    Box(
                        Modifier
                            .size(10.dp)
                            .background(tagColor(entry.tag).content, CircleShape),
                    )
                    Spacer(Modifier.width(14.dp))
                    TagNameWithCode(
                        entry.tag.name,
                        hasCode = entry.tag.code != null,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        entry.itemCount.toString(),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(72.dp),
                    )
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            if (rows.isEmpty()) {
                item {
                    Text(
                        "No sub-tags match.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                    )
                }
            }
        }
    }
}

/** A column header; tapping sorts by it, and the active one is highlighted with an arrow. */
@Composable
private fun HeaderCell(
    label: String,
    active: Boolean,
    ascending: Boolean,
    modifier: Modifier,
    textAlign: TextAlign = TextAlign.Start,
    onClick: () -> Unit,
) {
    val arrow = if (ascending) " ▲" else " ▼"
    Text(
        if (active) label + arrow else label,
        style = MaterialTheme.typography.labelLarge,
        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = textAlign,
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
    )
}

@Preview(showBackground = true, widthDp = 412, heightDp = 800)
@Composable
private fun SubTagsPreview() {
    val names = listOf("bikes", "cables", "camping", "garden", "paint", "shelf 1", "shelf 2", "tools")
    HomeLibraryTheme {
        SubTagsContent(
            tag = Tag(id = 1, name = "garage", createdAt = 0, color = 3),
            subTags = names.mapIndexed { i, n ->
                TagWithCount(Tag(id = i + 2L, name = n, parentId = 1, createdAt = 0, color = i), (i * 7) % 13)
            },
            onOpen = {},
            onBack = {},
        )
    }
}
