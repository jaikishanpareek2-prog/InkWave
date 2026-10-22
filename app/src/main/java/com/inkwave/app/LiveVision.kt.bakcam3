package com.inkwave.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.view.View
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// Smart camera V1: looks at small camera frames in the background, finds the page
// with PageFinder, smooths the corners and tells the overlay what to draw.
// Everything stays on the phone. No internet, no AI model.

// Calms the corners so the outline does not jump.
// state: 0 searching, 1 document found, 2 ready (page is steady)
class CornerSmoother {
    var state = 0
        private set
    private var cur: FloatArray? = null
    private var hits = 0
    private var misses = 0
    private var jumps = 0
    private var steady = 0

    fun reset() {
        cur = null
        state = 0
        hits = 0
        misses = 0
        jumps = 0
        steady = 0
    }

    fun corners(): FloatArray? {
        val c = cur ?: return null
        return c.copyOf()
    }

    fun feed(found: FloatArray?) {
        if (found == null || found.size < 8) {
            hits = 0
            jumps = 0
            misses++
            if (misses > 3) {
                cur = null
                steady = 0
                state = 0
            }
            return
        }
        misses = 0
        val p = cur
        if (p == null) {
            hits++
            if (hits >= 2) {
                cur = found.copyOf()
                steady = 0
                jumps = 0
                state = 1
            }
            return
        }
        var d = 0f
        for (i in 0 until 8) d = max(d, abs(found[i] - p[i]))
        if (d > 0.18f) {
            jumps++
            steady = 0
            if (state == 2) state = 1
            if (jumps >= 2) {
                cur = found.copyOf()
                jumps = 0
                state = 1
            }
            return
        }
        jumps = 0
        for (i in 0 until 8) p[i] = p[i] + (found[i] - p[i]) * 0.4f
        if (d < 0.03f) {
            if (steady < 10) steady++
        } else if (d > 0.06f) {
            steady = 0
        } else if (steady > 0) {
            steady--
        }
        state = if (steady >= 4 || (state == 2 && steady >= 2)) 2 else 1
    }
}

// Own thread, about 5 looks per second, slow frames are simply skipped.
class LiveDetector(private val onUpdate: (FloatArray?, Int) -> Unit) {
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private val smoother = CornerSmoother()
    private var lastRun = 0L
    @Volatile
    var orient = 90
    @Volatile
    private var running = false

    fun start() {
        if (thread != null) return
        val t = HandlerThread("inkwave-live")
        t.start()
        thread = t
        handler = Handler(t.looper)
        smoother.reset()
        running = true
    }

    fun stop() {
        running = false
        try {
            thread?.quitSafely()
        } catch (e: Exception) {
        }
        thread = null
        handler = null
    }

    fun attach(r: ImageReader) {
        val h = handler ?: return
        r.setOnImageAvailableListener({ rd -> frame(rd) }, h)
    }

    private fun frame(r: ImageReader) {
        val img = try {
            r.acquireLatestImage()
        } catch (e: Exception) {
            null
        }
        if (img == null) return
        try {
            val now = System.currentTimeMillis()
            if (!running || now - lastRun < 200L) return
            lastRun = now
            val bmp = grayBitmap(img, orient) ?: return
            val found = try {
                PageFinder.find(bmp)
            } catch (e: Throwable) {
                null
            }
            bmp.recycle()
            smoother.feed(found)
            onUpdate(smoother.corners(), smoother.state)
        } catch (e: Throwable) {
        } finally {
            try {
                img.close()
            } catch (e: Exception) {
            }
        }
    }

