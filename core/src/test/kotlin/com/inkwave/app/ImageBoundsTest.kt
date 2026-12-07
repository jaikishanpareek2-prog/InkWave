package com.inkwave.app

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageBoundsTest {
    private val limit = 2600

    @Test fun finalSizeNeverExceedsTheLimit() {
        val sizes = listOf(2599, 2600, 2601, 3000, 4000, 5199, 5200, 5201, 12000, 40000)
        for (long in sizes) for (ratio in listOf(1.0, 0.75, 0.5625, 0.1)) {
            val w = long
            val h = maxOf(1, (long * ratio).toInt())
            for (portrait in listOf(false, true)) {
                val a = if (portrait) h else w
                val b = if (portrait) w else h
                val s = ImageBounds.sampleSize(a, b, limit)
                val d = ImageBounds.sampled(a, b, s)
                val f = ImageBounds.fit(d[0], d[1], limit)
                assertTrue("$a x $b -> ${f[0]} x ${f[1]}", maxOf(f[0], f[1]) <= limit)
                assertTrue(f[0] >= 1 && f[1] >= 1)
            }
        }
    }

    @Test fun smallPicturesAreUntouched() {
        assertEquals(1, ImageBounds.sampleSize(2600, 1800, limit))
        assertArrayEquals(intArrayOf(2600, 1800), ImageBounds.fit(2600, 1800, limit))
    }

    @Test fun fourThousandIsBroughtDown() {
        assertEquals(1, ImageBounds.sampleSize(4000, 3000, limit))
        assertArrayEquals(intArrayOf(2600, 1950), ImageBounds.fit(4000, 3000, limit))
    }

    @Test fun veryLargeSamplesFirst() {
        assertEquals(8, ImageBounds.sampleSize(20800, 15600, limit))
        assertArrayEquals(intArrayOf(2600, 1950), ImageBounds.sampled(20800, 15600, 8))
    }

    @Test fun badInput() {
        assertEquals(1, ImageBounds.sampleSize(0, 100, limit))
        assertEquals(1, ImageBounds.sampleSize(100, 100, 0))
        assertArrayEquals(intArrayOf(1, 1), ImageBounds.fit(0, 0, 100))
    }
}
