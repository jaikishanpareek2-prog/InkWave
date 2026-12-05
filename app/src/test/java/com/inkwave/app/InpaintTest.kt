package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InpaintTest {
    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    private fun red(p: Int) = (p shr 16) and 255

    private fun gradient(w: Int, h: Int) = IntArray(w * h) { val x = it % w; rgb(x * 5, 100, 50) }

    private fun hole(w: Int, h: Int, x0: Int, y0: Int, x1: Int, y1: Int): BooleanArray =
        BooleanArray(w * h) { val x = it % w; val y = it / w; x in x0..x1 && y in y0..y1 }

    @Test fun solidColourStaysExactlyTheSame() {
        val px = IntArray(30 * 30) { rgb(10, 200, 30) }
        val m = hole(30, 30, 10, 10, 18, 18)
        val n = Inpaint.fill(px, 30, 30, m, grain = false)
        assertEquals(81, n)
        for (p in px) assertEquals(rgb(10, 200, 30), p)
    }

    @Test fun smoothGradientIsContinuedCloseToTheTruth() {
        val w = 40; val h = 40
        val px = gradient(w, h)
        val truth = px.copyOf()
        val m = hole(w, h, 15, 15, 24, 24)
        for (i in px.indices) if (m[i]) px[i] = rgb(255, 0, 255)
        Inpaint.fill(px, w, h, m, grain = false)
        for (y in 15..24) for (x in 15..24) {
            val d = Math.abs(red(px[y * w + x]) - red(truth[y * w + x]))
            assertTrue("pixel $x,$y off by $d", d <= 25)
        }
    }

    @Test fun picturePartsOutsideThePaintAreNeverChanged() {
        val w = 40; val h = 30
        val px = gradient(w, h)
        val before = px.copyOf()
        val m = hole(w, h, 5, 5, 12, 12)
        Inpaint.fill(px, w, h, m)
        for (i in px.indices) if (!m[i]) assertEquals(before[i], px[i])
    }

    @Test fun nothingPaintedChangesNothing() {
        val px = gradient(20, 20)
        val before = px.copyOf()
        assertEquals(0, Inpaint.fill(px, 20, 20, BooleanArray(400)))
        assertTrue(before.contentEquals(px))
    }

    @Test fun paintingTheWholePictureIsRefusedQuietly() {
        val px = gradient(10, 10)
        assertEquals(0, Inpaint.fill(px, 10, 10, BooleanArray(100) { true }))
    }

    @Test fun paintAtTheCornerAndEdgeWorks() {
        val w = 25; val h = 25
        val px = gradient(w, h)
        val n = Inpaint.fill(px, w, h, hole(w, h, 0, 0, 4, 4))
        assertEquals(25, n)
        val n2 = Inpaint.fill(px, w, h, hole(w, h, 20, 10, 24, 14))
        assertEquals(25, n2)
    }

    @Test fun growMakesTheAreaBigger() {
        val m = hole(20, 20, 9, 9, 10, 10)
        val g = Inpaint.grow(m, 20, 20, 2)
        assertTrue(g.count { it } > m.count { it })
        assertTrue(g[9 * 20 + 7])
        assertFalse(g[0])
    }

    @Test fun theWorkCanBeStopped() {
        val w = 120; val h = 120
        val px = gradient(w, h)
        var called = 0
        try {
            Inpaint.fill(px, w, h, hole(w, h, 10, 10, 100, 100), stop = { called++; if (called >= 1) throw JobCancelled() })
            assertTrue("should have been stopped", false)
        } catch (e: JobCancelled) {
        }
    }

    @Test fun grainIsRepeatableAndStaysInRange() {
        val w = 60; val h = 60
        val rnd = java.util.Random(5)
        val base = IntArray(w * h) { val v = 120 + rnd.nextInt(30); rgb(v, v, v) }
        val a = base.copyOf(); val b = base.copyOf()
        val m = hole(w, h, 20, 20, 35, 35)
        Inpaint.fill(a, w, h, m); Inpaint.fill(b, w, h, m)
        assertTrue(a.contentEquals(b))
        for (p in a) assertTrue(red(p) in 0..255)
    }
}
