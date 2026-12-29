package com.kdeloach.homelibrary.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SampleMoviesTest {
    @Test
    fun has250UniqueFilmsWithPlausibleYears() {
        assertEquals(250, SampleMovies.all.size)
        assertEquals(250, SampleMovies.all.map { it.first }.toSet().size)
        assertTrue(SampleMovies.all.all { (_, year) -> year in 1900..2030 })
    }

    @Test
    fun barcodesArePrefixedAndPadded() {
        assertEquals("SAMPLE-001", SampleSet.Movies.barcode(0))
        assertEquals("SAMPLE-250", SampleSet.Movies.barcode(249))
        assertEquals("SAMPLE-B001", SampleSet.Books.barcode(0))
    }

    @Test
    fun otherSets_haveUniqueTitlesAndKinds() {
        for (set in listOf(SampleSet.Books, SampleSet.Music, SampleSet.Games, SampleSet.Household, SampleSet.ComputerParts)) {
            assertTrue(set.items.size >= 40)
            assertEquals(set.items.size, set.items.map { it.title }.toSet().size)
        }
        assertTrue(SampleSet.Books.items.all { it.author != null && it.year != null })
        assertTrue(SampleSet.Music.items.all { it.author != null && it.year != null })
        assertTrue(SampleSet.Games.items.all { it.year != null })
        assertEquals(SampleSet.entries.size, SampleSet.entries.map { it.code }.toSet().size)
        assertTrue(SampleSet.Household.items.all { it.subTag != null })
        assertTrue(SampleSet.ComputerParts.items.all { it.subTag != null })
    }
}
