package com.inkwave.app

import android.content.Context
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.graphics.pdf.PdfRenderer
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.FileOutputStream

/**
 * Sends an existing PDF to Android's system print UI without creating a second PDF copy.
 * Printer selection and supported options are provided by Android and the installed print service.
 */
object InkWavePrinter {
    fun printPdf(context: Context, uri: Uri, jobName: String) {
        val manager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            private var pageCount = PrintDocumentInfo.PAGE_COUNT_UNKNOWN

            private fun countPages(): Int = try {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { fd ->
                    PdfRenderer(fd).use { it.pageCount }
                } ?: PrintDocumentInfo.PAGE_COUNT_UNKNOWN
            } catch (e: Exception) {
                PrintDocumentInfo.PAGE_COUNT_UNKNOWN
            }

            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal,
                callback: LayoutResultCallback,
                extras: android.os.Bundle?
            ) {
                if (cancellationSignal.isCanceled) {
                    callback.onLayoutCancelled()
                    return
                }
                if (pageCount == PrintDocumentInfo.PAGE_COUNT_UNKNOWN) pageCount = countPages()
                val info = PrintDocumentInfo.Builder("$jobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(pageCount)
                    .build()
                callback.onLayoutFinished(info, oldAttributes != newAttributes)
            }

            override fun onWrite(
                pages: Array<out PageRange>,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal,
                callback: WriteResultCallback
            ) {
                if (cancellationSignal.isCanceled) {
                    callback.onWriteCancelled()
                    return
                }
                try {
                    val wanted = selectedPages(pages)
                    if (wanted != null && wanted.isEmpty()) {
                        callback.onWriteFailed("No valid pages were selected")
                        return
                    }
                    if (wanted == null || PrintPageSelection.isWholeDocument(wanted, pageCount)) {
                        if (!copyWhole(destination, cancellationSignal)) {
                            callback.onWriteCancelled()
                            return
                        }
                        callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } else {
                        if (!writeSelected(wanted, destination, cancellationSignal)) {
                            callback.onWriteCancelled()
                            return
                        }
                        callback.onWriteFinished(pages)
                    }
                } catch (e: Exception) {
                    if (cancellationSignal.isCanceled) callback.onWriteCancelled()
                    else callback.onWriteFailed(e.message ?: "Unable to prepare PDF for printing")
                }
            }

            /** null means "everything" (all pages requested, or the page count is unknown). */
            private fun selectedPages(pages: Array<out PageRange>): List<Int>? {
                if (pageCount <= 0) return null
                if (pages.any { it == PageRange.ALL_PAGES || (it.start == 0 && it.end >= pageCount - 1) }) return null
                val starts = IntArray(pages.size) { pages[it].start }
                val ends = IntArray(pages.size) { pages[it].end }
                return PrintPageSelection.resolve(starts, ends, pageCount)
            }

            private fun copyWhole(destination: ParcelFileDescriptor, signal: CancellationSignal): Boolean {
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw java.io.FileNotFoundException("PDF could not be opened")
                input.use { source ->
                    FileOutputStream(destination.fileDescriptor).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            if (signal.isCanceled) return false
                            val count = source.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                        }
                        output.flush()
                    }
                }
                return !signal.isCanceled
            }

            /** Builds a copy that holds only the chosen pages; the original file is never modified. */
            private fun writeSelected(wanted: List<Int>, destination: ParcelFileDescriptor, signal: CancellationSignal): Boolean {
                PDFBoxResourceLoader.init(context.applicationContext)
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw java.io.FileNotFoundException("PDF could not be opened")
                var doc: PDDocument? = null
                try {
                    doc = input.use { PDDocument.load(it) }
                    val keep = wanted.toHashSet()
                    for (i in doc.numberOfPages - 1 downTo 0) {
                        if (i !in keep) doc.removePage(i)
                    }
                    if (signal.isCanceled) return false
                    FileOutputStream(destination.fileDescriptor).use { out ->
                        doc.save(out)
                        out.flush()
                    }
                } finally {
                    try {
                        doc?.close()
                    } catch (e: Exception) {
                    }
                }
                return !signal.isCanceled
            }
        }
        manager.print(jobName, adapter, null)
    }
}
