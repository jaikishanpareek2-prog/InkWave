package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLockLockoutTest {
    @Test fun noWaitBeforeFifthWrongTry() {
        for (f in 0..4) assertEquals(0L, AppLockPrefs.waitMsForFails(f))
    }
    @Test fun waitsGrowWithWrongTries() {
        assertEquals(30000L, AppLockPrefs.waitMsForFails(5))
        assertEquals(30000L, AppLockPrefs.waitMsForFails(6))
        assertEquals(120000L, AppLockPrefs.waitMsForFails(7))
        assertEquals(120000L, AppLockPrefs.waitMsForFails(8))
        assertEquals(600000L, AppLockPrefs.waitMsForFails(9))
        assertEquals(600000L, AppLockPrefs.waitMsForFails(50))
    }
    @Test fun neverLongerThanTheLongestWait() {
        assertEquals(AppLockPrefs.MAX_WAIT_MS, AppLockPrefs.waitMsForFails(1000))
    }
}
