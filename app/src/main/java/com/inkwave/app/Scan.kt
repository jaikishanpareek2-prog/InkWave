package com.inkwave.app

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.media.ExifInterface
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

class ScanPage(var raw: File, var corners: FloatArray?, var filter: Int, var rot: Int) {
    var auto = false
    val sigs = ArrayList<SigPlace>()
    val marks = ArrayList<MarkItem>()

    fun snap(): ScanPage {
        val n = ScanPage(raw, corners?.copyOf(), filter, rot)
        n.auto = auto
        n.sigs.addAll(sigs)
        n.marks.addAll(marks)
        return n
    }
}

object ScanSession {
    val pages = ArrayList<ScanPage>()
    var idMode = false
    fun reset() {
        pages.clear()
        idMode = false
    }
}

val FILTERS_EN = arrayOf("Original", "Lighten", "Enhance", "Magic", "No shadow", "B&W", "Eco", "Gray", "Invert")
val FILTERS_RU = arrayOf("Оригинал", "Светлее", "Чётче", "Магия", "Без теней", "Ч/Б", "Эко", "Серый", "Негатив")

object ScanImg {
    fun rawDir(c: Context): File {
        val d = File(c.cacheDir, "scan_raw")
        d.mkdirs()
        return d
    }

    fun scansDir(c: Context): File {
        val d = File(c.filesDir, "scans")
        d.mkdirs()
        return d
    }

    fun decode(f: File, maxSide: Int): Bitmap? {
        try {
            val opt = BitmapFactory.Options()
            opt.inJustDecodeBounds = true
            BitmapFactory.decodeFile(f.absolutePath, opt)
            var ss = 1
            while (max(opt.outWidth, opt.outHeight) / ss > maxSide) ss *= 2
            val o2 = BitmapFactory.Options()
            o2.inSampleSize = ss
            var bmp: Bitmap = BitmapFactory.decodeFile(f.absolutePath, o2) ?: return null
            var rot = 0
            try {
                val ex = ExifInterface(f.absolutePath)
                val o = ex.getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
                if (o == 6) rot = 90
                if (o == 3) rot = 180
                if (o == 8) rot = 270
            } catch (e: Exception) {
            }
            if (rot != 0) {
                val m = Matrix()
                m.postRotate(rot.toFloat())
                bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            }
            return bmp
        } catch (e: Throwable) {
            return null
        }
    }

    fun warp(src: Bitmap, c: FloatArray, maxSide: Int): Bitmap {
        val w = src.width.toFloat()
        val h = src.height.toFloat()
        val p = FloatArray(8)
        for (i in 0 until 4) {
            p[i * 2] = c[i * 2] * w
            p[i * 2 + 1] = c[i * 2 + 1] * h
        }
        val topW = hypot(p[0] - p[2], p[1] - p[3])
        val botW = hypot(p[6] - p[4], p[7] - p[5])
        val leftH = hypot(p[0] - p[6], p[1] - p[7])
        val rightH = hypot(p[2] - p[4], p[3] - p[5])
        var ow = max(max(topW, botW), 16f)
        var oh = max(max(leftH, rightH), 16f)
        val s = min(1f, maxSide / max(ow, oh))
        ow *= s
        oh *= s
        val iw = max(1, ow.toInt())
        val ih = max(1, oh.toInt())
        val out = Bitmap.createBitmap(iw, ih, Bitmap.Config.ARGB_8888)
        val dst = floatArrayOf(0f, 0f, iw.toFloat(), 0f, iw.toFloat(), ih.toFloat(), 0f, ih.toFloat())
        val m = Matrix()
        m.setPolyToPoly(p, 0, dst, 0, 4)
        val cv = Canvas(out)
        cv.drawColor(Color.WHITE)
        cv.drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }

    fun rotate(b: Bitmap, deg: Int): Bitmap {
        val r = ((deg % 360) + 360) % 360
        if (r == 0) return b
        val m = Matrix()
        m.postRotate(r.toFloat())
        return Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
    }

