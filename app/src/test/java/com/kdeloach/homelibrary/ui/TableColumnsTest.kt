package com.kdeloach.homelibrary.ui

import com.kdeloach.homelibrary.data.Tag
import com.kdeloach.homelibrary.data.TagWithCount
import com.kdeloach.homelibrary.data.treeOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class TableColumnsTest {
    @Test
    fun columns_startAsDefaults_andUntickingAllSticks() {
        var stored = emptySet<String>()
        fun columns() = TableColumns(stored) { stored = it }
        val table = ItemTable.Tag
        fun shown() = columns().shown(table.key, table.options, table.defaults) { it.name }
        assertEquals(listOf(SortKey.Year, SortKey.Tagged), shown())
        columns().set(table.key, listOf(SortKey.Binned, SortKey.Added)) { it.name }
        // Kept in the table's own order, whatever order they were ticked in.
        assertEquals(listOf(SortKey.Added, SortKey.Binned), shown())
        columns().set(table.key, emptyList<SortKey>()) { it.name }
        assertEquals(emptyList<SortKey>(), shown())
        // Other tables keep their defaults.
        assertEquals(ItemTable.Library.defaults, columns().shown("library", ItemTable.Library.options, ItemTable.Library.defaults) { it.name })
    }

    @Test
    fun sort_isKeptPerTable_andTappingAgainFlipsIt() {
        var stored = emptySet<String>()
        fun columns() = TableColumns(stored) { stored = it }
        val options = listOf(SortKey.Title, SortKey.Year, SortKey.Added)
        fun sort() = columns().sort("library", options, SortKey.Added, false) { it.name }
        assertEquals(SortKey.Added to false, sort())
        // A new sort starts A→Z for titles, newest first otherwise; tapping it again flips it.
        columns().sortBy("library", sort(), SortKey.Title, aToZ = true) { it.name }
        assertEquals(SortKey.Title to true, sort())
        columns().sortBy("library", sort(), SortKey.Title, aToZ = true) { it.name }
        assertEquals(SortKey.Title to false, sort())
        columns().sortBy("library", sort(), SortKey.Year, aToZ = false) { it.name }
        assertEquals(SortKey.Year to false, sort())
        // Columns and other tables are untouched.
        assertEquals(setOf("library@Year:desc"), stored)
        assertEquals(SortKey.Tagged to false, columns().sort("tag", listOf(SortKey.Tagged), SortKey.Tagged, false) { it.name })
    }

    @Test
    fun sortingByAHiddenColumn_showsIt() {
        var stored = emptySet<String>()
        fun columns() = TableColumns(stored) { stored = it }
        val table = ItemTable.Library
        fun shown() = columns().shown(table.key, table.options, table.defaults) { it.name }
        fun sort() = columns().sort(table.key, listOf(SortKey.Title) + table.options, SortKey.Added, false) { it.name }
        // Binned isn't shown by default; sorting by it from the shelf view ticks it, in the table's order.
        columns().sortByShowing(table.key, sort(), SortKey.Binned, false, table.options, shown()) { it.name }
        assertEquals(SortKey.Binned to false, sort())
        assertEquals(listOf(SortKey.Year, SortKey.Added, SortKey.Binned), shown())
        // Title is always shown; sorting by it changes no columns.
        columns().sortByShowing(table.key, sort(), SortKey.Title, true, table.options, shown()) { it.name }
        assertEquals(listOf(SortKey.Year, SortKey.Added, SortKey.Binned), shown())
        assertEquals(SortKey.Title to true, sort())
    }

    @Test
    fun tags_sortAmongTheirSiblings() {
        val a = TagWithCount(Tag(id = 1, name = "a", createdAt = 3), itemCount = 1)
        val b = TagWithCount(Tag(id = 2, name = "b", createdAt = 1), itemCount = 9)
        val a1 = TagWithCount(Tag(id = 3, name = "x", parentId = 1, createdAt = 2), itemCount = 5)
        val a2 = TagWithCount(Tag(id = 4, name = "y", parentId = 1, createdAt = 5), itemCount = 0)
        val all = listOf(a, b, a1, a2)
        fun order(sort: TagSort, ascending: Boolean) =
            treeOrder(all, tagOrder(sort, ascending)) { it.tag }.map { it.tag.id }
        assertEquals(listOf(1L, 3L, 4L, 2L), order(TagSort.Name, true))
        assertEquals(listOf(1L, 4L, 3L, 2L), order(TagSort.Created, false))
        assertEquals(listOf(2L, 1L, 3L, 4L), order(TagSort.Created, true))
    }
}
