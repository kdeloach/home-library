package com.kdeloach.homelibrary.data

import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * A scanned QR code or barcode stuck on a box or shelf. Items are put in it directly
 * ([Item.binId]); each item is in at most one bin.
 */
@Entity(tableName = "bins", indices = [Index(value = ["code"], unique = true)])
data class Bin(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** The code's raw value. */
    val code: String,
    /** Optional name ("Garage shelf 2"); the code is shown when there's none. */
    val name: String? = null,
    val createdAt: Long,
) {
    val label: String get() = name?.takeIf { it.isNotBlank() } ?: code
}

/** A bin and how many items are in it. */
data class BinWithCount(
    @Embedded val bin: Bin,
    val itemCount: Int,
)
