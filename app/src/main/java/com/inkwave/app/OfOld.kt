package com.inkwave.app

import java.nio.charset.Charset
import kotlin.math.max
import kotlin.math.min

// InkWave Office: readers for the OLD binary Word (.doc) and Excel (.xls) files, plus number and date formats.
// Plain Kotlin, no outside library. Old files show text, tables, bold, sizes and (Excel) cell colours.
// Pictures and special layout are not shown. Locked (password) files are detected and reported.

internal fun ofRgb(r: Int, g: Int, b: Int): Int = (255 shl 24) or ((r and 255) shl 16) or ((g and 255) shl 8) or (b and 255)

internal fun ofLumRgb(c: Int): Float = (0.299f * ((c shr 16) and 255) + 0.587f * ((c shr 8) and 255) + 0.114f * (c and 255)) / 255f

private fun g16(b: ByteArray, o: Int): Int {
    if (o < 0 || o + 2 > b.size) return 0
    return (b[o].toInt() and 255) or ((b[o + 1].toInt() and 255) shl 8)
}

private fun g16s(b: ByteArray, o: Int): Int {
    val v = g16(b, o)
    return if (v >= 32768) v - 65536 else v
}

private fun g32(b: ByteArray, o: Int): Int = g16(b, o) or (g16(b, o + 2) shl 16)

private fun g8(b: ByteArray, o: Int): Int {
    if (o < 0 || o >= b.size) return 0
    return b[o].toInt() and 255
}

private val CP1252: Charset = Charset.forName("windows-1252")

class OfOldResult(val doc: OfDoc?, val book: OfBook?, val error: String)

// ---------- OLE compound file (the container of old Office files) ----------

class OfCfb(private val d: ByteArray) {
    private var ss = 512
    private var mss = 64
    private var cutoff = 4096L
    private var fat = IntArray(0)
    private var mini = IntArray(0)
    private var mstream = ByteArray(0)
    private val names = ArrayList<String>()
    private val types = ArrayList<Int>()
    private val starts = ArrayList<Int>()
    private val sizes = ArrayList<Long>()
    var ok = false
        private set

    init {
        try {
            parse()
        } catch (e: Exception) {
            ok = false
        }
    }

    private fun secOff(s: Int): Int {
        if (s < 0) return -1
        val off = (s.toLong() + 1L) * ss.toLong()
        if (off + ss.toLong() > d.size.toLong()) return -1
        return off.toInt()
    }

    private fun parse() {
        if (d.size < 512) return
        if (g8(d, 0) != 0xD0 || g8(d, 1) != 0xCF || g8(d, 2) != 0x11 || g8(d, 3) != 0xE0) return
        val sh = g16(d, 0x1E)
        if (sh < 7 || sh > 16) return
        ss = 1 shl sh
        val msh = g16(d, 0x20)
        if (msh < 2 || msh > 12) return
        mss = 1 shl msh
        val nfat = g32(d, 0x2C)
        val dirStart = g32(d, 0x30)
        cutoff = g32(d, 0x38).toLong() and 0xFFFFFFFFL
        val miniStart = g32(d, 0x3C)
        val difatStart = g32(d, 0x44)
        val ndifat = g32(d, 0x48)
        val ids = ArrayList<Int>()
        for (i in 0 until 109) ids.add(g32(d, 0x4C + 4 * i))
        var s = difatStart
        var n = 0
        val per = ss / 4 - 1
        while (s >= 0 && n < ndifat && n < 4096) {
            val off = secOff(s)
            if (off < 0) break
            for (i in 0 until per) ids.add(g32(d, off + 4 * i))
            s = g32(d, off + 4 * per)
            n++
        }
        val per2 = ss / 4
        val use = min(max(nfat, 0), min(ids.size, 20000))
        val f = IntArray(use * per2)
        java.util.Arrays.fill(f, -1)
        for (k in 0 until use) {
            val off = secOff(ids[k])
            if (off < 0) continue
            for (i in 0 until per2) f[k * per2 + i] = g32(d, off + 4 * i)
        }
        fat = f
        for (sid in chain(dirStart)) {
            val off = secOff(sid)
            if (off < 0) continue
            for (k in 0 until ss / 128) {
                val e = off + 128 * k
                val nl = g16(d, e + 64)
                var name = ""
                if (nl in 2..64) name = String(d, e, nl - 2, Charsets.UTF_16LE)
                names.add(name)
                types.add(g8(d, e + 66))
                starts.add(g32(d, e + 116))
                sizes.add(g32(d, e + 120).toLong() and 0xFFFFFFFFL)
            }
        }
        if (names.isEmpty()) return
        val mc = chain(miniStart)
        val mf = IntArray(mc.size * per2)
        java.util.Arrays.fill(mf, -1)
        for (k in mc.indices) {
            val off = secOff(mc[k])
            if (off < 0) continue
            for (i in 0 until per2) mf[k * per2 + i] = g32(d, off + 4 * i)
        }
        mini = mf
        mstream = readBig(starts[0], sizes[0])
        ok = true
    }

    private fun chain(start: Int): ArrayList<Int> {
        val out = ArrayList<Int>()
        var s = start
        var g = 0
        while (s >= 0 && s < fat.size && g <= fat.size) {
            out.add(s)
            s = fat[s]
            g++
        }
        return out
    }

    private fun readBig(start: Int, size: Long): ByteArray {
        val want = min(size, d.size.toLong()).toInt()
        val out = ByteArray(want)
        var pos = 0
        for (sid in chain(start)) {
            if (pos >= want) break
            val off = secOff(sid)
            if (off < 0) break
            val n = min(ss, want - pos)
            System.arraycopy(d, off, out, pos, n)
            pos += n
        }
        return if (pos == want) out else out.copyOf(pos)
    }

    private fun readMini(start: Int, size: Long): ByteArray {
        val want = min(size, mstream.size.toLong()).toInt()
        val out = ByteArray(want)
        var pos = 0
        var s = start
        var g = 0
        while (s >= 0 && s < mini.size && pos < want && g <= mini.size) {
            val off = s * mss
            val n = min(min(mss, want - pos), mstream.size - off)
            if (n <= 0) break
            System.arraycopy(mstream, off, out, pos, n)
            pos += n
            s = mini[s]
            g++
        }
        return if (pos == want) out else out.copyOf(pos)
    }

    fun has(name: String): Boolean {
        for (i in names.indices) if (names[i] == name) return true
        return false
    }

