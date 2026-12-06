package com.inkwave.app

import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** A small grey picture, values 0..255. */
class Gray(val w: Int, val h: Int, val v: IntArray)

/**
 * Finds the corners of a page in a photo. Plain Kotlin, no library, no model, works offline.
 * It looks for a bright region and for a region closed in by edges, turns each into a four sided shape and keeps the best one.
 */
object DocDetect {
    /** corners: x0,y0 ... x3,y3 as 0..1 fractions, in the order top left, top right, bottom right, bottom left. */
    class Result(val corners: FloatArray, val score: Float)

    const val MIN_SCORE = 0.40f
    const val WORK_SIDE = 192

    private class P(val x: Double, val y: Double)

    fun downsample(buf: ByteBuffer, srcW: Int, srcH: Int, rowStride: Int, pixStride: Int, maxSide: Int = WORK_SIDE): Gray {
        val f = max(1, (max(srcW, srcH) + maxSide - 1) / maxSide)
        val w = srcW / f
        val h = srcH / f
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var s = 0
            for (dy in 0 until f) for (dx in 0 until f) s += buf.get((y * f + dy) * rowStride + (x * f + dx) * pixStride).toInt() and 255
            out[y * w + x] = s / (f * f)
        }
        return Gray(w, h, out)
    }

    fun fromArgb(px: IntArray, srcW: Int, srcH: Int, maxSide: Int = WORK_SIDE): Gray {
        val f = max(1, (max(srcW, srcH) + maxSide - 1) / maxSide)
        val w = srcW / f
        val h = srcH / f
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var s = 0
            for (dy in 0 until f) for (dx in 0 until f) {
                val c = px[(y * f + dy) * srcW + (x * f + dx)]
                s += (299 * ((c shr 16) and 255) + 587 * ((c shr 8) and 255) + 114 * (c and 255)) / 1000
            }
            out[y * w + x] = s / (f * f)
        }
        return Gray(w, h, out)
    }

    fun find(img: Gray): Result? {
        val w = img.w
        val h = img.h
        if (w < 24 || h < 24) return null
        val total = w * h
        val g = blur3(blur3(img.v, w, h), w, h)
        val mag = sobel(g, w, h)
        val hist = IntArray(2200)
        for (m in mag) hist[min(m, 2199)]++
        var acc = 0
        var p85 = 0
        val want = (total * 0.85).toInt()
        for (i in hist.indices) { acc += hist[i]; if (acc >= want) { p85 = i; break } }
        val lo = max(24, p85)

        val minArea = (total * 0.12).toInt()
        val cands = ArrayList<IntArray>()
        // A: the bright region
        val th = otsu(g)
        cands.addAll(components(BooleanArray(total) { g[it] > th }, w, h, minArea))
        // B: regions closed in by edges
        val edge = BooleanArray(total) { mag[it] >= lo }
        val ed = edge.copyOf()
        for (y in 0 until h) for (x in 0 until w) if (edge[y * w + x]) {
            for (dy in -1..1) for (dx in -1..1) {
                val xx = x + dx
                val yy = y + dy
                if (xx in 0 until w && yy in 0 until h) ed[yy * w + xx] = true
            }
        }
        for (x in 0 until w) { ed[x] = true; ed[(h - 1) * w + x] = true }
        for (y in 0 until h) { ed[y * w] = true; ed[y * w + w - 1] = true }
        cands.addAll(components(BooleanArray(total) { !ed[it] }, w, h, minArea))

        var best: Result? = null
        for (c in cands) {
            val a = c.size
            if (a > total * 0.95) continue
            val hl = hull(boundary(c, w, h))
            if (hl.size < 4) continue
            var q = order(toQuad(hl))
            q = order(refine(q, hl))
            val qa = area(q)
            if (qa < total * 0.12 || qa > total * 0.92) continue
            if (!anglesOk(q)) continue
            val sol = min(1.0, a / max(1.0, qa))
            if (sol < 0.75) continue
            val sup = support(q, mag, w, h, lo)
            val score = (sqrt(qa / total) * sol * (0.4 + 0.6 * sup)).toFloat()
            if (best == null || score > best.score) {
                val cn = FloatArray(8)
                for (i in 0 until 4) {
                    cn[i * 2] = ((q[i].x + 0.5) / w).toFloat().coerceIn(0f, 1f)
                    cn[i * 2 + 1] = ((q[i].y + 0.5) / h).toFloat().coerceIn(0f, 1f)
                }
                best = Result(cn, score)
            }
        }
        val r = best ?: return null
        return if (r.score >= MIN_SCORE) r else null
    }

    private fun blur3(g: IntArray, w: Int, h: Int): IntArray {
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var s = 0
            var n = 0
            for (dy in -1..1) {
                val yy = y + dy
                if (yy < 0 || yy >= h) continue
                for (dx in -1..1) {
                    val xx = x + dx
                    if (xx < 0 || xx >= w) continue
                    s += g[yy * w + xx]
                    n++
                }
            }
            out[y * w + x] = s / n
        }
        return out
    }

    private fun otsu(g: IntArray): Int {
        val hist = IntArray(256)
        for (v in g) hist[v.coerceIn(0, 255)]++
        val tot = g.size
        var sumAll = 0.0
        for (i in 0 until 256) sumAll += i.toDouble() * hist[i]
        var wb = 0
        var sb = 0.0
        var best = -1.0
        var th = 128
        for (t in 0 until 256) {
            wb += hist[t]
            if (wb == 0) continue
            val wf = tot - wb
            if (wf == 0) break
            sb += t.toDouble() * hist[t]
            val mb = sb / wb
            val mf = (sumAll - sb) / wf
            val v = wb.toDouble() * wf * (mb - mf) * (mb - mf)
            if (v > best) { best = v; th = t }
        }
        return th
    }

    private fun sobel(g: IntArray, w: Int, h: Int): IntArray {
        val mag = IntArray(w * h)
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val gx = -g[i - w - 1] + g[i - w + 1] - 2 * g[i - 1] + 2 * g[i + 1] - g[i + w - 1] + g[i + w + 1]
            val gy = -g[i - w - 1] - 2 * g[i - w] - g[i - w + 1] + g[i + w - 1] + 2 * g[i + w] + g[i + w + 1]
            mag[i] = abs(gx) + abs(gy)
        }
        return mag
    }

    private fun components(mask: BooleanArray, w: Int, h: Int, minArea: Int): List<IntArray> {
        val seen = BooleanArray(w * h)
        val res = ArrayList<IntArray>()
        val queue = IntArray(w * h)
        for (s in 0 until w * h) {
            if (!mask[s] || seen[s]) continue
            var head = 0
            var tail = 0
            queue[tail++] = s
            seen[s] = true
            while (head < tail) {
                val p = queue[head++]
                val x = p % w
                val y = p / w
                if (x > 0 && mask[p - 1] && !seen[p - 1]) { seen[p - 1] = true; queue[tail++] = p - 1 }
                if (x < w - 1 && mask[p + 1] && !seen[p + 1]) { seen[p + 1] = true; queue[tail++] = p + 1 }
                if (y > 0 && mask[p - w] && !seen[p - w]) { seen[p - w] = true; queue[tail++] = p - w }
                if (y < h - 1 && mask[p + w] && !seen[p + w]) { seen[p + w] = true; queue[tail++] = p + w }
            }
            if (tail >= minArea) res.add(queue.copyOfRange(0, tail))
        }
        return res
    }

    private fun boundary(comp: IntArray, w: Int, h: Int): List<P> {
        val inside = HashSet<Int>(comp.size * 2)
        for (p in comp) inside.add(p)
        val out = ArrayList<P>()
        for (p in comp) {
            val x = p % w
            val y = p / w
            if (x == 0 || y == 0 || x == w - 1 || y == h - 1 || !inside.contains(p - 1) || !inside.contains(p + 1) || !inside.contains(p - w) || !inside.contains(p + w)) out.add(P(x.toDouble(), y.toDouble()))
        }
        return out
    }

    private fun cross(o: P, a: P, b: P): Double = (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)

    private fun hull(points: List<P>): List<P> {
        val pts = points.sortedWith(compareBy<P> { it.x }.thenBy { it.y })
        if (pts.size < 3) return pts
        val lo = ArrayList<P>()
        for (p in pts) {
            while (lo.size >= 2 && cross(lo[lo.size - 2], lo[lo.size - 1], p) <= 0) lo.removeAt(lo.size - 1)
            lo.add(p)
        }
        val up = ArrayList<P>()
        for (p in pts.asReversed()) {
            while (up.size >= 2 && cross(up[up.size - 2], up[up.size - 1], p) <= 0) up.removeAt(up.size - 1)
            up.add(p)
        }
        lo.removeAt(lo.size - 1)
        up.removeAt(up.size - 1)
        return lo + up
    }

    private fun area(poly: List<P>): Double {
        var s = 0.0
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[(i + 1) % poly.size]
            s += a.x * b.y - b.x * a.y
        }
        return abs(s) / 2.0
    }

    /** Drops the least important corner until four are left. */
    private fun toQuad(hl: List<P>): List<P> {
        val h = ArrayList(hl)
        while (h.size > 4) {
            var best = Double.MAX_VALUE
            var bi = 0
            for (i in h.indices) {
                val a = h[(i - 1 + h.size) % h.size]
                val b = h[i]
                val c = h[(i + 1) % h.size]
                val t = abs((b.x - a.x) * (c.y - a.y) - (c.x - a.x) * (b.y - a.y)) / 2.0
                if (t < best) { best = t; bi = i }
            }
            h.removeAt(bi)
        }
        return h
    }

    private fun segDist(p: P, a: P, b: P): Double {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val l = dx * dx + dy * dy
        val t = if (l == 0.0) 0.0 else (((p.x - a.x) * dx + (p.y - a.y) * dy) / l).coerceIn(0.0, 1.0)
        return hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
    }

    /** Pulls each side of the shape onto the hull points nearest to it, then meets the sides in sharp corners. */
    private fun refine(q: List<P>, hl: List<P>): List<P> {
        if (q.size != 4) return q
        val groups = List(4) { ArrayList<P>() }
        for (p in hl) {
            var k = 0
            var bd = Double.MAX_VALUE
            for (i in 0 until 4) {
                val d = segDist(p, q[i], q[(i + 1) % 4])
                if (d < bd) { bd = d; k = i }
            }
            groups[k].add(p)
        }
        if (groups.any { it.size < 2 }) return q
        val lines = groups.map { fitLine(it) }
        val out = ArrayList<P>()
        for (i in 0 until 4) out.add(meet(lines[(i + 3) % 4], lines[i]) ?: return q)
        return out
    }

    private class Line(val x: Double, val y: Double, val dx: Double, val dy: Double)

    private fun fitLine(pts: List<P>): Line {
        val n = pts.size
        val mx = pts.sumOf { it.x } / n
        val my = pts.sumOf { it.y } / n
        var sxx = 0.0
        var syy = 0.0
        var sxy = 0.0
        for (p in pts) { sxx += (p.x - mx) * (p.x - mx); syy += (p.y - my) * (p.y - my); sxy += (p.x - mx) * (p.y - my) }
        val th = 0.5 * atan2(2 * sxy, sxx - syy)
        return Line(mx, my, Math.cos(th), Math.sin(th))
    }

    private fun meet(a: Line, b: Line): P? {
        val det = a.dx * (-b.dy) - a.dy * (-b.dx)
        if (abs(det) < 1e-6) return null
        val t = ((b.x - a.x) * (-b.dy) - (b.y - a.y) * (-b.dx)) / det
        return P(a.x + t * a.dx, a.y + t * a.dy)
    }

    private fun order(q: List<P>): List<P> {
        if (q.size != 4) return q
        val cx = q.sumOf { it.x } / 4
        val cy = q.sumOf { it.y } / 4
        val s = q.sortedBy { atan2(it.y - cy, it.x - cx) }
        var k = 0
        for (i in 1 until 4) if (s[i].x + s[i].y < s[k].x + s[k].y) k = i
        return List(4) { s[(k + it) % 4] }
    }

    private fun anglesOk(q: List<P>): Boolean {
        for (i in 0 until 4) {
            val a = q[(i + 3) % 4]
            val b = q[i]
            val c = q[(i + 1) % 4]
            val v1x = a.x - b.x
            val v1y = a.y - b.y
            val v2x = c.x - b.x
            val v2y = c.y - b.y
            val l1 = hypot(v1x, v1y)
            val l2 = hypot(v2x, v2y)
            if (l1 < 1e-6 || l2 < 1e-6) return false
            val ang = Math.toDegrees(acos(((v1x * v2x + v1y * v2y) / (l1 * l2)).coerceIn(-1.0, 1.0)))
            if (ang < 55 || ang > 125) return false
        }
        return true
    }

    /** How much of the outline of the shape lies on a real edge of the picture, 0..1. */
    private fun support(q: List<P>, mag: IntArray, w: Int, h: Int, lo: Int): Double {
        var hit = 0
        var n = 0
        for (i in 0 until 4) {
            val a = q[i]
            val b = q[(i + 1) % 4]
            for (k in 0 until 40) {
                val t = (k + 0.5) / 40
                val x = (a.x + (b.x - a.x) * t).roundToInt()
                val y = (a.y + (b.y - a.y) * t).roundToInt()
                n++
                var ok = false
                loop@ for (dy in -2..2) for (dx in -2..2) {
                    val xx = x + dx
                    val yy = y + dy
                    if (xx in 0 until w && yy in 0 until h && mag[yy * w + xx] >= lo) { ok = true; break@loop }
                }
                if (ok) hit++
            }
        }
        return hit.toDouble() / n
    }
}

/** Says when a page has been held still long enough to take the photo. Once per page. */
class DocStable(private val holdMs: Long = 900L, private val tol: Float = 0.025f) {
    private var ref: FloatArray? = null
    private var last: FloatArray? = null
    private var since = 0L
    private var armed = true
    var progress = 0f
        private set

    private fun delta(a: FloatArray, b: FloatArray): Float {
        var m = 0f
        for (i in 0 until 8) m = max(m, abs(a[i] - b[i]))
        return m
    }

    /** True once, when the page has not moved for holdMs. After that it waits until the page leaves or moves away. */
    fun update(c: FloatArray?, now: Long): Boolean {
        if (c == null) {
            ref = null
            progress = 0f
            armed = true
            last = null
            return false
        }
        val r = ref
        if (r == null || delta(r, c) > tol) {
            ref = c.copyOf()
            since = now
            progress = 0f
            val l = last
            if (!armed && (l == null || delta(l, c) > 0.10f)) armed = true
            return false
        }
        progress = if (armed) ((now - since).toFloat() / holdMs).coerceIn(0f, 1f) else 0f
        if (armed && now - since >= holdMs) {
            armed = false
            last = c.copyOf()
            progress = 0f
            return true
        }
        return false
    }
}
