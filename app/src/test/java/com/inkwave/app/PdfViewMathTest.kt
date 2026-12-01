package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfViewMathTest {
    @Test fun zoomIsKeptBetweenOneAndFour() {
        assertEquals(1f, PdfViewMath.clampZoom(0.2f), 0f)
        assertEquals(4f, PdfViewMath.clampZoom(9f), 0f)
        assertEquals(2.5f, PdfViewMath.clampZoom(2.5f), 0f)
        assertEquals(1f, PdfViewMath.clampZoom(Float.NaN), 0f)
    }

    @Test fun doubleTapTogglesBetweenOneAndTwo() {
        assertEquals(2f, PdfViewMath.doubleTapZoom(1f), 0f)
        assertEquals(1f, PdfViewMath.doubleTapZoom(2f), 0f)
        assertEquals(1f, PdfViewMath.doubleTapZoom(3.5f), 0f)
    }

    @Test fun pageHeightFollowsTheAspectRatioAndNeverCollapses() {
        assertEquals(200f, PdfViewMath.pageHeight(100f, 100, 200), 0.001f)
        assertTrue(PdfViewMath.pageHeight(100f, 0, 0) > 100f)
        assertTrue(PdfViewMath.pageHeight(100f, -5, 10) > 0f)
    }

    @Test fun renderWidthIsCappedAndHasAFloor() {
        assertEquals(2000, PdfViewMath.renderWidth(1500f, 3f, 2000))
        assertEquals(900, PdfViewMath.renderWidth(300f, 3f, 2000))
        assertEquals(64, PdfViewMath.renderWidth(1f, 1f, 2000))
    }

    @Test fun pageLabelStaysInRange() {
        assertEquals("1 / 12", PdfViewMath.pageLabel(0, 12))
        assertEquals("12 / 12", PdfViewMath.pageLabel(11, 12))
        assertEquals("12 / 12", PdfViewMath.pageLabel(40, 12))
        assertEquals("1 / 0", PdfViewMath.pageLabel(0, 0))
    }
}
