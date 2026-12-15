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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.kdeloach.homelibrary.data.Category
import com.kdeloach.homelibrary.data.Details
import com.kdeloach.homelibrary.data.Tag
import com.kdeloach.homelibrary.data.UNCATEGORIZED
import com.kdeloach.homelibrary.metadata.MetadataResult
import com.kdeloach.homelibrary.ui.theme.HomeLibraryTheme
import java.io.File

/**
 * "Add from photo": everything Claude found in the photo, filled in from the catalogs,
 * to review before adding. ✕ removes a wrong item, tapping one fixes it, a description
 * asks Claude again, and items can be typed in by name.
 */
@Composable
fun PhotoAddContent(
    add: PhotoAdd,
    /** Every tag, to show each item's type tag in its own color. */
    allTags: List<Tag>,
    /** The tags for every item. */
    sharedTags: List<Tag>,
    onSave: (another: Boolean) -> Unit,
    onRetake: () -> Unit,
    onCancel: () -> Unit,
    onOpenSettings: () -> Unit,
    onRemoveItem: (key: Long) -> Unit,
    onEditItem: (key: Long, title: String, author: String?, category: Category) -> Unit,
    onAddItem: (title: String) -> Unit,
    onRetry: (description: String) -> Unit,
    onAddTag: () -> Unit,
    onTagClick: (Tag) -> Unit,
    modifier: Modifier = Modifier,
) {
    var editingKey by rememberSaveable { mutableStateOf<Long?>(null) }
    val identifying = add.state == PhotoAddState.Identifying
    val count = add.items.size

    Column(modifier = modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
            IconButton(onClick = onCancel) { Icon(AppIcons.Close, contentDescription = "Discard") }
            Text(
                when {
                    identifying -> "Identifying…"
                    count == 0 -> "New items"
                    count == 1 -> "1 item found"
                    else -> "$count items found"
                },
                style = MaterialTheme.typography.titleLarge,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                if (add.photoPath != null) {
                    AsyncImage(
                        model = File(add.photoPath),
                        contentDescription = "Your photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            when (add.state) {
                PhotoAddState.Identifying -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Hint("Asking Claude what's in the photo…")
                }
                PhotoAddState.NoKey -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Hint("Add an Anthropic key to identify photos, or type the names below.", Modifier.weight(1f))
                    TextButton(onClick = onOpenSettings) { Text("Settings") }
                }
                is PhotoAddState.Failed -> Hint("${add.state.message} Type the names below, or try again.")
                PhotoAddState.Listed -> Hint(
                    if (count == 0) {
                        "Couldn't tell what's in the photo. Describe it below, or type the names."
                    } else {
                        "Remove anything that's wrong. Tap an item to fix it."
                    },
                )
            }
            add.items.forEach { item ->
                PhotoItemRow(
                    item = item,
                    photoPath = add.photoPath,
                    typeTag = photoTypeTag(item, allTags),
                    onClick = { editingKey = item.key },
                    onRemove = { onRemoveItem(item.key) },
                )
                HorizontalDivider()
            }
            if (!identifying) AddByName(onAddItem)

            SectionLabel("Tags for all")
            TagChips(sharedTags, onAdd = onAddTag, onClick = onTagClick)

            if (add.state != PhotoAddState.NoKey && !identifying) DescribeAndRetry(onRetry)
            Spacer(Modifier.height(8.dp))
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            val canSave = !identifying && !add.saving && count > 0
            Button(enabled = canSave, onClick = { onSave(false) }, modifier = Modifier.fillMaxWidth()) {
                Icon(AppIcons.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (count == 1) "Add 1 item" else "Add $count items")
            }
            Row {
                TextButton(enabled = canSave, onClick = { onSave(true) }, modifier = Modifier.weight(1f)) {
                    Text("Add and take another")
                }
                TextButton(enabled = !add.saving, onClick = onRetake, modifier = Modifier.weight(1f)) { Text("Retake") }
            }
        }
    }

    add.items.firstOrNull { it.key == editingKey }?.let { item ->
        PhotoItemDialog(
            item = item,
            onDone = { title, author, category ->
                editingKey = null
                onEditItem(item.key, title, author, category)
            },
            onDismiss = { editingKey = null },
        )
    }
}

/** The tag an item will get for what it is: movie, book, Claude's tag, or "uncategorized". */
fun photoTypeTag(item: PhotoItem, tags: List<Tag>): Tag {
    val reserved = item.category.tagName ?: UNCATEGORIZED.takeIf { item.tag == null }
    return if (reserved != null) {
        tags.firstOrNull { it.reserved == reserved } ?: Tag(name = reserved, createdAt = 0)
    } else {
        val name = normalTagName(item.tag.orEmpty())
        tags.firstOrNull { it.name == name } ?: Tag(name = name, createdAt = 0)
    }
}

/** "Frank Herbert · 1965 · 412 pages", what's known about [item] so far. */
private fun photoItemDetails(item: PhotoItem): String {
    if (item.lookingUp) return "Looking up details…"
    val match = item.match
    val details = match?.details
    val parts = when (item.category) {
        Category.Book -> listOf(item.author ?: match?.author, match?.year?.toString(), details?.pageCount?.let { "$it pages" })
        Category.Movie -> listOf(
            details?.director,
            match?.year?.toString(),
            details?.runtimeMinutes?.let(::formatRuntime),
        )
        Category.Misc -> listOf(if (item.tag == null) "Couldn't tell what sort of thing this is" else null)
    }.filterNotNull()
    return when {
        parts.isNotEmpty() -> parts.joinToString(" · ")
        item.category != Category.Misc -> "Not found in the catalogs; your photo will be used"
        else -> "Your photo will be used"
    }
}

