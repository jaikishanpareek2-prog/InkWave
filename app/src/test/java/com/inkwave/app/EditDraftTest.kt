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

class EditDraftTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun sample(): List<EPage> {
        val a = EPage(0)
        a.items.add(EItem(1, -1, 10.5f, 20f, 100f, 30f, "Hello\tworld\nline two \\ end", 14f, true, false, -16777216, 1, 2, 0, false, -1, 3f))
        a.items.add(EItem(2, -1, 5f, 6f, 70f, 80f, "", 0f, false, false, 0, 0, 0, 7, false, -1, 0f))
        val b = EPage(2)
        b.items.add(EItem(0, 4, 1f, 2f, 3f, 4f, "Changed", 12f, false, true, -65536, 0, 1, 0, true, -256, 0.5f))
        return listOf(a, b, EPage(1))
    }

    @Test fun roundTripKeepsEverything() {
        val back = EditDraft.parse(EditDraft.serialize(sample(), 9))
        assertNotNull(back)
        assertEquals(9, back!!.imgSeq)
        assertEquals(listOf(7), back.imgIds)
        assertEquals(listOf(0, 2, 1), back.pages.map { it.src })
        val e = back.pages[0].items[0]
        assertEquals("Hello\tworld\nline two \\ end", e.text)
        assertEquals(10.5f, e.x, 0f)
        assertTrue(e.bold)
        assertFalse(e.italic)
        val c = back.pages[1].items[0]
        assertEquals(4, c.block)
        assertTrue(c.deleted && c.italic)
        assertEquals(-256, c.bg)
        assertEquals(0, back.pages[2].items.size)
    }

    @Test fun damagedDraftIsRejected() {
        assertNull(EditDraft.parse("nonsense"))
        assertNull(EditDraft.parse("INKWAVE_EDIT\t1\nT\t1\t2"))
        assertNull(EditDraft.parse("INKWAVE_EDIT\t1\nG\tx"))
        assertNull(EditDraft.parse("INKWAVE_EDIT\t1\nQ\t1\n"))
    }

    @Test fun draftNeedsBothFilesAndExpires() {
        assertFalse(EditDraft.keep(tmp.root))
        val d = EditDraft.dir(tmp.root).also { it.mkdirs() }
        File(d, EditDraft.STATE).writeText("x")
        assertFalse(EditDraft.keep(tmp.root))
        File(d, EditDraft.SRC).writeText("pdf")
        assertTrue(EditDraft.keep(tmp.root))
        assertFalse(EditDraft.keep(tmp.root, System.currentTimeMillis() + EditDraft.MAX_AGE_MS + 1000))
        assertFalse(d.exists())
    }

    @Test fun annotationRules() {
        assertTrue(PdfKeep.keepSubtype("Highlight", false))
        assertTrue(PdfKeep.keepSubtype("Link", true))
        assertFalse(PdfKeep.keepSubtype("Link", false))
        assertFalse(PdfKeep.keepSubtype("Widget", false))
        assertFalse(PdfKeep.keepSubtype("Popup", false))
        assertFalse(PdfKeep.keepSubtype(null, false))
    }
}
