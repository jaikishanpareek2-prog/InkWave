package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryOrderTest {
    private val a = ScanItem("a", "banana", 100, 3)
    private val b = ScanItem("b", "Apple", 300, 9)
    private val c = ScanItem("c", "cherry", 200, 1)
    private fun order(s: LibSort) = listOf(a, b, c).sortedWith(s.comparator()).map { it.id }

    @Test fun sortsEveryWay() {
        assertEquals(listOf("b", "c", "a"), order(LibSort.NEWEST))
        assertEquals(listOf("a", "c", "b"), order(LibSort.OLDEST))
        assertEquals(listOf("b", "a", "c"), order(LibSort.NAME))
        assertEquals(listOf("c", "a", "b"), order(LibSort.NAME_DESC))
        assertEquals(listOf("b", "a", "c"), order(LibSort.PAGES))
    }

    @Test fun unknownSortCodeFallsBackToNewest() {
        assertEquals(LibSort.NEWEST, LibSort.of(99))
        assertEquals(LibSort.NAME, LibSort.of(2))
    }

    @Test fun cleansTags() {
        assertEquals("tax 2026", LibTags.clean("  #Tax   2026 \n"))
        assertEquals("", LibTags.clean("  # "))
        assertEquals(LibTags.MAX_LEN, LibTags.clean("x".repeat(60)).length)
        assertEquals("a b", LibTags.clean("a\tb"))
    }

    @Test fun addsAndRemovesTagsForManyScans() {
        val m = LinkedHashMap<String, LinkedHashSet<String>>()
        LibTags.set(m, listOf("a", "b"), "work", true)
        LibTags.set(m, listOf("a"), "tax", true)
        assertTrue(LibTags.allHave(m, listOf("a", "b"), "work"))
        assertFalse(LibTags.allHave(m, listOf("a", "b"), "tax"))
        assertEquals(listOf("work" to 2, "tax" to 1), LibTags.counts(m))
        LibTags.set(m, listOf("b"), "work", false)
        assertFalse(m.containsKey("b"))
        LibTags.removeEverywhere(m, "work")
        assertEquals(listOf("tax" to 1), LibTags.counts(m))
    }

    @Test fun tagsSurviveSaveAndLoad() {
        val s = LibState()
        s.tags["x"] = linkedSetOf("one", "two")
        val back = LibraryStore.parse(LibraryStore.serialize(s).lines())
        assertEquals(setOf("one", "two"), back.tags["x"])
    }

    @Test fun oldFilesWithoutTagsStillLoad() {
        val s = LibraryStore.parse(listOf("F\tWork", "T\tid\t#Bad Tag", "T\tid"))
        assertEquals(setOf("bad tag"), s.tags["id"])
        assertEquals(listOf("Work"), s.folders)
    }
}
