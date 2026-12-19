package com.inkwave.app

/** Turns the words of a PDF page into text boxes for a slide: lines first, then blocks of lines that belong together. */
object PptxLayout {
    class Frag(val text: String, val size: Float, val bold: Boolean, val left: Float, val right: Float, val top: Float, val bottom: Float)

    class Line(val text: String, val size: Float, val bold: Boolean, val pitch: Float)

    class Box(val x: Float, val y: Float, val w: Float, val h: Float, val lines: List<Line>)

    /** Lines split again where a big horizontal gap shows another column. */
    fun frags(words: List<TableDetect.Word>): List<Frag> {
        val out = ArrayList<Frag>()
        for (l in TableDetect.lines(words)) {
            var cur = ArrayList<TableDetect.Word>()
            fun flush() {
                if (cur.isEmpty()) return
                val size = cur.maxOf { it.size }
                val bold = cur.count { it.bold } * 2 > cur.size
                out.add(Frag(cur.joinToString(" ") { it.text }, size, bold, cur.first().x0, cur.maxOf { it.x1 }, cur.minOf { it.top }, cur.maxOf { it.bottom }))
                cur = ArrayList()
            }
            for (w in l) {
                if (cur.isNotEmpty() && w.x0 - cur.last().x1 > maxOf(w.size, cur.last().size) * 1.6f) flush()
                cur.add(w)
            }
            flush()
        }
        return out.sortedWith(compareBy({ it.top }, { it.left }))
    }

    fun boxes(words: List<TableDetect.Word>): List<Box> {
        class Open(val frags: ArrayList<Frag>)
        val open = ArrayList<Open>()
        for (f in frags(words)) {
            var home: Open? = null
            for (b in open) {
                val last = b.frags.last()
                val gap = f.top - last.bottom
                val overlap = minOf(f.right, last.right) - maxOf(f.left, last.left)
                if (gap < f.size * 0.9f && gap > -f.size * 0.6f && Math.abs(f.size - last.size) < 1.5f &&
                    Math.abs(f.left - last.left) < f.size * 2.5f && overlap > -f.size
                ) { home = b }
            }
            if (home != null) home.frags.add(f) else open.add(Open(arrayListOf(f)))
        }
        val out = ArrayList<Box>()
        for (b in open) {
            val fs = b.frags
            val x = fs.minOf { it.left }
            val y = fs.first().top
            val w = fs.maxOf { it.right } - x
            val h = fs.last().bottom - y
            val lines = fs.mapIndexed { i, f ->
                val pitch = if (i + 1 < fs.size) (fs[i + 1].bottom - f.bottom).coerceIn(f.size * 0.8f, f.size * 3f) else f.size * 1.2f
                Line(f.text, f.size, f.bold, pitch)
            }
            out.add(Box(x, y, w, h, lines))
        }
        return out
    }
}
