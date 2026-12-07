package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportBudgetTest {
    @Test fun bigFreeSpaceKeepsFullSize() {
        assertEquals(1800, ImportBudget.chooseSide(100, 10_000_000, 5_000_000_000L))
    }

    @Test fun tightSpaceUsesSmallerPictures() {
        val need1800 = ImportBudget.needed(500, 0, 1800)
        val s = ImportBudget.chooseSide(500, 0, need1800 - 1)
        assertTrue(s == 1200 || s == 800)
    }

    @Test fun noSpaceAtAll() {
        assertEquals(0, ImportBudget.chooseSide(500, 0, 10_000_000))
    }

    @Test fun neededGrowsWithPagesAndOriginal() {
        assertTrue(ImportBudget.needed(200, 0, 1800) > ImportBudget.needed(100, 0, 1800))
        assertTrue(ImportBudget.needed(10, 5_000_000, 1800) > ImportBudget.needed(10, 0, 1800))
    }

    @Test fun mbRoundsUp() {
        assertEquals(1, ImportBudget.mb(1))
        assertEquals(2, ImportBudget.mb(1024 * 1024 + 1))
    }
}
