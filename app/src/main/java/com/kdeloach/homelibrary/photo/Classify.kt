package com.kdeloach.homelibrary.photo

import com.kdeloach.homelibrary.data.Category

/** True for book barcodes: ISBN-13 (978/979 "Bookland" EAN) or ISBN-10. */
fun isIsbn(barcode: String): Boolean =
    barcode.matches(Regex("""97[89]\d{10}""")) || barcode.matches(Regex("""\d{9}[\dX]"""))

/**
 * Guesses what a barcode is without Claude: ISBNs are books, and the barcode
 * database's category (or packaging words in the name) marks movies.
 */
fun guessCategory(barcode: String, productName: String?, productCategory: String?): Category {
    if (isIsbn(barcode)) return Category.Book
    val category = productCategory.orEmpty().lowercase()
    if (category.isNotEmpty()) {
        return when {
            "dvds & videos" in category || "movies" in category || "blu-ray" in category -> Category.Movie
            "books" in category -> Category.Book
            else -> Category.Misc
        }
    }
    val name = productName.orEmpty().lowercase()
    val isPlayer = "player" in name || "drive" in name
    val discWords = listOf("blu-ray", "bluray", "dvd", "4k ultra hd", "4k uhd", "steelbook")
    return if (!isPlayer && discWords.any { it in name }) Category.Movie else Category.Misc
}
