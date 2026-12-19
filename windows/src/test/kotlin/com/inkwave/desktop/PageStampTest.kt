package com.inkwave.desktop

import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PageStampTest {
    private fun makePdf(pages: Int, rotate: Int = 0): File {
        val f = File.createTempFile("ink_t", ".pdf")
        f.deleteOnExit()
        PDDocument().use { d ->
            repeat(pages) { val p = PDPage(); p.rotation = rotate; d.addPage(p) }
            d.save(f)
        }
        return f
    }

    private fun tmp(): File = File.createTempFile("ink_o", ".pdf").also { it.deleteOnExit() }

    private fun text(f: File): String = Loader.loadPDF(f).use { PDFTextStripper().getText(it) }

    @Test fun editKeepsOrderAndRotates() {
        val src = makePdf(4)
        val out = tmp()
        PageOps.edit(src, out, listOf(PageOps.Item(3, 90), PageOps.Item(0), PageOps.Item(3, 180)))
        Loader.loadPDF(out).use { d ->
            assertEquals(3, d.numberOfPages)
            assertEquals(90, d.getPage(0).rotation)
            assertEquals(0, d.getPage(1).rotation)
            assertEquals(180, d.getPage(2).rotation)
        }
    }

    @Test fun cropShrinksTheBox() {
        val src = makePdf(2)
        val out = tmp()
        PageOps.crop(src, out, 10f, 20f, 30f, 40f)
        Loader.loadPDF(out).use { d ->
            val b = d.getPage(0).cropBox
            assertEquals(612f - 40f, b.width, 0.01f)
            assertEquals(792f - 60f, b.height, 0.01f)
        }
    }

    @Test fun pageNumbersAreWritten() {
        val src = makePdf(3)
        val out = tmp()
        StampOps.pageNumbers(src, out, 4, "Page {n} of {total}", 1)
        val t = text(out)
        assertTrue(t.contains("Page 1 of 3"))
        assertTrue(t.contains("Page 3 of 3"))
    }

    @Test fun numbersWorkOnTurnedPages() {
        val src = makePdf(1, 90)
        val out = tmp()
        StampOps.headerFooter(src, out, "Left", "", "", "", "", "Foot {n}")
        val t = text(out)
        assertTrue(t.contains("Left"))
        assertTrue(t.contains("Foot 1"))
    }

    @Test fun watermarkIsWritten() {
        val src = makePdf(2)
        val out = tmp()
        StampOps.watermark(src, out, "DRAFT", 60f, 45f, 0.3f)
        assertTrue(text(out).contains("DRAFT"))
    }
}
