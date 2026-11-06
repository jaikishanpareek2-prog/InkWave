package com.inkwave.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

// Scan filters in plain Kotlin (no OpenCV).
// Ids: 1 Lighten, 2 Enhance, 3 Magic, 4 No shadow, 5 B&W, 6 Eco, 7 Gray, 8 Negative,
//      9 Whiteboard, 10 Receipt, 11 Text boost, 12 Photo, 13 Warm, 14 Cool
// Idea: estimate the paper color on a coarse grid (robust, ignores text and specks),
// divide it out so the paper becomes even white, then set black and white points from the
// picture itself, so every page gets the right contrast.
object ScanFilters {

    fun apply(src: Bitmap, f: Int): Bitmap {
        if (f == 13) return tint(src, 1.07f, 1.0f, 0.90f)
        if (f == 14) return tint(src, 0.93f, 1.0f, 1.08f)
        val w = src.width
        val h = src.height
        if (w < 16 || h < 16) return src
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        if (f == 12) photo(px, w, h) else paper(px, w, h, f)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private fun tint(src: Bitmap, r: Float, g: Float, b: Float): Bitmap {
        val cm = ColorMatrix(
            floatArrayOf(
                r, 0f, 0f, 0f, 4f,
                0f, g, 0f, 0f, 4f,
                0f, 0f, b, 0f, 4f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val pnt = Paint(Paint.FILTER_BITMAP_FLAG)
        pnt.colorFilter = ColorMatrixColorFilter(cm)
        Canvas(out).drawBitmap(src, 0f, 0f, pnt)
        return out
    }

    private fun dilate3(a: FloatArray, gw: Int, gh: Int): FloatArray {
        val o = FloatArray(a.size)
        for (y in 0 until gh) {
            for (x in 0 until gw) {
                var m = 0f
                for (dy in -1..1) {
                    for (dx in -1..1) {
                        val xx = x + dx
                        val yy = y + dy
                        if (xx >= 0 && xx < gw && yy >= 0 && yy < gh) {
                            val v = a[yy * gw + xx]
                            if (v > m) m = v
                        }
                    }
                }
                o[y * gw + x] = m
            }
        }
        return o
    }

    private fun blur3(a: FloatArray, gw: Int, gh: Int): FloatArray {
        val o = FloatArray(a.size)
        for (y in 0 until gh) {
            for (x in 0 until gw) {
                var s = 0f
                var n = 0
                for (dy in -1..1) {
                    for (dx in -1..1) {
                        val xx = x + dx
                        val yy = y + dy
                        if (xx >= 0 && xx < gw && yy >= 0 && yy < gh) {
                            s += a[yy * gw + xx]
                            n++
                        }
                    }
                }
                o[y * gw + x] = s / n
            }
        }
        return o
    }

    // Paper color map. Each block takes a high percentile (not the maximum), so one bright
    // speck or one dark letter cannot spoil it. Dark areas are filled from their neighbors.
    private class Bg(px: IntArray, val w: Int, val h: Int) {
        val bs: Int = max(8, max(w, h) / 80)
        val gw: Int = (w + bs - 1) / bs
        val gh: Int = (h + bs - 1) / bs
        val gR: FloatArray = grid(px, 16)
        val gG: FloatArray = grid(px, 8)
        val gB: FloatArray = grid(px, 0)
        private val gx0 = IntArray(w)
        private val gx1 = IntArray(w)
        private val gxT = FloatArray(w)

        init {
            for (x in 0 until w) {
                val f = (x + 0.5f) / bs - 0.5f
                val i0 = floor(f).toInt()
                gx0[x] = i0.coerceIn(0, gw - 1)
                gx1[x] = (i0 + 1).coerceIn(0, gw - 1)
                gxT[x] = f - i0
            }
        }

        private fun grid(px: IntArray, shift: Int): FloatArray {
            var g = FloatArray(gw * gh)
            val hist = IntArray(256)
            for (gy in 0 until gh) {
                for (gx in 0 until gw) {
                    java.util.Arrays.fill(hist, 0)
                    var n = 0
                    val y1 = min(h, (gy + 1) * bs)
                    val x1 = min(w, (gx + 1) * bs)
                    var y = gy * bs
                    while (y < y1) {
                        var x = gx * bs
                        while (x < x1) {
                            hist[(px[y * w + x] shr shift) and 255]++
                            n++
                            x += 2
                        }
                        y += 2
                    }
                    var v = 255
                    if (n > 0) {
                        val target = (n * 0.88f).toInt()
                        var acc = 0
                        v = 0
                        while (v < 255 && acc + hist[v] <= target) {
                            acc += hist[v]
                            v++
                        }
                    }
                    g[gy * gw + gx] = v.toFloat()
                }
            }
            g = dilate3(g, gw, gh)
            g = blur3(g, gw, gh)
            g = blur3(g, gw, gh)
            return g
        }

        fun row(y: Int, oR: FloatArray, oG: FloatArray, oB: FloatArray) {
            val fy = (y + 0.5f) / bs - 0.5f
            val j0 = floor(fy).toInt()
            val ty = fy - j0
            val r0 = j0.coerceIn(0, gh - 1) * gw
            val r1 = (j0 + 1).coerceIn(0, gh - 1) * gw
            for (x in 0 until w) {
                val a = gx0[x]
                val b = gx1[x]
                val t = gxT[x]
                oR[x] = max(40f, (gR[r0 + a] * (1f - t) + gR[r0 + b] * t) * (1f - ty) + (gR[r1 + a] * (1f - t) + gR[r1 + b] * t) * ty)
                oG[x] = max(40f, (gG[r0 + a] * (1f - t) + gG[r0 + b] * t) * (1f - ty) + (gG[r1 + a] * (1f - t) + gG[r1 + b] * t) * ty)
                oB[x] = max(40f, (gB[r0 + a] * (1f - t) + gB[r0 + b] * t) * (1f - ty) + (gB[r1 + a] * (1f - t) + gB[r1 + b] * t) * ty)
            }
        }
    }

    private fun pct(hist: IntArray, frac: Float): Int {
        var total = 0
        for (i in 0 until 256) total += hist[i]
        val target = (total * frac).toInt()
        var acc = 0
        var v = 0
        while (v < 255 && acc + hist[v] <= target) {
            acc += hist[v]
            v++
        }
        return v
    }

    private fun otsu(hist: IntArray): Int {
        var total = 0
        var sum = 0L
        for (i in 0 until 256) {
            total += hist[i]
            sum += i.toLong() * hist[i]
        }
        var wB = 0
        var sumB = 0L
        var best = 0.0
        var th = 128
        for (t in 0 until 256) {
            wB += hist[t]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break
            sumB += t.toLong() * hist[t]
            val mB = sumB.toDouble() / wB
            val mF = (sum - sumB).toDouble() / wF
            val between = wB.toDouble() * wF * (mB - mF) * (mB - mF)
            if (between > best) {
                best = between
                th = t
            }
        }
        return th
    }

    private fun makeLut(lo: Float, hi: Float, gamma: Float, curve: Float): IntArray {
        val lut = IntArray(256)
        val span = max(0.05f, hi - lo)
        for (i in 0 until 256) {
            val v = i / 255f
            var n = min(1f, max(0f, (v - lo) / span))
            if (curve > 0f) n = n + curve * (n * n * (3f - 2f * n) - n)
            lut[i] = (n.toDouble().pow(gamma.toDouble()) * 255.0).toInt().coerceIn(0, 255)
        }
        return lut
    }

    private fun sharpen(px: IntArray, w: Int, h: Int, amount: Float) {
        val src = px.copyOf()
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val i = y * w + x
                val c = src[i]
                val a = src[i - 1]
                val b = src[i + 1]
                val u = src[i - w]
                val d = src[i + w]
                var res = 255 shl 24
                var sh = 16
                while (sh >= 0) {
                    val cv = (c shr sh) and 255
                    val nv = ((a shr sh) and 255) + ((b shr sh) and 255) + ((u shr sh) and 255) + ((d shr sh) and 255)
                    val v = (cv + amount * (4 * cv - nv)).toInt()
                    res = res or ((if (v < 0) 0 else if (v > 255) 255 else v) shl sh)
                    sh -= 8
                }
                px[i] = res
            }
        }
    }

    private fun paper(px: IntArray, w: Int, h: Int, f: Int) {
        val bg = Bg(px, w, h)
        val bR = FloatArray(w)
        val bG = FloatArray(w)
        val bB = FloatArray(w)

        // pass 1: brightness histogram of the evened out page
        val hist = IntArray(256)
        var y0 = 0
        while (y0 < h) {
            bg.row(y0, bR, bG, bB)
            var x0 = 0
            while (x0 < w) {
                val c = px[y0 * w + x0]
                val r = min(1f, ((c shr 16) and 255) / bR[x0])
                val g = min(1f, ((c shr 8) and 255) / bG[x0])
                val b = min(1f, (c and 255) / bB[x0])
                val l = 0.3f * r + 0.59f * g + 0.11f * b
                hist[min(255, (l * 255f).toInt())]++
                x0 += 3
            }
            y0 += 3
        }

        var lo = min(0.40f, pct(hist, 0.004f) / 255f)
        var hi = 0.94f
        var gamma = 1.15f
        var curve = 0f
        var sat = 1f
        var sharp = 0f
        var mix = 0f
        var bw = false
        var gray = false
        var inv = false
        var eco = false
        var bwOff = 0f
        var bwW = 0.12f
        when (f) {
            1 -> { hi = 0.97f; gamma = 1.05f; mix = 0.2f; lo = lo * 0.3f }
            2 -> { hi = 0.94f; gamma = 1.12f; sat = 1.12f; sharp = 0.25f }
            3 -> { hi = 0.90f; gamma = 1.22f; sat = 1.28f; sharp = 0.3f; curve = 0.25f }
            4 -> { hi = 0.98f; gamma = 1.08f; lo = lo * 0.3f }
            5 -> { bw = true }
            6 -> { gray = true; eco = true; hi = 0.93f; gamma = 1.1f }
            7 -> { gray = true; hi = 0.95f; gamma = 1.3f; sharp = 0.3f }
            8 -> { gray = true; inv = true; hi = 0.95f; gamma = 1.3f }
            9 -> { hi = 0.84f; gamma = 1.05f; sat = 1.7f; sharp = 0.3f; lo = min(lo, 0.30f) }
            10 -> { bw = true; bwOff = 0.08f; bwW = 0.07f }
            11 -> { hi = 0.88f; gamma = 1.35f; curve = 0.45f; sharp = 0.45f; sat = 1.05f }
        }
        val bwT = min(0.85f, max(0.55f, otsu(hist) / 255f + bwOff))
        val lut = makeLut(lo, hi, gamma, curve)
        val mixI = (mix * 100f).toInt()

        // pass 2: the picture
        for (y in 0 until h) {
            bg.row(y, bR, bG, bB)
            val base = y * w
            for (x in 0 until w) {
                val c = px[base + x]
                val r = min(1f, ((c shr 16) and 255) / bR[x])
                val g = min(1f, ((c shr 8) and 255) / bG[x])
                val b = min(1f, (c and 255) / bB[x])
                var ir = 0
                var ig = 0
                var ib = 0
                if (bw) {
                    val l = 0.3f * r + 0.59f * g + 0.11f * b
                    val n = min(1f, max(0f, (l - (bwT - bwW)) / (2f * bwW)))
                    val v = (n * n * (3f - 2f * n) * 255f).toInt()
                    ir = v
                    ig = v
                    ib = v
                } else if (gray) {
                    val l = 0.3f * r + 0.59f * g + 0.11f * b
                    var v = lut[min(255, (l * 255f).toInt())]
                    if (eco) v = 255 - ((255 - v) * 6) / 10
                    if (inv) v = 255 - v
                    ir = v
                    ig = v
                    ib = v
                } else {
                    ir = lut[(r * 255f).toInt()]
                    ig = lut[(g * 255f).toInt()]
                    ib = lut[(b * 255f).toInt()]
                    if (sat != 1f) {
                        val gr = (ir * 3 + ig * 6 + ib) / 10
                        ir = (gr + (ir - gr) * sat).toInt().coerceIn(0, 255)
                        ig = (gr + (ig - gr) * sat).toInt().coerceIn(0, 255)
                        ib = (gr + (ib - gr) * sat).toInt().coerceIn(0, 255)
                    }
                    if (mixI > 0) {
                        ir = (ir * (100 - mixI) + ((c shr 16) and 255) * mixI) / 100
                        ig = (ig * (100 - mixI) + ((c shr 8) and 255) * mixI) / 100
                        ib = (ib * (100 - mixI) + (c and 255) * mixI) / 100
                    }
                }
                px[base + x] = (255 shl 24) or (ir shl 16) or (ig shl 8) or ib
            }
        }
        if (sharp > 0f) sharpen(px, w, h, sharp)
    }

    // Photo: no paper cleanup, only automatic levels, a gentle curve and livelier colors.
    private fun photo(px: IntArray, w: Int, h: Int) {
        val hist = IntArray(256)
        var i = 0
        while (i < px.size) {
            val c = px[i]
            hist[(((c shr 16) and 255) * 3 + ((c shr 8) and 255) * 6 + (c and 255)) / 10]++
            i += 7
        }
        val lo = min(0.35f, pct(hist, 0.005f) / 255f)
        var hi = pct(hist, 0.995f) / 255f
        if (hi - lo < 0.3f) hi = min(1f, lo + 0.3f)
        val lut = makeLut(lo, hi, 1f, 0.3f)
        val sat = 1.2f
        for (k in px.indices) {
            val c = px[k]
            var ir = lut[(c shr 16) and 255]
            var ig = lut[(c shr 8) and 255]
            var ib = lut[c and 255]
            val gr = (ir * 3 + ig * 6 + ib) / 10
            ir = (gr + (ir - gr) * sat).toInt().coerceIn(0, 255)
            ig = (gr + (ig - gr) * sat).toInt().coerceIn(0, 255)
            ib = (gr + (ib - gr) * sat).toInt().coerceIn(0, 255)
            px[k] = (255 shl 24) or (ir shl 16) or (ig shl 8) or ib
        }
    }
}
