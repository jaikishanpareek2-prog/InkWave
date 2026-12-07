package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IdPhotoLogicTest {
    @Test fun pixelsAt300Dpi() {
        assertEquals(413, IdPhoto.px(35f))
        assertEquals(531, IdPhoto.px(45f))
        assertEquals(602, IdPhoto.px(51f))
    }

    @Test fun smoothstepEnds() {
        assertEquals(0f, Matte.smoothstep(0.2f, 0.6f, 0.1f), 1e-6f)
        assertEquals(1f, Matte.smoothstep(0.2f, 0.6f, 0.9f), 1e-6f)
        assertEquals(0.5f, Matte.smoothstep(0.2f, 0.6f, 0.4f), 1e-6f)
    }

    @Test fun upscaleKeepsConstantAndRange() {
        val src = floatArrayOf(0f, 1f, 0f, 1f)
        val up = Matte.upscale(src, 2, 2, 8, 8)
        assertEquals(64, up.size)
        assertTrue(up.all { it in 0f..1f })
        assertEquals(0f, up[0], 1e-6f)
        assertEquals(1f, up[7], 1e-6f)
        val flat = Matte.upscale(FloatArray(9) { 0.5f }, 3, 3, 10, 7)
        assertTrue(flat.all { Math.abs(it - 0.5f) < 1e-5f })
    }

    @Test fun boxFilterAveragesAndHandlesBorders() {
        val w = 5
        val h = 3
        val src = FloatArray(w * h) { 1f }
        val out = Matte.box(src, w, h, 1)
        assertTrue(out.all { Math.abs(it - 1f) < 1e-5f })
        val one = FloatArray(w * h)
        one[1 * w + 2] = 9f
        val o2 = Matte.box(one, w, h, 1)
        assertEquals(1f, o2[1 * w + 2], 1e-5f)
        assertEquals(1.5f, o2[0 * w + 1], 1e-5f)
        assertEquals(0f, o2[1 * w + 4], 1e-5f)
    }

    @Test fun guidedFilterSharpensTheEdge() {
        val w = 40
        val h = 10
        val guide = FloatArray(w * h) { if (it % w >= 20) 1f else 0f }
        val p = FloatArray(w * h) { ((it % w - 15) / 10f).coerceIn(0f, 1f) }
        val out = Matte.guided(guide, p, w, h, 6, 1e-3f)
        val left = 5 * w + 17
        val right = 5 * w + 22
        assertTrue(out[left] < p[left])
        assertTrue(out[right] > p[right])
        assertTrue(out[5 * w + 2] < 0.05f)
        assertTrue(out[5 * w + 37] > 0.95f)
    }

    @Test fun composeBlendsOverBackground() {
        val px = intArrayOf(0xFF000000.toInt(), 0xFF000000.toInt(), 0xFF000000.toInt())
        val out = Matte.compose(px, floatArrayOf(1f, 0f, 0.5f), 0xFFFFFF)
        assertEquals(0xFF000000.toInt(), out[0])
        assertEquals(0xFFFFFFFF.toInt(), out[1])
        assertEquals(0xFF808080.toInt(), out[2])
    }

    @Test fun edgeSliderMovesTheCut() {
        val p = floatArrayOf(0.5f)
        assertTrue(Matte.alpha(p, 0f)[0] > Matte.alpha(p, 1f)[0])
    }

    @Test fun cropCoversPictureAtZoomOne() {
        val r = IdCrop.rect(1000, 1000, 0.5f, 1f, 0f, 0f)
        assertEquals(1000f, r[3] - r[1], 1e-3f)
        assertEquals(500f, r[2] - r[0], 1e-3f)
        assertEquals(500f, (r[0] + r[2]) / 2f, 1e-3f)
    }

    @Test fun cropZoomAndPan() {
        val a = IdCrop.rect(1000, 1000, 1f, 2f, 0f, 0f)
        assertEquals(500f, a[2] - a[0], 1e-3f)
        // Moving the picture right shows more of its left side.
        val b = IdCrop.rect(1000, 1000, 1f, 2f, 0.25f, 0f)
        assertTrue(b[0] < a[0])
    }

    @Test fun sheetFitsPhotos() {
        val p = IdSheet.plan(100f, 150f, 35f, 45f)
        assertEquals(6, p.count)
        val a4 = IdSheet.plan(210f, 297f, 35f, 45f)
        assertEquals(30, a4.count)
        assertTrue(a4.x0 >= 5f && a4.y0 >= 5f)
        val none = IdSheet.plan(100f, 150f, 120f, 160f)
        assertEquals(0, none.count)
    }

    @Test fun jfifDensityIsWritten() {
        val b = ByteArray(30)
        b[0] = 0xFF.toByte(); b[1] = 0xD8.toByte(); b[2] = 0xFF.toByte(); b[3] = 0xE0.toByte()
        b[6] = 'J'.code.toByte(); b[7] = 'F'.code.toByte(); b[8] = 'I'.code.toByte(); b[9] = 'F'.code.toByte()
        val o = Jfif.setDpi(b, 300)
        assertEquals(1, o[13].toInt())
        assertEquals(300, ((o[14].toInt() and 255) shl 8) or (o[15].toInt() and 255))
        assertEquals(300, ((o[16].toInt() and 255) shl 8) or (o[17].toInt() and 255))
        val notJpeg = ByteArray(30)
        assertEquals(0, Jfif.setDpi(notJpeg, 300)[13].toInt())
    }
}
