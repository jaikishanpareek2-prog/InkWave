package com.inkwave.app

/** Plans for cutting a PDF into parts. Pages are 0 based; a part is a range of pages. */
object SplitPlan {
    class Part(val from: Int, val to: Int) {
        val count: Int get() = to - from + 1
    }

    /** Every [n] pages one part. */
    fun everyN(total: Int, n: Int): List<Part> {
        if (total <= 0) return emptyList()
        val step = n.coerceAtLeast(1)
        val out = ArrayList<Part>()
        var s = 0
        while (s < total) { out.add(Part(s, minOf(total - 1, s + step - 1))); s += step }
        return out
    }

    /** A new part starts at each page in [starts]. Pages before the first start form their own part. */
    fun byStarts(total: Int, starts: List<Int>): List<Part> {
        if (total <= 0) return emptyList()
        val cuts = (starts.filter { it in 1 until total } + 0).distinct().sorted()
        val out = ArrayList<Part>()
        for ((i, s) in cuts.withIndex()) out.add(Part(s, (if (i + 1 < cuts.size) cuts[i + 1] else total) - 1))
        return out
    }

    /** Cuts at blank pages. The blank pages are left out of the parts. Empty parts are not made. */
    fun atBlanks(total: Int, blank: BooleanArray): List<Part> {
        val out = ArrayList<Part>()
        var s = -1
        for (i in 0 until total) {
            if (blank.getOrElse(i) { false }) {
                if (s >= 0) { out.add(Part(s, i - 1)); s = -1 }
            } else if (s < 0) s = i
        }
        if (s >= 0) out.add(Part(s, total - 1))
        return out
    }

    /** First guess of how many pages fit in [maxBytes], from the average page size. At least 1. */
    fun guessPages(totalBytes: Long, total: Int, maxBytes: Long): Int {
        if (total <= 0 || totalBytes <= 0) return 1
        val avg = totalBytes.toDouble() / total
        return (maxBytes / avg).toInt().coerceIn(1, total)
    }

    /** Next page count to try after a part of [k] pages came out [size] bytes against the [max] wanted. */
    fun adjust(k: Int, size: Long, max: Long, left: Int): Int {
        if (size <= 0 || max <= 0 || left < 1) return k.coerceAtLeast(1)
        val f = max.toDouble() / size * 0.97
        return (k * f).toInt().coerceIn(1, left)
    }

    fun partName(base: String, index: Int, count: Int, title: String?): String {
        val w = count.toString().length.coerceAtLeast(2)
        val n = (index + 1).toString().padStart(w, '0')
        val t = title?.let { ExtractLogic.safeBase(it).take(40) }
        return if (t.isNullOrEmpty() || t == "document") "$base-part$n.pdf" else "$base-$n-$t.pdf"
    }
}
