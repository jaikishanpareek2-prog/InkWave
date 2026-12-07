package com.inkwave.app

import android.content.Context
import android.graphics.Bitmap
import java.io.File

// Text of each scan, saved as ocr.txt inside the scan folder so search can find words inside documents.
// Format: first line "INKWAVE_TEXT 1", then the text of every page separated by a form feed.
object IndexPrefs {
    private fun p(c: Context) = c.getSharedPreferences("inkwave_index", Context.MODE_PRIVATE)
    fun enabled(c: Context): Boolean = p(c).getBoolean("on", true)
    fun set(c: Context, v: Boolean) { p(c).edit().putBoolean("on", v).apply() }

    /** Deletes the saved text of every scan. Search finds nothing in old scans until they are read again. */
    fun clear(scansDir: File): Int {
        var n = 0
        scansDir.listFiles()?.forEach { d ->
            val f = File(d, ScanText.FILE)
            if (f.isFile && f.delete()) n++
        }
        return n
    }
}

object ScanText {
    const val FILE = "ocr.txt"
    private const val HEAD = "INKWAVE_TEXT 1"
    private const val SEP = '\u000C'

    fun serialize(pages: List<String>): String = HEAD + "\n" + pages.joinToString(SEP.toString()) { it.replace(SEP, ' ') }

    fun parse(raw: String): List<String>? {
        if (!raw.startsWith(HEAD + "\n") && raw != HEAD) return null
        val body = raw.removePrefix(HEAD).removePrefix("\n")
        return body.split(SEP)
    }

    private fun norm(s: String): String = s.lowercase().replace(Regex("\\s+"), " ").trim()

    // Every word typed must start a word in the text (order does not matter). No matches inside the middle of a word.
    fun matches(text: String, query: String): Boolean = TextMatch.matches(text, query)

    // A short piece of text around the first typed word, for the result row.
    fun snippet(text: String, query: String, radius: Int = 36): String {
        val t = text.replace(Regex("\\s+"), " ").trim()
        val first = norm(query).split(' ').firstOrNull { it.isNotEmpty() } ?: return t.take(radius * 2)
        val at = TextMatch.indexOfWord(t, first)
        if (at < 0) return t.take(radius * 2)
        val from = (at - radius).coerceAtLeast(0)
        val to = (at + first.length + radius).coerceAtMost(t.length)
        return (if (from > 0) "…" else "") + t.substring(from, to) + (if (to < t.length) "…" else "")
    }

    fun write(dir: File, pages: List<String>) {
        val tmp = File(dir, FILE + ".tmp")
        tmp.writeText(serialize(pages))
        if (!tmp.renameTo(File(dir, FILE))) tmp.delete()
    }

    fun read(dir: File): List<String>? = try {
        val f = File(dir, FILE)
        if (f.exists()) parse(f.readText()) else null
    } catch (e: Exception) {
        null
    }
}

class ScanHit(val id: String, val name: String, val created: Long, val pages: Int, val snippet: String)

object ScanSearch {
    private fun meta(dd: File): Triple<String, Long, Int>? {
        return try {
            val m = File(dd, "meta.txt")
            if (!dd.isDirectory || !m.exists()) return null
            val ls = m.readLines()
            Triple(
                if (ls.isNotEmpty() && ls[0].isNotBlank()) ls[0] else dd.name,
                if (ls.size > 1) (ls[1].trim().toLongOrNull() ?: 0L) else 0L,
                if (ls.size > 2) (ls[2].trim().toIntOrNull() ?: 1) else 1
            )
        } catch (e: Exception) {
            null
        }
    }

    // Scans whose name or saved text contain every typed word. Newest first.
    fun search(root: File, query: String): List<ScanHit> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val out = ArrayList<ScanHit>()
        val dirs = root.listFiles() ?: return out
        for (dd in dirs) {
            val m = meta(dd) ?: continue
            if (ScanText.matches(m.first, q)) {
                out.add(ScanHit(dd.name, m.first, m.second, m.third, ""))
                continue
            }
            val pages = ScanText.read(dd) ?: continue
            for ((i, p) in pages.withIndex()) {
                if (ScanText.matches(p, q)) {
                    out.add(ScanHit(dd.name, m.first, m.second, m.third, (if (pages.size > 1) "p." + (i + 1) + "  " else "") + ScanText.snippet(p, q)))
                    break
                }
            }
        }
        out.sortByDescending { it.created }
        return out
    }
}

// Reads the pages of scans that have no saved text yet, one scan at a time, in the background.
object ScanIndexer {
    fun lang(): String = if (java.util.Locale.getDefault().language == "ru") "rus" else "eng"

    fun pending(root: File): List<File> {
        val dirs = root.listFiles() ?: return emptyList()
        return dirs.filter { it.isDirectory && File(it, "meta.txt").exists() && File(it, "p0.jpg").exists() && !File(it, ScanText.FILE).exists() }
    }

    // Returns false when stopped early or when a page could not be read (the scan is tried again next time).
    fun index(c: Context, dir: File, stop: () -> Boolean): Boolean {
        val pages = ArrayList<String>()
        var n = 0
        while (File(dir, "p$n.jpg").exists()) {
            if (stop()) return false
            val bmp: Bitmap = SafeBitmap.decode(File(dir, "p$n.jpg").absolutePath, 2200) ?: return false
            try {
                pages.add(OcrKit.readText(c, bmp, lang()))
            } catch (e: Throwable) { Diag.handle(e);
                return false
            } finally {
                bmp.recycle()
            }
            n++
        }
        if (n == 0 || stop()) return false
        ScanText.write(dir, pages)
        return true
    }
}
