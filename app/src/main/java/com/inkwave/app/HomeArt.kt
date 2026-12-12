package com.inkwave.app

import android.app.Activity
import androidx.activity.ComponentActivity
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.text.Editable
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import android.text.TextPaint
import android.text.TextUtils
import android.text.TextWatcher
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import android.widget.Toast
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// The animated sea and the tool cards drawn on Home.

class SeaView(context: Context) : View(context) {
    internal val p = Paint(Paint.ANTI_ALIAS_FLAG)
    internal val path = Path()
    internal val starX = FloatArray(40)
    internal val starY = FloatArray(40)
    internal val starR = FloatArray(40)
    internal val starP = FloatArray(40)
    internal val dp = resources.displayMetrics.density
    internal var running = true

    init {
        val rnd = java.util.Random(7L)
        for (i in 0 until 40) {
            starX[i] = rnd.nextFloat()
            starY[i] = rnd.nextFloat() * 0.5f
            starR[i] = 0.6f + rnd.nextFloat() * 1.3f
            starP[i] = rnd.nextFloat() * 6.28f
        }
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val ww = MeasureSpec.getSize(wSpec)
        setMeasuredDimension(ww, (ww * 210f / 380f).toInt())
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        running = visibility == View.VISIBLE
        if (running) postInvalidateOnAnimation()
    }

    internal fun wave(c: Canvas, w: Float, h: Float, base: Float, amp: Float, per: Float, sp: Float, t: Float, col: Int) {
        path.reset()
        path.moveTo(0f, h)
        var x = 0f
        while (x <= w + 8f) {
            path.lineTo(x, h * base + h * amp * sin((x / per + t * sp) * 6.2832f))
            x += 8f
        }
        path.lineTo(w + 8f, h)
        path.close()
        p.style = Paint.Style.FILL
        p.shader = null
        p.color = col
        c.drawPath(path, p)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val t = (System.currentTimeMillis() % 1000000L) / 1000f
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, 0f, 0f, h, Color.rgb(42, 27, 110), Color.rgb(107, 63, 184), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)
        p.shader = null
        p.color = Color.WHITE
        for (i in 0 until 40) {
            p.alpha = (80f + 175f * (0.5f + 0.5f * sin(t * 1.6f + starP[i]))).toInt()
            c.drawCircle(starX[i] * w, starY[i] * h, starR[i] * dp, p)
        }
        p.color = Color.argb(46, 255, 182, 39)
        c.drawCircle(w * 0.79f, h * 0.3f, w * 0.125f * (1f + 0.03f * sin(t * 1.5f)), p)
        p.color = SAFFRON
        c.drawCircle(w * 0.79f, h * 0.3f, w * 0.09f, p)
        wave(c, w, h, 0.70f, 0.07f, w * 0.55f, 0.10f, t, Color.rgb(75, 58, 168))
        wave(c, w, h, 0.77f, 0.06f, w * 0.50f, -0.13f, t, AQUA)
        wave(c, w, h, 0.84f, 0.055f, w * 0.45f, 0.16f, t, CORAL)
        wave(c, w, h, 0.92f, 0.05f, w * 0.40f, -0.20f, t, INDIGO)
        p.color = Color.WHITE
        p.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        p.textSize = w * 0.105f
        p.setShadowLayer(3f * dp, 0f, 2f * dp, Color.argb(120, 20, 18, 58))
        c.drawText("InkWave", w * 0.06f, h * 0.40f, p)
        p.clearShadowLayer()
        p.textSize = w * 0.036f
        p.alpha = 220
        c.drawText(tr("Every PDF tool, one calm sea.", "Все PDF инструменты, одно спокойное море."), w * 0.06f, h * 0.49f, p)
        p.alpha = 255
        if (running) postInvalidateOnAnimation()
    }
}

class ArtCard(context: Context, private val tool: Tool) : View(context) {
    internal val p = Paint(Paint.ANTI_ALIAS_FLAG)
    internal val g = Paint(Paint.ANTI_ALIAS_FLAG)
    internal val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
    internal val clip = Path()
    internal val path = Path()
    internal val dp = resources.displayMetrics.density

