package com.inkwave.app

/**
 * Pure logic for Bookmarks: a flat list of entries with a depth (level), the edits that keep the depths valid,
 * and suggestions made from the headings of a document.
 */
object BookmarkLogic {
    /** [page] is 0 based, [level] 0 is top level. */
    class Entry(val title: String, val page: Int, val level: Int)

    /** A line of text with its font size, from the text of a page. */
    class Line(val text: String, val size: Float, val page: Int)

    const val MAX_LEVEL = 5

    /** Levels start at 0, never jump by more than one, and stay at most [MAX_LEVEL]. Titles are trimmed, empty ones dropped. */
    fun normalize(list: List<Entry>): List<Entry> {
        val out = ArrayList<Entry>()
        var prev = -1
        for (e in list) {
            val t = e.title.trim()
            if (t.isEmpty()) continue
            val lv = e.level.coerceIn(0, minOf(prev + 1, MAX_LEVEL))
            out.add(Entry(t, maxOf(0, e.page), lv))
            prev = lv
        }
        return out
    }

    /** Index after the last entry that belongs under entry [i]. */
    fun end(list: List<Entry>, i: Int): Int {
        var j = i + 1
        while (j < list.size && list[j].level > list[i].level) j++
        return j
    }

    fun indent(list: List<Entry>, i: Int): List<Entry> {
        if (i <= 0 || i >= list.size) return list
        if (list[i].level > list[i - 1].level || list[i].level >= MAX_LEVEL) return list
        val e = end(list, i)
        return list.mapIndexed { k, x -> if (k in i until e) Entry(x.title, x.page, minOf(x.level + 1, MAX_LEVEL)) else x }
    }

    fun outdent(list: List<Entry>, i: Int): List<Entry> {
        if (i < 0 || i >= list.size || list[i].level == 0) return list
        val e = end(list, i)
        return normalize(list.mapIndexed { k, x -> if (k in i until e) Entry(x.title, x.page, x.level - 1) else x })
    }

    fun delete(list: List<Entry>, i: Int): List<Entry> {
        if (i < 0 || i >= list.size) return list
        val e = end(list, i)
        return list.filterIndexed { k, _ -> k !in i until e }
    }

    /** Moves entry [i] with what is under it above the entry before it at the same depth. Returns the new list and the new index. */
    fun moveUp(list: List<Entry>, i: Int): Pair<List<Entry>, Int> {
        if (i <= 0 || i >= list.size) return Pair(list, i)
        var j = i - 1
        while (j >= 0 && list[j].level > list[i].level) j--
        if (j < 0 || list[j].level != list[i].level) return Pair(list, i)
        val e = end(list, i)
        val out = list.subList(0, j) + list.subList(i, e) + list.subList(j, i) + list.subList(e, list.size)
        return Pair(out, j)
    }

    fun moveDown(list: List<Entry>, i: Int): Pair<List<Entry>, Int> {
        if (i < 0 || i >= list.size) return Pair(list, i)
        val e = end(list, i)
        if (e >= list.size || list[e].level != list[i].level) return Pair(list, i)
        val e2 = end(list, e)
        val out = list.subList(0, i) + list.subList(e, e2) + list.subList(i, e) + list.subList(e2, list.size)
        return Pair(out, i + (e2 - e))
    }

    /** Adds [entry] after entry [after] and what is under it (or at the end when [after] is -1 and the list is empty, or at the start). */
    fun insertAfter(list: List<Entry>, after: Int, entry: Entry): Pair<List<Entry>, Int> {
        val at = if (after < 0 || after >= list.size) list.size else end(list, after)
        val lv = if (after in list.indices) list[after].level else 0
        val out = list.subList(0, at) + Entry(entry.title, entry.page, lv) + list.subList(at, list.size)
        return Pair(normalize(out), at)
    }

    fun replace(list: List<Entry>, i: Int, title: String, page: Int): List<Entry> =
        list.mapIndexed { k, x -> if (k == i) Entry(title, page, x.level) else x }

    private val numbered = Regex("^(\\d+(?:\\.\\d+){0,3})[.)]?\\s+\\S.*")
    private val keyword = Regex("^(?iu:(chapter|section|part|appendix|глава|раздел|часть|приложение))\\s+(?:\\d+|[IVXLCDM]+)(?![\\p{L}\\d]).*")
    private val loose = Regex("[^\\p{L}]+")

    /** Headings found in the lines of a document, as bookmarks. Pages without text give nothing. */
    fun suggest(lines: List<Line>): List<Entry> {
        if (lines.isEmpty()) return emptyList()
        val pages = lines.map { it.page }.toSet().size
        // body size: the font size with the most letters
        val weight = HashMap<Float, Int>()
        for (l in lines) weight.merge(Math.round(l.size * 2f) / 2f, l.text.length) { a, b -> a + b }
        val body = weight.maxByOrNull { it.value }?.key ?: return emptyList()
        // lines that repeat on many pages are running headers or footers
        val seen = HashMap<String, MutableSet<Int>>()
        for (l in lines) seen.getOrPut(l.text.lowercase().replace(loose, "")) { HashSet() }.add(l.page)
        val repeat = maxOf(3, pages * 3 / 10)
        class Cand(val text: String, val size: Float, val page: Int, val kind: Int, val depth: Int)
        val cands = ArrayList<Cand>()
        var prevIdx = -10
        for ((idx, l) in lines.withIndex()) {
            val t = l.text.trim()
            val key = t.lowercase().replace(loose, "")
            val big = l.size >= body * 1.2f
            val kw = keyword.matches(t) && t.length <= 70
            val num = numbered.matches(t) && t.length <= 70 && l.size >= body
            val ok = t.length in 3..100 && !(t.last() in ".,;:") && key.isNotEmpty() && (seen[key]?.size ?: 0) < repeat && (big || kw || num) && !t.all { it.isDigit() || it == '.' }
            if (!ok) continue
            val prev = cands.lastOrNull()
            if (prev != null && prev.kind == 0 && big && prev.page == l.page && idx == prevIdx + 1 && Math.abs(prev.size - l.size) < 0.1f) {
                cands[cands.size - 1] = Cand(prev.text + " " + t, prev.size, prev.page, 0, 0)
            } else {
                val kind = if (kw) 1 else if (num && !big) 2 else 0
                val depth = if (kind == 2) numbered.find(t)!!.groupValues[1].count { it == '.' } else 0
                cands.add(Cand(t, l.size, l.page, kind, depth))
            }
            prevIdx = idx
        }
        val sizes = cands.filter { it.kind == 0 }.map { Math.round(it.size * 2f) / 2f }.distinct().sortedDescending()
        val out = ArrayList<Entry>()
        for (c in cands.take(300)) {
            val lv = when (c.kind) {
                1 -> 0
                2 -> minOf(c.depth, 2)
                else -> minOf(sizes.indexOf(Math.round(c.size * 2f) / 2f).coerceAtLeast(0), 2)
            }
            out.add(Entry(c.text, c.page, lv))
        }
        return normalize(out)
    }
}
