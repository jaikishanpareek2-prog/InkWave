package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SigAndPdfTest {
    @Test fun portraitPictureFitsA4WithMargin() {
        val p = PdfFromJpegs.place(1000, 2000)
        assertEquals(595f, p[0], 0.01f)
        assertEquals(842f, p[1], 0.01f)
        assertTrue(p[4] <= 595f - 24f + 0.01f && p[5] <= 842f - 24f + 0.01f)
        assertEquals(p[0], p[2] * 2 + p[4], 0.01f)
        assertEquals(p[1], p[3] * 2 + p[5], 0.01f)
        assertEquals(0.5f, p[4] / p[5], 0.001f)
    }

    @Test fun landscapePictureUsesLandscapePage() {
        val p = PdfFromJpegs.place(3000, 1000)
        assertEquals(842f, p[0], 0.01f)
        assertEquals(595f, p[1], 0.01f)
        assertEquals(3f, p[4] / p[5], 0.001f)
    }

    @Test fun signatureNamesAreCleaned() {
        assertEquals("My sign", SigKit.cleanName("  My   \n sign  "))
        assertEquals(40, SigKit.cleanName("x".repeat(80)).length)
        assertEquals("", SigKit.cleanName("   "))
    }
}
