package com.inkwave.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.util.Xml
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

// InkWave Office: our own small reader for Word (.docx, .doc) and Excel (.xlsx, .xls) and a page maker that turns them into a PDF.
// Plain Kotlin, no outside library. It handles everyday documents; very complex layouts will look simpler than in Word.

// ---------- model ----------

class OfRun(
    val text: String,
    val bold: Boolean,
    val italic: Boolean,
    val underline: Boolean,
    val strike: Boolean,
    val size: Float,
    val color: Int
)

sealed class OfBlock

class OfPara(
    val runs: List<OfRun>,
    val head: Int,
    val align: Int,
    val bullet: String?,
    val indent: Float,
    val pageBreak: Boolean
) : OfBlock()

class OfCell(val paras: List<OfPara>, val span: Int, val fill: Int = 0)

class OfTable(val rows: List<List<OfCell>>, val widths: List<Float>) : OfBlock()

class OfImage(val bytes: ByteArray, val w: Float, val h: Float) : OfBlock()

class OfDoc(val blocks: List<OfBlock>)

// A cell of an Excel sheet, with the look it has in Excel.
class OfXCell(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val color: Int = 0,
    val fill: Int = 0,
    val align: Int = 0,
    val size: Float = 0f,
    val num: Boolean = false
)

val OF_EMPTY_CELL = OfXCell("")

class OfSheet(val name: String, val rows: List<List<OfXCell>>, val colW: Map<Int, Float>, val merges: List<IntArray>)

class OfBook(val sheets: List<OfSheet>)

class OfResult(val ok: Boolean, val kind: Int, val error: String)

// ---------- zip and xml helpers ----------

object OfZip {
    /** Largest single Word or Excel part we keep (a very large sheet is a few MB; 40 MB is generous). */
    const val MAX_ENTRY = 40L * 1024L * 1024L
    /** Largest amount of Word or Excel parts we keep in memory at once. */
    const val MAX_TOTAL = 120L * 1024L * 1024L
    /** Every entry counts, including ignored ones. Real documents have well under a thousand. */
    const val MAX_ENTRIES = 10000
    /** Total uncompressed size of all entries, ignored ones included (limits time spent on a zip bomb). */
    const val MAX_ALL = 400L * 1024L * 1024L
    /** Compressed data of real documents is never smaller than 1/1000 of the unpacked size. */
    const val MAX_RATIO = 1000L
    private const val RATIO_AFTER = 50L * 1024L * 1024L

    class Limits(
        val maxEntry: Long = MAX_ENTRY,
        val maxTotal: Long = MAX_TOTAL,
        val maxEntries: Int = MAX_ENTRIES,
        val maxAll: Long = MAX_ALL,
        val maxRatio: Long = MAX_RATIO,
        val ratioAfter: Long = RATIO_AFTER
    )

    private class CountingStream(input: InputStream) : java.io.FilterInputStream(input) {
        var count = 0L
        override fun read(): Int { val b = super.read(); if (b >= 0) count++; return b }
        override fun read(b: ByteArray, off: Int, len: Int): Int { val n = super.read(b, off, len); if (n > 0) count += n; return n }
    }

    /** True when an entry name could point outside the archive or is ambiguous. */
    fun badName(name: String): Boolean {
        if (name.isEmpty() || name.startsWith("/") || name.startsWith("\\")) return true
        if (name.indexOf('\\') >= 0 || name.indexOf('\u0000') >= 0) return true
        if (name.length >= 2 && name[1] == ':') return true
        return name.split('/').any { it == ".." }
    }

    fun readAll(ins: InputStream, wanted: (String) -> Boolean): Map<String, ByteArray> = readAll(ins, Limits(), wanted)

    fun readAll(ins: InputStream, limits: Limits, wanted: (String) -> Boolean): Map<String, ByteArray> {
        val out = HashMap<String, ByteArray>()
        val seen = HashSet<String>()
        var total = 0L
        var all = 0L
        var entries = 0
        val counted = CountingStream(BufferedInputStream(ins))
        val zin = ZipInputStream(counted)
        try {
            val buf = ByteArray(16384)
            while (true) {
                val e = zin.nextEntry ?: break
                entries++
                if (entries > limits.maxEntries) throw IllegalStateException("toomany")
                val name = e.name
                if (badName(name)) throw IllegalStateException("badname")
                if (!seen.add(name)) throw IllegalStateException("duplicate")
                if (e.isDirectory) continue
                val keep = wanted(name)
                val bo = if (keep) ByteArrayOutputStream() else null
                var size = 0L
                while (true) {
                    val n = zin.read(buf)
                    if (n <= 0) break
                    size += n
                    all += n
                    if (all > limits.maxAll) throw IllegalStateException("toobig")
                    if (all > limits.ratioAfter && all / maxOf(1L, counted.count) > limits.maxRatio) throw IllegalStateException("bomb")
                    if (keep) {
                        total += n
                        if (size > limits.maxEntry || total > limits.maxTotal) throw IllegalStateException("toobig")
                        bo!!.write(buf, 0, n)
                    }
                }
                if (keep) out[name] = bo!!.toByteArray()
            }
        } finally {
            try {
                zin.close()
            } catch (e: Exception) {
            }
        }
        return out
    }
}

private fun Element.local(): String {
    val t = tagName
    val i = t.indexOf(':')
    return if (i >= 0) t.substring(i + 1) else t
}

private fun Element.kids(name: String): List<Element> {
    val out = ArrayList<Element>()
    var n: Node? = firstChild
    while (n != null) {
        if (n is Element && n.local() == name) out.add(n)
        n = n.nextSibling
    }
    return out
}

private fun Element.allKids(): List<Element> {
    val out = ArrayList<Element>()
    var n: Node? = firstChild
    while (n != null) {
        if (n is Element) out.add(n)
        n = n.nextSibling
    }
    return out
}

private fun Element.kid(name: String): Element? {
    var n: Node? = firstChild
    while (n != null) {
        if (n is Element && n.local() == name) return n
        n = n.nextSibling
    }
    return null
}

private fun Element.at(name: String): String? {
    val m = attributes
    for (i in 0 until m.length) {
        val a = m.item(i)
        val nm = a.nodeName
        val k = nm.indexOf(':')
        val l = if (k >= 0) nm.substring(k + 1) else nm
        if (l == name) return a.nodeValue
    }
    return null
}

private fun Element.deep(name: String): Element? {
    for (k in allKids()) {
        if (k.local() == name) return k
        val r = k.deep(name)
        if (r != null) return r
    }
    return null
}

private fun domOf(bytes: ByteArray): Element = SafeXml.dom(bytes)

private fun pullOf(bytes: ByteArray): XmlPullParser {
    SafeXml.validate(bytes)
    val p = Xml.newPullParser()
    p.setInput(ByteArrayInputStream(bytes), null)
    return p
}

