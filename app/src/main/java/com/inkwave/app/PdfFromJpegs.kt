package com.inkwave.app

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import java.io.File
import kotlin.math.min

// Builds the scan PDF page by page from the saved page pictures, so only one picture is in memory at a time.
object PdfFromJpegs {
    // size: 0 = A4, 1 = Letter, 2 = same shape as the photo. Margin is in points.
    class Spec(val size: Int = 0, val margin: Float = 12f)

    // Page size and where the picture sits on it, in points. Returns pw, ph, left, top, width, height.
    fun place(w: Int, h: Int, margin: Float = 12f): FloatArray = place(w, h, Spec(0, margin))

    fun place(w: Int, h: Int, spec: Spec): FloatArray {
        val land = w > h
        val m = spec.margin
        if (spec.size == 2) {
            val sc = 800f / maxOf(w, h)
            val dw = w * sc
            val dh = h * sc
            return floatArrayOf(dw + 2 * m, dh + 2 * m, m, m, dw, dh)
        }
        val short = if (spec.size == 1) 612f else 595f
        val long = if (spec.size == 1) 792f else 842f
        val pw = if (land) long else short
        val ph = if (land) short else long
        val sc = min((pw - 2 * m) / w, (ph - 2 * m) / h)
        val dw = w * sc
        val dh = h * sc
        return floatArrayOf(pw, ph, (pw - dw) / 2f, (ph - dh) / 2f, dw, dh)
    }

    fun make(c: Context, files: List<File>, out: File, spec: Spec = Spec(), stop: () -> Boolean = { false }): Boolean {
        if (files.isEmpty()) return false
        PDFBoxResourceLoader.init(c.applicationContext)
        val doc = PDDocument()
        return try {
            for (f in files) {
                if (stop()) return false
                val img = f.inputStream().use { JPEGFactory.createFromStream(doc, it) }
                val p = place(img.width, img.height, spec)
                val page = PDPage(PDRectangle(p[0], p[1]))
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs -> cs.drawImage(img, p[2], p[3], p[4], p[5]) }
            }
            out.outputStream().use { doc.save(it) }
            true
        } catch (e: Throwable) { Diag.handle(e);
            false
        } finally {
            try { doc.close() } catch (e: Throwable) { Diag.handle(e); }
        }
    }
}
