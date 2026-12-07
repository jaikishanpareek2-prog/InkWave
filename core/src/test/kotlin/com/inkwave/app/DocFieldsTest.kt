package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocFieldsTest {
    @Test fun amounts() {
        assertEquals(1234.56, DocFields.parseAmount("1 234,56")!!, 0.001)
        assertEquals(1234.56, DocFields.parseAmount("1,234.56")!!, 0.001)
        assertEquals(12.5, DocFields.parseAmount("12.50")!!, 0.001)
        assertNull(DocFields.parseAmount("12"))
    }

    @Test fun dates() {
        assertEquals("2026-03-07", DocFields.findDate("Date 07.03.2026 12:30"))
        assertEquals("2025-12-31", DocFields.findDate("2025-12-31"))
        assertEquals("", DocFields.findDate("no date here"))
    }

    @Test fun receipt() {
        val r = DocFields.parseReceipt("GREEN MARKET\nTel 555 1234\n12/05/2026\nMilk 1L 2.40\nBread 1.80\nSUBTOTAL 4.20\nVAT 0.42\nTOTAL \$4.62\nThank you")
        assertEquals("GREEN MARKET", r.merchant)
        assertEquals("2026-05-12", r.date)
        assertEquals(4.62, r.total!!, 0.001)
        assertEquals(0.42, r.tax!!, 0.001)
        assertEquals("USD", r.currency)
        assertEquals(2, r.items.size)
    }

    @Test fun receiptRu() {
        val r = DocFields.parseReceipt("Магазин Ромашка\nХлеб 45,00\nМолоко 89,90\nИТОГО 134,90 руб")
        assertEquals("Магазин Ромашка", r.merchant)
        assertEquals(134.9, r.total!!, 0.001)
        assertEquals("RUB", r.currency)
    }

    @Test fun card() {
        val c = DocFields.parseCard("Anna Petrova\nSenior Designer\nStudio Nova Ltd\n+1 (555) 123-4567\nanna@nova.com\nwww.nova.com\n12 Main Street, Springfield")
        assertEquals("Anna Petrova", c.name)
        assertEquals("Senior Designer", c.title)
        assertEquals("Studio Nova Ltd", c.company)
        assertEquals(listOf("+1 (555) 123-4567"), c.phones)
        assertEquals(listOf("anna@nova.com"), c.emails)
        assertTrue(c.sites.any { it.contains("nova.com") })
        assertTrue(c.address.contains("Main Street"))
    }

    @Test fun csv() {
        val r = DocFields.parseReceipt("Shop\nTea 3.00\nTOTAL 3.00 EUR")
        assertTrue(DocFields.receiptCsv(r).contains("\"Shop\",,\"Tea\",3.00,EUR"))
    }
}
