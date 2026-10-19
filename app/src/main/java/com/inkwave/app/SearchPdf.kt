package com.inkwave.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.googlecode.tesseract.android.TessBaseAPI
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

// Searchable PDF: the scan picture, plus invisible text placed over each word.
// Uses Tesseract4Android (Apache 2.0) and PdfBox-Android (Apache 2.0).
object SearchPdf {
    private class W(val text: String, val l: Int, val t: Int, val r: Int, val b: Int)

    private fun ready(c: Context, lang: String): File {
        val base = File(c.filesDir, "ocr")
        val td = File(base, "tessdata")
        val data = File(td, lang + ".traineddata")
        if (!data.exists()) {
            td.mkdirs()
            val tmp = File(td, lang + ".tmp")
            c.assets.open("tessdata/" + lang + ".traineddata").use { input ->
                FileOutputStream(tmp).use { o -> input.copyTo(o) }
            }
            tmp.renameTo(data)
        }
        return base
    }

    private fun readWords(api: TessBaseAPI, bmp: Bitmap): ArrayList<W> {
        val res = ArrayList<W>()
        api.setImage(bmp)
        api.getUTF8Text()
        val iter = api.getResultIterator() ?: return res
        try {
            iter.begin()
            do {
                val tx = iter.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_WORD)
                val bb = iter.getBoundingBox(TessBaseAPI.PageIteratorLevel.RIL_WORD)
                if (tx != null && tx.isNotBlank() && bb != null && bb.size >= 4) {
                    res.add(W(tx.trim(), bb[0], bb[1], bb[2], bb[3]))
                }
            } while (iter.next(TessBaseAPI.PageIteratorLevel.RIL_WORD))
        } finally {
            // this Tesseract version has no recycle() on the iterator; it is released with the engine
        }
        return res
    }

    fun build(c: Context, dir: File, lang: String, out: File, onProg: (Int, Int) -> Unit): Boolean {
        var total = 0
        while (File(dir, "p" + total + ".jpg").exists()) total++
        if (total == 0) return false
        val base = ready(c, lang)
        val api = TessBaseAPI()
        val doc = PDDocument()
        try {
            if (!api.init(base.absolutePath, lang)) return false
            val font = c.assets.open("com/tom_roush/pdfbox/resources/ttf/LiberationSans-Regular.ttf").use { st -> PDType0Font.load(doc, st) }
            for (n in 0 until total) {
                val bmp = BitmapFactory.decodeFile(File(dir, "p" + n + ".jpg").absolutePath) ?: continue
                onProg(n + 1, total)
                val pw = 595f
                val sc = pw / bmp.width
                val ph = bmp.height * sc
                val page = PDPage(PDRectangle(pw, ph))
                doc.addPage(page)
                val img = JPEGFactory.createFromImage(doc, bmp)
                val words = readWords(api, bmp)
                val cs = PDPageContentStream(doc, page)
                try {
                    cs.drawImage(img, 0f, 0f, pw, ph)
                    cs.beginText()
                    cs.setRenderingMode(RenderingMode.NEITHER)
                    for (w in words) {
                        try {
                            val tw = font.getStringWidth(w.text) / 1000f
                            val fs = max(4f, (w.b - w.t) * sc)
                            val bw = (w.r - w.l) * sc
                            val tpw = tw * fs
                            val sx = if (tpw > 0f) min(5f, max(0.2f, bw / tpw)).toDouble() else 1.0
                            cs.setFont(font, fs)
                            cs.setTextMatrix(sx, 0.0, 0.0, 1.0, (w.l * sc).toDouble(), (ph - w.b * sc).toDouble())
                            cs.showText(w.text)
                        } catch (e: Throwable) {
                        }
                    }
                    cs.endText()
                } finally {
                    cs.close()
                }
                bmp.recycle()
            }
            FileOutputStream(out).use { os -> doc.save(os) }
            return true
        } catch (e: Throwable) {
            return false
        } finally {
            api.recycle()
            doc.close()
        }
    }
}