    fun stream(name: String): ByteArray? {
        for (i in names.indices) {
            if (types[i] == 2 && names[i] == name) {
                val sz = sizes[i]
                return if (sz < cutoff) readMini(starts[i], sz) else readBig(starts[i], sz)
            }
        }
        return null
    }
}

// ---------- number and date formats (used by .xlsx and .xls) ----------

object OfFmt {
    private val DAYS = arrayOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    private val MONTHS = arrayOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )

    fun builtin(id: Int): String? = when (id) {
        0 -> "General"
        1 -> "0"
        2 -> "0.00"
        3 -> "#,##0"
        4 -> "#,##0.00"
        9 -> "0%"
        10 -> "0.00%"
        37, 38 -> "#,##0"
        39, 40 -> "#,##0.00"
        else -> null
    }

    fun isDateId(id: Int): Boolean = (id in 14..22) || (id in 27..36) || (id in 45..47) || (id in 50..58)

    fun isDateCode(code: String): Boolean {
        val sb = StringBuilder()
        var i = 0
        while (i < code.length) {
            val ch = code[i]
            if (ch == '"') {
                i++
                while (i < code.length && code[i] != '"') i++
            } else if (ch == '[') {
                while (i < code.length && code[i] != ']') i++
            } else if (ch == '\\' || ch == '_' || ch == '*') {
                i++
            } else {
                sb.append(ch)
            }
            i++
        }
        val c = sb.toString().lowercase()
        if (c.startsWith("general")) return false
        return c.contains("d") || c.contains("y") || (c.contains("m") && !c.contains("0") && !c.contains("#")) || c.contains("h")
    }

    fun general(v: Double): String {
        if (v == Math.floor(v) && Math.abs(v) < 1e15) return v.toLong().toString()
        return try {
            java.math.BigDecimal(v).round(java.math.MathContext(12)).stripTrailingZeros().toPlainString()
        } catch (e: Exception) {
            v.toString()
        }
    }

    // code: the custom format code, or null for a built in id.
    fun text(v: Double, code: String?, id: Int, date1904: Boolean): String {
        if (v.isNaN() || v.isInfinite()) return "#NUM!"
        val isDate = if (code != null) isDateCode(code) else isDateId(id)
        if (isDate) return date(v, code ?: "", date1904)
        val c = code ?: builtin(id)
        if (c == null || c.isEmpty() || c.startsWith("General", true)) return general(v)
        return try {
            number(v, c)
        } catch (e: Exception) {
            general(v)
        }
    }

    private fun sections(code: String): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        var inQ = false
        for (ch in code) {
            if (ch == '"') inQ = !inQ
            if (ch == ';' && !inQ) {
                out.add(sb.toString())
                sb.setLength(0)
            } else {
                sb.append(ch)
            }
        }
        out.add(sb.toString())
        return out
    }

    private fun lit(s: String): String {
        val sb = StringBuilder()
        var i = 0
        var inQ = false
        while (i < s.length) {
            val ch = s[i]
            if (ch == '"') {
                inQ = !inQ
            } else if (inQ) {
                sb.append(ch)
            } else if (ch == '\\') {
                i++
                if (i < s.length) sb.append(s[i])
            } else if (ch == '[') {
                val e = s.indexOf(']', i)
                val inner = if (e > i) s.substring(i + 1, e) else ""
                if (inner.startsWith("$")) {
                    val dash = inner.indexOf('-')
                    sb.append(if (dash > 1) inner.substring(1, dash) else inner.substring(1))
                }
                i = if (e > i) e else s.length
            } else if (ch == '_') {
                sb.append(' ')
                i++
            } else if (ch == '*') {
                i++
            } else if (ch != '?' && ch != '#') {
                sb.append(ch)
            }
            i++
        }
        return sb.toString()
    }

    private fun number(v0: Double, codeIn: String): String {
        var v = v0
        val secs = sections(codeIn)
        var code = secs[0]
        if (v < 0.0 && secs.size > 1) {
            code = secs[1]
            v = -v
        }
        var first = -1
        var last = -1
        var inQ = false
        var i = 0
        while (i < code.length) {
            val ch = code[i]
            if (ch == '"') {
                inQ = !inQ
            } else if (!inQ && ch == '\\') {
                i++
            } else if (!inQ && ch == '[') {
                while (i < code.length && code[i] != ']') i++
            } else if (!inQ && (ch == '0' || ch == '#' || ch == '?')) {
                if (first < 0) first = i
                last = i
            }
            i++
        }
        if (first < 0) return general(v0)
        val core = code.substring(first, last + 1)
        if (core.contains('/') || code.contains("E+", true) || code.contains("E-", true)) return general(v0)
        var decimals = 0
        val dot = core.indexOf('.')
        if (dot >= 0) {
            for (k in dot + 1 until core.length) {
                val ch = core[k]
                if (ch == '0' || ch == '#' || ch == '?') decimals++
            }
        }
        val thousands = core.contains(',')
        val percent = code.indexOf('%') >= 0
        val value = if (percent) v * 100.0 else v
        val fmt = (if (thousands) "%," else "%") + "." + decimals + "f"
        val num = String.format(java.util.Locale.US, fmt, value)
        return lit(code.substring(0, first)) + num + lit(code.substring(last + 1))
    }

    private class Tk(val t: Char, val n: Int, val s: String)

    fun date(v: Double, code: String, date1904: Boolean): String {
        try {
            val cal = java.util.GregorianCalendar(java.util.TimeZone.getTimeZone("UTC"))
            cal.clear()
            if (date1904) cal.set(1904, 0, 1) else cal.set(1899, 11, 30)
            var days = Math.floor(v).toInt()
            var secs = Math.round((v - Math.floor(v)) * 86400.0).toInt()
            if (secs >= 86400) {
                secs -= 86400
                days += 1
            }
            cal.add(java.util.Calendar.DAY_OF_MONTH, days)
            val y = cal.get(java.util.Calendar.YEAR)
            val mo = cal.get(java.util.Calendar.MONTH) + 1
            val d = cal.get(java.util.Calendar.DAY_OF_MONTH)
            val wd = cal.get(java.util.Calendar.DAY_OF_WEEK) - 1
            val hh = secs / 3600
            val mi = (secs / 60) % 60
            val ss = secs % 60
            val first = sections(code)[0]
            val toks = ArrayList<Tk>()
            var ampm = false
            var i = 0
            while (i < first.length) {
                val ch = first[i]
                val lc = ch.lowercaseChar()
                if (ch == '"') {
                    val e = first.indexOf('"', i + 1)
                    val end = if (e < 0) first.length else e
                    toks.add(Tk('L', 0, first.substring(i + 1, end)))
                    i = end + 1
                } else if (ch == '\\') {
                    if (i + 1 < first.length) toks.add(Tk('L', 0, first.substring(i + 1, i + 2)))
                    i += 2
                } else if (ch == '[') {
                    val e = first.indexOf(']', i)
                    i = if (e < 0) first.length else e + 1
                } else if (ch == '_') {
                    toks.add(Tk('L', 0, " "))
                    i += 2
                } else if (ch == '*') {
                    i += 2
                } else if (lc == 'y' || lc == 'm' || lc == 'd' || lc == 'h' || lc == 's') {
                    var j = i
                    while (j < first.length && first[j].lowercaseChar() == lc) j++
                    toks.add(Tk(lc, j - i, ""))
                    i = j
                } else if (first.regionMatches(i, "AM/PM", 0, 5, true)) {
                    ampm = true
                    toks.add(Tk('A', 5, ""))
                    i += 5
                } else if (first.regionMatches(i, "A/P", 0, 3, true)) {
                    ampm = true
                    toks.add(Tk('A', 3, ""))
                    i += 3
                } else {
                    toks.add(Tk('L', 0, ch.toString()))
                    i++
                }
            }
            if (toks.none { it.t != 'L' }) {
                var s = String.format(java.util.Locale.US, "%04d-%02d-%02d", y, mo, d)
                if (secs > 0) s += String.format(java.util.Locale.US, " %02d:%02d", hh, mi)
                return s
            }
            val sb = StringBuilder()
            for (k in toks.indices) {
                val t = toks[k]
                when (t.t) {
                    'L' -> sb.append(t.s)
                    'y' -> sb.append(if (t.n >= 3) String.format(java.util.Locale.US, "%04d", y) else String.format(java.util.Locale.US, "%02d", y % 100))
                    'd' -> sb.append(
                        when {
                            t.n == 1 -> d.toString()
                            t.n == 2 -> String.format(java.util.Locale.US, "%02d", d)
                            t.n == 3 -> DAYS[wd].substring(0, 3)
                            else -> DAYS[wd]
                        }
                    )
                    'h' -> {
                        val h = if (ampm) (if (hh % 12 == 0) 12 else hh % 12) else hh
                        sb.append(if (t.n >= 2) String.format(java.util.Locale.US, "%02d", h) else h.toString())
                    }
                    's' -> sb.append(if (t.n >= 2) String.format(java.util.Locale.US, "%02d", ss) else ss.toString())
                    'A' -> sb.append(if (t.n == 5) (if (hh < 12) "AM" else "PM") else (if (hh < 12) "A" else "P"))
                    'm' -> {
                        var isMin = false
                        var b = k - 1
                        while (b >= 0 && toks[b].t == 'L') b--
                        if (b >= 0 && toks[b].t == 'h') isMin = true
                        var a = k + 1
                        while (a < toks.size && toks[a].t == 'L') a++
                        if (a < toks.size && toks[a].t == 's') isMin = true
                        if (isMin) {
                            sb.append(if (t.n >= 2) String.format(java.util.Locale.US, "%02d", mi) else mi.toString())
                        } else {
                            sb.append(
                                when {
                                    t.n == 1 -> mo.toString()
                                    t.n == 2 -> String.format(java.util.Locale.US, "%02d", mo)
                                    t.n == 3 -> MONTHS[mo - 1].substring(0, 3)
                                    t.n == 4 -> MONTHS[mo - 1]
                                    else -> MONTHS[mo - 1].substring(0, 1)
                                }
                            )
                        }
                    }
                }
            }
            return sb.toString()
        } catch (e: Exception) {
            return general(v)
        }
    }
}

