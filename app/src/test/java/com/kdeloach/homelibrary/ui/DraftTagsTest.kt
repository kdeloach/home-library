package com.kdeloach.homelibrary.ui

import com.kdeloach.homelibrary.data.Tag
import org.junit.Assert.assertEquals
import org.junit.Test

class DraftTagsTest {
    private val movies = Tag(id = 5, name = "Movies", createdAt = 0)
    private val bin = Tag(id = 1, name = "Bin 3", createdAt = 0)

    @Test
    fun typeTagIsSwappedAndNotCarried() {
        val tags = DraftTags(ids = setOf(bin.id)).withType("Movies", movies)
        assertEquals(setOf(1L, 5L), tags.ids)
        assertEquals(setOf(1L), tags.carried())

        val other = tags.withType("Tools", null)
        assertEquals(setOf(1L), other.ids)
        assertEquals("Tools", other.newName)
        assertEquals(listOf(bin, Tag(id = NEW_TAG_ID, name = "Tools", createdAt = 0)), other.chips(listOf(bin, movies)))
        assertEquals(null, other.toggle(NEW_TAG_ID, false).newName)
    }

    @Test
    fun aTypeTagTheUserAlreadyHadStays() {
        val tags = DraftTags(ids = setOf(movies.id)).withType("Movies", movies)
        assertEquals(null, tags.typeTagId)
        assertEquals(setOf(5L), tags.withType(null, null).ids)
    }
}
