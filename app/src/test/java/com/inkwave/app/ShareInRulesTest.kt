package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Test

class ShareInRulesTest {
    @Test fun pdfAndPicturesAreAccepted() {
        assertEquals(ShareInRules.Kind.PDF, ShareInRules.kindOf("application/pdf"))
        assertEquals(ShareInRules.Kind.PDF, ShareInRules.kindOf("Application/PDF"))
        assertEquals(ShareInRules.Kind.PICTURES, ShareInRules.kindOf("image/jpeg"))
        assertEquals(ShareInRules.Kind.PICTURES, ShareInRules.kindOf("image/*"))
    }

    @Test fun everythingElseIsRefused() {
        assertEquals(ShareInRules.Kind.NONE, ShareInRules.kindOf(null))
        assertEquals(ShareInRules.Kind.NONE, ShareInRules.kindOf(""))
        assertEquals(ShareInRules.Kind.NONE, ShareInRules.kindOf("text/plain"))
        assertEquals(ShareInRules.Kind.NONE, ShareInRules.kindOf("application/zip"))
        assertEquals(ShareInRules.Kind.NONE, ShareInRules.kindOf("video/mp4"))
    }
}
