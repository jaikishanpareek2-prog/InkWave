package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Test

class NamePolishTest {
    @Test fun fixesSmallTypos() {
        val t = "Meetng notes for the board"
        assertEquals("Meeting notes for the board", NamePolish.apply(t, listOf(NamePolish.Edit(0, 6, "Meeting", true))))
    }

    @Test fun leavesBrandsAndBigChanges() {
        assertEquals("GREEN MARKT", NamePolish.apply("GREEN MARKT", listOf(NamePolish.Edit(6, 5, "MARKET", true))))
        assertEquals("Zorbix shop", NamePolish.apply("Zorbix shop", listOf(NamePolish.Edit(0, 6, "Zodiac", true))))
        assertEquals("Meetng", NamePolish.apply("Meetng", listOf(NamePolish.Edit(0, 6, "Meeting", false))))
    }

    @Test fun twoEditsKeepOffsets() {
        val t = "Recieved paymnt"
        val r = NamePolish.apply(t, listOf(NamePolish.Edit(0, 8, "Received", true), NamePolish.Edit(9, 6, "payment", true)))
        assertEquals("Received payment", r)
    }

    @Test fun split() {
        assertEquals("Receipt Shop" to " · 2026-05-12", NamePolish.wordsPart("Receipt Shop · 2026-05-12"))
        assertEquals("Plain" to "", NamePolish.wordsPart("Plain"))
    }
}
