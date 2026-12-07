package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceChecksTest {
    @Test fun dataIsComplete() {
        assertEquals(DeviceChecks.ALL.size, DeviceChecks.ALL.map { it.id }.toSet().size)
        for (c in DeviceChecks.ALL) {
            assertTrue(c.en.isNotBlank() && c.ru.isNotBlank() && c.area.isNotBlank())
            assertTrue(c.ru.any { it in 'а'..'я' || it in 'А'..'Я' })
        }
    }

    @Test fun notDoneListsOnlyOpenOnes() {
        val all = DeviceChecks.ALL.map { it.id }.toSet()
        assertEquals("Everything checked.", DeviceChecks.notDone(all, false))
        val t = DeviceChecks.notDone(all - "qr", false)
        assertEquals(1, t.lines().size)
        assertTrue(t.contains("QR"))
    }
}
