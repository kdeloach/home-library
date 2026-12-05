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
)
