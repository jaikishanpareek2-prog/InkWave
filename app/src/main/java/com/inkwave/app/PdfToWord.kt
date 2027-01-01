package com.inkwave.app

import android.content.Context
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.graphics.pdf.PdfRenderer
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/** Makes a Word (.docx) file from a PDF on the phone: text with headings, pictures, and OCR for scanned pages. */
object PdfToWord {
    const val MAX_PAGES = 500

    class Result(val pages: Int, val scanned: Int, val pictures: Int, val skippedPictures: Int, val docPages: Int = 0)

    private class Seg(val text: String, val size: Float, val bold: Boolean, val top: Float, val bottom: Float, val left: Float)

    private class Collector : PDFTextStripper() {
        val segs = ArrayList<Seg>()
        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
            val tps = textPositions ?: return
            val t = (text ?: "").trim()
            if (t.isEmpty() || tps.isEmpty()) return
            var size = 0f
            var boldN = 0
            for (tp in tps) {
                size += tp.fontSizeInPt
                val n = (tp.font?.name ?: "").lowercase()
                if (n.contains("bold") || n.contains("black") || n.contains("heavy")) boldN++
            }
            val first = tps[0]
            val s = size / tps.size
            segs.add(Seg(t, s, boldN * 2 > tps.size, first.yDirAdj - s, first.yDirAdj, first.xDirAdj))
        }
    }

    private fun lines(segs: List<Seg>): List<WordLayout.Line> {
        val out = ArrayList<WordLayout.Line>()
        var i = 0
        while (i < segs.size) {
            var t = segs[i].text
            var size = segs[i].size
            var bold = segs[i].bold
            val top = segs[i].top
            val bottom = segs[i].bottom
            val left = segs[i].left
            var j = i + 1
            while (j < segs.size && Math.abs(segs[j].bottom - bottom) < maxOf(2f, size * 0.35f)) {
                t += " " + segs[j].text
                size = maxOf(size, segs[j].size)
                bold = bold && segs[j].bold
                j++
            }
            out.add(WordLayout.Line(t, size, bold, top, bottom, left))
            i = j
        }
        return out
    }

    private class Pics(val list: ArrayList<DocxWriter.Block.Picture> = ArrayList(), var skipped: Int = 0)

    private fun collect(res: PDResources?, depth: Int, seen: HashSet<Any>, pics: Pics, cancel: JobCancel) {
        if (res == null || depth > 4) return
        for (name in res.xObjectNames) {
            cancel.check()
            if (pics.list.size >= ExtractLogic.MAX_IMAGES) return
            val x = try { res.getXObject(name) } catch (e: Throwable) { Diag.handle(e); pics.skipped++; continue }
            if (x is PDFormXObject) {
                if (seen.add(x.cosObject)) collect(x.resources, depth + 1, seen, pics, cancel)
            } else if (x is PDImageXObject) {
                if (!seen.add(x.cosObject)) continue
                if (!ExtractLogic.worthSaving(x.width, x.height)) continue
                var bm: Bitmap? = null
                try {
                    bm = x.image
                    val png = bm.hasAlpha()
                    val long = maxOf(bm.width, bm.height)
                    val use = if (long > 1600) Bitmap.createScaledBitmap(bm, maxOf(1, bm.width * 1600 / long), maxOf(1, bm.height * 1600 / long), true) else bm
                    val bo = ByteArrayOutputStream()
                    if (!(if (png) use.compress(Bitmap.CompressFormat.PNG, 100, bo) else use.compress(Bitmap.CompressFormat.JPEG, 90, bo))) throw java.io.IOException("compress")
                    // Word shows 96 dpi; a 1600 px picture would be huge, so keep the shape and let the writer fit it to the page.
                    pics.list.add(DocxWriter.Block.Picture(bo.toByteArray(), if (png) "png" else "jpg", use.width, use.height))
                    if (use !== bm) use.recycle()
                } catch (e: OutOfMemoryError) {
                    pics.skipped++
                } catch (e: JobCancelled) {
                    throw e
                } catch (e: Throwable) {
                    // a picture that cannot be decoded is left out and counted; it never stops the conversion
                    Diag.handle(e)
                    pics.skipped++
                } finally {
                    bm?.recycle()
                }
            }
        }
    }

    /** Reads [src] and writes the .docx to [out]. Throws JobCancelled and InvalidPasswordException. */
    fun convert(c: Context, src: File, out: File, withPictures: Boolean, cancel: JobCancel, progress: (Int, Int, Boolean) -> Unit): Result {
        PDFBoxResourceLoader.init(c.applicationContext)
        val blocks = ArrayList<DocxWriter.Block>()
        var scannedPages = 0
        var pictures = 0
        var skipped = 0
        val texts = ArrayList<List<WordLayout.Line>>()
        val picsPer = ArrayList<List<DocxWriter.Block.Picture>>()
        var total = 0
        var all = 0
        PDDocument.load(src).use { doc ->
            all = doc.numberOfPages
            total = minOf(doc.numberOfPages, MAX_PAGES)
            val seen = HashSet<Any>()
            for (p in 0 until total) {
                cancel.check()
                progress(p + 1, total, false)
                val col = Collector()
                col.startPage = p + 1
                col.endPage = p + 1
                col.getText(doc)
                texts.add(lines(col.segs))
                if (withPictures) {
                    val pc = Pics()
                    collect(doc.getPage(p).resources, 0, seen, pc, cancel)
                    picsPer.add(pc.list)
                    skipped += pc.skipped
                } else picsPer.add(emptyList())
            }
        }
        val allLines = texts.flatten()
        val body = WordLayout.bodySize(allLines)
        val need = texts.indices.filter { texts[it].sumOf { l -> l.text.length } < 20 }
        val ocrText = HashMap<Int, String>()
        if (need.isNotEmpty()) {
            val pfd = ParcelFileDescriptor.open(src, ParcelFileDescriptor.MODE_READ_ONLY)
            val r = try { PdfRenderer(pfd) } catch (e: Throwable) { try { pfd.close() } catch (x: Throwable) { }; throw e }
            try {
                val sample = allLines.joinToString(" ") { it.text }
                val lang = if (sample.isBlank()) "eng+rus" else TranslateLogic.guessReadCode(sample)
                for ((k, idx) in need.withIndex()) {
                    cancel.check()
                    progress(k + 1, need.size, true)
                    val pg = r.openPage(idx)
                    try {
                        val sz = PdfImport.pixelSize(pg.width, pg.height, 2400)
                        val bm = Bitmap.createBitmap(sz[0], sz[1], Bitmap.Config.ARGB_8888)
                        bm.eraseColor(android.graphics.Color.WHITE)
                        pg.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        try { ocrText[idx] = OcrKit.readText(c, bm, lang, false) } finally { bm.recycle() }
                    } finally {
                        pg.close()
                    }
                }
            } finally {
                try { r.close() } catch (e: Throwable) { Diag.handle(e) }
                try { pfd.close() } catch (e: Throwable) { Diag.handle(e) }
            }
            scannedPages = ocrText.count { it.value.isNotBlank() }
        }
        for (p in 0 until total) {
            if (p > 0) blocks.add(DocxWriter.Block.PageBreak)
            // a page the reader found nothing on keeps its own text and pictures instead of coming out blank
            val ocr = ocrText[p]?.takeIf { it.isNotBlank() }
            if (ocr != null) {
                for (para in ocr.split(Regex("\n\\s*\n"))) {
                    var s = ""
                    for (ln in para.lines()) {
                        val t = ln.trim()
                        if (t.isEmpty()) continue
                        s = if (s.isEmpty()) t else WordLayout.join(s, t)
                    }
                    if (s.isNotEmpty()) blocks.add(DocxWriter.Block.Para(listOf(DocxWriter.Run(s))))
                }
            } else {
                val outs = WordLayout.paragraphs(texts[p], body)
                var from = 0
                // a paragraph that runs over a page break is joined back into one
                val first = outs.firstOrNull()
                val lastIdx = blocks.indexOfLast { it is DocxWriter.Block.Para }
                val prevPara = if (lastIdx >= 0) blocks[lastIdx] as DocxWriter.Block.Para else null
                val prevRun = prevPara?.runs?.singleOrNull()
                if (first != null && first.heading == 0 && prevPara != null && prevPara.heading == 0 && prevRun != null &&
                    blocks.lastOrNull() is DocxWriter.Block.PageBreak && lastIdx == blocks.size - 2 &&
                    WordLayout.isOpenEnd(prevRun.text) && WordLayout.continuesSentence(first.text)) {
                    blocks.removeAt(blocks.size - 1)
                    blocks[lastIdx] = DocxWriter.Block.Para(listOf(DocxWriter.Run(WordLayout.join(prevRun.text, first.text), bold = prevRun.bold)), 0)
                    from = 1
                }
                for (pp in outs.drop(from)) {
                    blocks.add(DocxWriter.Block.Para(listOf(DocxWriter.Run(pp.text, bold = pp.bold && pp.heading == 0)), pp.heading))
                }
            }
            if (ocr == null) for (pic in picsPer[p]) { blocks.add(pic); pictures++ }
        }
        FileOutputStream(out).use { DocxWriter.write(blocks, it) }
        return Result(total, scannedPages, pictures, skipped, all)
    }
}
