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

class PhotoPdfTest {
    @Test fun orderMovesOneItem() {
        val l = mutableListOf("a", "b", "c", "d")
        assertTrue(PhotoOrder.move(l, 0, 2))
        assertEquals(listOf("b", "c", "a", "d"), l)
        assertTrue(!PhotoOrder.move(l, 0, 9))
        assertTrue(!PhotoOrder.move(l, 1, 1))
        assertEquals(listOf("b", "c", "a", "d"), l)
    }

    @Test fun rotationWrapsAround() {
        assertEquals(270, PhotoOrder.rotate(0, -90))
        assertEquals(0, PhotoOrder.rotate(270, 90))
        assertEquals(180, PhotoOrder.rotate(90, 90))
    }

    @Test fun marginChoices() {
        assertEquals(0f, PhotoOrder.marginPoints(0), 0f)
        assertEquals(12f, PhotoOrder.marginPoints(1), 0f)
        assertEquals(28f, PhotoOrder.marginPoints(2), 0f)
    }

    @Test fun letterAndPhotoShapedPages() {
        val l = PdfFromJpegs.place(1000, 1500, PdfFromJpegs.Spec(1, 0f))
        assertEquals(612f, l[0], 0.01f)
        assertEquals(792f, l[1], 0.01f)
        val f = PdfFromJpegs.place(2000, 1000, PdfFromJpegs.Spec(2, 10f))
        assertEquals(f[4] + 20f, f[0], 0.01f)
        assertEquals(f[5] + 20f, f[1], 0.01f)
        assertEquals(2f, f[4] / f[5], 0.001f)
        assertEquals(10f, f[2], 0.01f)
    }
}

class ViewerExtrasTest {
    @Test fun resumeRemembersAndReplaces() {
        var raw = ""
        raw = ResumeStore.put(raw, "content://a/1", 4)
        raw = ResumeStore.put(raw, "content://b/2", 9)
        raw = ResumeStore.put(raw, "content://a/1", 7)
        assertEquals(7, ResumeStore.get(raw, "content://a/1"))
        assertEquals(9, ResumeStore.get(raw, "content://b/2"))
        assertEquals(null, ResumeStore.get(raw, "content://c/3"))
        assertEquals(2, raw.lines().size)
    }

    @Test fun resumeKeepsOnlyNewestHundred() {
        var raw = ""
        for (i in 1..150) raw = ResumeStore.put(raw, "k$i", i)
        assertEquals(100, raw.lines().size)
        assertEquals(150, ResumeStore.get(raw, "k150"))
        assertEquals(null, ResumeStore.get(raw, "k1"))
    }

    @Test fun searchFindsPagesWithAllWords() {
        val pages = listOf("Cover page", "Invoice total 40 dollars", "Terms and invoice rules")
        val h = PvText.hits(pages, "invoice")
        assertEquals(listOf(1, 2), h.map { it.first })
        assertEquals(listOf(2), PvText.hits(pages, "rules INVOICE").map { it.first })
        assertTrue(PvText.hits(pages, "  ").isEmpty())
    }
}
