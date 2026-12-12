package com.inkwave.app

import org.junit.Assert.assertFalse
import org.junit.Test

/** The free version has no internet permission, so every online helper must say it is not available. */
class FreeContractTest {
    @Test fun noOnlineParts() {
        assertFalse(QrOnline.available)
        assertFalse(MetaOnline.available)
        assertFalse(CloudDav.available)
        assertFalse(Fx.available)
        assertFalse(NameOnline.available)
        assertFalse(PackFetch.available)
        assertFalse(TranslateOnline.available)
        assertFalse(CompareOnline.available)
        assertFalse(WebOnline.available)
    }

    @Test fun noRatesNoEdits() {
        org.junit.Assert.assertNull(Fx.rate("EUR", "USD"))
        org.junit.Assert.assertNull(NameOnline.check("Hello", false))
        org.junit.Assert.assertNull(TranslateOnline.translate("Hello", "en", "ru", 0, "", "").text)
    }
}
