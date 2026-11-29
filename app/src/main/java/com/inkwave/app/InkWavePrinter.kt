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

            private fun countPages(): Int {
                try {
                    context.contentResolver.openFileDescriptor(uri, "r")?.use { fd ->
                        val n = PdfRenderer(fd).use { it.pageCount }
                        if (n > 0) return n
                    }
                } catch (e: Exception) {
                }
                // Second parser (PdfBox) for files the system renderer cannot open.
                return try {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    context.contentResolver.openInputStream(uri)?.use { PdfPageSubset.pageCount(it) }
                        ?.takeIf { it > 0 } ?: PrintDocumentInfo.PAGE_COUNT_UNKNOWN
                } catch (e: Exception) {
                    PrintDocumentInfo.PAGE_COUNT_UNKNOWN
                }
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
                    val plan = planFor(pages)
                    when (plan) {
                        is PrintPageSelection.Plan.Fail -> {
                            callback.onWriteFailed(plan.reason)
                            return
                        }
                        is PrintPageSelection.Plan.WholeDocument -> {
                            if (!copyWhole(destination, cancellationSignal)) {
                                callback.onWriteCancelled()
                                return
                            }
                            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                        }
                        is PrintPageSelection.Plan.Subset -> {
                            if (!writeSelected(plan.pages, destination, cancellationSignal)) {
                                callback.onWriteCancelled()
                                return
                            }
                            callback.onWriteFinished(pages)
                        }
                    }
                } catch (e: Exception) {
                    if (cancellationSignal.isCanceled) callback.onWriteCancelled()
                    else callback.onWriteFailed(e.message ?: "Unable to prepare PDF for printing")
                }
            }

            private fun planFor(pages: Array<out PageRange>): PrintPageSelection.Plan {
                val allRequested = pages.any { it.start == 0 && it.end == Int.MAX_VALUE }
                // The page count can be unknown if layout did not run or the first count failed: try once more.
                if (pageCount <= 0 && !allRequested) pageCount = countPages()
                val starts = IntArray(pages.size) { pages[it].start }
                val ends = IntArray(pages.size) { pages[it].end }
                return PrintPageSelection.plan(starts, ends, allRequested, pageCount)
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
                if (signal.isCanceled) return false
                input.use { src ->
                    FileOutputStream(destination.fileDescriptor).use { out ->
                        PdfPageSubset.extract(src, wanted, out)
                        out.flush()
                    }
                }
                return !signal.isCanceled
            }
        }

        manager.print(jobName, adapter, null)
    }
}
