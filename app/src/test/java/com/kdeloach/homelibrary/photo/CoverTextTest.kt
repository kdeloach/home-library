package com.kdeloach.homelibrary.photo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoverTextTest {
    @Test
    fun picksTheBiggestLettering_inReadingOrder() {
        val lines = listOf(
            TextLine("A NOVEL", 20, 10),
            TextLine("PROJECT HAIL", 90, 120),
            TextLine("MARY", 88, 220),
            TextLine("ANDY WEIR", 40, 400),
        )
        assertEquals("PROJECT HAIL MARY", guessTitle(lines))
    }

    @Test
    fun ignoresTextWithoutLetters() {
        assertNull(guessTitle(listOf(TextLine("12.99", 100, 0), TextLine("$", 80, 50))))
        assertNull(guessTitle(emptyList()))
    }
}
