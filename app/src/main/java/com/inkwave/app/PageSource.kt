package com.inkwave.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileOutputStream

/** A PDF copied to a private temp file and opened for showing pages. Close it when done; it removes the temp file. */
class PageSource private constructor(private val cache: File, val file: File, private val pfd: ParcelFileDescriptor, private val renderer: PdfRenderer) {
    val pageCount: Int = renderer.pageCount
    private val lock = Any()
    private var closed = false

    class Locked : RuntimeException("locked")

    fun render(i: Int, long: Int): Bitmap? = try {
        synchronized(lock) {
            if (closed) return@synchronized null
            val pg = renderer.openPage(i)
            try {
                val sz = PdfImport.pixelSize(pg.width, pg.height, long)
                val bm = Bitmap.createBitmap(sz[0], sz[1], Bitmap.Config.ARGB_8888)
                bm.eraseColor(android.graphics.Color.WHITE)
                pg.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bm
            } finally {
                pg.close()
            }
        }
    } catch (e: Throwable) { Diag.handle(e);
        null
    }

    fun close() {
        // wait for a page that is being drawn; PdfRenderer is not safe to close at the same time
        synchronized(lock) {
            if (closed) return
            closed = true
            try { renderer.close() } catch (e: Throwable) { Diag.handle(e) }
            try { pfd.close() } catch (e: Throwable) { Diag.handle(e) }
        }
        TempFiles.delete(file)
    }

    companion object {
        /** Throws [Locked] for a password protected PDF and IOException when the file cannot be read. */
        fun open(c: Context, u: Uri, prefix: String): PageSource {
            val f = TempFiles.fresh(c.cacheDir, prefix, ".pdf")
            try {
                c.contentResolver.openInputStream(u)?.use { i -> FileOutputStream(f).use { o -> i.copyTo(o) } } ?: throw java.io.IOException("no input")
                val p = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
                try {
                    return PageSource(c.cacheDir, f, p, PdfRenderer(p))
                } catch (e: SecurityException) {
                    try { p.close() } catch (x: Throwable) { Diag.handle(x) }
                    throw Locked()
                } catch (e: Throwable) {
                    try { p.close() } catch (x: Throwable) { Diag.handle(x) }
                    throw e
                }
            } catch (e: Throwable) {
                TempFiles.delete(f)
                throw e
            }
        }
    }
}
