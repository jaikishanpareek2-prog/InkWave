package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookmarkLogicTest {
    @Test fun toggleAddsAndRemovesAndSorts() {
        var l = BookmarkLogic.toggle(emptyList(), 5, "Page 6")
        l = BookmarkLogic.toggle(l, 1, "Page 2")
        assertEquals(listOf(1, 5), l.map { it.page })
        assertTrue(BookmarkLogic.has(l, 5))
        l = BookmarkLogic.toggle(l, 5, "x")
        assertFalse(BookmarkLogic.has(l, 5))
    }

    @Test fun renameKeepsOldNameWhenEmpty() {
        val l = listOf(Bookmark(2, "A"))
        assertEquals("A", BookmarkLogic.rename(l, 2, "   ")[0].name)
        assertEquals("B", BookmarkLogic.rename(l, 2, " B ")[0].name)
    }

    @Test fun roundTripAndBadLines() {
        val l = listOf(Bookmark(3, "Chapter\tone"), Bookmark(0, "Start"))
        val back = BookmarkLogic.parse(BookmarkLogic.serialize(l) + "\nnope\n-1\tbad\nx\ty")
        assertEquals(listOf(0, 3), back.map { it.page })
        assertEquals("Chapter one", back[1].name)
    }

    @Test fun capAtMax() {
        var l: List<Bookmark> = emptyList()
        for (i in 0 until BookmarkLogic.MAX + 5) l = BookmarkLogic.toggle(l, i, "p")
        assertEquals(BookmarkLogic.MAX, l.size)
    }
}
