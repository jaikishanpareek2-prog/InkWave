package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WebPageLogicTest {
    @Test fun addsHttpsWhenMissing() {
        assertEquals("https://example.com", WebPageLogic.normalizeUrl("example.com"))
        assertEquals("https://example.com/a?b=1", WebPageLogic.normalizeUrl("  example.com/a?b=1 "))
        assertEquals("http://example.com", WebPageLogic.normalizeUrl("http://example.com"))
        assertEquals("https://example.com:8080/x", WebPageLogic.normalizeUrl("example.com:8080/x"))
    }

    @Test fun refusesOtherSchemesAndJunk() {
        assertNull(WebPageLogic.normalizeUrl("javascript:alert(1)"))
        assertNull(WebPageLogic.normalizeUrl("file:///sdcard/a.html"))
        assertNull(WebPageLogic.normalizeUrl("content://x/y"))
        assertNull(WebPageLogic.normalizeUrl("ftp://example.com"))
        assertNull(WebPageLogic.normalizeUrl("hello world"))
        assertNull(WebPageLogic.normalizeUrl("hello"))
        assertNull(WebPageLogic.normalizeUrl(""))
        assertNull(WebPageLogic.normalizeUrl("https://"))
        assertNull(WebPageLogic.normalizeUrl("https:example.com"))
    }

    @Test fun fileBaseUsesTitleThenHost() {
        assertEquals("My_page", WebPageLogic.fileBase("My page", "https://a.com"))
        assertEquals("example.com", WebPageLogic.fileBase("  ", "https://www.example.com/x"))
        assertEquals("web-page", WebPageLogic.fileBase(null, null))
    }

    @Test fun sheetCountRoundsUp() {
        // width 595 px on a 595 pt sheet: one sheet is 842 px tall
        assertEquals(1, WebPageLogic.sheetCount(842, 595, 595f, 842f))
        assertEquals(2, WebPageLogic.sheetCount(843, 595, 595f, 842f))
        assertEquals(0, WebPageLogic.sheetCount(0, 595, 595f, 842f))
    }
}
