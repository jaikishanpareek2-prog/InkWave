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
    }

    @Test fun noRatesNoEdits() {
        org.junit.Assert.assertNull(Fx.rate("EUR", "USD"))
        org.junit.Assert.assertNull(NameOnline.check("Hello", false))
    }
}
