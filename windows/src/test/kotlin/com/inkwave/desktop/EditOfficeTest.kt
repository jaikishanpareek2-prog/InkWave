package com.inkwave.desktop

import com.inkwave.app.XlsxWriter
import com.inkwave.app.DocxWriter
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.apache.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream

class EditOfficeTest {
    private fun tmp(e: String) = File.createTempFile("ink_e", ".$e").also { it.deleteOnExit() }
    private fun pdf(): File {
        val f = tmp("pdf")
        PDDocument().use { d ->
            val p = PDPage(); d.addPage(p)
            PDPageContentStream(d, p).use { cs -> cs.beginText(); cs.setFont(PDType1Font(Standard14Fonts.FontName.HELVETICA), 14f); cs.newLineAtOffset(60f, 700f); cs.showText("Old sentence here"); cs.endText() }
            d.save(f)
        }
        return f
    }

    @Test fun editsReplaceAndAdd() {
        val f = pdf()
        val b = EditOps.blocks(f, 0)
        assertEquals(1, b.size)
        assertEquals("Old sentence here", b[0].text)
        val out = tmp("pdf")
        EditOps.apply(f, out, listOf(
            EditOps.Edit(EditOps.REPLACE, 0, b[0].box, "New sentence", b[0].size, false),
            EditOps.Edit(EditOps.ADD, 0, com.inkwave.app.RedactLogic.Box(0.1f, 0.5f, 0.6f, 0.55f), "Added line", 12f)))
        Loader.loadPDF(out).use { d -> val t = PDFTextStripper().getText(d); assertTrue(t.contains("New sentence")); assertTrue(t.contains("Added line")) }
    }

    @Test fun docxToPdf() {
        val d = tmp("docx")
        FileOutputStream(d).use { DocxWriter.write(listOf(
            DocxWriter.Block.Para(listOf(DocxWriter.Run("Big title")), 1),
            DocxWriter.Block.Para(listOf(DocxWriter.Run("Plain paragraph of words that should appear in the result."))),
        ), it) }
        val blocks = OfficeOps.readDocx(d)
        assertTrue(blocks.any { it is OfficeOps.Block.Para && it.heading == 1 })
        val out = tmp("pdf")
        OfficeOps.docxToPdf(d, out)
        Loader.loadPDF(out).use { p -> val t = PDFTextStripper().getText(p); assertTrue(t.contains("Big title")); assertTrue(t.contains("Plain paragraph")) }
    }

    @Test fun xlsxToPdf() {
        val x = tmp("xlsx")
        FileOutputStream(x).use { XlsxWriter.write(listOf(XlsxWriter.Sheet("Prices", listOf(listOf("Item", "Cost"), listOf("Tea", "12.5"), listOf("Milk", "3")))), it) }
        val sheets = OfficeOps.readXlsx(x)
        assertEquals("Prices", sheets[0].name)
        assertEquals("12.5", sheets[0].rows[1][1])
        val out = tmp("pdf")
        OfficeOps.xlsxToPdf(x, out)
        Loader.loadPDF(out).use { p -> val t = PDFTextStripper().getText(p); assertTrue(t.contains("Milk")); assertTrue(t.contains("Prices")) }
    }
}
