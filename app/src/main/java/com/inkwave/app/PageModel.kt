package com.inkwave.app

import android.content.Context
import android.graphics.Bitmap
import com.google.ai.edge.litert.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Small on device model that marks which pixels are the page (FairScan segmentation model, GPLv3).
 * Input 256 x 256 RGB (ImageNet normalised), output one score per pixel. Nothing leaves the phone.
 */
object PageModel {
    const val ASSET = "models/fairscan_segmentation.tflite"
    const val SIDE = 256
    private val lock = Any()
    private var interp: Interpreter? = null
    private var broken = false

    /** A 256 x 256 mask, 255 where the page is, or null if the model is missing or fails. */
    fun mask(c: Context, px: IntArray, w: Int, h: Int): ByteArray? = synchronized(lock) {
        if (broken) return null
        try {
            var it = interp
            if (it == null) {
                val bytes = c.applicationContext.assets.open(ASSET).use { s -> s.readBytes() }
                val mb = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
                mb.put(bytes)
                mb.rewind()
                it = Interpreter(mb, Interpreter.Options().setNumThreads(2))
                interp = it
            }
            val src = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
            val small = Bitmap.createScaledBitmap(src, SIDE, SIDE, true)
            val sp = IntArray(SIDE * SIDE)
            small.getPixels(sp, 0, SIDE, 0, 0, SIDE, SIDE)
            if (small !== src) small.recycle()
            src.recycle()
            val inp = ByteBuffer.allocateDirect(SIDE * SIDE * 3 * 4).order(ByteOrder.nativeOrder())
            val mean = floatArrayOf(0.485f, 0.456f, 0.406f)
            val sd = floatArrayOf(0.229f, 0.224f, 0.225f)
            for (v in sp) {
                inp.putFloat((((v shr 16) and 255) / 255f - mean[0]) / sd[0])
                inp.putFloat((((v shr 8) and 255) / 255f - mean[1]) / sd[1])
                inp.putFloat(((v and 255) / 255f - mean[2]) / sd[2])
            }
            inp.rewind()
            val out = ByteBuffer.allocateDirect(SIDE * SIDE * 4).order(ByteOrder.nativeOrder())
            it.run(inp, out)
            out.rewind()
            val fb = out.asFloatBuffer()
            val m = ByteArray(SIDE * SIDE)
            for (i in m.indices) m[i] = if (fb.get() > 0f) 255.toByte() else 0
            m
        } catch (e: Throwable) { Diag.handle(e);
            if (e is java.io.IOException) broken = true
            null
        }
    }
}
