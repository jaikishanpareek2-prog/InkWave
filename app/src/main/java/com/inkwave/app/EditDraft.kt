package com.inkwave.app

import java.io.File

// Keeps an unfinished Edit PDF session so it comes back if Android closes the app in the background.
// Folder edit_draft in the cache: src.pdf (the PDF being edited), d.txt (the changes), img_N.png (added pictures).
object EditDraft {
    const val DIR = "edit_draft"
    const val STATE = "d.txt"
    const val SRC = "src.pdf"
    const val MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
    private const val HEAD = "INKWAVE_EDIT\t1"

    fun dir(cache: File) = File(cache, DIR)

    class Parsed(val pages: List<EPage>, val imgSeq: Int, val imgIds: List<Int>)

    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r")

    private fun unesc(s: String): String {
        val b = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                i++
                when (s[i]) {
                    't' -> b.append('\t')
                    'n' -> b.append('\n')
                    'r' -> b.append('\r')
                    else -> b.append(s[i])
                }
            } else b.append(c)
            i++
        }
        return b.toString()
    }

    fun serialize(pages: List<EPage>, imgSeq: Int): String {
        val b = StringBuilder()
        b.append(HEAD).append('\n')
        b.append("Q\t").append(imgSeq).append('\n')
        for (p in pages) {
            b.append("G\t").append(p.src).append('\n')
            for (e in p.items) {
                b.append("T\t").append(e.kind).append('\t').append(e.block).append('\t')
                    .append(e.x).append('\t').append(e.y).append('\t').append(e.w).append('\t').append(e.h).append('\t')
                    .append(e.size).append('\t').append(if (e.bold) 1 else 0).append('\t').append(if (e.italic) 1 else 0).append('\t')
                    .append(e.color).append('\t').append(e.align).append('\t').append(e.font).append('\t')
                    .append(e.imgId).append('\t').append(if (e.deleted) 1 else 0).append('\t').append(e.bg).append('\t')
                    .append(e.base).append('\t').append(esc(e.text)).append('\n')
            }
        }
        return b.toString()
    }

    // Returns null when the text is damaged, so a bad draft is never half used.
    fun parse(raw: String): Parsed? {
        try {
            val lines = raw.split("\n")
            if (lines.isEmpty() || lines[0] != HEAD) return null
            var seq = 1
            val pages = ArrayList<EPage>()
            val ids = LinkedHashSet<Int>()
            for (ln in lines.drop(1)) {
                if (ln.isEmpty()) continue
                val f = ln.split("\t")
                when (f[0]) {
                    "Q" -> seq = f[1].toInt()
                    "G" -> pages.add(EPage(f[1].toInt()))
                    "T" -> {
                        if (f.size < 18 || pages.isEmpty()) return null
                        val e = EItem(
                            f[1].toInt(), f[2].toInt(), f[3].toFloat(), f[4].toFloat(), f[5].toFloat(), f[6].toFloat(),
                            unesc(f[17]), f[7].toFloat(), f[8] == "1", f[9] == "1", f[10].toInt(), f[11].toInt(), f[12].toInt(),
                            f[13].toInt(), f[14] == "1", f[15].toInt(), f[16].toFloat()
                        )
                        if (e.kind == 2) ids.add(e.imgId)
                        pages.last().items.add(e)
                    }
                    else -> return null
                }
            }
            if (pages.isEmpty()) return null
            return Parsed(pages, seq, ids.toList())
        } catch (e: Exception) {
            return null
        }
    }

    // A draft is usable when its PDF and its changes are there and it is not older than a week.
    fun keep(cache: File, now: Long = System.currentTimeMillis()): Boolean {
        val d = dir(cache)
        val st = File(d, STATE)
        if (!st.exists() || !File(d, SRC).exists()) return false
        if (now - st.lastModified() > MAX_AGE_MS) {
            clear(cache)
            return false
        }
        return true
    }

    fun clear(cache: File) {
        try {
            dir(cache).deleteRecursively()
        } catch (e: Exception) {
        }
    }
}

// Which annotations of a page that was not edited are kept in the saved PDF.
object PdfKeep {
    private val keepTypes = setOf(
        "Highlight", "Underline", "StrikeOut", "Squiggly", "FreeText", "Square", "Circle", "Line",
        "Ink", "Stamp", "Text", "Caret", "Polygon", "PolyLine"
    )

    // Web links and markings stay. Links to other pages, form fields and popups are dropped, because they point into the old file.
    fun keepSubtype(subtype: String?, linkIsWebAddress: Boolean): Boolean {
        if (subtype == null) return false
        if (subtype == "Link") return linkIsWebAddress
        return subtype in keepTypes
    }
}
