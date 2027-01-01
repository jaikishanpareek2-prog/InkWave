package com.inkwave.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.contentstream.PDFStreamEngine
import com.tom_roush.pdfbox.contentstream.operator.DrawObject
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.contentstream.operator.state.Concatenate
import com.tom_roush.pdfbox.contentstream.operator.state.Restore
import com.tom_roush.pdfbox.contentstream.operator.state.Save
import com.tom_roush.pdfbox.contentstream.operator.state.SetGraphicsStateParameters
import com.tom_roush.pdfbox.contentstream.operator.state.SetMatrix
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/** Makes a PowerPoint (.pptx) from a PDF on the phone: one slide per page, real text boxes, pictures where they were, OCR for scans. */
object PdfToPptx {
    const val MAX_PAGES = 300

    class Result(val pages: Int, val scanned: Int, val pictures: Int, val skippedPictures: Int, val asPicture: Int, val docPages: Int = 0)

    private class Found(val img: PDImageXObject, val x: Float, val y: Float, val w: Float, val h: Float)

    /** Walks the page and notes where every picture is drawn. */
    private class Locator(page: PDPage) : PDFStreamEngine() {
        val found = ArrayList<Found>()
        init {
            addOperator(Concatenate())
            addOperator(DrawObject())
            addOperator(SetGraphicsStateParameters())
            addOperator(Save())
            addOperator(Restore())
            addOperator(SetMatrix())
        }
        override fun processOperator(operator: Operator, operands: List<COSBase>) {
            if (operator.name == "Do" && operands.isNotEmpty()) {
                val name = operands[0] as? COSName
                val xo = if (name != null) resources.getXObject(name) else null
                if (xo is PDImageXObject) {
                    val m = graphicsState.currentTransformationMatrix
                    found.add(Found(xo, m.translateX, m.translateY, Math.abs(m.scalingFactorX), Math.abs(m.scalingFactorY)))
                } else if (xo is PDFormXObject) {
                    showForm(xo)
                }
            } else {
                super.processOperator(operator, operands)
            }
        }
        fun run(page: PDPage) { processPage(page) }
    }

    private fun jpeg(bm: Bitmap, q: Int = 88): ByteArray {
        val bo = ByteArrayOutputStream()
        if (!bm.compress(Bitmap.CompressFormat.JPEG, q, bo)) throw java.io.IOException("compress")
        return bo.toByteArray()
    }

    private fun renderPicture(r: PdfRenderer, i: Int, longSide: Int, wPt: Float, hPt: Float): PptxWriter.Pic {
        val pg = r.openPage(i)
        try {
            val sz = PdfImport.pixelSize(pg.width, pg.height, longSide)
            val bm = Bitmap.createBitmap(sz[0], sz[1], Bitmap.Config.ARGB_8888)
            bm.eraseColor(android.graphics.Color.WHITE)
            pg.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            val bytes = jpeg(bm)
            bm.recycle()
            return PptxWriter.Pic(bytes, "jpg", 0f, 0f, wPt, hPt)
        } finally {
            pg.close()
        }
    }

