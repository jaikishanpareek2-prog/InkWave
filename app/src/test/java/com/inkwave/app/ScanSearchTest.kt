package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ScanSearchTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun scan(root: File, id: String, name: String, created: Long, pages: List<String>?) {
        val d = File(root, id).also { it.mkdirs() }
        File(d, "meta.txt").writeText(name + "\n" + created + "\n" + (pages?.size ?: 1) + "\n")
        if (pages != null) ScanText.write(d, pages)
    }

    @Test fun textRoundTrip() {
        val back = ScanText.parse(ScanText.serialize(listOf("one\ntwo", "", "three")))
        assertEquals(listOf("one\ntwo", "", "three"), back)
        assertNull(ScanText.parse("garbage"))
    }

    @Test fun matchesAllWordsAnyOrderIgnoringCase() {
        assertTrue(ScanText.matches("Invoice number 42\nTotal  due", "TOTAL invoice"))
        assertFalse(ScanText.matches("Invoice number 42", "invoice receipt"))
        assertFalse(ScanText.matches("anything", "   "))
        assertTrue(ScanText.matches("Счёт на оплату", "оплату счёт"))
    }

    @Test fun snippetShowsWordWithContext() {
        val s = ScanText.snippet("a".repeat(100) + " passport " + "b".repeat(100), "passport", 10)
        assertTrue(s.contains("passport"))
        assertTrue(s.startsWith("…") && s.endsWith("…"))
        assertTrue(s.length < 40)
    }

    @Test fun searchFindsNameAndTextNewestFirst() {
        scan(tmp.root, "a", "Hotel booking", 10, null)
        scan(tmp.root, "b", "Scan 2", 20, listOf("first page", "flight ticket to Cairo"))
        scan(tmp.root, "c", "Scan 3", 30, listOf("nothing here"))
        val r = ScanSearch.search(tmp.root, "cairo")
        assertEquals(listOf("b"), r.map { it.id })
        assertTrue(r[0].snippet.startsWith("p.2"))
        assertEquals(listOf("a"), ScanSearch.search(tmp.root, "hotel").map { it.id })
        assertTrue(ScanSearch.search(tmp.root, "").isEmpty())
    }

    @Test fun pendingListsOnlyScansWithoutText() {
        scan(tmp.root, "a", "A", 1, null)
        File(tmp.root, "a/p0.jpg").writeText("x")
        scan(tmp.root, "b", "B", 2, listOf("done"))
        File(tmp.root, "b/p0.jpg").writeText("x")
        assertEquals(listOf("a"), ScanIndexer.pending(tmp.root).map { it.name })
    }
}