private fun pullName(p: XmlPullParser): String {
    val t = p.name ?: return ""
    val i = t.indexOf(':')
    return if (i >= 0) t.substring(i + 1) else t
}

private fun pullAttr(p: XmlPullParser, name: String): String? {
    for (i in 0 until p.attributeCount) {
        val nm = p.getAttributeName(i)
        val k = nm.indexOf(':')
        val l = if (k >= 0) nm.substring(k + 1) else nm
        if (l == name) return p.getAttributeValue(i)
    }
    return null
}

// ---------- Word (.docx) ----------

internal fun ofLum(c: Int): Float = (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f

private class OfStyle(val name: String, val bold: Boolean, val italic: Boolean, val size: Float)

private class DocxCtx(
    val styles: Map<String, OfStyle>,
    val numFmt: Map<Int, String>,
    val rels: Map<String, String>,
    val files: Map<String, ByteArray>,
    val defSize: Float
) {
    val counters = HashMap<Int, Int>()

    fun flag(e: Element?, name: String): Boolean {
        if (e == null) return false
        val k = e.kid(name) ?: return false
        val v = k.at("val")
        return v == null || (v != "0" && v != "false" && v != "off")
    }

    fun para(p: Element, images: ArrayList<OfImage>): OfPara {
        val pPr = p.kid("pPr")
        val sid = pPr?.kid("pStyle")?.at("val")
        val sty = if (sid != null) styles[sid] else null
        val sn = sty?.name ?: ""
        var head = 0
        if (sn.startsWith("heading ")) {
            head = sn.substring(8).trim().toIntOrNull() ?: 0
        } else if (sn == "title") {
            head = 1
        }
        val jc = pPr?.kid("jc")?.at("val") ?: ""
        val align = if (jc == "center") 1 else if (jc == "right" || jc == "end") 2 else 0
        var bullet: String? = null
        var ind = (pPr?.kid("ind")?.at("left")?.toFloatOrNull() ?: 0f) / 20f
        val numPr = pPr?.kid("numPr")
        if (numPr != null) {
            val nid = numPr.kid("numId")?.at("val")?.toIntOrNull() ?: 0
            val lvl = numPr.kid("ilvl")?.at("val")?.toIntOrNull() ?: 0
            if (nid != 0) {
                val key = nid * 10 + lvl
                val fmt = numFmt[key] ?: "bullet"
                if (fmt == "bullet" || fmt == "none") {
                    bullet = "•"
                } else {
                    val n = (counters[key] ?: 0) + 1
                    counters[key] = n
                    bullet = n.toString() + "."
                }
                if (ind <= 0f) ind = 18f + 18f * lvl
            }
        }
        val pb = flag(pPr, "pageBreakBefore")
        val runs = ArrayList<OfRun>()
        var breakAfter = false
        fun collect(el: Element) {
            for (c in el.allKids()) {
                when (c.local()) {
                    "r" -> {
                        val rPr = c.kid("rPr")
                        val bold = flag(rPr, "b") || (sty?.bold ?: false)
                        val ital = flag(rPr, "i") || (sty?.italic ?: false)
                        var und = false
                        val u = rPr?.kid("u")?.at("val")
                        if (rPr?.kid("u") != null && u != "none") und = true
                        val strike = flag(rPr, "strike")
                        var size = (rPr?.kid("sz")?.at("val")?.toFloatOrNull() ?: 0f) / 2f
                        if (size <= 0f) size = sty?.size ?: 0f
                        var color = 0
                        val cv = rPr?.kid("color")?.at("val")
                        if (cv != null && cv != "auto" && cv.length == 6) {
                            try {
                                color = Color.parseColor("#" + cv)
                            } catch (e: Exception) {
                                color = 0
                            }
                        }
                        val sb = StringBuilder()
                        for (x in c.allKids()) {
                            when (x.local()) {
                                "t" -> sb.append(x.textContent)
                                "tab" -> sb.append("\t")
                                "br", "cr" -> {
                                    if (x.at("type") == "page") breakAfter = true else sb.append("\n")
                                }
                                "noBreakHyphen" -> sb.append("-")
                                "drawing" -> {
                                    val img = imageOf(x)
                                    if (img != null) images.add(img)
                                }
                            }
                        }
                        if (sb.isNotEmpty()) runs.add(OfRun(sb.toString(), bold, ital, und, strike, size, color))
                    }
                    "hyperlink", "ins", "smartTag", "sdt", "sdtContent", "fldSimple" -> collect(c)
                }
            }
        }
        collect(p)
        return OfPara(runs, head, align, bullet, ind, pb || breakAfter)
    }

    fun imageOf(drawing: Element): OfImage? {
        val blip = drawing.deep("blip") ?: return null
        val id = blip.at("embed") ?: return null
        val target = rels[id] ?: return null
        val key = if (target.startsWith("/")) target.substring(1) else "word/" + target
        val bytes = files[key] ?: return null
        val ext = drawing.deep("extent")
        val cx = (ext?.at("cx")?.toFloatOrNull() ?: 0f) / 12700f
        val cy = (ext?.at("cy")?.toFloatOrNull() ?: 0f) / 12700f
        return OfImage(bytes, cx, cy)
    }

    fun table(t: Element): OfTable {
        val widths = ArrayList<Float>()
        val grid = t.kid("tblGrid")
        if (grid != null) {
            for (g in grid.kids("gridCol")) widths.add((g.at("w")?.toFloatOrNull() ?: 0f) / 20f)
        }
        val rows = ArrayList<List<OfCell>>()
        for (tr in t.kids("tr")) {
            val cells = ArrayList<OfCell>()
            for (tc in tr.kids("tc")) {
                val span = tc.kid("tcPr")?.kid("gridSpan")?.at("val")?.toIntOrNull() ?: 1
                val ps = ArrayList<OfPara>()
                val dummy = ArrayList<OfImage>()
                for (p in tc.kids("p")) ps.add(para(p, dummy))
                var fill = 0
                val fv = tc.kid("tcPr")?.kid("shd")?.at("fill")
                if (fv != null && fv.length == 6 && fv != "auto") {
                    try {
                        fill = Color.parseColor("#" + fv)
                    } catch (e: Exception) {
                        fill = 0
                    }
                }
                if (fill == 0) {
                    var any = false
                    var allLight = true
                    for (pp in ps) for (rn in pp.runs) {
                        if (rn.text.isNotBlank()) {
                            any = true
                            if (rn.color == 0 || ofLum(rn.color) < 0.8f) allLight = false
                        }
                    }
                    if (any && allLight) fill = Color.rgb(60, 72, 96)
                }
                cells.add(OfCell(ps, max(1, span), fill))
            }
            if (cells.isNotEmpty()) rows.add(cells)
        }
        return OfTable(rows, widths)
    }
}

object OfDocx {
    fun parse(files: Map<String, ByteArray>): OfDoc {
        val docBytes = files["word/document.xml"] ?: throw IllegalStateException("nodoc")
        val styles = HashMap<String, OfStyle>()
        var defSize = 11f
        val st = files["word/styles.xml"]
        if (st != null) {
            try {
                val root = domOf(st)
                val dd = root.kid("docDefaults")?.kid("rPrDefault")?.kid("rPr")?.kid("sz")?.at("val")?.toFloatOrNull()
                if (dd != null && dd > 0f) defSize = dd / 2f
                for (s in root.kids("style")) {
                    val id = s.at("styleId") ?: continue
                    val nm = (s.kid("name")?.at("val") ?: "").lowercase()
                    val rp = s.kid("rPr")
                    var b = false
                    var i = false
                    if (rp != null) {
                        val bk = rp.kid("b")
                        if (bk != null) {
                            val v = bk.at("val")
                            b = v == null || (v != "0" && v != "false")
                        }
                        val ik = rp.kid("i")
                        if (ik != null) {
                            val v = ik.at("val")
                            i = v == null || (v != "0" && v != "false")
                        }
                    }
                    val sz = (rp?.kid("sz")?.at("val")?.toFloatOrNull() ?: 0f) / 2f
                    styles[id] = OfStyle(nm, b, i, sz)
                }
            } catch (e: Exception) {
            }
        }
        val numFmt = HashMap<Int, String>()
        val nb = files["word/numbering.xml"]
        if (nb != null) {
            try {
                val root = domOf(nb)
                val abs = HashMap<Int, HashMap<Int, String>>()
                for (a in root.kids("abstractNum")) {
                    val id = a.at("abstractNumId")?.toIntOrNull() ?: continue
                    val m = HashMap<Int, String>()
                    for (l in a.kids("lvl")) {
                        val il = l.at("ilvl")?.toIntOrNull() ?: continue
                        m[il] = l.kid("numFmt")?.at("val") ?: "decimal"
                    }
                    abs[id] = m
                }
                for (n in root.kids("num")) {
                    val nid = n.at("numId")?.toIntOrNull() ?: continue
                    val aid = n.kid("abstractNumId")?.at("val")?.toIntOrNull() ?: continue
                    val m = abs[aid] ?: continue
                    for ((il, f) in m) numFmt[nid * 10 + il] = f
                }
            } catch (e: Exception) {
            }
        }
        val rels = HashMap<String, String>()
        val rb = files["word/_rels/document.xml.rels"]
        if (rb != null) {
            try {
                val root = domOf(rb)
                for (r in root.kids("Relationship")) {
                    val id = r.at("Id") ?: continue
                    val tg = r.at("Target") ?: continue
                    rels[id] = tg
                }
            } catch (e: Exception) {
            }
        }
        val ctx = DocxCtx(styles, numFmt, rels, files, defSize)
        val root = domOf(docBytes)
        val body = root.kid("body") ?: throw IllegalStateException("nobody")
        val blocks = ArrayList<OfBlock>()
        fun walk(parent: Element) {
            for (e in parent.allKids()) {
                when (e.local()) {
                    "p" -> {
                        val imgs = ArrayList<OfImage>()
                        val p = ctx.para(e, imgs)
                        var hasText = false
                        for (r in p.runs) if (r.text.isNotBlank()) hasText = true
                        if (hasText || imgs.isEmpty() || p.pageBreak) blocks.add(p)
                        for (im in imgs) blocks.add(im)
                    }
                    "tbl" -> blocks.add(ctx.table(e))
                    "sdt" -> {
                        val c = e.kid("sdtContent")
                        if (c != null) walk(c)
                    }
                }
            }
        }
        walk(body)
        return OfDoc(blocks)
    }
}

// ---------- Excel (.xlsx) ----------

// One cell style of an Excel file: font, fill colour, alignment and number format.
class OfXs(
    val bold: Boolean,
    val italic: Boolean,
    val color: Int,
    val fill: Int,
    val align: Int,
    val size: Float,
    val code: String?,
    val fmtId: Int
)

private class OfXFont(val bold: Boolean, val italic: Boolean, val size: Float, val color: Int)

private class OfXSheetData(val rows: List<List<OfXCell>>, val colW: Map<Int, Float>, val merges: List<IntArray>)

object OfXlsx {
    private fun colIndex(ref: String): Int {
        var n = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') n = n * 26 + (ch - 'A' + 1) else if (ch in 'a'..'z') n = n * 26 + (ch - 'a' + 1) else break
        }
        return n - 1
    }

    private fun rowIndex(ref: String): Int {
        val sb = StringBuilder()
        for (ch in ref) if (ch in '0'..'9') sb.append(ch)
        return (sb.toString().toIntOrNull() ?: 1) - 1
    }

    private fun sharedStrings(bytes: ByteArray?): List<String> {
        val out = ArrayList<String>()
        if (bytes == null) return out
        try {
            val p = pullOf(bytes)
            var inSi = false
            var inT = false
            var cur = StringBuilder()
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) {
                    val n = pullName(p)
                    if (n == "si") {
                        inSi = true
                        cur = StringBuilder()
                    } else if (n == "t" && inSi) {
                        inT = true
                    }
                } else if (ev == XmlPullParser.TEXT) {
                    if (inT) cur.append(p.text)
                } else if (ev == XmlPullParser.END_TAG) {
                    val n = pullName(p)
                    if (n == "t") {
                        inT = false
                    } else if (n == "si") {
                        inSi = false
                        out.add(cur.toString())
                        if (out.size > 400000) break
                    }
                }
                ev = p.next()
            }
        } catch (e: Exception) {
        }
        return out
    }

    private fun hexColor(s: String): Int {
        return try {
            ofRgb(s.substring(0, 2).toInt(16), s.substring(2, 4).toInt(16), s.substring(4, 6).toInt(16))
        } catch (e: Exception) {
            0
        }
    }

    private fun themeColors(bytes: ByteArray?): IntArray {
        val out = intArrayOf(
            ofRgb(255, 255, 255), ofRgb(0, 0, 0), ofRgb(231, 230, 230), ofRgb(68, 84, 106),
            ofRgb(68, 114, 196), ofRgb(237, 125, 49), ofRgb(165, 165, 165), ofRgb(255, 192, 0),
            ofRgb(91, 155, 213), ofRgb(112, 173, 71), ofRgb(5, 99, 193), ofRgb(149, 79, 114)
        )
        if (bytes == null) return out
        try {
            val root = domOf(bytes)
            val cs = root.deep("clrScheme") ?: return out
            val names = arrayOf("lt1", "dk1", "lt2", "dk2", "accent1", "accent2", "accent3", "accent4", "accent5", "accent6", "hlink", "folHlink")
            for (e in cs.allKids()) {
                var idx = -1
                for (k in names.indices) if (names[k] == e.local()) idx = k
                if (idx < 0) continue
                val c = e.allKids().firstOrNull() ?: continue
                val hex = c.at("lastClr") ?: c.at("val") ?: continue
                if (hex.length == 6) {
                    val v = hexColor(hex)
                    if (v != 0) out[idx] = v
                }
            }
        } catch (e: Exception) {
        }
        return out
    }

    private fun colorOf(e: Element?, theme: IntArray): Int {
        if (e == null) return 0
        var c = 0
        val rgb = e.at("rgb")
        if (rgb != null && rgb.length >= 6) {
            c = hexColor(rgb.substring(rgb.length - 6))
        } else {
            val th = e.at("theme")?.toIntOrNull()
            if (th != null && th >= 0 && th < theme.size) {
                c = theme[th]
            } else {
                val ix = e.at("indexed")?.toIntOrNull()
                if (ix != null) c = OfOldXls.defaultColor(ix)
            }
        }
        if (c == 0) return 0
        val tint = e.at("tint")?.toFloatOrNull() ?: 0f
        if (tint != 0f) {
            var r = (c shr 16) and 255
            var g = (c shr 8) and 255
            var b = c and 255
            if (tint > 0f) {
                r = (r + (255 - r) * tint).toInt()
                g = (g + (255 - g) * tint).toInt()
                b = (b + (255 - b) * tint).toInt()
            } else {
                r = (r * (1f + tint)).toInt()
                g = (g * (1f + tint)).toInt()
                b = (b * (1f + tint)).toInt()
            }
            c = ofRgb(r, g, b)
        }
        return c
    }

    private fun xFlag(e: Element, name: String): Boolean {
        val k = e.kid(name) ?: return false
        val v = k.at("val")
        return v == null || (v != "0" && v != "false")
    }

    private fun readStyles(bytes: ByteArray?, themeBytes: ByteArray?): List<OfXs> {
        val out = ArrayList<OfXs>()
        if (bytes == null) return out
        try {
            val root = domOf(bytes)
            val theme = themeColors(themeBytes)
            val codes = HashMap<Int, String>()
            val nfs = root.kid("numFmts")?.kids("numFmt") ?: emptyList()
            for (nf in nfs) {
                val id = nf.at("numFmtId")?.toIntOrNull() ?: continue
                val cd = nf.at("formatCode") ?: continue
                codes[id] = cd
            }
            val fonts = ArrayList<OfXFont>()
            val fl = root.kid("fonts")?.kids("font") ?: emptyList()
            for (f in fl) {
                fonts.add(
                    OfXFont(
                        xFlag(f, "b"), xFlag(f, "i"),
                        f.kid("sz")?.at("val")?.toFloatOrNull() ?: 0f,
                        colorOf(f.kid("color"), theme)
                    )
                )
            }
            val fills = ArrayList<Int>()
            val fil = root.kid("fills")?.kids("fill") ?: emptyList()
            for (f in fil) {
                val pf = f.kid("patternFill")
                if (pf != null && pf.at("patternType") == "solid") fills.add(colorOf(pf.kid("fgColor"), theme)) else fills.add(0)
            }
            val xl = root.kid("cellXfs")?.kids("xf") ?: emptyList()
            for (x in xl) {
                val nid = x.at("numFmtId")?.toIntOrNull() ?: 0
                val fid = x.at("fontId")?.toIntOrNull() ?: 0
                val fiid = x.at("fillId")?.toIntOrNull() ?: 0
                val h = x.kid("alignment")?.at("horizontal") ?: ""
                val al = if (h == "left") 1 else if (h == "center" || h == "centerContinuous") 2 else if (h == "right") 3 else 0
                val ft = if (fid >= 0 && fid < fonts.size) fonts[fid] else null
                val fc = if (fiid >= 0 && fiid < fills.size) fills[fiid] else 0
                out.add(OfXs(ft?.bold ?: false, ft?.italic ?: false, ft?.color ?: 0, fc, al, ft?.size ?: 0f, codes[nid], nid))
            }
        } catch (e: Exception) {
        }
        return out
    }

    private fun parseSheet(bytes: ByteArray, shared: List<String>, styles: List<OfXs>, date1904: Boolean): OfXSheetData {
        val rows = ArrayList<ArrayList<OfXCell>>()
        val colW = HashMap<Int, Float>()
        val merges = ArrayList<IntArray>()
        val p = pullOf(bytes)
        var rowList: ArrayList<OfXCell>? = null
        var gapStop = false
        var colNext = 0
        var cType = ""
        var cStyle = 0
        var cCol = 0
        var text = StringBuilder()
        var inV = false
        var inIs = false
        var inT = false
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                val n = pullName(p)
                if (n == "row") {
                    val r = pullAttr(p, "r")?.toIntOrNull()
                    if (r != null) {
                        val want = r - 1
                        var gap = 0
                        while (rows.size < want && gap < 1000) {
                            rows.add(ArrayList())
                            gap++
                        }
                        // a gap this big would put later rows in the wrong place, so reading stops here instead
                        if (rows.size < want) gapStop = true
                    }
                    rowList = ArrayList()
                    colNext = 0
                } else if (n == "c") {
                    val ref = pullAttr(p, "r")
                    cCol = if (ref != null) colIndex(ref) else colNext
                    if (cCol < 0) cCol = colNext
                    colNext = cCol + 1
                    cType = pullAttr(p, "t") ?: ""
                    cStyle = pullAttr(p, "s")?.toIntOrNull() ?: 0
                    text = StringBuilder()
                } else if (n == "v") {
                    inV = true
                } else if (n == "is") {
                    inIs = true
                } else if (n == "t" && inIs) {
                    inT = true
                } else if (n == "col") {
                    val mn = pullAttr(p, "min")?.toIntOrNull()
                    val mx = pullAttr(p, "max")?.toIntOrNull()
                    val w = pullAttr(p, "width")?.toFloatOrNull()
                    if (mn != null && mx != null && w != null && mn >= 1) {
                        for (k in mn..min(mx, mn + 300)) colW[k - 1] = w
                    }
                } else if (n == "mergeCell") {
                    val ref = pullAttr(p, "ref")
                    if (ref != null) {
                        val parts = ref.split(':')
                        if (parts.size == 2) {
                            merges.add(intArrayOf(rowIndex(parts[0]), rowIndex(parts[1]), colIndex(parts[0]), colIndex(parts[1])))
                        }
                    }
                }
            } else if (ev == XmlPullParser.TEXT) {
                if (inV || inT) text.append(p.text)
            } else if (ev == XmlPullParser.END_TAG) {
                val n = pullName(p)
                if (n == "v") {
                    inV = false
                } else if (n == "t") {
                    inT = false
                } else if (n == "is") {
                    inIs = false
                } else if (n == "c") {
                    val rl = rowList
                    if (rl != null && cCol < 200) {
                        val raw = text.toString()
                        val st = if (cStyle >= 0 && cStyle < styles.size) styles[cStyle] else null
                        var isNum = false
                        val value = when (cType) {
                            "s" -> {
                                val ix = raw.trim().toIntOrNull()
                                if (ix != null && ix >= 0 && ix < shared.size) shared[ix] else ""
                            }
                            "b" -> if (raw.trim() == "1") "TRUE" else "FALSE"
                            "str", "inlineStr", "e" -> raw
                            else -> {
                                if (raw.isEmpty()) {
                                    ""
                                } else {
                                    val dv = raw.trim().toDoubleOrNull()
                                    if (dv == null) {
                                        raw
                                    } else {
                                        isNum = true
                                        OfFmt.text(dv, st?.code, st?.fmtId ?: 0, date1904)
                                    }
                                }
                            }
                        }
                        val cell: OfXCell = if (st == null) {
                            if (value.isEmpty()) OF_EMPTY_CELL else OfXCell(value, num = isNum)
                        } else if (value.isEmpty() && st.fill == 0) {
                            OF_EMPTY_CELL
                        } else {
                            OfXCell(value, st.bold, st.italic, st.color, st.fill, st.align, st.size, isNum)
                        }
                        while (rl.size < cCol) rl.add(OF_EMPTY_CELL)
                        if (rl.size == cCol) rl.add(cell) else rl[cCol] = cell
                    }
                } else if (n == "row") {
                    val rl = rowList
                    if (gapStop) break
                    if (rl != null) {
                        rows.add(rl)
                        if (rows.size > 20000) break
                    }
                    rowList = null
                }
            }
            ev = p.next()
        }
        var last = rows.size
        while (last > 0) {
            var empty = true
            for (c in rows[last - 1]) if (c.text.isNotEmpty() || c.fill != 0) empty = false
            if (empty) last-- else break
        }
        val out = ArrayList<List<OfXCell>>()
        for (i in 0 until last) out.add(rows[i])
        return OfXSheetData(out, colW, merges)
    }

    fun parse(files: Map<String, ByteArray>): OfBook {
        val wb = files["xl/workbook.xml"] ?: throw IllegalStateException("nobook")
        val rels = HashMap<String, String>()
        val rb = files["xl/_rels/workbook.xml.rels"]
        if (rb != null) {
            val root = domOf(rb)
            for (r in root.kids("Relationship")) {
                val id = r.at("Id") ?: continue
                val tg = r.at("Target") ?: continue
                rels[id] = tg
            }
        }
        val shared = sharedStrings(files["xl/sharedStrings.xml"])
        val styles = readStyles(files["xl/styles.xml"], files["xl/theme/theme1.xml"])
        val sheets = ArrayList<OfSheet>()
        val root = domOf(wb)
        val d1904 = root.kid("workbookPr")?.at("date1904")
        val date1904 = d1904 == "1" || d1904 == "true"
        val list = root.kid("sheets")?.kids("sheet") ?: emptyList()
        for (s in list) {
            if (sheets.size >= 30) break
            val state = s.at("state") ?: ""
            if (state == "hidden" || state == "veryHidden") continue
            val name = s.at("name") ?: ("Sheet " + (sheets.size + 1))
            val rid = s.at("id") ?: continue
            val target = rels[rid] ?: continue
            val key = if (target.startsWith("/")) target.substring(1) else "xl/" + target
            val data = files[key] ?: continue
            val sd = parseSheet(data, shared, styles, date1904)
            sheets.add(OfSheet(name, sd.rows, sd.colW, sd.merges))
        }
        return OfBook(sheets)
    }
}

