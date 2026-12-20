package com.inkwave.desktop

import com.inkwave.app.OutlineLogic
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CheckOpsTest {
    private fun tmp(): File = File.createTempFile("ink_c", ".pdf").also { it.deleteOnExit() }

    /** null text means a blank page. */
    private fun pdf(vararg pages: String?): File {
        val f = tmp()
        PDDocument().use { d ->
            for (t in pages) {
                val p = PDPage(PDRectangle.A4); d.addPage(p)
                if (t != null) PDPageContentStream(d, p).use { cs ->
                    cs.beginText(); cs.setFont(PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), 40f); cs.newLineAtOffset(60f, 600f); cs.showText(t); cs.endText()
                    if (t == "Two") cs.addRect(300f, 100f, 200f, 300f) else cs.addRect(60f, 300f, 300f, 200f); cs.fill()
                }
            }
            d.save(f)
        }
        return f
    }

    @Test fun findsBlankAndRepeatedPages() {
        val f = pdf("One", null, "One", "Two")
        val found = CheckOps.findBlankAndRepeats(f, 1, true, true)
        assertEquals(listOf(1, 2), found.map { it.page })
        assertEquals(-1, found[0].dupOf)
        assertEquals(0, found[1].dupOf)
    }

    @Test fun removesPages() {
        val f = pdf("A", null, "B")
        val out = tmp()
        CheckOps.removePages(f, out, setOf(1))
        assertEquals(2, PdfOps.pageCount(out))
    }

    @Test fun compareFindsChanges() {
        val a = pdf("alpha beta gamma")
        val b = pdf("alpha delta gamma")
        val r = CheckOps.compare(a, b, false)
        assertTrue(r.changes >= 1)
        assertTrue(r.report.contains("delta"))
    }

    @Test fun bookmarksRoundTrip() {
        val f = pdf("A", "B", "C")
        val out = tmp()
        CheckOps.writeBookmarks(f, out, listOf(OutlineLogic.Entry("Part", 0, 0), OutlineLogic.Entry("Chapter", 1, 1), OutlineLogic.Entry("End", 2, 0)))
        val back = CheckOps.readBookmarks(out)
        assertEquals(listOf("Part", "Chapter", "End"), back.map { it.title })
        assertEquals(listOf(0, 1, 0), back.map { it.level })
        assertEquals(listOf(0, 1, 2), back.map { it.page })
    }

    @Test fun flattenAndFixKeepsPages() {
        val f = pdf("A", "B")
        val out = tmp()
        assertEquals(0, CheckOps.flattenAndFix(f, out, true))
        assertEquals(2, PdfOps.pageCount(out))
    }
}
