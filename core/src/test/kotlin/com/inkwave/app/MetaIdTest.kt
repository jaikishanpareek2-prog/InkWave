package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MetaIdTest {
    @Test fun isbns() {
        assertEquals(MetaId.Kind.ISBN, MetaId.detect("978-0-306-40615-7")!!.kind)
        assertEquals("0306406152", MetaId.detect("ISBN 0-306-40615-2")!!.value)
        assertEquals("080442957X", MetaId.detect("0-8044-2957-X")!!.value)
    }

    @Test fun badChecksum() {
        assertNull(MetaId.detect("978-0-306-40615-8"))
        assertNull(MetaId.detect("12345"))
        assertNull(MetaId.detect(""))
    }

    @Test fun dois() {
        assertEquals("10.1038/nature12373", MetaId.detect("https://doi.org/10.1038/nature12373")!!.value)
        assertEquals(MetaId.Kind.DOI, MetaId.detect("doi: 10.1000/xyz123.")!!.kind)
        assertEquals("10.1000/xyz123", MetaId.detect("doi: 10.1000/xyz123.")!!.value)
    }
}
