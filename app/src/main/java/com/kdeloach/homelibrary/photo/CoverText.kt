package com.kdeloach.homelibrary.photo

/** One line of text found in a photo, with its height and position in pixels. */
data class TextLine(val text: String, val height: Int, val top: Int)

/**
 * Guesses the title from the text on a cover: the biggest lettering, in reading
 * order. Returns null when there's no usable text.
 */
fun guessTitle(lines: List<TextLine>): String? {
    val usable = lines
        .map { it.copy(text = it.text.trim()) }
        .filter { line -> line.text.count { it.isLetter() } >= 2 && line.height > 0 }
    val tallest = usable.maxOfOrNull { it.height } ?: return null
    val title = usable
        .filter { it.height >= tallest * 0.75 }
        .sortedBy { it.top }
        .take(MAX_LINES)
        .joinToString(" ") { it.text }
        .replace(Regex("""\s+"""), " ")
        .trim()
        .take(MAX_LENGTH)
        .trim()
    return title.takeIf { t -> t.count { it.isLetter() } >= 3 }
}

private const val MAX_LINES = 3
private const val MAX_LENGTH = 80
