package com.inkwave.app

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min

// Quiet blur check, runs on the phone only. It looks at the middle of the page and says "blurry"
// only when the page has real content (text or drawing) and its edges are soft.
object BlurCheck {
    fun isBlurry(src: Bitmap): Boolean {
        return try {
            val w0 = src.width
            val h0 = src.height
            if (w0 < 120 || h0 < 120) return false
            val cx = (w0 * 0.15f).toInt()
            val cy = (h0 * 0.15f).toInt()
            val crop = Bitmap.createBitmap(src, cx, cy, min(max(60, (w0 * 0.7f).toInt()), w0 - cx), min(max(60, (h0 * 0.7f).toInt()), h0 - cy))
            val sc = min(1f, 900f / max(crop.width, crop.height))
            val sm = if (sc < 1f) Bitmap.createScaledBitmap(crop, max(16, (crop.width * sc).toInt()), max(16, (crop.height * sc).toInt()), true) else crop
            val w = sm.width
            val h = sm.height
            val px = IntArray(w * h)
            sm.getPixels(px, 0, w, 0, 0, w, h)
            val g = FloatArray(w * h)
            var mean = 0.0
            for (i in px.indices) {
                val p = px[i]
                val v = 0.299f * ((p shr 16) and 255) + 0.587f * ((p shr 8) and 255) + 0.114f * (p and 255)
                g[i] = v
                mean += v
            }
            mean /= px.size
            var varSum = 0.0
            for (i in g.indices) {
                val d = g[i] - mean
                varSum += d * d
            }
            val std2 = varSum / px.size
            if (std2 < 400.0) return false
            var s1 = 0.0
            var s2 = 0.0
            var n = 0
            for (y in 1 until h - 1) {
                for (x in 1 until w - 1) {
                    val i = y * w + x
                    val l = 4f * g[i] - g[i - 1] - g[i + 1] - g[i - w] - g[i + w]
                    s1 += l
                    s2 += l * l
                    n++
                }
            }
            if (n == 0) return false
            val m = s1 / n
            val lapVar = s2 / n - m * m
            lapVar / std2 < 0.45
        } catch (e: Throwable) { Diag.handle(e);
            false
        }
    }
}
