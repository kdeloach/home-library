package com.kdeloach.homelibrary.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.kdeloach.homelibrary.data.Item
import com.kdeloach.homelibrary.ui.theme.HomeLibraryTheme
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun HomeContent(
    items: List<Item>,
    status: ScanStatus?,
    onScanClick: () -> Unit,
    onDelete: (Item) -> Unit,
    onOpenSettings: () -> Unit,
    canPickMatch: Boolean,
    onPickMatch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Home Library",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onOpenSettings) { Text("Settings") }
            }
        }
        item {
            Button(onClick = onScanClick, modifier = Modifier.fillMaxWidth()) { Text("Scan barcode") }
        }
        if (status != null) {
            item { StatusCard(status, onOpenSettings, canPickMatch, onPickMatch) }
        }
        item {
            Text(
                text = if (items.isEmpty()) "No items yet. Scan a barcode to add one." else "Saved items (${items.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        items(items, key = { it.id }) { item ->
            ItemRow(item = item, onDelete = { onDelete(item) })
            HorizontalDivider()
        }
    }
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
        if (item.coverUrl != null) {
            Cover(item, Modifier.size(width = 80.dp, height = 120.dp))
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
    // Prefer the saved copy; fall back to the web if it's missing.
    val model: Any? = remember(item.coverPath, item.coverUrl) {
        item.coverPath?.let(::File)?.takeIf(File::exists) ?: item.coverUrl
    }
    AsyncImage(
        model = model,
        contentDescription = item.title?.let { "Cover of $it" },
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}

private fun titleWithYear(item: Item): String =
    listOfNotNull(item.title, item.year?.let { "($it)" }).joinToString(" ")

private val addedAtFormatter: DateTimeFormatter =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

private fun formatAddedAt(epochMillis: Long): String =
    addedAtFormatter.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))

@Composable
private fun ItemRow(item: Item, onDelete: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.coverUrl != null) {
            Cover(item, Modifier.size(width = 40.dp, height = 60.dp))
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                if (item.title != null) titleWithYear(item) else item.barcode,
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                listOfNotNull(
                    item.barcode.takeIf { item.title != null },
                    item.barcodeFormat,
                    formatAddedAt(item.addedAt),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        TextButton(onClick = onDelete) { Text("Remove") }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomePreview() {
    val item = Item(
        id = 1, barcode = "883929140855", barcodeFormat = "UPC-A", barcodeType = "Product",
        addedAt = 0, title = "The Matrix", year = 1999,
    )
    HomeLibraryTheme {
        HomeContent(
            items = listOf(item),
            status = ScanStatus.Scanned(item.copy(title = null, year = null), isNew = true, LookupState.Disabled),
            onScanClick = {},
            onDelete = {},
            onOpenSettings = {},
            canPickMatch = true,
            onPickMatch = {},
        )
    }
}
