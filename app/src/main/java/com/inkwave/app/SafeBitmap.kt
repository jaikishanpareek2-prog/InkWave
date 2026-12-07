package com.inkwave.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory

/** Loads pictures without running a small phone out of memory. */
object SafeBitmap {
    const val MAX_SIDE = 2600

    fun sampleSize(w: Int, h: Int, maxSide: Int = MAX_SIDE): Int = ImageBounds.sampleSize(w, h, maxSide)

    fun decode(path: String, maxSide: Int = MAX_SIDE): Bitmap? {
        return try {
            val o = BitmapFactory.Options()
            o.inJustDecodeBounds = true
            BitmapFactory.decodeFile(path, o)
            val d = BitmapFactory.Options()
            d.inSampleSize = sampleSize(o.outWidth, o.outHeight, maxSide)
            val b = BitmapFactory.decodeFile(path, d) ?: return null
            // Sampling only halves, so finish with an exact fit: the longest side is never above maxSide.
            val f = ImageBounds.fit(b.width, b.height, maxSide)
            if (f[0] == b.width && f[1] == b.height) b else {
                val sc = Bitmap.createScaledBitmap(b, f[0], f[1], true)
                if (sc !== b) b.recycle()
                sc
            }
        } catch (e: Throwable) { Diag.handle(e);
            null
        }
    }
}
