package com.inkwave.app

import android.content.Context
import android.graphics.Bitmap
import com.google.ai.edge.litert.DataType
import com.google.ai.edge.litert.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Finds the person in a photo with a small on device model (Google selfie segmenter, Apache 2.0). Nothing leaves the phone. */
object IdSegmenter {
    const val ASSET = "models/selfie_segmenter.tflite"

    fun available(c: Context): Boolean = try { c.assets.open(ASSET).close(); true } catch (e: Exception) { false }

    /** One value 0..1 per pixel of [bmp]: how likely it is that the pixel belongs to the person. Null if it fails. */
    fun probability(c: Context, bmp: Bitmap, stop: () -> Unit = {}): FloatArray? {
        var interp: Interpreter? = null
        try {
            val bytes = c.assets.open(ASSET).use { it.readBytes() }
            val model = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
            model.put(bytes)
            model.rewind()
            interp = Interpreter(model, Interpreter.Options().setNumThreads(2))
            val inT = interp.getInputTensor(0)
            val ish = inT.shape()
            val ih = ish[1]
            val iw = ish[2]
            val small = Bitmap.createScaledBitmap(bmp, iw, ih, true)
            val px = IntArray(iw * ih)
            small.getPixels(px, 0, iw, 0, 0, iw, ih)
            if (small !== bmp) small.recycle()
            val floatIn = inT.dataType() == DataType.FLOAT32
            val inp = ByteBuffer.allocateDirect(iw * ih * 3 * (if (floatIn) 4 else 1)).order(ByteOrder.nativeOrder())
            for (v in px) {
                val r = (v shr 16) and 255
                val g = (v shr 8) and 255
                val b = v and 255
                if (floatIn) { inp.putFloat(r / 255f); inp.putFloat(g / 255f); inp.putFloat(b / 255f) }
                else { inp.put(r.toByte()); inp.put(g.toByte()); inp.put(b.toByte()) }
            }
            inp.rewind()
            stop()
            val osh = interp.getOutputTensor(0).shape()
            val oh = osh[1]
            val ow = osh[2]
            val oc = if (osh.size > 3) osh[3] else 1
            val out = ByteBuffer.allocateDirect(oh * ow * oc * 4).order(ByteOrder.nativeOrder())
            interp.run(inp, out)
            stop()
            out.rewind()
            val fb = out.asFloatBuffer()
            val prob = FloatArray(oh * ow)
            for (i in 0 until oh * ow) {
                var v = 0f
                for (k in 0 until oc) {
                    val x = fb.get()
                    if (k == oc - 1) v = x
                }
                prob[i] = v
            }
            // Some builds give raw scores instead of probabilities.
            var lo = Float.MAX_VALUE
            var hi = -Float.MAX_VALUE
            for (v in prob) { if (v < lo) lo = v; if (v > hi) hi = v }
            if (lo < -0.01f || hi > 1.01f) for (i in prob.indices) prob[i] = (1.0 / (1.0 + Math.exp(-prob[i].toDouble()))).toFloat()
            for (i in prob.indices) prob[i] = prob[i].coerceIn(0f, 1f)
            return Matte.upscale(prob, ow, oh, bmp.width, bmp.height)
        } catch (e: JobCancelled) {
            throw e
        } catch (e: Throwable) { Diag.handle(e);
            return null
        } finally {
            try { interp?.close() } catch (e: Throwable) { Diag.handle(e); }
        }
    }
}
