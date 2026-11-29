package com.inkwave.app

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * One place that prepares the offline OCR language files and makes sure only one OCR job runs at a time
 * (several Tesseract engines at once can run a 4 GB phone out of memory).
 */
object OcrData {
    private val dataLock = Any()
    private val ocrLock = Any()

    /** Returns the folder to give Tesseract. Copies the bundled language file once, safely. */
    fun base(c: Context, lang: String): File = synchronized(dataLock) {
        val base = File(c.filesDir, "ocr")
        val td = File(base, "tessdata")
        val data = File(td, "$lang.traineddata")
        if (data.length() == 0L) {
            data.delete()
            td.mkdirs()
            // Unique temp name: two jobs can never write into the same half finished file.
            val tmp = File.createTempFile(lang, ".tmp", td)
            try {
                var copied = 0L
                c.assets.open("tessdata/$lang.traineddata").use { input ->
                    FileOutputStream(tmp).use { out -> copied = input.copyTo(out) }
                }
                if (copied <= 0L) throw IOException("OCR language file is empty: $lang")
                if (!tmp.renameTo(data)) throw IOException("Cannot prepare OCR language file: $lang")
            } finally {
                tmp.delete()
            }
        }
        base
    }

    fun <T> serial(block: () -> T): T = synchronized(ocrLock) { block() }
}
