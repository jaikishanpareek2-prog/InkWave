package com.inkwave.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import android.view.animation.LinearInterpolator

// A little page with a glowing aqua beam that sweeps down it, over and over.
class ScanBeamView(context: Context) : View(context) {
    private val dp = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rr = RectF()
    private val rr2 = RectF()
    private val clip = Path()
    private var t = 0f
    var bgColor: Int = Color.rgb(20, 18, 58)
    var beamColor: Int = Color.rgb(46, 230, 197)
    private var anim: ValueAnimator? = null
    private val widths = floatArrayOf(0.9f, 1f, 0.78f, 0.96f, 0.6f, 1f, 0.84f, 0.92f, 0.7f, 0.98f, 0.55f)

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val a = ValueAnimator.ofFloat(0f, 1f)
        a.duration = 1800L
        a.repeatCount = ValueAnimator.INFINITE
        a.interpolator = LinearInterpolator()
        a.addUpdateListener { v ->
            t = v.animatedValue as Float
            invalidate()
        }
        anim = a
        a.start()
    }

    override fun onDetachedFromWindow() {
        anim?.cancel()
        anim = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        p.style = Paint.Style.FILL
        p.color = bgColor
        rr.set(0f, 0f, w, h)
        c.drawRoundRect(rr, 14f * dp, 14f * dp, p)
        val pl = w * 0.16f
        val pr = w * 0.84f
        val pt = 14f * dp
        val pb = h - 14f * dp
        rr.set(pl, pt, pr, pb)
        p.color = Color.rgb(244, 241, 250)
        c.drawRoundRect(rr, 6f * dp, 6f * dp, p)
        c.save()
        clip.reset()
        clip.addRoundRect(rr, 6f * dp, 6f * dp, Path.Direction.CW)
        c.clipPath(clip)
        p.color = Color.rgb(201, 195, 226)
        val lh = 6f * dp
        val gap = 11f * dp
        val inner = (pr - pl) - 24f * dp
        var y = pt + 14f * dp
        for (k in widths.indices) {
            if (y + lh > pb - 6f * dp) break
            rr2.set(pl + 12f * dp, y, pl + 12f * dp + inner * widths[k], y + lh)
            c.drawRoundRect(rr2, lh / 2f, lh / 2f, p)
            y += lh + gap
        }
        val by = pt + (pb - pt) * t
        p.color = (beamColor and 0x00FFFFFF) or (56 shl 24)
        c.drawRect(pl, by - 44f * dp, pr, by, p)
        p.color = beamColor
        c.drawRect(pl, by - 1.5f * dp, pr, by + 1.5f * dp, p)
        c.restore()
    }
}
