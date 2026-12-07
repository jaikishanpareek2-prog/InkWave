package com.inkwave.app

/** Applies spelling fixes from the optional online check to a scan name. Pure, so it is tested without a phone. */
object NamePolish {
    class Edit(val offset: Int, val length: Int, val replacement: String, val misspelling: Boolean)

    fun distance(a: String, b: String): Int {
        val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = d[0]
            d[0] = i
            for (j in 1..b.length) {
                val t = d[j]
                d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = t
            }
        }
        return d[b.length]
    }

    /** Only small fixes of real misspellings. Short words, ALL CAPS words and big changes are left alone, so shop and brand names stay as printed. */
    fun apply(text: String, edits: List<Edit>): String {
        var out = text
        for (e in edits.sortedByDescending { it.offset }) {
            if (!e.misspelling || e.offset < 0 || e.length < 4 || e.offset + e.length > out.length) continue
            val orig = out.substring(e.offset, e.offset + e.length)
            if (orig == orig.uppercase()) continue
            if (e.replacement.isEmpty() || e.replacement.contains(' ')) continue
            if (distance(orig.lowercase(), e.replacement.lowercase()) > 2) continue
            out = out.substring(0, e.offset) + e.replacement + out.substring(e.offset + e.length)
        }
        return out
    }

    /** Splits "Receipt Shop · 2026-05-12" so only the words are checked, never the date. */
    fun wordsPart(name: String): Pair<String, String> {
        val i = name.lastIndexOf(" · ")
        return if (i < 0) name to "" else name.substring(0, i) to name.substring(i)
    }
}
