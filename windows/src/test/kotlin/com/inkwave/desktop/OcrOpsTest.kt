package com.inkwave.desktop

import com.inkwave.app.DocFields
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage

class OcrOpsTest {
    @Test fun readsPrintedText() {
        val img = BufferedImage(900, 220, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = Color.WHITE; g.fillRect(0, 0, 900, 220); g.color = Color.BLACK
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.font = Font("SansSerif", Font.PLAIN, 64); g.drawString("Hello InkWave 2026", 30, 130); g.dispose()
        val t = OcrOps.read(img, "eng")
        assertTrue("got: $t", t.contains("Hello") && t.contains("2026"))
    }

    @Test fun baseLanguagesInstalled() {
        OcrOps.ensureBase()
        assertTrue(OcrOps.installedCodes().containsAll(listOf("eng", "rus")))
    }

    @Test fun vcardEscapes() {
        val c = DocFields.Card("Ann Lee", "A; B", "CEO", listOf("+1 555 0100"), listOf("a@b.com"), listOf("b.com"), "1 Main St, Town")
        val v = OcrOps.vcard(c)
        assertTrue(v.startsWith("BEGIN:VCARD") && v.contains("ORG:A\\; B") && v.contains("ADR:;;1 Main St\\, Town"))
    }
}
