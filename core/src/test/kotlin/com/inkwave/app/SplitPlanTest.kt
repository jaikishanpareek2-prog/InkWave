package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Test

class SplitPlanTest {
    private fun s(p: List<SplitPlan.Part>) = p.joinToString(",") { "${it.from}-${it.to}" }

    @Test fun everyN() {
        assertEquals("0-2,3-5,6-6", s(SplitPlan.everyN(7, 3)))
        assertEquals("0-0", s(SplitPlan.everyN(1, 5)))
        assertEquals("", s(SplitPlan.everyN(0, 5)))
    }

    @Test fun starts() {
        assertEquals("0-3,4-6,7-9", s(SplitPlan.byStarts(10, listOf(4, 7, 4, 99))))
        assertEquals("0-1,2-4", s(SplitPlan.byStarts(5, listOf(2))))
        assertEquals("0-4", s(SplitPlan.byStarts(5, emptyList())))
    }

    @Test fun blanks() {
        assertEquals("0-1,3-3,5-6", s(SplitPlan.atBlanks(7, booleanArrayOf(false, false, true, false, true, false, false))))
        assertEquals("", s(SplitPlan.atBlanks(2, booleanArrayOf(true, true))))
    }

    @Test fun sizeGuess() {
        assertEquals(10, SplitPlan.guessPages(100_000, 100, 10_000))
        assertEquals(1, SplitPlan.guessPages(100_000, 100, 10))
        assertEquals(4, SplitPlan.adjust(10, 25_000, 10_000, 50))
        assertEquals(1, SplitPlan.adjust(1, 50_000, 10_000, 50))
    }

    @Test fun names() {
        assertEquals("doc-part01.pdf", SplitPlan.partName("doc", 0, 9, null))
        assertEquals("doc-02-Chapter_1.pdf", SplitPlan.partName("doc", 1, 9, "Chapter 1"))
    }
}
