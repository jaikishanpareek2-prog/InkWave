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
    // Page size (A4, portrait or landscape) and where the picture sits on it, in points. Returns pw, ph, left, top, width, height.
    fun place(w: Int, h: Int, margin: Float = 12f): FloatArray {
        val land = w > h
        val pw = if (land) 842f else 595f
        val ph = if (land) 595f else 842f
        val sc = min((pw - 2 * margin) / w, (ph - 2 * margin) / h)
        val dw = w * sc
        val dh = h * sc
        return floatArrayOf(pw, ph, (pw - dw) / 2f, (ph - dh) / 2f, dw, dh)
    }

    fun make(c: Context, files: List<File>, out: File): Boolean {
        if (files.isEmpty()) return false
        PDFBoxResourceLoader.init(c.applicationContext)
        val doc = PDDocument()
        return try {
            for (f in files) {
                val img = f.inputStream().use { JPEGFactory.createFromStream(doc, it) }
                val p = place(img.width, img.height)
                val page = PDPage(PDRectangle(p[0], p[1]))
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs -> cs.drawImage(img, p[2], p[3], p[4], p[5]) }
            }
            out.outputStream().use { doc.save(it) }
            true
        } catch (e: Throwable) {
            false
        } finally {
            try { doc.close() } catch (e: Throwable) { }
        }
    }
}