// ---------- old Word (.doc) ----------

private class DProp {
    var b = false
    var i = false
    var u = false
    var sz = 0f
    var ico = 0
    var rgb = 0
    var hasRgb = false
    var inTable = false
    var ttp = false
    var jc = 0
    var tdef: ByteArray? = null
}

private class DRun(val a: Int, val b: Int, val p: DProp)

private class DRuns(list: List<DRun>) {
    val runs: List<DRun> = list.sortedBy { it.a }
    val starts = IntArray(runs.size)

    init {
        for (i in runs.indices) starts[i] = runs[i].a
    }

    fun find(fc: Int): DProp? {
        var lo = 0
        var hi = runs.size - 1
        var best = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (starts[mid] <= fc) {
                best = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        if (best < 0) return null
        val r = runs[best]
        return if (fc >= r.a && fc < r.b) r.p else null
    }
}

object OfOldDoc {
    private fun icoColor(ico: Int): Int = when (ico) {
        2 -> ofRgb(0, 0, 255)
        3 -> ofRgb(0, 200, 200)
        4 -> ofRgb(0, 160, 0)
        5 -> ofRgb(255, 0, 255)
        6 -> ofRgb(255, 0, 0)
        7 -> ofRgb(230, 200, 0)
        8 -> ofRgb(255, 255, 255)
        9 -> ofRgb(0, 0, 128)
        10 -> ofRgb(0, 128, 128)
        11 -> ofRgb(0, 128, 0)
        12 -> ofRgb(128, 0, 128)
        13 -> ofRgb(128, 0, 0)
        14 -> ofRgb(128, 128, 0)
        15 -> ofRgb(128, 128, 128)
        16 -> ofRgb(192, 192, 192)
        else -> 0
    }

    private fun applySprm(op: Int, b: ByteArray, p: Int, sz: Int, pr: DProp) {
        val v = g8(b, p)
        when (op) {
            0x2416 -> pr.inTable = v == 1
            0x2417 -> pr.ttp = v == 1
            0x2461, 0x2403 -> pr.jc = v
            0x0835 -> pr.b = v == 1 || v == 0x81
            0x0836 -> pr.i = v == 1 || v == 0x81
            0x4A43 -> pr.sz = g16(b, p) / 2f
            0x2A3E -> pr.u = v != 0
            0x2A42 -> pr.ico = v
            0x6870 -> if (sz >= 3) {
                pr.rgb = ofRgb(g8(b, p), g8(b, p + 1), g8(b, p + 2))
                pr.hasRgb = true
            }
            0xD608 -> pr.tdef = b.copyOfRange(p, min(b.size, p + sz))
        }
    }

