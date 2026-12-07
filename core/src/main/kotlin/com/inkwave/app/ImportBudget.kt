package com.inkwave.app

/** Estimates how much room a PDF import needs, so it can be refused or made smaller before it starts. Pure. */
object ImportBudget {
    const val MARGIN = 50L * 1024 * 1024
    const val MIN_FREE_DURING = 30L * 1024 * 1024
    val SIDES = intArrayOf(1800, 1200, 800)

    /** A cautious guess of the size of one page picture saved as JPEG with the long side [side] (a page is about 1.4 times as long as wide). */
    fun bytesPerPage(side: Int): Long {
        val px = side.toLong() * (side / 1.4).toLong()
        return (px * 0.45).toLong() + 20_000
    }

    fun needed(pages: Int, originalBytes: Long, side: Int): Long = originalBytes + pages.toLong() * bytesPerPage(side) + MARGIN

    /** The biggest picture size that fits in [freeBytes], or 0 when even the smallest does not. */
    fun chooseSide(pages: Int, originalBytes: Long, freeBytes: Long): Int {
        for (s in SIDES) if (needed(pages, 0, s) <= freeBytes) return s
        return 0
    }

    fun mb(bytes: Long): Long = (bytes + 1024 * 1024 - 1) / (1024 * 1024)
}