@Composable
private fun PhotoItemRow(item: PhotoItem, photoPath: String?, typeTag: Tag, onClick: () -> Unit, onRemove: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(44.dp)
                .height(64.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            // The official cover once found; otherwise the photo it'll be saved with.
            val model: Any? = item.match?.coverUrl ?: photoPath?.let(::File)
            when {
                item.lookingUp -> CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                model != null -> AsyncImage(
                    model = model,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
            Text(
                item.match?.title ?: item.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                photoItemDetails(item),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            SmallTagLabel(typeTag)
        }
        IconButton(onClick = onRemove) { Icon(AppIcons.Close, contentDescription = "Remove ${item.title}") }
    }
}

/** A small, non-interactive tag label in the tag's color. */
@Composable
private fun SmallTagLabel(tag: Tag) {
    val color = tagColor(tag)
    Surface(shape = RoundedCornerShape(6.dp), color = color.container, contentColor = color.content) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) {
            Icon(AppIcons.Tag, contentDescription = null, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text(tag.name, style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** A field to add an item Claude missed (or every item, without a key). */
@Composable
private fun AddByName(onAdd: (String) -> Unit) {
    val name = rememberTextFieldState()
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
        OutlinedTextField(
            state = name,
            placeholder = { Text("Add an item by name") },
            lineLimits = TextFieldLineLimits.SingleLine,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        OutlinedButton(
            enabled = name.text.isNotBlank(),
            onClick = {
                onAdd(name.text.toString())
                name.clearText()
            },
        ) { Text("Add") }
    }
}

/** "Not right? Describe what's in the photo", which asks Claude again. */
@Composable
private fun DescribeAndRetry(onRetry: (String) -> Unit) {
    val description = rememberTextFieldState()
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 16.dp)) {
        OutlinedTextField(
            state = description,
            placeholder = { Text("Not right? Describe what's in the photo") },
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        OutlinedButton(enabled = description.text.isNotBlank(), onClick = { onRetry(description.text.toString()) }) {
            Text("Retry")
        }
    }
    Hint("Asks Claude again with your description. Removed items stay removed.", Modifier.padding(top = 4.dp))
}

/** Fixes an item's name, author (books) and type. */
@Composable
private fun PhotoItemDialog(
    item: PhotoItem,
    onDone: (title: String, author: String?, category: Category) -> Unit,
    onDismiss: () -> Unit,
) {
    val title = rememberTextFieldState(initialText = item.title)
    val author = rememberTextFieldState(initialText = item.author.orEmpty())
    var category by rememberSaveable { mutableStateOf(item.category) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fix item") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Category.Movie to "Movie", Category.Book to "Book", Category.Misc to "Other").forEach { (kind, label) ->
                        FilterChip(selected = category == kind, onClick = { category = kind }, label = { Text(label) })
                    }
                }
                OutlinedTextField(
                    state = title,
                    label = { Text(if (category == Category.Misc) "Name" else "Title") },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (category == Category.Book) {
                    OutlinedTextField(
                        state = author,
                        label = { Text("Author") },
                        lineLimits = TextFieldLineLimits.SingleLine,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.text.isNotBlank(),
                onClick = { onDone(title.text.toString(), author.text.toString(), category) },
            ) { Text("Done") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun PhotoAddPreview() {
    val tags = listOf(
        Tag(id = 1, name = "book", reserved = "book", createdAt = 0, color = 4),
        Tag(id = 2, name = "movie", reserved = "movie", createdAt = 0, color = 1),
        Tag(id = 3, name = "board games", createdAt = 0, color = 7),
        Tag(id = 4, name = "shelf 2", createdAt = 0, color = 9),
    )
    fun found(title: String, author: String?, year: Int, details: Details) =
        MetadataResult.Found(title, year, null, null, null, title, author = author, details = details)
    HomeLibraryTheme {
        PhotoAddContent(
            add = PhotoAdd(
                state = PhotoAddState.Listed,
                items = listOf(
                    PhotoItem(1, "Dune", "Frank Herbert", Category.Book, match = found("Dune", "Frank Herbert", 1965, Details(pageCount = 412))),
                    PhotoItem(2, "The Matrix", category = Category.Movie, match = found("The Matrix", null, 1999, Details(runtimeMinutes = 136))),
                    PhotoItem(3, "Neuromancer", "William Gibson", Category.Book, lookingUp = true),
                    PhotoItem(4, "Catan", tag = "board games"),
                    PhotoItem(5, "White box, KX-200"),
                ),
            ),
            allTags = tags,
            sharedTags = listOf(tags[3]),
            onSave = {},
            onRetake = {},
            onCancel = {},
            onOpenSettings = {},
            onRemoveItem = {},
            onEditItem = { _, _, _, _ -> },
            onAddItem = {},
            onRetry = {},
            onAddTag = {},
            onTagClick = {},
        )
    }
}
