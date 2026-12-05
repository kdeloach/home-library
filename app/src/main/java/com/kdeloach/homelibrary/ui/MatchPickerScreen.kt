package com.kdeloach.homelibrary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.kdeloach.homelibrary.data.Item
import com.kdeloach.homelibrary.metadata.TmdbMatch
import com.kdeloach.homelibrary.ui.theme.HomeLibraryTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchPickerContent(
    picker: MatchPicker,
    onSearch: (String) -> Unit,
    onChoose: (TmdbMatch) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val queryState = rememberTextFieldState(initialText = picker.query)
    val search = { onSearch(queryState.text.toString()) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Choose the right match",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onCancel) { Text("Cancel") }
            }
        }
        item {
            Text("Barcode ${picker.item.barcode}", style = MaterialTheme.typography.bodyMedium)
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    state = queryState,
                    label = { Text("Search TMDB") },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    onKeyboardAction = { search() },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = search, enabled = !picker.searching) { Text("Search") }
            }
        }
        when {
            picker.searching -> item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Searching…", style = MaterialTheme.typography.bodyMedium)
                }
            }
            picker.error != null -> item {
                Text(picker.error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            picker.results.isEmpty() -> item {
                Text("No matches. Try a different search.", style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (!picker.searching) {
            items(picker.results, key = { "${it.tmdbType}-${it.tmdbId}" }) { match ->
                MatchRow(
                    match = match,
                    isCurrent = match.tmdbId == picker.item.tmdbId && match.tmdbType == picker.item.tmdbType,
                    onClick = { onChoose(match) },
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun MatchRow(match: TmdbMatch, isCurrent: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val posterModifier = Modifier.size(width = 46.dp, height = 69.dp)
        if (match.posterUrl != null) {
            AsyncImage(
                model = match.posterUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = posterModifier,
            )
        } else {
            Box(posterModifier.background(MaterialTheme.colorScheme.surfaceVariant))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                listOfNotNull(match.title, match.year?.let { "($it)" }).joinToString(" "),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                listOfNotNull(
                    if (match.tmdbType == "tv") "TV series" else "Movie",
                    "Current match".takeIf { isCurrent },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun MatchPickerPreview() {
    val item = Item(
        id = 1, barcode = "883929140855", barcodeFormat = "UPC-A", barcodeType = "Product",
        addedAt = 0, title = "The Matrix", year = 1999, tmdbId = 603, tmdbType = "movie",
    )
    HomeLibraryTheme {
        MatchPickerContent(
            picker = MatchPicker(
                item = item,
                query = "The Matrix",
                results = listOf(
                    TmdbMatch(603, "movie", "The Matrix", 1999, null),
                    TmdbMatch(604, "movie", "The Matrix Reloaded", 2003, null),
                ),
            ),
            onSearch = {},
            onChoose = {},
            onCancel = {},
        )
    }
}
