package com.inkwave.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileOutputStream

/**
 * Adds a PDF to My scans. The original PDF is kept as it is (text stays selectable), and each page is
 * also saved as a picture, so the document works with sharing as pictures, Search PDF and the thumbnail.
 */
object PdfImport {
    const val MAX_PAGES = 500
    const val MAX_BYTES = 250L * 1024L * 1024L
    private const val THUMB_SIDE = 260

    sealed class Result {
        class Ok(val id: String) : Result()
        object Locked : Result()
        object TooManyPages : Result()
        object TooBig : Result()
        object Failed : Result()
        object Cancelled : Result()
        class NoSpace(val needMb: Long, val freeMb: Long) : Result()
    }

    /** Size in pixels for a page of [w] by [h] points, with the longer side at [longSide]. */
    fun pixelSize(w: Int, h: Int, longSide: Int): IntArray {
        if (w <= 0 || h <= 0) return intArrayOf(longSide * 7 / 10, longSide)
        val s = longSide.toFloat() / maxOf(w, h)
        return intArrayOf(maxOf(1, Math.round(w * s)), maxOf(1, Math.round(h * s)))
    }

    fun metaText(name: String, now: Long, pages: Int): String = name.replace('\n', ' ').replace('\r', ' ').trim().ifEmpty { "Document" } + "\n" + now + "\n" + pages + "\n"

    fun import(ctx: Context, uri: Uri, name: String, cancel: JobCancel? = null): Result {
        val id = "s" + System.currentTimeMillis()
        val dir = File(ScanImg.scansDir(ctx), id)
        var done = false
        try {
            dir.mkdirs()
            val pdf = File(dir, "scan.pdf")
            var total = 0L
            val input = ctx.contentResolver.openInputStream(uri) ?: return Result.Failed
            input.use { i ->
                FileOutputStream(pdf).use { o ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = i.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) return Result.TooBig
                        o.write(buf, 0, n)
                    }
                }
            }
            val pfd = ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY)
            val r = try {
                PdfRenderer(pfd)
            } catch (e: SecurityException) {
                try { pfd.close() } catch (x: Exception) {}
                return Result.Locked
            } catch (e: Throwable) {
                try { pfd.close() } catch (x: Exception) {}
                throw e
            }
            try {
                val count = r.pageCount
                if (count < 1) return Result.Failed
                if (count > MAX_PAGES) return Result.TooManyPages
                // Every page becomes a picture too, so check the room before starting and use smaller pictures when it is tight.
                val free = try { android.os.StatFs(ScanImg.scansDir(ctx).absolutePath).availableBytes } catch (e: Exception) { Long.MAX_VALUE }
                val side = ImportBudget.chooseSide(count, 0, free)
                if (side == 0) return Result.NoSpace(ImportBudget.mb(ImportBudget.needed(count, 0, ImportBudget.SIDES.last())), ImportBudget.mb(free))
                for (n in 0 until count) {
                    if (cancel != null && cancel.cancelled) return Result.Cancelled
                    if (n % 10 == 9) {
                        val left = try { android.os.StatFs(ScanImg.scansDir(ctx).absolutePath).availableBytes } catch (e: Exception) { Long.MAX_VALUE }
                        if (left < ImportBudget.MIN_FREE_DURING) return Result.NoSpace(ImportBudget.mb(ImportBudget.needed(count - n, 0, side)), ImportBudget.mb(left))
                    }
                    val p = r.openPage(n)
                    try {
                        val sz = pixelSize(p.width, p.height, side)
                        val b = Bitmap.createBitmap(sz[0], sz[1], Bitmap.Config.ARGB_8888)
                        b.eraseColor(android.graphics.Color.WHITE)
                        p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        FileOutputStream(File(dir, "p" + n + ".jpg")).use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                        if (n == 0) {
                            val th = ScanImg.limit(b, THUMB_SIDE)
                            FileOutputStream(File(dir, "thumb.jpg")).use { th.compress(Bitmap.CompressFormat.JPEG, 80, it) }
                            if (th !== b) th.recycle()
                        }
                        b.recycle()
                    } finally {
                        p.close()
                    }
                }
                // The meta file comes last: a folder without it is not shown in My scans.
                File(dir, "meta.txt").writeText(metaText(name, System.currentTimeMillis(), count))
                done = true
                return Result.Ok(id)
            } finally {
                r.close()
            }
        } catch (e: Throwable) { Diag.handle(e);
            return Result.Failed
        } finally {
            if (!done) dir.deleteRecursively()
        }
    }
}
