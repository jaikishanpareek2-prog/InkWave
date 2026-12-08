package com.inkwave.app

/**
 * Pure logic for Safe redaction: boxes in page fractions, word boxes from Tesseract hOCR, and finding private details
 * (emails, phone numbers, card numbers, IBANs, links and words the person types) in the words of a page.
 */
object RedactLogic {
    /** A box in fractions of the page (0 to 1), left, top, right, bottom. */
    class Box(val l: Float, val t: Float, val r: Float, val b: Float) {
        fun contains(x: Float, y: Float): Boolean = x in l..r && y in t..b
    }

    /** A word with its box in picture pixels. */
    class Word(val text: String, val x0: Float, val y0: Float, val x1: Float, val y1: Float)

    enum class Kind { EMAIL, PHONE, CARD, IBAN, LINK }

    const val MIN_SIDE = 0.006f

    /** A box from two corners in fractions, in any order. Null when it is too small to be meant. */
    fun box(ax: Float, ay: Float, bx: Float, by: Float): Box? {
        val l = minOf(ax, bx).coerceIn(0f, 1f)
        val r = maxOf(ax, bx).coerceIn(0f, 1f)
        val t = minOf(ay, by).coerceIn(0f, 1f)
        val b = maxOf(ay, by).coerceIn(0f, 1f)
        if (r - l < MIN_SIDE || b - t < MIN_SIDE) return null
        return Box(l, t, r, b)
    }

    /** Index of the topmost (last added) box under the point, or -1. */
    fun hit(boxes: List<Box>, x: Float, y: Float): Int {
        for (i in boxes.indices.reversed()) if (boxes[i].contains(x, y)) return i
        return -1
    }

    private fun clean(s: String): String =
        s.replace(Regex("<[^>]+>"), "")
            .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&")
            .trim()

    /** Words with boxes from hOCR text. */
    fun parseHocr(html: String): List<Word> {
        val out = ArrayList<Word>()
        val spanRe = Regex("<span([^>]*)>(.*?)</span>", RegexOption.DOT_MATCHES_ALL)
        val bboxRe = Regex("bbox (\\d+) (\\d+) (\\d+) (\\d+)")
        for (m in spanRe.findAll(html)) {
            val attrs = m.groupValues[1]
            if (!attrs.contains("ocrx_word")) continue
            val bb = bboxRe.find(attrs) ?: continue
            val t = clean(m.groupValues[2])
            if (t.isEmpty()) continue
            out.add(Word(t, bb.groupValues[1].toFloat(), bb.groupValues[2].toFloat(), bb.groupValues[3].toFloat(), bb.groupValues[4].toFloat()))
        }
        return out
    }

    fun luhn(digits: String): Boolean {
        if (digits.length < 13 || digits.length > 19 || digits.any { it !in '0'..'9' }) return false
        var sum = 0
        var dbl = false
        for (i in digits.indices.reversed()) {
            var d = digits[i] - '0'
            if (dbl) { d *= 2; if (d > 9) d -= 9 }
            sum += d
            dbl = !dbl
        }
        return sum % 10 == 0
    }

    fun ibanOk(raw: String): Boolean {
        val s = raw.replace(" ", "").uppercase()
        if (s.length < 15 || s.length > 34) return false
        if (!Regex("[A-Z]{2}\\d{2}[A-Z0-9]+").matches(s)) return false
        val r = s.substring(4) + s.substring(0, 4)
        var rem = 0
        for (ch in r) {
            val v = if (ch in '0'..'9') (ch - '0').toString() else (ch - 'A' + 10).toString()
            for (d in v) rem = (rem * 10 + (d - '0')) % 97
        }
        return rem == 1
    }

    private val emailRe = Regex("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}")
    private val linkRe = Regex("(?i)(?:https?://|www\\.)\\S+")
    private val phoneRe = Regex("(?<![\\w])\\+?\\d[\\d ()\\-.]{5,}\\d")
    private val cardRe = Regex("(?<!\\d)(?:\\d[ -]?){12,18}\\d(?!\\d)")
    private val ibanRe = Regex("\\b[A-Z]{2}\\d{2}(?: ?[A-Z0-9]{2,4}){3,8}\\b")
    private val dateRe = Regex("^(\\d{4}[-./]\\d{1,2}[-./]\\d{1,2}|\\d{1,2}[-./]\\d{1,2}[-./]\\d{2,4})$")

    /** Character ranges (start inclusive, end exclusive) of private details in [text]. */
    fun ranges(text: String, kinds: Set<Kind>, custom: List<String>): List<IntRange> {
        val out = ArrayList<IntRange>()
        fun add(m: MatchResult) { out.add(m.range.first until m.range.last + 1) }
        if (Kind.EMAIL in kinds) for (m in emailRe.findAll(text)) add(m)
        if (Kind.LINK in kinds) for (m in linkRe.findAll(text)) add(m)
        if (Kind.CARD in kinds) for (m in cardRe.findAll(text)) if (luhn(m.value.filter { it.isDigit() })) add(m)
        if (Kind.IBAN in kinds) for (m in ibanRe.findAll(text)) if (ibanOk(m.value)) add(m)
        if (Kind.PHONE in kinds) for (m in phoneRe.findAll(text)) {
            val v = m.value.trim()
            val digits = v.count { it.isDigit() }
            if (digits < 7 || digits > 15) continue
            if (dateRe.matches(v)) continue
            add(m)
        }
        for (w in custom) {
            val q = w.trim()
            if (q.length < 2) continue
            var from = 0
            while (true) {
                val i = text.indexOf(q, from, ignoreCase = true)
                if (i < 0) break
                out.add(i until i + q.length)
                from = i + q.length
            }
        }
        return out
    }

    /** Indices of the words that touch a private detail. */
    fun find(words: List<Word>, kinds: Set<Kind>, custom: List<String>): List<Int> {
        if (words.isEmpty()) return emptyList()
        val sb = StringBuilder()
        val starts = IntArray(words.size)
        for (i in words.indices) {
            if (i > 0) sb.append(' ')
            starts[i] = sb.length
            sb.append(words[i].text)
        }
        val rs = ranges(sb.toString(), kinds, custom)
        val hit = java.util.TreeSet<Int>()
        for (r in rs) for (i in words.indices) {
            val s = starts[i]
            val e = s + words[i].text.length
            if (s < r.last + 1 && e > r.first) hit.add(i)
        }
        return hit.toList()
    }

    /** Boxes for the chosen words, in fractions of a picture [w] by [h] pixels, grown by [pad] of the word height. */
    fun boxesFor(words: List<Word>, indices: List<Int>, w: Int, h: Int, pad: Float = 0.12f): List<Box> {
        val out = ArrayList<Box>()
        if (w <= 0 || h <= 0) return out
        for (i in indices) {
            val k = words.getOrNull(i) ?: continue
            val p = (k.y1 - k.y0) * pad
            val b = box((k.x0 - p) / w, (k.y0 - p) / h, (k.x1 + p) / w, (k.y1 + p) / h) ?: continue
            out.add(b)
        }
        return out
    }
}
