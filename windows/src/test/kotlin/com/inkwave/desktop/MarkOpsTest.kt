package com.inkwave.desktop

import com.inkwave.app.RedactLogic
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.apache.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MarkOpsTest {
    private fun tmp() = File.createTempFile("ink_m", ".pdf").also { it.deleteOnExit() }
    private fun pdf(text: String, rot: Int = 0): File {
        val f = tmp()
        PDDocument().use { d ->
            val p = PDPage(); p.rotation = rot; d.addPage(p)
            PDPageContentStream(d, p).use { cs ->
                cs.beginText(); cs.setFont(PDType1Font(Standard14Fonts.FontName.HELVETICA), 14f); cs.newLineAtOffset(60f, 700f); cs.showText(text); cs.endText()
            }
            d.save(f)
        }
        return f
    }

    @Test fun marksAreSaved() {
        for (rot in listOf(0, 90, 180, 270)) {
            val f = pdf("hello", rot)
            val out = tmp()
            val sig = MarkOps.signatureImage(listOf(listOf(0f to 0f, 40f to 20f, 80f to 0f)))!!
            MarkOps.apply(f, out, listOf(
                MarkOps.Mark(0, MarkOps.HIGHLIGHT, RedactLogic.Box(0.1f, 0.1f, 0.5f, 0.15f)),
                MarkOps.Mark(0, MarkOps.BOX, RedactLogic.Box(0.1f, 0.2f, 0.5f, 0.3f)),
                MarkOps.Mark(0, MarkOps.TEXT, RedactLogic.Box(0.1f, 0.4f, 0.6f, 0.45f), "Approved"),
                MarkOps.Mark(0, MarkOps.SIGN, RedactLogic.Box(0.5f, 0.8f, 0.9f, 0.9f), image = sig)))
            Loader.loadPDF(out).use { d ->
                assertEquals(rot, d.getPage(0).rotation)
                if (rot == 0) assertTrue(PDFTextStripper().getText(d).contains("Approved"))
            }
        }
    }

    @Test fun redactionRemovesText() {
        val f = pdf("Write to jai@example.com now")
        val found = MarkOps.findPrivate(f, setOf(RedactLogic.Kind.EMAIL), emptyList())
        assertEquals(setOf(0), found.keys)
        val out = tmp()
        MarkOps.redact(f, out, found, 100)
        Loader.loadPDF(out).use { d ->
            assertEquals(1, d.numberOfPages)
            val t = PDFTextStripper().getText(d)
            assertFalse(t.contains("example.com"))
            assertFalse(t.contains("Write"))
        }
    }

    @Test fun batchRunsAndSkipsBadFiles() {
        val good = pdf("Batch")
        val bad = tmp().also { it.writeText("not a pdf") }
        val dir = File(System.getProperty("java.io.tmpdir"), "ink_batch_" + System.nanoTime()).also { it.mkdirs() }
        val res = ArrayList<Pair<String, String?>>()
        BatchOps.run(listOf(bad, good), dir, BatchOps.Steps(fix = true, compress = 0, numbers = true, watermark = "Draft")) { f, e -> res.add(f.name to e) }
        assertTrue(res[0].second != null)
        assertEquals(null, res[1].second)
        assertEquals(1, dir.listFiles()!!.size)
        assertEquals(1, PdfOps.pageCount(dir.listFiles()!![0]))
    }
}
