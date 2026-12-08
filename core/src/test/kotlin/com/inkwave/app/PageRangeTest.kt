package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageRangeTest {
    @Test fun emptyIsAll() {
        assertEquals(setOf(0, 1, 2), PageRange.parse("", 3))
        assertEquals(setOf(0, 1, 2), PageRange.parse("  ", 3))
    }

    @Test fun rangesAndSingles() {
        assertEquals(setOf(0, 1, 2, 4), PageRange.parse("1-3, 5", 10))
        assertEquals(setOf(7, 8, 9), PageRange.parse("8-", 10))
        assertEquals(setOf(0, 1), PageRange.parse("-2", 10))
        assertEquals(setOf(0, 1, 2), PageRange.parse("1-99", 3))
        assertEquals(setOf(1), PageRange.parse("2;2", 5))
        assertTrue(PageRange.parse("9", 3)!!.isEmpty())
    }

    @Test fun invalid() {
        assertNull(PageRange.parse("abc", 5))
        assertNull(PageRange.parse("3-1", 5))
        assertNull(PageRange.parse("-", 5))
        assertNull(PageRange.parse("0", 5))
        assertFalse(PageRange.valid("1-x"))
        assertTrue(PageRange.valid("2-4,7"))
    }

    @Test fun parity() {
        assertTrue(PageRange.includes("", PageRange.ODD, 0, 5))
        assertFalse(PageRange.includes("", PageRange.ODD, 1, 5))
        assertTrue(PageRange.includes("", PageRange.EVEN, 1, 5))
        assertTrue(PageRange.includes("2-4", PageRange.ALL, 3, 6))
        assertFalse(PageRange.includes("2-4", PageRange.ALL, 4, 6))
        assertFalse(PageRange.includes("2-4", PageRange.EVEN, 2, 6))
        assertFalse(PageRange.includes("zz", PageRange.ALL, 0, 6))
    }

    @Test fun expandTokens() {
        assertEquals("Page 3 of 12 on 2026-12-08", PageRange.expand("Page {page} of {total} on {date}", 3, 12, "2026-12-08"))
        assertEquals("no tokens", PageRange.expand("no tokens", 1, 1, "x"))
    }
}
