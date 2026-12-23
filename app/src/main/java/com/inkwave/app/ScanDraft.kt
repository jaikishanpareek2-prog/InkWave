package com.inkwave.app

import android.content.Context
import java.io.File

/**
 * Keeps an unfinished scan so it comes back if Android closes the app in the background.
 * It lives in the cache folder next to the raw photos, so both go together. Nothing here
 * touches saved scans or the library.
 */
object ScanDraft {
    const val FILE = "scan_draft.txt"
    const val MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
    private const val HEAD = "INKWAVE_DRAFT\t1"

    fun file(cacheDir: File) = File(cacheDir, FILE)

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

    private fun floats(a: FloatArray?) = if (a == null) "-" else a.joinToString(",")

    private fun parseFloats(s: String): FloatArray? {
        if (s == "-") return null
        if (s.isEmpty()) return FloatArray(0)
        return s.split(",").map { it.toFloat() }.toFloatArray()
    }

    fun serialize(pages: List<ScanPage>, idMode: Boolean, idx: Int = 0, name: String = ""): String {
        val b = StringBuilder()
        b.append(HEAD).append('\n')
        b.append("S\t").append(if (idMode) 1 else 0).append('\t').append(idx.coerceAtLeast(0)).append('\t').append(esc(name)).append('\n')
        for (p in pages) {
            b.append("P\t").append(esc(p.raw.name)).append('\t').append(floats(p.corners)).append('\t')
                .append(p.filter).append('\t').append(p.rot).append('\t')
                .append(if (p.auto) 1 else 0).append('\t').append(if (p.smart) 1 else 0).append('\t')
                .append(p.blur).append('\t').append(if (p.blurOff) 1 else 0).append('\t')
                .append(p.adj.joinToString(",")).append('\n')
            for (s in p.sigs) {
                b.append("G\t").append(esc(s.file.name)).append('\t').append(s.cx).append('\t').append(s.cy)
                    .append('\t').append(s.w).append('\t').append(s.rot).append('\n')
            }
            for (m in p.marks) {
                b.append("K\t").append(m.kind).append('\t').append(m.color).append('\t').append(m.width).append('\t')
                    .append(floats(m.pts)).append('\t').append(m.size).append('\t').append(esc(m.text)).append('\n')
            }
        }
        return b.toString()
    }

    class Parsed(val pages: List<ScanPage>, val idMode: Boolean, val idx: Int = 0, val name: String = "")

    /** Pages whose picture is gone are dropped. Returns null when the text is not a draft or is damaged. */
    fun parse(text: String, rawDir: File, sigDir: File): Parsed? {
        return try {
            val lines = text.split("\n")
            if (lines.isEmpty() || lines[0] != HEAD) return null
            var idMode = false
            var dIdx = 0
            var dName = ""
            val out = ArrayList<ScanPage>()
            var cur: ScanPage? = null
            for (ln in lines.drop(1)) {
                if (ln.isEmpty()) continue
                val f = ln.split("\t")
                when (f[0]) {
                    "S" -> { idMode = f[1] == "1"; dIdx = f.getOrNull(2)?.toIntOrNull() ?: 0; dName = f.getOrNull(3)?.let { unesc(it) } ?: "" }
                    "P" -> {
                        val raw = File(rawDir, unesc(f[1]))
                        val corners = parseFloats(f[2])
                        val filter = f[3].toInt().let { if (it in 0 until CvFilters.COUNT) it else 0 }
                        val rot = f[4].toInt()
                        val blur = f[7].toInt()
                        if (unesc(f[1]).contains("/") || !raw.isFile) {
                            cur = null
                        } else {
                            val pg = ScanPage(raw, corners, filter, rot)
                            pg.auto = f[5] == "1"
                            pg.smart = f[6] == "1"
                            pg.blur = blur
                            pg.blurOff = f[8] == "1"
                            val av = f.getOrNull(9)?.split(",")?.mapNotNull { it.toIntOrNull() }
                            if (av != null && av.size == 4) pg.adj = av.map { it.coerceIn(-100, 100) }.toIntArray()
                            out.add(pg)
                            cur = pg
                        }
                    }
                    "G" -> {
                        val pg = cur
                        val sf = File(sigDir, unesc(f[1]))
                        if (pg != null && !unesc(f[1]).contains("/") && sf.isFile) {
                            pg.sigs.add(SigPlace(sf, f[2].toFloat(), f[3].toFloat(), f[4].toFloat(), f[5].toFloat()))
                        }
                    }
                    "K" -> {
                        val pg = cur
                        if (pg != null) {
                            pg.marks.add(MarkItem(f[1].toInt(), f[2].toInt(), f[3].toFloat(), parseFloats(f[4]) ?: FloatArray(0), unesc(f.getOrElse(6) { "" }), f[5].toFloat()))
                        }
                    }
                }
            }
            Parsed(out, idMode, dIdx, dName)
        } catch (e: Exception) {
            null
        }
    }

    fun save(c: Context) {
        try {
            if (ScanSession.pages.isEmpty()) return
            val f = file(c.cacheDir)
            val tmp = File(c.cacheDir, FILE + ".part")
            tmp.writeText(serialize(ScanSession.pages, ScanSession.idMode, ScanSession.draftIdx, ScanSession.draftName))
            if (!tmp.renameTo(f)) {
                f.delete()
                tmp.renameTo(f)
            }
        } catch (e: Exception) {
        }
    }

    fun clear(c: Context) {
        try {
            file(c.cacheDir).delete()
        } catch (e: Exception) {
        }
    }

    /** Fills the session from the draft when it is empty. Returns true when there is something to edit. */
    fun restore(c: Context): Boolean {
        if (ScanSession.pages.isNotEmpty()) return true
        try {
            val f = file(c.cacheDir)
            if (!f.isFile || System.currentTimeMillis() - f.lastModified() > MAX_AGE_MS) return false
            val p = parse(f.readText(), ScanImg.rawDir(c), SigKit.dir(c)) ?: return false
            if (p.pages.isEmpty()) return false
            ScanSession.pages.addAll(p.pages)
            ScanSession.idMode = p.idMode
            ScanSession.draftIdx = p.idx
            ScanSession.draftName = p.name
            return true
        } catch (e: Exception) {
            return false
        }
    }

    /** True when the start up sweep must keep the raw photos. */
    fun keep(cacheDir: File): Boolean {
        val f = file(cacheDir)
        return f.isFile && System.currentTimeMillis() - f.lastModified() <= MAX_AGE_MS
    }
}
