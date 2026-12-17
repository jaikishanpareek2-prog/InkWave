package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Test

class CodeParseMailtoTest {
    @Test fun brokenEscapeDoesNotCrash() {
        val info = CodeParse.parse("mailto:a@b.com?subject=100%&body=%zz")
        assertEquals(CodeKind.EMAIL, info.kind)
    }
}
