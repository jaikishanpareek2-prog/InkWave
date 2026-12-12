package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageCompareLogicTest {
    private val w = PageCompareLogic.W
    private val h = PageCompareLogic.H

    private fun white(): ByteArray = ByteArray(w * h) { 255.toByte() }

    /** A page with 7 text-like bars, the first starting at row [top]. */
    private fun bars(top: Int, cols: IntRange = 10..89): ByteArray {
        val g = white()
        for (k in 0 until 7) {
            val y0 = top + k * 18
            for (y in y0..y0 + 1) for (x in cols) if (y < h) g[y * w + x] = 0
        }
        return g
    }

    @Test fun whitePageIsBlankAtEveryLevel() {
        val p = PageCompareLogic.from(white())
        for (l in 0..2) assertTrue(PageCompareLogic.isBlank(p, l))
    }

    @Test fun fewSpecksStayBlank() {
        val g = white()
        for (i in 0 until 5) g[i * 700] = 0
        assertTrue(PageCompareLogic.isBlank(PageCompareLogic.from(g), PageCompareLogic.NORMAL))
    }

    @Test fun textPageIsNotBlank() {
        val p = PageCompareLogic.from(bars(10))
        for (l in 0..2) assertFalse(PageCompareLogic.isBlank(p, l))
    }

    @Test fun darkPageIsNeverBlankAndNeverCompared() {
        val dark = PageCompareLogic.from(ByteArray(w * h) { 20 })
        assertNull(dark.ink)
        assertFalse(PageCompareLogic.isBlank(dark, PageCompareLogic.LOOSE))
        assertEquals(0.0, PageCompareLogic.similarity(dark, dark), 0.0)
    }

    @Test fun samePageAndShiftedPageAreSimilar() {
        val a = PageCompareLogic.from(bars(10))
        assertEquals(1.0, PageCompareLogic.similarity(a, PageCompareLogic.from(bars(10))), 0.001)
        assertTrue(PageCompareLogic.similarity(a, PageCompareLogic.from(bars(11))) >= 0.97)
    }

    @Test fun differentPagesAreNotSimilar() {
        val a = PageCompareLogic.from(bars(10))
        val b = PageCompareLogic.from(bars(17, 10..60))
        assertTrue(PageCompareLogic.similarity(a, b) < 0.5)
    }

    @Test fun findReportsBlankAndRepeatedPages() {
        val pages = listOf(
            PageCompareLogic.from(bars(10)),
            PageCompareLogic.from(white()),
            PageCompareLogic.from(bars(10)),
            PageCompareLogic.from(bars(17, 10..60))
        )
        val f = PageCompareLogic.find(pages, PageCompareLogic.NORMAL, true, true)
        assertEquals(2, f.size)
        assertEquals(1, f[0].page)
        assertEquals(-1, f[0].dupOf)
        assertEquals(2, f[1].page)
        assertEquals(0, f[1].dupOf)
    }

    @Test fun switchesTurnChecksOff() {
        val pages = listOf(PageCompareLogic.from(bars(10)), PageCompareLogic.from(white()), PageCompareLogic.from(bars(10)))
        assertEquals(1, PageCompareLogic.find(pages, 1, true, false).size)
        assertEquals(1, PageCompareLogic.find(pages, 1, false, true).size)
        assertEquals(0, PageCompareLogic.find(pages, 1, false, false).size)
    }
}
