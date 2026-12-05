package com.kdeloach.homelibrary

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kdeloach.homelibrary.data.Item
import com.kdeloach.homelibrary.scan.startBarcodeScan
import com.kdeloach.homelibrary.ui.LibraryViewModel
import com.kdeloach.homelibrary.ui.ScanStatus
import com.kdeloach.homelibrary.ui.theme.HomeLibraryTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val dao = (application as HomeLibraryApp).database.itemDao()
        val factory = viewModelFactory { initializer { LibraryViewModel(dao) } }
        setContent {
            HomeLibraryTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    HomeScreen(
                        viewModel = viewModel(factory = factory),
                        modifier = Modifier.padding(innerPadding),
                    )
                }
            }
        }
    }
}

@Composable
fun HomeScreen(viewModel: LibraryViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val items by viewModel.items.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()

    HomeContent(
        items = items,
        status = status,
        onScanClick = { startBarcodeScan(context, viewModel::onScanResult) },
        onDelete = viewModel::delete,
        modifier = modifier,
    )
}

@Composable
private fun HomeContent(
    items: List<Item>,
    status: ScanStatus?,
    onScanClick: () -> Unit,
    onDelete: (Item) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Text(text = "Home Library", style = MaterialTheme.typography.headlineMedium)
        }
        item {
            Button(onClick = onScanClick) { Text("Scan barcode") }
        }
        if (status != null) {
            item { StatusCard(status) }
        }
        item {
            Text(
                text = if (items.isEmpty()) "No items yet. Scan a barcode to add one." else "Saved items (${items.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
            )
        }
        items(items, key = { it.id }) { item ->
            ItemRow(item = item, onDelete = { onDelete(item) })
            HorizontalDivider()
        }
    }
}

@Composable
private fun StatusCard(status: ScanStatus) {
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
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            when (status) {
                is ScanStatus.Saved -> {
                    Text("Saved", style = MaterialTheme.typography.titleMedium)
                    BarcodeDetails(status.item)
                }
                is ScanStatus.AlreadySaved -> {
                    Text("Already in your library", style = MaterialTheme.typography.titleMedium)
                    BarcodeDetails(status.item)
                }
                is ScanStatus.Failed -> {
                    Text("Scan failed", style = MaterialTheme.typography.titleMedium)
                    Text(status.message, style = MaterialTheme.typography.bodyMedium)
                }
                ScanStatus.Cancelled -> {
                    Text("Scan cancelled", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun BarcodeDetails(item: Item) {
    SelectionContainer {
        Text(item.barcode, style = MaterialTheme.typography.bodyLarge)
    }
    Text("${item.barcodeFormat} · ${item.barcodeType}", style = MaterialTheme.typography.bodyMedium)
}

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
        Column(modifier = Modifier.weight(1f)) {
            Text(item.barcode, style = MaterialTheme.typography.bodyLarge)
            Text(
                "${item.barcodeFormat} · ${item.barcodeType} · ${formatAddedAt(item.addedAt)}",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        TextButton(onClick = onDelete) { Text("Remove") }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomePreview() {
    val item = Item(id = 1, barcode = "9780345391803", barcodeFormat = "EAN-13", barcodeType = "ISBN", addedAt = 0)
    HomeLibraryTheme {
        HomeContent(
            items = listOf(item),
            status = ScanStatus.Saved(item),
            onScanClick = {},
            onDelete = {},
        )
    }
}
