package com.inkwave.desktop

import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.File
import java.util.Random

class MoreOpsTest {
    private fun tmp(ext: String = ".pdf"): File = File.createTempFile("ink_m", ext).also { it.deleteOnExit() }

    private fun textPdf(pages: Int, text: String = "Hello"): File {
        val f = tmp()
        PDDocument().use { d ->
            repeat(pages) {
                val p = PDPage(PDRectangle.A4); d.addPage(p)
                PDPageContentStream(d, p).use { cs ->
                    cs.beginText(); cs.setFont(PDType1Font(Standard14Fonts.FontName.HELVETICA), 12f); cs.newLineAtOffset(50f, 700f); cs.showText("$text $it"); cs.endText()
                }
            }
            d.save(f)
        }
        return f
    }

    private fun imagePdf(): File {
        val f = tmp()
        val bi = BufferedImage(1800, 1800, BufferedImage.TYPE_INT_RGB)
        val r = Random(1)
        for (y in 0 until 1800) for (x in 0 until 1800) bi.setRGB(x, y, r.nextInt(0xFFFFFF))
        PDDocument().use { d ->
            val p = PDPage(PDRectangle.A4); d.addPage(p)
            val img = LosslessFactory.createFromImage(d, bi)
            PDPageContentStream(d, p).use { cs -> cs.drawImage(img, 20f, 100f, 500f, 500f) }
            d.save(f)
        }
        return f
    }

    @Test fun protectThenUnlock() {
        val src = textPdf(1)
        val locked = tmp()
        SafeOps.protect(src, locked, "secret", allowPrint = true, allowCopy = false)
        assertTrue(SafeOps.isLocked(locked))
        val open = tmp()
        try { SafeOps.unlock(locked, open, "wrong"); fail() } catch (e: InvalidPasswordException) { }
        SafeOps.unlock(locked, open, "secret")
        assertFalse(SafeOps.isLocked(open))
        assertEquals(1, PdfOps.pageCount(open))
    }

    @Test fun detailsCanBeSetAndWiped() {
        val src = textPdf(1)
        val a = tmp()
        SafeOps.saveDetails(src, a, "My title", "Me", "", "x, y", false)
        assertEquals("My title", SafeOps.details(a).title)
        val b = tmp()
        SafeOps.saveDetails(a, b, "", "", "", "", true)
        val d = SafeOps.details(b)
        assertEquals("", d.title); assertEquals("", d.author)
    }

    @Test fun pageSizeMakesA5() {
        val src = textPdf(2)
        val out = tmp()
        SizeOps.pageSize(src, out, 420f, 595f, 10f)
        Loader.loadPDF(out).use { d ->
            assertEquals(2, d.numberOfPages)
            assertEquals(420f, d.getPage(0).mediaBox.width, 0.5f)
        }
    }

    @Test fun nUpMakesFewerSheets() {
        val src = textPdf(5)
        val out = tmp()
        SizeOps.nUp(src, out, 2, 2)
        assertEquals(2, PdfOps.pageCount(out))
    }

    @Test fun compressMakesImagesSmaller() {
        val src = imagePdf()
        val out = tmp()
        val after = SizeOps.compress(src, out, SizeOps.MEDIUM)
        assertTrue("before ${src.length()} after $after", after < src.length() / 2)
        assertEquals(1, PdfOps.pageCount(out))
    }

    @Test fun textAndPictures() {
        val t = tmp(".txt")
        assertTrue(ContentOps.extractText(textPdf(2, "Words here"), t) > 0)
        assertTrue(t.readText().contains("Words here"))
        val z = tmp(".zip")
        assertEquals(1, ContentOps.extractPictures(imagePdf(), z))
    }

    @Test fun attachmentsRoundTrip() {
        val src = textPdf(1)
        val data = tmp(".txt"); data.writeText("attached text")
        val out = tmp()
        ContentOps.addAttachments(src, out, listOf(data))
        val l = ContentOps.listAttachments(out)
        assertEquals(1, l.size)
        val z = tmp(".zip")
        assertEquals(1, ContentOps.saveAttachments(out, z))
        java.util.zip.ZipFile(z).use { zf -> assertEquals("attached text", zf.getInputStream(zf.entries().nextElement()).readBytes().toString(Charsets.UTF_8)) }
    }
}
