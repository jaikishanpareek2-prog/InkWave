package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PageSizeLogicTest {
    @Test fun autoFollowsEachPage() {
        val p = PageSizeLogic.sheet(595f, 842f, 800f, 600f, PageSizeLogic.AUTO)
        assertEquals(842f, p.first, 0.01f)
        assertEquals(595f, p.second, 0.01f)
        val q = PageSizeLogic.sheet(842f, 595f, 600f, 800f, PageSizeLogic.AUTO)
        assertEquals(595f, q.first, 0.01f)
    }

    @Test fun fixedOrientationWins() {
        val p = PageSizeLogic.sheet(595f, 842f, 800f, 600f, PageSizeLogic.PORTRAIT)
        assertEquals(595f, p.first, 0.01f)
        val l = PageSizeLogic.sheet(595f, 842f, 600f, 800f, PageSizeLogic.LANDSCAPE)
        assertEquals(842f, l.first, 0.01f)
    }

    @Test fun fitKeepsWholePageAndCentres() {
        // a square page on a tall sheet with no margin: scale by width, centred vertically
        val p = PageSizeLogic.place(100f, 100f, 200f, 400f, 0f, PageSizeLogic.FIT)
        assertEquals(2f, p.scale, 0.001f)
        assertEquals(0f, p.dx, 0.001f)
        assertEquals(100f, p.dy, 0.001f)
    }

    @Test fun fillCoversTheSheet() {
        val p = PageSizeLogic.place(100f, 100f, 200f, 400f, 0f, PageSizeLogic.FILL)
        assertEquals(4f, p.scale, 0.001f)
        assertEquals(-100f, p.dx, 0.001f)
        assertEquals(0f, p.dy, 0.001f)
    }

    @Test fun marginShrinksTheArea() {
        val p = PageSizeLogic.place(100f, 200f, 200f, 400f, 20f, PageSizeLogic.FIT)
        assertEquals(1.6f, p.scale, 0.001f)
        assertEquals(20f, p.dx, 0.001f)
        assertEquals(40f, p.dy, 0.001f)
    }

    @Test fun hugeMarginNeverDividesByZero() {
        val p = PageSizeLogic.place(100f, 100f, 100f, 100f, 80f, PageSizeLogic.FIT)
        assertNotNull(p)
        assert(p.scale > 0f)
    }

    @Test fun customSizeChecks() {
        assertNotNull(PageSizeLogic.custom("210", "297"))
        assertNotNull(PageSizeLogic.custom("21,5", "30"))
        assertNull(PageSizeLogic.custom("5", "297"))
        assertNull(PageSizeLogic.custom("abc", "297"))
        assertNull(PageSizeLogic.custom("210", "99999"))
    }

    @Test fun marginText() {
        assertEquals(0f, PageSizeLogic.margin("")!!, 0.001f)
        assertEquals(12.5f, PageSizeLogic.margin("12,5")!!, 0.001f)
        assertNull(PageSizeLogic.margin("-1"))
        assertNull(PageSizeLogic.margin("80"))
    }
}
