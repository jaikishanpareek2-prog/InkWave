package com.inkwave.desktop

import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

class PdfOpsTest {
    private fun makePdf(pages: Int): File {
        val f = File.createTempFile("ink_test", ".pdf")
        f.deleteOnExit()
        PDDocument().use { d ->
            repeat(pages) { d.addPage(PDPage()) }
            d.save(f)
        }
        return f
    }

    @Test fun mergeKeepsAllPagesInOrder() {
        val a = makePdf(2)
        val b = makePdf(3)
        val out = File.createTempFile("ink_merged", ".pdf")
        out.deleteOnExit()
        PdfOps.merge(listOf(a, b), out)
        assertEquals(5, PdfOps.pageCount(out))
    }

    @Test fun splitEveryNMakesZip() {
        val src = makePdf(7)
        val zip = File.createTempFile("ink_split", ".zip")
        zip.deleteOnExit()
        assertEquals(3, PdfOps.splitToZip(src, zip, "doc", 3, false))
        ZipFile(zip).use { z ->
            assertEquals(3, z.size())
        }
    }

    @Test fun splitWithoutBookmarksCutsNothing() {
        val src = makePdf(4)
        val zip = File.createTempFile("ink_split2", ".zip")
        zip.deleteOnExit()
        assertEquals(0, PdfOps.splitToZip(src, zip, "doc", null, true))
    }
}