    fun limit(b: Bitmap, maxSide: Int): Bitmap {
        val side = max(b.width, b.height)
        if (side <= maxSide) return b
        val s = maxSide.toFloat() / side
        return Bitmap.createScaledBitmap(b, max(1, (b.width * s).toInt()), max(1, (b.height * s).toInt()), true)
    }

    fun process(p: ScanPage, maxSide: Int, withFilter: Boolean): Bitmap? {
        try {
            val raw = decode(p.raw, (maxSide * 1.4f).toInt()) ?: return null
            val c = p.corners
            var b: Bitmap = if (c != null) warp(raw, c, maxSide) else limit(raw, maxSide)
            b = rotate(b, p.rot)
            if (withFilter) b = applyFilter(b, p.filter)
            if (withFilter && (p.sigs.isNotEmpty() || p.marks.isNotEmpty())) {
                val mb = if (b.isMutable) b else b.copy(Bitmap.Config.ARGB_8888, true)
                val cv = Canvas(mb)
                for (s in p.sigs) SigKit.draw(cv, s, mb.width.toFloat(), mb.height.toFloat())
                if (p.marks.isNotEmpty()) MarkKit.draw(cv, p.marks, mb.width.toFloat(), mb.height.toFloat())
                b = mb
            }
            return b
        } catch (e: Throwable) {
            return null
        }
    }

