package com.inkwave.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.FileOutputStream

/** The text of a PDF, a scan or photo (read on the phone), or a text file. Used by tools that need the words of a document. */
object DocText {
    const val MAX_PAGES = 100
    const val MAX_CHARS = 300_000

    /** [state]: 1 text found, 2 no text, 3 password protected, 4 could not be read, -1 cancelled. */
    class Result(val state: Int, val text: String, val scanned: Boolean, val cut: Boolean)

    fun displayName(c: Context, u: Uri): String {
        try {
            c.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) return it.getString(0).orEmpty().substringBeforeLast('.').ifBlank { "document" }
            }
        } catch (e: Exception) {
        }
        return "document"
    }

    fun read(c: Context, u: Uri, cancel: JobCancel, progress: (String) -> Unit, maxPages: Int = MAX_PAGES, maxChars: Int = MAX_CHARS): Result {
        var text = ""
        var cut = false
        var scanned = false
        try {
            val mime = c.contentResolver.getType(u) ?: ""
            if (mime.startsWith("text/")) {
                text = c.contentResolver.openInputStream(u)?.use { it.readBytes().take(maxChars * 4).toByteArray().toString(Charsets.UTF_8) } ?: ""
            } else if (mime.startsWith("image/")) {
                scanned = true
                progress(tr("Reading the picture…", "Читаю картинку…"))
                val bm = PhotoLoad.decode(c, u, 2200, 0)
                if (bm != null) {
                    text = OcrKit.readText(c, bm, "eng+rus", false)
                    bm.recycle()
                }
            } else {
                val f = TempFiles.fresh(c.cacheDir, "dt_src", ".pdf")
                try {
                    c.contentResolver.openInputStream(u)?.use { i -> FileOutputStream(f).use { o -> i.copyTo(o) } } ?: throw java.io.IOException("no input")
                    if (!MemGuard.pdfFits(f.length(), Runtime.getRuntime().maxMemory())) throw OutOfMemoryError("file too big")
                    PDFBoxResourceLoader.init(c.applicationContext)
                    val pages = ArrayList<String>()
                    PDDocument.load(f).use { doc ->
                        val total = doc.numberOfPages
                        val n = minOf(total, maxPages)
                        if (total > n) cut = true
                        val ts = PDFTextStripper()
                        for (p in 1..n) {
                            cancel.check()
                            progress(tr("Reading the text… $p / $n", "Читаю текст… $p / $n"))
                            ts.startPage = p
                            ts.endPage = p
                            pages.add(ts.getText(doc).trim())
                        }
                    }
                    val need = pages.indices.filter { pages[it].length < 20 }
                    if (need.isNotEmpty()) {
                        scanned = true
                        val pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
                        val r = try { PdfRenderer(pfd) } catch (e: Throwable) { try { pfd.close() } catch (x: Throwable) { }; throw e }
                        try {
                            val sample = pages.filter { it.length >= 20 }.joinToString(" ")
                            val lang = if (sample.isBlank()) "eng+rus" else TranslateLogic.guessReadCode(sample)
                            for ((k, idx) in need.withIndex()) {
                                cancel.check()
                                progress(tr("Reading scanned pages… ${k + 1} / ${need.size}", "Читаю сканы… ${k + 1} / ${need.size}"))
                                val pg = r.openPage(idx)
                                try {
                                    val sz = PdfImport.pixelSize(pg.width, pg.height, 2000)
                                    val bm = Bitmap.createBitmap(sz[0], sz[1], Bitmap.Config.ARGB_8888)
                                    bm.eraseColor(android.graphics.Color.WHITE)
                                    pg.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                    pages[idx] = OcrKit.readText(c, bm, lang, false)
                                    bm.recycle()
                                } finally {
                                    pg.close()
                                }
                            }
                        } finally {
                            try { r.close() } catch (e: Throwable) { Diag.handle(e) }
                            try { pfd.close() } catch (e: Throwable) { Diag.handle(e) }
                        }
                    }
                    text = pages.filter { it.isNotBlank() }.joinToString("\n\n")
                } finally {
                    TempFiles.delete(f)
                }
            }
            if (text.length > maxChars) { text = text.substring(0, maxChars); cut = true }
        } catch (e: JobCancelled) {
            return Result(-1, "", scanned, cut)
        } catch (e: InvalidPasswordException) {
            return Result(3, "", scanned, cut)
        } catch (e: OutOfMemoryError) {
            return Result(4, "", scanned, cut)
        } catch (e: Throwable) { Diag.handle(e);
            return Result(4, "", scanned, cut)
        }
        return Result(if (text.isBlank()) 2 else 1, text, scanned, cut)
    }
}
