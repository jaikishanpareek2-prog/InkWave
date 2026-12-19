package com.inkwave.app

import android.graphics.Bitmap
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * The scan filters, done with OpenCV (the same library that finds the page edges).
 * Ids: 0 Original, 1 Auto, 2 Document, 3 Black and white, 4 Strong black and white, 5 Receipt,
 * 6 Whiteboard, 7 Book, 8 Vivid, 9 Soft, 10 Warm, 11 Cool, 12 Grey, 13 Sepia,
 * 14 Magic colour, 15 Shadows out, 16 Sharp text.
 * Most paper filters start by "flattening": the paper colour is estimated on a small copy,
 * smoothed, and divided out, so shadows and uneven light disappear before the contrast is set.
 */
object CvFilters {
    const val COUNT = 17

    internal val ready: Boolean by lazy {
        try { OpenCVLoader.initLocal() } catch (e: Throwable) { Diag.handle(e); false }
    }

    fun apply(src: Bitmap, f: Int): Bitmap {
        if (f <= 0 || f >= COUNT) return src
        if (src.width < 16 || src.height < 16) return src
        if (!ready) return src
        val keep = ArrayList<Mat>()
        fun m(): Mat { val x = Mat(); keep.add(x); return x }
        try {
            val rgba = m()
            Utils.bitmapToMat(src, rgba)
            val rgb = m()
            Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)
            val out = when (f) {
                1 -> auto(rgb, ::m)
                2 -> document(rgb, ::m)
                3 -> blackWhite(rgb, ::m, 1.0)
                4 -> blackWhite(rgb, ::m, 0.55)
                5 -> receipt(rgb, ::m)
                6 -> whiteboard(rgb, ::m)
                7 -> book(rgb, ::m)
                8 -> vivid(rgb, ::m)
                9 -> soft(rgb, ::m)
                10 -> gains(rgb, ::m, 1.07, 1.0, 0.90)
                11 -> gains(rgb, ::m, 0.93, 1.0, 1.08)
                12 -> grey(rgb, ::m)
                14 -> magicColour(rgb, ::m)
                15 -> shadowsOut(rgb, ::m)
                16 -> sharpText(rgb, ::m)
                else -> sepia(rgb, ::m)
            }
            val back = m()
            Imgproc.cvtColor(out, back, Imgproc.COLOR_RGB2RGBA)
            val bmp = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
            Utils.matToBitmap(back, bmp)
            return bmp
        } finally {
            for (x in keep) x.release()
        }
    }

    /**
     * Hand adjustments on top of any filter. [a] = brightness -100..100, contrast -100..100,
     * sharpness 0..100, shadow removal 0..100. All zero returns the picture unchanged.
     */
    fun adjust(src: Bitmap, a: IntArray): Bitmap {
        if (a.size < 4 || a.all { it == 0 }) return src
        if (src.width < 16 || src.height < 16 || !ready) return src
        val keep = ArrayList<Mat>()
        fun m(): Mat { val x = Mat(); keep.add(x); return x }
        try {
            val rgba = m()
            Utils.bitmapToMat(src, rgba)
            var cur = m()
            Imgproc.cvtColor(rgba, cur, Imgproc.COLOR_RGBA2RGB)
            if (a[3] > 0) cur = flatten(cur, ::m, a[3].coerceIn(0, 100) / 100.0, true)
            if (a[0] != 0 || a[1] != 0) {
                val alpha = 1.0 + a[1].coerceIn(-100, 100) / 100.0 * 0.6
                val beta = a[0].coerceIn(-100, 100) * 0.6 + 128.0 * (1.0 - alpha)
                val o = m()
                cur.convertTo(o, -1, alpha, beta)
                cur = o
            }
            if (a[2] > 0) cur = sharpen(cur, a[2].coerceIn(0, 100) / 100.0 * 1.5, ::m)
            val back = m()
            Imgproc.cvtColor(cur, back, Imgproc.COLOR_RGB2RGBA)
            val bmp = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
            Utils.matToBitmap(back, bmp)
            return bmp
        } finally {
            for (x in keep) x.release()
        }
    }

    /** Straightens a slightly tilted page (up to 8 degrees) by finding the angle where the text lines are sharpest. */
    fun deskew(src: Bitmap): Bitmap {
        if (src.width < 64 || src.height < 64 || !ready) return src
        val keep = ArrayList<Mat>()
        fun m(): Mat { val x = Mat(); keep.add(x); return x }
        try {
            val rgba = m()
            Utils.bitmapToMat(src, rgba)
            val g = m()
            Imgproc.cvtColor(rgba, g, Imgproc.COLOR_RGBA2GRAY)
            val sc = min(1.0, 700.0 / max(g.cols(), g.rows()))
            val small = m()
            Imgproc.resize(g, small, Size(), sc, sc, Imgproc.INTER_AREA)
            val bin = m()
            Imgproc.GaussianBlur(small, small, Size(3.0, 3.0), 0.0)
            Imgproc.threshold(small, bin, 0.0, 255.0, Imgproc.THRESH_BINARY_INV or Imgproc.THRESH_OTSU)
            val ink = Core.countNonZero(bin).toDouble() / (bin.cols() * bin.rows())
            if (ink < 0.004 || ink > 0.45) return src
            fun score(deg: Double): Double {
                val rot = m()
                val mat = Imgproc.getRotationMatrix2D(org.opencv.core.Point(bin.cols() / 2.0, bin.rows() / 2.0), deg, 1.0)
                Imgproc.warpAffine(bin, rot, mat, bin.size(), Imgproc.INTER_NEAREST)
                mat.release()
                val rows = m()
                Core.reduce(rot, rows, 1, Core.REDUCE_SUM, CvType.CV_32S)
                val buf = IntArray(rows.rows())
                rows.get(0, 0, buf)
                var sum = 0.0
                for (v in buf) sum += v
                val mean = sum / buf.size
                var varr = 0.0
                for (v in buf) varr += (v - mean) * (v - mean)
                return varr
            }
            var best = 0.0
            var bestScore = score(0.0)
            var a = -8.0
            while (a <= 8.0) { val sc2 = score(a); if (sc2 > bestScore) { bestScore = sc2; best = a }; a += 0.5 }
            val c0 = best
            a = c0 - 0.5
            while (a <= c0 + 0.5) { val sc2 = score(a); if (sc2 > bestScore) { bestScore = sc2; best = a }; a += 0.1 }
            if (Math.abs(best) < 0.3) return src
            val full = m()
            Utils.bitmapToMat(src, full)
            val mat = Imgproc.getRotationMatrix2D(org.opencv.core.Point(full.cols() / 2.0, full.rows() / 2.0), best, 1.0)
            val out = m()
            Imgproc.warpAffine(full, out, mat, full.size(), Imgproc.INTER_LINEAR, Core.BORDER_CONSTANT, Scalar(255.0, 255.0, 255.0, 255.0))
            mat.release()
            val bmp = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
            Utils.matToBitmap(out, bmp)
            return bmp
        } finally {
            for (x in keep) x.release()
        }
    }

    // ---------- building blocks ----------

    private fun odd(v: Int): Int { val a = max(3, v); return if (a % 2 == 0) a + 1 else a }

    /** Divides out the paper colour: shadows and uneven light go, paper turns white. */
    private fun flatten(src: Mat, m: () -> Mat, strength: Double = 1.0, wide: Boolean = false): Mat {
        val longSide = max(src.cols(), src.rows())
        val scale = if (longSide > 700) 700.0 / longSide else 1.0
        val small = m()
        if (scale < 1.0) Imgproc.resize(src, small, Size(), scale, scale, Imgproc.INTER_AREA) else src.copyTo(small)
        val k = odd(((if (wide) 0.09 else 0.045) * max(small.cols(), small.rows())).toInt())
        val kern = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(k.toDouble(), k.toDouble()))
        val closed = m()
        Imgproc.dilate(small, closed, kern)
        kern.release()
        val smooth = m()
        Imgproc.medianBlur(closed, smooth, odd(k))
        Imgproc.GaussianBlur(smooth, smooth, Size(0.0, 0.0), max(1.0, k / 3.0))
        val bg = m()
        Imgproc.resize(smooth, bg, src.size(), 0.0, 0.0, Imgproc.INTER_LINEAR)
        val out = m()
        Core.divide(src, bg, out, 255.0)
        if (strength >= 0.999) return out
        val mix = m()
        Core.addWeighted(out, strength, src, 1.0 - strength, 0.0, mix)
        return mix
    }

    private fun gray(src: Mat, m: () -> Mat): Mat { val g = m(); Imgproc.cvtColor(src, g, Imgproc.COLOR_RGB2GRAY); return g }

    /** The grey level below which `frac` of the pixels lie, measured on a small copy. */
    private fun percentile(g: Mat, frac: Double, m: () -> Mat): Int {
        val s = m()
        val sc = min(1.0, 256.0 / max(g.cols(), g.rows()))
        Imgproc.resize(g, s, Size(), sc, sc, Imgproc.INTER_AREA)
        val n = (s.total()).toInt()
        val buf = ByteArray(n)
        s.get(0, 0, buf)
        val hist = IntArray(256)
        for (b in buf) hist[b.toInt() and 255]++
        val target = (n * frac).toInt()
        var acc = 0
        for (i in 0..255) { acc += hist[i]; if (acc >= target) return i }
        return 255
    }

    private fun levels(src: Mat, lo: Int, hi: Int, m: () -> Mat): Mat {
        val out = m()
        val span = max(8, hi - lo).toDouble()
        src.convertTo(out, -1, 255.0 / span, -lo * 255.0 / span)
        return out
    }

    private fun gamma(src: Mat, g: Double, m: () -> Mat): Mat {
        val lut = Mat(1, 256, CvType.CV_8U)
        val b = ByteArray(256) { i -> (255.0 * (i / 255.0).pow(g)).toInt().coerceIn(0, 255).toByte() }
        lut.put(0, 0, b)
        val out = m()
        Core.LUT(src, lut, out)
        lut.release()
        return out
    }

    private fun sharpen(src: Mat, amount: Double, m: () -> Mat): Mat {
        val blur = m()
        Imgproc.GaussianBlur(src, blur, Size(0.0, 0.0), 1.6)
        val out = m()
        Core.addWeighted(src, 1.0 + amount, blur, -amount, 0.0, out)
        return out
    }

    private fun clahe(g: Mat, clip: Double, m: () -> Mat): Mat {
        val c = Imgproc.createCLAHE(clip, Size(8.0, 8.0))
        val out = m()
        c.apply(g, out)
        return out
    }

    /** CLAHE on the lightness channel only, so colours stay true. */
    private fun localContrast(src: Mat, clip: Double, m: () -> Mat): Mat {
        val lab = m()
        Imgproc.cvtColor(src, lab, Imgproc.COLOR_RGB2Lab)
        val ch = ArrayList<Mat>()
        Core.split(lab, ch)
        val l2 = clahe(ch[0], clip, m)
        ch[0].release()
        ch[0] = l2
        val merged = m()
        Core.merge(ch, merged)
        val out = m()
        Imgproc.cvtColor(merged, out, Imgproc.COLOR_Lab2RGB)
        for (i in 1 until ch.size) ch[i].release()
        return out
    }

    private fun saturate(src: Mat, factor: Double, m: () -> Mat): Mat {
        val hsv = m()
        Imgproc.cvtColor(src, hsv, Imgproc.COLOR_RGB2HSV)
        val ch = ArrayList<Mat>()
        Core.split(hsv, ch)
        ch[1].convertTo(ch[1], -1, factor, 0.0)
        val merged = m()
        Core.merge(ch, merged)
        for (c in ch) c.release()
        val out = m()
        Imgproc.cvtColor(merged, out, Imgproc.COLOR_HSV2RGB)
        return out
    }

    private fun toRgb(g: Mat, m: () -> Mat): Mat { val o = m(); Imgproc.cvtColor(g, o, Imgproc.COLOR_GRAY2RGB); return o }

    // ---------- the filters ----------

    private fun auto(src: Mat, m: () -> Mat): Mat {
        val flat = flatten(src, m, 0.6, true)
        val g = gray(flat, m)
        val lo = percentile(g, 0.01, m)
        val hi = percentile(g, 0.995, m)
        val stretched = levels(flat, min(lo, 60), max(hi, 190), m)
        return localContrast(stretched, 1.6, m)
    }

    private fun document(src: Mat, m: () -> Mat): Mat {
        val flat = flatten(src, m)
        val g = gray(flat, m)
        val lo = percentile(g, 0.02, m)
        val stretched = levels(flat, min(lo, 110), 250, m)
        val dark = gamma(stretched, 1.15, m)
        return sharpen(dark, 0.7, m)
    }

    /** Pure black and white. `soft` below 1 keeps more faint strokes. */
    private fun blackWhite(src: Mat, m: () -> Mat, soft: Double): Mat {
        val flat = flatten(src, m)
        val g = gray(flat, m)
        val smooth = m()
        Imgproc.medianBlur(g, smooth, 3)
        val block = odd((max(src.cols(), src.rows()) * (if (soft < 1.0) 0.012 else 0.02)).toInt())
        val bin = m()
        Imgproc.adaptiveThreshold(smooth, bin, 255.0, Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY, block, if (soft < 1.0) 5.0 else 12.0)
        if (soft < 1.0) {
            val clean = m()
            Imgproc.medianBlur(bin, clean, 3)
            return toRgb(clean, m)
        }
        return toRgb(bin, m)
    }

    private fun receipt(src: Mat, m: () -> Mat): Mat {
        val g = gray(src, m)
        val boosted = clahe(g, 3.0, m)
        val flat = flatten(toRgb(boosted, m), m)
        val fg = gray(flat, m)
        val lo = percentile(fg, 0.06, m)
        val stretched = levels(fg, min(lo + 10, 150), 235, m)
        return sharpen(toRgb(gamma(stretched, 0.85, m), m), 0.8, m)
    }

    private fun whiteboard(src: Mat, m: () -> Mat): Mat {
        val flat = flatten(src, m, 1.0, true)
        val g = gray(flat, m)
        val lo = percentile(g, 0.03, m)
        val stretched = levels(flat, min(lo, 140), 245, m)
        return sharpen(saturate(stretched, 1.35, m), 0.5, m)
    }

    private fun book(src: Mat, m: () -> Mat): Mat {
        val flat = flatten(src, m, 0.85, true)
        val g = gray(flat, m)
        val lo = percentile(g, 0.02, m)
        return levels(flat, min(lo, 90), 250, m)
    }

    private fun vivid(src: Mat, m: () -> Mat): Mat {
        val lc = localContrast(src, 1.8, m)
        return sharpen(saturate(lc, 1.4, m), 0.4, m)
    }

    private fun soft(src: Mat, m: () -> Mat): Mat {
        val lifted = gamma(src, 0.9, m)
        val calm = m()
        lifted.convertTo(calm, -1, 0.92, 12.0)
        return saturate(calm, 0.88, m)
    }

    private fun gains(src: Mat, m: () -> Mat, r: Double, g: Double, b: Double): Mat {
        val out = m()
        Core.multiply(src, Scalar(r, g, b, 1.0), out)
        val moved = m()
        Core.add(out, Scalar(4.0, 4.0, 4.0, 0.0), moved)
        return moved
    }

    /** Colour kept, paper turned white, light made even, colours lifted. Like the "magic colour" of the big scanner apps. */
    private fun magicColour(src: Mat, m: () -> Mat): Mat {
        val flat = flatten(src, m, 1.0, true)
        val g = gray(flat, m)
        val lo = percentile(g, 0.015, m)
        val stretched = levels(flat, min(lo, 100), 245, m)
        return sharpen(saturate(stretched, 1.25, m), 0.6, m)
    }

    /** Only the shadows and uneven light go; the picture is not made harder or brighter. */
    private fun shadowsOut(src: Mat, m: () -> Mat): Mat {
        val flat = flatten(src, m, 1.0, true)
        val soft = m()
        Core.addWeighted(flat, 0.92, src, 0.08, 0.0, soft)
        return soft
    }

    /** Grey page with clean white paper and crisp dark text, but still smooth, not pure black and white. */
    private fun sharpText(src: Mat, m: () -> Mat): Mat {
        val flat = flatten(src, m)
        val g = gray(flat, m)
        val lo = percentile(g, 0.03, m)
        val stretched = levels(g, min(lo + 5, 130), 235, m)
        val dark = gamma(stretched, 1.3, m)
        return sharpen(toRgb(dark, m), 1.1, m)
    }

    private fun grey(src: Mat, m: () -> Mat): Mat = toRgb(gray(src, m), m)

    private fun sepia(src: Mat, m: () -> Mat): Mat {
        val k = Mat(3, 3, CvType.CV_32F)
        k.put(0, 0, floatArrayOf(
            0.393f, 0.769f, 0.189f,
            0.349f, 0.686f, 0.168f,
            0.272f, 0.534f, 0.131f
        ))
        val out = m()
        Core.transform(src, out, k)
        k.release()
        return out
    }
}