    private fun grpprl(b: ByteArray, start: Int, end: Int, pr: DProp) {
        var p = start
        while (p + 2 <= end) {
            val op = g16(b, p)
            p += 2
            val spra = op shr 13
            var sz = when (spra) {
                0, 1 -> 1
                2, 4, 5 -> 2
                3 -> 4
                7 -> 3
                else -> -1
            }
            if (sz < 0) {
                sz = if (op == 0xD608) g16(b, p) + 1 else g8(b, p) + 1
            }
            if (sz <= 0 || p + sz > end) break
            applySprm(op, b, p, sz, pr)
            p += sz
        }
    }

    private fun readRuns(w: ByteArray, t: ByteArray, fc: Int, lcb: Int, isPap: Boolean): DRuns {
        val list = ArrayList<DRun>()
        if (lcb < 8 || fc < 0 || fc.toLong() + lcb.toLong() > t.size.toLong()) return DRuns(list)
        val n = (lcb - 4) / 8
        for (k in 0 until n) {
            val pn = g32(t, fc + 4 * (n + 1) + 4 * k) and 0x3FFFFF
            val baseL = pn.toLong() * 512L
            if (baseL + 512L > w.size.toLong()) continue
            val base = baseL.toInt()
            val crun = g8(w, base + 511)
            for (i in 0 until crun) {
                val a = g32(w, base + 4 * i)
                val bEnd = g32(w, base + 4 * (i + 1))
                val bo = if (isPap) g8(w, base + 4 * (crun + 1) + 13 * i) else g8(w, base + 4 * (crun + 1) + i)
                val pr = DProp()
                if (bo != 0) {
                    var p = base + bo * 2
                    if (isPap) {
                        var cb = g8(w, p)
                        p += 1
                        val size: Int
                        if (cb == 0) {
                            cb = g8(w, p)
                            p += 1
                            size = cb * 2
                        } else {
                            size = cb * 2 - 1
                        }
                        if (size >= 2) grpprl(w, p + 2, min(w.size, p + size), pr)
                    } else {
                        val cb = g8(w, p)
                        p += 1
                        grpprl(w, p, min(w.size, p + cb), pr)
                    }
                }
                list.add(DRun(a, bEnd, pr))
            }
        }
        return DRuns(list)
    }

    fun read(cf: OfCfb): OfOldResult {
        val w = cf.stream("WordDocument") ?: return OfOldResult(null, null, "unsupported")
        if (w.size < 0x200 || g16(w, 0) != 0xA5EC) return OfOldResult(null, null, "unsupported")
        val flags = g16(w, 0x0A)
        if ((flags and 0x100) != 0) return OfOldResult(null, null, "locked")
        val nfib = g16(w, 2)
        if (nfib < 0xC1) return readSimple(w)
        val t = cf.stream(if ((flags and 0x200) != 0) "1Table" else "0Table") ?: ByteArray(0)
        val csw = g16(w, 32)
        val cslwOff = 34 + csw * 2
        val cslw = g16(w, cslwOff)
        val lw = cslwOff + 2
        val cbOff = lw + cslw * 4
        val ncb = g16(w, cbOff)
        val pairs = cbOff + 2
        if (ncb <= 33) return OfOldResult(null, null, "broken")
        val ccpText = g32(w, lw + 12)
        val fcClx = g32(w, pairs + 8 * 33)
        val lcbClx = g32(w, pairs + 8 * 33 + 4)
        if (lcbClx <= 0 || fcClx < 0 || fcClx.toLong() + lcbClx.toLong() > t.size.toLong()) return OfOldResult(null, null, "broken")
        var pos = fcClx
        val clxEnd = fcClx + lcbClx
        var plcOff = -1
        var plcLen = 0
        while (pos < clxEnd) {
            val b0 = g8(t, pos)
            if (b0 == 1) {
                pos += 3 + g16(t, pos + 1)
            } else if (b0 == 2) {
                plcLen = g32(t, pos + 1)
                plcOff = pos + 5
                break
            } else {
                return OfOldResult(null, null, "broken")
            }
        }
        if (plcOff < 0 || plcLen < 16 || plcOff.toLong() + plcLen.toLong() > t.size.toLong()) return OfOldResult(null, null, "broken")
        val np = (plcLen - 4) / 12
        val pcs = IntArray(np)
        val pce = IntArray(np)
        val poff = IntArray(np)
        val pcomp = BooleanArray(np)
        val full = StringBuilder()
        for (i in 0 until np) {
            pcs[i] = g32(t, plcOff + 4 * i)
            pce[i] = g32(t, plcOff + 4 * (i + 1))
            val fc = g32(t, plcOff + 4 * (np + 1) + 8 * i + 2)
            val comp = (fc and 0x40000000) != 0
            var off = fc and 0x3FFFFFFF
            if (comp) off /= 2
            poff[i] = off
            pcomp[i] = comp
            if (pce[i] < pcs[i] || pce[i] - pcs[i] > w.size) return OfOldResult(null, null, "broken")
            val cnt = pce[i] - pcs[i]
            val per = if (comp) 1 else 2
            val avail = if (off < 0 || off > w.size) 0 else min(cnt, (w.size - off) / per)
            if (avail > 0) {
                full.append(
                    if (comp) String(w, off, avail, CP1252) else String(w, off, avail * 2, Charsets.UTF_16LE)
                )
            }
            for (z in avail until cnt) full.append('\u0001')
        }
        val text: String = if (ccpText in 1..full.length) full.substring(0, ccpText) else full.toString()
        val chp = readRuns(w, t, g32(w, pairs + 8 * 12), g32(w, pairs + 8 * 12 + 4), false)
        val pap = readRuns(w, t, g32(w, pairs + 8 * 13), g32(w, pairs + 8 * 13 + 4), true)

        fun cpToFc(cp: Int): Int {
            var lo = 0
            var hi = np - 1
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                if (cp < pcs[mid]) {
                    hi = mid - 1
                } else if (cp >= pce[mid]) {
                    lo = mid + 1
                } else {
                    return poff[mid] + (cp - pcs[mid]) * (if (pcomp[mid]) 1 else 2)
                }
            }
            return -1
        }

        val len = text.length
        val keep = BooleanArray(len)
        val stack = ArrayList<Int>()
        var insideInstr = 0
        for (i in 0 until len) {
            val o = text[i].code
            keep[i] = true
            if (o == 0x13) {
                stack.add(0)
                insideInstr++
                keep[i] = false
            } else if (o == 0x14) {
                if (stack.isNotEmpty() && stack[stack.size - 1] == 0) {
                    stack[stack.size - 1] = 1
                    insideInstr--
                }
                keep[i] = false
            } else if (o == 0x15) {
                if (stack.isNotEmpty()) {
                    if (stack[stack.size - 1] == 0) insideInstr--
                    stack.removeAt(stack.size - 1)
                }
                keep[i] = false
            } else if (insideInstr > 0) {
                keep[i] = false
            }
            if (o == 0x01 || o == 0x08 || o == 0x1E || o == 0x1F || o == 0x02 || o == 0x03 || o == 0x04 || o == 0x05 || o == 0x0E) keep[i] = false
        }