    fun convert(c: Context, src: File, out: File, keepScanPictures: Boolean, cancel: JobCancel, progress: (Int, Int, Boolean) -> Unit): Result {
        PDFBoxResourceLoader.init(c.applicationContext)
        var pfd: ParcelFileDescriptor? = null
        var rend: PdfRenderer? = null
        val slides = ArrayList<PptxWriter.Slide>()
        var scanned = 0
        var allPages = 0
        var pictures = 0
        var skipped = 0
        var asPicture = 0
        try {
            pfd = ParcelFileDescriptor.open(src, ParcelFileDescriptor.MODE_READ_ONLY)
            rend = PdfRenderer(pfd)
            PDDocument.load(src).use { doc ->
                allPages = doc.numberOfPages
                val total = minOf(doc.numberOfPages, MAX_PAGES)
                for (p in 0 until total) {
                    cancel.check()
                    progress(p + 1, total, false)
                    val page = doc.getPage(p)
                    val box = page.cropBox
                    val wPt = box.width
                    val hPt = box.height
                    val col = PdfToExcel.Collector()
                    col.startPage = p + 1
                    col.endPage = p + 1
                    col.getText(doc)
                    val chars = col.words.sumOf { it.text.length }
                    if (page.rotation % 360 != 0) {
                        slides.add(PptxWriter.Slide(wPt, hPt, listOf(renderPicture(rend, p, 2000, wPt, hPt)), emptyList()))
                        asPicture++
                        continue
                    }
                    if (chars < 20) {
                        // a scan (or a page of drawings): read it, or keep it as a picture
                        scanned++
                        if (keepScanPictures) {
                            slides.add(PptxWriter.Slide(wPt, hPt, listOf(renderPicture(rend, p, 2000, wPt, hPt)), emptyList()))
                            asPicture++
                            continue
                        }
                        progress(p + 1, total, true)
                        val pg = rend.openPage(p)
                        val sz = PdfImport.pixelSize(pg.width, pg.height, 2400)
                        val bm = Bitmap.createBitmap(sz[0], sz[1], Bitmap.Config.ARGB_8888)
                        bm.eraseColor(android.graphics.Color.WHITE)
                        pg.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        pg.close()
                        val html = OcrLayout.hocr(c, bm)
                        val sc = bm.width / wPt
                        bm.recycle()
                        val boxes = OcrLayout.parse(html, sc).map { b ->
                            PptxLayout.Box(b.x, b.top(), maxOf(10f, b.x2 - b.x), maxOf(b.fs, b.bottom() - b.top()), listOf(PptxLayout.Line(b.text, b.fs, false, b.fs * 1.2f)))
                        }
                        if (boxes.isEmpty()) {
                            slides.add(PptxWriter.Slide(wPt, hPt, listOf(renderPicture(rend, p, 2000, wPt, hPt)), emptyList()))
                            asPicture++
                        } else slides.add(PptxWriter.Slide(wPt, hPt, emptyList(), boxes))
                        continue
                    }
                    val pics = ArrayList<PptxWriter.Pic>()
                    try {
                        val loc = Locator(page)
                        loc.run(page)
                        for (f in loc.found) {
                            cancel.check()
                            if (pics.size >= 30) break
                            if (!ExtractLogic.worthSaving(f.img.width, f.img.height)) continue
                            var bm: Bitmap? = null
                            try {
                                bm = f.img.image
                                val png = bm.hasAlpha()
                                val long = maxOf(bm.width, bm.height)
                                val use = if (long > 1600) Bitmap.createScaledBitmap(bm, maxOf(1, bm.width * 1600 / long), maxOf(1, bm.height * 1600 / long), true) else bm
                                val bo = ByteArrayOutputStream()
                                if (!(if (png) use.compress(Bitmap.CompressFormat.PNG, 100, bo) else use.compress(Bitmap.CompressFormat.JPEG, 90, bo))) throw java.io.IOException("compress")
                                if (use !== bm) use.recycle()
                                val x = f.x - box.lowerLeftX
                                val y = hPt - (f.y - box.lowerLeftY) - f.h
                                pics.add(PptxWriter.Pic(bo.toByteArray(), if (png) "png" else "jpg", x, y, f.w, f.h))
                                pictures++
                            } catch (e: OutOfMemoryError) {
                                skipped++
                            } catch (e: JobCancelled) {
                                throw e
                            } catch (e: Throwable) {
                                Diag.handle(e)
                                skipped++
                            } finally {
                                bm?.recycle()
                            }
                        }
                    } catch (e: JobCancelled) {
                        throw e
                    } catch (e: Throwable) {
                        Diag.handle(e)
                    }
                    slides.add(PptxWriter.Slide(wPt, hPt, pics, PptxLayout.boxes(col.words)))
                }
            }
        } finally {
            try { rend?.close() } catch (e: Throwable) { Diag.handle(e) }
            try { pfd?.close() } catch (e: Throwable) { Diag.handle(e) }
        }
        if (slides.isEmpty()) throw java.io.IOException("no pages")
        FileOutputStream(out).use { PptxWriter.write(slides, it) }
        return Result(slides.size, scanned, pictures, skipped, asPicture, allPages)
    }
}
