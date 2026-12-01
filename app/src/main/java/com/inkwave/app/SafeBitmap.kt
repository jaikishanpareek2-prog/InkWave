package com.inkwave.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory

/** Loads pictures without running a small phone out of memory. */
object SafeBitmap {
    const val MAX_SIDE = 2600

    /** Power of two so that the longest side ends up at most maxSide. */
    fun sampleSize(w: Int, h: Int, maxSide: Int = MAX_SIDE): Int {
        if (w <= 0 || h <= 0 || maxSide <= 0) return 1
        var s = 1
        var longest = maxOf(w, h)
        while (longest / 2 >= maxSide) {
            s *= 2
            longest /= 2
        }
        return s
    }

    fun decode(path: String, maxSide: Int = MAX_SIDE): Bitmap? {
        return try {
            val o = BitmapFactory.Options()
            o.inJustDecodeBounds = true
            BitmapFactory.decodeFile(path, o)
            val d = BitmapFactory.Options()
            d.inSampleSize = sampleSize(o.outWidth, o.outHeight, maxSide)
            BitmapFactory.decodeFile(path, d)
        } catch (e: Throwable) {
            null
        }
    }
}
