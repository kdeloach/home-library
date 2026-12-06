package com.kdeloach.homelibrary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
        coverImageModel(item)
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

/** The model [Cover] shows for [item]: a saved file or a web URL, or null if there's no artwork. */
fun coverImageModel(item: Item): Any? =
    item.coverModel { File(it).exists() }?.let { if (it.startsWith("/")) File(it) else it }

/**
 * [item]'s artwork filling the screen on black. Pinch to zoom and drag to pan;
 * a tap or Back closes it.
 */
@Composable
fun FullImageDialog(item: Item, onDismiss: () -> Unit) {
    val model = remember(item.boxArtPath, item.boxArtUrl, item.coverPath, item.coverUrl) { coverImageModel(item) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val zoom = rememberTransformableState { _: Offset, zoomChange: Float, panChange: Offset, _: Float ->
        scale = (scale * zoomChange).coerceIn(1f, 5f)
        offset = if (scale == 1f) Offset.Zero else offset + panChange
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(onClick = onDismiss),
        ) {
            AsyncImage(
                model = model,
                contentDescription = item.title?.let { "Cover of $it" },
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .transformable(zoom)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
            )
        }
    }
}
