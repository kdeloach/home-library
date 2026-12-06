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
        assertEquals("SAMPLE-001", sampleBarcode(0))
        assertEquals("SAMPLE-250", sampleBarcode(249))
    }
}