        val emptyProp = DProp()
        fun runsOf(a: Int, b: Int): ArrayList<OfRun> {
            val runs = ArrayList<OfRun>()
            val sb = StringBuilder()
            var cur: DProp? = null
            fun flush() {
                val c = cur
                if (c != null && sb.isNotEmpty()) {
                    val color = if (c.hasRgb) c.rgb else icoColor(c.ico)
                    runs.add(OfRun(sb.toString(), c.b, c.i, c.u, false, c.sz, color))
                }
                sb.setLength(0)
            }
            for (cp in a until b) {
                if (!keep[cp]) continue
                var ch = text[cp]
                val o = ch.code
                if (o == 0x0B) {
                    ch = '\n'
                } else if (o == 0x09) {
                    ch = '\t'
                } else if (o < 32) {
                    continue
                }
                val fc = cpToFc(cp)
                val pr = (if (fc >= 0) chp.find(fc) else null) ?: emptyProp
                if (cur !== pr) {
                    flush()
                    cur = pr
                }
                sb.append(ch)
            }
            flush()
            return runs
        }

        val blocks = ArrayList<OfBlock>()
        var tRows: ArrayList<List<OfCell>>? = null
        var tCenters = ArrayList<IntArray?>()
        var rowCells = ArrayList<OfCell>()
        var cellParas = ArrayList<OfPara>()
        var pendingBreak = false

        fun mkCell(ps: List<OfPara>): OfCell {
            var any = false
            var allLight = true
            for (pp in ps) {
                for (rn in pp.runs) {
                    if (rn.text.isNotBlank()) {
                        any = true
                        if (rn.color == 0 || ofLumRgb(rn.color) < 0.8f) allLight = false
                    }
                }
            }
            return OfCell(ps, 1, if (any && allLight) ofRgb(60, 72, 96) else 0)
        }

        fun flushTable() {
            val rows = tRows ?: return
            if (cellParas.isNotEmpty()) {
                rowCells.add(mkCell(cellParas))
                cellParas = ArrayList()
            }
            if (rowCells.isNotEmpty()) {
                rows.add(rowCells)
                tCenters.add(null)
                rowCells = ArrayList()
            }
            if (rows.isNotEmpty()) {
                // build one grid from every row's column edges, so merged and uneven rows line up
                val edges = ArrayList<Int>()
                for (c in tCenters) if (c != null) for (v in c) edges.add(v)
                edges.sort()
                val grid = ArrayList<Int>()
                for (v in edges) if (grid.isEmpty() || v - grid[grid.size - 1] > 30) grid.add(v)
                fun nearest(v: Int): Int {
                    var best = 0
                    var bd = Int.MAX_VALUE
                    for (k in grid.indices) {
                        val dd = Math.abs(grid[k] - v)
                        if (dd < bd) {
                            bd = dd
                            best = k
                        }
                    }
                    return best
                }
                val outRows = ArrayList<List<OfCell>>()
                val useGrid = grid.size in 2..200
                for (r in rows.indices) {
                    val cs = tCenters[r]
                    val row = rows[r]
                    if (cs != null && useGrid && cs.size == row.size + 1) {
                        val nr = ArrayList<OfCell>()
                        for (k in row.indices) {
                            val gl = nearest(cs[k])
                            val gr = nearest(cs[k + 1])
                            nr.add(OfCell(row[k].paras, max(1, gr - gl), row[k].fill))
                        }
                        outRows.add(nr)
                    } else {
                        outRows.add(row)
                    }
                }
                val widths = ArrayList<Float>()
                if (useGrid) {
                    for (k in 0 until grid.size - 1) widths.add((grid[k + 1] - grid[k]) / 20f)
                }
                blocks.add(OfTable(outRows, widths))
            }
            tRows = null
            tCenters = ArrayList()
        }

        fun handle(a: Int, b: Int, mark: Char) {
            val mcp = if (mark != '\u0000') b else b - 1
            val fc = if (mcp >= 0) cpToFc(mcp) else -1
            val pp = if (fc >= 0) pap.find(fc) else null
            val inT = pp != null && pp.inTable
            val jc = if (pp != null) pp.jc else 0
            val k = text.indexOf('\u000C', a)
            val hasBreak = k in a until b
            val para = OfPara(runsOf(a, b), 0, if (jc == 1) 1 else if (jc == 2) 2 else 0, null, 0f, pendingBreak)
            if (inT) {
                if (tRows == null) {
                    tRows = ArrayList()
                    tCenters = ArrayList()
                    rowCells = ArrayList()
                    cellParas = ArrayList()
                }
                val rows = tRows
                if (mark == '\u0007' && pp != null && pp.ttp) {
                    if (cellParas.isNotEmpty()) {
                        rowCells.add(mkCell(cellParas))
                        cellParas = ArrayList()
                    }
                    var cs: IntArray? = null
                    val td = pp.tdef
                    if (td != null && td.size > 3) {
                        val n = min(g8(td, 2), 63)
                        val lst = ArrayList<Int>()
                        for (q in 0..n) {
                            val o = 3 + 2 * q
                            if (o + 2 <= td.size) lst.add(g16s(td, o))
                        }
                        cs = lst.toIntArray()
                    }
                    rows!!.add(rowCells)
                    tCenters.add(cs)
                    rowCells = ArrayList()
                } else {
                    cellParas.add(para)
                    if (mark == '\u0007') {
                        rowCells.add(mkCell(cellParas))
                        cellParas = ArrayList()
                    }
                }
                pendingBreak = false
            } else {
                flushTable()
                blocks.add(para)
                pendingBreak = false
            }
            if (hasBreak) pendingBreak = true
        }

        var s = 0
        for (i in 0 until len) {
            val ch = text[i]
            if (ch == '\r' || ch == '\u0007') {
                handle(s, i, ch)
                s = i + 1
            }
        }
        if (s < len) handle(s, len, '\u0000')
        flushTable()
        if (blocks.isEmpty()) blocks.add(OfPara(ArrayList(), 0, 0, null, 0f, false))
        return OfOldResult(OfDoc(blocks), null, "")
    }

