package com.inkwave.app

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfImportTest {
    @Test fun longerSideBecomesTheTargetAndRatioIsKept() {
        assertArrayEquals(intArrayOf(1272, 1800), PdfImport.pixelSize(595, 842, 1800))
        assertArrayEquals(intArrayOf(1800, 1272), PdfImport.pixelSize(842, 595, 1800))
    }

    @Test fun brokenPageSizeStillGivesAUsableSize() {
        val s = PdfImport.pixelSize(0, 0, 1000)
        assertTrue(s[0] > 0 && s[1] == 1000)
    }

    @Test fun metaTextHasNameTimeAndPagesOnSeparateLines() {
        assertEquals("Invoice\n5\n3\n", PdfImport.metaText("Invoice", 5L, 3))
    }

    @Test fun metaNameCannotBreakTheLineFormat() {
        val lines = PdfImport.metaText("A\nB\r\nC", 7L, 2).split("\n")
        assertEquals("A B  C", lines[0])
        assertEquals("7", lines[1])
        assertEquals("2", lines[2])
        assertEquals("Document\n7\n1\n", PdfImport.metaText("  ", 7L, 1))
    }
}
