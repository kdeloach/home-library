package com.kdeloach.homelibrary.data

import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * A box or shelf, usually with a QR code or barcode stuck on it ([code]; null for one added by name). Items are put in it directly
 * ([Item.binId]); each item is in at most one bin.
 */
@Entity(tableName = "bins", indices = [Index(value = ["code"], unique = true)])
data class Bin(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** The code's raw value; null when the bin has none (yet). Unique among bins. */
    val code: String? = null,
    /** Its name ("Garage shelf 2"); the code is shown when there's none. Names can repeat; codes can't. */
    val name: String? = null,
    val createdAt: Long,
    /** A photo of the box or shelf (a file in app storage). */
    val photoPath: String? = null,
    val notes: String? = null,
) {
    val label: String get() = name?.takeIf { it.isNotBlank() } ?: code ?: "Unnamed bin"
}

/**
 * The code for a bin added in the app: the first free BIN-001, BIN-002, … (ignoring case), easy to
 * read on a printed label. It's also the new bin's default name.
 */
fun nextBinCode(taken: Collection<String?>): String {
    val used = taken.mapNotNull { it?.trim()?.lowercase() }.toSet()
    return generateSequence(1) { it + 1 }.map { "BIN-%03d".format(it) }.first { it.lowercase() !in used }
}

/** A bin and how many items are in it. */
data class BinWithCount(
    @Embedded val bin: Bin,
    val itemCount: Int,
)
