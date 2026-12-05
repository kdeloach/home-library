package com.kdeloach.homelibrary.metadata

data class CleanTitle(val title: String, val year: Int?)

private val bracketedYear = Regex("""[(\[]\s*((?:19|20)\d{2})\s*[)\]]""")
// Brackets and braces are escaped everywhere: Android's regex engine (ICU) rejects
// unescaped "]" and "}" that desktop Java accepts.
private val bracketed = Regex("""\([^)]*\)|\[[^\]]*\]|\{[^\}]*\}""")

// Retail packaging words that are not part of the work's title.
private val packagingWords = Regex(
    "(?i)\\b(" + listOf(
        "4k ultra hd", "4k uhd", "ultra hd", "uhd", "4k",
        "blu-ray 3d", "blu-ray", "blu ray", "bluray", "dvd", "digital hd", "digital copy", "digital code", "digital",
        "hd", "widescreen", "full screen", "fullscreen", "steelbook",
        "special edition", "collector'?s edition", "limited edition", "anniversary edition",
        "director'?s cut", "extended edition", "theatrical cut", "unrated",
        "combo pack", "\\d+-disc", "\\d+ disc", "disc", "region free", "region \\d",
    ).joinToString("|") + ")\\b",
)

/**
 * Turns a retail product name such as "The Matrix (1999) [Blu-ray + Digital]"
 * into a searchable title ("The Matrix") and year (1999).
 */
fun cleanProductTitle(raw: String): CleanTitle {
    val year = bracketedYear.find(raw)?.groupValues?.get(1)?.toInt()
    val title = raw
        .replace(bracketed, " ")
        .replace(packagingWords, " ")
        .replace(Regex("""\s*[+/&|]\s*(?=[+/&|\s]*$)"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
        .trimEnd('-', ':', '|', '/', '+', ',', '&', ' ')
        .trim()
    return CleanTitle(title = title.ifEmpty { raw.trim() }, year = year)
}
