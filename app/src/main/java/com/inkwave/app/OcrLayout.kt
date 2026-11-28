package com.inkwave.app

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.io.FileOutputStream

// Reads a scanned page and tells where each line of text sits (Tesseract hOCR), for Edit PDF.
object OcrLayout {
    private fun ensure(c: Context, base: File, lang: String): Boolean {
        val td = File(base, "tessdata")
        val data = File(td, lang + ".traineddata")
        if (data.exists()) return true
        return try {
            td.mkdirs()
            val tmp = File(td, lang + ".tmp")
            c.assets.open("tessdata/" + lang + ".traineddata").use { i -> FileOutputStream(tmp).use { o -> i.copyTo(o) } }
            tmp.renameTo(data)
        } catch (t: Throwable) {
            false
        }
    }

    fun hocr(c: Context, page: Bitmap): String {
        val base = File(c.filesDir, "ocr")
        val langs = ArrayList<String>()
        if (ensure(c, base, "eng")) langs.add("eng")
        if (ensure(c, base, "rus")) langs.add("rus")
        if (langs.isEmpty()) return ""
        val api = TessBaseAPI()
        try {
            if (!api.init(base.absolutePath, langs.joinToString("+"))) return ""
            api.setVariable("user_defined_dpi", "300")
            api.setVariable("preserve_interword_spaces", "1")
            api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
            api.setImage(page)
            return api.getHOCRText(0) ?: ""
        } finally {
            api.recycle()
        }
    }

    private fun clean(s: String): String {
        return s.replace(Regex("<[^>]+>"), "")
            .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&")
            .trim()
    }

    // sc is how many pixels the OCR picture has for one page point
    fun parse(html: String, sc: Float): List<EBlock> {
        val out = ArrayList<EBlock>()
        if (html.isEmpty()) return out
        val parts = html.split(Regex("class=['\"]ocr_line['\"]"))
        val bboxRe = Regex("bbox (\\d+) (\\d+) (\\d+) (\\d+)")
        val baseRe = Regex("baseline (-?[0-9.]+) (-?[0-9.]+)")
        val confRe = Regex("x_wconf (\\d+)")
        val wordRe = Regex("(<span[^>]*class=['\"]ocrx_word['\"][^>]*>)(.*?)</span>", RegexOption.DOT_MATCHES_ALL)
        for (i in 1 until parts.size) {
            if (out.size >= 400) break
            val seg = parts[i]
            val head = seg.substringBefore(">")
            val bb = bboxRe.find(head) ?: continue
            val x0 = bb.groupValues[1].toFloat()
            val y0 = bb.groupValues[2].toFloat()
            val x1 = bb.groupValues[3].toFloat()
            val y1 = bb.groupValues[4].toFloat()
            val words = ArrayList<String>()
            var confSum = 0f
            var confN = 0
            for (m in wordRe.findAll(seg)) {
                val w = clean(m.groupValues[2])
                if (w.isEmpty()) continue
                words.add(w)
                val cf = confRe.find(m.groupValues[1])
                if (cf != null) {
                    confSum += cf.groupValues[1].toFloat()
                    confN++
                }
            }
            if (words.isEmpty()) continue
            if (confN > 0 && confSum / confN < 40f) continue
            val text = words.joinToString(" ")
            var letters = 0
            for (ch in text) if (ch.isLetterOrDigit()) letters++
            if (letters == 0) continue
            val inter = baseRe.find(head)?.groupValues?.get(2)?.toFloatOrNull() ?: (-(y1 - y0) * 0.2f)
            val baseline = y1 + inter
            var fs = (baseline - y0) / sc / 0.76f
            if (fs < 5f) fs = 5f
            if (fs > 80f) fs = 80f
            val b = EBlock(x0 / sc, x1 / sc, baseline / sc, fs, text, false, false, 0)
            b.topOv = y0 / sc - 0.5f
            b.botOv = y1 / sc + 0.5f
            out.add(b)
        }
        return out
    }
}