    private fun colorOnly(src: Bitmap, cm: ColorMatrix): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val pnt = Paint(Paint.FILTER_BITMAP_FLAG)
        pnt.colorFilter = ColorMatrixColorFilter(cm)
        Canvas(out).drawBitmap(src, 0f, 0f, pnt)
        return out
    }

    fun applyFilter(src: Bitmap, f: Int): Bitmap {
        when (f) {
            1 -> return colorOnly(src, ColorMatrix(floatArrayOf(
                1.12f, 0f, 0f, 0f, 28f,
                0f, 1.12f, 0f, 0f, 28f,
                0f, 0f, 1.12f, 0f, 28f,
                0f, 0f, 0f, 1f, 0f)))
            2 -> {
                val s = 1.35f
                val t = (1f - s) * 128f + 8f
                val cm = ColorMatrix(floatArrayOf(
                    s, 0f, 0f, 0f, t,
                    0f, s, 0f, 0f, t,
                    0f, 0f, s, 0f, t,
                    0f, 0f, 0f, 1f, 0f))
                val sat = ColorMatrix()
                sat.setSaturation(1.15f)
                cm.postConcat(sat)
                return colorOnly(src, cm)
            }
            3, 4, 5, 6 -> return normalize(src, f)
            7 -> {
                val cm = ColorMatrix()
                cm.setSaturation(0f)
                val s = 1.15f
                val t = (1f - s) * 128f
                cm.postConcat(ColorMatrix(floatArrayOf(
                    s, 0f, 0f, 0f, t,
                    0f, s, 0f, 0f, t,
                    0f, 0f, s, 0f, t,
                    0f, 0f, 0f, 1f, 0f)))
                return colorOnly(src, cm)
            }
            8 -> return colorOnly(src, ColorMatrix(floatArrayOf(
                -1f, 0f, 0f, 0f, 255f,
                0f, -1f, 0f, 0f, 255f,
                0f, 0f, -1f, 0f, 255f,
                0f, 0f, 0f, 1f, 0f)))
            else -> return src
        }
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

    private fun bgGrid(px: IntArray, w: Int, h: Int, bs: Int, shift: Int, gw: Int, gh: Int): FloatArray {
        var g = FloatArray(gw * gh)
        for (gy in 0 until gh) {
            for (gx in 0 until gw) {
                var mx = 0
                val y1 = min(h, (gy + 1) * bs)
                val x1 = min(w, (gx + 1) * bs)
                var y = gy * bs
                while (y < y1) {
                    var x = gx * bs
                    while (x < x1) {
                        val v = (px[y * w + x] shr shift) and 255
                        if (v > mx) mx = v
                        x += 2
                    }
                    y += 2
                }
                g[gy * gw + gx] = mx.toFloat()
            }
        }
        g = blur3(g, gw, gh)
        g = blur3(g, gw, gh)
        return g
    }

    private fun sharpen(px: IntArray, w: Int, h: Int) {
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
                    val v = (1.6f * cv - 0.15f * nv).toInt()
                    res = res or ((if (v < 0) 0 else if (v > 255) 255 else v) shl sh)
                    sh -= 8
                }
                px[i] = res
            }
        }
    }

    private fun normalize(src: Bitmap, mode: Int): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val bs = max(6, max(w, h) / 50)
        val gw = (w + bs - 1) / bs
        val gh = (h + bs - 1) / bs
        val bgR = bgGrid(px, w, h, bs, 16, gw, gh)
        val bgG = bgGrid(px, w, h, bs, 8, gw, gh)
        val bgB = bgGrid(px, w, h, bs, 0, gw, gh)
        val gx0 = IntArray(w)
        val gx1 = IntArray(w)
        val gxT = FloatArray(w)
        for (x in 0 until w) {
            val f = (x + 0.5f) / bs - 0.5f
            val i0 = floor(f).toInt()
            gx0[x] = i0.coerceIn(0, gw - 1)
            gx1[x] = (i0 + 1).coerceIn(0, gw - 1)
            gxT[x] = f - i0
        }
        val lut = IntArray(256)
        for (i in 0 until 256) {
            val v = i / 255f
            val n = if (mode == 3) min(1f, max(0f, (v - 0.08f) / 0.88f)) else v
            val e = if (mode == 3) 1.35 else 1.15
            lut[i] = (Math.pow(n.toDouble(), e) * 255.0).toInt().coerceIn(0, 255)
        }
        for (y in 0 until h) {
            val fy = (y + 0.5f) / bs - 0.5f
            val j0 = floor(fy).toInt()
            val ty = fy - j0
            val r0 = j0.coerceIn(0, gh - 1) * gw
            val r1 = (j0 + 1).coerceIn(0, gh - 1) * gw
            for (x in 0 until w) {
                val t = gxT[x]
                val a = gx0[x]
                val b = gx1[x]
                val bvR = max(40f, (bgR[r0 + a] * (1f - t) + bgR[r0 + b] * t) * (1f - ty) + (bgR[r1 + a] * (1f - t) + bgR[r1 + b] * t) * ty)
                val bvG = max(40f, (bgG[r0 + a] * (1f - t) + bgG[r0 + b] * t) * (1f - ty) + (bgG[r1 + a] * (1f - t) + bgG[r1 + b] * t) * ty)
                val bvB = max(40f, (bgB[r0 + a] * (1f - t) + bgB[r0 + b] * t) * (1f - ty) + (bgB[r1 + a] * (1f - t) + bgB[r1 + b] * t) * ty)
                val c = px[y * w + x]
                val rr = ((c shr 16) and 255) / bvR
                val gg = ((c shr 8) and 255) / bvG
                val bb = (c and 255) / bvB
                var ir: Int
                var ig: Int
                var ib: Int
                if (mode == 3 || mode == 4) {
                    ir = lut[(min(1f, rr) * 255f).toInt()]
                    ig = lut[(min(1f, gg) * 255f).toInt()]
                    ib = lut[(min(1f, bb) * 255f).toInt()]
                    if (mode == 3) {
                        val gray = (ir * 3 + ig * 6 + ib) / 10
                        ir = (gray + (ir - gray) * 1.15f).toInt().coerceIn(0, 255)
                        ig = (gray + (ig - gray) * 1.15f).toInt().coerceIn(0, 255)
                        ib = (gray + (ib - gray) * 1.15f).toInt().coerceIn(0, 255)
                    }
                } else {
                    val lum = rr * 0.3f + gg * 0.59f + bb * 0.11f
                    val bl = (bvR * 3f + bvG * 6f + bvB) / 10f
                    val v: Int
                    if (mode == 5) {
                        if (bl < 62f) {
                            v = 255
                        } else {
                            val n = min(1f, max(0f, (lum - 0.58f) / 0.20f))
                            v = (n * n * (3f - 2f * n) * 255f).toInt()
                        }
                    } else {
                        val n = min(1f, max(0f, lum))
                        v = (255f - (255f - n * 255f) * 0.5f).toInt()
                    }
                    ir = v
                    ig = v
                    ib = v
                }
                px[y * w + x] = (255 shl 24) or (ir shl 16) or (ig shl 8) or ib
            }
        }
        if (mode == 3) sharpen(px, w, h)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    // A clean, full size, shadow free picture of the page for reading text (never the screen preview).
    fun ocrBitmap(p: ScanPage): Bitmap? {
        val sizes = intArrayOf(3000, 2200, 1600)
        for (ms in sizes) {
            try {
                val raw = decode(p.raw, (ms * 1.4f).toInt()) ?: continue
                val c = p.corners
                var b: Bitmap = if (c != null) warp(raw, c, ms) else limit(raw, ms)
                if (raw !== b) raw.recycle()
                b = rotate(b, p.rot)
                return normalize(b, 3)
            } catch (e: Throwable) {
            }
        }
        return null
    }

    fun makePdf(list: List<Bitmap>, out: File): Boolean {
        val doc = PdfDocument()
        try {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            var n = 0
            for (bmp in list) {
                val land = bmp.width > bmp.height
                val pw = if (land) 842 else 595
                val ph = if (land) 595 else 842
                val page = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, n + 1).create())
                val cv = page.canvas
                cv.drawColor(Color.WHITE)
                val m = 12f
                val sc = min((pw - 2 * m) / bmp.width, (ph - 2 * m) / bmp.height)
                val dw = bmp.width * sc
                val dh = bmp.height * sc
                val l = (pw - dw) / 2f
                val t = (ph - dh) / 2f
                cv.drawBitmap(bmp, null, RectF(l, t, l + dw, t + dh), paint)
                doc.finishPage(page)
                n++
            }
            if (n == 0) return false
            FileOutputStream(out).use { doc.writeTo(it) }
            return true
        } catch (e: Throwable) {
            return false
        } finally {
            doc.close()
        }
    }

    fun composeId(list: List<Bitmap>): Bitmap {
        val pw = 1240
        val ph = 1754
        val out = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        cv.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val box = Paint(Paint.ANTI_ALIAS_FLAG)
        box.style = Paint.Style.STROKE
        box.strokeWidth = 2f
        box.color = Color.rgb(200, 200, 205)
        val ys = if (list.size == 1) floatArrayOf(0.5f) else floatArrayOf(0.27f, 0.73f)
        for (i in 0 until min(2, list.size)) {
            val b = list[i]
            val sc = min(pw * 0.78f / b.width, ph * 0.40f / b.height)
            val dw = b.width * sc
            val dh = b.height * sc
            val l = (pw - dw) / 2f
            val t = ph * ys[i] - dh / 2f
            val r = RectF(l, t, l + dw, t + dh)
            cv.drawBitmap(b, null, r, paint)
            cv.drawRect(r, box)
        }
        return out
    }

    fun autoCorners(src: Bitmap): FloatArray {
        val fallback = floatArrayOf(0.04f, 0.04f, 0.96f, 0.04f, 0.96f, 0.96f, 0.04f, 0.96f)
        val found = try {
            PageFinder.find(src)
        } catch (e: Throwable) {
            null
        }
        if (found != null) return found
        try {
            val sc = 160f / max(src.width, src.height)
            val sw = max(8, (src.width * sc).toInt())
            val sh = max(8, (src.height * sc).toInt())
            val small = Bitmap.createScaledBitmap(src, sw, sh, true)
            val px = IntArray(sw * sh)
            small.getPixels(px, 0, sw, 0, 0, sw, sh)
            val gray = IntArray(sw * sh)
            val hist = IntArray(256)
            for (i in px.indices) {
                val c = px[i]
                val l = (((c shr 16) and 255) * 3 + ((c shr 8) and 255) * 6 + (c and 255)) / 10
                gray[i] = l
                hist[l]++
            }
            val total = sw * sh
            var sumAll = 0f
            for (i in 0 until 256) sumAll += i * hist[i]
            var sumB = 0f
            var wB = 0
            var best = 0f
            var thr = 128
            for (t in 0 until 256) {
                wB += hist[t]
                if (wB == 0) continue
                val wF = total - wB
                if (wF == 0) break
                sumB += t * hist[t]
                val mB = sumB / wB
                val mF = (sumAll - sumB) / wF
                val between = wB.toFloat() * wF.toFloat() * (mB - mF) * (mB - mF)
                if (between > best) {
                    best = between
                    thr = t
                }
            }
            val rowF = FloatArray(sh)
            val colF = FloatArray(sw)
            var brightCount = 0
            for (y in 0 until sh) {
                for (x in 0 until sw) {
                    if (gray[y * sw + x] > thr) {
                        rowF[y] += 1f
                        colF[x] += 1f
                        brightCount++
                    }
                }
            }
            val frac = brightCount.toFloat() / total
            if (frac < 0.12f || frac > 0.92f) return fallback
            var top = 0
            while (top < sh && rowF[top] / sw < 0.30f) top++
            var bottom = sh - 1
            while (bottom > top && rowF[bottom] / sw < 0.30f) bottom--
            var left = 0
            while (left < sw && colF[left] / sh < 0.30f) left++
            var right = sw - 1
            while (right > left && colF[right] / sh < 0.30f) right--
            val area = (right - left).toFloat() * (bottom - top).toFloat() / total
            if (area < 0.15f || area > 0.98f) return fallback
            val l = max(0.01f, (left.toFloat() / sw) - 0.01f)
            val r = min(0.99f, ((right + 1).toFloat() / sw) + 0.01f)
            val t = max(0.01f, (top.toFloat() / sh) - 0.01f)
            val b = min(0.99f, ((bottom + 1).toFloat() / sh) + 0.01f)
            return floatArrayOf(l, t, r, t, r, b, l, b)
        } catch (e: Throwable) {
            return fallback
        }
    }
}

