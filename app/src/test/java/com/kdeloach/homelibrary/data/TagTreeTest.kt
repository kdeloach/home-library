package com.kdeloach.homelibrary.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TagTreeTest {
    private val movies = Tag(id = 1, name = "Movies", createdAt = 0)
    private val fiction = Tag(id = 2, name = "Fiction", parentId = 1, createdAt = 0)
    private val sciFi = Tag(id = 3, name = "Sci-fi", parentId = 2, createdAt = 0)
    private val books = Tag(id = 4, name = "books/zines", createdAt = 0)
    private val orphan = Tag(id = 5, name = "Lost", parentId = 99, createdAt = 0)
    private val all = listOf(sciFi, books, orphan, fiction, movies)
    private val tree = TagTree(all)

    @Test
    fun pathsAndDepths() {
        assertEquals("Movies › Fiction › Sci-fi", tree.label(sciFi))
        assertEquals("books/zines", tree.label(books))
        assertEquals(2, tree.depth(sciFi))
        assertEquals(0, tree.depth(orphan))
        assertTrue(tree.isTopLevel(orphan))
        assertFalse(tree.isTopLevel(fiction))
    }

    @Test
    fun isUnder() {
        assertTrue(tree.isUnder(sciFi, 1))
        assertFalse(tree.isUnder(movies, 1))
        assertFalse(tree.isUnder(books, 1))
    }

    @Test
    fun treeOrder_putsSubTagsUnderParents() {
        assertEquals(listOf(books, orphan, movies, fiction, sciFi), treeOrder(all) { it })
    }

    @Test
    fun cyclesDontLoop() {
        val a = Tag(id = 1, name = "A", parentId = 2, createdAt = 0)
        val b = Tag(id = 2, name = "B", parentId = 1, createdAt = 0)
        assertEquals(1, TagTree(listOf(a, b)).depth(a))
    }

    @Test
    fun recentFirst_opensFirstThenNewest() {
        val old = Tag(id = 10, name = "old", parentId = 1, createdAt = 1)
        val new = Tag(id = 11, name = "new", parentId = 1, createdAt = 5)
        val seenLongAgo = Tag(id = 12, name = "a", parentId = 1, createdAt = 0, lastViewedAt = 100)
        val seenNow = Tag(id = 13, name = "b", parentId = 1, createdAt = 0, lastViewedAt = 200)
        assertEquals(listOf(seenNow, seenLongAgo, new, old), recentFirst(listOf(old, seenLongAgo, new, seenNow)) { it })
    }
}
