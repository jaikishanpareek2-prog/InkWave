package com.inkwave.app

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PathGuardTest {
    private val base = File("/tmp/pg/scans")

    @Test fun childIsInside() = assertTrue(PathGuard.inside(base, File(base, "a/b.pdf")))
    @Test fun siblingWithSamePrefixIsOutside() = assertFalse(PathGuard.inside(base, File("/tmp/pg/scans-evil/b.pdf")))
    @Test fun dotDotEscapes() = assertFalse(PathGuard.inside(base, File(base, "../x.pdf")))
    @Test fun baseItselfIsOutside() = assertFalse(PathGuard.inside(base, base))
}
