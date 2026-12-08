package com.inkwave.app

import android.content.Context
import android.graphics.Bitmap
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File

/** The words of a PDF with their places on the pages. Text PDFs are read directly; pages without text are read with OCR on the phone. */
object PdfWords {
    const val MAX_PAGES = 60

    class Doc(val toks: List<DiffLogic.Tok>, val pageCount: Int, val scannedPages: Int, val cut: Boolean)

    private class Collector(val sink: MutableList<DiffLogic.Tok>) : PDFTextStripper() {
        var page = 0

        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
            val tps = textPositions ?: return
            var sb = StringBuilder()
            var l = Float.MAX_VALUE
            var t = Float.MAX_VALUE
            var r = 0f
            var b = 0f
            var pw = 1f
            var ph = 1f
            fun flush() {
                if (sb.isNotEmpty() && pw > 0f && ph > 0f) {
                    sink.add(DiffLogic.Tok(sb.toString(), page, (l / pw).coerceIn(0f, 1f), (t / ph).coerceIn(0f, 1f), (r / pw).coerceIn(0f, 1f), (b / ph).coerceIn(0f, 1f)))
                }
                sb = StringBuilder()
                l = Float.MAX_VALUE; t = Float.MAX_VALUE; r = 0f; b = 0f
            }
            for (tp in tps) {
                val u = tp.unicode ?: ""
                if (u.isBlank()) { flush(); continue }
                sb.append(u)
                l = minOf(l, tp.xDirAdj)
                r = maxOf(r, tp.xDirAdj + tp.widthDirAdj)
                t = minOf(t, tp.yDirAdj - tp.heightDir)
                b = maxOf(b, tp.yDirAdj)
                pw = tp.pageWidth
                ph = tp.pageHeight
            }
            flush()
        }
    }

    /**
     * Reads [src]. Throws JobCancelled after Cancel and InvalidPasswordException for a locked file.
     * [progress] gets the page number and the total.
     */
    fun extract(c: Context, src: PageSource, cancel: JobCancel, progress: (Int, Int, Boolean) -> Unit): Doc {
        PDFBoxResourceLoader.init(c.applicationContext)
        val total = src.pageCount
        val n = minOf(total, MAX_PAGES)
        val toks = ArrayList<DiffLogic.Tok>()
        val perPage = ArrayList<List<DiffLogic.Tok>>()
        PDDocument.load(src.file).use { doc ->
            for (p in 0 until n) {
                cancel.check()
                progress(p + 1, n, false)
                val sink = ArrayList<DiffLogic.Tok>()
                val col = Collector(sink)
                col.page = p
                col.startPage = p + 1
                col.endPage = p + 1
                col.getText(doc)
                perPage.add(sink)
            }
        }
        var scanned = 0
        val need = perPage.indices.filter { perPage[it].size < 3 }
        val ocr = HashMap<Int, List<DiffLogic.Tok>>()
        for ((k, p) in need.withIndex()) {
            cancel.check()
            progress(k + 1, need.size, true)
            val bm = src.render(p, 2000) ?: continue
            try {
                val words = RedactLogic.parseHocr(OcrLayout.hocr(c, bm))
                val w = bm.width.toFloat()
                val h = bm.height.toFloat()
                ocr[p] = words.map { DiffLogic.Tok(it.text, p, it.x0 / w, it.y0 / h, it.x1 / w, it.y1 / h) }
                if (words.isNotEmpty()) scanned++
            } finally {
                bm.recycle()
            }
        }
        for (p in 0 until n) toks.addAll(ocr[p] ?: perPage[p])
        return Doc(toks, total, scanned, total > n)
    }
}
