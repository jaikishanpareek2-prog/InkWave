package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LibraryStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun state(): LibState {
        val s = LibState()
        s.folders.add("Work")
        s.folders.add("Home")
        s.favs.add("s1")
        s.folderOf["s2"] = "Work"
        return s
    }

    @Test fun writeThenReadGivesTheSameLibrary() {
        val f = File(tmp.newFolder(), "library.txt")
        assertTrue(LibraryStore.write(f, state()))
        val r = LibraryStore.read(f)
        assertEquals(listOf("Work", "Home"), r.folders)
        assertEquals(setOf("s1"), r.favs)
        assertEquals("Work", r.folderOf["s2"])
        assertFalse(File(f.parentFile, "library.txt.tmp").exists())
    }

    @Test fun theLineFormatIsUnchanged() {
        assertEquals("F\tWork\nF\tHome\nV\ts1\nS\ts2\tWork\n", LibraryStore.serialize(state()))
    }

    @Test fun anOldFileStillLoads() {
        val f = File(tmp.newFolder(), "library.txt")
        f.writeText("F\tTrips\nV\ta\nS\tb\tTrips\nnonsense line\n\n")
        val r = LibraryStore.read(f)
        assertEquals(listOf("Trips"), r.folders)
        assertEquals(setOf("a"), r.favs)
        assertEquals("Trips", r.folderOf["b"])
    }

    @Test fun theListBeforeTheLastSaveIsKept() {
        val f = File(tmp.newFolder(), "library.txt")
        LibraryStore.write(f, state())
        val second = LibState()
        second.folders.add("Only")
        LibraryStore.write(f, second)
        assertEquals(listOf("Only"), LibraryStore.read(f).folders)
        assertEquals(listOf("Work", "Home"), LibraryStore.parse(File(f.parentFile, "library.txt.bak").readLines()).folders)
    }

    @Test fun anUnreadableMainFileFallsBackToTheSpareCopy() {
        val dir = tmp.newFolder()
        val f = File(dir, "library.txt")
        LibraryStore.write(f, state())
        LibraryStore.write(f, state())
        f.delete()
        File(dir, "library.txt").mkdir() // a folder where the file should be: reading it fails
        val r = LibraryStore.read(f)
        assertEquals(listOf("Work", "Home"), r.folders)
    }

    @Test fun nothingAtAllGivesAnEmptyLibrary() {
        val r = LibraryStore.read(File(tmp.newFolder(), "library.txt"))
        assertTrue(r.folders.isEmpty() && r.favs.isEmpty() && r.folderOf.isEmpty())
    }

    @Test fun tabsAndLineBreaksInNamesCannotBreakTheFormat() {
        val s = LibState()
        s.folders.add("A\tB\nC")
        val f = File(tmp.newFolder(), "library.txt")
        LibraryStore.write(f, s)
        val r = LibraryStore.read(f)
        assertEquals(listOf("A B C"), r.folders)
    }

    @Test fun aFailedWriteLeavesTheOldListUntouched() {
        val dir = tmp.newFolder()
        val f = File(dir, "library.txt")
        LibraryStore.write(f, state())
        File(dir, "library.txt.tmp").mkdir() // blocks the temporary file
        assertFalse(LibraryStore.write(f, LibState()))
        assertEquals(listOf("Work", "Home"), LibraryStore.read(f).folders)
    }
}
