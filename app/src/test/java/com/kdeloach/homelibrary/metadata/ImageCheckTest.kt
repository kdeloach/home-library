package com.kdeloach.homelibrary.metadata

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageCheckTest {
    @Test
    fun flatBlackOrTransparent_isBlank() {
        assertTrue(isNearlyFlat(IntArray(100) { 0xFF000000.toInt() }))
        assertTrue(isNearlyFlat(IntArray(100) { 0x00FFFFFF }))
        assertTrue(isNearlyFlat(IntArray(0)))
    }

    @Test
    fun picture_isNotBlank() {
        // Dark cover with white lettering.
        val pixels = IntArray(100) { if (it % 10 == 0) 0xFFFFFFFF.toInt() else 0xFF101010.toInt() }
        assertFalse(isNearlyFlat(pixels))
    }

    @Test
    fun noPlaceholder_addsDefaultFalseForOpenLibraryOnly() {
        assertTrue(noPlaceholder("https://covers.openlibrary.org/b/id/1-L.jpg").endsWith("?default=false"))
        assertTrue(noPlaceholder("https://image.tmdb.org/x.jpg") == "https://image.tmdb.org/x.jpg")
    }
}
