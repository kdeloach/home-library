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

    @Test
    fun genreTags_lowercaseWithoutCatalogNoise() {
        assertEquals(listOf("action", "science fiction"), genreTags("Action, Science Fiction"))
        assertEquals(
            listOf("fiction", "science fiction", "deserts"),
            genreTags("Fiction, science fiction, general, Accessible book, Dune (Imaginary place), Deserts, Ecology"),
        )
        assertEquals(emptyList<String>(), genreTags(null))
    }

    @Test
    fun genreChips_canBeRemovedButNotAdded() {
        val tags = DraftTags().withGenres(com.kdeloach.homelibrary.data.Category.Movie, listOf("action", "drama"))
        assertEquals(listOf(genreChipId(0), genreChipId(1)), tags.chips(emptyList()).map { it.id })
        assertEquals(listOf("drama"), tags.toggle(genreChipId(0), false).genres)
        assertEquals(tags, tags.toggle(genreChipId(0), true))
    }
}
