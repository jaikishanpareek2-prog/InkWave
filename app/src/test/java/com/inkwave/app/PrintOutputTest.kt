package com.inkwave.app

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Tests the printed result itself: the page count and which pages are inside the generated PDF. */
class PrintOutputTest {
    // Page i (0 based) is 100 + i points wide, so each page can be recognised in the output.
    private fun pdf(pages: Int): ByteArray {
        PDDocument().use { doc ->
            for (i in 0 until pages) doc.addPage(PDPage(PDRectangle((100 + i).toFloat(), 200f)))
            val out = ByteArrayOutputStream()
            doc.save(out)
            return out.toByteArray()
        }
    }

    private fun print(source: ByteArray, starts: IntArray, ends: IntArray, allRequested: Boolean = false, pageCount: Int = -1): List<Int>? {
        val count = if (pageCount != -1) pageCount else PdfPageSubset.pageCount(ByteArrayInputStream(source))
        val plan = PrintPageSelection.plan(starts, ends, allRequested, count)
        val out = ByteArrayOutputStream()
        when (plan) {
            is PrintPageSelection.Plan.Fail -> return null
            is PrintPageSelection.Plan.WholeDocument -> out.write(source)
            is PrintPageSelection.Plan.Subset -> PdfPageSubset.extract(ByteArrayInputStream(source), plan.pages, out)
        }
        return PDDocument.load(ByteArrayInputStream(out.toByteArray())).use { d ->
            (0 until d.numberOfPages).map { d.getPage(it).mediaBox.width.toInt() - 100 }
        }
    }

    private val ten = pdf(10)

    @Test fun allPagesPrintsEverything() = assertEquals((0..9).toList(), print(ten, intArrayOf(0), intArrayOf(Int.MAX_VALUE), allRequested = true))
    @Test fun onePage() = assertEquals(listOf(4), print(ten, intArrayOf(4), intArrayOf(4)))
    @Test fun aRange() = assertEquals(listOf(2, 3, 4), print(ten, intArrayOf(2), intArrayOf(4)))
    @Test fun multipleSeparateRanges() = assertEquals(listOf(0, 1, 5, 8, 9), print(ten, intArrayOf(0, 5, 8), intArrayOf(1, 5, 9)))
    @Test fun firstAndLastPages() = assertEquals(listOf(0, 9), print(ten, intArrayOf(0, 9), intArrayOf(0, 9)))
    @Test fun overlappingRangesAreMergedWithoutRepeats() = assertEquals(listOf(1, 2, 3, 4, 5), print(ten, intArrayOf(1, 3), intArrayOf(3, 5)))
    @Test fun pageOrderIsPreserved() = assertEquals(listOf(1, 6, 7), print(ten, intArrayOf(1, 6), intArrayOf(1, 7)))
    @Test fun rangeCoveringEverythingPrintsTheWholeDocument() = assertEquals((0..9).toList(), print(ten, intArrayOf(0), intArrayOf(9)))
    @Test fun endBeyondTheLastPageIsClamped() = assertEquals(listOf(8, 9), print(ten, intArrayOf(8), intArrayOf(500)))
    @Test fun invalidRangesPrintNothingInsteadOfTheWholeDocument() = assertEquals(null, print(ten, intArrayOf(20, -1), intArrayOf(30, -1)))
    @Test fun emptySelectionPrintsNothing() = assertEquals(null, print(ten, intArrayOf(), intArrayOf()))

    @Test fun unknownPageCountWithSpecificPagesFailsInsteadOfPrintingEverything() {
        val plan = PrintPageSelection.plan(intArrayOf(2), intArrayOf(3), false, -1)
        assertTrue(plan is PrintPageSelection.Plan.Fail)
    }

    @Test fun unknownPageCountWithExplicitAllPagesPrintsTheWholeDocument() {
        val plan = PrintPageSelection.plan(intArrayOf(0), intArrayOf(Int.MAX_VALUE), true, -1)
        assertTrue(plan is PrintPageSelection.Plan.WholeDocument)
    }

    @Test fun emptyPdfCannotBeSubset() {
        val empty = pdf(0)
        assertEquals(0, PdfPageSubset.pageCount(ByteArrayInputStream(empty)))
        assertTrue(PrintPageSelection.plan(intArrayOf(0), intArrayOf(0), false, 0) is PrintPageSelection.Plan.Fail)
    }

    @Test fun corruptedPdfFailsWithAnErrorNotAnEmptyPrint() {
        val garbage = ByteArray(300) { (it * 7).toByte() }
        try {
            PdfPageSubset.pageCount(ByteArrayInputStream(garbage))
            fail("A corrupted PDF must not report a page count")
        } catch (e: IOException) {
            // expected
        }
        try {
            PdfPageSubset.extract(ByteArrayInputStream(garbage), listOf(0), ByteArrayOutputStream())
            fail("A corrupted PDF must not be written")
        } catch (e: IOException) {
            // expected
        }
    }

    @Test fun subsetNeverChangesTheOriginalBytes() {
        val before = ten.copyOf()
        PdfPageSubset.extract(ByteArrayInputStream(ten), listOf(3, 4), ByteArrayOutputStream())
        assertTrue(before.contentEquals(ten))
    }

    @Test fun pagesThatDoNotExistAreRejected() {
        try {
            PdfPageSubset.extract(ByteArrayInputStream(ten), listOf(12), ByteArrayOutputStream())
            fail("Missing pages must be rejected")
        } catch (e: IllegalArgumentException) {
            // expected
        }
    }
}