    // Word 6 and Word 95 files: plain text only.
    private fun readSimple(w: ByteArray): OfOldResult {
        val a = g32(w, 0x18)
        val b = g32(w, 0x1C)
        if (a < 0 || b <= a || b > w.size) return OfOldResult(null, null, "broken")
        val s = String(w, a, b - a, CP1252)
        val blocks = ArrayList<OfBlock>()
        for (line in s.split('\r')) {
            val clean = line.filter { it.code >= 32 || it == '\t' }
            val runs = ArrayList<OfRun>()
            if (clean.isNotEmpty()) runs.add(OfRun(clean, false, false, false, false, 0f, 0))
            blocks.add(OfPara(runs, 0, 0, null, 0f, false))
        }
        return OfOldResult(OfDoc(blocks), null, "")
    }
}

// ---------- old Excel (.xls) ----------

private class OfEof : Exception()

private class OfChunks(private val c: List<ByteArray>) {
    private var i = 0
    private var p = 0

    private fun settle() {
        while (i < c.size && p >= c[i].size) {
            i++
            p = 0
        }
        if (i >= c.size) throw OfEof()
    }

    fun u8(): Int {
        settle()
        val v = c[i][p].toInt() and 255
        p++
        return v
    }

    fun u16(): Int {
        val a = u8()
        return a or (u8() shl 8)
    }

    fun u32(): Int {
        val a = u16()
        return a or (u16() shl 16)
    }

    fun skip(n0: Int) {
        var n = n0
        while (n > 0) {
            settle()
            val k = min(n, c[i].size - p)
            p += k
            n -= k
        }
    }

    // reads cch characters; when the text runs over into the next CONTINUE piece, that piece starts with a flag byte
    fun chars(cch: Int, highIn: Boolean): String {
        var high = highIn
        val sb = StringBuilder()
        var remaining = cch
        while (remaining > 0) {
            if (i >= c.size) throw OfEof()
            if (p >= c[i].size) {
                i++
                p = 0
                while (i < c.size && c[i].isEmpty()) i++
                if (i >= c.size) throw OfEof()
                high = (c[i][0].toInt() and 1) != 0
                p = 1
                continue
            }
            val w = if (high) 2 else 1
            val n = min(remaining, (c[i].size - p) / w)
            if (n == 0) {
                p = c[i].size
                continue
            }
            sb.append(String(c[i], p, n * w, if (high) Charsets.UTF_16LE else CP1252))
            p += n * w
            remaining -= n
        }
        return sb.toString()
    }
}

private class XfRec(val font: Int, val fmt: Int, val halign: Int, val fls: Int, val fore: Int, val back: Int)

private class FontRec(val h: Float, val ital: Boolean, val col: Int, val bold: Boolean)

private class RawCell(val s: String?, val num: Double, val xf: Int)

object OfOldXls {
    private val PAL = intArrayOf(
        0x000000, 0xFFFFFF, 0xFF0000, 0x00FF00, 0x0000FF, 0xFFFF00, 0xFF00FF, 0x00FFFF,
        0x800000, 0x008000, 0x000080, 0x808000, 0x800080, 0x008080, 0xC0C0C0, 0x808080,
        0x9999FF, 0x993366, 0xFFFFCC, 0xCCFFFF, 0x660066, 0xFF8080, 0x0066CC, 0xCCCCFF,
        0x000080, 0xFF00FF, 0xFFFF00, 0x00FFFF, 0x800080, 0x800000, 0x008080, 0x0000FF,
        0x00CCFF, 0xCCFFFF, 0xCCFFCC, 0xFFFF99, 0x99CCFF, 0xFF99CC, 0xCC99FF, 0xFFCC99,
        0x3366FF, 0x33CCCC, 0x99CC00, 0xFFCC00, 0xFF9900, 0xFF6600, 0x666699, 0x969696,
        0x003366, 0x339966, 0x003300, 0x333300, 0x993300, 0x993366, 0x333399, 0x333333
    )

    // the default Excel colour palette, as opaque colours (0 when the index is not a real colour)
    internal fun defaultColor(icv: Int): Int {
        if (icv < 0 || icv > 63) return 0
        val src = if (icv < 8) icv else icv - 8
        return if (src < PAL.size) (255 shl 24) or PAL[src] else 0
    }

    private fun rkVal(rk: Int): Double {
        var v: Double
        if ((rk and 2) != 0) {
            v = (rk shr 2).toDouble()
        } else {
            v = java.lang.Double.longBitsToDouble((rk.toLong() and 0xFFFFFFFCL) shl 32)
        }
        if ((rk and 1) != 0) v /= 100.0
        return v
    }

    private fun f64(b: ByteArray, o: Int): Double {
        if (o < 0 || o + 8 > b.size) return 0.0
        var bits = 0L
        for (k in 7 downTo 0) bits = (bits shl 8) or (b[o + k].toLong() and 255L)
        return java.lang.Double.longBitsToDouble(bits)
    }

    private fun xlUni(b: ByteArray, p: Int): String {
        val cch = g16(b, p)
        val fl = g8(b, p + 2)
        var q = p + 3
        if ((fl and 8) != 0) q += 2
        if ((fl and 4) != 0) q += 4
        if (q > b.size) return ""
        return if ((fl and 1) != 0) {
            val e = min(b.size, q + 2 * cch)
            String(b, q, max(0, e - q), Charsets.UTF_16LE)
        } else {
            val e = min(b.size, q + cch)
            String(b, q, max(0, e - q), CP1252)
        }
    }

    private fun readSst(chunks: List<ByteArray>): ArrayList<String> {
        val out = ArrayList<String>()
        try {
            val cu = OfChunks(chunks)
            cu.u32()
            val n = min(cu.u32(), 400000)
            for (k in 0 until n) {
                val cch = cu.u16()
                val fl = cu.u8()
                val high = (fl and 1) != 0
                val ext = (fl and 4) != 0
                val rich = (fl and 8) != 0
                val crun = if (rich) cu.u16() else 0
                val cbext = if (ext) cu.u32() else 0
                val s = if (cch > 0) cu.chars(cch, high) else ""
                if (crun > 0) cu.skip(4 * crun)
                if (cbext > 0) cu.skip(cbext)
                out.add(s)
            }
        } catch (e: OfEof) {
        }
        return out
    }

