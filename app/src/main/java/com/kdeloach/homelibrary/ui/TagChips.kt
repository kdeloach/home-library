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
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kdeloach.homelibrary.data.Tag

/** An item's tags as chips (tap one to change or remove it), plus an "Add tag" chip. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagChips(
    tags: List<Tag>,
    onAdd: () -> Unit,
    onClick: (Tag) -> Unit,
    modifier: Modifier = Modifier,
    addLabel: String = "Add tag",
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tags.forEach { tag ->
            val color = tagColor(tag)
            InputChip(
                selected = true,
                onClick = { onClick(tag) },
                label = { Text(tag.name) },
                leadingIcon = { Icon(AppIcons.Tag, contentDescription = null, modifier = Modifier.size(18.dp)) },
                colors = InputChipDefaults.inputChipColors(
                    selectedContainerColor = color.container,
                    selectedLabelColor = color.content,
                    selectedLeadingIconColor = color.content,
                ),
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
fun TagsField(tags: List<Tag>, onAdd: () -> Unit, onClick: (Tag) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text("Tags", style = MaterialTheme.typography.titleSmall)
        TagChips(tags = tags, onAdd = onAdd, onClick = onClick)
    }
}

/** A hint above an unsaved item's tags, when Claude had no guess what it is. */
@Composable
fun TypeHint(noGuess: Boolean, modifier: Modifier = Modifier) {
    val text = typePrompt(noGuess) ?: return
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.fillMaxWidth(),
    )
}

/** Tag it movie or book if there's no guess. */
fun typePrompt(noGuess: Boolean): String? =
    if (noGuess) "If this is a movie or a book, add the movie or book tag." else null
