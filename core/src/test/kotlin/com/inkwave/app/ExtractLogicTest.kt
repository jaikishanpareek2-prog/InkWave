package com.inkwave.app

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

class ExtractLogicTest {
    @Test fun imageNamePadsNumbers() {
        assertEquals("page003_02.jpg", ExtractLogic.imageName(3, 2, "jpg"))
        assertEquals("page120_10.png", ExtractLogic.imageName(120, 10, "png"))
    }

    @Test fun tinyPicturesAreSkipped() {
        assertFalse(ExtractLogic.worthSaving(10, 500))
        assertFalse(ExtractLogic.worthSaving(500, 3))
        assertTrue(ExtractLogic.worthSaving(24, 24))
    }

    @Test fun safeBaseKeepsLettersAndNeverEmpty() {
        assertEquals("My_file", ExtractLogic.safeBase("My file"))
        assertEquals("Договор_1", ExtractLogic.safeBase("Договор 1"))
        assertEquals("document", ExtractLogic.safeBase("///"))
    }
}
