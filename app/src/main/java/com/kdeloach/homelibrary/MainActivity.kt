package com.kdeloach.homelibrary

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kdeloach.homelibrary.scan.ScanResult
import com.kdeloach.homelibrary.scan.startBarcodeScan
import com.kdeloach.homelibrary.ui.theme.HomeLibraryTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HomeLibraryTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    HomeScreen(modifier = Modifier.padding(innerPadding))
                }
            }
        }
    }
}

@Composable
fun HomeScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var result by remember { mutableStateOf<ScanResult?>(null) }

    ScanContent(
        result = result,
        onScanClick = { startBarcodeScan(context) { result = it } },
        modifier = modifier,
    )
}

@Composable
private fun ScanContent(
    result: ScanResult?,
    onScanClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = "Home Library", style = MaterialTheme.typography.headlineMedium)
        Button(onClick = onScanClick) {
            Text("Scan barcode")
        }
        if (result != null) {
            ScanResultCard(result)
        }
    }
}

@Composable
private fun ScanResultCard(result: ScanResult) {
    val isError = result is ScanResult.Failure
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
            when (result) {
                is ScanResult.Success -> {
                    Text("Scanned", style = MaterialTheme.typography.titleMedium)
                    SelectionContainer {
                        Text(result.rawValue, style = MaterialTheme.typography.bodyLarge)
                    }
                    Text(
                        "${result.format} · ${result.valueType}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                is ScanResult.Failure -> {
                    Text("Scan failed", style = MaterialTheme.typography.titleMedium)
                    Text(result.message, style = MaterialTheme.typography.bodyMedium)
                }
                ScanResult.Cancelled -> {
                    Text("Scan cancelled", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SuccessPreview() {
    HomeLibraryTheme {
        ScanContent(
            result = ScanResult.Success("9780345391803", "EAN-13", "ISBN"),
            onScanClick = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun FailurePreview() {
    HomeLibraryTheme {
        ScanContent(
            result = ScanResult.Failure("The scanner isn't ready yet."),
            onScanClick = {},
        )
    }
}
