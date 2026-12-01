package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ScanDraftTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun roundTripKeepsEdits() {
        val raw = tmp.newFolder("raw")
        val sig = tmp.newFolder("sig")
        val r1 = File(raw, "r1.jpg").also { it.writeText("x") }
        val sf = File(sig, "s1.png").also { it.writeText("x") }
        val p = ScanPage(r1, floatArrayOf(0.1f, 0.2f, 0.9f, 0.2f, 0.9f, 0.8f, 0.1f, 0.8f), 3, 90)
        p.auto = true
        p.blur = 4
        p.sigs.add(SigPlace(sf, 0.5f, 0.7f, 0.3f, 10f))
        p.marks.add(MarkItem(2, -65536, 6f, floatArrayOf(0.2f, 0.3f), "a\tb\nc\\d", 20f))
        val back = ScanDraft.parse(ScanDraft.serialize(listOf(p), true), raw, sig)
        assertNotNull(back)
        assertTrue(back!!.idMode)
        val q = back.pages.single()
        assertEquals(3, q.filter)
        assertEquals(90, q.rot)
        assertTrue(q.auto)
        assertEquals(4, q.blur)
        assertEquals(8, q.corners!!.size)
        assertEquals(1, q.sigs.size)
        assertEquals(0.7f, q.sigs[0].cy, 0f)
        assertEquals("a\tb\nc\\d", q.marks[0].text)
        assertEquals(-65536, q.marks[0].color)
    }

    @Test fun missingPictureIsDropped() {
        val raw = tmp.newFolder("raw")
        val sig = tmp.newFolder("sig")
        val a = File(raw, "a.jpg").also { it.writeText("x") }
        val b = File(raw, "b.jpg")
        val text = ScanDraft.serialize(listOf(ScanPage(a, null, 0, 0), ScanPage(b, null, 0, 0)), false)
        val back = ScanDraft.parse(text, raw, sig)!!
        assertEquals(1, back.pages.size)
        assertNull(back.pages[0].corners)
    }

    @Test fun damagedTextIsRefused() {
        val d = tmp.newFolder("d")
        assertNull(ScanDraft.parse("hello", d, d))
        assertNull(ScanDraft.parse("INKWAVE_DRAFT\t1\nP\tx\t-\tbad\t0\t0\t0\t0\t0", d, d))
    }

    @Test fun sweepKeepsFreshDraftButNotOld() {
        val cache = tmp.newFolder("cache")
        val raw = File(cache, "scan_raw").also { it.mkdirs() }
        File(raw, "r.jpg").writeText("x")
        ScanDraft.file(cache).writeText("x")
        TempFiles.sweepAll(cache)
        assertTrue(File(raw, "r.jpg").exists())
        ScanDraft.file(cache).setLastModified(System.currentTimeMillis() - ScanDraft.MAX_AGE_MS - 1000)
        TempFiles.sweepAll(cache)
        assertFalse(File(raw, "r.jpg").exists())
        assertFalse(ScanDraft.file(cache).exists())
    }
}
