package com.inkwave.app

/** Finds tables in the words of a PDF page: lines first, then the empty vertical "rivers" that separate columns. */
object TableDetect {
    class Word(val text: String, val x0: Float, val x1: Float, val top: Float, val bottom: Float, val bold: Boolean = false) {
        val size: Float get() = (bottom - top).coerceAtLeast(1f)
    }

    class Table(val rows: List<List<String>>, val columns: Int)

    /** Groups words into lines (words sharing a baseline), each line sorted left to right. */
    fun lines(words: List<Word>): List<List<Word>> {
        val sorted = words.filter { it.text.isNotBlank() }.sortedWith(compareBy({ it.bottom }, { it.x0 }))
        val out = ArrayList<ArrayList<Word>>()
        for (w in sorted) {
            val last = out.lastOrNull()
            if (last != null && Math.abs(last[0].bottom - w.bottom) < maxOf(2f, w.size * 0.45f)) last.add(w) else out.add(arrayListOf(w))
        }
        for (l in out) l.sortBy { it.x0 }
        return out
    }

    /** Splits lines into blocks at big vertical gaps. */
    fun blocks(lines: List<List<Word>>): List<List<List<Word>>> {
        val out = ArrayList<ArrayList<List<Word>>>()
        for (l in lines) {
            val last = out.lastOrNull()
            if (last != null) {
                val prev = last.last()
                val gap = l.minOf { it.top } - prev.maxOf { it.bottom }
                val size = l.maxOf { it.size }
                if (gap < size * 1.6f) { last.add(l); continue }
            }
            out.add(arrayListOf(l))
        }
        return out
    }

    /** x positions of the column cuts of a block: gaps no line crosses and that are wide enough. */
    fun cuts(block: List<List<Word>>): List<Float> {
        val iv = ArrayList<FloatArray>()
        for (l in block) for (w in l) iv.add(floatArrayOf(w.x0, w.x1))
        if (iv.isEmpty()) return emptyList()
        iv.sortBy { it[0] }
        val size = block.flatten().map { it.size }.sorted().let { it[it.size / 2] }
        val minGap = size * 0.9f
        val merged = ArrayList<FloatArray>()
        for (i in iv) {
            val last = merged.lastOrNull()
            if (last != null && i[0] <= last[1]) { if (i[1] > last[1]) last[1] = i[1] } else merged.add(floatArrayOf(i[0], i[1]))
        }
        val out = ArrayList<Float>()
        for (k in 0 until merged.size - 1) if (merged[k + 1][0] - merged[k][1] >= minGap) out.add((merged[k][1] + merged[k + 1][0]) / 2f)
        return out
    }

    fun rowsOf(block: List<List<Word>>, cuts: List<Float>): List<List<String>> {
        val cols = cuts.size + 1
        return block.map { l ->
            val cells = Array(cols) { StringBuilder() }
            for (w in l) {
                val mid = (w.x0 + w.x1) / 2f
                var c = 0
                while (c < cuts.size && mid > cuts[c]) c++
                if (cells[c].isNotEmpty()) cells[c].append(' ')
                cells[c].append(w.text)
            }
            cells.map { it.toString() }
        }
    }

    /** All tables of a page: blocks with at least [minRows] rows and 2 columns, most rows using more than one column. */
    fun tables(words: List<Word>, minRows: Int = 3): List<Table> {
        val res = ArrayList<Table>()
        for (b in blocks(lines(words))) {
            if (b.size < minRows) continue
            val cuts = cuts(b)
            if (cuts.isEmpty()) continue
            val rows = rowsOf(b, cuts)
            val multi = rows.count { r -> r.count { it.isNotEmpty() } >= 2 }
            if (multi * 2 < rows.size) continue
            // drop columns that stayed empty
            val keep = (0..cuts.size).filter { c -> rows.any { it[c].isNotEmpty() } }
            if (keep.size < 2) continue
            res.add(Table(rows.map { r -> keep.map { r[it] } }, keep.size))
        }
        return res
    }

    /** Rows from OCR text, where columns are separated by two or more spaces or a tab. */
    fun tableFromText(text: String): Table? {
        val rows = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { it.split(Regex("\\t|\\s{2,}")) }
        if (rows.size < 3) return null
        val multi = rows.count { it.size >= 2 }
        if (multi * 2 < rows.size) return null
        val n = rows.maxOf { it.size }
        return Table(rows.map { r -> List(n) { r.getOrElse(it) { "" } } }, n)
    }

    /** A number in a cell, or null when the cell is text. Keeps "007" and phone numbers as text. */
    fun number(cell: String): Double? {
        var s = cell.trim()
        if (s.isEmpty() || s.length > 24) return null
        var neg = false
        if (s.startsWith("(") && s.endsWith(")")) { neg = true; s = s.substring(1, s.length - 1).trim() }
        if (s.startsWith("-") || s.startsWith("\u2212")) { neg = !neg; s = s.substring(1).trim() }
        s = s.trimStart('$', '€', '£', '₽', '¥', '₹').trimEnd('$', '€', '£', '₽', '¥', '₹').trim()
        if (s.isEmpty() || !s[0].isDigit() || !s.last().isDigit()) return null
        if (s.any { !(it.isDigit() || it == '.' || it == ',' || it == ' ' || it == '\u00A0') }) return null
        if (s.length > 1 && s[0] == '0' && s[1].isDigit()) return null
        s = s.replace(" ", "").replace("\u00A0", "")
        val lastDot = s.lastIndexOf('.')
        val lastComma = s.lastIndexOf(',')
        val norm = when {
            lastDot >= 0 && lastComma >= 0 -> if (lastDot > lastComma) s.replace(",", "") else s.replace(".", "").replace(',', '.')
            lastComma >= 0 -> {
                val after = s.length - lastComma - 1
                if (s.count { it == ',' } > 1 || after == 3) s.replace(",", "") else s.replace(',', '.')
            }
            lastDot >= 0 -> {
                val after = s.length - lastDot - 1
                if (s.count { it == '.' } > 1) { if (after == 3) s.replace(".", "") else return null } else s
            }
            else -> s
        }
        val v = norm.toDoubleOrNull() ?: return null
        if (v.isNaN() || v.isInfinite()) return null
        return if (neg) -v else v
    }
}
