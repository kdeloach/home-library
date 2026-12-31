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
    fun tags_sortAmongTheirSiblings() {
        val a = TagWithCount(Tag(id = 1, name = "a", createdAt = 3), itemCount = 1)
        val b = TagWithCount(Tag(id = 2, name = "b", createdAt = 1), itemCount = 9)
        val a1 = TagWithCount(Tag(id = 3, name = "x", parentId = 1, createdAt = 2), itemCount = 5)
        val a2 = TagWithCount(Tag(id = 4, name = "y", parentId = 1, createdAt = 5), itemCount = 0)
        val all = listOf(a, b, a1, a2)
        fun order(sort: TagSort, ascending: Boolean) =
            treeOrder(all, tagOrder(sort, ascending) { id -> if (id == 1L) 2 else 0 }) { it.tag }.map { it.tag.id }
        assertEquals(listOf(1L, 3L, 4L, 2L), order(TagSort.Name, true))
        assertEquals(listOf(2L, 1L, 3L, 4L), order(TagSort.Items, false))
        assertEquals(listOf(1L, 4L, 3L, 2L), order(TagSort.Created, false))
        // Ties (x and y have no sub-tags) stay A→Z.
        assertEquals(listOf(1L, 3L, 4L, 2L), order(TagSort.SubTags, false))
    }
}
