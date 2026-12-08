package com.inkwave.app

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition

/** Reads the lines of a PDF with their font sizes, for finding headings. Pages without text give no lines. */
object HeadingScan {
    const val MAX_PAGES = 400

    private class Word(val text: String, val size: Float, val y: Float)

    private class Collector : PDFTextStripper() {
        val words = ArrayList<Word>()

        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
            val tps = textPositions ?: return
            val t = (text ?: "").trim()
            if (t.isEmpty() || tps.isEmpty()) return
            var sum = 0f
            for (tp in tps) sum += tp.fontSizeInPt
            words.add(Word(t, sum / tps.size, tps[0].yDirAdj))
        }
    }

    fun lines(doc: PDDocument, cancel: JobCancel, progress: (Int, Int) -> Unit): List<BookmarkLogic.Line> {
        val out = ArrayList<BookmarkLogic.Line>()
        val n = minOf(doc.numberOfPages, MAX_PAGES)
        for (p in 0 until n) {
            cancel.check()
            progress(p + 1, n)
            val c = Collector()
            c.startPage = p + 1
            c.endPage = p + 1
            c.getText(doc)
            var text = StringBuilder()
            var size = 0f
            var count = 0
            var y = Float.NaN
            fun flush() {
                if (text.isNotEmpty()) out.add(BookmarkLogic.Line(text.toString(), size / maxOf(count, 1), p))
                text = StringBuilder(); size = 0f; count = 0
            }
            for (w in c.words) {
                if (!y.isNaN() && Math.abs(w.y - y) > maxOf(2f, w.size * 0.4f)) flush()
                if (text.isNotEmpty()) text.append(' ')
                text.append(w.text)
                size += w.size
                count++
                y = w.y
            }
            flush()
        }
        return out
    }
}
