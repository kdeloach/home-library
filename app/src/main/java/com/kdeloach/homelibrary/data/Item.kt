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
    /** Full URL of the cover/poster image, if known. */
    val coverUrl: String? = null,
    /** Absolute path of the locally saved copy of the cover, if downloaded. */
    val coverPath: String? = null,
    /** TMDB id and type ("movie" or "tv") when matched on TMDB. */
    val tmdbId: Long? = null,
    val tmdbType: String? = null,
)
