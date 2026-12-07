package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagLogTest {
    @Test fun whereUsesFirstInkWaveFrame() {
        val f = listOf("android.graphics.BitmapFactory.nativeDecode(BitmapFactory.java:10)", "com.inkwave.app.Tools.run(Tools.kt:123)", "com.inkwave.app.Main.go(Main.kt:9)")
        assertEquals("Tools.kt:123", DiagLog.whereOf(f))
        assertEquals("unknown", DiagLog.whereOf(listOf("java.lang.Thread.run(Thread.java:1)")))
    }

    @Test fun lineHasNoMessage() {
        assertEquals("2026-12-07 13:50  IOException  Tools.kt:1", DiagLog.line("2026-12-07 13:50", "java.io.IOException", "Tools.kt:1"))
    }

    @Test fun logIsTrimmed() {
        var l = emptyList<String>()
        for (i in 1..80) l = DiagLog.append(l, "x$i")
        assertEquals(DiagLog.MAX_LINES, l.size)
        assertEquals("x80", l.last())
        assertEquals("x21", l.first())
    }

    @Test fun rethrowRules() {
        assertTrue(DiagLog.mustRethrow(StackOverflowError()))
        assertTrue(DiagLog.mustRethrow(NoClassDefFoundError()))
        assertFalse(DiagLog.mustRethrow(OutOfMemoryError()))
        assertFalse(DiagLog.mustRethrow(IllegalStateException()))
    }
}
