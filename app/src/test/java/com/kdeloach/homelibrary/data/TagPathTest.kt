package com.kdeloach.homelibrary.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TagPathTest {
    private fun tag(name: String) = Tag(name = name, createdAt = 0)

    @Test
    fun normalize_trimsSegmentsAndDropsEmptyOnes() {
        assertEquals("Movies/Fiction", normalizeTagPath(" Movies / Fiction "))
        assertEquals("Tools/For sale", normalizeTagPath("/Tools//For sale/"))
        assertNull(normalizeTagPath(" / "))
    }

    @Test
    fun pathParts() {
        val t = tag("Books/Favorite/Signed")
        assertEquals("Signed", t.leafName)
        assertEquals("Books / Favorite / Signed", t.displayName)
        assertEquals("Books/Favorite", t.parentPath)
        assertEquals(2, t.depth)
        assertNull(tag("Books").parentPath)
        assertEquals(listOf("A", "A/B", "A/B/C"), tagPathPrefixes("A/B/C"))
    }

    @Test
    fun isUnder_needsAWholeSegment() {
        assertTrue(tag("Movies/Fiction").isUnder(tag("Movies")))
        assertFalse(tag("Moviesque").isUnder(tag("Movies")))
        assertFalse(tag("Movies").isUnder(tag("Movies")))
    }

    @Test
    fun treeOrder_putsSubTagsUnderParents() {
        val tags = listOf("Tools/For sale", "books", "Movies/Fiction", "Movies", "Tools", "Lost/Child").map(::tag)
        assertEquals(
            listOf("books", "Movies", "Movies/Fiction", "Tools", "Tools/For sale", "Lost/Child"),
            treeOrder(tags) { it }.map { it.name },
        )
    }
}
