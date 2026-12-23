package com.inkwave.desktop

import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage

/** Picture clean up for scanned pages, written in plain Java2D so it needs no extra libraries. */
object ImageFilters {
    const val ORIGINAL = 0
    const val MAGIC = 1
    const val SHADOWS = 2
    const val SHARP = 3
    const val DOCUMENT = 4
    const val BW = 5

    private fun rgb(img: BufferedImage): IntArray = img.getRGB(0, 0, img.width, img.height, null, 0, img.width)

    private fun image(px: IntArray, w: Int, h: Int): BufferedImage = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).also { it.setRGB(0, 0, w, h, px, 0, w) }

    /** Box blur of one channel using running sums. radius in pixels. */
    fun blur(src: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        val rr = r.coerceAtLeast(1)
        val tmp = FloatArray(src.size)
        for (y in 0 until h) {
            var sum = 0f; val row = y * w
            for (x in -rr..rr) sum += src[row + x.coerceIn(0, w - 1)]
            for (x in 0 until w) {
                tmp[row + x] = sum / (2 * rr + 1)
                sum += src[row + (x + rr + 1).coerceIn(0, w - 1)] - src[row + (x - rr).coerceIn(0, w - 1)]
            }
        }
        val out = FloatArray(src.size)
        for (x in 0 until w) {
            var sum = 0f
            for (y in -rr..rr) sum += tmp[y.coerceIn(0, h - 1) * w + x]
            for (y in 0 until h) {
                out[y * w + x] = sum / (2 * rr + 1)
                sum += tmp[(y + rr + 1).coerceIn(0, h - 1) * w + x] - tmp[(y - rr).coerceIn(0, h - 1) * w + x]
            }
        }
        return out
    }

    private fun gray(px: IntArray): FloatArray = FloatArray(px.size) { val c = px[it]; 0.299f * ((c shr 16) and 255) + 0.587f * ((c shr 8) and 255) + 0.114f * (c and 255) }

    /** Divides out the uneven light, so shadows and tinted paper turn white. */
    fun shadowsOut(img: BufferedImage): BufferedImage {
        val w = img.width; val h = img.height
        val px = rgb(img)
        val g = gray(px)
        var bg = blur(g, w, h, maxOf(8, maxOf(w, h) / 24))
        bg = blur(bg, w, h, maxOf(4, maxOf(w, h) / 48))
        val out = IntArray(px.size)
        for (i in px.indices) {
            val s = 255f / bg[i].coerceAtLeast(40f)
            val c = px[i]
            val r = (((c shr 16) and 255) * s).toInt().coerceIn(0, 255)
            val gg = (((c shr 8) and 255) * s).toInt().coerceIn(0, 255)
            val b = ((c and 255) * s).toInt().coerceIn(0, 255)
            out[i] = (r shl 16) or (gg shl 8) or b
        }
        return image(out, w, h)
    }

    private fun curve(v: Int, black: Float, gamma: Float): Int {
        val t = ((v - black) / (255f - black)).coerceIn(0f, 1f)
        return (Math.pow(t.toDouble(), gamma.toDouble()).toFloat() * 255f).toInt().coerceIn(0, 255)
    }

    private fun map(img: BufferedImage, f: (Int, Int, Int) -> Int): BufferedImage {
        val px = rgb(img)
        for (i in px.indices) { val c = px[i]; px[i] = f((c shr 16) and 255, (c shr 8) and 255, c and 255) }
        return image(px, img.width, img.height)
    }

    fun unsharp(img: BufferedImage, amount: Float, radius: Int): BufferedImage {
        val w = img.width; val h = img.height
        val px = rgb(img)
        val ch = Array(3) { k -> FloatArray(px.size) { ((px[it] shr (16 - 8 * k)) and 255).toFloat() } }
        val bl = Array(3) { blur(ch[it], w, h, radius) }
        val out = IntArray(px.size)
        for (i in px.indices) {
            var c = 0
            for (k in 0..2) c = (c shl 8) or (ch[k][i] + amount * (ch[k][i] - bl[k][i])).toInt().coerceIn(0, 255)
            out[i] = c
        }
        return image(out, w, h)
    }

    fun blackAndWhite(img: BufferedImage): BufferedImage {
        val w = img.width; val h = img.height
        val g = gray(rgb(img))
        val mean = blur(g, w, h, maxOf(6, maxOf(w, h) / 40))
        val out = IntArray(g.size) { if (g[it] < mean[it] * 0.92f - 2f) 0 else 0xFFFFFF }
        return image(out, w, h)
    }

    fun apply(img: BufferedImage, look: Int): BufferedImage = when (look) {
        MAGIC -> map(shadowsOut(img)) { r, g, b ->
            val m = (r + g + b) / 3
            val rr = (m + (r - m) * 1.3f).toInt().coerceIn(0, 255); val gg = (m + (g - m) * 1.3f).toInt().coerceIn(0, 255); val bb = (m + (b - m) * 1.3f).toInt().coerceIn(0, 255)
            (curve(rr, 20f, 0.9f) shl 16) or (curve(gg, 20f, 0.9f) shl 8) or curve(bb, 20f, 0.9f)
        }
        SHADOWS -> shadowsOut(img)
        SHARP -> unsharp(map(shadowsOut(img)) { r, g, b -> (curve(r, 30f, 1f) shl 16) or (curve(g, 30f, 1f) shl 8) or curve(b, 30f, 1f) }, 1.4f, 2)
        DOCUMENT -> map(shadowsOut(img)) { r, g, b -> val v = curve(((r + g + b) / 3), 35f, 1.1f); (v shl 16) or (v shl 8) or v }
        BW -> blackAndWhite(img)
        else -> img
    }

    /** Angle in degrees (about -6 to 6) that makes text lines horizontal. 0 when it is unsure. */
    fun skewAngle(img: BufferedImage): Float {
        val s = 700.0 / maxOf(img.width, img.height)
        val w = maxOf(1, (img.width * minOf(1.0, s)).toInt()); val h = maxOf(1, (img.height * minOf(1.0, s)).toInt())
        val small = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = small.createGraphics(); g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR); g.drawImage(img, 0, 0, w, h, null); g.dispose()
        val gr = gray(rgb(small))
        val mean = blur(gr, w, h, maxOf(6, w / 20))
        val xs = ArrayList<Int>(); val ys = ArrayList<Int>()
        for (y in 0 until h) for (x in 0 until w) if (gr[y * w + x] < mean[y * w + x] * 0.8f) { xs.add(x); ys.add(y) }
        if (xs.size < 200) return 0f
        val step = maxOf(1, xs.size / 40000)
        var best = 0f; var bestScore = -1.0; var zeroScore = 0.0
        var a = -6f
        while (a <= 6f) {
            val sin = Math.sin(Math.toRadians(a.toDouble())); val cos = Math.cos(Math.toRadians(a.toDouble()))
            val bins = IntArray(h * 2 + 4)
            var i = 0
            while (i < xs.size) { val yy = (ys[i] * cos - xs[i] * sin).toInt() + h; if (yy in bins.indices) bins[yy]++; i += step }
            var sc = 0.0; for (b in bins) sc += b.toDouble() * b
            if (Math.abs(a) < 0.01f) zeroScore = sc
            if (sc > bestScore) { bestScore = sc; best = a }
            a += 0.25f
        }
        return if (bestScore > zeroScore * 1.03) best else 0f
    }

    fun rotate(img: BufferedImage, degrees: Float): BufferedImage {
        if (Math.abs(degrees) < 0.05f) return img
        val out = BufferedImage(img.width, img.height, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics()
        g.color = java.awt.Color.WHITE; g.fillRect(0, 0, out.width, out.height)
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        g.transform(AffineTransform.getRotateInstance(Math.toRadians(-degrees.toDouble()), img.width / 2.0, img.height / 2.0))
        g.drawImage(img, 0, 0, null); g.dispose()
        return out
    }

    fun deskew(img: BufferedImage): BufferedImage = rotate(img, skewAngle(img))
}
