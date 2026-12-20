package com.inkwave.desktop

import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.apache.pdfbox.pdmodel.PDResources
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm
import org.apache.pdfbox.pdmodel.interactive.form.PDTextField
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

class PicOpsTest {
    private fun tmp(ext: String) = File.createTempFile("ink_p", ".$ext").also { it.deleteOnExit() }

    private fun img(w: Int, h: Int, ext: String): File {
        val b = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = b.createGraphics(); g.color = Color.RED; g.fillRect(0, 0, w, h); g.dispose()
        return tmp(ext).also { ImageIO.write(b, ext, it) }
    }

    @Test fun photosMakePages() {
        val out = tmp("pdf")
        PicOps.photosToPdf(listOf(img(400, 300, "png"), img(300, 500, "jpg")), out, 1)
        Loader.loadPDF(out).use { d ->
            assertEquals(2, d.numberOfPages)
            assertEquals(PDRectangle.A4.height, d.getPage(0).mediaBox.width, 0.5f)
            assertEquals(PDRectangle.A4.width, d.getPage(1).mediaBox.width, 0.5f)
        }
    }

    @Test fun pagesBecomePictures() {
        val src = tmp("pdf")
        PDDocument().use { d -> d.addPage(PDPage()); d.addPage(PDPage()); d.save(src) }
        val dir = File(System.getProperty("java.io.tmpdir"), "ink_pic_" + System.nanoTime()).also { it.mkdirs() }
        val r = PicOps.pdfToImages(src, dir, listOf(0, 1), 72, "png")
        assertEquals(2, r.size)
        assertTrue(ImageIO.read(r[0]).width > 500)
    }

    @Test fun rangeParses() {
        assertEquals(listOf(0, 1, 2, 4), PdfOps.parseRange("1-3,5", 5))
        try { PdfOps.parseRange("9", 5); assertTrue(false) } catch (e: IllegalArgumentException) {}
    }

    @Test fun fillsTextField() {
        val src = tmp("pdf")
        PDDocument().use { d ->
            val p = PDPage(); d.addPage(p)
            val form = PDAcroForm(d); d.documentCatalog.acroForm = form
            val font = PDType1Font(Standard14Fonts.FontName.HELVETICA)
            form.defaultResources = PDResources().also { it.put(org.apache.pdfbox.cos.COSName.getPDFName("Helv"), font) }
            form.defaultAppearance = "/Helv 12 Tf 0 g"
            val f = PDTextField(form); f.partialName = "name"
            val w = f.widgets[0]; w.rectangle = PDRectangle(50f, 700f, 200f, 20f); w.page = p
            p.annotations.add(w); form.fields.add(f)
            d.save(src)
        }
        assertEquals("name", PicOps.fields(src)[0].name)
        val out = tmp("pdf")
        PicOps.fill(src, out, mapOf("name" to "Jai"), false)
        assertEquals("Jai", PicOps.fields(out)[0].value)
    }
}
