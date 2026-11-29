package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class LockoutLogicTest {
    @Test fun noWaitBeforeTheFifthWrongTry() {
        for (f in 0..4) assertEquals(0L, LockoutLogic.afterFail(f, 1000L, 7).waitMs)
    }

    @Test fun fifthWrongTryWaitsThirtySecondsOnTheElapsedClock() {
        val s = LockoutLogic.afterFail(5, 100_000L, 3)
        assertEquals(30_000L, LockoutLogic.check(s, 100_000L, 3).first)
        assertEquals(20_000L, LockoutLogic.check(s, 110_000L, 3).first)
        assertEquals(0L, LockoutLogic.check(s, 130_000L, 3).first)
    }

    @Test fun unchangedStateIsReturnedAsIsWhileWaiting() {
        val s = LockoutLogic.afterFail(5, 100_000L, 3)
        assertSame(s, LockoutLogic.check(s, 110_000L, 3).second)
    }

    @Test fun finishedWaitIsClearedAndDoesNotRestartAfterARestart() {
        val s = LockoutLogic.afterFail(5, 100_000L, 3)
        val r = LockoutLogic.check(s, 131_000L, 3)
        assertEquals(0L, r.first)
        assertEquals(0L, LockoutLogic.check(r.second, 5_000L, 4).first)
    }

    @Test fun restartOfThePhoneStartsTheWaitAgain() {
        val s = LockoutLogic.afterFail(7, 500_000L, 3)
        assertEquals(20_000L, LockoutLogic.check(s, 600_000L, 3).first)
        val r = LockoutLogic.check(s, 10_000L, 4)
        assertEquals(120_000L, r.first)
        assertEquals(60_000L, LockoutLogic.check(r.second, 70_000L, 4).first)
    }

    @Test fun elapsedTimeGoingBackWithUnknownBootCountCountsAsARestart() {
        val s = LockoutLogic.afterFail(5, 900_000L, -1)
        assertEquals(30_000L, LockoutLogic.check(s, 1_000L, -1).first)
    }

    @Test fun waitIsNeverLongerThanTheLongestWait() {
        val s = LockoutLogic.State(9, 50_000_000L, 50_000_000L, 1, 0L)
        assertEquals(LockoutLogic.MAX_WAIT_MS, LockoutLogic.check(s, 1_000L, 1).first)
    }

    @Test fun tenMinutesAfterNineWrongTries() {
        assertEquals(600_000L, LockoutLogic.afterFail(9, 0L, 1).waitMs)
        assertEquals(600_000L, LockoutLogic.afterFail(40, 0L, 1).waitMs)
    }
}
