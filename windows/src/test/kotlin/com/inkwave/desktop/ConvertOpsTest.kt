package com.inkwave.desktop

import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

class ConvertOpsTest {
    private fun tmp(e: String) = File.createTempFile("ink_v", ".$e").also { it.deleteOnExit() }

    /** A page with a heading, a paragraph and a small table, plus an empty page. */
    private fun pdf(): File {
        val f = tmp("pdf")
        PDDocument().use { d ->
            val p = PDPage(); d.addPage(p); d.addPage(PDPage())
            val bold = PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD)
            val reg = PDType1Font(Standard14Fonts.FontName.HELVETICA)
            PDPageContentStream(d, p).use { cs ->
                fun line(t: String, x: Float, y: Float, font: PDType1Font, s: Float) { cs.beginText(); cs.setFont(font, s); cs.newLineAtOffset(x, y); cs.showText(t); cs.endText() }
                line("Quarterly report", 60f, 760f, bold, 24f)
                line("This paragraph explains the numbers in the table below in plain words.", 60f, 720f, reg, 11f)
                val rows = listOf(listOf("Item", "Qty", "Price"), listOf("Apples", "10", "2.50"), listOf("Pears", "4", "3.10"), listOf("Plums", "7", "1.90"))
                for ((i, r) in rows.withIndex()) for ((j, c) in r.withIndex()) line(c, 60f + j * 150f, 650f - i * 20f, reg, 11f)
            }
            d.save(f)
        }
        return f
    }

    private fun entries(f: File) = ZipFile(f).use { z -> z.entries().asSequence().map { it.name }.toList() }

    @Test fun wordHasTextAndScanPicture() {
        val out = tmp("docx")
        val r = ConvertOps.toWord(pdf(), out)
        assertEquals(2, r.pages); assertEquals(1, r.scanned)
        ZipFile(out).use { z -> assertTrue(z.getInputStream(z.getEntry("word/document.xml")).readBytes().toString(Charsets.UTF_8).contains("Quarterly report")) }
        assertTrue(entries(out).any { it.startsWith("word/media/") })
    }

    @Test fun excelFindsTable() {
        val out = tmp("xlsx")
        val r = ConvertOps.toExcel(pdf(), out)
        assertTrue(r.tables >= 1); assertEquals(1, r.scanned)
        assertTrue(entries(out).any { it.contains("sheet1") })
    }

    @Test fun powerPointMakesSlides() {
        val out = tmp("pptx")
        val r = ConvertOps.toPowerPoint(pdf(), out)
        assertEquals(2, r.pages)
        assertTrue(entries(out).contains("ppt/slides/slide2.xml"))
    }

    @Test fun webAddresses() {
        assertEquals("https://example.com", WebOps.cleanUrl("example.com"))
        assertEquals("http://a.org/x?y=1", WebOps.cleanUrl(" http://a.org/x?y=1 "))
        assertNull(WebOps.cleanUrl("javascript:alert(1)"))
        assertNull(WebOps.cleanUrl("file:///c:/secret.txt"))
        assertNull(WebOps.cleanUrl("two words.com"))
        assertNull(WebOps.cleanUrl("nodots"))
        val c = WebOps.command(File("msedge.exe"), "https://a.org", File("o.pdf"), File("p"))
        assertTrue(c.any { it.startsWith("--print-to-pdf=") } && c.last() == "https://a.org")
    }
}
