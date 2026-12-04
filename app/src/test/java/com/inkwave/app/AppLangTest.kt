package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLangTest {
    @Test fun choiceDecidesLanguage() {
        assertEquals("en", AppLang.codeFor("en", "ru"))
        assertEquals("ru", AppLang.codeFor("ru", "en"))
        assertEquals("de", AppLang.codeFor("system", "de"))
        assertEquals("ru", AppLang.codeFor("garbage", "ru"))
    }
}
