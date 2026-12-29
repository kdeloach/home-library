@file:OptIn(ExperimentalMaterial3Api::class)

package com.kdeloach.homelibrary.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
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
    /** If set, a long press on a chip offers [removeLabel]. */
    onRemove: ((Tag) -> Unit)? = null,
    removeLabel: String = "Remove from this item",
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tags.forEach { tag ->
            val color = tagColor(tag)
            if (onRemove != null) {
                LongPressTagChip(tag, color, removeLabel, onClick = { onClick(tag) }, onRemove = { onRemove(tag) })
                return@forEach
            }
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

/** A tag chip that opens with a tap and offers [removeLabel] on a long press. */
@Composable
private fun LongPressTagChip(tag: Tag, color: TagColor, removeLabel: String, onClick: () -> Unit, onRemove: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    // Same size as the other chips, including their 48dp touch height.
    Box(contentAlignment = Alignment.Center, modifier = Modifier.height(48.dp)) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = color.container,
            contentColor = color.content,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .combinedClickable(onClick = onClick, onLongClick = { menuOpen = true }),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .height(32.dp)
                    .padding(start = 8.dp, end = 12.dp),
            ) {
                Icon(AppIcons.Tag, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tag.name, style = MaterialTheme.typography.labelLarge)
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(removeLabel, color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(AppIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                onClick = {
                    menuOpen = false
                    onRemove()
                },
            )
        }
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

/** Tag it movie, book, music or game if there's no guess. */
fun typePrompt(noGuess: Boolean): String? =
    if (noGuess) "Movie, book, music or game? Add its tag." else null
