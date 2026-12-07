package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextMatchTest {
    @Test fun noMatchInsideWords() {
        assertFalse(TextMatch.matches("The category is closed", "cat"))
        assertTrue(TextMatch.matches("My cat sat", "cat"))
        assertTrue(TextMatch.matches("Categories and more", "cat"))
    }

    @Test fun allWordsAnyOrder() {
        assertTrue(TextMatch.matches("Invoice 2026-05 from Green Market", "market invoice"))
        assertFalse(TextMatch.matches("Invoice from Green Market", "market receipt"))
    }

    @Test fun russianAndPunctuation() {
        assertTrue(TextMatch.matches("Договор аренды, №12.", "договор"))
        assertTrue(TextMatch.matches("Договор аренды, №12.", "аренд 12"))
        assertFalse(TextMatch.matches("Предоговорные условия", "договор"))
    }

    @Test fun numbersAndEmpty() {
        assertTrue(TextMatch.matches("Total 1234.50", "1234"))
        assertFalse(TextMatch.matches("Total 1234.50", "234"))
        assertFalse(TextMatch.matches("anything", "  "))
    }

    @Test fun position() {
        assertEquals(3, TextMatch.indexOfWord("my cat sat", "cat"))
        assertEquals(-1, TextMatch.indexOfWord("category", "ego"))
    }
}
