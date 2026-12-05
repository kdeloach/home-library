package com.kdeloach.homelibrary.metadata

import org.junit.Assert.assertEquals
import org.junit.Test

class TitleCleanerTest {
    @Test
    fun stripsFormatAndExtractsYear() {
        assertEquals(CleanTitle("The Matrix", 1999), cleanProductTitle("The Matrix (1999) [Blu-ray + Digital]"))
    }

    @Test
    fun stripsUnbracketedPackagingWords() {
        assertEquals(CleanTitle("Inception", null), cleanProductTitle("Inception 4K Ultra HD + Blu-ray"))
        assertEquals(CleanTitle("Jaws", null), cleanProductTitle("Jaws - DVD Widescreen"))
    }

    @Test
    fun keepsYearsThatArePartOfTheTitle() {
        assertEquals(CleanTitle("2001: A Space Odyssey", 1968), cleanProductTitle("2001: A Space Odyssey (1968) (Blu-ray)"))
    }

    @Test
    fun keepsSubtitles() {
        assertEquals(
            CleanTitle("Mission: Impossible - Fallout", null),
            cleanProductTitle("Mission: Impossible - Fallout [Blu-ray]"),
        )
    }

    @Test
    fun fallsBackToRawWhenEverythingIsStripped() {
        assertEquals(CleanTitle("Blu-ray", null), cleanProductTitle("Blu-ray"))
    }
}
