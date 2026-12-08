package com.inkwave.app

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import java.io.File

/** Writes plain text as a clean A4 PDF (Latin and Cyrillic letters). Letters the font does not have become a question mark. */
object TextPdf {
    private const val FS = 11f
    private const val LEAD = 15.5f
    private const val MARGIN = 54f

    fun make(c: Context, text: String, out: File, stop: () -> Boolean = { false }): Boolean {
        PDFBoxResourceLoader.init(c.applicationContext)
        val doc = PDDocument()
        return try {
            val font = c.assets.open("com/tom_roush/pdfbox/resources/ttf/LiberationSans-Regular.ttf").use { PDType0Font.load(doc, it) }
            val okCache = HashMap<Char, Boolean>()
            fun clean(s: String): String {
                val sb = StringBuilder()
                for (ch in s) {
                    val k = if (ch == '\t') ' ' else ch
                    if (k.code < 32) continue
                    val ok = okCache.getOrPut(k) { try { font.getStringWidth(k.toString()); true } catch (e: Exception) { false } }
                    sb.append(if (ok) k else '?')
                }
                return sb.toString()
            }
            val width = 595f - 2 * MARGIN
            val perPage = ((842f - 2 * MARGIN) / LEAD).toInt()
            val lines = ArrayList<String>()
            for (para in text.replace("\r", "").split("\n")) {
                if (para.isBlank()) { lines.add(""); continue }
                lines.addAll(TranslateLogic.wrap(clean(para), width) { font.getStringWidth(it) / 1000f * FS })
            }
            if (lines.isEmpty()) return false
            var i = 0
            while (i < lines.size) {
                if (stop()) return false
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(font, FS)
                    cs.newLineAtOffset(MARGIN, 842f - MARGIN - FS)
                    var n = 0
                    while (n < perPage && i < lines.size) {
                        val l = lines[i]
                        if (l.isNotEmpty()) cs.showText(l)
                        cs.newLineAtOffset(0f, -LEAD)
                        n++; i++
                    }
                    cs.endText()
                }
            }
            out.outputStream().use { doc.save(it) }
            true
        } catch (e: Throwable) { Diag.handle(e);
            false
        } finally {
            try { doc.close() } catch (e: Throwable) { Diag.handle(e) }
        }
    }
}
