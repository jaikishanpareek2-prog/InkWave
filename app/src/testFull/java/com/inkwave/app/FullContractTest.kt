package com.inkwave.app

import org.junit.Assert.assertTrue
import org.junit.Test

/** The full version offers every online helper. */
class FullContractTest {
    @Test fun onlinePartsAreOn() {
        assertTrue(QrOnline.available)
        assertTrue(MetaOnline.available)
        assertTrue(CloudDav.available)
        assertTrue(Fx.available)
        assertTrue(NameOnline.available)
        assertTrue(PackFetch.available)
        assertTrue(TranslateOnline.available)
        assertTrue(CompareOnline.available)
        assertTrue(WebOnline.available)
    }
}
