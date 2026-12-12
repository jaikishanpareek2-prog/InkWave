package com.inkwave.app

/** Pure rule that stops a heavy PDF job before the phone runs out of memory. */
object MemGuard {
    /** Loading a PDF with the PDF library needs roughly this many times the file size in memory. */
    const val FACTOR = 8L

    /** True when a PDF of [fileBytes] can be opened with [maxHeapBytes] of memory. */
    fun pdfFits(fileBytes: Long, maxHeapBytes: Long): Boolean =
        fileBytes <= 0L || fileBytes * FACTOR <= maxHeapBytes

    /** Bytes of one page picture of [w] by [h] pixels (4 bytes a pixel). */
    fun pictureBytes(w: Int, h: Int): Long = w.toLong() * h.toLong() * 4L
}
