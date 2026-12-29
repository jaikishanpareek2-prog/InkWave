package com.inkwave.desktop

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

class ExtraOpsTest {
    private fun tmp(e: String) = File.createTempFile("ink_x", ".$e").also { it.deleteOnExit() }

    private fun qr(text: String): BufferedImage {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 240, 240)
        val b = BufferedImage(300, 300, BufferedImage.TYPE_INT_RGB)
        val g = b.createGraphics(); g.color = Color.WHITE; g.fillRect(0, 0, 300, 300); g.dispose()
        for (y in 0 until 240) for (x in 0 until 240) if (m.get(x, y)) b.setRGB(x + 30, y + 30, 0)
        return b
    }

    @Test fun readsQrFromPictureAndPdf() {
        val png = tmp("png"); ImageIO.write(qr("https://example.com/a"), "png", png)
        val r = ScanOps.scanFile(png)
        assertEquals(1, r.size)
        assertEquals("https://example.com/a", r[0].second.info.main)
        val pdf = tmp("pdf")
        PicOps.photosToPdf(listOf(png), pdf, 1)
        assertEquals(1, ScanOps.scanFile(pdf).size)
    }

    @Test fun shadowsOutBrightensUnevenPaper() {
        val b = BufferedImage(200, 200, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until 200) for (x in 0 until 200) { val v = 120 + x / 2; b.setRGB(x, y, (v shl 16) or (v shl 8) or v) }
        val o = ImageFilters.shadowsOut(b)
        val left = o.getRGB(10, 100) and 255; val right = o.getRGB(190, 100) and 255
        assertTrue(left > 200 && right > 200)
    }

    @Test fun findsSkew() {
        val b = BufferedImage(600, 800, BufferedImage.TYPE_INT_RGB)
        val g = b.createGraphics(); g.color = Color.WHITE; g.fillRect(0, 0, 600, 800); g.color = Color.BLACK
        for (i in 0 until 20) g.fillRect(60, 80 + i * 32, 480, 8)
        g.dispose()
        val tilted = ImageFilters.rotate(b, -3f)
        val a = ImageFilters.skewAngle(tilted)
        assertTrue("angle $a", Math.abs(a - 3f) < 1f)
        assertEquals(0f, ImageFilters.skewAngle(b), 0.3f)
    }

    @Test fun enhanceSavesSamePageCount() {
        val src = tmp("pdf")
        PDDocument().use { d -> val p = PDPage(); d.addPage(p); d.addPage(PDPage()); PDPageContentStream(d, p).use { cs -> cs.beginText(); cs.setFont(PDType1Font(Standard14Fonts.FontName.HELVETICA), 20f); cs.newLineAtOffset(60f, 700f); cs.showText("Scan text"); cs.endText() }; d.save(src) }
        val out = tmp("pdf")
        ScanOps.enhance(src, out, ImageFilters.DOCUMENT, true, 80)
        assertEquals(2, PdfOps.pageCount(out))
    }

    @Test fun translateJson() {
        assertEquals("Привет \"мир\"\nok", VoiceOps.readTranslated("{\"translatedText\":\"\\u041f\\u0440\\u0438\\u0432\\u0435\\u0442 \\\"мир\\\"\\nok\"}"))
        val body = VoiceOps.requestBody("a \"b\"\nc", "en", "ru", "k")
        assertTrue(body.contains("a \\\"b\\\"\\nc") && body.contains("api_key"))
    }

    @Test fun speechScriptKeepsTextOutOfCommand() {
        val s = VoiceOps.script(File("C:/t/it's.txt"), 9, "ru", File("C:/o/x.wav"))
        assertTrue(!s.contains("it") || !s.contains("t/it's") ); assertTrue(s.contains("INKWAVE_TEXT") && s.contains("INKWAVE_WAV") && !s.contains("C:/") && s.contains("Rate = 5") && s.contains("'ru'") && s.contains("SetOutputToWaveFile"))
    }

    @Test fun cloudStartAddress() {
        assertEquals("https://cloud.example.com/remote.php/dav/files/ann/", CloudOps.start("https://cloud.example.com", "ann"))
        assertEquals("https://dav.example.com/files/", CloudOps.start("https://dav.example.com/files", "ann"))
    }
}
