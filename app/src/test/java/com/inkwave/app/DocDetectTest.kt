package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class DocDetectTest {
    private fun inside(q: Array<DoubleArray>, x: Double, y: Double): Boolean {
        var sign = 0
        for (i in 0 until 4) {
            val a = q[i]
            val b = q[(i + 1) % 4]
            val c = (b[0] - a[0]) * (y - a[1]) - (b[1] - a[1]) * (x - a[0])
            if (c == 0.0) continue
            val s = if (c > 0) 1 else -1
            if (sign == 0) sign = s else if (sign != s) return false
        }
        return true
    }

    private fun synth(w: Int, h: Int, q: Array<DoubleArray>, fg: Int, bg: Int, noise: Int, seed: Long): Gray {
        val r = Random(seed)
        val v = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val base = if (inside(q, x + 0.5, y + 0.5)) fg else bg
            v[y * w + x] = (base + r.nextInt(2 * noise + 1) - noise).coerceIn(0, 255)
        }
        return Gray(w, h, v)
    }

    private val page = arrayOf(doubleArrayOf(30.0, 15.0), doubleArrayOf(130.0, 22.0), doubleArrayOf(140.0, 105.0), doubleArrayOf(22.0, 100.0))

    private fun assertClose(res: DocDetect.Result, w: Int, h: Int, tol: Double) {
        for (i in 0 until 4) {
            val x = res.corners[i * 2] * w
            val y = res.corners[i * 2 + 1] * h
            assertEquals("x$i", page[i][0], x.toDouble(), tol)
            assertEquals("y$i", page[i][1], y.toDouble(), tol)
        }
    }

    @Test fun findsTiltedPageOnDarkTable() {
        val r = DocDetect.find(synth(160, 120, page, 200, 70, 6, 1))
        assertNotNull(r)
        assertClose(r!!, 160, 120, 6.0)
    }

    @Test fun findsLightPageOnLightGreyTable() {
        val r = DocDetect.find(synth(160, 120, page, 220, 170, 6, 2))
        assertNotNull(r)
        assertClose(r!!, 160, 120, 6.0)
    }

    @Test fun findsStraightPage() {
        val q = arrayOf(doubleArrayOf(20.0, 10.0), doubleArrayOf(150.0, 10.0), doubleArrayOf(150.0, 110.0), doubleArrayOf(20.0, 110.0))
        val r = DocDetect.find(synth(160, 120, q, 230, 40, 6, 3))
        assertNotNull(r)
        assertEquals(20.0, r!!.corners[0] * 160.0, 4.0)
        assertEquals(10.0, r.corners[1] * 120.0, 4.0)
        assertEquals(150.0, r.corners[4] * 160.0, 4.0)
        assertEquals(110.0, r.corners[5] * 120.0, 4.0)
    }

    @Test fun cornersComeInReadingOrder() {
        val r = DocDetect.find(synth(160, 120, page, 200, 70, 6, 4))!!
        val c = r.corners
        assertTrue(c[0] < c[2] && c[1] < c[7])      // top left is left of top right, above bottom left
        assertTrue(c[4] > c[6] && c[5] > c[3])      // bottom right is right of bottom left, below top right
    }

    @Test fun emptyTableHasNoPage() {
        val q = arrayOf(doubleArrayOf(0.0, 0.0), doubleArrayOf(0.0, 0.0), doubleArrayOf(0.0, 0.0), doubleArrayOf(0.0, 0.0))
        assertNull(DocDetect.find(synth(160, 120, q, 200, 100, 6, 5)))
    }

    @Test fun tinyPictureIsIgnored() {
        assertNull(DocDetect.find(Gray(10, 10, IntArray(100))))
    }

    @Test fun downsampleAverages() {
        val bytes = ByteArray(16) { (it * 10).toByte() }
        val g = DocDetect.downsample(java.nio.ByteBuffer.wrap(bytes), 4, 4, 4, 1, 2)
        assertEquals(2, g.w)
        assertEquals(2, g.h)
        assertEquals((0 + 10 + 40 + 50) / 4, g.v[0])
    }

    @Test fun stableWaitsThenFiresOnce() {
        val s = DocStable(900L, 0.025f)
        val c = floatArrayOf(0.1f, 0.1f, 0.9f, 0.1f, 0.9f, 0.9f, 0.1f, 0.9f)
        assertFalse(s.update(c, 0))
        assertFalse(s.update(c, 400))
        assertTrue(s.progress > 0.3f)
        assertTrue(s.update(c, 950))
        assertFalse(s.update(c, 1500))      // same page, already taken
        assertFalse(s.update(c, 3000))
    }

    @Test fun movingResetsTheTimer() {
        val s = DocStable(900L, 0.025f)
        val a = floatArrayOf(0.1f, 0.1f, 0.9f, 0.1f, 0.9f, 0.9f, 0.1f, 0.9f)
        val b = floatArrayOf(0.2f, 0.1f, 0.9f, 0.1f, 0.9f, 0.9f, 0.1f, 0.9f)
        s.update(a, 0)
        s.update(b, 800)
        assertFalse(s.update(b, 1200))
        assertTrue(s.update(b, 1800))
    }

    @Test fun nextPageFiresAfterThePageLeaves() {
        val s = DocStable(500L, 0.025f)
        val a = floatArrayOf(0.1f, 0.1f, 0.9f, 0.1f, 0.9f, 0.9f, 0.1f, 0.9f)
        s.update(a, 0)
        assertTrue(s.update(a, 600))
        s.update(null, 700)
        s.update(a, 800)
        assertTrue(s.update(a, 1400))
    }
}
