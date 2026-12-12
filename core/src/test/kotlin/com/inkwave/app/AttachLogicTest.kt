package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AttachLogicTest {
    @Test fun safeNameRemovesFoldersAndBadSigns() {
        assertEquals("invoice.xml", AttachLogic.safeName("../../etc/invoice.xml"))
        assertEquals("a_b.txt", AttachLogic.safeName("a:b.txt"))
        assertEquals("c.pdf", AttachLogic.safeName("C:\\docs\\c.pdf"))
        assertEquals("file", AttachLogic.safeName("..."))
        assertEquals("file", AttachLogic.safeName(""))
    }

    @Test fun longNamesKeepTheirEnding() {
        val n = AttachLogic.safeName("x".repeat(300) + ".pdf")
        assertEquals(120, n.length)
        assertTrue(n.endsWith(".pdf"))
    }

    @Test fun uniqueNameAddsNumbers() {
        assertEquals("a.txt", AttachLogic.uniqueName("a.txt", emptySet()))
        assertEquals("a (2).txt", AttachLogic.uniqueName("a.txt", setOf("a.txt")))
        assertEquals("a (3).txt", AttachLogic.uniqueName("a.txt", setOf("A.TXT", "a (2).txt")))
        assertEquals("noext (2)", AttachLogic.uniqueName("noext", setOf("noext")))
    }

    @Test fun mimeAndSize() {
        assertEquals("application/pdf", AttachLogic.mimeFor("a.PDF"))
        assertEquals("application/octet-stream", AttachLogic.mimeFor("a.bin"))
        assertEquals("512 B", AttachLogic.sizeText(512))
        assertEquals("1.5 KB", AttachLogic.sizeText(1536))
        assertEquals("2.0 MB", AttachLogic.sizeText(2L * 1024 * 1024))
    }
}
