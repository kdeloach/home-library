package com.kdeloach.homelibrary.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ItemTest {
    private val base = Item(1, "1", "UPC-A", "Product", 0)
    private val all = base.copy(
        boxArtPath = "/box.jpg", boxArtUrl = "https://box",
        coverPath = "/poster.jpg", coverUrl = "https://poster",
    )

    @Test
    fun prefersSavedBoxArt() {
        assertEquals("/box.jpg", all.coverModel { true })
    }

    @Test
    fun boxArtUrlBeatsPoster_whenBoxFileMissing() {
        assertEquals("https://box", all.coverModel { it == "/poster.jpg" })
    }

    @Test
    fun fallsBackToPoster() {
        val posterOnly = all.copy(boxArtPath = null, boxArtUrl = null)
        assertEquals("/poster.jpg", posterOnly.coverModel { true })
        assertEquals("https://poster", posterOnly.coverModel { false })
    }

    @Test
    fun nothingToShow() {
        assertNull(base.coverModel { true })
    }
}
