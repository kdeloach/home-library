package com.kdeloach.homelibrary.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.kdeloach.homelibrary.data.Category
import com.kdeloach.homelibrary.data.Tag
import com.kdeloach.homelibrary.photo.PhotoSuggestion
import com.kdeloach.homelibrary.ui.theme.HomeLibraryTheme
import java.io.File

/** "Add from photo": the photo, a suggested name to check, and Save. */
@Composable
fun PhotoAddContent(
    add: PhotoAdd,
    onSave: (title: String, author: String?, notes: String, another: Boolean) -> Unit,
    onRetake: () -> Unit,
    onCancel: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    tags: List<Tag> = emptyList(),
    onAddTag: () -> Unit = {},
    onRemoveTag: (Tag) -> Unit = {},
) {
    // Notes survive a retake and the suggestion arriving.
    val notes = rememberTextFieldState()
    val suggestion = (add.state as? PhotoAddState.Suggested)?.suggestion
    val identifying = add.state == PhotoAddState.Identifying
    // Fields restart from each new suggestion.
    key(add.photoPath, add.state) {
        val title = rememberTextFieldState(initialText = suggestion?.title.orEmpty())
        val author = rememberTextFieldState(initialText = suggestion?.author.orEmpty())
        val isBook = add.category == Category.Book

        Column(modifier = modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
                IconButton(onClick = onCancel) { Icon(AppIcons.ArrowBack, contentDescription = "Cancel") }
                Text("New item", style = MaterialTheme.typography.titleLarge)
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    // The official cover once found; the photo until then, or if there's none.
                    val cover = add.match?.coverUrl
                    if (cover != null) {
                        AsyncImage(
                            model = cover,
                            contentDescription = "Official cover",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else if (add.photoPath != null) {
                        AsyncImage(
                            model = File(add.photoPath),
                            contentDescription = "Your photo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                when {
                    add.matching -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Finding the official cover\u2026", style = MaterialTheme.typography.bodyMedium)
                    }
                    add.match?.coverUrl != null -> Hint(
                        listOfNotNull(
                            "Cover from ${if (add.match?.tmdbId != null) "TMDB" else "the book catalogs"}",
                            add.match?.year?.toString(),
                        ).joinToString(" \u00b7 "),
                    )
                    add.matchedTitle != null -> Hint("No official cover found; your photo will be used.")
                }
                when (add.state) {
                    PhotoAddState.Identifying -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Identifying\u2026", style = MaterialTheme.typography.bodyMedium)
                    }
                    PhotoAddState.NotFound -> Hint("Couldn't identify this. Type its name.")
                    is PhotoAddState.Failed -> Hint("${add.state.message} Type its name.")
                    PhotoAddState.NoKey -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Hint("Add an Anthropic key to identify photos.", Modifier.weight(1f))
                        TextButton(onClick = onOpenSettings) { Text("Settings") }
                    }
                    is PhotoAddState.Suggested -> Unit
                }
                if (!identifying) {
                    OutlinedTextField(
                        state = title,
                        label = { Text(if (add.category == Category.Movie || add.category == Category.Book) "Title" else "Name") },
                        lineLimits = TextFieldLineLimits.SingleLine,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (isBook) {
                        OutlinedTextField(
                            state = author,
                            label = { Text("Author") },
                            lineLimits = TextFieldLineLimits.SingleLine,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    TypeHint(noGuess = add.category == null, unsure = add.typeUnsure)
                }
                TagsField(tags, onAddTag, onRemoveTag)
                OutlinedTextField(
                    state = notes,
                    label = { Text("Notes") },
                    placeholder = { Text("Add a note\u2026") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                val canSave = !identifying && !add.saving && title.text.isNotBlank()
                fun save(another: Boolean) =
                    onSave(title.text.toString(), author.text.toString().takeIf { isBook }, notes.text.toString(), another)
                Button(enabled = canSave, onClick = { save(another = true) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Save and take another")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = canSave, onClick = { save(another = false) }, modifier = Modifier.weight(1f)) {
                        Text("Save")
                    }
                    TextButton(onClick = onRetake, enabled = !add.saving, modifier = Modifier.weight(1f)) { Text("Retake") }
                    TextButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Discard") }
                }
            }
        }
    }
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

@Preview(showBackground = true, widthDp = 412, heightDp = 860)
@Composable
private fun PhotoAddPreview() {
    HomeLibraryTheme {
        PhotoAddContent(
            add = PhotoAdd(
                state = PhotoAddState.Suggested(PhotoSuggestion("Dune", "Frank Herbert")),
                category = Category.Book,
            ),
            tags = listOf(Tag(id = 1, name = "Shelf 2", createdAt = 0)),
            onSave = { _, _, _, _ -> },
            onRetake = {},
            onCancel = {},
            onOpenSettings = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 860)
@Composable
private fun PhotoAddNoKeyPreview() {
    HomeLibraryTheme {
        PhotoAddContent(
            add = PhotoAdd(state = PhotoAddState.NoKey),
            onSave = { _, _, _, _ -> },
            onRetake = {},
            onCancel = {},
            onOpenSettings = {},
        )
    }
}
