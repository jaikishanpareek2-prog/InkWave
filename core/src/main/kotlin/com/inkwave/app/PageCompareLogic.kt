package com.inkwave.app

/**
 * Pure rules for Clean up pages: finds blank pages and repeated pages from small grey pictures of the pages
 * (100 by 140 pixels, one byte per pixel, 0 is black and 255 is white).
 */
object PageCompareLogic {
    const val W = 100
    const val H = 140
    const val STRICT = 0
    const val NORMAL = 1
    const val LOOSE = 2
    const val MIN_INK = 15
    const val MAX_PAGES = 500
    private const val CELLS_X = 5
    private const val CELLS_Y = 7
    private const val DELTA = 45
    private const val DARK_PAGE = 120

    private val BLANK_LIMIT = doubleArrayOf(0.0015, 0.005, 0.015)
    private val DUP_LIMIT = doubleArrayOf(0.97, 0.90, 0.80)

    /** A page reduced to its dark marks ("ink"), plus a coarse map used to skip pages that clearly differ. */
    class PageInk(val ink: BooleanArray?, val count: Int, val cells: IntArray)

    /** A page found by the check. [dupOf] is the page it repeats (0 based), or -1 when the page is blank. */
    class Finding(val page: Int, val dupOf: Int)

    fun levelOk(level: Int): Int = level.coerceIn(STRICT, LOOSE)

    fun from(gray: ByteArray): PageInk {
        val hist = IntArray(256)
        for (b in gray) hist[b.toInt() and 0xFF]++
        // background brightness: the value that 90 percent of pixels do not exceed
        var acc = 0
        var bg = 255
        val target = gray.size * 0.9
        for (v in 0..255) { acc += hist[v]; if (acc >= target) { bg = v; break } }
        if (bg < DARK_PAGE) return PageInk(null, 0, IntArray(CELLS_X * CELLS_Y))
        val limit = bg - DELTA
        val ink = BooleanArray(gray.size)
        val cells = IntArray(CELLS_X * CELLS_Y)
        var n = 0
        for (y in 0 until H) {
            for (x in 0 until W) {
                val i = y * W + x
                if ((gray[i].toInt() and 0xFF) < limit) {
                    ink[i] = true
                    n++
                    cells[(y * CELLS_Y / H) * CELLS_X + (x * CELLS_X / W)]++
                }
            }
        }
        return PageInk(ink, n, cells)
    }

    fun isBlank(p: PageInk, level: Int): Boolean =
        p.ink != null && p.count.toDouble() / (W * H) <= BLANK_LIMIT[levelOk(level)]

    /** 0..1: how much of each page's marks lie within one pixel of the other page's marks (the lower of the two). */
    fun similarity(a: PageInk, b: PageInk): Double {
        val ia = a.ink ?: return 0.0
        val ib = b.ink ?: return 0.0
        if (a.count < MIN_INK || b.count < MIN_INK) return 0.0
        val lo = minOf(a.count, b.count)
        val hi = maxOf(a.count, b.count)
        if (lo.toDouble() / hi < 0.6) return 0.0
        var diff = 0
        for (k in a.cells.indices) diff += Math.abs(a.cells[k] - b.cells[k])
        if (diff.toDouble() / hi > 0.5) return 0.0
        val ma = matched(ia, ib)
        val mb = matched(ib, ia)
        return minOf(ma.toDouble() / a.count, mb.toDouble() / b.count)
    }

    private fun matched(from: BooleanArray, to: BooleanArray): Int {
        var m = 0
        for (y in 0 until H) {
            for (x in 0 until W) {
                if (!from[y * W + x]) continue
                var hit = false
                var yy = maxOf(y - 1, 0)
                while (yy <= minOf(y + 1, H - 1) && !hit) {
                    var xx = maxOf(x - 1, 0)
                    while (xx <= minOf(x + 1, W - 1)) {
                        if (to[yy * W + xx]) { hit = true; break }
                        xx++
                    }
                    yy++
                }
                if (hit) m++
            }
        }
        return m
    }

    /** Blank pages and pages that repeat an earlier kept page, in page order. */
    fun find(pages: List<PageInk>, level: Int, blanks: Boolean, repeats: Boolean): List<Finding> {
        val out = ArrayList<Finding>()
        val kept = ArrayList<Int>()
        val limit = DUP_LIMIT[levelOk(level)]
        for (p in pages.indices) {
            if (blanks && isBlank(pages[p], level)) { out.add(Finding(p, -1)); continue }
            var dup = -1
            if (repeats) {
                for (k in kept) {
                    if (similarity(pages[k], pages[p]) >= limit) { dup = k; break }
                }
            }
            if (dup >= 0) out.add(Finding(p, dup)) else kept.add(p)
        }
        return out
    }
}
