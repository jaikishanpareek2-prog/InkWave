package com.inkwave.app

/**
 * Turns the lines of a PDF page into Word paragraphs: finds headings by their font size,
 * joins lines of one paragraph, keeps list items apart and repairs words split by a hyphen at the line end.
 */
object WordLayout {
    class Line(val text: String, val size: Float, val bold: Boolean, val top: Float, val bottom: Float, val left: Float)

    /** The most common font size, counted by letters. */
    fun bodySize(lines: List<Line>): Float {
        if (lines.isEmpty()) return 11f
        val m = HashMap<Int, Int>()
        for (l in lines) {
            val k = Math.round(l.size * 2f)
            m[k] = (m[k] ?: 0) + l.text.length
        }
        val best = m.entries.maxByOrNull { it.value }?.key ?: 22
        return best / 2f
    }

    fun headingLevel(l: Line, body: Float): Int {
        if (l.text.length > 140 || body <= 0f) return 0
        val r = l.size / body
        return when {
            r >= 1.6f -> 1
            r >= 1.3f -> 2
            r >= 1.12f -> 3
            l.bold && r >= 1.0f && l.text.length < 70 && !l.text.endsWith(".") && !l.text.endsWith(",") -> 3
            else -> 0
        }
    }

    private fun isBullet(t: String): Boolean {
        if (t.length < 2) return false
        val c = t[0]
        if ((c == '•' || c == '·' || c == '▪' || c == '●' || c == '–' || c == '-' || c == '*') && t[1] == ' ') return true
        // "1. text", "2) text", "a) text"
        var i = 0
        while (i < t.length && i < 3 && t[i].isDigit()) i++
        if (i in 1..3 && i + 1 < t.length && (t[i] == '.' || t[i] == ')') && t[i + 1] == ' ') return true
        return false
    }

    fun join(prev: String, next: String): String {
        if (prev.endsWith("-") && prev.length > 1 && prev[prev.length - 2].isLetter() && next.isNotEmpty() && next[0].isLowerCase()) {
            return prev.dropLast(1) + next
        }
        return "$prev $next"
    }

    /** One paragraph of the result: heading 0 means normal text. */
    class Out(val text: String, val heading: Int, val bold: Boolean)

    fun paragraphs(lines: List<Line>, body: Float): List<Out> {
        val out = ArrayList<Out>()
        var cur: StringBuilder? = null
        var curBold = false
        var prev: Line? = null
        fun flush() {
            val c = cur
            if (c != null && c.isNotBlank()) out.add(Out(c.toString().trim(), 0, curBold))
            cur = null
        }
        for (l in lines) {
            val t = l.text.trim()
            if (t.isEmpty()) continue
            val h = headingLevel(l, body)
            if (h > 0) {
                flush()
                val last = out.lastOrNull()
                if (last != null && last.heading == h && prev != null && Math.abs(l.top - prev.bottom) < l.size * 0.9f && Math.abs(l.size - prev.size) < 0.6f) {
                    out[out.size - 1] = Out(last.text + " " + t, h, true)
                } else out.add(Out(t, h, true))
                prev = l
                continue
            }
            val p = prev
            val lh = maxOf(l.size, 1f)
            val gap = if (p == null) 9999f else l.top - p.bottom
            val sameBlock = p != null && cur != null && gap < lh * 0.9f && Math.abs(l.size - p.size) < 1.2f && !isBullet(t) && l.left - p.left < lh * 4f
            if (sameBlock) {
                cur = StringBuilder(join(cur.toString(), t))
            } else {
                flush()
                cur = StringBuilder(t)
                curBold = l.bold
            }
            prev = l
        }
        flush()
        return out
    }

    /** True when a paragraph stops without finishing its sentence, so the next page may continue it. */
    fun isOpenEnd(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return false
        val last = t.last()
        return !(last == '.' || last == '!' || last == '?' || last == ':' || last == ';' || last == '\u2026' || last == '"' || last == '\u201D')
    }

    /** True when a paragraph starts in the middle of a sentence (a small letter). */
    fun continuesSentence(text: String): Boolean = text.trim().firstOrNull()?.isLowerCase() == true
}
