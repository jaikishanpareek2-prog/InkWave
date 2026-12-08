package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class DiffLogicTest {
    private fun w(s: String) = if (s.isEmpty()) emptyList() else s.split(" ")

    /** Builds the new text from the old one and the hunks; it must equal the new text. */
    private fun apply(a: List<String>, b: List<String>, h: List<DiffLogic.Hunk>): List<String> {
        val out = ArrayList<String>()
        var i = 0
        for (k in h) {
            while (i < k.oldFrom) { out.add(a[i]); i++ }
            for (j in k.newFrom until k.newTo) out.add(b[j])
            i = k.oldTo
        }
        while (i < a.size) { out.add(a[i]); i++ }
        return out
    }

    @Test fun same() {
        val r = DiffLogic.diff(w("a b c"), w("a b c"))
        assertTrue(r.hunks.isEmpty()); assertFalse(r.tooMany)
    }

    @Test fun insertDeleteReplace() {
        val ins = DiffLogic.diff(w("a b c"), w("a b x c")).hunks
        assertEquals(1, ins.size); assertEquals(DiffLogic.Kind.ADDED, ins[0].kind)
        val del = DiffLogic.diff(w("a b x c"), w("a b c")).hunks
        assertEquals(DiffLogic.Kind.REMOVED, del[0].kind)
        val rep = DiffLogic.diff(w("a b c d"), w("a X Y d")).hunks
        assertEquals(1, rep.size); assertEquals(DiffLogic.Kind.CHANGED, rep[0].kind)
        assertEquals(1, rep[0].oldFrom); assertEquals(3, rep[0].oldTo)
    }

    @Test fun emptySides() {
        assertEquals(DiffLogic.Kind.ADDED, DiffLogic.diff(emptyList(), w("a b")).hunks[0].kind)
        assertEquals(DiffLogic.Kind.REMOVED, DiffLogic.diff(w("a b"), emptyList()).hunks[0].kind)
        assertTrue(DiffLogic.diff(emptyList(), emptyList()).hunks.isEmpty())
    }

    @Test fun separateChangesStaySeparate() {
        val h = DiffLogic.diff(w("one two three four five six"), w("one TWO three four FIVE six")).hunks
        assertEquals(2, h.size)
    }

    @Test fun randomRoundTrip() {
        val rnd = Random(7)
        repeat(300) {
            val a = List(rnd.nextInt(40)) { "w" + rnd.nextInt(6) }
            val b = List(rnd.nextInt(40)) { "w" + rnd.nextInt(6) }
            val r = DiffLogic.diff(a, b)
            assertFalse(r.tooMany)
            assertEquals(b, apply(a, b, r.hunks))
            var last = -1
            for (k in r.hunks) { assertTrue(k.oldFrom >= last); last = k.oldTo }
        }
    }

    @Test fun tooManyFallsBack() {
        val a = List(60) { "a$it" }
        val b = List(60) { "b$it" }
        val r = DiffLogic.diff(a, b, 10)
        assertTrue(r.tooMany)
        assertEquals(1, r.hunks.size)
        assertEquals(0, r.hunks[0].oldFrom); assertEquals(60, r.hunks[0].oldTo)
    }

    private fun tok(s: String, page: Int) = DiffLogic.Tok(s, page, 0.1f, 0.1f, 0.3f, 0.12f)

    @Test fun snippetPageAndMarks() {
        val t = listOf(tok("hello", 0), tok("brave", 0), tok("world", 1))
        assertEquals("hello brave", DiffLogic.snippet(t, 0, 2))
        assertTrue(DiffLogic.snippet(t, 0, 3, 8).endsWith("…"))
        assertEquals(1, DiffLogic.pageOf(t, 2, 3))
        assertEquals(0, DiffLogic.pageOf(t, 1, 1))
        val m = DiffLogic.marks(t, listOf(1..2))
        assertEquals(setOf(0, 1), m.keys)
        assertEquals(1, m[0]!!.size)
    }

    @Test fun counts() {
        val h = DiffLogic.diff(w("a b c d"), w("a X Y Z d")).hunks
        assertEquals(3, DiffLogic.addedWords(h)); assertEquals(2, DiffLogic.removedWords(h))
    }

    @Test fun reportText() {
        val o = listOf(tok("a", 0), tok("b", 0))
        val n = listOf(tok("a", 0), tok("c", 0))
        val h = DiffLogic.diff(o.map { it.text }, n.map { it.text }).hunks
        val s = DiffLogic.report("old.pdf", "new.pdf", o, n, h, false, false)
        assertTrue(s.contains("old.pdf") && s.contains("Was: b") && s.contains("Now: c"))
        assertTrue(DiffLogic.report("x", "y", o, o, emptyList(), false, true).contains("не найдено"))
    }
}
