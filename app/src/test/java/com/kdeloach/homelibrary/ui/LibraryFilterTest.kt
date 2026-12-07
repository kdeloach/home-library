package com.kdeloach.homelibrary.ui

import com.kdeloach.homelibrary.data.Item
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryFilterTest {
    private fun item(id: Long, title: String?, year: Int?, added: Long, barcode: String = "00$id") =
        Item(id, barcode, "UPC-A", "Product", added, title = title, year = year)

    private val matrix = item(1, "The Matrix", 1999, 300)
    private val jaws = item(2, "Jaws", 1975, 100)
    private val untitled = item(3, null, null, 200, barcode = "883929140855")
    private val all = listOf(matrix, jaws, untitled)

    private fun ids(items: List<Item>) = items.map { it.id }

    @Test
    fun defaultSort_newestFirst() {
        assertEquals(listOf(1L, 3L, 2L), ids(filterAndSort(all, "", SortKey.Added, ascending = false)))
    }

    @Test
    fun sortByTitle_untitledLast() {
        assertEquals(listOf(2L, 1L, 3L), ids(filterAndSort(all, "", SortKey.Title, ascending = true)))
    }

    @Test
    fun sortByYear() {
        assertEquals(listOf(2L, 1L, 3L), ids(filterAndSort(all, "", SortKey.Year, ascending = true)))
    }

    @Test
    fun searchMatchesTitleYearAndBarcode() {
        assertEquals(listOf(1L), ids(filterAndSort(all, "  matrix ", SortKey.Added, false)))
        assertEquals(listOf(2L), ids(filterAndSort(all, "1975", SortKey.Added, false)))
        assertEquals(listOf(3L), ids(filterAndSort(all, "8839", SortKey.Added, false)))
        assertEquals(emptyList<Long>(), ids(filterAndSort(all, "zzz", SortKey.Added, false)))
    }

    @Test
    fun searchMatchesPeopleGenresAndPublisher() {
        val withDetails = listOf(
            matrix.copy(director = "Lana Wachowski", cast = "Keanu Reeves, Carrie-Anne Moss", genres = "Action"),
            jaws.copy(author = "Peter Benchley", publisher = "Doubleday", overview = "A great white shark terrorizes Amity."),
            untitled,
        )
        assertEquals(listOf(1L), ids(filterAndSort(withDetails, "wachowski", SortKey.Added, false)))
        assertEquals(listOf(1L), ids(filterAndSort(withDetails, "keanu", SortKey.Added, false)))
        assertEquals(listOf(1L), ids(filterAndSort(withDetails, "action", SortKey.Added, false)))
        assertEquals(listOf(2L), ids(filterAndSort(withDetails, "benchley", SortKey.Added, false)))
        assertEquals(listOf(2L), ids(filterAndSort(withDetails, "doubleday", SortKey.Added, false)))
        assertEquals(listOf(2L), ids(filterAndSort(withDetails, "shark", SortKey.Added, false)))
    }
}
