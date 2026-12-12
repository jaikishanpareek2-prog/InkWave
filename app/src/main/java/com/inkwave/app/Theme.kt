package com.inkwave.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils

// InkWave look: Material 3 Expressive style (dark, rounded, scalloped "cookie" shapes).
// Everything is drawn in code, no extra libraries.
object Mx {
    // Colors follow the saved InkWave theme and the phone's light or dark mode.
    @Volatile private var appCtx: Context? = null
    @Volatile private var cache: InkColors? = null
    @Volatile private var cacheNight = false
    @Volatile private var cacheVer = -1
    @Volatile private var ver = 0
    private val fallback: InkColors by lazy { buildInkColors(ThemeConfig(), true, false, null) }

    fun attach(ctx: Context) {
        appCtx = ctx.applicationContext
        cache = null
    }

    fun invalidate() {
        ver++
        cache = null
    }

    private fun night(c: Context): Boolean =
        (c.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    private fun cur(): InkColors {
        val ctx = appCtx ?: return fallback
        val n = night(ctx)
        val c = cache
        if (c != null && cacheNight == n && cacheVer == ver) return c
        val cfg = ThemeStore.load(ctx)
        val dark = when (cfg.mode) {
            ThemeMode.SYSTEM -> n
            ThemeMode.LIGHT -> false
            else -> true
        }
        val built = buildInkColors(cfg, dark, cfg.mode == ThemeMode.OLED, ctx)
        cache = built
        cacheNight = n
        cacheVer = ver
        return built
    }

    val isDark: Boolean get() = cur().dark
    fun signature(): Int {
        val c = cur()
        return c.bg.toArgb() * 31 + c.primary.toArgb() + (if (c.dark) 1 else 0)
    }

    val BG: Int get() = cur().bg.toArgb()
    val SURFACE: Int get() = cur().surface2.toArgb()
    val SURFACE_HI: Int get() = cur().surface3.toArgb()
    val INDIGO_CARD: Int get() = cur().primaryContainer.toArgb()
    val PRIMARY: Int get() = cur().primary.toArgb()
    val ON_PRIMARY: Int get() = cur().onPrimary.toArgb()
    val PRIMARY_DEEP: Int get() = ColorUtils.blendARGB(PRIMARY, ON_PRIMARY, 0.18f)
    val TEXT: Int get() = cur().text.toArgb()
    val SUBTLE: Int get() = cur().subtle.toArgb()
    val OUTLINE: Int get() = cur().outline.toArgb()
    private val TONES = intArrayOf(
        Color.rgb(197, 192, 255),
        Color.rgb(255, 188, 172),
        Color.rgb(168, 228, 205),
        Color.rgb(160, 208, 255),
        Color.rgb(255, 226, 150),
        Color.rgb(240, 180, 235)
    )

    fun tone(i: Int): Int {
        val t = TONES[((i % TONES.size) + TONES.size) % TONES.size]
        if (isDark) return t
        // light mode: deeper tones so white pictures stay readable
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(t, hsl)
        hsl[1] = hsl[1].coerceAtLeast(0.50f)
        hsl[2] = 0.42f
        return ColorUtils.HSLToColor(hsl)
    }

    fun dp(c: Context, v: Int): Int = (v * c.resources.displayMetrics.density).toInt()

    fun medium(): Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
}

// A soft scalloped circle (the "cookie") around a point.
fun cookiePath(p: Path, cx: Float, cy: Float, r: Float, lobes: Int, amp: Float) {
    p.reset()
    val n = 140
    for (i in 0..n) {
        val a = i * 2.0 * PI / n
        val rr = r * (1.0 + amp * cos(lobes * a))
        val x = (cx + rr * cos(a)).toFloat()
        val y = (cy + rr * sin(a)).toFloat()
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
}

// Draws the tool pictures (same drawings as before, now shared).
class GlyphPainter {
    private val g = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    fun draw(c: Canvas, k: Int, x: Float, y: Float, s: Float, col: Int) {
        g.color = col
        g.style = Paint.Style.STROKE
        g.strokeWidth = s * 0.075f
        g.strokeCap = Paint.Cap.ROUND
        g.strokeJoin = Paint.Join.ROUND
        val rr = s * 0.06f
        when (k) {
            0 -> {
                c.drawRoundRect(x + 0.24f * s, y + 0.22f * s, x + 0.60f * s, y + 0.66f * s, rr, rr, g)
                c.drawRoundRect(x + 0.40f * s, y + 0.34f * s, x + 0.76f * s, y + 0.78f * s, rr, rr, g)
            }
            1 -> {
                c.drawRoundRect(x + 0.26f * s, y + 0.22f * s, x + 0.74f * s, y + 0.78f * s, rr, rr, g)
                for (i in 0 until 4) {
                    c.drawLine(x + 0.5f * s, y + (0.27f + i * 0.14f) * s, x + 0.5f * s, y + (0.34f + i * 0.14f) * s, g)
                }
            }
            2 -> {
                c.drawArc(RectF(x + 0.26f * s, y + 0.26f * s, x + 0.74f * s, y + 0.74f * s), 40f, 270f, false, g)
                c.drawLine(x + 0.654f * s, y + 0.316f * s, x + 0.80f * s, y + 0.30f * s, g)
                c.drawLine(x + 0.654f * s, y + 0.316f * s, x + 0.66f * s, y + 0.17f * s, g)
            }
            3 -> {
                c.drawLine(x + 0.36f * s, y + 0.72f * s, x + 0.36f * s, y + 0.28f * s, g)
                c.drawLine(x + 0.36f * s, y + 0.28f * s, x + 0.27f * s, y + 0.38f * s, g)
                c.drawLine(x + 0.36f * s, y + 0.28f * s, x + 0.45f * s, y + 0.38f * s, g)
                c.drawLine(x + 0.64f * s, y + 0.28f * s, x + 0.64f * s, y + 0.72f * s, g)
                c.drawLine(x + 0.64f * s, y + 0.72f * s, x + 0.55f * s, y + 0.62f * s, g)
                c.drawLine(x + 0.64f * s, y + 0.72f * s, x + 0.73f * s, y + 0.62f * s, g)
            }
            4 -> {
                c.drawRoundRect(x + 0.2f * s, y + 0.26f * s, x + 0.8f * s, y + 0.74f * s, rr, rr, g)
                c.drawCircle(x + 0.38f * s, y + 0.43f * s, s * 0.06f, g)
                c.drawLine(x + 0.2f * s, y + 0.7f * s, x + 0.45f * s, y + 0.5f * s, g)
                c.drawLine(x + 0.45f * s, y + 0.5f * s, x + 0.6f * s, y + 0.62f * s, g)
                c.drawLine(x + 0.6f * s, y + 0.62f * s, x + 0.7f * s, y + 0.55f * s, g)
                c.drawLine(x + 0.7f * s, y + 0.55f * s, x + 0.8f * s, y + 0.64f * s, g)
            }
            5 -> {
                c.drawRoundRect(x + 0.26f * s, y + 0.18f * s, x + 0.74f * s, y + 0.56f * s, rr, rr, g)
                c.drawLine(x + 0.5f * s, y + 0.62f * s, x + 0.5f * s, y + 0.84f * s, g)
                c.drawLine(x + 0.5f * s, y + 0.84f * s, x + 0.4f * s, y + 0.74f * s, g)
                c.drawLine(x + 0.5f * s, y + 0.84f * s, x + 0.6f * s, y + 0.74f * s, g)
            }
            6 -> {
                c.drawLine(x + 0.5f * s, y + 0.18f * s, x + 0.5f * s, y + 0.40f * s, g)
                c.drawLine(x + 0.5f * s, y + 0.40f * s, x + 0.4f * s, y + 0.30f * s, g)
                c.drawLine(x + 0.5f * s, y + 0.40f * s, x + 0.6f * s, y + 0.30f * s, g)
                c.drawLine(x + 0.5f * s, y + 0.82f * s, x + 0.5f * s, y + 0.60f * s, g)
                c.drawLine(x + 0.5f * s, y + 0.60f * s, x + 0.4f * s, y + 0.70f * s, g)
                c.drawLine(x + 0.5f * s, y + 0.60f * s, x + 0.6f * s, y + 0.70f * s, g)
                c.drawLine(x + 0.28f * s, y + 0.5f * s, x + 0.72f * s, y + 0.5f * s, g)
            }
            7 -> {
                path.reset()
                path.moveTo(x + 0.5f * s, y + 0.2f * s)
                path.cubicTo(x + 0.8f * s, y + 0.52f * s, x + 0.72f * s, y + 0.8f * s, x + 0.5f * s, y + 0.8f * s)
                path.cubicTo(x + 0.28f * s, y + 0.8f * s, x + 0.2f * s, y + 0.52f * s, x + 0.5f * s, y + 0.2f * s)
                path.close()
                c.drawPath(path, g)
            }
            8 -> {
                c.drawLine(x + 0.40f * s, y + 0.24f * s, x + 0.36f * s, y + 0.76f * s, g)
                c.drawLine(x + 0.62f * s, y + 0.24f * s, x + 0.58f * s, y + 0.76f * s, g)
                c.drawLine(x + 0.24f * s, y + 0.42f * s, x + 0.78f * s, y + 0.42f * s, g)
                c.drawLine(x + 0.22f * s, y + 0.60f * s, x + 0.76f * s, y + 0.60f * s, g)
            }
            9 -> {
                c.drawRoundRect(x + 0.26f * s, y + 0.46f * s, x + 0.74f * s, y + 0.80f * s, rr, rr, g)
                c.drawArc(RectF(x + 0.34f * s, y + 0.2f * s, x + 0.66f * s, y + 0.66f * s), 180f, 180f, false, g)
            }
            10 -> {
                c.drawRoundRect(x + 0.26f * s, y + 0.46f * s, x + 0.74f * s, y + 0.80f * s, rr, rr, g)
                c.drawArc(RectF(x + 0.34f * s, y + 0.12f * s, x + 0.66f * s, y + 0.58f * s), 180f, 150f, false, g)
                c.drawLine(x + 0.34f * s, y + 0.35f * s, x + 0.34f * s, y + 0.46f * s, g)
            }
            12 -> {
                c.drawLine(x + 0.30f * s, y + 0.72f * s, x + 0.70f * s, y + 0.30f * s, g)
                c.drawLine(x + 0.70f * s, y + 0.30f * s, x + 0.80f * s, y + 0.40f * s, g)
                c.drawLine(x + 0.80f * s, y + 0.40f * s, x + 0.40f * s, y + 0.82f * s, g)
                c.drawLine(x + 0.40f * s, y + 0.82f * s, x + 0.24f * s, y + 0.86f * s, g)
                c.drawLine(x + 0.24f * s, y + 0.86f * s, x + 0.30f * s, y + 0.72f * s, g)
            }
            13 -> {
                c.drawRoundRect(x + 0.30f * s, y + 0.18f * s, x + 0.70f * s, y + 0.40f * s, rr, rr, g)
                c.drawRoundRect(x + 0.18f * s, y + 0.40f * s, x + 0.82f * s, y + 0.66f * s, rr, rr, g)
                c.drawRoundRect(x + 0.30f * s, y + 0.58f * s, x + 0.70f * s, y + 0.84f * s, rr, rr, g)
                c.drawCircle(x + 0.72f * s, y + 0.49f * s, s * 0.022f, g)
            }
            14 -> {
                c.drawRoundRect(x + 0.24f * s, y + 0.16f * s, x + 0.76f * s, y + 0.84f * s, rr, rr, g)
                c.drawLine(x + 0.34f * s, y + 0.28f * s, x + 0.66f * s, y + 0.28f * s, g)
                c.drawLine(x + 0.24f * s, y + 0.42f * s, x + 0.76f * s, y + 0.42f * s, g)
                c.drawLine(x + 0.24f * s, y + 0.62f * s, x + 0.76f * s, y + 0.62f * s, g)
                c.drawLine(x + 0.50f * s, y + 0.42f * s, x + 0.50f * s, y + 0.84f * s, g)
            }
            15 -> {
                c.drawRoundRect(x + 0.26f * s, y + 0.18f * s, x + 0.74f * s, y + 0.82f * s, rr, rr, g)
                c.drawLine(x + 0.39f * s, y + 0.41f * s, x + 0.61f * s, y + 0.63f * s, g)
                c.drawLine(x + 0.61f * s, y + 0.41f * s, x + 0.39f * s, y + 0.63f * s, g)
            }
            16 -> {
                c.drawRoundRect(x + 0.24f * s, y + 0.16f * s, x + 0.76f * s, y + 0.84f * s, rr, rr, g)
                c.drawLine(x + 0.36f * s, y + 0.34f * s, x + 0.64f * s, y + 0.34f * s, g)
                c.drawLine(x + 0.50f * s, y + 0.34f * s, x + 0.50f * s, y + 0.62f * s, g)
                c.drawLine(x + 0.36f * s, y + 0.72f * s, x + 0.58f * s, y + 0.72f * s, g)
            }
            19 -> {
                c.drawRoundRect(x + 0.22f * s, y + 0.18f * s, x + 0.78f * s, y + 0.82f * s, rr, rr, g)
                c.drawCircle(x + 0.38f * s, y + 0.36f * s, s * 0.06f, g)
                c.drawLine(x + 0.26f * s, y + 0.74f * s, x + 0.50f * s, y + 0.50f * s, g)
                c.drawLine(x + 0.50f * s, y + 0.50f * s, x + 0.60f * s, y + 0.60f * s, g)
                c.drawLine(x + 0.56f * s, y + 0.44f * s, x + 0.72f * s, y + 0.60f * s, g)
            }
            20 -> {
                c.drawRoundRect(x + 0.24f * s, y + 0.16f * s, x + 0.76f * s, y + 0.84f * s, rr, rr, g)
                c.drawCircle(x + 0.50f * s, y + 0.40f * s, s * 0.10f, g)
                path.reset()
                path.moveTo(x + 0.32f * s, y + 0.74f * s)
                path.cubicTo(x + 0.34f * s, y + 0.56f * s, x + 0.66f * s, y + 0.56f * s, x + 0.68f * s, y + 0.74f * s)
                c.drawPath(path, g)
            }
            11 -> {
                c.drawLine(x + 0.22f * s, y + 0.46f * s, x + 0.32f * s, y + 0.56f * s, g)
                c.drawLine(x + 0.32f * s, y + 0.46f * s, x + 0.22f * s, y + 0.56f * s, g)
                c.drawLine(x + 0.22f * s, y + 0.76f * s, x + 0.78f * s, y + 0.76f * s, g)
                path.reset()
                path.moveTo(x + 0.38f * s, y + 0.60f * s)
                path.cubicTo(x + 0.44f * s, y + 0.28f * s, x + 0.52f * s, y + 0.28f * s, x + 0.52f * s, y + 0.54f * s)
                path.cubicTo(x + 0.52f * s, y + 0.72f * s, x + 0.62f * s, y + 0.34f * s, x + 0.78f * s, y + 0.46f * s)
                c.drawPath(path, g)
            }
            17 -> {
                c.drawLine(x + 0.30f * s, y + 0.18f * s, x + 0.30f * s, y + 0.70f * s, g)
                c.drawLine(x + 0.30f * s, y + 0.70f * s, x + 0.82f * s, y + 0.70f * s, g)
                c.drawLine(x + 0.18f * s, y + 0.30f * s, x + 0.70f * s, y + 0.30f * s, g)
                c.drawLine(x + 0.70f * s, y + 0.30f * s, x + 0.70f * s, y + 0.82f * s, g)
            }
            18 -> {
                c.drawRoundRect(x + 0.18f * s, y + 0.26f * s, x + 0.46f * s, y + 0.74f * s, rr, rr, g)
                c.drawRoundRect(x + 0.54f * s, y + 0.26f * s, x + 0.82f * s, y + 0.74f * s, rr, rr, g)
            }
            21 -> {
                c.drawRoundRect(x + 0.20f * s, y + 0.20f * s, x + 0.42f * s, y + 0.42f * s, rr, rr, g)
                c.drawRoundRect(x + 0.58f * s, y + 0.20f * s, x + 0.80f * s, y + 0.42f * s, rr, rr, g)
                c.drawRoundRect(x + 0.20f * s, y + 0.58f * s, x + 0.42f * s, y + 0.80f * s, rr, rr, g)
                c.drawCircle(x + 0.62f * s, y + 0.62f * s, s * 0.025f, g)
                c.drawCircle(x + 0.76f * s, y + 0.62f * s, s * 0.025f, g)
                c.drawCircle(x + 0.62f * s, y + 0.76f * s, s * 0.025f, g)
                c.drawCircle(x + 0.76f * s, y + 0.76f * s, s * 0.025f, g)
            }
            22 -> {
                c.drawRoundRect(x + 0.24f * s, y + 0.16f * s, x + 0.76f * s, y + 0.84f * s, rr, rr, g)
                c.drawRoundRect(x + 0.34f * s, y + 0.30f * s, x + 0.44f * s, y + 0.40f * s, rr * 0.5f, rr * 0.5f, g)
                c.drawLine(x + 0.50f * s, y + 0.35f * s, x + 0.66f * s, y + 0.35f * s, g)
                c.drawRoundRect(x + 0.34f * s, y + 0.50f * s, x + 0.44f * s, y + 0.60f * s, rr * 0.5f, rr * 0.5f, g)
                c.drawLine(x + 0.50f * s, y + 0.55f * s, x + 0.66f * s, y + 0.55f * s, g)
                c.drawLine(x + 0.34f * s, y + 0.72f * s, x + 0.66f * s, y + 0.72f * s, g)
            }
            23 -> {
                c.drawRoundRect(x + 0.24f * s, y + 0.16f * s, x + 0.76f * s, y + 0.84f * s, rr, rr, g)
                c.drawCircle(x + 0.50f * s, y + 0.34f * s, s * 0.03f, g)
                c.drawLine(x + 0.50f * s, y + 0.46f * s, x + 0.50f * s, y + 0.68f * s, g)
            }
            24 -> {
                path.reset()
                path.moveTo(x + 0.30f * s, y + 0.70f * s)
                path.cubicTo(x + 0.12f * s, y + 0.70f * s, x + 0.12f * s, y + 0.46f * s, x + 0.32f * s, y + 0.46f * s)
                path.cubicTo(x + 0.32f * s, y + 0.26f * s, x + 0.64f * s, y + 0.24f * s, x + 0.68f * s, y + 0.44f * s)
                path.cubicTo(x + 0.88f * s, y + 0.44f * s, x + 0.90f * s, y + 0.70f * s, x + 0.70f * s, y + 0.70f * s)
                path.close()
                c.drawPath(path, g)
            }
            25 -> {
                path.reset()
                path.moveTo(x + 0.28f * s, y + 0.16f * s)
                path.lineTo(x + 0.72f * s, y + 0.16f * s)
                path.lineTo(x + 0.72f * s, y + 0.84f * s)
                path.lineTo(x + 0.6467f * s, y + 0.77f * s)
                path.lineTo(x + 0.5733f * s, y + 0.84f * s)
                path.lineTo(x + 0.50f * s, y + 0.77f * s)
                path.lineTo(x + 0.4267f * s, y + 0.84f * s)
                path.lineTo(x + 0.3533f * s, y + 0.77f * s)
                path.lineTo(x + 0.28f * s, y + 0.84f * s)
                path.close()
                c.drawPath(path, g)
                c.drawLine(x + 0.36f * s, y + 0.30f * s, x + 0.64f * s, y + 0.30f * s, g)
                c.drawLine(x + 0.36f * s, y + 0.44f * s, x + 0.56f * s, y + 0.44f * s, g)
            }
            26 -> {
                c.drawRoundRect(x + 0.20f * s, y + 0.24f * s, x + 0.62f * s, y + 0.36f * s, rr, rr, g)
                c.drawRoundRect(x + 0.20f * s, y + 0.44f * s, x + 0.62f * s, y + 0.56f * s, rr, rr, g)
                c.drawRoundRect(x + 0.20f * s, y + 0.64f * s, x + 0.62f * s, y + 0.76f * s, rr, rr, g)
                c.drawLine(x + 0.68f * s, y + 0.50f * s, x + 0.82f * s, y + 0.50f * s, g)
                c.drawLine(x + 0.76f * s, y + 0.43f * s, x + 0.82f * s, y + 0.50f * s, g)
                c.drawLine(x + 0.76f * s, y + 0.57f * s, x + 0.82f * s, y + 0.50f * s, g)
            }
            27 -> {
                c.drawArc(RectF(x + 0.22f * s, y + 0.22f * s, x + 0.78f * s, y + 0.78f * s), -60f, 290f, false, g)
                c.drawLine(x + 0.64f * s, y + 0.26f * s, x + 0.76f * s, y + 0.26f * s, g)
                c.drawLine(x + 0.64f * s, y + 0.26f * s, x + 0.64f * s, y + 0.38f * s, g)
                c.drawRoundRect(x + 0.40f * s, y + 0.38f * s, x + 0.60f * s, y + 0.62f * s, rr, rr, g)
            }
            28 -> {
                path.reset()
                path.moveTo(x + 0.18f * s, y + 0.28f * s)
                path.lineTo(x + 0.50f * s, y + 0.34f * s)
                path.lineTo(x + 0.50f * s, y + 0.78f * s)
                path.lineTo(x + 0.18f * s, y + 0.72f * s)
                path.close()
                c.drawPath(path, g)
                path.reset()
                path.moveTo(x + 0.82f * s, y + 0.28f * s)
                path.lineTo(x + 0.50f * s, y + 0.34f * s)
                path.lineTo(x + 0.50f * s, y + 0.78f * s)
                path.lineTo(x + 0.82f * s, y + 0.72f * s)
                path.close()
                c.drawPath(path, g)
            }
            29 -> {
                c.drawRoundRect(x + 0.24f * s, y + 0.16f * s, x + 0.76f * s, y + 0.84f * s, rr, rr, g)
                c.drawLine(x + 0.34f * s, y + 0.30f * s, x + 0.62f * s, y + 0.30f * s, g)
                val w0 = g.strokeWidth
                g.strokeWidth = w0 * 3.2f
                c.drawLine(x + 0.36f * s, y + 0.48f * s, x + 0.64f * s, y + 0.48f * s, g)
                g.strokeWidth = w0
                c.drawLine(x + 0.34f * s, y + 0.66f * s, x + 0.56f * s, y + 0.66f * s, g)
            }
            30 -> {
                c.drawLine(x + 0.18f * s, y + 0.74f * s, x + 0.32f * s, y + 0.28f * s, g)
                c.drawLine(x + 0.32f * s, y + 0.28f * s, x + 0.46f * s, y + 0.74f * s, g)
                c.drawLine(x + 0.23f * s, y + 0.58f * s, x + 0.41f * s, y + 0.58f * s, g)
                c.drawLine(x + 0.56f * s, y + 0.34f * s, x + 0.82f * s, y + 0.34f * s, g)
                c.drawLine(x + 0.74f * s, y + 0.27f * s, x + 0.82f * s, y + 0.34f * s, g)
                c.drawLine(x + 0.74f * s, y + 0.41f * s, x + 0.82f * s, y + 0.34f * s, g)
                c.drawLine(x + 0.56f * s, y + 0.66f * s, x + 0.82f * s, y + 0.66f * s, g)
                c.drawLine(x + 0.64f * s, y + 0.59f * s, x + 0.56f * s, y + 0.66f * s, g)
                c.drawLine(x + 0.64f * s, y + 0.73f * s, x + 0.56f * s, y + 0.66f * s, g)
            }
            31 -> {
                c.drawRoundRect(x + 0.16f * s, y + 0.22f * s, x + 0.45f * s, y + 0.78f * s, rr, rr, g)
                c.drawRoundRect(x + 0.55f * s, y + 0.22f * s, x + 0.84f * s, y + 0.78f * s, rr, rr, g)
                c.drawLine(x + 0.23f * s, y + 0.38f * s, x + 0.38f * s, y + 0.38f * s, g)
                c.drawLine(x + 0.23f * s, y + 0.52f * s, x + 0.38f * s, y + 0.52f * s, g)
                c.drawLine(x + 0.62f * s, y + 0.38f * s, x + 0.77f * s, y + 0.38f * s, g)
                c.drawLine(x + 0.62f * s, y + 0.52f * s, x + 0.72f * s, y + 0.52f * s, g)
            }
            32 -> {
                c.drawRoundRect(x + 0.24f * s, y + 0.16f * s, x + 0.76f * s, y + 0.84f * s, rr, rr, g)
                val w1 = g.strokeWidth
                g.strokeWidth = w1 * 2.4f
                c.drawLine(x + 0.34f * s, y + 0.28f * s, x + 0.66f * s, y + 0.28f * s, g)
                c.drawLine(x + 0.34f * s, y + 0.72f * s, x + 0.66f * s, y + 0.72f * s, g)
                g.strokeWidth = w1
                c.drawLine(x + 0.34f * s, y + 0.46f * s, x + 0.66f * s, y + 0.46f * s, g)
                c.drawLine(x + 0.34f * s, y + 0.57f * s, x + 0.58f * s, y + 0.57f * s, g)
            }
            33 -> {
                // bookmark ribbon with a line
                path.reset()
                path.moveTo(x + 0.34f * s, y + 0.16f * s)
                path.lineTo(x + 0.66f * s, y + 0.16f * s)
                path.lineTo(x + 0.66f * s, y + 0.84f * s)
                path.lineTo(x + 0.50f * s, y + 0.68f * s)
                path.lineTo(x + 0.34f * s, y + 0.84f * s)
                path.close()
                c.drawPath(path, g)
                c.drawLine(x + 0.42f * s, y + 0.32f * s, x + 0.58f * s, y + 0.32f * s, g)
            }
            34 -> {
                // loudspeaker with sound waves
                path.reset()
                path.moveTo(x + 0.16f * s, y + 0.40f * s)
                path.lineTo(x + 0.30f * s, y + 0.40f * s)
                path.lineTo(x + 0.46f * s, y + 0.26f * s)
                path.lineTo(x + 0.46f * s, y + 0.74f * s)
                path.lineTo(x + 0.30f * s, y + 0.60f * s)
                path.lineTo(x + 0.16f * s, y + 0.60f * s)
                path.close()
                c.drawPath(path, g)
                c.drawArc(RectF(x + 0.40f * s, y + 0.34f * s, x + 0.64f * s, y + 0.66f * s), -50f, 100f, false, g)
                c.drawArc(RectF(x + 0.40f * s, y + 0.22f * s, x + 0.80f * s, y + 0.78f * s), -50f, 100f, false, g)
            }
            35 -> {
                // page with text lines and an arrow leaving it
                c.drawRoundRect(x + 0.14f * s, y + 0.18f * s, x + 0.50f * s, y + 0.82f * s, rr, rr, g)
                c.drawLine(x + 0.22f * s, y + 0.34f * s, x + 0.42f * s, y + 0.34f * s, g)
                c.drawLine(x + 0.22f * s, y + 0.50f * s, x + 0.42f * s, y + 0.50f * s, g)
                c.drawLine(x + 0.22f * s, y + 0.66f * s, x + 0.34f * s, y + 0.66f * s, g)
                c.drawLine(x + 0.56f * s, y + 0.50f * s, x + 0.86f * s, y + 0.50f * s, g)
                c.drawLine(x + 0.74f * s, y + 0.38f * s, x + 0.86f * s, y + 0.50f * s, g)
                c.drawLine(x + 0.74f * s, y + 0.62f * s, x + 0.86f * s, y + 0.50f * s, g)
            }
            36 -> {
                // layers pressed flat: arrows from top and bottom meet a thick line
                c.drawLine(x + 0.22f * s, y + 0.50f * s, x + 0.78f * s, y + 0.50f * s, g)
                c.drawLine(x + 0.50f * s, y + 0.14f * s, x + 0.50f * s, y + 0.40f * s, g)
                c.drawLine(x + 0.40f * s, y + 0.30f * s, x + 0.50f * s, y + 0.40f * s, g)
                c.drawLine(x + 0.60f * s, y + 0.30f * s, x + 0.50f * s, y + 0.40f * s, g)
                c.drawLine(x + 0.50f * s, y + 0.86f * s, x + 0.50f * s, y + 0.60f * s, g)
                c.drawLine(x + 0.40f * s, y + 0.70f * s, x + 0.50f * s, y + 0.60f * s, g)
                c.drawLine(x + 0.60f * s, y + 0.70f * s, x + 0.50f * s, y + 0.60f * s, g)
            }
            37 -> {
                // globe
                c.drawCircle(x + 0.50f * s, y + 0.50f * s, 0.30f * s, g)
                c.drawOval(RectF(x + 0.38f * s, y + 0.20f * s, x + 0.62f * s, y + 0.80f * s), g)
                c.drawLine(x + 0.20f * s, y + 0.50f * s, x + 0.80f * s, y + 0.50f * s, g)
            }
            38 -> {
                // a page inside a larger frame with corner arrows
                c.drawRoundRect(x + 0.34f * s, y + 0.30f * s, x + 0.66f * s, y + 0.70f * s, rr, rr, g)
                c.drawLine(x + 0.16f * s, y + 0.16f * s, x + 0.28f * s, y + 0.28f * s, g)
                c.drawLine(x + 0.16f * s, y + 0.16f * s, x + 0.16f * s, y + 0.30f * s, g)
                c.drawLine(x + 0.16f * s, y + 0.16f * s, x + 0.30f * s, y + 0.16f * s, g)
                c.drawLine(x + 0.84f * s, y + 0.84f * s, x + 0.72f * s, y + 0.72f * s, g)
                c.drawLine(x + 0.84f * s, y + 0.84f * s, x + 0.84f * s, y + 0.70f * s, g)
                c.drawLine(x + 0.84f * s, y + 0.84f * s, x + 0.70f * s, y + 0.84f * s, g)
            }
            39 -> {
                // two pages, the back one crossed out
                c.drawRoundRect(x + 0.16f * s, y + 0.18f * s, x + 0.54f * s, y + 0.70f * s, rr, rr, g)
                c.drawLine(x + 0.24f * s, y + 0.30f * s, x + 0.46f * s, y + 0.58f * s, g)
                c.drawLine(x + 0.46f * s, y + 0.30f * s, x + 0.24f * s, y + 0.58f * s, g)
                c.drawRoundRect(x + 0.46f * s, y + 0.30f * s, x + 0.84f * s, y + 0.82f * s, rr, rr, g)
                c.drawLine(x + 0.54f * s, y + 0.46f * s, x + 0.76f * s, y + 0.46f * s, g)
                c.drawLine(x + 0.54f * s, y + 0.62f * s, x + 0.70f * s, y + 0.62f * s, g)
            }
            40 -> {
                // paper clip
                c.drawLine(x + 0.36f * s, y + 0.30f * s, x + 0.36f * s, y + 0.70f * s, g)
                c.drawArc(RectF(x + 0.36f * s, y + 0.56f * s, x + 0.64f * s, y + 0.84f * s), 180f, -180f, false, g)
                c.drawLine(x + 0.64f * s, y + 0.70f * s, x + 0.64f * s, y + 0.30f * s, g)
                c.drawArc(RectF(x + 0.50f * s, y + 0.16f * s, x + 0.64f * s, y + 0.44f * s), 180f, 180f, false, g)
                c.drawLine(x + 0.50f * s, y + 0.30f * s, x + 0.50f * s, y + 0.62f * s, g)
            }
            else -> {
                path.reset()
                path.moveTo(x + 0.2f * s, y + 0.66f * s)
                path.cubicTo(x + 0.3f * s, y + 0.36f * s, x + 0.4f * s, y + 0.80f * s, x + 0.5f * s, y + 0.54f * s)
                path.cubicTo(x + 0.6f * s, y + 0.30f * s, x + 0.7f * s, y + 0.70f * s, x + 0.8f * s, y + 0.44f * s)
                c.drawPath(path, g)
                c.drawLine(x + 0.2f * s, y + 0.82f * s, x + 0.8f * s, y + 0.82f * s, g)
            }
        }
    }
}

private val sharedGlyphs = GlyphPainter()

fun View.pressFx() {
    setOnTouchListener { v, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
        }
        false
    }
}

// A medium card with a cookie icon, a title and a small line.
class DuoCard(context: Context, private val title: String, private val sub: String, private val glyphId: Int,
              private val bg: Int, private val fg: Int, private val tone: Int, private val ink: Int) : View(context) {
    private val dp = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rf = RectF()
    private val glyphs = GlyphPainter()

    init {
        isClickable = true
        pressFx()
        contentDescription = title
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = 28f * dp
        p.style = Paint.Style.FILL
        p.color = bg
        rf.set(0f, 0f, w, h)
        c.drawRoundRect(rf, r, r, p)
        val cs = 52f * dp
        val cx = 18f * dp + cs / 2f
        val cy = 16f * dp + cs / 2f
        cookiePath(path, cx, cy, cs * 0.46f, 9, 0.055f)
        p.color = tone
        c.drawPath(path, p)
        glyphs.draw(c, glyphId, cx - cs / 2f, cy - cs / 2f, cs, ink)
        val maxW = w - 36f * dp
        tp.color = fg
        tp.typeface = Mx.medium()
        tp.textSize = 17f * dp
        c.drawText(TextUtils.ellipsize(title, tp, maxW, TextUtils.TruncateAt.END).toString(), 18f * dp, h - 36f * dp, tp)
        tp.typeface = Typeface.DEFAULT
        tp.textSize = 12.5f * dp
        tp.color = Color.argb(185, Color.red(fg), Color.green(fg), Color.blue(fg))
        c.drawText(TextUtils.ellipsize(sub, tp, maxW, TextUtils.TruncateAt.END).toString(), 18f * dp, h - 16f * dp, tp)
    }
}
