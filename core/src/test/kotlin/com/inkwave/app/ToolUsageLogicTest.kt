package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Test

class ToolUsageLogicTest {
    private val all: (Int) -> Boolean = { true }

    @Test fun recordCounts() {
        var raw = ""
        raw = ToolUsageLogic.record(raw, 6)
        raw = ToolUsageLogic.record(raw, 6)
        raw = ToolUsageLogic.record(raw, 4)
        assertEquals(mapOf(6 to 2, 4 to 1), ToolUsageLogic.parse(raw))
    }

    @Test fun mostUsedFirstThenDefaults() {
        val raw = "9:5,4:2,6:2"
        assertEquals(listOf(9, 4, 6, 0, 11), ToolUsageLogic.top(raw, 5, listOf(0, 11, 12), all))
    }

    @Test fun emptyUsesDefaults() {
        assertEquals(listOf(4, 6, 9), ToolUsageLogic.top("", 3, listOf(4, 6, 9, 0), all))
    }

    @Test fun skipsNotAllowedAndDuplicates() {
        val ok: (Int) -> Boolean = { it != 24 }
        assertEquals(listOf(6, 4), ToolUsageLogic.top("24:9,6:3", 2, listOf(6, 4), ok))
    }

    @Test fun badTextIsIgnored() {
        assertEquals(emptyMap<Int, Int>(), ToolUsageLogic.parse("x,1:,:2,-3:4,5:0"))
        assertEquals(mapOf(7 to 3), ToolUsageLogic.parse("junk,7:3"))
    }
}
