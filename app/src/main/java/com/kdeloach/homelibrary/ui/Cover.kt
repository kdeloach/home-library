package com.kdeloach.homelibrary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.kdeloach.homelibrary.data.Category
import com.kdeloach.homelibrary.data.Item
import com.kdeloach.homelibrary.data.kind
import com.kdeloach.homelibrary.data.coverModel
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Width:height of a cover tile; between a Blu-ray case (~0.79) and a poster (~0.67). */
const val COVER_ASPECT = 0.72f

/** Tile shape for a category: square for Misc product photos, cover-shaped otherwise. */
fun tileAspect(category: Category) = if (category == Category.Misc) 1f else COVER_ASPECT

/** An item's artwork (box art, then poster); shows the title on a plain tile when there's none. */
@Composable
fun Cover(
    item: Item,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
) {
    // Box art first, then poster; saved files before web URLs.
    val model: Any? = remember(item.boxArtPath, item.boxArtUrl, item.coverPath, item.coverUrl) {
        item.coverModel { File(it).exists() }?.let { if (it.startsWith("/")) File(it) else it }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = item.title?.let { "Cover of $it" },
                // Product photos (Misc) are usually on white; show them whole.
                contentScale = if (item.kind == Category.Misc) ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = placeholder ?: item.title ?: item.barcode,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(8.dp),
            )
        }
    }
}

fun titleWithYear(item: Item): String =
    listOfNotNull(item.title, item.year?.let { "($it)" }).joinToString(" ")

private val addedAtFormatter: DateTimeFormatter =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

private val addedDayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d")

fun formatAddedAt(epochMillis: Long): String =
    addedAtFormatter.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))

fun formatAddedDay(epochMillis: Long): String =
    addedDayFormatter.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))
