package com.kdeloach.homelibrary.ui

import com.kdeloach.homelibrary.data.Item

/** Table columns; Added is shown as "Scanned" (when the item was added to the library). */
enum class SortKey { Title, Year, Added, Tagged, Binned }

/**
 * Items matching [query] (title, author, director, cast, genres, publisher,
 * summary, notes, year or barcode), sorted by [key].
 */
fun filterAndSort(
    items: List<Item>,
    query: String,
    key: SortKey,
    ascending: Boolean,
    /** For [SortKey.Tagged]: when each item (by id) was put on the tag. */
    taggedAt: Map<Long, Long> = emptyMap(),
): List<Item> {
    val q = query.trim().lowercase()
    val matching = if (q.isEmpty()) {
        items
    } else {
        items.filter { item ->
            item.title?.lowercase()?.contains(q) == true ||
                listOfNotNull(item.author, item.director, item.cast, item.genres, item.publisher, item.overview)
                    .any { it.lowercase().contains(q) } ||
                item.barcode.contains(q) ||
                item.notes?.lowercase()?.contains(q) == true ||
                item.year?.toString()?.contains(q) == true
        }
    }
    val comparator: Comparator<Item> = when (key) {
        // Untitled items sort by barcode, after titled ones.
        SortKey.Title -> compareBy<Item>({ it.title == null }, { it.title?.lowercase() ?: it.barcode })
        SortKey.Year -> compareBy<Item>({ it.year == null }, { it.year })
        SortKey.Added -> compareBy<Item>({ it.addedAt }, { it.id })
        SortKey.Tagged -> compareBy<Item>({ taggedAt[it.id] ?: it.addedAt }, { it.id })
        SortKey.Binned -> compareBy<Item>({ it.binnedAt ?: it.addedAt }, { it.id })
    }
    return matching.sortedWith(if (ascending) comparator else comparator.reversed())
}
