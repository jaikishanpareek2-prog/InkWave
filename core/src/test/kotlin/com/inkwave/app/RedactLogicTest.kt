package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RedactLogicTest {
    private fun words(s: String): List<RedactLogic.Word> {
        var x = 0f
        return s.split(" ").map { val w = RedactLogic.Word(it, x, 10f, x + it.length * 8f, 30f); x += it.length * 8f + 8f; w }
    }
    private val all = RedactLogic.Kind.values().toSet()

    @Test fun boxOrderAndSize() {
        val b = RedactLogic.box(0.6f, 0.5f, 0.2f, 0.1f)!!
        assertEquals(0.2f, b.l, 0.0001f); assertEquals(0.6f, b.r, 0.0001f)
        assertEquals(0.1f, b.t, 0.0001f); assertEquals(0.5f, b.b, 0.0001f)
        assertNull(RedactLogic.box(0.2f, 0.2f, 0.201f, 0.5f))
        val c = RedactLogic.box(-1f, -1f, 2f, 2f)!!
        assertEquals(0f, c.l, 0f); assertEquals(1f, c.r, 0f)
    }

    @Test fun hitFindsTopmost() {
        val boxes = listOf(RedactLogic.Box(0f, 0f, 1f, 1f), RedactLogic.Box(0.4f, 0.4f, 0.6f, 0.6f))
        assertEquals(1, RedactLogic.hit(boxes, 0.5f, 0.5f))
        assertEquals(0, RedactLogic.hit(boxes, 0.1f, 0.1f))
        assertEquals(-1, RedactLogic.hit(emptyList(), 0.1f, 0.1f))
    }

    @Test fun hocrWords() {
        val html = "<span class='ocrx_word' id='word_1_1' title='bbox 36 92 78 116; x_wconf 95'>Hello</span> " +
            "<span class='ocrx_word' id='word_1_2' title='bbox 90 92 150 116; x_wconf 90'><strong>a&amp;b</strong></span>" +
            "<span class='ocr_line' title='bbox 1 1 2 2'>x</span>"
        val w = RedactLogic.parseHocr(html)
        assertEquals(2, w.size)
        assertEquals("Hello", w[0].text); assertEquals(36f, w[0].x0, 0f); assertEquals(116f, w[0].y1, 0f)
        assertEquals("a&b", w[1].text)
    }

    @Test fun luhnAndIban() {
        assertTrue(RedactLogic.luhn("4111111111111111"))
        assertFalse(RedactLogic.luhn("4111111111111112"))
        assertTrue(RedactLogic.ibanOk("GB82 WEST 1234 5698 7654 32"))
        assertFalse(RedactLogic.ibanOk("GB82 WEST 1234 5698 7654 33"))
    }

    @Test fun findsEmailPhoneCard() {
        val ws = words("Mail john.doe@example.com or call +1 555 123 4567 card 4111 1111 1111 1111 thanks")
        val idx = RedactLogic.find(ws, all, emptyList())
        val hit = idx.map { ws[it].text }
        assertTrue(hit.contains("john.doe@example.com"))
        assertTrue(hit.containsAll(listOf("+1", "555", "123", "4567")))
        assertTrue(hit.containsAll(listOf("4111", "1111")))
        assertFalse(hit.contains("Mail")); assertFalse(hit.contains("thanks")); assertFalse(hit.contains("call"))
    }

    @Test fun datesAndShortNumbersStay() {
        val ws = words("Invoice 2026-12-08 total 1234 pages 12")
        assertTrue(RedactLogic.find(ws, all, emptyList()).isEmpty())
    }

    @Test fun kindsCanBeSwitchedOff() {
        val ws = words("write to a@b.org please")
        assertTrue(RedactLogic.find(ws, setOf(RedactLogic.Kind.PHONE), emptyList()).isEmpty())
        assertEquals(1, RedactLogic.find(ws, setOf(RedactLogic.Kind.EMAIL), emptyList()).size)
    }

    @Test fun customWordsIgnoreCase() {
        val ws = words("Contract with Ivanov Petrov and IVANOV again")
        val idx = RedactLogic.find(ws, emptySet(), listOf("ivanov"))
        assertEquals(listOf("Ivanov", "IVANOV"), idx.map { ws[it].text })
        assertTrue(RedactLogic.find(ws, emptySet(), listOf("x")).isEmpty())
    }

    @Test fun russianCustom() {
        val ws = words("Договор с Ивановым И.И. подписан")
        assertEquals(listOf("Ивановым"), RedactLogic.find(ws, emptySet(), listOf("иванов")).map { ws[it].text })
    }

    @Test fun linksAndIban() {
        val ws = words("see https://example.com/a?b=1 and GB82 WEST 1234 5698 7654 32 end")
        val hit = RedactLogic.find(ws, all, emptyList()).map { ws[it].text }
        assertTrue(hit.contains("https://example.com/a?b=1"))
        assertTrue(hit.containsAll(listOf("GB82", "WEST", "1234", "5698", "7654", "32")))
    }

    @Test fun boxesGrowAndClamp() {
        val ws = listOf(RedactLogic.Word("x", 0f, 0f, 100f, 20f))
        val b = RedactLogic.boxesFor(ws, listOf(0), 1000, 1000)
        assertEquals(1, b.size)
        assertEquals(0f, b[0].l, 0f)
        assertTrue(b[0].r > 0.1f)
        assertNotNull(b[0])
        assertTrue(RedactLogic.boxesFor(ws, listOf(0), 0, 10).isEmpty())
    }
}
