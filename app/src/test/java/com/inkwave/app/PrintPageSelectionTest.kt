package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrintPageSelectionTest {
    private fun sel(starts: IntArray, ends: IntArray, n: Int) = PrintPageSelection.resolve(starts, ends, n)

    @Test fun onePage() = assertEquals(listOf(2), sel(intArrayOf(2), intArrayOf(2), 10))
    @Test fun oneRange() = assertEquals(listOf(3, 4, 5), sel(intArrayOf(3), intArrayOf(5), 10))
    @Test fun multipleRangesKeepOrder() = assertEquals(listOf(0, 1, 5, 8, 9), sel(intArrayOf(0, 5, 8), intArrayOf(1, 5, 9), 10))
    @Test fun firstAndLast() = assertEquals(listOf(0, 9), sel(intArrayOf(0, 9), intArrayOf(0, 9), 10))
    @Test fun endBeyondCountIsClamped() = assertEquals(listOf(8, 9), sel(intArrayOf(8), intArrayOf(500), 10))
    @Test fun overlapIsDeduplicated() = assertEquals(listOf(1, 2, 3, 4), sel(intArrayOf(1, 3), intArrayOf(3, 4), 10))
    @Test fun invalidRangesAreIgnored() = assertEquals(listOf(4), sel(intArrayOf(-1, 7, 4, 20), intArrayOf(2, 3, 4, 30), 10))
    @Test fun emptyInput() = assertTrue(sel(intArrayOf(), intArrayOf(), 10).isEmpty())
    @Test fun zeroPages() = assertTrue(sel(intArrayOf(0), intArrayOf(0), 0).isEmpty())
    @Test fun wholeDocumentDetected() {
        assertTrue(PrintPageSelection.isWholeDocument(listOf(0, 1, 2), 3))
        assertFalse(PrintPageSelection.isWholeDocument(listOf(0, 2), 3))
        assertFalse(PrintPageSelection.isWholeDocument(listOf(2, 1, 0), 3))
    }
}
