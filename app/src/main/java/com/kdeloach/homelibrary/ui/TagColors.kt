package com.kdeloach.homelibrary.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.kdeloach.homelibrary.data.TAG_COLOR_COUNT
import com.kdeloach.homelibrary.data.Tag

/** A tag's colors: [container] behind its chip or icon, [content] for the text and icon on it. */
data class TagColor(val container: Color, val content: Color)

// Pairs of a light tint and a dark tone; light themes put the dark tone on the tint, dark themes the reverse.
private val Palette = listOf(
    0xFFFFDAD6 to 0xFF8C1D18, // red
    0xFFFFD8E4 to 0xFF7D2950, // pink
    0xFFEADDFF to 0xFF4F378B, // purple
    0xFFDDE1FF to 0xFF2F3F92, // indigo
    0xFFD3E3FD to 0xFF0842A0, // blue
    0xFFC2E7FF to 0xFF004A77, // cyan
    0xFFB9F0E6 to 0xFF00504A, // teal
    0xFFC4EED0 to 0xFF0F5223, // green
    0xFFDCEFB0 to 0xFF3B4D00, // lime
    0xFFFFE08A to 0xFF5C4300, // yellow
    0xFFFFDBCB to 0xFF7A3000, // orange
    0xFFF1DFD5 to 0xFF5A4236, // brown
).map { (tint, tone) -> Color(tint) to Color(tone) }.also { check(it.size == TAG_COLOR_COUNT) }

/** Palette entry [index] for the current theme. */
@Composable
@ReadOnlyComposable
fun tagColor(index: Int): TagColor {
    val (tint, tone) = Palette[index.mod(Palette.size)]
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return if (dark) TagColor(container = tone, content = tint) else TagColor(container = tint, content = tone)
}

/** [tag]'s colors, or the theme's secondary container for a tag without one (such as a draft). */
@Composable
@ReadOnlyComposable
fun tagColor(tag: Tag): TagColor =
    tag.color?.let { tagColor(it) }
        ?: TagColor(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
