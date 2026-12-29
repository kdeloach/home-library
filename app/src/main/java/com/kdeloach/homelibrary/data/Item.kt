package com.kdeloach.homelibrary.data

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * Something in the collection. Kept generic (not movie-specific) so other
 * media and general inventory can be stored later.
 */
@Entity(tableName = "items", indices = [Index("barcode"), Index("binId")])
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
    /** [Category] key, kept in step with the item's movie/book tags (it decides the tab). */
    val category: String? = null,
    /** Author, for books. */
    val author: String? = null,
    /** Director(s) for a movie, creator(s) for a TV show, comma-separated. */
    val director: String? = null,
    /** Main cast, comma-separated, billing order. */
    val cast: String? = null,
    /** Genres (movies) or subjects (books), comma-separated. */
    val genres: String? = null,
    /** Plot summary or book description. */
    val overview: String? = null,
    /** Book publisher. */
    val publisher: String? = null,
    /** Movie running time in minutes. */
    val runtimeMinutes: Int? = null,
    /** Book page count. */
    val pageCount: Int? = null,
    /** Game platforms, comma-separated (e.g. "PlayStation 4, Nintendo Switch"). */
    val platforms: String? = null,
    /** The [Bin] (box or shelf) the item is in, if any; an item is in at most one. */
    val binId: Long? = null,
    /** When the item was put in its bin (ms); null when it's in none. */
    val binnedAt: Long? = null,
)

/** Catalog details beyond title and year, from TMDB, Open Library, Google Books, MusicBrainz or RAWG. */
data class Details(
    val director: String? = null,
    val cast: String? = null,
    val genres: String? = null,
    val overview: String? = null,
    val publisher: String? = null,
    val runtimeMinutes: Int? = null,
    val pageCount: Int? = null,
    val platforms: String? = null,
) {
    /** Null if the catalog had none of these details. */
    fun orNull(): Details? = takeUnless { it == Details() }

    /** These details, with gaps filled from [other]. */
    fun orElse(other: Details?): Details = if (other == null) this else Details(
        director = director ?: other.director,
        cast = cast ?: other.cast,
        genres = genres ?: other.genres,
        overview = overview ?: other.overview,
        publisher = publisher ?: other.publisher,
        runtimeMinutes = runtimeMinutes ?: other.runtimeMinutes,
        pageCount = pageCount ?: other.pageCount,
        platforms = platforms ?: other.platforms,
    )
}

val Item.details: Details
    get() = Details(director, cast, genres, overview, publisher, runtimeMinutes, pageCount, platforms)

/** The item with [details] replacing its own, keeping its own where [details] has none. */
fun Item.withDetails(details: Details?): Item {
    val d = (details ?: return this).orElse(this.details)
    return copy(
        director = d.director,
        cast = d.cast,
        genres = d.genres,
        overview = d.overview,
        publisher = d.publisher,
        runtimeMinutes = d.runtimeMinutes,
        pageCount = d.pageCount,
        platforms = d.platforms,
    )
}

/** The item with its catalog details cleared (a different match was chosen). */
fun Item.withoutDetails(): Item = copy(
    director = null, cast = null, genres = null, overview = null, publisher = null, runtimeMinutes = null, pageCount = null,
    platforms = null,
)

/**
 * What an item is, from its tags: tagged with the reserved "movie", "book", "music" or
 * "game" tag ([tagName]) or a sub-tag of one. Decides its Library chip and how it's looked up.
 */
enum class Category(val key: String, val label: String, val tagName: String?) {
    /** TMDB for title and poster. */
    Movie("movie", "Movies", "movie"),

    /** Open Library, then Google Books. */
    Book("book", "Books", "book"),

    /** MusicBrainz (by barcode, else by name) and the Cover Art Archive. */
    Music("music", "Music", "music"),

    /** RAWG, by name (needs a key). */
    Game("game", "Games", "game"),

    /** Anything else: product name and photos from the barcode database. */
    Misc("misc", "Other", null),
    ;

    /** Books have an author and albums an artist (both kept in [Item.author]). */
    val hasCreator: Boolean get() = this == Book || this == Music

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