    init {
        isClickable = true
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> animate().scaleX(0.95f).scaleY(0.95f).setDuration(90).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> animate().scaleX(1f).scaleY(1f).setDuration(140).start()
        }
        return super.onTouchEvent(e)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = 22f * dp
        clip.reset()
        clip.addRoundRect(RectF(0f, 0f, w, h), r, r, Path.Direction.CW)
        c.save()
        c.clipPath(clip)
        p.style = Paint.Style.FILL
        p.shader = null
        p.color = tool.c1
        c.drawRect(0f, 0f, w, h, p)
        when (tool.id % 4) {
            0 -> {
                p.color = tool.c2
                c.drawCircle(w * 0.73f, h * 0.33f, w * 0.39f, p)
                p.color = Color.argb(90, 20, 18, 58)
                c.drawCircle(w * 0.23f, h * 0.68f, w * 0.26f, p)
            }
            1 -> {
                c.save()
                c.rotate(18f, w / 2f, h * 0.35f)
                for (i in 0 until 6) {
                    p.color = tool.c2
                    p.alpha = if (i % 2 == 0) 140 else 230
                    c.drawRect(-w * 0.1f + i * w * 0.2f, -h * 0.2f, -w * 0.1f + i * w * 0.2f + w * 0.1f, h * 0.9f, p)
                }
                c.restore()
                p.alpha = 255
            }
            2 -> {
                for (k in 0 until 2) {
                    path.reset()
                    path.moveTo(0f, h)
                    var x = 0f
                    while (x <= w + 4f) {
                        path.lineTo(x, h * (0.40f + 0.17f * k) + h * 0.06f * sin(x / w * 6.2832f * 1.5f + k))
                        x += 4f
                    }
                    path.lineTo(w + 4f, h)
                    path.close()
                    p.color = if (k == 0) tool.c2 else Color.argb(80, 20, 18, 58)
                    c.drawPath(path, p)
                }
            }
            else -> {
                p.color = tool.c2
                for (yy in 0 until 5) {
                    for (xx in 0 until 5) {
                        c.drawCircle(w * (0.11f + xx * 0.2f), h * (0.08f + yy * 0.14f), (2f + ((xx + yy) % 3) * 2f) * dp, p)
                    }
                }
            }
        }
        p.shader = LinearGradient(0f, h * 0.55f, 0f, h, Color.argb(0, 20, 18, 58), Color.argb(225, 20, 18, 58), Shader.TileMode.CLAMP)
        c.drawRect(0f, h * 0.55f, w, h, p)
        p.shader = null
        val bx = 12f * dp
        val bs = 38f * dp
        p.color = Color.argb(205, 20, 18, 58)
        c.drawRoundRect(RectF(bx, bx, bx + bs, bx + bs), 13f * dp, 13f * dp, p)
        glyph(c, tool.id, bx, bx, bs, tool.c1)
        if (!tool.ready) {
            val label = tr("Soon", "Скоро")
            tp.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            tp.textSize = 10.5f * dp
            val tw = tp.measureText(label)
            val bw = tw + 14f * dp
            val bh = 20f * dp
            val bl = w - bw - 10f * dp
            p.color = Color.argb(205, 20, 18, 58)
            c.drawRoundRect(RectF(bl, 12f * dp, bl + bw, 12f * dp + bh), bh / 2f, bh / 2f, p)
            tp.color = AQUA
            c.drawText(label, bl + 7f * dp, 12f * dp + bh * 0.70f, tp)
        }
        val avail = w - 24f * dp
        tp.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        tp.textSize = 15f * dp
        tp.color = Color.WHITE
        val name = TextUtils.ellipsize(tr(tool.en, tool.ru), tp, avail, TextUtils.TruncateAt.END).toString()
        c.drawText(name, 12f * dp, h - 34f * dp, tp)
        tp.typeface = Typeface.DEFAULT
        tp.textSize = 11.5f * dp
        tp.color = Color.argb(215, 255, 255, 255)
        val desc = TextUtils.ellipsize(tr(tool.dEn, tool.dRu), tp, avail, TextUtils.TruncateAt.END).toString()
        c.drawText(desc, 12f * dp, h - 14f * dp, tp)
        c.restore()
    }

    internal fun glyph(c: Canvas, k: Int, x: Float, y: Float, s: Float, col: Int) {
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
                c.drawRoundRect(x + 0.18f * s, y + 0.36f * s, x + 0.82f * s, y + 0.70f * s, rr, rr, g)
                c.drawRoundRect(x + 0.30f * s, y + 0.14f * s, x + 0.70f * s, y + 0.48f * s, rr, rr, g)
                c.drawRect(x + 0.30f * s, y + 0.60f * s, x + 0.70f * s, y + 0.86f * s, g)
                c.drawLine(x + 0.38f * s, y + 0.70f * s, x + 0.62f * s, y + 0.70f * s, p)
                c.drawLine(x + 0.38f * s, y + 0.78f * s, x + 0.62f * s, y + 0.78f * s, p)
            }
            21 -> {
                val q = 0.26f * s
                for (cx in floatArrayOf(0.2f, 0.54f)) for (cy in floatArrayOf(0.2f, 0.54f)) {
                    if (cx > 0.5f && cy > 0.5f) continue
                    c.drawRoundRect(x + cx * s, y + cy * s, x + cx * s + q, y + cy * s + q, rr, rr, g)
                }
                c.drawLine(x + 0.56f * s, y + 0.70f * s, x + 0.80f * s, y + 0.70f * s, g)
                c.drawLine(x + 0.68f * s, y + 0.56f * s, x + 0.68f * s, y + 0.82f * s, g)
            }
            31 -> {
                c.drawRoundRect(x + 0.14f * s, y + 0.2f * s, x + 0.46f * s, y + 0.8f * s, rr, rr, g)
                c.drawRoundRect(x + 0.54f * s, y + 0.2f * s, x + 0.86f * s, y + 0.8f * s, rr, rr, g)
                c.drawLine(x + 0.22f * s, y + 0.38f * s, x + 0.38f * s, y + 0.38f * s, g)
                c.drawLine(x + 0.62f * s, y + 0.38f * s, x + 0.78f * s, y + 0.38f * s, g)
                c.drawLine(x + 0.62f * s, y + 0.54f * s, x + 0.72f * s, y + 0.54f * s, g)
            }
            33 -> {
                c.drawRoundRect(x + 0.24f * s, y + 0.14f * s, x + 0.76f * s, y + 0.86f * s, rr, rr, g)
                c.drawLine(x + 0.36f * s, y + 0.14f * s, x + 0.36f * s, y + 0.46f * s, p)
                c.drawLine(x + 0.46f * s, y + 0.34f * s, x + 0.66f * s, y + 0.34f * s, g)
                c.drawLine(x + 0.46f * s, y + 0.54f * s, x + 0.66f * s, y + 0.54f * s, g)
                c.drawLine(x + 0.46f * s, y + 0.72f * s, x + 0.6f * s, y + 0.72f * s, g)
            }
            34 -> {
                c.drawRoundRect(x + 0.14f * s, y + 0.38f * s, x + 0.3f * s, y + 0.62f * s, rr, rr, g)
                c.drawLine(x + 0.3f * s, y + 0.38f * s, x + 0.5f * s, y + 0.2f * s, g)
                c.drawLine(x + 0.5f * s, y + 0.2f * s, x + 0.5f * s, y + 0.8f * s, g)
                c.drawLine(x + 0.5f * s, y + 0.8f * s, x + 0.3f * s, y + 0.62f * s, g)
                c.drawLine(x + 0.64f * s, y + 0.38f * s, x + 0.64f * s, y + 0.62f * s, p)
                c.drawLine(x + 0.78f * s, y + 0.26f * s, x + 0.78f * s, y + 0.74f * s, p)
            }
            35 -> {
                c.drawRoundRect(x + 0.14f * s, y + 0.2f * s, x + 0.5f * s, y + 0.8f * s, rr, rr, g)
                c.drawLine(x + 0.22f * s, y + 0.36f * s, x + 0.42f * s, y + 0.36f * s, g)
                c.drawLine(x + 0.22f * s, y + 0.52f * s, x + 0.42f * s, y + 0.52f * s, g)
                c.drawLine(x + 0.56f * s, y + 0.5f * s, x + 0.78f * s, y + 0.5f * s, p)
                c.drawLine(x + 0.7f * s, y + 0.4f * s, x + 0.8f * s, y + 0.5f * s, p)
                c.drawLine(x + 0.7f * s, y + 0.6f * s, x + 0.8f * s, y + 0.5f * s, p)
            }
            36 -> {
                c.drawRoundRect(x + 0.22f * s, y + 0.14f * s, x + 0.78f * s, y + 0.86f * s, rr, rr, g)
                c.drawLine(x + 0.32f * s, y + 0.34f * s, x + 0.68f * s, y + 0.34f * s, g)
                c.drawLine(x + 0.32f * s, y + 0.5f * s, x + 0.68f * s, y + 0.5f * s, p)
                c.drawLine(x + 0.32f * s, y + 0.66f * s, x + 0.68f * s, y + 0.66f * s, g)
            }
            37 -> {
                c.drawRoundRect(x + 0.14f * s, y + 0.2f * s, x + 0.86f * s, y + 0.8f * s, rr, rr, g)
                c.drawLine(x + 0.14f * s, y + 0.38f * s, x + 0.86f * s, y + 0.38f * s, g)
                c.drawLine(x + 0.26f * s, y + 0.29f * s, x + 0.3f * s, y + 0.29f * s, p)
                c.drawLine(x + 0.3f * s, y + 0.52f * s, x + 0.7f * s, y + 0.52f * s, g)
                c.drawLine(x + 0.3f * s, y + 0.66f * s, x + 0.58f * s, y + 0.66f * s, g)
            }
            38 -> {
                c.drawRoundRect(x + 0.14f * s, y + 0.14f * s, x + 0.86f * s, y + 0.86f * s, rr, rr, g)
                c.drawRoundRect(x + 0.3f * s, y + 0.28f * s, x + 0.7f * s, y + 0.72f * s, rr, rr, p)
            }
            39 -> {
                c.drawRoundRect(x + 0.2f * s, y + 0.14f * s, x + 0.6f * s, y + 0.74f * s, rr, rr, g)
                c.drawRoundRect(x + 0.4f * s, y + 0.26f * s, x + 0.8f * s, y + 0.86f * s, rr, rr, p)
                c.drawLine(x + 0.3f * s, y + 0.34f * s, x + 0.5f * s, y + 0.34f * s, g)
            }
            40 -> {
                c.drawRoundRect(x + 0.22f * s, y + 0.14f * s, x + 0.78f * s, y + 0.86f * s, rr, rr, g)
                c.drawLine(x + 0.6f * s, y + 0.3f * s, x + 0.6f * s, y + 0.62f * s, p)
                c.drawLine(x + 0.6f * s, y + 0.62f * s, x + 0.46f * s, y + 0.62f * s, p)
                c.drawLine(x + 0.46f * s, y + 0.62f * s, x + 0.46f * s, y + 0.4f * s, p)
            }
            32 -> {
                c.drawRoundRect(x + 0.22f * s, y + 0.14f * s, x + 0.78f * s, y + 0.86f * s, rr, rr, g)
                c.drawLine(x + 0.32f * s, y + 0.26f * s, x + 0.68f * s, y + 0.26f * s, g)
                c.drawLine(x + 0.34f * s, y + 0.5f * s, x + 0.66f * s, y + 0.5f * s, p)
                c.drawLine(x + 0.38f * s, y + 0.74f * s, x + 0.62f * s, y + 0.74f * s, g)
            }
            29 -> {
                c.drawRoundRect(x + 0.22f * s, y + 0.14f * s, x + 0.78f * s, y + 0.86f * s, rr, rr, g)
                c.drawLine(x + 0.34f * s, y + 0.32f * s, x + 0.66f * s, y + 0.32f * s, g)
                c.drawRect(x + 0.32f * s, y + 0.44f * s, x + 0.68f * s, y + 0.58f * s, g)
                c.drawLine(x + 0.34f * s, y + 0.72f * s, x + 0.58f * s, y + 0.72f * s, g)
            }
            30 -> {
                c.drawLine(x + 0.2f * s, y + 0.38f * s, x + 0.8f * s, y + 0.38f * s, g)
                c.drawLine(x + 0.66f * s, y + 0.24f * s, x + 0.8f * s, y + 0.38f * s, g)
                c.drawLine(x + 0.66f * s, y + 0.52f * s, x + 0.8f * s, y + 0.38f * s, g)
                c.drawLine(x + 0.8f * s, y + 0.64f * s, x + 0.2f * s, y + 0.64f * s, g)
                c.drawLine(x + 0.34f * s, y + 0.50f * s, x + 0.2f * s, y + 0.64f * s, g)
                c.drawLine(x + 0.34f * s, y + 0.78f * s, x + 0.2f * s, y + 0.64f * s, g)
            }
            28 -> {
                c.drawLine(x + 0.5f * s, y + 0.2f * s, x + 0.5f * s, y + 0.62f * s, g)
                c.drawLine(x + 0.34f * s, y + 0.48f * s, x + 0.5f * s, y + 0.64f * s, g)
                c.drawLine(x + 0.66f * s, y + 0.48f * s, x + 0.5f * s, y + 0.64f * s, g)
                c.drawLine(x + 0.26f * s, y + 0.80f * s, x + 0.74f * s, y + 0.80f * s, g)
            }
            26 -> {
                c.drawRoundRect(x + 0.18f * s, y + 0.30f * s, x + 0.66f * s, y + 0.80f * s, rr, rr, g)
                c.drawRoundRect(x + 0.34f * s, y + 0.18f * s, x + 0.82f * s, y + 0.68f * s, rr, rr, g)
            }
            27 -> {
                c.drawCircle(x + 0.5f * s, y + 0.5f * s, 0.28f * s, g)
                c.drawLine(x + 0.5f * s, y + 0.38f * s, x + 0.5f * s, y + 0.62f * s, g)
                c.drawLine(x + 0.38f * s, y + 0.5f * s, x + 0.5f * s, y + 0.38f * s, g)
                c.drawLine(x + 0.62f * s, y + 0.5f * s, x + 0.5f * s, y + 0.38f * s, g)
            }
            25 -> {
                c.drawRoundRect(x + 0.26f * s, y + 0.14f * s, x + 0.74f * s, y + 0.86f * s, rr, rr, g)
                c.drawLine(x + 0.36f * s, y + 0.32f * s, x + 0.64f * s, y + 0.32f * s, g)
                c.drawLine(x + 0.36f * s, y + 0.46f * s, x + 0.64f * s, y + 0.46f * s, g)
                c.drawLine(x + 0.36f * s, y + 0.60f * s, x + 0.56f * s, y + 0.60f * s, g)
                c.drawLine(x + 0.36f * s, y + 0.74f * s, x + 0.64f * s, y + 0.74f * s, g)
            }
            24 -> {
                c.drawCircle(x + 0.36f * s, y + 0.56f * s, 0.14f * s, g)
                c.drawCircle(x + 0.56f * s, y + 0.46f * s, 0.18f * s, g)
                c.drawCircle(x + 0.72f * s, y + 0.58f * s, 0.12f * s, g)
                c.drawLine(x + 0.3f * s, y + 0.72f * s, x + 0.78f * s, y + 0.72f * s, g)
            }
            23 -> {
                c.drawRoundRect(x + 0.2f * s, y + 0.2f * s, x + 0.8f * s, y + 0.8f * s, rr, rr, g)
                c.drawLine(x + 0.32f * s, y + 0.38f * s, x + 0.68f * s, y + 0.38f * s, g)
                c.drawLine(x + 0.32f * s, y + 0.52f * s, x + 0.68f * s, y + 0.52f * s, g)
                c.drawLine(x + 0.32f * s, y + 0.66f * s, x + 0.5f * s, y + 0.66f * s, g)
                c.drawCircle(x + 0.7f * s, y + 0.7f * s, 0.07f * s, g)
            }
            22 -> {
                c.drawRoundRect(x + 0.22f * s, y + 0.14f * s, x + 0.78f * s, y + 0.86f * s, rr, rr, g)
                c.drawLine(x + 0.34f * s, y + 0.36f * s, x + 0.66f * s, y + 0.36f * s, g)
                c.drawLine(x + 0.34f * s, y + 0.52f * s, x + 0.66f * s, y + 0.52f * s, g)
                c.drawLine(x + 0.34f * s, y + 0.68f * s, x + 0.54f * s, y + 0.68f * s, g)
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
