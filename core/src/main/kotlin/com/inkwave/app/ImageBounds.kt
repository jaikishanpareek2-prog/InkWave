package com.inkwave.app

/** Picture size rules that keep a decoded image within a limit. Pure, so the boundaries are tested. */
object ImageBounds {
    /** Power of two that decodes the picture as small as possible while the longest side stays at or above [maxSide]. */
    fun sampleSize(w: Int, h: Int, maxSide: Int): Int {
        if (w <= 0 || h <= 0 || maxSide <= 0) return 1
        var s = 1
        var longest = maxOf(w, h)
        while (longest / 2 >= maxSide) {
            s *= 2
            longest /= 2
        }
        return s
    }

    /** The size of a decoded picture after sampling by [sample] (the way Android rounds it). */
    fun sampled(w: Int, h: Int, sample: Int): IntArray {
        val s = maxOf(1, sample)
        return intArrayOf(maxOf(1, (w + s - 1) / s), maxOf(1, (h + s - 1) / s))
    }

    /** Final width and height with the longest side at most [maxSide], keeping the shape. Unchanged when already small enough. */
    fun fit(w: Int, h: Int, maxSide: Int): IntArray {
        if (w <= 0 || h <= 0 || maxSide <= 0) return intArrayOf(maxOf(w, 1), maxOf(h, 1))
        val longest = maxOf(w, h)
        if (longest <= maxSide) return intArrayOf(w, h)
        val k = maxSide.toDouble() / longest
        return intArrayOf(maxOf(1, Math.round(w * k).toInt()).coerceAtMost(maxSide), maxOf(1, Math.round(h * k).toInt()).coerceAtMost(maxSide))
    }
}
