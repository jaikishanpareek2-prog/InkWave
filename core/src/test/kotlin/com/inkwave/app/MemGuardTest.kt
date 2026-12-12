package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MemGuardTest {
    @Test fun smallFilesFit() {
        assertTrue(MemGuard.pdfFits(10L * 1024 * 1024, 256L * 1024 * 1024))
        assertTrue(MemGuard.pdfFits(0L, 1L))
    }

    @Test fun bigFilesAreRefused() {
        assertFalse(MemGuard.pdfFits(40L * 1024 * 1024, 256L * 1024 * 1024))
        assertTrue(MemGuard.pdfFits(32L * 1024 * 1024, 256L * 1024 * 1024))
    }

    @Test fun pictureBytesDoNotOverflow() {
        assertEquals(36_000_000L, MemGuard.pictureBytes(3000, 3000))
        assertEquals(4L * 100_000 * 100_000, MemGuard.pictureBytes(100_000, 100_000))
    }
}
