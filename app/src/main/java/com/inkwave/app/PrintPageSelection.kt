package com.inkwave.app

/**
 * Pure page selection logic for printing (no Android classes, so it can be unit tested).
 * Ranges are zero based and inclusive, exactly like android.print.PageRange.
 */
object PrintPageSelection {
    /** Returns the zero based page indexes to print, in the order the ranges were given, without duplicates. */
    fun resolve(starts: IntArray, ends: IntArray, pageCount: Int): List<Int> {
        if (pageCount <= 0) return emptyList()
        val seen = BooleanArray(pageCount)
        val out = ArrayList<Int>()
        val n = minOf(starts.size, ends.size)
        for (i in 0 until n) {
            val s = starts[i]
            val e = ends[i]
            if (s < 0 || e < s || s >= pageCount) continue
            val last = minOf(e, pageCount - 1)
            for (p in s..last) {
                if (!seen[p]) {
                    seen[p] = true
                    out.add(p)
                }
            }
        }
        return out
    }

    /** True when the selection is simply every page in order, so the original file can be copied as it is. */
    fun isWholeDocument(selected: List<Int>, pageCount: Int): Boolean =
        pageCount > 0 && selected.size == pageCount && selected.indices.all { selected[it] == it }

    /** What the printer must write. */
    sealed class Plan {
        object WholeDocument : Plan()
        class Subset(val pages: List<Int>) : Plan()
        class Fail(val reason: String) : Plan()
    }

    /**
     * Decides what to write. A request is never silently turned into "print everything": the whole document is
     * written only when the system explicitly asked for all pages (or the chosen pages are all of them).
     * [allRequested] is true when a requested range is the system's "all pages" range.
     */
    fun plan(starts: IntArray, ends: IntArray, allRequested: Boolean, pageCount: Int): Plan {
        if (allRequested) return Plan.WholeDocument
        if (pageCount <= 0) return Plan.Fail("The page count of this PDF is unknown, so the selected pages cannot be printed.")
        val pages = resolve(starts, ends, pageCount)
        if (pages.isEmpty()) return Plan.Fail("No valid pages were selected.")
        if (isWholeDocument(pages, pageCount)) return Plan.WholeDocument
        return Plan.Subset(pages)
    }
}
