package com.inkwave.app

/** Pure logic for Compare two PDFs: a word by word difference (Myers), the places to mark on the pages, and a written report. */
object DiffLogic {
    /** A word of a document with its page (0 based) and box in fractions of the page. */
    class Tok(val text: String, val page: Int, val l: Float, val t: Float, val r: Float, val b: Float)

    enum class Kind { ADDED, REMOVED, CHANGED }

    /** Words [oldFrom, oldTo) of the old file were replaced by words [newFrom, newTo) of the new file. */
    class Hunk(val oldFrom: Int, val oldTo: Int, val newFrom: Int, val newTo: Int) {
        val kind: Kind get() = if (oldTo > oldFrom && newTo > newFrom) Kind.CHANGED else if (oldTo > oldFrom) Kind.REMOVED else Kind.ADDED
    }

    class Result(val hunks: List<Hunk>, val tooMany: Boolean)

    const val DEFAULT_MAX = 1500

    fun diff(a: List<String>, b: List<String>, maxD: Int = DEFAULT_MAX): Result {
        var p = 0
        while (p < a.size && p < b.size && a[p] == b[p]) p++
        var s = 0
        while (s < a.size - p && s < b.size - p && a[a.size - 1 - s] == b[b.size - 1 - s]) s++
        val na = a.size - p - s
        val nb = b.size - p - s
        if (na == 0 && nb == 0) return Result(emptyList(), false)
        if (na == 0 || nb == 0) return Result(listOf(Hunk(p, p + na, p, p + nb)), false)
        val ids = HashMap<String, Int>()
        val A = IntArray(na) { ids.getOrPut(a[p + it]) { ids.size } }
        val B = IntArray(nb) { ids.getOrPut(b[p + it]) { ids.size } }
        val max = minOf(na + nb, maxD)
        val off = max + 1
        var v = IntArray(2 * max + 3)
        val trace = ArrayList<IntArray>()
        var found = -1
        var d = 0
        outer@ while (d <= max) {
            trace.add(v.copyOfRange(off - d - 1, off + d + 2))
            var k = -d
            while (k <= d) {
                var x = if (k == -d || (k != d && v[off + k - 1] < v[off + k + 1])) v[off + k + 1] else v[off + k - 1] + 1
                var y = x - k
                while (x < na && y < nb && A[x] == B[y]) { x++; y++ }
                v[off + k] = x
                if (x >= na && y >= nb) { found = d; break@outer }
                k += 2
            }
            d++
        }
        if (found < 0) return Result(listOf(Hunk(p, p + na, p, p + nb)), true)
        val delA = BooleanArray(na)
        val insB = BooleanArray(nb)
        var x = na
        var y = nb
        for (dd in found downTo 1) {
            val vv = trace[dd]
            val base = dd + 1
            val k = x - y
            val prevK = if (k == -dd || (k != dd && vv[k - 1 + base] < vv[k + 1 + base])) k + 1 else k - 1
            val prevX = vv[prevK + base]
            val prevY = prevX - prevK
            while (x > prevX && y > prevY) { x--; y-- }
            if (x == prevX) insB[prevY] = true else delA[prevX] = true
            x = prevX
            y = prevY
        }
        val out = ArrayList<Hunk>()
        var i = 0
        var j = 0
        while (i < na || j < nb) {
            if (i < na && j < nb && !delA[i] && !insB[j]) { i++; j++; continue }
            val oi = i
            val nj = j
            while (i < na && delA[i]) i++
            while (j < nb && insB[j]) j++
            if (i == oi && j == nj) break
            out.add(Hunk(p + oi, p + i, p + nj, p + j))
        }
        return Result(out, false)
    }

    fun addedWords(h: List<Hunk>): Int = h.sumOf { it.newTo - it.newFrom }
    fun removedWords(h: List<Hunk>): Int = h.sumOf { it.oldTo - it.oldFrom }

    /** The words of a range as one line, cut at [max] characters. */
    fun snippet(toks: List<Tok>, from: Int, to: Int, max: Int = 160): String {
        val sb = StringBuilder()
        for (i in from until minOf(to, toks.size)) {
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(toks[i].text)
            if (sb.length > max) return sb.substring(0, max).trimEnd() + "…"
        }
        return sb.toString()
    }

    /** Page (0 based) where a range sits; for an empty range, the page of the word before it. */
    fun pageOf(toks: List<Tok>, from: Int, to: Int): Int {
        if (toks.isEmpty()) return 0
        if (to > from) return toks[from.coerceIn(0, toks.size - 1)].page
        return if (from > 0) toks[(from - 1).coerceIn(0, toks.size - 1)].page else toks[0].page
    }

    /** Boxes to mark on each page for the words in the given ranges. */
    fun marks(toks: List<Tok>, ranges: List<IntRange>): Map<Int, List<RedactLogic.Box>> {
        val m = java.util.TreeMap<Int, MutableList<RedactLogic.Box>>()
        for (r in ranges) for (i in r) {
            val k = toks.getOrNull(i) ?: continue
            val b = RedactLogic.box(k.l, k.t, k.r, k.b) ?: continue
            m.getOrPut(k.page) { ArrayList() }.add(b)
        }
        return m
    }

    /** A plain text report of the changes. */
    fun report(oldName: String, newName: String, oldT: List<Tok>, newT: List<Tok>, h: List<Hunk>, tooMany: Boolean, ru: Boolean): String {
        val sb = StringBuilder()
        sb.append(if (ru) "Сравнение документов\n" else "Document comparison\n")
        sb.append(if (ru) "Старый: " else "Old: ").append(oldName).append('\n')
        sb.append(if (ru) "Новый: " else "New: ").append(newName).append("\n\n")
        if (h.isEmpty()) {
            sb.append(if (ru) "Различий в тексте не найдено." else "No differences in the text were found.")
            return sb.toString()
        }
        sb.append(if (ru) "Изменений: ${h.size}. Добавлено слов: ${addedWords(h)}, удалено слов: ${removedWords(h)}.\n" else "Changes: ${h.size}. Words added: ${addedWords(h)}, words removed: ${removedWords(h)}.\n")
        if (tooMany) sb.append(if (ru) "Файлы сильно различаются, поэтому слова не сопоставлены по одному.\n" else "The files differ so much that the words could not be matched one by one.\n")
        sb.append('\n')
        for ((n, k) in h.withIndex()) {
            val po = pageOf(oldT, k.oldFrom, k.oldTo) + 1
            val pn = pageOf(newT, k.newFrom, k.newTo) + 1
            val label = when (k.kind) {
                Kind.ADDED -> if (ru) "Добавлено" else "Added"
                Kind.REMOVED -> if (ru) "Удалено" else "Removed"
                Kind.CHANGED -> if (ru) "Изменено" else "Changed"
            }
            sb.append("${n + 1}. ").append(label).append(if (ru) " (старый стр. $po, новый стр. $pn)\n" else " (old page $po, new page $pn)\n")
            if (k.oldTo > k.oldFrom) sb.append(if (ru) "   Было: " else "   Was: ").append(snippet(oldT, k.oldFrom, k.oldTo, 300)).append('\n')
            if (k.newTo > k.newFrom) sb.append(if (ru) "   Стало: " else "   Now: ").append(snippet(newT, k.newFrom, k.newTo, 300)).append('\n')
            sb.append('\n')
        }
        return sb.toString()
    }
}
