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

    fun tagEnabled(c: Context): Boolean = c.getSharedPreferences(F, Context.MODE_PRIVATE).getBoolean("tag", true)

    fun setTagEnabled(c: Context, v: Boolean) {
        c.getSharedPreferences(F, Context.MODE_PRIVATE).edit().putBoolean("tag", v).apply()
    }

    fun onlineEnabled(c: Context): Boolean = NameOnline.available && c.getSharedPreferences(F, Context.MODE_PRIVATE).getBoolean("online", false)

    fun setOnlineEnabled(c: Context, v: Boolean) {
        c.getSharedPreferences(F, Context.MODE_PRIVATE).edit().putBoolean("online", v).apply()
    }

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
    fun renameLater(dir: File, defaultName: String, onTag: ((String) -> Unit)? = null, online: Boolean = false, readText: () -> String) {
        val t = Thread {
            try {
                val text = readText()
                val ru = Locale.getDefault().language == "ru"
                val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                val sug = NameSuggest.suggest(text, ru, today) ?: return@Thread
                val meta = File(dir, "meta.txt")
                var lines = meta.readText().split("\n").toMutableList()
                if (lines.isEmpty() || lines[0] != defaultName) return@Thread
                var finalName = sug.name
                if (online) {
                    val (words, tail) = NamePolish.wordsPart(finalName)
                    val edits = NameOnline.check(words, ru)
                    if (edits != null) finalName = NamePolish.apply(words, edits) + tail
                }
                lines = meta.readText().split("\n").toMutableList()
                if (lines.isEmpty() || lines[0] != defaultName) return@Thread
                lines[0] = finalName
                meta.writeText(lines.joinToString("\n"))
                val tg = sug.tag
                if (tg != null && onTag != null) onTag(tg)
            } catch (e: Throwable) {
            }
        }
        t.priority = Thread.MIN_PRIORITY
        t.start()
    }

    // Looks at a small copy of the page and chooses a filter:
    // 0 Original (colorful photo), 3 Text boost (every normal document).
    fun pickFilter(bmp: android.graphics.Bitmap, margin: Float): Int {
        val w0 = bmp.width
        val h0 = bmp.height
        if (w0 < 16 || h0 < 16) return 3
        val x0 = (w0 * margin).toInt()
        val y0 = (h0 * margin).toInt()
        val w = w0 - 2 * x0
        val h = h0 - 2 * y0
        if (w < 8 || h < 8) return 3
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, x0, y0, w, h)
        val gx = 6
        val gy = 6
        val bs = DoubleArray(gx * gy)
        val bc = IntArray(gx * gy)
        var colorful = 0
        var sum = 0.0
        for (y in 0 until h) {
            for (x in 0 until w) {
                val c = px[y * w + x]
                val r = (c shr 16) and 255
                val g = (c shr 8) and 255
                val b = c and 255
                val mx = maxOf(r, maxOf(g, b))
                val mn = minOf(r, minOf(g, b))
                val lum = 0.299 * r + 0.587 * g + 0.114 * b
                sum += lum
                if (mx > 64 && (mx - mn) * 100 > 40 * mx) colorful++
                val bi = (y * gy / h) * gx + (x * gx / w)
                bs[bi] += lum
                bc[bi]++
            }
        }
        val n = w * h
        val mean = sum / n
        if (colorful.toDouble() / n > 0.30) return 0
        var lo = 255.0
        var hi = 0.0
        for (i in bs.indices) {
            if (bc[i] > 0) {
                val m = bs[i] / bc[i]
                if (m < lo) lo = m
                if (m > hi) hi = m
            }
        }
        return 3
    }
}