class CropView(context: Context) : View(context) {
    var bmp: Bitmap? = null
        set(v) {
            field = v
            invalidate()
        }
    var corners = floatArrayOf(0.04f, 0.04f, 0.96f, 0.04f, 0.96f, 0.96f, 0.04f, 0.96f)
        set(v) {
            field = v
            invalidate()
        }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dp = resources.displayMetrics.density
    private val dst = RectF()
    private var drag = -1
    private var lastX = 0f
    private var lastY = 0f
    private val path = Path()
    private val clipC = Path()

    private fun fit(): RectF {
        val b = bmp ?: return RectF(0f, 0f, width.toFloat(), height.toFloat())
        val pad = 26f * dp
        val aw = width - 2f * pad
        val ah = height - 2f * pad
        val s = min(aw / b.width, ah / b.height)
        val dw = b.width * s
        val dh = b.height * s
        val l = (width - dw) / 2f
        val t = (height - dh) / 2f
        dst.set(l, t, l + dw, t + dh)
        return dst
    }

    private fun handlePos(r: RectF, i: Int): FloatArray {
        if (i < 4) return floatArrayOf(r.left + corners[i * 2] * r.width(), r.top + corners[i * 2 + 1] * r.height())
        val a = i - 4
        val b = (a + 1) % 4
        val ax = r.left + corners[a * 2] * r.width()
        val ay = r.top + corners[a * 2 + 1] * r.height()
        val bx = r.left + corners[b * 2] * r.width()
        val by = r.top + corners[b * 2 + 1] * r.height()
        return floatArrayOf((ax + bx) / 2f, (ay + by) / 2f)
    }

