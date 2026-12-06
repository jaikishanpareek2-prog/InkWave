package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingLookTest {
    private fun apply(m: FloatArray, r: Int, g: Int, b: Int): IntArray {
        val out = IntArray(3)
        for (i in 0 until 3) {
            val v = m[i * 5] * r + m[i * 5 + 1] * g + m[i * 5 + 2] * b + m[i * 5 + 4]
            out[i] = v.toInt().coerceIn(0, 255)
        }
        return out
    }

    @Test fun nightTurnsWhitePageDarkAndTextLight() {
        val m = ReadingLook.matrix(ReadingLook.NIGHT)!!
        val page = apply(m, 255, 255, 255)
        val ink = apply(m, 0, 0, 0)
        for (i in 0 until 3) {
            assertTrue("page " + page[i], page[i] in 5..30)
            assertTrue("ink " + ink[i], ink[i] in 220..255)
        }
    }

    @Test fun nightKeepsGreyGrey() {
        val m = ReadingLook.matrix(ReadingLook.NIGHT)!!
        val g = apply(m, 128, 128, 128)
        assertTrue(Math.abs(g[0] - g[1]) <= 2 && Math.abs(g[1] - g[2]) <= 2)
    }

    @Test fun sepiaWarmsWhite() {
        val w = apply(ReadingLook.matrix(ReadingLook.SEPIA)!!, 255, 255, 255)
        assertTrue(w[0] >= w[1] && w[1] >= w[2])
    }

    @Test fun normalAndChoices() {
        assertNull(ReadingLook.matrix(ReadingLook.NORMAL))
        assertEquals(ReadingLook.NIGHT, ReadingLook.effective(ReadingLook.NORMAL, true, true))
        assertEquals(ReadingLook.SEPIA, ReadingLook.effective(ReadingLook.SEPIA, true, false))
        assertEquals(0.6f, ReadingLook.clampDim(2f), 0f)
    }
}
