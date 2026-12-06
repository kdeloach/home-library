package com.kdeloach.homelibrary.data

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * Something in the collection. Kept generic (not movie-specific) so other
 * media and general inventory can be stored later.
 */
@Entity(tableName = "items", indices = [Index("barcode")])
data class Item(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val barcode: String,
    /** Human-readable barcode format, e.g. "EAN-13". */
    val barcodeFormat: String,
    /** Human-readable value type, e.g. "ISBN" or "Product". */
    val barcodeType: String,
    /** Epoch milliseconds when the item was added. */
    val addedAt: Long,
    /** Display title, from online lookup. Null until looked up. */
    val title: String? = null,
    /** Release year, if known. */
    val year: Int? = null,
    /** Full URL of the TMDB poster, if known. */
    val coverUrl: String? = null,
    /** Absolute path of the locally saved copy of the poster, if downloaded. */
    val coverPath: String? = null,
    /** URL of retail box art (e.g. the Blu-ray case) from the barcode database, if any. */
    val boxArtUrl: String? = null,
    /** Absolute path of the locally saved box art, if downloaded. */
    val boxArtPath: String? = null,
    /** TMDB id and type ("movie" or "tv") when matched on TMDB. */
    val tmdbId: Long? = null,
    val tmdbType: String? = null,
    /** Free-form notes from the user. */
    val notes: String? = null,
    /** [Category] key; null for items saved before categories existed, which are movies. */
    val category: String? = null,
    /** Author, for books. */
    val author: String? = null,
)

/** Which tab an item lives in; decides how it's looked up. */
enum class Category(val key: String, val label: String) {
    /** Barcode database, then TMDB. */
    Movie("movie", "Movies"),

    /** Open Library by ISBN, then the barcode database. */
    Book("book", "Books"),

    /** Barcode database only: product name and photos. */
    Misc("misc", "Misc"),
    ;

    companion object {
        fun of(key: String?): Category = entries.firstOrNull { it.key == key } ?: Movie
    }
}

val Item.kind: Category get() = Category.of(category)

/**
 * What to show as the item's cover: box art first, then the poster; a saved
 * file is preferred over its web URL. [fileExists] is injectable for tests.
 */
fun Item.coverModel(fileExists: (String) -> Boolean): String? =
    boxArtPath?.takeIf(fileExists) ?: boxArtUrl ?: coverPath?.takeIf(fileExists) ?: coverUrl
