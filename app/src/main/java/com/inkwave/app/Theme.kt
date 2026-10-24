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
import android.graphics.drawable.GradientDrawable
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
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

    fun rounded(color: Int, radiusPx: Float): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = radiusPx
        return g
    }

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

// A cookie shaped icon with a tool picture inside.
class CookieIcon(context: Context, private val glyphId: Int, private val tone: Int, private val ink: Int) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val s = min(w, h)
        val cx = w / 2f
        val cy = h / 2f
        cookiePath(path, cx, cy, s * 0.46f, 9, 0.055f)
        p.style = Paint.Style.FILL
        p.color = tone
        c.drawPath(path, p)
        sharedGlyphs.draw(c, glyphId, cx - s / 2f, cy - s / 2f, s, ink)
    }
}

// The big scan card at the top of the home screen.
class ScanHero(context: Context) : View(context) {
    private val dp = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rf = RectF()

    init {
        isClickable = true
        pressFx()
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = 34f * dp
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, 0f, w, h, Mx.PRIMARY, Mx.PRIMARY_DEEP, Shader.TileMode.CLAMP)
        rf.set(0f, 0f, w, h)
        c.drawRoundRect(rf, r, r, p)
        p.shader = null

        // big cookie with a camera
        val cx = w - 78f * dp
        val cy = h * 0.46f
        cookiePath(path, cx, cy, 62f * dp, 10, 0.06f)
        p.color = Color.argb(90, 255, 255, 255)
        c.drawPath(path, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3.4f * dp
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        p.color = Mx.ON_PRIMARY
        rf.set(cx - 26f * dp, cy - 16f * dp, cx + 26f * dp, cy + 22f * dp)
        c.drawRoundRect(rf, 8f * dp, 8f * dp, p)
        c.drawLine(cx - 10f * dp, cy - 16f * dp, cx - 5f * dp, cy - 24f * dp, p)
        c.drawLine(cx - 5f * dp, cy - 24f * dp, cx + 8f * dp, cy - 24f * dp, p)
        c.drawLine(cx + 8f * dp, cy - 24f * dp, cx + 12f * dp, cy - 16f * dp, p)
        c.drawCircle(cx, cy + 3f * dp, 9f * dp, p)

        // texts
        val left = 24f * dp
        tp.color = Mx.ON_PRIMARY
        tp.typeface = Mx.medium()
        tp.textSize = 26f * dp / 1f
        tp.isFakeBoldText = false
        val maxW = w * 0.56f
        val title = TextUtils.ellipsize(tr("Scan documents", "Сканировать"), tp, maxW, TextUtils.TruncateAt.END).toString()
        c.drawText(title, left, 46f * dp, tp)
        tp.typeface = Typeface.DEFAULT
        tp.textSize = 14f * dp
        tp.color = Color.argb(215, Color.red(Mx.ON_PRIMARY), Color.green(Mx.ON_PRIMARY), Color.blue(Mx.ON_PRIMARY))
        val sub = TextUtils.ellipsize(tr("Camera, crop, filters", "Камера, рамка, фильтры"), tp, maxW, TextUtils.TruncateAt.END).toString()
        c.drawText(sub, left, 70f * dp, tp)

        // round arrow button
        val bx = left + 28f * dp
        val by = h - 24f * dp - 28f * dp
        p.style = Paint.Style.FILL
        p.color = Mx.ON_PRIMARY
        c.drawCircle(bx, by, 28f * dp, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3f * dp
        p.color = Mx.PRIMARY
        c.drawLine(bx - 10f * dp, by, bx + 10f * dp, by, p)
        c.drawLine(bx + 10f * dp, by, bx + 3f * dp, by - 7f * dp, p)
        c.drawLine(bx + 10f * dp, by, bx + 3f * dp, by + 7f * dp, p)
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

// The round search icon.
class SearchIcon(context: Context) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(c: Canvas) {
        val s = min(width, height).toFloat()
        p.style = Paint.Style.STROKE
        p.strokeWidth = s * 0.1f
        p.strokeCap = Paint.Cap.ROUND
        p.color = Mx.SUBTLE
        c.drawCircle(s * 0.44f, s * 0.44f, s * 0.26f, p)
        c.drawLine(s * 0.64f, s * 0.64f, s * 0.84f, s * 0.84f, p)
    }
}

fun mxChip(ctx: Context, text: String, selected: Boolean, onClick: () -> Unit): TextView {
    val t = TextView(ctx)
    t.text = text
    t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
    t.typeface = Mx.medium()
    t.gravity = Gravity.CENTER
    t.setTextColor(if (selected) Mx.ON_PRIMARY else Mx.TEXT)
    t.background = Mx.rounded(if (selected) Mx.PRIMARY else Mx.SURFACE_HI, Mx.dp(ctx, 18).toFloat())
    t.setPadding(Mx.dp(ctx, 16), Mx.dp(ctx, 9), Mx.dp(ctx, 16), Mx.dp(ctx, 9))
    t.setOnClickListener { onClick() }
    t.pressFx()
    return t
}

// A tool tile: cookie icon, name, and a short line.
fun mxToolTile(ctx: Context, tool: Tool, onClick: () -> Unit): View {
    val box = LinearLayout(ctx)
    box.orientation = LinearLayout.VERTICAL
    box.gravity = Gravity.CENTER_HORIZONTAL
    box.background = Mx.rounded(Mx.SURFACE, Mx.dp(ctx, 26).toFloat())
    box.setPadding(Mx.dp(ctx, 8), Mx.dp(ctx, 14), Mx.dp(ctx, 8), Mx.dp(ctx, 14))
    val ic = CookieIcon(ctx, tool.id, Mx.tone(tool.id), Mx.ON_PRIMARY)
    box.addView(ic, LinearLayout.LayoutParams(Mx.dp(ctx, 62), Mx.dp(ctx, 62)))
    val name = TextView(ctx)
    name.text = tr(tool.en, tool.ru)
    name.setTextColor(Mx.TEXT)
    name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
    name.typeface = Mx.medium()
    name.gravity = Gravity.CENTER
    name.maxLines = 2
    name.ellipsize = TextUtils.TruncateAt.END
    val np = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    np.topMargin = Mx.dp(ctx, 10)
    box.addView(name, np)
    box.isClickable = true
    box.contentDescription = tr(tool.en, tool.ru)
    box.setOnClickListener { onClick() }
    box.pressFx()
    return box
}
