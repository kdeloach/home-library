@file:OptIn(ExperimentalMaterial3Api::class)

package com.kdeloach.homelibrary.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kdeloach.homelibrary.data.Category
import com.kdeloach.homelibrary.data.Tag

/** An item's tags as chips (tap one to remove it), plus an "Add tag" chip. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagChips(
    tags: List<Tag>,
    onAdd: () -> Unit,
    onRemove: (Tag) -> Unit,
    modifier: Modifier = Modifier,
    addLabel: String = "Add tag",
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tags.forEach { tag ->
            InputChip(
                selected = true,
                onClick = { onRemove(tag) },
                label = { Text(tag.name) },
                leadingIcon = { Icon(AppIcons.Tag, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    Icon(AppIcons.Close, contentDescription = "Remove ${tag.name}", modifier = Modifier.size(18.dp))
                },
            )
        }
        AssistChip(
            onClick = onAdd,
            label = { Text(addLabel) },
            leadingIcon = { Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
        )
    }
}

/** A "Tags" heading over [TagChips], for forms. */
@Composable
fun TagsField(tags: List<Tag>, onAdd: () -> Unit, onRemove: (Tag) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text("Tags", style = MaterialTheme.typography.titleSmall)
        TagChips(tags = tags, onAdd = onAdd, onRemove = onRemove)
    }
}

/** "Type": Movie, Book or Other. Decides the item's tab and how it's looked up. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TypePicker(
    selected: Category?,
    onSelect: (Category) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** Asks the user to choose or check the type, when Claude had no guess or wasn't sure. */
    prompt: String? = null,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text("Type", style = MaterialTheme.typography.titleSmall)
        if (prompt != null) {
            Text(prompt, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Category.entries.forEach { category ->
                FilterChip(
                    selected = category == selected,
                    onClick = { onSelect(category) },
                    enabled = enabled,
                    label = {
                        Text(
                            when (category) {
                                Category.Movie -> "Movie"
                                Category.Book -> "Book"
                                Category.Misc -> "Other"
                            },
                        )
                    },
                )
            }
        }
    }
}

/** The hint above the type chips: pick one if there's no guess, check it if Claude wasn't sure. */
fun typePrompt(noGuess: Boolean, unsure: Boolean): String? = when {
    noGuess -> "What is it? Pick a type."
    unsure -> "Claude isn’t sure. Check the type."
    else -> null
}
