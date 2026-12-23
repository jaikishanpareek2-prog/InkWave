package com.inkwave.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color
import java.awt.image.BufferedImage

class PhotoOpsTest {
    private fun flat(w: Int, h: Int, c: Color): BufferedImage = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).also { val g = it.createGraphics(); g.color = c; g.fillRect(0, 0, w, h); g.dispose() }

    @Test fun eraseRemovesMark() {
        val img = flat(400, 300, Color(200, 190, 170))
        val g = img.createGraphics(); g.color = Color.RED; g.fillOval(180, 130, 40, 40); g.dispose()
        val mask = PhotoOps.maskFrom(400, 300, listOf(listOf(0.5f to 0.5f)), 0.15f)
        val out = PhotoOps.erase(img, mask)
        val c = Color(out.getRGB(200, 150))
        assertTrue("centre ${c}", Math.abs(c.red - 200) < 25 && Math.abs(c.green - 190) < 25)
        assertEquals(img.getRGB(10, 10), out.getRGB(10, 10))
    }

    @Test fun idPhotoMakesExactSizeAndFlatBackground() {
        val w = 800; val h = 1000
        val img = flat(w, h, Color(120, 150, 90))
        val g = img.createGraphics()
        g.color = Color(225, 175, 140); g.fillOval(300, 250, 200, 280)       // face
        g.color = Color(40, 60, 120); g.fillRoundRect(150, 560, 500, 440, 160, 160) // shoulders
        g.dispose()
        val out = PhotoOps.idPhoto(img, 35f, 45f, 0xFFFFFF, 1f, 0f, 0f)
        assertEquals(413, out.width); assertEquals(531, out.height)
        val corner = Color(out.getRGB(8, 8))
        assertTrue("corner $corner", corner.red > 235 && corner.green > 235 && corner.blue > 235)
        val face = Color(out.getRGB(out.width / 2, (out.height * 0.42).toInt()))
        assertTrue("face $face", face.red > 150 && face.blue < 200 && !(face.red > 235 && face.green > 235 && face.blue > 235))
    }

    @Test fun sheetFitsCopies() {
        val photo = flat(413, 531, Color.GRAY)
        val s = PhotoOps.sheet(photo, 35f, 45f, 152.4f, 101.6f)
        assertEquals(1800, maxOf(s.width, s.height)); assertEquals(1200, minOf(s.width, s.height))
    }
}
