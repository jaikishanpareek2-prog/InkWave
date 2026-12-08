package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OutlineLogicTest {
    private fun e(t: String, p: Int, l: Int) = OutlineLogic.Entry(t, p, l)
    private fun titles(l: List<OutlineLogic.Entry>) = l.map { it.title }
    private val base = listOf(e("A", 0, 0), e("A1", 1, 1), e("A2", 2, 1), e("B", 3, 0), e("B1", 4, 1))

    @Test fun normalizeFixesLevels() {
        val n = OutlineLogic.normalize(listOf(e(" x ", -3, 3), e("", 1, 0), e("y", 2, 5), e("z", 3, 0)))
        assertEquals(listOf("x", "y", "z"), titles(n))
        assertEquals(listOf(0, 1, 0), n.map { it.level })
        assertEquals(0, n[0].page)
    }

    @Test fun indentOutdent() {
        val i = OutlineLogic.indent(base, 3)
        assertEquals(listOf(0, 1, 1, 1, 2), i.map { it.level })
        assertEquals(base, OutlineLogic.indent(base, 0))
        assertEquals(base, OutlineLogic.indent(base, 1))
        val o = OutlineLogic.outdent(base, 1)
        assertEquals(0, o[1].level)
        assertEquals(base, OutlineLogic.outdent(base, 0))
    }

    @Test fun deleteRemovesSubtree() {
        assertEquals(listOf("B", "B1"), titles(OutlineLogic.delete(base, 0)))
        assertEquals(listOf("A", "A1", "B", "B1"), titles(OutlineLogic.delete(base, 2)))
    }

    @Test fun moveWithSubtree() {
        val (up, ni) = OutlineLogic.moveUp(base, 3)
        assertEquals(listOf("B", "B1", "A", "A1", "A2"), titles(up)); assertEquals(0, ni)
        val (down, nj) = OutlineLogic.moveDown(base, 0)
        assertEquals(listOf("B", "B1", "A", "A1", "A2"), titles(down)); assertEquals(2, nj)
        val (same, k) = OutlineLogic.moveUp(base, 1)
        assertEquals(base, same); assertEquals(1, k)
        assertEquals(base, OutlineLogic.moveDown(base, 4).first)
        val (sib, m) = OutlineLogic.moveDown(base, 1)
        assertEquals(listOf("A", "A2", "A1", "B", "B1"), titles(sib)); assertEquals(2, m)
    }

    @Test fun insertAfterKeepsDepth() {
        val (r, at) = OutlineLogic.insertAfter(base, 0, e("New", 5, 0))
        assertEquals(listOf("A", "A1", "A2", "New", "B", "B1"), titles(r)); assertEquals(3, at)
        val (r2, at2) = OutlineLogic.insertAfter(emptyList(), -1, e("First", 0, 3))
        assertEquals(1, r2.size); assertEquals(0, r2[0].level); assertEquals(0, at2)
    }

    @Test fun replaceKeepsLevel() {
        val r = OutlineLogic.replace(base, 1, "Z", 9)
        assertEquals("Z", r[1].title); assertEquals(9, r[1].page); assertEquals(1, r[1].level)
    }

    private fun ln(t: String, s: Float, p: Int) = OutlineLogic.Line(t, s, p)

    @Test fun suggestFromSizes() {
        val lines = ArrayList<OutlineLogic.Line>()
        for (p in 0 until 6) {
            lines.add(ln("Page header", 9f, p))
            if (p == 0) lines.add(ln("Introduction", 20f, p))
            if (p == 2) { lines.add(ln("Methods", 20f, p)); lines.add(ln("Sampling plan", 14f, p)) }
            lines.add(ln("This is ordinary body text of the page that goes on and on.", 11f, p))
            lines.add(ln("More ordinary body text that is long enough to be the body size.", 11f, p))
        }
        val s = OutlineLogic.suggest(lines)
        assertEquals(listOf("Introduction", "Methods", "Sampling plan"), titles(s))
        assertEquals(listOf(0, 0, 1), s.map { it.level })
        assertEquals(2, s[1].page)
    }

    @Test fun suggestKeywordsAndNumbers() {
        val lines = listOf(
            ln("Chapter 1 Beginnings", 11f, 0), ln("some long body text here to carry the size weight clearly", 11f, 0),
            ln("1.2 Details", 11f, 1), ln("more long body text here to carry the size weight clearly", 11f, 1),
            ln("Глава 2", 11f, 2), ln("Это обычный длинный текст страницы, он задаёт размер", 11f, 2)
        )
        val s = OutlineLogic.suggest(lines)
        assertEquals(listOf("Chapter 1 Beginnings", "1.2 Details", "Глава 2"), titles(s))
        assertEquals(0, s[0].level)
    }

    @Test fun suggestMergesLinesAndSkipsSentences() {
        val lines = listOf(
            ln("A very long chapter title that", 18f, 0), ln("continues on a second line", 18f, 0),
            ln("This big line ends with a full stop.", 18f, 0),
            ln("body text body text body text body text body text", 11f, 0),
            ln("body text body text body text body text body text", 11f, 0),
            ln("body text body text body text body text body text", 11f, 0),
            ln("body text body text body text body text body text", 11f, 0)
        )
        val s = OutlineLogic.suggest(lines)
        assertEquals(1, s.size)
        assertEquals("A very long chapter title that continues on a second line", s[0].title)
        assertTrue(OutlineLogic.suggest(emptyList()).isEmpty())
    }
}
