package com.kdeloach.homelibrary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.kdeloach.homelibrary.data.Category
import com.kdeloach.homelibrary.data.Item
import com.kdeloach.homelibrary.data.kind
import com.kdeloach.homelibrary.ui.theme.HomeLibraryTheme

/** "Choose artwork": pick retail box art or a TMDB poster for an item. */
@Composable
fun ArtworkPickerContent(
    picker: ArtworkPicker,
    onChoose: (url: String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val item = picker.item
    var selected by rememberSaveable(item.id) { mutableStateOf<String?>(null) }
    // Box art shows ahead of the poster, so no poster is "current" while there's box art.
    val current = item.coverUrl.takeIf { item.boxArtUrl == null }
    val choices = picker.posters

    Column(modifier = modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
            IconButton(onClick = onCancel) { Icon(AppIcons.ArrowBack, contentDescription = "Back") }
            Text("Choose artwork", style = MaterialTheme.typography.titleLarge)
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (choices) {
                ArtworkChoices.Loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                is ArtworkChoices.Failed -> PickerMessage(choices.message)
                is ArtworkChoices.Loaded -> if (choices.urls.isEmpty()) {
                    PickerMessage(
                        when (item.kind) {
                            Category.Movie -> "TMDB has no posters for this title."
                            Category.Book -> "Open Library has no covers for this book."
                            Category.Music -> "The Cover Art Archive has no covers for this album."
                            Category.Game -> "RAWG has no pictures of this game."
                            Category.Misc -> "The barcode database has no photos of this product."
                        },
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(104.dp),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(choices.urls, key = { it }) { url ->
                            ArtworkTile(
                                url = url,
                                aspect = tileAspect(item.kind),
                                fit = item.kind == Category.Misc,
                                selected = url == (selected ?: current),
                                onClick = { selected = url },
                            )
                        }
                    }
                }
            }
        }
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                picker.error ?: when (item.kind) {
                    Category.Movie -> "Posters from TMDB."
                    Category.Book -> "Covers of every edition, from Open Library."
                    Category.Music -> "Album covers from the Cover Art Archive (some may not load)."
                    Category.Game -> "Pictures from RAWG."
                    Category.Misc -> "Product photos from the barcode database."
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (picker.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                val choice = selected
                Button(
                    enabled = choice != null && choice != current && !picker.saving,
                    onClick = { if (choice != null) onChoose(choice) },
                ) {
                    if (picker.saving) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Use this")
                }
            }
        }
    }
}

@Composable
private fun ArtworkTile(url: String, aspect: Float, fit: Boolean, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
            .padding(if (selected) 5.dp else 0.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
    ) {
        SubcomposeAsyncImage(
            model = url,
            contentDescription = null,
            contentScale = if (fit) ContentScale.Fit else ContentScale.Crop,
            loading = { Box(Modifier.fillMaxSize()) },
            error = {
                // Retail image links are often dead.
                Text(
                    "Image unavailable",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(8.dp).align(Alignment.Center),
                )
            },
            modifier = Modifier.fillMaxSize(),
        )
        if (selected) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            ) {
                Icon(AppIcons.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun PickerMessage(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
    )
}

@Preview(showBackground = true, widthDp = 412, heightDp = 800)
@Composable
private fun ArtworkPickerPreview() {
    val item = Item(
        id = 1, barcode = "883929140855", barcodeFormat = "UPC-A", barcodeType = "Product", addedAt = 0,
        title = "The Matrix", coverUrl = "https://example.com/b.jpg",
    )
    HomeLibraryTheme {
        ArtworkPickerContent(
            picker = ArtworkPicker(item, ArtworkChoices.Loaded(listOf("https://example.com/a.jpg", "https://example.com/b.jpg"))),
            onChoose = {},
            onCancel = {},
        )
    }
}
