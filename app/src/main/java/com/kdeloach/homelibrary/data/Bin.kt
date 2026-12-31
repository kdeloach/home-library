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
    /** Its name ("Garage shelf 2"), unique among bins (ignoring case); the code is shown when there's none. */
    val name: String? = null,
    val createdAt: Long,
    /** A photo of the box or shelf (a file in app storage). */
    val photoPath: String? = null,
    val notes: String? = null,
) {
    val label: String get() = name?.takeIf { it.isNotBlank() } ?: code ?: "Unnamed bin"
}

/** The first free default name, BIN-001, BIN-002, … (ignoring case), for a new bin. */
fun nextBinName(names: Collection<String?>): String {
    val taken = names.mapNotNull { it?.trim()?.lowercase() }.toSet()
    return generateSequence(1) { it + 1 }.map { "BIN-%03d".format(it) }.first { it.lowercase() !in taken }
}

/** Whether [name] is already another bin's name (ignoring case and surrounding spaces). */
fun binNameTaken(name: String, bins: Collection<Bin>, except: Set<Long> = emptySet()): Boolean {
    val wanted = name.trim().lowercase()
    return wanted.isNotEmpty() && bins.any { it.id !in except && it.name?.trim()?.lowercase() == wanted }
}

/** A bin and how many items are in it. */
data class BinWithCount(
    @Embedded val bin: Bin,
    val itemCount: Int,
)
