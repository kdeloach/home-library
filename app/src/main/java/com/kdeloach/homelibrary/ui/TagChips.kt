@file:OptIn(ExperimentalMaterial3Api::class)

package com.kdeloach.homelibrary.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kdeloach.homelibrary.data.Tag

/**
 * An item's tags as chips, plus an "Add tag" chip. Tapping a chip calls [onClick]
 * if given (its x removes it), otherwise removes it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagChips(
    tags: List<Tag>,
    onAdd: () -> Unit,
    onRemove: (Tag) -> Unit,
    modifier: Modifier = Modifier,
    addLabel: String = "Add tag",
    onClick: ((Tag) -> Unit)? = null,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tags.forEach { tag ->
            InputChip(
                selected = true,
                onClick = { if (onClick != null) onClick(tag) else onRemove(tag) },
                label = { Text(tag.name) },
                leadingIcon = { Icon(AppIcons.Tag, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    Icon(
                        AppIcons.Close,
                        contentDescription = "Remove ${tag.name}",
                        modifier = Modifier.size(18.dp).clickable { onRemove(tag) },
                    )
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

/** A hint above an unsaved item's tags, when Claude had no guess or wasn't sure what it is. */
@Composable
fun TypeHint(noGuess: Boolean, unsure: Boolean, modifier: Modifier = Modifier) {
    val text = typePrompt(noGuess, unsure) ?: return
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.fillMaxWidth(),
    )
}

/** Tag it movie or book if there's no guess; check the tags if Claude wasn't sure. */
fun typePrompt(noGuess: Boolean, unsure: Boolean): String? = when {
    noGuess -> "If this is a movie or a book, add the movie or book tag."
    unsure -> "Claude isn’t sure what this is. Check its tags."
    else -> null
}
