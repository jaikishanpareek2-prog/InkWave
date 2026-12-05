package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StampTest {
    @Test fun straightWatermarkFitsThePageWidth() {
        for (sel in 0..2) {
            val g = Stamp.wmGeom(1, sel, 900f, 600f, 800f)
            assertTrue(g.size * 900f / 100f <= 600f * 0.9f + 0.5f)
            assertEquals(0f, g.rot, 0f)
            assertEquals(400f, g.cy, 0.01f)
        }
        assertEquals(144f, Stamp.wmGeom(2, 1, 900f, 600f, 800f).cy, 0.01f)
    }

    @Test fun diagonalWatermarkIsCappedAndTilted() {
        val g = Stamp.wmGeom(0, 2, 50f, 600f, 800f)
        assertTrue(g.size <= 600f * 0.30f + 0.01f)
        assertEquals(-40f, g.rot, 0f)
        assertEquals(300f, g.cx, 0.01f)
    }

    @Test fun strengthMakesItDarker() {
        assertTrue(Stamp.wmAlpha(0) < Stamp.wmAlpha(1) && Stamp.wmAlpha(1) < Stamp.wmAlpha(2))
    }

    @Test fun numberingStartsWhereYouSay() {
        assertEquals(Pair<Int?, Int>(5, 14), Stamp.numberFor(0, 10, 5, false))
        assertEquals(Pair<Int?, Int>(14, 14), Stamp.numberFor(9, 10, 5, false))
        assertEquals(Pair<Int?, Int>(null, 10), Stamp.numberFor(0, 10, 2, true))
        assertEquals(Pair<Int?, Int>(2, 10), Stamp.numberFor(1, 10, 2, true))
    }

    @Test fun numberTexts() {
        assertEquals("7", Stamp.numText(0, 7, 12, false))
        assertEquals("Page 7", Stamp.numText(1, 7, 12, false))
        assertEquals("7 / 12", Stamp.numText(2, 7, 12, false))
        assertEquals("Стр. 7 из 12", Stamp.numText(3, 7, 12, true))
    }

    @Test fun anchorsSitInTheRightCorners() {
        val tl = Stamp.numAnchor(0, 600f, 800f, 20f)
        assertEquals(0, tl.third)
        assertTrue(tl.first < 100f && tl.second < 100f)
        val br = Stamp.numAnchor(5, 600f, 800f, 20f)
        assertEquals(2, br.third)
        assertTrue(br.first > 500f && br.second > 700f)
        val bc = Stamp.numAnchor(4, 600f, 800f, 20f)
        assertEquals(300f, bc.first, 0.01f)
        assertEquals(1, bc.third)
    }
}

class ProtectRulesTest {
    @Test fun noLimitsKeepsOnePassword() {
        assertEquals("secret", ProtectRules.ownerFor("secret", ProtectOpts(), { "x" }))
    }

    @Test fun limitsGetADifferentOwnerPassword() {
        val o = ProtectRules.ownerFor("secret", ProtectOpts(print = false), { "ownerpw" })
        assertEquals("ownerpw", o)
        assertTrue(ProtectRules.randomPassword().length == 20)
        assertTrue(ProtectRules.randomPassword() != ProtectRules.randomPassword())
    }

    @Test fun permissionsFollowTheChoices() {
        val ap = ProtectRules.apply(com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission(), ProtectOpts(print = false, copy = false, edit = true))
        assertTrue(!ap.canPrint() && !ap.canExtractContent())
        assertTrue(ap.canModify() && ap.canExtractForAccessibility())
    }
}
