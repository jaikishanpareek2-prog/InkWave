package com.inkwave.app

import java.util.PriorityQueue
import java.util.Random

/**
 * Smart Erase: fills painted spots from what lies around them (fast marching, after A. Telea 2004).
 * No model and no network: it is plain maths on the picture, so it works offline and has no licence strings.
 * Free of Android parts so it can be tested on a computer. Pixels are ARGB ints.
 */
object Inpaint {
    private const val KNOWN: Byte = 0
    private const val BAND: Byte = 1
    private const val INSIDE: Byte = 2
    private const val FAR = 1.0e6f

    /** Makes every painted area a little bigger, so the soft edge of a stroke is covered too. */
    fun grow(mask: BooleanArray, w: Int, h: Int, r: Int): BooleanArray {
        if (r <= 0) return mask.copyOf()
        val out = mask.copyOf()
        val rr = r * r
        for (y in 0 until h) for (x in 0 until w) {
            if (!mask[y * w + x]) continue
            for (dy in -r..r) {
                val yy = y + dy
                if (yy < 0 || yy >= h) continue
                for (dx in -r..r) {
                    val xx = x + dx
                    if (xx < 0 || xx >= w || dx * dx + dy * dy > rr) continue
                    out[yy * w + xx] = true
                }
            }
        }
        return out
    }