// ---------- page maker (PDF) ----------

private class OfPager(val doc: PdfDocument, var pw: Int, var ph: Int, val mx: Float, val my: Float) {
    var page: PdfDocument.Page? = null
    var cv: Canvas? = null
    var y = 0f
    var count = 0
    val bottom: Float get() = ph - my

    fun newPage() {
        close()
        count++
        val p = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, count).create())
        page = p
        val c = p.canvas
        c.drawColor(Color.WHITE)
        cv = c
        y = my
    }

    fun close() {
        val p = page
        if (p != null) doc.finishPage(p)
        page = null
        cv = null
    }

    fun fresh(): Boolean = page != null && y <= my + 0.5f
}

object OfPdf {
    private fun headSize(h: Int): Float = when (h) {
        1 -> 20f
        2 -> 16f
        3 -> 14f
        else -> 12f
    }

    private fun buildSpan(p: OfPara, base: Float, scale: Float = 1f): SpannableStringBuilder {
        val sb = SpannableStringBuilder()
        if (p.bullet != null) {
            sb.append(p.bullet)
            sb.append("  ")
        }
        for (r in p.runs) {
            val s = r.text.replace("\t", "    ")
            if (s.isEmpty()) continue
            val a = sb.length
            sb.append(s)
            val b = sb.length
            val size = (if (r.size > 0f) r.size else base) * scale
            sb.setSpan(AbsoluteSizeSpan(max(5, Math.round(size)), false), a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            val bold = r.bold || p.head > 0
            val style = if (bold && r.italic) Typeface.BOLD_ITALIC else if (bold) Typeface.BOLD else if (r.italic) Typeface.ITALIC else Typeface.NORMAL
            if (style != Typeface.NORMAL) sb.setSpan(StyleSpan(style), a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (r.underline) sb.setSpan(UnderlineSpan(), a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (r.strike) sb.setSpan(StrikethroughSpan(), a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (r.color != 0) sb.setSpan(ForegroundColorSpan(r.color), a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return sb
    }

    private fun layoutOf(sb: CharSequence, paint: TextPaint, width: Int, align: Int): StaticLayout {
        val al = when (align) {
            1 -> Layout.Alignment.ALIGN_CENTER
            2 -> Layout.Alignment.ALIGN_OPPOSITE
            else -> Layout.Alignment.ALIGN_NORMAL
        }
        return StaticLayout.Builder.obtain(sb, 0, sb.length, paint, width)
            .setAlignment(al)
            .setLineSpacing(0f, 1.12f)
            .setIncludePad(false)
            .build()
    }

    private fun newPaint(size: Float): TextPaint {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
        tp.color = Color.BLACK
        tp.textSize = size
        return tp
    }

    private fun placeLayout(pg: OfPager, lay: StaticLayout, left: Float, width: Float) {
        if (pg.page == null) pg.newPage()
        val total = lay.lineCount
        var line = 0
        while (line < total) {
            val top = lay.getLineTop(line)
            val avail = pg.bottom - pg.y
            var last = line
            while (last < total && lay.getLineBottom(last) - top <= avail) last++
            if (last == line) {
                if (pg.fresh()) {
                    last = line + 1
                } else {
                    pg.newPage()
                    continue
                }
            }
            val c = pg.cv ?: return
            c.save()
            c.translate(left, pg.y - top)
            c.clipRect(0f, top.toFloat(), width, lay.getLineBottom(last - 1).toFloat())
            lay.draw(c)
            c.restore()
            pg.y += (lay.getLineBottom(last - 1) - top).toFloat()
            line = last
            if (line < total) pg.newPage()
        }
    }

    private fun drawPara(pg: OfPager, p: OfPara, cw: Float) {
        if (pg.page == null) pg.newPage()
        if (p.pageBreak && !pg.fresh()) pg.newPage()
        if (p.head > 0 && !pg.fresh()) pg.y += 8f
        val ind = min(max(p.indent, 0f), cw * 0.5f)
        val w = (cw - ind).toInt().coerceAtLeast(40)
        val base = if (p.head > 0) headSize(p.head) else 11f
        val lay = layoutOf(buildSpan(p, base), newPaint(base), w, p.align)
        placeLayout(pg, lay, pg.mx + ind, w.toFloat())
        pg.y += if (p.head > 0) 6f else 5f
    }

    private fun drawImage(pg: OfPager, im: OfImage, cw: Float) {
        val o = BitmapFactory.Options()
        o.inJustDecodeBounds = true
        BitmapFactory.decodeByteArray(im.bytes, 0, im.bytes.size, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return
        var ss = 1
        while (max(o.outWidth, o.outHeight) / ss > 1800) ss *= 2
        val o2 = BitmapFactory.Options()
        o2.inSampleSize = ss
        val bmp = BitmapFactory.decodeByteArray(im.bytes, 0, im.bytes.size, o2) ?: return
        var w = if (im.w > 4f) im.w else bmp.width.toFloat() * ss
        var h = if (im.h > 4f) im.h else bmp.height.toFloat() * ss
        val maxH = pg.ph - 2f * pg.my
        val s = min(1f, min(cw / w, maxH / h))
        w *= s
        h *= s
        if (pg.page == null) pg.newPage()
        if (pg.y + h > pg.bottom && !pg.fresh()) pg.newPage()
        val c = pg.cv
        if (c != null) {
            c.drawBitmap(bmp, null, RectF(pg.mx, pg.y, pg.mx + w, pg.y + h), Paint(Paint.FILTER_BITMAP_FLAG))
            pg.y += h + 6f
        }
        bmp.recycle()
    }

    private fun cellLayout(cell: OfCell, width: Int, scale: Float): StaticLayout {
        val sb = SpannableStringBuilder()
        for ((i, p) in cell.paras.withIndex()) {
            if (i > 0) sb.append("\n")
            sb.append(buildSpan(p, 10f, scale))
        }
        val tp = newPaint(10f * scale)
        if (cell.fill != 0 && ofLum(cell.fill) < 0.5f) tp.color = Color.WHITE
        return layoutOf(sb, tp, width, 0)
    }

    // Column sizes of a table. perWord true: the longest word of each column (the narrowest the column may be).
    // perWord false: the longest single line (what the column would like to be).
    private fun colMeasure(t: OfTable, cols: Int, scale: Float, pad: Float, perWord: Boolean): FloatArray {
        val m = FloatArray(cols)
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
        for (r in t.rows) {
            var ci = 0
            for (cell in r) {
                if (cell.span == 1 && ci < cols) {
                    for (p in cell.paras) {
                        var line = 0f
                        for (rn in p.runs) {
                            tp.textSize = (if (rn.size > 0f) rn.size else 10f) * scale
                            tp.typeface = if (rn.bold || p.head > 0) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                            if (perWord) {
                                for (w in rn.text.split(' ', '\n', '\t')) {
                                    if (w.isNotEmpty()) {
                                        val ww = tp.measureText(w)
                                        if (ww > m[ci]) m[ci] = ww
                                    }
                                }
                            } else {
                                line += tp.measureText(rn.text)
                            }
                        }
                        if (!perWord && line > m[ci]) m[ci] = line
                    }
                }
                ci += cell.span
            }
        }
        for (i in 0 until cols) m[i] = if (m[i] > 0f) m[i] + 2f * pad + 2f else 20f
        return m
    }

    private fun drawTable(pg: OfPager, t: OfTable, cw: Float) {
        var cols = 0
        for (r in t.rows) {
            var n = 0
            for (c in r) n += c.span
            cols = max(cols, n)
        }
        if (cols == 0) return
        val pad = 4f
        // if the words do not fit, make the table text a little smaller (never below 65 percent)
        var scale = 1f
        var mins = colMeasure(t, cols, 1f, pad, true)
        val steps = floatArrayOf(1f, 0.9f, 0.8f, 0.72f, 0.65f)
        for (s in steps) {
            scale = s
            mins = colMeasure(t, cols, s, pad, true)
            var tot0 = 0f
            for (v in mins) tot0 += v
            if (tot0 <= cw) break
        }
        val wd = FloatArray(cols)
        var sum = 0f
        var known = 0
        for (i in 0 until cols) {
            val v = if (i < t.widths.size) t.widths[i] else 0f
            wd[i] = v
            if (v > 0f) {
                sum += v
                known++
            }
        }
        if (known == 0) {
            val pref = colMeasure(t, cols, scale, pad, false)
            for (i in 0 until cols) {
                wd[i] = min(pref[i], cw * 0.6f)
                sum += wd[i]
            }
        } else {
            val avg = sum / known
            sum = 0f
            for (i in 0 until cols) {
                if (wd[i] <= 0f) wd[i] = avg
                sum += wd[i]
            }
        }
        if (sum <= 0f) sum = 1f
        val k = cw / sum
        for (i in 0 until cols) wd[i] = wd[i] * k
        // a column is never narrower than its longest word, so numbers and words are not cut
        var tot = 0f
        for (i in 0 until cols) {
            if (wd[i] < mins[i]) wd[i] = mins[i]
            tot += wd[i]
        }
        if (tot > cw) {
            var slack = 0f
            for (i in 0 until cols) slack += max(0f, wd[i] - mins[i])
            if (slack > 0f) {
                val f = min(1f, (tot - cw) / slack)
                for (i in 0 until cols) wd[i] -= max(0f, wd[i] - mins[i]) * f
            }
            tot = 0f
            for (i in 0 until cols) tot += wd[i]
            if (tot > cw) {
                val k2 = cw / tot
                for (i in 0 until cols) wd[i] = wd[i] * k2
            }
        }
        val line = Paint(Paint.ANTI_ALIAS_FLAG)
        line.style = Paint.Style.STROKE
        line.strokeWidth = 0.6f
        line.color = Color.rgb(120, 120, 120)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (r in t.rows) {
            val lays = ArrayList<StaticLayout>()
            val xs = ArrayList<Float>()
            val ws = ArrayList<Float>()
            val fills = ArrayList<Int>()
            var ci = 0
            var x = 0f
            var rowH = 16f
            for (cell in r) {
                var w = 0f
                for (q in 0 until cell.span) if (ci + q < cols) w += wd[ci + q]
                ci += cell.span
                val lay = cellLayout(cell, (w - 2f * pad).toInt().coerceAtLeast(20), scale)
                lays.add(lay)
                fills.add(cell.fill)
                xs.add(x)
                ws.add(w)
                rowH = max(rowH, lay.height + 2f * pad)
                x += w
            }
            val maxH = pg.ph - 2f * pg.my
            if (rowH > maxH) rowH = maxH
            if (pg.page == null) pg.newPage()
            if (pg.y + rowH > pg.bottom && !pg.fresh()) pg.newPage()
            val c = pg.cv ?: return
            for (i in lays.indices) {
                val l0 = pg.mx + xs[i]
                if (fills[i] != 0) {
                    fillPaint.color = fills[i]
                    c.drawRect(l0, pg.y, l0 + ws[i], pg.y + rowH, fillPaint)
                }
                c.drawRect(l0, pg.y, l0 + ws[i], pg.y + rowH, line)
                c.save()
                c.clipRect(l0 + pad, pg.y + pad, l0 + ws[i] - pad, pg.y + rowH - pad)
                c.translate(l0 + pad, pg.y + pad)
                lays[i].draw(c)
                c.restore()
            }
            pg.y += rowH
        }
        pg.y += 8f
    }

    fun docToPdf(doc: OfDoc, out: File, phone: Boolean = false): Boolean {
        val pdf = PdfDocument()
        try {
            val pw = if (phone) 340 else 595
            val ph = if (phone) 600 else 842
            val mg = if (phone) 14f else 56f
            val pg = OfPager(pdf, pw, ph, mg, mg)
            val cw = pw - 2f * mg
            for (b in doc.blocks) {
                if (b is OfPara) {
                    drawPara(pg, b, cw)
                } else if (b is OfTable) {
                    drawTable(pg, b, cw)
                } else if (b is OfImage) {
                    drawImage(pg, b, cw)
                }
            }
            if (pg.count == 0) pg.newPage()
            pg.close()
            FileOutputStream(out).use { pdf.writeTo(it) }
            return true
        } catch (e: Throwable) { Diag.handle(e);
            return false
        } finally {
            pdf.close()
        }
    }

    // A cell of an Excel sheet: its font, colours and alignment, like in Excel (a little smaller to fit the page).
    private fun xlFill(c: OfXCell): Int {
        if (c.fill == 0 && c.color != 0 && ofLum(c.color) > 0.85f && c.text.isNotBlank()) return Color.rgb(60, 72, 96)
        return c.fill
    }

    private fun xlLayout(c: OfXCell, width: Int): StaticLayout {
        val fs = min(20f, (if (c.size > 0f) c.size else 11f) * 0.82f)
        val tp = newPaint(fs)
        val style = if (c.bold && c.italic) Typeface.BOLD_ITALIC else if (c.bold) Typeface.BOLD else if (c.italic) Typeface.ITALIC else Typeface.NORMAL
        tp.typeface = Typeface.create(Typeface.DEFAULT, style)
        val f = xlFill(c)
        tp.color = if (c.color != 0 && f == c.fill) c.color else if (f != 0 && ofLum(f) < 0.5f) Color.WHITE else Color.BLACK
        val al = if (c.align == 2) Layout.Alignment.ALIGN_CENTER else if (c.align == 3 || (c.align == 0 && c.num)) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
        return StaticLayout.Builder.obtain(c.text, 0, c.text.length, tp, width)
            .setAlignment(al)
            .setIncludePad(false)
            .setMaxLines(4)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
    }

    fun bookToPdf(book: OfBook, out: File): Boolean {
        val pdf = PdfDocument()
        try {
            val pg = OfPager(pdf, 595, 842, 36f, 36f)
            val plain = newPaint(9f)
            val title = newPaint(14f)
            title.typeface = Typeface.DEFAULT_BOLD
            val line = Paint(Paint.ANTI_ALIAS_FLAG)
            line.style = Paint.Style.STROKE
            line.strokeWidth = 0.5f
            line.color = Color.rgb(150, 150, 150)
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            for (sh in book.sheets) {
                val rows = sh.rows
                var cols = 0
                for (r in rows) cols = max(cols, r.size)
                if (rows.isEmpty() || cols == 0) continue
                // merged cells that run across columns
                val mspan = HashMap<Int, Int>()
                for (m in sh.merges) {
                    if (m.size >= 4 && m[0] >= 0 && m[2] >= 0 && m[2] < 200) {
                        val cs = m[3] - m[2] + 1
                        if (cs > 1) mspan[m[0] * 1000 + m[2]] = cs
                    }
                }
                val wd = FloatArray(cols)
                var sum = 0f
                for (ci in 0 until cols) {
                    val known = sh.colW[ci]
                    var w: Float
                    if (known != null && known > 0f) {
                        w = known * 5.2f + 6f
                    } else {
                        var m = 26f
                        for (ri in 0 until min(rows.size, 300)) {
                            val r = rows[ri]
                            if (ci < r.size && !mspan.containsKey(ri * 1000 + ci)) m = max(m, plain.measureText(r[ci].text) + 10f)
                        }
                        w = min(m, 200f)
                    }
                    wd[ci] = max(20f, min(w, 300f))
                    sum += wd[ci]
                }
                val land = sum > 523f
                pg.pw = if (land) 842 else 595
                pg.ph = if (land) 595 else 842
                val cwid = pg.pw - 72f
                pg.newPage()
                val tl = layoutOf(sh.name, title, cwid.toInt(), 0)
                placeLayout(pg, tl, pg.mx, cwid)
                pg.y += 6f
                var start = 0
                while (start < cols) {
                    var end = start
                    var acc = 0f
                    while (end < cols && (end == start || acc + wd[end] <= cwid)) {
                        acc += wd[end]
                        end++
                    }
                    if (start > 0 && !pg.fresh()) pg.newPage()
                    for ((ri, r) in rows.withIndex()) {
                        val lays = ArrayList<StaticLayout>()
                        val xs = ArrayList<Float>()
                        val ws = ArrayList<Float>()
                        val fl = ArrayList<Int>()
                        var rowH = 14f
                        var ci = start
                        var x = 0f
                        while (ci < end) {
                            val cell = if (ci < r.size) r[ci] else OF_EMPTY_CELL
                            var span = 1
                            val ms = mspan[ri * 1000 + ci]
                            if (ms != null) span = min(ms, end - ci)
                            var w = 0f
                            for (q in 0 until span) w += wd[ci + q]
                            val lay = xlLayout(cell, (w - 8f).toInt().coerceAtLeast(10))
                            lays.add(lay)
                            xs.add(x)
                            ws.add(w)
                            fl.add(xlFill(cell))
                            rowH = max(rowH, lay.height + 6f)
                            x += w
                            ci += span
                        }
                        if (pg.y + rowH > pg.bottom && !pg.fresh()) pg.newPage()
                        val c = pg.cv ?: continue
                        for (i in lays.indices) {
                            val l0 = pg.mx + xs[i]
                            if (fl[i] != 0) {
                                fillPaint.color = fl[i]
                                c.drawRect(l0, pg.y, l0 + ws[i], pg.y + rowH, fillPaint)
                            }
                            c.drawRect(l0, pg.y, l0 + ws[i], pg.y + rowH, line)
                            c.save()
                            c.clipRect(l0 + 3f, pg.y + 2f, l0 + ws[i] - 3f, pg.y + rowH - 2f)
                            c.translate(l0 + 4f, pg.y + 3f)
                            lays[i].draw(c)
                            c.restore()
                        }
                        pg.y += rowH
                    }
                    start = end
                }
            }
            if (pg.count == 0) {
                pg.pw = 595
                pg.ph = 842
                pg.newPage()
            }
            pg.close()
            FileOutputStream(out).use { pdf.writeTo(it) }
            return true
        } catch (e: Throwable) { Diag.handle(e);
            return false
        } finally {
            pdf.close()
        }
    }
}

// ---------- entry points ----------

object OfficeKit {
    /** The version of a converted document that is written when the person saves; it sits next to the view copy. */
    fun saveCopyOf(view: File) = File(view.parentFile, view.name + ".save.pdf")

    const val DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    const val XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    // Word, Excel and PDF files. octet-stream is included because some file managers give Office files no proper type.
    val MIMES = arrayOf(
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "application/msword", "application/vnd.ms-excel", "application/pdf", "application/octet-stream"
    )
    private const val MAX_PDF_COPY = 300L * 1024 * 1024
    private const val OLD_MAX = 60L * 1024L * 1024L

    fun open(ctx: Context, uri: Uri) {
        val i = Intent(ctx, OfficeActivity::class.java)
        i.data = uri
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(i)
    }

    // office_legacy_v1: old files (.doc, .xls) and locked files are told apart here
    private fun readCapped(ins: InputStream): ByteArray {
        val bo = ByteArrayOutputStream()
        val buf = ByteArray(65536)
        var total = 0L
        while (true) {
            val n = ins.read(buf)
            if (n <= 0) break
            total += n
            if (total > OLD_MAX) throw IllegalStateException("toobig")
            bo.write(buf, 0, n)
        }
        return bo.toByteArray()
    }

    // Reads the file, builds a PDF in outPdf. kind: 1 Word, 2 Excel, 3 PDF, 4 old Word, 5 old Excel.
    // error: locked, unsupported, toobig, broken.
    fun load(ctx: Context, uri: Uri, outPdf: File): OfResult {
        try {
            val ins = ctx.contentResolver.openInputStream(uri) ?: return OfResult(false, 0, "broken")
            val bis = BufferedInputStream(ins)
            var files: Map<String, ByteArray> = emptyMap()
            var old: ByteArray? = null
            try {
                bis.mark(16)
                val h = ByteArray(8)
                val n = bis.read(h)
                bis.reset()
                if (n >= 4 && (h[0].toInt() and 255) == 0xD0 && (h[1].toInt() and 255) == 0xCF && (h[2].toInt() and 255) == 0x11 && (h[3].toInt() and 255) == 0xE0) {
                    old = readCapped(bis)
                } else if (n >= 4 && h[0] == '%'.code.toByte() && h[1] == 'P'.code.toByte() && h[2] == 'D'.code.toByte() && h[3] == 'F'.code.toByte()) {
                    // office_pdf_open: a PDF is shown as it is
                    var total = 0L
                    FileOutputStream(outPdf).use { o ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val r = bis.read(buf)
                            if (r < 0) break
                            total += r
                            if (total > MAX_PDF_COPY) { outPdf.delete(); return OfResult(false, 0, "toobig") }
                            o.write(buf, 0, r)
                        }
                    }
                    outPdf.copyTo(OfficeKit.saveCopyOf(outPdf), true)
                    return OfResult(true, 3, "")
                } else if (n < 4 || h[0] != 'P'.code.toByte() || h[1] != 'K'.code.toByte()) {
                    return OfResult(false, 0, "unsupported")
                } else {
                    files = OfZip.readAll(bis) { it.startsWith("word/") || it.startsWith("xl/") }
                }
            } finally {
                try {
                    bis.close()
                } catch (e: Exception) {
                }
            }
            val oldBytes = old
            if (oldBytes != null) {
                val r = OfOld.load(oldBytes)
                val od = r.doc
                val ob = r.book
                if (od != null) {
                    if (!OfPdf.docToPdf(od, outPdf, true)) return OfResult(false, 4, "broken")
                    val saveF = OfficeKit.saveCopyOf(outPdf)
                    if (!OfPdf.docToPdf(od, saveF, false)) outPdf.copyTo(saveF, true)
                    return OfResult(true, 4, "")
                }
                if (ob != null) {
                    if (!OfPdf.bookToPdf(ob, outPdf)) return OfResult(false, 5, "broken")
                    outPdf.copyTo(OfficeKit.saveCopyOf(outPdf), true)
                    return OfResult(true, 5, "")
                }
                return OfResult(false, 0, if (r.error.isEmpty()) "broken" else r.error)
            }
            if (files.containsKey("word/document.xml")) {
                val doc = OfDocx.parse(files)
                if (!OfPdf.docToPdf(doc, outPdf, true)) return OfResult(false, 1, "broken")
                val saveF = OfficeKit.saveCopyOf(outPdf)
                if (!OfPdf.docToPdf(doc, saveF, false)) outPdf.copyTo(saveF, true)
                return OfResult(true, 1, "")
            }
            if (files.containsKey("xl/workbook.xml")) {
                val book = OfXlsx.parse(files)
                if (!OfPdf.bookToPdf(book, outPdf)) return OfResult(false, 2, "broken")
                outPdf.copyTo(OfficeKit.saveCopyOf(outPdf), true)
                return OfResult(true, 2, "")
            }
            return OfResult(false, 0, "unsupported")
        } catch (e: OutOfMemoryError) {
            return OfResult(false, 0, "toobig")
        } catch (e: IllegalStateException) {
            return OfResult(false, 0, if (e.message == "toobig") "toobig" else "broken")
        } catch (e: Throwable) { Diag.handle(e);
            return OfResult(false, 0, "broken")
        }
    }
}
