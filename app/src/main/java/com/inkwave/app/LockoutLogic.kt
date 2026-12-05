package com.inkwave.app

/**
 * The rules for waiting after wrong PIN tries, kept free of Android parts so they can be tested with a fake clock.
 * [now] is the phone's elapsed time since boot (changing the clock or date does not move it).
 * [boot] is the boot counter of the phone, or -1 when it is not known.
 */
object LockoutLogic {
    const val MAX_WAIT_MS = 600000L

    class State(val fails: Int, val untilElapsed: Long, val waitMs: Long, val boot: Int, val savedElapsed: Long)

    /** Wait after the given number of wrong tries in a row. */
    fun waitMsForFails(fails: Int): Long = when {
        fails >= 9 -> 600000L
        fails >= 7 -> 120000L
        fails >= 5 -> 30000L
        else -> 0L
    }

    fun afterFail(fails: Int, now: Long, boot: Int): State {
        val w = waitMsForFails(fails)
        return State(fails, if (w > 0L) now + w else 0L, w, boot, now)
    }

    /** Returns the wait that is left and the state to keep (the same object when nothing changed). */
    fun check(s: State, now: Long, boot: Int): Pair<Long, State> {
        if (s.waitMs <= 0L || s.untilElapsed <= 0L) return 0L to s
        val rebooted = (boot != -1 && s.boot != -1 && boot != s.boot) || now < s.savedElapsed
        if (rebooted) {
            // After a restart the wait starts again, never longer than the longest wait.
            val w = s.waitMs.coerceIn(0L, MAX_WAIT_MS)
            return w to State(s.fails, now + w, w, boot, now)
        }
        val left = (s.untilElapsed - now).coerceIn(0L, MAX_WAIT_MS)
        if (left == 0L) return 0L to State(s.fails, 0L, 0L, boot, now)
        return left to s
    }
}

/** How long the app may stay open after you leave it, before the PIN is asked again. */
object LockDelay {
    /** Choices in milliseconds. 0 means lock at once. */
    val CHOICES = longArrayOf(0L, 30000L, 60000L, 300000L, 900000L)

    /** [left] and [now] are the phone's elapsed time since boot. A clock that went backwards (a restart) never keeps the app open. */
    fun keepUnlocked(delayMs: Long, left: Long, now: Long): Boolean =
        delayMs > 0L && left > 0L && now >= left && now - left < delayMs

    fun valid(ms: Long): Long = if (CHOICES.contains(ms)) ms else 0L
}
