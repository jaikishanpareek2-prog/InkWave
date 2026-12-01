package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class JobCancelTest {
    @Test fun checkPassesUntilCancelled() {
        val j = JobCancel()
        j.check()
        assertFalse(j.cancelled)
    }

    @Test fun checkThrowsAfterCancel() {
        val j = JobCancel()
        j.cancel()
        j.cancel()
        assertTrue(j.cancelled)
        try {
            j.check()
            fail("should throw")
        } catch (e: JobCancelled) {
        }
    }
}

class SafeBitmapTest {
    @Test fun smallStaysWhole() = assertEquals(1, SafeBitmap.sampleSize(1800, 1200))
    @Test fun bigIsHalved() = assertEquals(2, SafeBitmap.sampleSize(6000, 4000))
    @Test fun hugeIsQuartered() = assertEquals(4, SafeBitmap.sampleSize(12000, 9000))
    @Test fun badSizesAreSafe() = assertEquals(1, SafeBitmap.sampleSize(0, 0))
    @Test fun edgeIsKept() = assertEquals(1, SafeBitmap.sampleSize(2600, 100))
}

class BusyProgressTest {
    @Test fun readsTrailingCount() {
        assertEquals(0.5f, progressOf("Page 2 / 4")!!, 0.001f)
        assertEquals(1f, progressOf("Making your PDF... 3 / 3")!!, 0.001f)
    }

    @Test fun noCountMeansNoBar() {
        org.junit.Assert.assertNull(progressOf("Saving..."))
        org.junit.Assert.assertNull(progressOf("Page 5 / 0"))
        org.junit.Assert.assertNull(progressOf("Page 9 / 4"))
    }
}
