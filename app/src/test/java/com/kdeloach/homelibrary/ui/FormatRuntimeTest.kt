package com.kdeloach.homelibrary.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatRuntimeTest {
    @Test
    fun formatsHoursAndMinutes() {
        assertEquals("47 min", formatRuntime(47))
        assertEquals("2 h", formatRuntime(120))
        assertEquals("2 h 16 min", formatRuntime(136))
    }
}
