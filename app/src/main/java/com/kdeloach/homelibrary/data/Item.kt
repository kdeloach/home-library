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
    /** [Category] key: what the item was identified as. */
    val category: String? = null,
    /** Author, for books. */
    val author: String? = null,
)

/**
 * What an item was identified as. Decides its tab, how it's looked up and the
 * tag it starts with ([tagName], for movies and books).
 */
enum class Category(val key: String, val label: String, val tagName: String?) {
    /** TMDB for title and poster. */
    Movie("movie", "Movies", "Movies"),

    /** Open Library, then Google Books. */
    Book("book", "Books", "Books"),

    /** Anything else: product name and photos from the barcode database. */
    Misc("misc", "Other", null),
    ;

    companion object {
        fun of(key: String?): Category = entries.firstOrNull { it.key == key } ?: Misc
    }
}

val Item.kind: Category get() = Category.of(category)

/**
 * What to show as the item's cover: box art first, then the poster; a saved
 * file is preferred over its web URL. [fileExists] is injectable for tests.
 */
fun Item.coverModel(fileExists: (String) -> Boolean): String? =
    boxArtPath?.takeIf(fileExists) ?: boxArtUrl ?: coverPath?.takeIf(fileExists) ?: coverUrl
