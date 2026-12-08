package com.inkwave.app

/** Which pages a stamp (watermark, page number, header or footer) goes on: a range like "1-3, 5, 8-" and all, odd or even pages. */
object PageRange {
    const val ALL = 0
    const val ODD = 1
    const val EVEN = 2

    /** Zero based pages named by [text] for a file of [n] pages. Empty text means every page. Null when the text is not a valid range. */
    fun parse(text: String, n: Int): Set<Int>? {
        val t = text.trim()
        val out = java.util.TreeSet<Int>()
        if (t.isEmpty()) {
            for (i in 0 until n) out.add(i)
            return out
        }
        val re = Regex("^(\\d*)-(\\d*)$")
        for (tok in t.split(Regex("[,; ]+")).filter { it.isNotEmpty() }) {
            val m = re.find(tok)
            if (m != null) {
                val a = m.groupValues[1]
                val b = m.groupValues[2]
                if (a.isEmpty() && b.isEmpty()) return null
                val from = if (a.isEmpty()) 1 else a.toIntOrNull() ?: return null
                val to = if (b.isEmpty()) n else b.toIntOrNull() ?: return null
                if (from < 1 || to < from) return null
                for (p in from..minOf(to, n)) out.add(p - 1)
            } else {
                val p = tok.toIntOrNull() ?: return null
                if (p < 1) return null
                if (p <= n) out.add(p - 1)
            }
        }
        return out
    }

    fun valid(text: String): Boolean = parse(text, 1000) != null

    /** Whether page index [i] of [n] gets the stamp. */
    fun includes(text: String, parity: Int, i: Int, n: Int): Boolean {
        val set = parse(text, n) ?: return false
        if (i !in set) return false
        val number = i + 1
        return when (parity) {
            ODD -> number % 2 == 1
            EVEN -> number % 2 == 0
            else -> true
        }
    }

    /** Text for a header or footer: {page}, {total} and {date} are replaced. */
    fun expand(template: String, page: Int, total: Int, date: String): String =
        template.replace("{page}", page.toString()).replace("{total}", total.toString()).replace("{date}", date)
}