    // Takes the Y (brightness) plane, makes it small (about 320 px) and turns it upright.
    private fun grayBitmap(img: Image, rot: Int): Bitmap? {
        val pl = img.planes
        if (pl.isEmpty()) return null
        val p = pl[0]
        val buf = p.buffer
        val rs = p.rowStride
        val ps = p.pixelStride
        val sw = img.width
        val sh = img.height
        val step = max(1, max(sw, sh) / 320)
        val w = sw / step
        val h = sh / step
        if (w < 32 || h < 32) return null
        var ow = w
        var oh = h
        if (rot == 90 || rot == 270) {
            ow = h
            oh = w
        }
        val px = IntArray(ow * oh)
        for (oy in 0 until oh) {
            for (ox in 0 until ow) {
                var x = ox
                var y = oy
                when (rot) {
                    90 -> {
                        x = oy
                        y = h - 1 - ox
                    }
                    180 -> {
                        x = w - 1 - ox
                        y = h - 1 - oy
                    }
                    270 -> {
                        x = w - 1 - oy
                        y = ox
                    }
                }
                val idx = (y * step) * rs + (x * step) * ps
                val g = buf.get(idx).toInt() and 255
                px[oy * ow + ox] = (0xFF shl 24) or (g shl 16) or (g shl 8) or g
            }
        }
        val bm = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
        bm.setPixels(px, 0, ow, 0, 0, ow, oh)
        return bm
    }
}

// Soft outline that glides to the page, with a small status label.
// It only shows what was found. It cannot be touched.
class DocOverlay(ctx: Context) : View(ctx) {
    @Volatile
    private var target: FloatArray? = null
    @Volatile
    private var liveState = 0
    private var shown: FloatArray? = null
    private var vis = 0f
    @Volatile
    var labels: Array<String> = arrayOf("Searching", "Document found", "Ready")
    private val fillP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lineP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pillP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dotP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val box = RectF()

    init {
        fillP.style = Paint.Style.FILL
        lineP.style = Paint.Style.STROKE
        lineP.strokeJoin = Paint.Join.ROUND
        pillP.style = Paint.Style.FILL
        pillP.color = Color.argb(140, 0, 0, 0)
        dotP.style = Paint.Style.FILL
        textP.color = Color.WHITE
        textP.textAlign = Paint.Align.CENTER
    }

    fun setTarget(c: FloatArray?, s: Int) {
        target = c
        liveState = s
        postInvalidateOnAnimation()
    }

    override fun onDraw(cv: Canvas) {
        val dn = resources.displayMetrics.density
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val t = target
        var again = false
        if (t != null) {
            var s = shown
            if (s == null) {
                s = t.copyOf()
                shown = s
            }
            for (i in 0 until 8) {
                val dl = t[i] - s[i]
                if (abs(dl) > 0.001f) {
                    s[i] = s[i] + dl * 0.3f
                    again = true
                } else {
                    s[i] = t[i]
                }
            }
            if (vis < 1f) {
                vis = min(1f, vis + 0.15f)
                again = true
            }
        } else {
            if (vis > 0f) {
                vis = max(0f, vis - 0.12f)
                again = true
            }
            if (vis <= 0f) shown = null
        }
        val st = liveState
        val s2 = shown
        if (s2 != null && vis > 0f) {
            val col = if (st == 2) Color.rgb(74, 222, 128) else Color.rgb(255, 200, 87)
            path.reset()
            path.moveTo(s2[0] * w, s2[1] * h)
            path.lineTo(s2[2] * w, s2[3] * h)
            path.lineTo(s2[4] * w, s2[5] * h)
            path.lineTo(s2[6] * w, s2[7] * h)
            path.close()
            fillP.color = col
            fillP.alpha = (vis * 50f).toInt()
            cv.drawPath(path, fillP)
            lineP.color = col
            lineP.strokeWidth = 3f * dn
            lineP.alpha = (vis * 255f).toInt()
            cv.drawPath(path, lineP)
        }
        val lb = labels
        val label = lb[st.coerceIn(0, lb.size - 1)]
        textP.textSize = 13f * dn
        val tw = textP.measureText(label)
        val ph = 30f * dn
        val pw = tw + 44f * dn
        val cx = w / 2f
        val cy = h - 44f * dn
        box.set(cx - pw / 2f, cy - ph / 2f, cx + pw / 2f, cy + ph / 2f)
        cv.drawRoundRect(box, ph / 2f, ph / 2f, pillP)
        dotP.color = when (st) {
            2 -> Color.rgb(74, 222, 128)
            1 -> Color.rgb(255, 200, 87)
            else -> Color.rgb(180, 180, 180)
        }
        cv.drawCircle(box.left + 16f * dn, cy, 5f * dn, dotP)
        cv.drawText(label, cx + 8f * dn, cy + textP.textSize * 0.35f, textP)
        if (again) postInvalidateOnAnimation()
    }
}