    fun read(cf: OfCfb): OfOldResult {
        val wb = cf.stream("Workbook") ?: cf.stream("Book") ?: return OfOldResult(null, null, "unsupported")
        val n = wb.size
        var cnt = 0
        var pos = 0
        while (pos + 4 <= n) {
            val ln = g16(wb, pos + 2)
            if (pos + 4 + ln > n) break
            cnt++
            pos += 4 + ln
        }
        val rid = IntArray(cnt)
        val roff = IntArray(cnt)
        val rlen = IntArray(cnt)
        val rpos = IntArray(cnt)
        pos = 0
        for (k in 0 until cnt) {
            rid[k] = g16(wb, pos)
            rlen[k] = g16(wb, pos + 2)
            roff[k] = pos + 4
            rpos[k] = pos
            pos += 4 + rlen[k]
        }
        if (cnt == 0 || rid[0] != 0x0809) return OfOldResult(null, null, "unsupported")
        val biff8 = g16(wb, roff[0]) >= 0x0600
        val fonts = ArrayList<FontRec>()
        val xfs = ArrayList<XfRec>()
        val fmts = HashMap<Int, String>()
        val pal = IntArray(64)
        for (k in 0 until 64) {
            val src = if (k < 8) k else k - 8
            pal[k] = (255 shl 24) or (if (src < PAL.size) PAL[src] else 0)
        }
        var sst = ArrayList<String>()
        val sheetName = ArrayList<String>()
        val sheetPos = ArrayList<Int>()
        val sheetState = ArrayList<Int>()
        val sheetType = ArrayList<Int>()
        var date1904 = false
        var i = 0
        while (i < cnt) {
            val id = rid[i]
            val off = roff[i]
            val ln = rlen[i]
            if (id == 0x002F) return OfOldResult(null, null, "locked")
            if (id == 0x0022) {
                date1904 = g16(wb, off) == 1
            } else if (id == 0x0031) {
                fonts.add(FontRec(g16(wb, off) / 20f, (g16(wb, off + 2) and 2) != 0, g16(wb, off + 4), g16(wb, off + 6) >= 700))
            } else if (id == 0x041E) {
                fmts[g16(wb, off)] = if (biff8) xlUni(wb, off + 2) else String(wb, off + 3, min(g8(wb, off + 2), max(0, n - off - 3)), CP1252)
            } else if (id == 0x0092) {
                val c = g16(wb, off)
                for (k in 0 until c) {
                    if (8 + k < 64 && 2 + 4 * k + 3 <= ln) pal[8 + k] = ofRgb(g8(wb, off + 2 + 4 * k), g8(wb, off + 3 + 4 * k), g8(wb, off + 4 + 4 * k))
                }
            } else if (id == 0x00E0) {
                var fls = 0
                var fore = 64
                var back = 65
                if (biff8 && ln >= 20) {
                    fls = (g32(wb, off + 14) ushr 26) and 0x3F
                    val w = g16(wb, off + 18)
                    fore = w and 0x7F
                    back = (w shr 7) and 0x7F
                }
                xfs.add(XfRec(g16(wb, off), g16(wb, off + 2), if (ln > 6) g8(wb, off + 6) and 7 else 0, fls, fore, back))
            } else if (id == 0x00FC) {
                val chunks = ArrayList<ByteArray>()
                chunks.add(wb.copyOfRange(off, off + ln))
                var j = i + 1
                while (j < cnt && rid[j] == 0x003C) {
                    chunks.add(wb.copyOfRange(roff[j], roff[j] + rlen[j]))
                    j++
                }
                sst = readSst(chunks)
                i = j - 1
            } else if (id == 0x0085) {
                val cch = g8(wb, off + 6)
                var nm: String
                if (biff8) {
                    val fl = g8(wb, off + 7)
                    val bytes = cch * (if ((fl and 1) != 0) 2 else 1)
                    val e = min(n, off + 8 + bytes)
                    nm = String(wb, off + 8, max(0, e - off - 8), if ((fl and 1) != 0) Charsets.UTF_16LE else CP1252)
                } else {
                    val e = min(n, off + 7 + cch)
                    nm = String(wb, off + 7, max(0, e - off - 7), CP1252)
                }
                sheetName.add(nm)
                sheetPos.add(g32(wb, off))
                sheetState.add(g8(wb, off + 4))
                sheetType.add(g8(wb, off + 5))
            } else if (id == 0x000A) {
                break
            }
            i++
        }
        val posToIdx = HashMap<Int, Int>()
        for (k in 0 until cnt) posToIdx[rpos[k]] = k

        fun fontOf(idx: Int): FontRec? {
            val k = if (idx < 4) idx else idx - 1
            return if (k >= 0 && k < fonts.size) fonts[k] else null
        }

        fun colorOf(icv: Int): Int {
            if (icv in 0..63) return if (icv == 0) 0xFF000000.toInt() else pal[icv]
            if (icv == 65) return ofRgb(255, 255, 255)
            return 0
        }

        val sheets = ArrayList<OfSheet>()
        for (si in sheetName.indices) {
            if (sheetType[si] != 0 || sheetState[si] != 0) continue
            if (sheets.size >= 30) break
            val startIdx = posToIdx[sheetPos[si]] ?: continue
            val cells = HashMap<Int, RawCell>()
            val colW = HashMap<Int, Float>()
            val merges = ArrayList<IntArray>()
            var depth = 0
            var lastF = -1
            var lastFxf = 0
            var j = startIdx
            while (j < cnt) {
                val id = rid[j]
                val off = roff[j]
                val ln = rlen[j]
                if (id == 0x0809) {
                    depth++
                } else if (id == 0x000A) {
                    depth--
                    if (depth <= 0) break
                } else if (depth == 1) {
                    if (id == 0x00FD) {
                        val k = g16(wb, off) * 256 + g16(wb, off + 2)
                        val x = g32(wb, off + 6)
                        cells[k] = RawCell(if (x >= 0 && x < sst.size) sst[x] else "", 0.0, g16(wb, off + 4))
                    } else if (id == 0x0203) {
                        cells[g16(wb, off) * 256 + g16(wb, off + 2)] = RawCell(null, f64(wb, off + 6), g16(wb, off + 4))
                    } else if (id == 0x027E) {
                        cells[g16(wb, off) * 256 + g16(wb, off + 2)] = RawCell(null, rkVal(g32(wb, off + 6)), g16(wb, off + 4))
                    } else if (id == 0x00BD) {
                        val r = g16(wb, off)
                        val c0 = g16(wb, off + 2)
                        val m = (ln - 6) / 6
                        for (q in 0 until m) {
                            cells[r * 256 + c0 + q] = RawCell(null, rkVal(g32(wb, off + 6 + 6 * q)), g16(wb, off + 4 + 6 * q))
                        }
                    } else if (id == 0x0204) {
                        val s = if (biff8) xlUni(wb, off + 6) else String(wb, off + 8, min(g16(wb, off + 6), max(0, n - off - 8)), CP1252)
                        cells[g16(wb, off) * 256 + g16(wb, off + 2)] = RawCell(s, 0.0, g16(wb, off + 4))
                    } else if (id == 0x0006) {
                        val key = g16(wb, off) * 256 + g16(wb, off + 2)
                        val xf = g16(wb, off + 4)
                        if (g8(wb, off + 12) == 0xFF && g8(wb, off + 13) == 0xFF) {
                            val t = g8(wb, off + 6)
                            if (t == 0) {
                                lastF = key
                                lastFxf = xf
                                cells[key] = RawCell("", 0.0, xf)
                            } else if (t == 1) {
                                cells[key] = RawCell(if (g8(wb, off + 8) != 0) "TRUE" else "FALSE", 0.0, xf)
                            } else if (t == 2) {
                                cells[key] = RawCell("#ERR", 0.0, xf)
                            } else {
                                cells[key] = RawCell("", 0.0, xf)
                            }
                        } else {
                            cells[key] = RawCell(null, f64(wb, off + 6), xf)
                        }
                    } else if (id == 0x0207) {
                        if (lastF >= 0) {
                            cells[lastF] = RawCell(if (biff8) xlUni(wb, off) else String(wb, off + 2, min(g16(wb, off), max(0, n - off - 2)), CP1252), 0.0, lastFxf)
                            lastF = -1
                        }
                    } else if (id == 0x0205) {
                        val key = g16(wb, off) * 256 + g16(wb, off + 2)
                        cells[key] = RawCell(if (g8(wb, off + 7) == 0) (if (g8(wb, off + 6) != 0) "TRUE" else "FALSE") else "#ERR", 0.0, g16(wb, off + 4))
                    } else if (id == 0x0201) {
                        cells[g16(wb, off) * 256 + g16(wb, off + 2)] = RawCell("", 0.0, g16(wb, off + 4))
                    } else if (id == 0x00BE) {
                        val r = g16(wb, off)
                        val c0 = g16(wb, off + 2)
                        val m = (ln - 6) / 2
                        for (q in 0 until m) cells[r * 256 + c0 + q] = RawCell("", 0.0, g16(wb, off + 4 + 2 * q))
                    } else if (id == 0x007D) {
                        val c1 = g16(wb, off)
                        val c2 = g16(wb, off + 2)
                        val w = g16(wb, off + 4) / 256f
                        for (cc in c1..min(c2, c1 + 300)) colW[cc] = w
                    } else if (id == 0x00E5) {
                        val m = g16(wb, off)
                        for (q in 0 until m) {
                            val o = off + 2 + 8 * q
                            if (o + 8 <= off + ln) merges.add(intArrayOf(g16(wb, o), g16(wb, o + 2), g16(wb, o + 4), g16(wb, o + 6)))
                        }
                    }
                }
                j++
            }
            val keys = IntArray(cells.size)
            var kc = 0
            for (kk in cells.keys) keys[kc++] = kk
            keys.sort()
            val rows = ArrayList<ArrayList<OfXCell>>()
            for (key in keys) {
                val r = key / 256
                val c = key % 256
                if (r >= 20000) break
                if (c >= 200) continue
                var gap = 0
                while (rows.size <= r && gap < 100000) {
                    rows.add(ArrayList())
                    gap++
                }
                val raw = cells[key] ?: continue
                val xf = if (raw.xf >= 0 && raw.xf < xfs.size) xfs[raw.xf] else null
                val ft = if (xf != null) fontOf(xf.font) else null
                val isNum = raw.s == null
                var text = raw.s ?: ""
                if (raw.s == null) {
                    val fid = xf?.fmt ?: 0
                    text = OfFmt.text(raw.num, fmts[fid], fid, date1904)
                }
                var fill = 0
                if (xf != null && xf.fls != 0 && biff8) {
                    val fc1 = colorOf(xf.fore)
                    val fc2 = colorOf(xf.back)
                    if (xf.fls == 1) {
                        fill = if (xf.fore == 64) 0 else fc1
                    } else if (xf.fore < 64 && xf.back < 64) {
                        // a pattern fill: show the middle of its two colours
                        val r = (((fc1 shr 16) and 255) + ((fc2 shr 16) and 255)) / 2
                        val g = (((fc1 shr 8) and 255) + ((fc2 shr 8) and 255)) / 2
                        val b = ((fc1 and 255) + (fc2 and 255)) / 2
                        fill = ofRgb(r, g, b)
                    }
                }
                val fcol = if (ft != null && ft.col in 1..63) colorOf(ft.col) else 0
                val ha = if (xf == null) 0 else when (xf.halign) {
                    1 -> 1
                    2, 6 -> 2
                    3 -> 3
                    else -> 0
                }
                val cell = OfXCell(text, ft != null && ft.bold, ft != null && ft.ital, fcol, fill, ha, if (ft != null) ft.h else 0f, isNum)
                val rl = rows[r]
                while (rl.size < c) rl.add(OF_EMPTY_CELL)
                if (rl.size == c) rl.add(cell) else rl[c] = cell
            }
            var last = rows.size
            while (last > 0) {
                var empty = true
                for (cc in rows[last - 1]) if (cc.text.isNotEmpty() || cc.fill != 0) empty = false
                if (empty) last-- else break
            }
            val outRows = ArrayList<List<OfXCell>>()
            for (r in 0 until last) outRows.add(rows[r])
            sheets.add(OfSheet(sheetName[si], outRows, colW, merges))
        }
        return OfOldResult(null, OfBook(sheets), "")
    }
}

// ---------- entry for old files ----------

object OfOld {
    fun load(data: ByteArray): OfOldResult {
        try {
            val cf = OfCfb(data)
            if (!cf.ok) return OfOldResult(null, null, "broken")
            if (cf.has("EncryptedPackage") || cf.has("EncryptionInfo")) return OfOldResult(null, null, "locked")
            if (cf.has("WordDocument")) return OfOldDoc.read(cf)
            if (cf.has("Workbook") || cf.has("Book")) return OfOldXls.read(cf)
            return OfOldResult(null, null, "unsupported")
        } catch (e: OutOfMemoryError) {
            return OfOldResult(null, null, "toobig")
        } catch (e: Throwable) { Diag.handle(e);
            return OfOldResult(null, null, "broken")
        }
    }
}
