package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ScanTrashTest {
    @get:Rule val tmp = TemporaryFolder()

    private val day = 24L * 60L * 60L * 1000L

    private fun makeScan(root: File, id: String, name: String = "Invoice") {
        val d = File(File(root, "scans"), id)
        d.mkdirs()
        File(d, "meta.txt").writeText(name + "\n1000\n3\n")
        File(d, "scan.pdf").writeText("pdf")
    }

    @Test fun trashMovesTheScanAndKeepsItsFiles() {
        val root = tmp.newFolder()
        makeScan(root, "s1")
        assertTrue(ScanTrash.trash(root, "s1", "Work", true, 5000L))
        assertFalse(File(File(root, "scans"), "s1").exists())
        assertTrue(File(File(ScanTrash.dir(root), "s1"), "scan.pdf").exists())
        val l = ScanTrash.list(root, 6000L)
        assertEquals(1, l.size)
        assertEquals("Invoice", l[0].name)
        assertEquals(3, l[0].pages)
        assertEquals("Work", l[0].folder)
        assertTrue(l[0].favorite)
        assertEquals(5000L, l[0].deletedAt)
    }

    @Test fun restoreBringsItBackAndRemovesTheNote() {
        val root = tmp.newFolder()
        makeScan(root, "s1")
        ScanTrash.trash(root, "s1", null, false, 1L)
        assertTrue(ScanTrash.restore(root, "s1"))
        val back = File(File(root, "scans"), "s1")
        assertTrue(File(back, "scan.pdf").exists())
        assertFalse(File(back, "trash.txt").exists())
        assertTrue(ScanTrash.list(root, 2L).isEmpty())
    }

    @Test fun restoreNeverOverwritesAnExistingScan() {
        val root = tmp.newFolder()
        makeScan(root, "s1")
        ScanTrash.trash(root, "s1", null, false, 1L)
        makeScan(root, "s1", "Newer")
        assertFalse(ScanTrash.restore(root, "s1"))
        assertEquals("Newer", File(File(File(root, "scans"), "s1"), "meta.txt").readLines()[0])
        assertEquals(1, ScanTrash.list(root, 2L).size)
    }

    @Test fun trashOfMissingScanChangesNothing() {
        val root = tmp.newFolder()
        assertFalse(ScanTrash.trash(root, "nope", null, false, 1L))
        assertTrue(ScanTrash.list(root, 1L).isEmpty())
    }

    @Test fun unsafeIdsAreRefused() {
        val root = tmp.newFolder()
        makeScan(root, "s1")
        assertFalse(ScanTrash.trash(root, "../scans/s1", null, false, 1L))
        assertFalse(ScanTrash.trash(root, "..", null, false, 1L))
        assertFalse(ScanTrash.restore(root, "a/b"))
        assertFalse(ScanTrash.deleteForever(root, ""))
        assertTrue(File(File(root, "scans"), "s1").exists())
    }

    @Test fun purgeRemovesOnlyScansOlderThanThirtyDays() {
        val root = tmp.newFolder()
        makeScan(root, "old")
        makeScan(root, "fresh")
        val now = 100L * day
        ScanTrash.trash(root, "old", null, false, now - 31 * day)
        ScanTrash.trash(root, "fresh", null, false, now - 29 * day)
        assertEquals(1, ScanTrash.purgeExpired(root, now))
        val left = ScanTrash.list(root, now)
        assertEquals(listOf("fresh"), left.map { it.id })
    }

    @Test fun daysLeftCountsDownAndNeverGoesNegative() {
        assertEquals(30, ScanTrash.daysLeft(0L, 0L))
        assertEquals(29, ScanTrash.daysLeft(0L, day))
        assertEquals(1, ScanTrash.daysLeft(0L, 29 * day))
        assertEquals(0, ScanTrash.daysLeft(0L, 90 * day))
        assertTrue(ScanTrash.isExpired(0L, 30 * day))
        assertFalse(ScanTrash.isExpired(0L, 30 * day - 1))
    }

    @Test fun deleteForeverAndEmpty() {
        val root = tmp.newFolder()
        makeScan(root, "a")
        makeScan(root, "b")
        ScanTrash.trash(root, "a", null, false, 1L)
        ScanTrash.trash(root, "b", null, false, 1L)
        assertTrue(ScanTrash.deleteForever(root, "a"))
        assertEquals(1, ScanTrash.list(root, 2L).size)
        ScanTrash.empty(root)
        assertTrue(ScanTrash.list(root, 2L).isEmpty())
        assertNull(ScanTrash.list(root, 2L).firstOrNull())
    }
}
