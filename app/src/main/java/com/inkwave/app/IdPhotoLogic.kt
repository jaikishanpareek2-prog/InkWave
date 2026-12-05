package com.inkwave.app

/** One photo size. Millimetres, printed at 300 dpi. */
class IdSize(val wMm: Float, val hMm: Float, val en: String, val ru: String) {
    val label: String get() = fmt(wMm) + " × " + fmt(hMm) + " mm"
    val aspect: Float get() = wMm / hMm
    private fun fmt(v: Float) = if (v == v.toInt().toFloat()) v.toInt().toString() else v.toString()
}

class IdBg(val rgb: Int, val en: String, val ru: String)

object IdPhoto {
    const val DPI = 300
    val SIZES = listOf(
        IdSize(35f, 45f, "Europe, UK, Russia, most visas", "Европа, Британия, Россия, большинство виз"),
        IdSize(51f, 51f, "2 × 2 inch: USA, India", "2 × 2 дюйма: США, Индия"),
        IdSize(33f, 48f, "China passport", "Паспорт Китая"),
        IdSize(50f, 70f, "Canada", "Канада"),
        IdSize(40f, 50f, "Many visas and permits", "Многие визы и пропуска"),
        IdSize(30f, 40f, "Many ID cards", "Многие удостоверения"),
        IdSize(25f, 35f, "Small ID and school cards", "Маленькие удостоверения и школьные карты")
    )
    val BGS = listOf(
        IdBg(0xFFFFFF, "White", "Белый"),
        IdBg(0xE6E6E6, "Light grey", "Светло серый"),
        IdBg(0xD3E4F5, "Light blue", "Светло голубой"),
        IdBg(0x438EDB, "Blue", "Синий"),
        IdBg(0xD0212F, "Red", "Красный")
    )

    fun px(mm: Float): Int = Math.round(mm * DPI / 25.4f).coerceAtLeast(1)
}

/** Turns the model's person probability into a clean cut out. Pure maths, so it can be tested. */
object Matte {
    fun smoothstep(e0: Float, e1: Float, x: Float): Float {
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** Bilinear resize of a float image. */
    fun upscale(src: FloatArray, sw: Int, sh: Int, dw: Int, dh: Int): FloatArray {
        val out = FloatArray(dw * dh)
        if (sw == dw && sh == dh) { System.arraycopy(src, 0, out, 0, out.size); return out }
        val fx = sw.toFloat() / dw
        val fy = sh.toFloat() / dh
        for (y in 0 until dh) {
            val gy = ((y + 0.5f) * fy - 0.5f).coerceIn(0f, (sh - 1).toFloat())
            val y0 = gy.toInt()
            val y1 = minOf(y0 + 1, sh - 1)
            val ty = gy - y0
            for (x in 0 until dw) {
                val gx = ((x + 0.5f) * fx - 0.5f).coerceIn(0f, (sw - 1).toFloat())
                val x0 = gx.toInt()
                val x1 = minOf(x0 + 1, sw - 1)
                val tx = gx - x0
                val a = src[y0 * sw + x0] * (1 - tx) + src[y0 * sw + x1] * tx
                val b = src[y1 * sw + x0] * (1 - tx) + src[y1 * sw + x1] * tx
                out[y * dw + x] = a * (1 - ty) + b * ty
            }
        }
        return out
    }

    /** Mean over a (2r+1) square, shrinking at the borders. */
    fun box(src: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        val tmp = FloatArray(w * h)
        val out = FloatArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            var sum = 0.0
            for (x in 0..minOf(r, w - 1)) sum += src[row + x]
            for (x in 0 until w) {
                val lo = maxOf(0, x - r)
                val hi = minOf(w - 1, x + r)
                tmp[row + x] = (sum / (hi - lo + 1)).toFloat()
                if (x + r + 1 <= w - 1) sum += src[row + x + r + 1]
                if (x - r >= 0) sum -= src[row + x - r]
            }
        }
        for (x in 0 until w) {
            var sum = 0.0
            for (y in 0..minOf(r, h - 1)) sum += tmp[y * w + x]
            for (y in 0 until h) {
                val lo = maxOf(0, y - r)
                val hi = minOf(h - 1, y + r)
                out[y * w + x] = (sum / (hi - lo + 1)).toFloat()
                if (y + r + 1 <= h - 1) sum += tmp[(y + r + 1) * w + x]
                if (y - r >= 0) sum -= tmp[(y - r) * w + x]
            }
        }
        return out
    }

