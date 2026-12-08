package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslateLogicTest {
    @Test fun cyrillicGuess() {
        assertEquals("rus", TranslateLogic.guessReadCode("Привет, как дела у тебя сегодня"))
        assertEquals("eng", TranslateLogic.guessReadCode("Hello there, how are you"))
        assertEquals("eng", TranslateLogic.guessReadCode("12345 ---"))
    }

    @Test fun paragraphsUnwrap() {
        val text = "This is a long line of a paragraph that wraps\nonto the next line and ends here.\n\nSecond paragraph."
        val p = TranslateLogic.paragraphs(text)
        assertEquals(2, p.size)
        assertEquals("This is a long line of a paragraph that wraps onto the next line and ends here.", p[0])
        assertEquals("Second paragraph.", p[1])
    }

    @Test fun shortSentenceLineEndsParagraph() {
        val text = "Dear Sir,\nThis letter is a long line that explains the matter in some detail.\nThanks."
        val p = TranslateLogic.paragraphs(text)
        assertEquals(2, p.size)
        assertEquals("Dear Sir,", p[0])
        assertTrue(p[1].endsWith("detail. Thanks."))
    }

    @Test fun chunkRespectsMaxAndKeepsText() {
        val s = (1..40).joinToString(" ") { "Sentence number $it is here." }
        val parts = TranslateLogic.chunk(s, 100)
        assertTrue(parts.all { it.length <= 100 })
        assertEquals(s, parts.joinToString(" "))
    }

    @Test fun chunkLongWordRun() {
        val s = "a".repeat(250)
        val parts = TranslateLogic.chunk(s, 100)
        assertTrue(parts.all { it.length <= 100 })
        assertEquals(s, parts.joinToString(""))
    }

    @Test fun chunkEmptyAndShort() {
        assertTrue(TranslateLogic.chunk("  ", 10).isEmpty())
        assertEquals(listOf("hi"), TranslateLogic.chunk(" hi ", 10))
    }

    @Test fun languages() {
        assertEquals("Russian", TranslateLogic.lang("ru")!!.en)
        assertEquals(null, TranslateLogic.lang("xx"))
        assertEquals(10, TranslateLogic.LANGS.size)
    }

    @Test fun wrapLines() {
        val m = { s: String -> s.length.toFloat() }
        val lines = TranslateLogic.wrap("one two three four five six", 9f, m)
        assertTrue(lines.all { it.length <= 9 })
        assertEquals("one two three four five six", lines.joinToString(" "))
        val long = TranslateLogic.wrap("abcdefghijkl x", 5f, m)
        assertTrue(long.all { it.length <= 5 })
        assertEquals("abcdefghijklx", long.joinToString("").replace(" ", ""))
        assertTrue(TranslateLogic.wrap("   ", 5f, m).isEmpty())
    }
}
