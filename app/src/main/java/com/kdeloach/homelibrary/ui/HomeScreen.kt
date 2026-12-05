package com.kdeloach.homelibrary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.kdeloach.homelibrary.data.Item
import com.kdeloach.homelibrary.data.coverModel
import com.kdeloach.homelibrary.ui.theme.HomeLibraryTheme
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Width:height of a cover tile; between a Blu-ray case (~0.79) and a poster (~0.67). */
private const val COVER_ASPECT = 0.72f

@Composable
fun HomeContent(
    items: List<Item>,
    status: ScanStatus?,
    onScanClick: () -> Unit,
    onDelete: (Item) -> Unit,
    onOpenSettings: () -> Unit,
    canPickMatch: Boolean,
    onPickMatch: () -> Unit,
    onPickMatchFor: (Item) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val selected = items.firstOrNull { it.id == selectedId }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 104.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        fullWidth {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Home Library",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onOpenSettings) { Text("Settings") }
            }
        }
        fullWidth {
            Button(onClick = onScanClick, modifier = Modifier.fillMaxWidth()) { Text("Scan barcode") }
        }
        if (status != null) {
            fullWidth { StatusCard(status, onOpenSettings, canPickMatch, onPickMatch) }
        }
        fullWidth {
            Text(
                text = if (items.isEmpty()) "No items yet. Scan a barcode to add one." else "Your library (${items.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        items(items, key = { it.id }) { item ->
            ShelfTile(item = item, onClick = { selectedId = item.id })
        }
    }

    if (selected != null) {
        ItemDialog(
            item = selected,
            canPickMatch = canPickMatch,
            onDismiss = { selectedId = null },
            onDelete = {
                selectedId = null
                onDelete(selected)
            },
            onPickMatch = {
                selectedId = null
                onPickMatchFor(selected)
            },
        )
    }
}

private fun androidx.compose.foundation.lazy.grid.LazyGridScope.fullWidth(content: @Composable () -> Unit) {
    item(span = { GridItemSpan(maxLineSpan) }) { content() }
}

/** One cover on the shelf. */
@Composable
private fun ShelfTile(item: Item, onClick: () -> Unit) {
    Column(
        modifier = Modifier.clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Cover(
            item = item,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(COVER_ASPECT)
                .shadow(4.dp, RoundedCornerShape(4.dp)),
        )
        Text(
            text = item.title ?: item.barcode,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ItemDialog(
    item: Item,
    canPickMatch: Boolean,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onPickMatch: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (item.title != null) titleWithYear(item) else "Untitled") },
        text = {
            Row(verticalAlignment = Alignment.Top) {
                Cover(item, Modifier.size(width = 96.dp, height = 133.dp))
                Spacer(Modifier.width(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SelectionContainer { Text(item.barcode, style = MaterialTheme.typography.bodyLarge) }
                    Text("${item.barcodeFormat} · ${item.barcodeType}", style = MaterialTheme.typography.bodyMedium)
                    Text("Added ${formatAddedAt(item.addedAt)}", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = {
            Row {
                if (canPickMatch) {
                    TextButton(onClick = onPickMatch) { Text(if (item.tmdbId != null) "Change match" else "Find on TMDB") }
                }
                TextButton(onClick = onDelete) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            }
        },
    )
}

@Composable
private fun StatusCard(
    status: ScanStatus,
    onOpenSettings: () -> Unit,
    canPickMatch: Boolean,
    onPickMatch: () -> Unit,
) {
    val isError = status is ScanStatus.Failed
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = if (isError) {
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (status) {
                is ScanStatus.Scanned -> ScannedDetails(status, onOpenSettings, canPickMatch, onPickMatch)
                is ScanStatus.Failed -> {
                    Text("Scan failed", style = MaterialTheme.typography.titleMedium)
                    Text(status.message, style = MaterialTheme.typography.bodyMedium)
                }
                ScanStatus.Cancelled -> Text("Scan cancelled", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun ScannedDetails(
    status: ScanStatus.Scanned,
    onOpenSettings: () -> Unit,
    canPickMatch: Boolean,
    onPickMatch: () -> Unit,
) {
    val item = status.item
    Text(
        if (status.isNew) "Saved" else "Already in your library",
        style = MaterialTheme.typography.titleMedium,
    )
    Row(verticalAlignment = Alignment.Top) {
        if (item.coverUrl != null || item.boxArtUrl != null) {
            Cover(item, Modifier.size(width = 80.dp, height = 110.dp))
            Spacer(Modifier.width(12.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item.title?.let {
                Text(titleWithYear(item), style = MaterialTheme.typography.titleLarge)
            }
            SelectionContainer {
                Text(item.barcode, style = MaterialTheme.typography.bodyLarge)
            }
            Text("${item.barcodeFormat} · ${item.barcodeType}", style = MaterialTheme.typography.bodyMedium)
        }
    }
    when (val lookup = status.lookup) {
        LookupState.Disabled -> {
            Text(
                "Want the title and cover art? Turn on online lookup with a free TMDB key in Settings.",
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = onOpenSettings) { Text("Open settings") }
        }
        LookupState.InProgress -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text("Looking up title…", style = MaterialTheme.typography.bodyMedium)
        }
        is LookupState.Done -> if (canPickMatch) {
            TextButton(onClick = onPickMatch) {
                Text(if (item.tmdbId != null) "Wrong match? Choose another" else "Find on TMDB")
            }
        }
        is LookupState.NotFound -> Text(lookup.message, style = MaterialTheme.typography.bodyMedium)
        is LookupState.Failed -> Text(
            lookup.message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun Cover(item: Item, modifier: Modifier = Modifier) {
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
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = item.title ?: item.barcode,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(8.dp),
            )
        }
    }
}

private fun titleWithYear(item: Item): String =
    listOfNotNull(item.title, item.year?.let { "($it)" }).joinToString(" ")

private val addedAtFormatter: DateTimeFormatter =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

private fun formatAddedAt(epochMillis: Long): String =
    addedAtFormatter.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))

@Preview(showBackground = true, widthDp = 400, heightDp = 800)
@Composable
private fun HomePreview() {
    val items = listOf("The Matrix" to 1999, "Inception" to 2010, "Jaws" to 1975, "Alien" to 1979)
        .mapIndexed { i, (title, year) ->
            Item(
                id = i + 1L, barcode = "88392914085$i", barcodeFormat = "UPC-A", barcodeType = "Product",
                addedAt = 0, title = title, year = year,
            )
        }
    HomeLibraryTheme {
        HomeContent(
            items = items,
            status = ScanStatus.Scanned(items.first().copy(title = null, year = null), isNew = true, LookupState.Disabled),
            onScanClick = {},
            onDelete = {},
            onOpenSettings = {},
            canPickMatch = true,
            onPickMatch = {},
            onPickMatchFor = {},
        )
    }
}
