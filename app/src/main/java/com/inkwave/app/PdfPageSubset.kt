package com.inkwave.app

import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.InputStream
import java.io.OutputStream

/** Page counting and page extraction for printing. Works on a copy: the original PDF is never changed. */
object PdfPageSubset {
    /** Number of pages. Throws for a corrupted or password protected PDF. */
    fun pageCount(input: InputStream): Int = PDDocument.load(input).use { it.numberOfPages }

    /** Writes a PDF holding only the zero based [wanted] pages, in their original order. */
    fun extract(input: InputStream, wanted: List<Int>, out: OutputStream) {
        PDDocument.load(input).use { doc ->
            val count = doc.numberOfPages
            if (wanted.isEmpty() || wanted.any { it < 0 || it >= count }) {
                throw IllegalArgumentException("Selected pages do not exist in this PDF")
            }
            val keep = wanted.toHashSet()
            for (i in count - 1 downTo 0) if (i !in keep) doc.removePage(i)
            doc.save(out)
        }
    }
}
