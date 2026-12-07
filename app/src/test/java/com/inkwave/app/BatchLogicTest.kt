package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Test

class BatchLogicTest {
    @Test fun names() {
        val used = HashSet<String>()
        assertEquals("Report (compressed).pdf", BatchLogic.outName("Report.PDF", BatchLogic.Action.SHRINK_BALANCED, used))
        assertEquals("Report (compressed) 2.pdf", BatchLogic.outName("report.pdf", BatchLogic.Action.SHRINK_BALANCED, used))
        assertEquals("Report (compressed) 3.pdf", BatchLogic.outName("Report", BatchLogic.Action.SHRINK_BALANCED, used))
        assertEquals("document (clean).pdf", BatchLogic.outName("  ", BatchLogic.Action.CLEAN, HashSet()))
        assertEquals("a_b (locked).pdf", BatchLogic.outName("a/b.pdf", BatchLogic.Action.LOCK, HashSet()))
    }

    @Test fun summaryAndRetry() {
        val a = BatchLogic.Item("u1", "a"); a.state = BatchLogic.State.DONE; a.before = 1000; a.after = 400
        val b = BatchLogic.Item("u2", "b"); b.state = BatchLogic.State.FAILED
        val c = BatchLogic.Item("u3", "c"); c.state = BatchLogic.State.DONE; c.before = 100; c.after = 120
        val s = BatchLogic.summary(listOf(a, b, c))
        assertEquals(2, s.done); assertEquals(1, s.failed); assertEquals(600L, s.saved)
        assertEquals(1, BatchLogic.requeueFailed(listOf(a, b, c)))
        assertEquals(1, BatchLogic.nextWaiting(listOf(a, b, c)))
    }

    @Test fun sizes() {
        assertEquals("2.0 MB", BatchLogic.size(2 * 1024 * 1024))
        assertEquals("5 KB", BatchLogic.size(5 * 1024))
        assertEquals("12 B", BatchLogic.size(12))
    }
}
