package com.inkwave.app

import android.app.Activity
import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Quiet on-device helpers for scanning. Nothing leaves the phone.
object SmartScan {
    private const val F = "inkwave_smart"

    fun enabled(c: Context): Boolean = c.getSharedPreferences(F, Context.MODE_PRIVATE).getBoolean("on", true)

    fun setEnabled(c: Context, v: Boolean) {
        c.getSharedPreferences(F, Context.MODE_PRIVATE).edit().putBoolean("on", v).apply()
    }

    // Picks a short, readable title from the first lines of the recognized text. Returns null when nothing looks like a title.
    fun titleFrom(text: String): String? {
        val lines = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.take(12)
        for (raw in lines) {
            val s = raw.replace(Regex("\\s+"), " ").trim(' ', '.', ',', ':', ';', '-', '_', '|', '*', '#')
            if (s.length < 4) continue
            val letters = s.count { it.isLetter() }
            if (letters < 3) continue
            if (letters * 100 / s.length < 60) continue
            val words = s.split(' ').filter { it.isNotEmpty() }
            if (words.size > 12) continue
            val short = words.take(5).joinToString(" ")
            val cut = if (short.length > 36) short.substring(0, 36).trimEnd() else short
            return cut.replaceFirstChar { it.uppercase() }
        }
        return null
    }

    // Reads the first page quietly (English first, then Russian).
    fun readTitleText(act: Activity, p: ScanPage): String {
        val bmp = ScanImg.ocrBitmap(p) ?: return ""
        return try {
            var t = OcrKit.readText(act, bmp, "eng", false)
            if (titleFrom(t) == null) t = OcrKit.readText(act, bmp, "rus", false)
            t
        } catch (e: Throwable) {
            ""
        } finally {
            try { bmp.recycle() } catch (e: Throwable) { }
        }
    }

    // Runs in the background after the scan is saved. Renames only if the person did not rename it meanwhile.
    fun renameLater(dir: File, defaultName: String, readText: () -> String) {
        val t = Thread {
            try {
                val title = titleFrom(readText()) ?: return@Thread
                val meta = File(dir, "meta.txt")
                val lines = meta.readText().split("\n").toMutableList()
                if (lines.isEmpty() || lines[0] != defaultName) return@Thread
                val date = SimpleDateFormat("d MMM", Locale.getDefault()).format(Date())
                lines[0] = title + " \u00b7 " + date
                meta.writeText(lines.joinToString("\n"))
            } catch (e: Throwable) {
            }
        }
        t.priority = Thread.MIN_PRIORITY
        t.start()
    }
}
