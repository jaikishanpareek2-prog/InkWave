package com.inkwave.app

/** Word aware matching for search inside scans. A typed word matches the start of a word in the text, never the middle of one. Pure. */
object TextMatch {
    fun tokens(s: String): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        for (ch in s.lowercase()) {
            if (ch.isLetterOrDigit()) sb.append(ch)
            else if (sb.isNotEmpty()) { out.add(sb.toString()); sb.setLength(0) }
        }
        if (sb.isNotEmpty()) out.add(sb.toString())
        return out
    }

    /** Every typed word must start some word of the text (order does not matter). */
    fun matches(text: String, query: String): Boolean {
        val q = tokens(query)
        if (q.isEmpty()) return false
        val t = tokens(text)
        return q.all { w -> t.any { it.startsWith(w) } }
    }

    /** Index in [text] where the first word starting with [word] begins, or -1. */
    fun indexOfWord(text: String, word: String): Int {
        val w = tokens(word).firstOrNull() ?: return -1
        val low = text.lowercase()
        var i = 0
        while (i < low.length) {
            if (low[i].isLetterOrDigit() && (i == 0 || !low[i - 1].isLetterOrDigit()) && low.startsWith(w, i)) return i
            i++
        }
        return -1
    }
}