    override fun onDraw(c: Canvas) {
        val b = bmp ?: return
        val r = fit()
        c.drawBitmap(b, null, r, null)
        val pts = FloatArray(8)
        for (i in 0 until 4) {
            val hp = handlePos(r, i)
            pts[i * 2] = hp[0]
            pts[i * 2 + 1] = hp[1]
        }
        path.reset()
        path.fillType = Path.FillType.EVEN_ODD
        path.addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
        path.moveTo(pts[0], pts[1])
        path.lineTo(pts[2], pts[3])
        path.lineTo(pts[4], pts[5])
        path.lineTo(pts[6], pts[7])
        path.close()
        p.style = Paint.Style.FILL
        p.color = Color.argb(140, 20, 18, 58)
        c.drawPath(path, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2.5f * dp
        p.color = SAFFRON
        path.reset()
        path.moveTo(pts[0], pts[1])
        path.lineTo(pts[2], pts[3])
        path.lineTo(pts[4], pts[5])
        path.lineTo(pts[6], pts[7])
        path.close()
        c.drawPath(path, p)
        p.strokeCap = Paint.Cap.ROUND
        for (i in 4 until 8) {
            val hp = handlePos(r, i)
            val a = i - 4
            val bb = (a + 1) % 4
            var ex = pts[bb * 2] - pts[a * 2]
            var ey = pts[bb * 2 + 1] - pts[a * 2 + 1]
            val len = max(1f, hypot(ex, ey))
            ex = ex / len * 11f * dp
            ey = ey / len * 11f * dp
            p.strokeWidth = 9f * dp
            p.color = Color.WHITE
            c.drawLine(hp[0] - ex, hp[1] - ey, hp[0] + ex, hp[1] + ey, p)
            p.strokeWidth = 5f * dp
            p.color = AQUA
            c.drawLine(hp[0] - ex, hp[1] - ey, hp[0] + ex, hp[1] + ey, p)
        }
        for (i in 0 until 4) {
            p.style = Paint.Style.FILL
            p.color = AQUA
            c.drawCircle(pts[i * 2], pts[i * 2 + 1], 11f * dp, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2.5f * dp
            p.color = Color.WHITE
            c.drawCircle(pts[i * 2], pts[i * 2 + 1], 11f * dp, p)
        }
        if (drag >= 0) drawLoupe(c, r)
    }

    private fun drawLoupe(c: Canvas, r: RectF) {
        val b = bmp ?: return
        val hp = handlePos(r, drag)
        val zr = 56f * dp
        val lx = if (hp[0] < width / 2f) width - zr - 14f * dp else zr + 14f * dp
        val ly = zr + 14f * dp
        val scale = r.width() / b.width
        val zoom = 2.6f
        val half = zr / (zoom * scale)
        val bx = (hp[0] - r.left) / scale
        val by = (hp[1] - r.top) / scale
        val sl = bx - half
        val st = by - half
        val sr = bx + half
        val sb = by + half
        val cl = max(0f, sl)
        val ct = max(0f, st)
        val cr = min(b.width.toFloat(), sr)
        val cb = min(b.height.toFloat(), sb)
        clipC.reset()
        clipC.addCircle(lx, ly, zr, Path.Direction.CW)
        c.save()
        c.clipPath(clipC)
        p.style = Paint.Style.FILL
        p.color = Color.rgb(12, 11, 34)
        c.drawCircle(lx, ly, zr, p)
        if (cr > cl && cb > ct) {
            val k = zr * 2f / (sr - sl)
            val d = RectF(lx - zr + (cl - sl) * k, ly - zr + (ct - st) * k, lx - zr + (cr - sl) * k, ly - zr + (cb - st) * k)
            c.drawBitmap(b, android.graphics.Rect(cl.toInt(), ct.toInt(), max(cl.toInt() + 1, cr.toInt()), max(ct.toInt() + 1, cb.toInt())), d, null)
        }
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.5f * dp
        p.color = Color.argb(200, 255, 182, 39)
        c.drawLine(lx - 12f * dp, ly, lx + 12f * dp, ly, p)
        c.drawLine(lx, ly - 12f * dp, lx, ly + 12f * dp, p)
        c.restore()
        p.strokeWidth = 3f * dp
        p.color = Color.WHITE
        c.drawCircle(lx, ly, zr, p)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val r = fit()
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                var best = -1
                var bd = 1e9f
                for (i in 0 until 8) {
                    val hp = handlePos(r, i)
                    val d = hypot(e.x - hp[0], e.y - hp[1])
                    val lim = if (i < 4) 52f * dp else 40f * dp
                    if (d < lim && d < bd) {
                        bd = d
                        best = i
                    }
                }
                drag = best
                lastX = e.x
                lastY = e.y
                invalidate()
                return best >= 0
            }
            MotionEvent.ACTION_MOVE -> {
                if (drag >= 0 && r.width() > 0f && r.height() > 0f) {
                    val cc = corners.copyOf()
                    if (drag < 4) {
                        cc[drag * 2] = ((e.x - r.left) / r.width()).coerceIn(0f, 1f)
                        cc[drag * 2 + 1] = ((e.y - r.top) / r.height()).coerceIn(0f, 1f)
                    } else {
                        val a = drag - 4
                        val bb = (a + 1) % 4
                        val ax = r.left + cc[a * 2] * r.width()
                        val ay = r.top + cc[a * 2 + 1] * r.height()
                        val bx = r.left + cc[bb * 2] * r.width()
                        val by = r.top + cc[bb * 2 + 1] * r.height()
                        val ex = bx - ax
                        val ey = by - ay
                        val len = max(1f, hypot(ex, ey))
                        val nx = -ey / len
                        val ny = ex / len
                        val dn = (e.x - lastX) * nx + (e.y - lastY) * ny
                        val mx = dn * nx / r.width()
                        val my = dn * ny / r.height()
                        cc[a * 2] = (cc[a * 2] + mx).coerceIn(0f, 1f)
                        cc[a * 2 + 1] = (cc[a * 2 + 1] + my).coerceIn(0f, 1f)
                        cc[bb * 2] = (cc[bb * 2] + mx).coerceIn(0f, 1f)
                        cc[bb * 2 + 1] = (cc[bb * 2 + 1] + my).coerceIn(0f, 1f)
                    }
                    lastX = e.x
                    lastY = e.y
                    corners = cc
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                drag = -1
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(e)
    }
}

class BannerCard(context: Context, private val titleEn: String, private val titleRu: String, private val subEn: String, private val subRu: String, private val c1: Int, private val c2: Int, private val kind: Int) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val clip = Path()
    private val dp = resources.displayMetrics.density

    init {
        isClickable = true
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> animate().scaleX(1f).scaleY(1f).setDuration(140).start()
        }
        return super.onTouchEvent(e)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = 22f * dp
        clip.reset()
        clip.addRoundRect(RectF(0f, 0f, w, h), r, r, Path.Direction.CW)
        c.save()
        c.clipPath(clip)
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, 0f, w, h, c1, c2, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)
        p.shader = null
        p.color = Color.argb(60, 255, 255, 255)
        c.drawCircle(w * 0.85f, h * 0.2f, h * 0.55f, p)
        p.color = Color.argb(70, 20, 18, 58)
        c.drawCircle(w * 0.1f, h * 1.0f, h * 0.5f, p)
        val bs = 44f * dp
        val bx = 14f * dp
        val by = 14f * dp
        p.color = Color.argb(215, 20, 18, 58)
        c.drawRoundRect(RectF(bx, by, bx + bs, by + bs), 14f * dp, 14f * dp, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = bs * 0.075f
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        p.color = c1
        if (kind == 0) {
            c.drawRoundRect(RectF(bx + bs * 0.2f, by + bs * 0.32f, bx + bs * 0.8f, by + bs * 0.74f), bs * 0.08f, bs * 0.08f, p)
            c.drawCircle(bx + bs * 0.5f, by + bs * 0.53f, bs * 0.12f, p)
            c.drawLine(bx + bs * 0.34f, by + bs * 0.32f, bx + bs * 0.4f, by + bs * 0.24f, p)
            c.drawLine(bx + bs * 0.4f, by + bs * 0.24f, bx + bs * 0.6f, by + bs * 0.24f, p)
            c.drawLine(bx + bs * 0.6f, by + bs * 0.24f, bx + bs * 0.66f, by + bs * 0.32f, p)
        } else {
            c.drawRoundRect(RectF(bx + bs * 0.26f, by + bs * 0.2f, bx + bs * 0.74f, by + bs * 0.78f), bs * 0.06f, bs * 0.06f, p)
            c.drawLine(bx + bs * 0.36f, by + bs * 0.4f, bx + bs * 0.64f, by + bs * 0.4f, p)
            c.drawLine(bx + bs * 0.36f, by + bs * 0.54f, bx + bs * 0.64f, by + bs * 0.54f, p)
            c.drawLine(bx + bs * 0.36f, by + bs * 0.68f, bx + bs * 0.54f, by + bs * 0.68f, p)
        }
        p.style = Paint.Style.FILL
        val avail = w - 24f * dp
        tp.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        tp.textSize = 17f * dp
        tp.color = Color.WHITE
        tp.setShadowLayer(3f * dp, 0f, 1.5f * dp, Color.argb(110, 20, 18, 58))
        val t1 = TextUtils.ellipsize(tr(titleEn, titleRu), tp, avail, TextUtils.TruncateAt.END).toString()
        c.drawText(t1, 14f * dp, h - 34f * dp, tp)
        tp.clearShadowLayer()
        tp.typeface = Typeface.DEFAULT
        tp.textSize = 12f * dp
        tp.color = Color.argb(235, 255, 255, 255)
        val t2 = TextUtils.ellipsize(tr(subEn, subRu), tp, avail, TextUtils.TruncateAt.END).toString()
        c.drawText(t2, 14f * dp, h - 14f * dp, tp)
        c.restore()
    }
}

class ScanProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    private fun fileFor(uri: Uri): File? {
        val ctx = context ?: return null
        val segs = uri.pathSegments
        if (segs.size != 2) return null
        val base = File(ctx.filesDir, "scans")
        val f = File(base, segs[0] + "/" + segs[1])
        return try {
            if (f.canonicalPath.startsWith(base.canonicalPath) && f.exists()) f else null
        } catch (e: Exception) {
            null
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val f = fileFor(uri) ?: throw FileNotFoundException()
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): Cursor? {
        val f = fileFor(uri) ?: return null
        var name = f.name
        try {
            val meta = File(f.parentFile, "meta.txt")
            if (meta.exists()) {
                val first = meta.readLines().firstOrNull() ?: ""
                val safe = first.replace(Regex("[^\\p{L}\\p{N} _.-]"), "_")
                if (safe.isNotBlank()) {
                    if (f.name.endsWith(".pdf")) {
                        name = safe + ".pdf"
                    } else {
                        val m = Regex("^p(\\d+)\\.jpg$").find(f.name)
                        if (m != null) name = safe + "_" + (m.groupValues[1].toInt() + 1) + ".jpg"
                    }
                }
            }
        } catch (e: Exception) {
        }
        val c = MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE))
        c.addRow(arrayOf<Any>(name, f.length()))
        return c
    }

    override fun getType(uri: Uri): String? =
        if (uri.lastPathSegment?.endsWith(".pdf") == true) "application/pdf" else "image/jpeg"

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?): Int = 0
}
