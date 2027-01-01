package com.inkwave.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File
import java.io.FileOutputStream

/** Finds the tables of a PDF on the phone and writes them to an .xlsx, one sheet per page. */
object PdfToExcel {
    const val MAX_PAGES = 500

    class Result(val pages: Int, val tables: Int, val sheets: Int, val scanned: Int, val docPages: Int = 0)

    internal class Collector : PDFTextStripper() {
        val words = ArrayList<TableDetect.Word>()
        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
            val tps = textPositions ?: return
            var sb = StringBuilder()
            var x0 = 0f
            var x1 = 0f
            var top = 0f
            var bottom = 0f
            var boldN = 0
            var n = 0
            fun flush() {
                if (sb.isNotBlank()) words.add(TableDetect.Word(sb.toString().trim(), x0, x1, top, bottom, n > 0 && boldN * 2 > n))
                sb = StringBuilder()
                boldN = 0
                n = 0
            }
            for (tp in tps) {
                val u = tp.unicode ?: continue
                if (u.isBlank()) { flush(); continue }
                val size = tp.fontSizeInPt
                if (sb.isNotEmpty() && tp.xDirAdj - x1 > size * 0.3f) flush()
                if (sb.isEmpty()) { x0 = tp.xDirAdj; top = tp.yDirAdj - size; bottom = tp.yDirAdj }
                sb.append(u)
                n++
                val fn = (tp.font?.name ?: "").lowercase()
                if (fn.contains("bold") || fn.contains("black") || fn.contains("heavy")) boldN++
                x1 = tp.xDirAdj + tp.widthDirAdj
            }
            flush()
        }
    }

    fun convert(c: Context, src: File, out: File, cancel: JobCancel, progress: (Int, Int, Boolean) -> Unit): Result {
        PDFBoxResourceLoader.init(c.applicationContext)
        val perPage = ArrayList<List<TableDetect.Table>>()
        var total = 0
        val needOcr = ArrayList<Int>()
        var all = 0
        PDDocument.load(src).use { doc ->
            all = doc.numberOfPages
            total = minOf(doc.numberOfPages, MAX_PAGES)
            for (p in 0 until total) {
                cancel.check()
                progress(p + 1, total, false)
                val col = Collector()
                col.startPage = p + 1
                col.endPage = p + 1
                col.getText(doc)
                if (col.words.sumOf { it.text.length } < 20) needOcr.add(p)
                perPage.add(TableDetect.tables(col.words))
            }
        }
        val fromOcr = HashMap<Int, TableDetect.Table>()
        if (needOcr.isNotEmpty()) {
            val pfd = ParcelFileDescriptor.open(src, ParcelFileDescriptor.MODE_READ_ONLY)
            val r = try { PdfRenderer(pfd) } catch (e: Throwable) { try { pfd.close() } catch (x: Throwable) { }; throw e }
            try {
                for ((k, idx) in needOcr.withIndex()) {
                    cancel.check()
                    progress(k + 1, needOcr.size, true)
                    val pg = r.openPage(idx)
                    try {
                        val sz = PdfImport.pixelSize(pg.width, pg.height, 2400)
                        val bm = Bitmap.createBitmap(sz[0], sz[1], Bitmap.Config.ARGB_8888)
                        bm.eraseColor(android.graphics.Color.WHITE)
                        pg.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val t = OcrKit.readText(c, bm, "eng+rus", true)
                        bm.recycle()
                        val tb = TableDetect.tableFromText(t)
                        if (tb != null) fromOcr[idx] = tb
                    } finally {
                        pg.close()
                    }
                }
            } finally {
                try { r.close() } catch (e: Throwable) { Diag.handle(e) }
                try { pfd.close() } catch (e: Throwable) { Diag.handle(e) }
            }
        }
        val sheets = ArrayList<XlsxWriter.Sheet>()
        var tables = 0
        for (p in 0 until total) {
            val list = ArrayList(perPage[p])
            fromOcr[p]?.let { list.add(it) }
            if (list.isEmpty()) continue
            val rows = ArrayList<List<String>>()
            val bold = HashSet<Int>()
            for (t in list) {
                if (rows.isNotEmpty()) rows.add(emptyList())
                bold.add(rows.size)
                rows.addAll(t.rows)
                tables++
            }
            sheets.add(XlsxWriter.Sheet("Page ${p + 1}", rows, bold))
        }
        if (sheets.isEmpty()) return Result(total, 0, 0, fromOcr.size, all)
        FileOutputStream(out).use { XlsxWriter.write(sheets, it) }
        return Result(total, tables, sheets.size, fromOcr.size, all)
    }
}
