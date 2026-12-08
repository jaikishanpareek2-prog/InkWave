package com.inkwave.app

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.io.FileOutputStream

// Reads text with Tesseract (Apache 2.0, Tesseract4Android). lang is "eng" or "rus", or both joined with a plus ("eng+rus").
// block = true reads the page as one block of rows (better for tables).
object OcrKit {
    fun readText(c: Context, page: Bitmap, lang: String, block: Boolean = false): String =
        OcrData.serial { readTextLocked(c, page, lang, block) }

    private fun readTextLocked(c: Context, page: Bitmap, lang: String, block: Boolean): String {
        val parts = lang.split("+")
        val base = OcrData.base(c, parts[0])
        for (extra in parts.drop(1)) OcrData.base(c, extra)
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
