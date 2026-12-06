package com.kdeloach.homelibrary.photo

import com.kdeloach.homelibrary.data.Category
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClassifyTest {
    @Test
    fun isbns() {
        assertTrue(isIsbn("9780441013593"))
        assertTrue(isIsbn("9791000000000"))
        assertTrue(isIsbn("044101359X"))
        assertFalse(isIsbn("883929140855"))
    }

    @Test
    fun guessCategory_usesIsbnThenCategoryThenName() {
        assertEquals(Category.Book, guessCategory("9780441013593", "Dune", null))
        assertEquals(Category.Movie, guessCategory("883929140855", "Anything", "Media > DVDs & Videos"))
        assertEquals(Category.Book, guessCategory("883929140855", "Dune", "Media > Books > Fiction"))
        assertEquals(Category.Misc, guessCategory("883929140855", "Blu-ray player", "Electronics > Video"))
        assertEquals(Category.Movie, guessCategory("883929140855", "The Matrix (1999) [Blu-ray]", null))
        assertEquals(Category.Misc, guessCategory("883929140855", "Sony DVD player", null))
        assertEquals(Category.Misc, guessCategory("883929140855", "Cordless drill", null))
    }

    @Test
    fun claudeAnswersMapToClassifications() {
        assertEquals(Classification(Category.Movie), classification("Movie", "Films"))
        assertEquals(Classification(Category.Book), classification("book", ""))
        assertEquals(Classification(Category.Misc, "Tools"), classification("other", " Tools "))
        assertEquals(Classification(Category.Misc), classification("gadget", ""))
    }
}