    /** Guided filter (He et al.): makes the soft mask follow the real edges of the photo. */
    fun guided(guide: FloatArray, p: FloatArray, w: Int, h: Int, r: Int, eps: Float): FloatArray {
        val n = w * h
        val mI = box(guide, w, h, r)
        val mp = box(p, w, h, r)
        val ii = FloatArray(n) { guide[it] * guide[it] }
        val ip = FloatArray(n) { guide[it] * p[it] }
        val cI = box(ii, w, h, r)
        val cIp = box(ip, w, h, r)
        val a = FloatArray(n)
        val b = FloatArray(n)
        for (i in 0 until n) {
            val v = cI[i] - mI[i] * mI[i]
            val cov = cIp[i] - mI[i] * mp[i]
            a[i] = cov / (v + eps)
            b[i] = mp[i] - a[i] * mI[i]
        }
        val ma = box(a, w, h, r)
        val mb = box(b, w, h, r)
        return FloatArray(n) { (ma[it] * guide[it] + mb[it]).coerceIn(0f, 1f) }
    }

    fun luma(px: IntArray): FloatArray = FloatArray(px.size) {
        val c = px[it]
        (0.299f * ((c shr 16) and 255) + 0.587f * ((c shr 8) and 255) + 0.114f * (c and 255)) / 255f
    }

    /** edge 0..1: higher cuts a little closer to the person, which removes a light halo. */
    fun alpha(p: FloatArray, edge: Float): FloatArray {
        val centre = 0.35f + 0.3f * edge.coerceIn(0f, 1f)
        return FloatArray(p.size) { smoothstep(centre - 0.12f, centre + 0.12f, p[it]) }
    }

    /** Person over a flat colour. Result is opaque ARGB. */
    fun compose(px: IntArray, alpha: FloatArray, bg: Int): IntArray {
        val br = (bg shr 16) and 255
        val bgc = (bg shr 8) and 255
        val bb = bg and 255
        return IntArray(px.size) {
            val a = alpha[it]
            val c = px[it]
            val r = Math.round(((c shr 16) and 255) * a + br * (1 - a))
            val g = Math.round(((c shr 8) and 255) * a + bgc * (1 - a))
            val b = Math.round((c and 255) * a + bb * (1 - a))
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }
}

/** Where the photo frame sits on the picture. */
object IdCrop {
    /**
     * The picture covers the frame at zoom 1. panX and panY move the picture, in frame widths and heights.
     * Returns left, top, right, bottom in picture pixels (may reach outside the picture).
     */
    fun rect(imgW: Int, imgH: Int, aspect: Float, zoom: Float, panX: Float, panY: Float): FloatArray {
        // Work in a frame that is aspect wide and 1 high.
        val cover = maxOf(aspect / imgW, 1f / imgH)
        val s = cover * zoom
        val cx = imgW / 2f - panX * aspect / s
        val cy = imgH / 2f - panY * 1f / s
        val hw = aspect / s / 2f
        val hh = 1f / s / 2f
        return floatArrayOf(cx - hw, cy - hh, cx + hw, cy + hh)
    }
}

/** Copies of one photo on a sheet of paper. */
object IdSheet {
    class Plan(val sheetWmm: Float, val sheetHmm: Float, val cols: Int, val rows: Int, val x0: Float, val y0: Float, val photoW: Float, val photoH: Float, val gap: Float) {
        val count: Int get() = cols * rows
    }

    fun plan(sheetW: Float, sheetH: Float, pw: Float, ph: Float, margin: Float = 5f, gap: Float = 2f): Plan {
        fun fit(sw: Float, sh: Float): Plan {
            val cols = Math.floor(((sw - 2 * margin + gap) / (pw + gap)).toDouble()).toInt().coerceAtLeast(0)
            val rows = Math.floor(((sh - 2 * margin + gap) / (ph + gap)).toDouble()).toInt().coerceAtLeast(0)
            val usedW = cols * pw + (cols - 1).coerceAtLeast(0) * gap
            val usedH = rows * ph + (rows - 1).coerceAtLeast(0) * gap
            return Plan(sw, sh, cols, rows, (sw - usedW) / 2f, (sh - usedH) / 2f, pw, ph, gap)
        }
        val a = fit(sheetW, sheetH)
        val b = fit(sheetH, sheetW)
        return if (b.count > a.count) b else a
    }
}

/** Writes the print density into a JPEG so it prints at the right size. */
object Jfif {
    fun setDpi(jpeg: ByteArray, dpi: Int): ByteArray {
        if (jpeg.size < 20) return jpeg
        val isJfif = (jpeg[0].toInt() and 255) == 0xFF && (jpeg[1].toInt() and 255) == 0xD8 &&
            (jpeg[2].toInt() and 255) == 0xFF && (jpeg[3].toInt() and 255) == 0xE0 &&
            jpeg[6].toInt() == 'J'.code && jpeg[7].toInt() == 'F'.code && jpeg[8].toInt() == 'I'.code && jpeg[9].toInt() == 'F'.code
        if (!isJfif) return jpeg
        val out = jpeg.copyOf()
        out[13] = 1
        out[14] = (dpi shr 8).toByte(); out[15] = dpi.toByte()
        out[16] = (dpi shr 8).toByte(); out[17] = dpi.toByte()
        return out
    }
}