    /**
     * Fills the pixels where [mask] is true, in place. Returns how many were filled (0 when nothing was painted or
     * the whole picture is painted). [stop] is called now and then and may throw to end the work early.
     */
    fun fill(px: IntArray, w: Int, h: Int, mask: BooleanArray, radius: Int = 6, grain: Boolean = true, stop: (() -> Unit)? = null): Int {
        require(px.size == w * h && mask.size == w * h)
        var minX = w; var minY = h; var maxX = -1; var maxY = -1
        for (y in 0 until h) for (x in 0 until w) if (mask[y * w + x]) {
            if (x < minX) minX = x; if (x > maxX) maxX = x
            if (y < minY) minY = y; if (y > maxY) maxY = y
        }
        if (maxX < 0) return 0
        val rad = radius.coerceIn(2, 16)
        val margin = rad * 3 + 4
        val x0 = (minX - margin).coerceAtLeast(0)
        val y0 = (minY - margin).coerceAtLeast(0)
        val x1 = (maxX + margin).coerceAtMost(w - 1)
        val y1 = (maxY + margin).coerceAtMost(h - 1)
        val cw = x1 - x0 + 1
        val ch = y1 - y0 + 1
        val n = cw * ch
        val rr = FloatArray(n); val gg = FloatArray(n); val bb = FloatArray(n)
        val flag = ByteArray(n)
        val t = FloatArray(n)
        var known = 0
        var holes = 0
        for (y in 0 until ch) for (x in 0 until cw) {
            val i = y * cw + x
            val p = px[(y + y0) * w + (x + x0)]
            rr[i] = ((p shr 16) and 255).toFloat(); gg[i] = ((p shr 8) and 255).toFloat(); bb[i] = (p and 255).toFloat()
            if (mask[(y + y0) * w + (x + x0)]) { flag[i] = INSIDE; t[i] = FAR; holes++ } else { flag[i] = KNOWN; t[i] = 0f; known++ }
        }
        if (known == 0 || holes == 0) return 0
        val heap = PriorityQueue<Long>()
        fun key(tv: Float, idx: Int): Long = (java.lang.Float.floatToIntBits(tv).toLong() shl 32) or idx.toLong()
        // The known pixels right next to the hole start the march.
        for (y in 0 until ch) for (x in 0 until cw) {
            val i = y * cw + x
            if (flag[i] != KNOWN) continue
            val touches = (x > 0 && flag[i - 1] == INSIDE) || (x < cw - 1 && flag[i + 1] == INSIDE) ||
                (y > 0 && flag[i - cw] == INSIDE) || (y < ch - 1 && flag[i + cw] == INSIDE)
            if (touches) { flag[i] = BAND; t[i] = 0f; heap.add(key(0f, i)) }
        }
        fun solve(a: Int, b: Int): Float {
            if (a < 0 || b < 0) return FAR
            var sol = FAR
            if (flag[a] == KNOWN) {
                if (flag[b] == KNOWN) {
                    val d = t[a] - t[b]
                    val r = Math.sqrt((2f - d * d).toDouble()).toFloat()
                    var s = (t[a] + t[b] - r) / 2f
                    if (s >= t[a] && s >= t[b]) sol = s
                    else {
                        s += r
                        if (s >= t[a] && s >= t[b]) sol = s
                    }
                } else sol = 1f + t[a]
            } else if (flag[b] == KNOWN) sol = 1f + t[b]
            return sol
        }
        fun at(x: Int, y: Int): Int = if (x < 0 || y < 0 || x >= cw || y >= ch) -1 else y * cw + x
        fun gradT(x: Int, y: Int, i: Int): FloatArray {
            val g = FloatArray(2)
            val l = at(x - 1, y); val r = at(x + 1, y); val u = at(x, y - 1); val d = at(x, y + 1)
            val lo = l >= 0 && flag[l] != INSIDE; val ro = r >= 0 && flag[r] != INSIDE
            val uo = u >= 0 && flag[u] != INSIDE; val dd = d >= 0 && flag[d] != INSIDE
            g[0] = if (lo && ro) (t[r] - t[l]) / 2f else if (ro) t[r] - t[i] else if (lo) t[i] - t[l] else 0f
            g[1] = if (uo && dd) (t[d] - t[u]) / 2f else if (dd) t[d] - t[i] else if (uo) t[i] - t[u] else 0f
            return g
        }
        fun paint(x: Int, y: Int, i: Int) {
            val g = gradT(x, y, i)
            var sr = 0f; var sg = 0f; var sb = 0f; var sw = 0f
            for (yy in (y - rad)..(y + rad)) {
                if (yy < 0 || yy >= ch) continue
                for (xx in (x - rad)..(x + rad)) {
                    if (xx < 0 || xx >= cw || (xx == x && yy == y)) continue
                    val ry = (y - yy).toFloat(); val rx = (x - xx).toFloat()
                    val dist = rx * rx + ry * ry
                    if (dist > rad * rad) continue
                    val j = yy * cw + xx
                    if (flag[j] == INSIDE) continue
                    val dst = 1f / (Math.sqrt(dist.toDouble()).toFloat() * dist)
                    val lev = 1f / (1f + Math.abs(t[j] - t[i]))
                    var dir = rx * g[0] + ry * g[1]
                    if (Math.abs(dir) <= 0.01f) dir = 1.0e-6f
                    val wgt = Math.abs(dst * lev * dir)
                    sr += wgt * rr[j]; sg += wgt * gg[j]; sb += wgt * bb[j]; sw += wgt
                }
            }
            if (sw > 0f) { rr[i] = sr / sw; gg[i] = sg / sw; bb[i] = sb / sw }
        }
        var steps = 0
        while (heap.isNotEmpty()) {
            val top = heap.poll() ?: break
            val i = (top and 0xffffffffL).toInt()
            if (flag[i] == KNOWN) continue
            flag[i] = KNOWN
            if ((++steps and 1023) == 0) stop?.invoke()
            val x = i % cw
            val y = i / cw
            val nbs = intArrayOf(at(x - 1, y), at(x + 1, y), at(x, y - 1), at(x, y + 1))
            for (nb in nbs) {
                if (nb < 0 || flag[nb] == KNOWN) continue
                val nx = nb % cw
                val ny = nb / cw
                val a = at(nx - 1, ny); val b = at(nx + 1, ny); val c = at(nx, ny - 1); val d = at(nx, ny + 1)
                var best = FAR
                best = Math.min(best, solve(a, c)); best = Math.min(best, solve(b, c))
                best = Math.min(best, solve(a, d)); best = Math.min(best, solve(b, d))
                t[nb] = best
                if (flag[nb] == INSIDE) {
                    flag[nb] = BAND
                    paint(nx, ny, nb)
                    heap.add(key(best, nb))
                }
            }
        }
        val sigma = if (grain) noiseOf(px, w, h, mask, x0, y0, cw, ch) else 0f
        val rnd = Random(12345L)
        var filled = 0
        for (y in 0 until ch) for (x in 0 until cw) {
            val gx = x + x0; val gy = y + y0
            if (!mask[gy * w + gx]) continue
            val i = y * cw + x
            val nz = if (sigma > 0f) (rnd.nextGaussian() * sigma).toFloat() else 0f
            val r = Math.round(rr[i] + nz).coerceIn(0, 255)
            val g = Math.round(gg[i] + nz).coerceIn(0, 255)
            val b = Math.round(bb[i] + nz).coerceIn(0, 255)
            px[gy * w + gx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            filled++
        }
        return filled
    }

    /** How grainy the picture is next to the painted spot, so the fill does not look smooth like plastic. */
    private fun noiseOf(px: IntArray, w: Int, h: Int, mask: BooleanArray, x0: Int, y0: Int, cw: Int, ch: Int): Float {
        var sum = 0.0; var sum2 = 0.0; var cnt = 0
        fun lum(x: Int, y: Int): Float { val p = px[y * w + x]; return 0.299f * ((p shr 16) and 255) + 0.587f * ((p shr 8) and 255) + 0.114f * (p and 255) }
        for (y in (y0 + 1) until (y0 + ch - 1)) for (x in (x0 + 1) until (x0 + cw - 1)) {
            if (mask[y * w + x] || mask[y * w + x - 1] || mask[y * w + x + 1] || mask[(y - 1) * w + x] || mask[(y + 1) * w + x]) continue
            val m = (lum(x - 1, y) + lum(x + 1, y) + lum(x, y - 1) + lum(x, y + 1)) / 4f
            val d = (lum(x, y) - m).toDouble()
            sum += d; sum2 += d * d; cnt++
        }
        if (cnt < 50) return 0f
        val mean = sum / cnt
        val v = sum2 / cnt - mean * mean
        return Math.sqrt(Math.max(v, 0.0)).toFloat().coerceAtMost(10f) * 0.7f
    }
}
