package com.inkwave.app

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.io.FileOutputStream

// Reads text with Tesseract (Apache 2.0, Tesseract4Android). lang is "eng" or "rus".
// block = true reads the page as one block of rows (better for tables).
object OcrKit {
    fun readText(c: Context, page: Bitmap, lang: String, block: Boolean = false): String {
        val base = File(c.filesDir, "ocr")
        val td = File(base, "tessdata")
        val data = File(td, lang + ".traineddata")
        if (!data.exists()) {
            td.mkdirs()
            val tmp = File(td, lang + ".tmp")
            c.assets.open("tessdata/" + lang + ".traineddata").use { input ->
                FileOutputStream(tmp).use { out -> input.copyTo(out) }
            }
            tmp.renameTo(data)
        }
        val api = TessBaseAPI()
        try {
            if (!api.init(base.absolutePath, lang)) return ""
            api.setVariable("user_defined_dpi", "300")
            api.setVariable("preserve_interword_spaces", "1")
            api.setVariable("tessedit_char_blacklist", "|~`")
            api.setPageSegMode(if (block) TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK else TessBaseAPI.PageSegMode.PSM_AUTO)
            api.setImage(page)
            val raw = api.getUTF8Text() ?: ""
            return tidy(raw)
        } finally {
            api.recycle()
        }
    }

    private fun tidy(s: String): String {
        val lines = s.lines().map { it.trimEnd() }
        return lines.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()
    }
}
