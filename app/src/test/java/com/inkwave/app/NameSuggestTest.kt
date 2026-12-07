package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NameSuggestTest {
    @Test fun receipt() {
        val r = NameSuggest.suggest("GREEN MARKET\nCashier 4\n12/05/2026\nMilk 2.40\nTOTAL 2.40", false, "2026-12-07")!!
        assertEquals(NameSuggest.Kind.RECEIPT, r.kind)
        assertEquals("Receipt GREEN MARKET · 2026-05-12", r.name)
        assertEquals("receipts", r.tag)
    }

    @Test fun invoiceRu() {
        val r = NameSuggest.suggest("ООО Ромашка\nСчёт на оплату № 5\nК оплате 1 000,00", true, "2026-12-07")!!
        assertEquals(NameSuggest.Kind.INVOICE, r.kind)
        assertEquals("счета", r.tag)
        assertEquals(true, r.name.startsWith("Счёт ООО Ромашка"))
    }

    @Test fun idUsesScanDate() {
        val r = NameSuggest.suggest("PASSPORT\nDate of birth 01.02.1990", false, "2026-12-07")!!
        assertEquals("ID document · 2026-12-07", r.name)
        assertEquals("ids", r.tag)
    }

    @Test fun otherUsesTitle() {
        val r = NameSuggest.suggest("Meeting notes for the board\nSome text", false, "2026-12-07")!!
        assertEquals(NameSuggest.Kind.OTHER, r.kind)
        assertNull(r.tag)
        assertEquals("Meeting notes for the board · 2026-12-07", r.name)
    }

    @Test fun nothing() {
        assertNull(NameSuggest.suggest("   \n 12 ", false, "2026-12-07"))
    }
}
