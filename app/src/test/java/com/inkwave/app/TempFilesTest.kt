package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TempFilesTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun everyRunGetsItsOwnFile() {
        val cache = tmp.newFolder()
        val a = TempFiles.fresh(cache, "tool", ".pdf")
        val b = TempFiles.fresh(cache, "tool", ".pdf")
        assertNotEquals(a.absolutePath, b.absolutePath)
        assertTrue(a.name.endsWith(".pdf"))
        assertEquals(TempFiles.dir(cache).absolutePath, a.parentFile?.absolutePath)
    }

    @Test fun deleteAcceptsNullAndMissingFiles() {
        val cache = tmp.newFolder()
        TempFiles.delete(null)
        TempFiles.delete(File(cache, "nope.pdf"))
        val a = TempFiles.fresh(cache, "t", ".pdf")
        TempFiles.delete(a)
        assertFalse(a.exists())
    }

    @Test fun sweepRemovesOldTempFilesAndNothingElse() {
        val cache = tmp.newFolder()
        TempFiles.fresh(cache, "tool", ".pdf")
        File(cache, "inkwave_tmp.pdf").writeText("x")
        File(cache, "office_save.pdf").writeText("x")
        File(cache, "sign_page.jpg").writeText("x")
        File(cache, "inkwave-auto-backup.zip").writeText("x")
        File(File(cache, "inkwave-restore-stage"), "a").apply { parentFile?.mkdirs(); writeText("x") }
        File(File(cache, "scan_raw"), "r1.jpg").apply { parentFile?.mkdirs(); writeText("x") }
        val keep = File(cache, "something_else.bin")
        keep.writeText("keep")
        assertTrue(TempFiles.sweepAll(cache) >= 6)
        assertFalse(File(cache, "inkwave_tmp.pdf").exists())
        assertFalse(File(cache, "office_save.pdf").exists())
        assertFalse(File(cache, "sign_page.jpg").exists())
        assertFalse(File(cache, "inkwave-auto-backup.zip").exists())
        assertFalse(File(cache, "inkwave-restore-stage").exists())
        assertTrue(TempFiles.dir(cache).listFiles()!!.isEmpty())
        assertTrue(File(cache, "scan_raw").listFiles()!!.isEmpty())
        assertTrue(keep.exists())
    }
}
