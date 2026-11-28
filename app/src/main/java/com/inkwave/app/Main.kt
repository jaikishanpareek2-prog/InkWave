package com.inkwave.app

import android.app.Activity
import androidx.activity.ComponentActivity
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import android.app.AlertDialog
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
import android.graphics.drawable.GradientDrawable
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
import android.util.TypedValue
import android.view.Gravity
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
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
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

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

val INDIGO = Color.rgb(20, 18, 58)
val CORAL = Color.rgb(255, 107, 87)
val SAFFRON = Color.rgb(255, 182, 39)
val AQUA = Color.rgb(46, 230, 197)
val ORCHID = Color.rgb(199, 125, 255)
val SKY = Color.rgb(92, 168, 255)

fun tr(en: String, ru: String): String = if (Locale.getDefault().language == "ru") ru else en

class Tool(
    val id: Int,
    val en: String,
    val ru: String,
    val dEn: String,
    val dRu: String,
    val c1: Int,
    val c2: Int,
    val ready: Boolean
)

val TOOLS = listOf(
    Tool(0, "Merge", "Объединить", "Join PDFs into one", "Склей PDF в один", CORAL, SAFFRON, true),
    Tool(1, "Split", "Разделить", "Keep chosen pages", "Оставь нужные страницы", AQUA, SKY, true),
    Tool(2, "Rotate", "Повернуть", "Turn pages around", "Поверни страницы", ORCHID, SKY, true),
    Tool(3, "Reorder", "Порядок", "Move or delete pages", "Двигай и удаляй", SAFFRON, CORAL, true),
    Tool(4, "Images to PDF", "Фото в PDF", "Photos to pages", "Фото в страницы", SKY, AQUA, true),
    Tool(5, "PDF to images", "PDF в фото", "Pages to pictures", "Страницы в картинки", CORAL, ORCHID, true),
    Tool(6, "Compress", "Сжать", "Make files smaller", "Уменьши размер файла", AQUA, SAFFRON, true),
    Tool(7, "Watermark", "Водяной знак", "Stamp your mark", "Поставь свой знак", ORCHID, CORAL, true),
    Tool(8, "Page numbers", "Номера страниц", "Number every page", "Пронумеруй страницы", SKY, ORCHID, true),
    Tool(9, "Protect", "Защитить", "Add a password", "Закрой паролем", SAFFRON, ORCHID, true),
    Tool(10, "Unlock", "Разблокировать", "Remove a password", "Сними пароль", AQUA, CORAL, true),
    Tool(11, "Sign", "Подписать", "Add your signature", "Добавь подпись", CORAL, SKY, true),
    Tool(12, "Markup", "Пометки", "Draw, type, highlight", "Рисуй и пиши", AQUA, ORCHID, true),
    Tool(13, "Print PDF", "Печать PDF", "Print a PDF document", "Распечатать PDF документ", SKY, AQUA, true),
    Tool(14, "Word & Excel", "Word и Excel", "Open files, save as PDF", "Открой файлы, сохрани в PDF", AQUA, SAFFRON, true),
    Tool(15, "Delete pages", "Удалить страницы", "Remove pages you do not need", "Убери ненужные страницы", CORAL, ORCHID, true),
    Tool(16, "Edit PDF", "Править PDF", "Change text, add text and photos", "Меняй текст, добавляй текст и фото", AQUA, CORAL, true)
)

val SECTIONS = listOf(
    Triple("Organize", "Упорядочить", listOf(0, 1, 2, 3, 15)),
    Triple("Convert", "Конвертировать", listOf(4, 5, 14)),
    Triple("Edit", "Редактировать", listOf(16, 6, 7, 8, 12)),
    Triple("Protect", "Защита", listOf(9, 10, 11)),
    Triple("Print", "Печать", listOf(13))
)

class SeaView(context: Context) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val starX = FloatArray(40)
    private val starY = FloatArray(40)
    private val starR = FloatArray(40)
    private val starP = FloatArray(40)
    private val dp = resources.displayMetrics.density
    private var running = true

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

    private fun wave(c: Canvas, w: Float, h: Float, base: Float, amp: Float, per: Float, sp: Float, t: Float, col: Int) {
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
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val g = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val clip = Path()
    private val path = Path()
    private val dp = resources.displayMetrics.density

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

    private fun glyph(c: Canvas, k: Int, x: Float, y: Float, s: Float, col: Int) {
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

class MainActivity : ComponentActivity() {
    private lateinit var secBox: LinearLayout
    private var tmpPdf: File? = null
    private var busyMsg by mutableStateOf<String?>(null)
    private var levelDlg by mutableStateOf<Uri?>(null)
    private var pwDlg by mutableStateOf<Uri?>(null)
    private var savedDlg by mutableStateOf<Uri?>(null)
    private var query = ""
    private val dens get() = resources.displayMetrics.density

    private fun d(v: Int): Int = (v * dens).toInt()

    private var filterSec = -1
    private lateinit var chipRow: LinearLayout
    private var shownSig = 0

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Mx.attach(applicationContext)
        shownSig = Mx.signature()
        window.statusBarColor = Mx.BG
        window.navigationBarColor = Mx.BG
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Mx.BG))
        try {
            val ic = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
            ic.isAppearanceLightStatusBars = !Mx.isDark
            ic.isAppearanceLightNavigationBars = !Mx.isDark
        } catch (_: Exception) {
        }
        PDFBoxResourceLoader.init(applicationContext)
        val sv = ScrollView(this)
        sv.setBackgroundColor(Mx.BG)
        sv.isVerticalScrollBarEnabled = false
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(0, d(30), 0, d(32))

        // header: name and a round shortcut to My scans
        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val titles = LinearLayout(this)
        titles.orientation = LinearLayout.VERTICAL
        val ttl = TextView(this)
        ttl.text = "InkWave"
        ttl.setTextColor(Mx.TEXT)
        ttl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f)
        ttl.typeface = Mx.medium()
        val sub = TextView(this)
        sub.text = tr("Every PDF tool, one calm place", "Все PDF-инструменты в одном месте")
        sub.setTextColor(Mx.SUBTLE)
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        titles.addView(ttl)
        titles.addView(sub)
        head.addView(titles, LinearLayout.LayoutParams(0, WRAP, 1f))
        val lib = CookieIcon(this, 1, Mx.PRIMARY, Mx.ON_PRIMARY)
        lib.isClickable = true
        lib.contentDescription = tr("My scans", "Мои сканы")
        lib.setOnClickListener { startActivity(Intent(this, LibraryActivity::class.java)) }
        lib.pressFx()
        val thm = CookieIcon(this, 7, Mx.SURFACE_HI, Mx.PRIMARY)
        thm.isClickable = true
        thm.contentDescription = tr("Theme Studio", "Студия тем")
        thm.setOnClickListener { startActivity(Intent(this, ThemeStudioActivity::class.java)) }
        thm.pressFx()
        val thmP = LinearLayout.LayoutParams(d(48), d(48))
        thmP.rightMargin = d(10)
        head.addView(thm, thmP)
        head.addView(lib, LinearLayout.LayoutParams(d(56), d(56)))
        val hp = LinearLayout.LayoutParams(MATCH, WRAP)
        hp.setMargins(d(22), 0, d(22), d(16))
        col.addView(head, hp)

        // floating pill search
        val sb = LinearLayout(this)
        sb.orientation = LinearLayout.HORIZONTAL
        sb.gravity = Gravity.CENTER_VERTICAL
        sb.background = Mx.rounded(Mx.SURFACE_HI, d(28).toFloat())
        sb.setPadding(d(18), 0, d(18), 0)
        sb.addView(SearchIcon(this), LinearLayout.LayoutParams(d(22), d(22)))
        val et = EditText(this)
        et.background = null
        et.hint = tr("Search " + TOOLS.size + " tools", "Поиск среди " + TOOLS.size + " инструментов")
        et.setHintTextColor(Color.argb(170, Color.red(Mx.SUBTLE), Color.green(Mx.SUBTLE), Color.blue(Mx.SUBTLE)))
        et.setTextColor(Mx.TEXT)
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        et.setSingleLine(true)
        et.setPadding(d(12), 0, 0, 0)
        et.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b2: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                query = (s?.toString() ?: "").trim().lowercase()
                buildSections()
            }
        })
        sb.addView(et, LinearLayout.LayoutParams(0, MATCH, 1f))
        val sbp = LinearLayout.LayoutParams(MATCH, d(56))
        sbp.setMargins(d(18), 0, d(18), 0)
        col.addView(sb, sbp)

        // big scan card
        val hero = ScanHero(this)
        hero.setOnClickListener { startScan() }
        val heroP = LinearLayout.LayoutParams(MATCH, d(168))
        heroP.setMargins(d(18), d(18), d(18), 0)
        col.addView(hero, heroP)

        // two medium cards
        val duo = LinearLayout(this)
        duo.orientation = LinearLayout.HORIZONTAL
        val c1 = DuoCard(this, tr("My scans", "Мои сканы"), tr("Saved in InkWave", "Хранятся в InkWave"), 1,
            Mx.INDIGO_CARD, Mx.PRIMARY, Mx.PRIMARY, Mx.ON_PRIMARY)
        c1.setOnClickListener { startActivity(Intent(this, LibraryActivity::class.java)) }
        val c2 = DuoCard(this, tr("Images to PDF", "Фото в PDF"), tr("Photos to pages", "Фото в страницы"), 4,
            Mx.SURFACE_HI, Mx.TEXT, Mx.tone(3), Mx.ON_PRIMARY)
        c2.setOnClickListener { openTool(TOOLS[4]) }
        val dl1 = LinearLayout.LayoutParams(0, d(124), 1f)
        dl1.rightMargin = d(6)
        val dl2 = LinearLayout.LayoutParams(0, d(124), 1f)
        dl2.leftMargin = d(6)
        duo.addView(c1, dl1)
        duo.addView(c2, dl2)
        val dp2 = LinearLayout.LayoutParams(MATCH, WRAP)
        dp2.setMargins(d(18), d(12), d(18), 0)
        col.addView(duo, dp2)

        // tools heading and filter chips
        val th = TextView(this)
        th.text = tr("All tools", "Все инструменты")
        th.setTextColor(Mx.TEXT)
        th.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
        th.typeface = Mx.medium()
        th.setPadding(d(22), d(26), d(22), d(10))
        col.addView(th)
        val chipScroll = HorizontalScrollView(this)
        chipScroll.isHorizontalScrollBarEnabled = false
        chipRow = LinearLayout(this)
        chipRow.orientation = LinearLayout.HORIZONTAL
        chipRow.setPadding(d(18), 0, d(18), d(6))
        chipScroll.addView(chipRow)
        col.addView(chipScroll, LinearLayout.LayoutParams(MATCH, WRAP))

        secBox = LinearLayout(this)
        secBox.orientation = LinearLayout.VERTICAL
        col.addView(secBox, LinearLayout.LayoutParams(MATCH, WRAP))
        sv.addView(col)
        if (!HomePrefs.classic(this)) {
            setInkHome(
                HomeActions(
                    scan = { startScan() },
                    tool = { id -> openTool(TOOLS[id]) },
                    library = { startActivity(Intent(this, LibraryActivity::class.java)) },
                    settings = { startActivity(Intent(this, SettingsActivity::class.java)) }
                )
            )
            return
        }
        setContentView(sv)
        buildChips()
        buildSections()
    }

    private fun buildChips() {
        chipRow.removeAllViews()
        val all = mxChip(this, tr("All", "Все"), filterSec == -1) {
            filterSec = -1
            buildChips()
            buildSections()
        }
        val ap = LinearLayout.LayoutParams(WRAP, WRAP)
        ap.rightMargin = d(8)
        chipRow.addView(all, ap)
        for (i in SECTIONS.indices) {
            val ch = mxChip(this, tr(SECTIONS[i].first, SECTIONS[i].second), filterSec == i) {
                filterSec = i
                buildChips()
                buildSections()
            }
            val lp = LinearLayout.LayoutParams(WRAP, WRAP)
            lp.rightMargin = d(8)
            chipRow.addView(ch, lp)
        }
    }

    private fun addGrid(list: List<Tool>) {
        var i = 0
        while (i < list.size) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            for (k in 0 until 3) {
                if (i + k < list.size) {
                    val t = list[i + k]
                    val tile = mxToolTile(this, t) { openTool(t) }
                    val lp = LinearLayout.LayoutParams(0, WRAP, 1f)
                    lp.setMargins(d(5), d(5), d(5), d(5))
                    row.addView(tile, lp)
                } else {
                    val sp = View(this)
                    val lp = LinearLayout.LayoutParams(0, 1, 1f)
                    lp.setMargins(d(5), d(5), d(5), d(5))
                    row.addView(sp, lp)
                }
            }
            val rp = LinearLayout.LayoutParams(MATCH, WRAP)
            rp.setMargins(d(13), 0, d(13), 0)
            secBox.addView(row, rp)
            i += 3
        }
    }

    private fun buildSections() {
        secBox.removeAllViews()
        if (query.isNotEmpty()) {
            val found = TOOLS.filter { it.en.lowercase().contains(query) || it.ru.lowercase().contains(query) }
            if (found.isEmpty()) {
                val none = TextView(this)
                none.text = tr("No tool with that name", "Такого инструмента нет")
                none.setTextColor(Mx.SUBTLE)
                none.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                none.setPadding(d(22), d(18), d(22), d(8))
                secBox.addView(none)
            } else {
                val sp = View(this)
                secBox.addView(sp, LinearLayout.LayoutParams(1, d(10)))
                addGrid(found)
            }
            return
        }
        for (si in SECTIONS.indices) {
            if (filterSec != -1 && filterSec != si) continue
            val sec = SECTIONS[si]
            val list = sec.third.map { TOOLS[it] }
            val h = TextView(this)
            h.text = tr(sec.first, sec.second)
            h.setTextColor(Mx.SUBTLE)
            h.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            h.typeface = Mx.medium()
            h.setPadding(d(22), d(18), d(22), d(6))
            secBox.addView(h)
            addGrid(list)
        }
    }

    private fun startScan() {
        ScanSession.reset()
        startActivity(Intent(this, CameraActivity::class.java))
    }

    private val officePicker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) OfficeKit.open(this, u)
    }

    private fun openTool(t: Tool) {
        if (t.id == 16) {
            startActivity(Intent(this, EditPdfActivity::class.java))
            return
        }
        if (t.id == 14) {
            officePicker.launch(OfficeKit.MIMES)
            return
        }
        if (t.id == 13) {
            val pi = Intent(Intent.ACTION_OPEN_DOCUMENT)
            pi.addCategory(Intent.CATEGORY_OPENABLE)
            pi.type = "application/pdf"
            startActivityForResult(pi, 4)
            return
        }
        if (t.id == 6 || t.id == 9 || t.id == 10) {
            pwTool = t.id
            val pi = Intent(Intent.ACTION_OPEN_DOCUMENT)
            pi.addCategory(Intent.CATEGORY_OPENABLE)
            pi.type = "application/pdf"
            startActivityForResult(pi, 3)
            return
        }
        if (t.id == 4) {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
            i.addCategory(Intent.CATEGORY_OPENABLE)
            i.type = "image/*"
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            startActivityForResult(i, 1)
        } else if (t.ready) {
            val ti = Intent(this, ToolActivity::class.java)
            ti.putExtra("tool", t.id)
            startActivity(ti)
        } else {
            Toast.makeText(this, tr("Coming soon 🌊", "Скоро будет 🌊"), Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        Mx.invalidate()
        if (Mx.signature() != shownSig) recreate()
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (res != RESULT_OK || data == null) return
        if (req == 1) {
            val list = ArrayList<Uri>()
            val cd = data.clipData
            if (cd != null) {
                for (i in 0 until cd.itemCount) list.add(cd.getItemAt(i).uri)
            } else {
                val u = data.data
                if (u != null) list.add(u)
            }
            if (list.isNotEmpty()) makePdf(list)
        } else if (req == 2) {
            val u = data.data
            if (u != null) saveTo(u)
        } else if (req == 3) {
            val u = data.data
            if (u != null) {
                if (pwTool == 6) askLevel(u) else askPassword(u)
            }
        } else if (req == 4) {
            val u = data.data
            if (u != null) {
                try {
                    InkWavePrinter.printPdf(this, u, "InkWave")
                } catch (_: Exception) {
                    Toast.makeText(this, tr("Could not start printing", "Не удалось запустить печать"), Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun askLevel(src: Uri) {
        levelDlg = src
    }

    // Dialogs for this screen (compress level, password, busy, saved) in InkWave style.
    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        val act = this
        val cv = ComposeView(this)
        cv.setContent { InkWaveTheme(ThemeStore.load(act)) { MainDialogs() } }
        addContentView(cv, ViewGroup.LayoutParams(1, 1))
    }

    @Composable
    private fun MainDialogs() {
        val c = Ink.colors
        val bm = busyMsg
        if (bm != null) {
            ScDialog(onDismiss = {}, cancelable = false) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.CircularProgressIndicator(Modifier.size(28.dp), color = c.primary, strokeWidth = 3.dp)
                    Spacer(Modifier.width(16.dp))
                    InkText(bm, size = 16, color = c.text)
                }
            }
        }
        val lv = levelDlg
        if (lv != null) {
            val names = listOf(tr("Small file", "Маленький файл"), tr("Balanced", "Баланс"), tr("Best quality", "Лучшее качество"))
            ScDialog(
                title = tr("Compress the PDF", "Сжать PDF"),
                onDismiss = { levelDlg = null },
                dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { levelDlg = null }) }
            ) {
                Column {
                    for (i in names.indices) ScRow(names[i]) {
                        levelDlg = null
                        runCompress(lv, i)
                    }
                }
            }
        }
        val pw = pwDlg
        if (pw != null) PasswordDialog(pw)
        val sv = savedDlg
        if (sv != null) {
            ScDialog(
                onDismiss = { savedDlg = null },
                confirm = {
                    ScTextBtn(tr("Open", "Открыть"), {
                        savedDlg = null
                        try {
                            val v = Intent(Intent.ACTION_VIEW)
                            v.setDataAndType(sv, "application/pdf")
                            v.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            startActivity(v)
                        } catch (e: Exception) {
                            Toast.makeText(this, tr("No PDF viewer found", "Нет приложения для PDF"), Toast.LENGTH_LONG).show()
                        }
                    })
                },
                dismiss = { ScTextBtn(tr("Close", "Закрыть"), { savedDlg = null }) }
            ) { InkText(tr("Your PDF is saved", "PDF сохранён"), size = 16, color = c.text) }
        }
    }

    @Composable
    private fun PasswordDialog(src: Uri) {
        val c = Ink.colors
        val protect = pwTool == 9
        var p1 by remember(src) { mutableStateOf("") }
        var p2 by remember(src) { mutableStateOf("") }
        var err by remember(src) { mutableStateOf<String?>(null) }
        ScDialog(
            title = if (protect) tr("Protect with a password", "Защитить паролем") else tr("Unlock the PDF", "Разблокировать PDF"),
            onDismiss = { pwDlg = null },
            confirm = {
                ScTextBtn(tr("Continue", "Продолжить"), {
                    if (p1.isEmpty()) {
                        err = tr("Please type a password", "Введи пароль")
                    } else if (protect && p1 != p2) {
                        err = tr("The two passwords are different", "Пароли не совпадают")
                    } else {
                        pwDlg = null
                        runPassword(src, p1, protect)
                    }
                })
            },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { pwDlg = null }) }
        ) {
            Column {
                MnField(p1, { p1 = it; err = null }, tr("Password", "Пароль"))
                if (protect) {
                    Spacer(Modifier.height(10.dp))
                    MnField(p2, { p2 = it; err = null }, tr("Type it again", "Повтори пароль"))
                }
                val e = err
                if (e != null) {
                    Spacer(Modifier.height(8.dp))
                    InkText(e, size = 13, color = c.error)
                }
            }
        }
    }

    private fun shrinkImage(doc: PDDocument, xo: PDImageXObject, maxSide: Int, q: Float): PDImageXObject? {
        if (xo.isStencil) return null
        if (xo.bitsPerComponent == 1) return null
        if (xo.width * xo.height < 150000) return null
        if (xo.mask != null) return null
        val sm = xo.softMask
        if (sm != null) {
            val smd = xo.cosObject.getDictionaryObject(COSName.SMASK)
            if (smd is COSDictionary && smd.containsKey(COSName.getPDFName("Matte"))) return null
        }
        val bmp = (if (sm != null) xo.opaqueImage else xo.image) ?: return null
        var use = bmp
        val side = max(bmp.width, bmp.height)
        if (side > maxSide) {
            val sc = maxSide.toFloat() / side
            use = Bitmap.createScaledBitmap(bmp, max(1, (bmp.width * sc).toInt()), max(1, (bmp.height * sc).toInt()), true)
        }
        val ni = JPEGFactory.createFromImage(doc, use, q)
        if (use !== bmp) use.recycle()
        bmp.recycle()
        if (sm != null) {
            ni.cosObject.setItem(COSName.SMASK, xo.cosObject.getDictionaryObject(COSName.SMASK))
        }
        if (ni.cosObject.length >= xo.cosObject.length) return null
        return ni
    }

    private fun runCompress(src: Uri, level: Int) {
        showBusy(tr("Making the file smaller...", "Уменьшаю файл..."))
        val out = File(cacheDir, "inkwave_tmp.pdf")
        tmpPdf = out
        val maxSide = if (level == 0) 1000 else if (level == 1) 1600 else 2400
        val q = if (level == 0) 0.5f else if (level == 1) 0.7f else 0.85f
        Thread {
            var err = 0
            var osz = -1L
            var nsz = -1L
            try {
                osz = contentResolver.openFileDescriptor(src, "r")?.use { it.statSize } ?: -1L
                val st = contentResolver.openInputStream(src) ?: throw Exception("open")
                val doc = st.use { s -> PDDocument.load(s) }
                try {
                    if (doc.isEncrypted) {
                        err = 3
                    } else {
                        val done = HashMap<Any, PDImageXObject>()
                        for (pi in 0 until doc.numberOfPages) {
                            val res = doc.getPage(pi).resources ?: continue
                            for (nm in res.xObjectNames.toList()) {
                                try {
                                    val xo = res.getXObject(nm)
                                    if (xo is PDImageXObject) {
                                        val key: Any = xo.cosObject
                                        var ni = done[key]
                                        if (ni == null) {
                                            ni = shrinkImage(doc, xo, maxSide, q)
                                            if (ni != null) done[key] = ni
                                        }
                                        if (ni != null) res.put(nm, ni)
                                    }
                                } catch (e: Exception) {
                                }
                            }
                        }
                        FileOutputStream(out).use { o -> doc.save(o) }
                        nsz = out.length()
                        if (osz > 0 && nsz >= osz * 0.97) err = 5
                    }
                } finally {
                    doc.close()
                }
            } catch (e: Throwable) {
                err = 1
            }
            val o1 = osz
            val n1 = nsz
            runOnUiThread {
                busyMsg = null
                if (err == 0) {
                    if (o1 > 0) {
                        val a = String.format(Locale.US, "%.1f", o1 / 1048576.0)
                        val b = String.format(Locale.US, "%.1f", n1 / 1048576.0)
                        Toast.makeText(this, a + " MB → " + b + " MB ✓", Toast.LENGTH_LONG).show()
                    }
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                    val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
                    i.addCategory(Intent.CATEGORY_OPENABLE)
                    i.type = "application/pdf"
                    i.putExtra(Intent.EXTRA_TITLE, "InkWave_compressed_" + stamp + ".pdf")
                    startActivityForResult(i, 2)
                } else {
                    val msg = when (err) {
                        3 -> tr("This PDF has a password. Use Unlock first", "У этого PDF есть пароль. Сначала сними его через «Разблокировать»")
                        5 -> tr("This PDF is already small, so nothing was changed", "Этот PDF уже небольшой, ничего не изменено")
                        else -> tr("Could not compress the PDF", "Не получилось сжать PDF")
                    }
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private var pwTool = 0

    private fun askPassword(src: Uri) {
        pwDlg = src
    }

    private fun runPassword(src: Uri, pw: String, protect: Boolean) {
        showBusy(tr("Working on your PDF...", "Обрабатываю PDF..."))
        val out = File(cacheDir, "inkwave_tmp.pdf")
        tmpPdf = out
        Thread {
            var err = 0
            try {
                val st = contentResolver.openInputStream(src) ?: throw Exception("open")
                val doc = st.use { s -> if (protect) PDDocument.load(s) else PDDocument.load(s, pw) }
                try {
                    if (protect) {
                        if (doc.isEncrypted) {
                            err = 3
                        } else {
                            val pol = StandardProtectionPolicy(pw, pw, AccessPermission())
                            pol.setEncryptionKeyLength(128)
                            pol.setPreferAES(true)
                            doc.protect(pol)
                            FileOutputStream(out).use { o -> doc.save(o) }
                        }
                    } else {
                        if (!doc.isEncrypted) {
                            err = 4
                        } else {
                            doc.setAllSecurityToBeRemoved(true)
                            FileOutputStream(out).use { o -> doc.save(o) }
                        }
                    }
                } finally {
                    doc.close()
                }
            } catch (e: InvalidPasswordException) {
                err = if (protect) 3 else 2
            } catch (e: Throwable) {
                err = 1
            }
            runOnUiThread {
                busyMsg = null
                if (err == 0) {
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                    val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
                    i.addCategory(Intent.CATEGORY_OPENABLE)
                    i.type = "application/pdf"
                    i.putExtra(Intent.EXTRA_TITLE, (if (protect) "InkWave_protected_" else "InkWave_unlocked_") + stamp + ".pdf")
                    startActivityForResult(i, 2)
                } else {
                    val msg = when (err) {
                        2 -> tr("Wrong password", "Неверный пароль")
                        3 -> tr("This PDF already has a password. Use Unlock first", "У этого PDF уже есть пароль. Сначала сними его через «Разблокировать»")
                        4 -> tr("This PDF has no password", "У этого PDF нет пароля")
                        else -> tr("Could not process the PDF", "Не получилось обработать PDF")
                    }
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun showBusy(msg: String) {
        busyMsg = msg
    }

    private fun makePdf(uris: List<Uri>) {
        showBusy(tr("Making your PDF...", "Создаю PDF..."))
        val out = File(cacheDir, "inkwave_tmp.pdf")
        tmpPdf = out
        Thread {
            val ok = buildPdf(uris, out)
            runOnUiThread {
                busyMsg = null
                if (!ok) {
                    Toast.makeText(this, tr("Could not make the PDF", "Не получилось создать PDF"), Toast.LENGTH_LONG).show()
                } else {
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                    val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
                    i.addCategory(Intent.CATEGORY_OPENABLE)
                    i.type = "application/pdf"
                    i.putExtra(Intent.EXTRA_TITLE, "InkWave_" + stamp + ".pdf")
                    startActivityForResult(i, 2)
                }
            }
        }.start()
    }

    private fun decode(u: Uri, maxSide: Int): Bitmap? {
        val opt = BitmapFactory.Options()
        opt.inJustDecodeBounds = true
        contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, opt) }
        var ss = 1
        while (max(opt.outWidth, opt.outHeight) / ss > maxSide) ss *= 2
        val o2 = BitmapFactory.Options()
        o2.inSampleSize = ss
        var bmp: Bitmap = contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, o2) } ?: return null
        var rot = 0
        try {
            contentResolver.openInputStream(u)?.use { s ->
                val ex = ExifInterface(s)
                val o = ex.getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
                if (o == 6) rot = 90
                if (o == 3) rot = 180
                if (o == 8) rot = 270
            }
        } catch (e: Exception) {
        }
        if (rot != 0) {
            val m = Matrix()
            m.postRotate(rot.toFloat())
            val b2 = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            if (b2 !== bmp) bmp.recycle()
            bmp = b2
        }
        return bmp
    }

    private fun buildPdf(uris: List<Uri>, out: File): Boolean {
        val doc = PdfDocument()
        try {
            var n = 0
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            for (u in uris) {
                val bmp = decode(u, 2200) ?: continue
                val land = bmp.width > bmp.height
                val pw = if (land) 842 else 595
                val ph = if (land) 595 else 842
                val info = PdfDocument.PageInfo.Builder(pw, ph, n + 1).create()
                val page = doc.startPage(info)
                val cv = page.canvas
                cv.drawColor(Color.WHITE)
                val m = 24f
                val sc = min((pw - 2 * m) / bmp.width, (ph - 2 * m) / bmp.height)
                val dw = bmp.width * sc
                val dh = bmp.height * sc
                val l = (pw - dw) / 2f
                val tp = (ph - dh) / 2f
                cv.drawBitmap(bmp, null, RectF(l, tp, l + dw, tp + dh), paint)
                doc.finishPage(page)
                bmp.recycle()
                n++
            }
            if (n == 0) return false
            FileOutputStream(out).use { doc.writeTo(it) }
            return true
        } catch (e: Exception) {
            return false
        } finally {
            doc.close()
        }
    }

    private fun saveTo(u: Uri) {
        val src = tmpPdf ?: return
        showBusy(tr("Saving...", "Сохраняю..."))
        Thread {
            var ok = true
            try {
                contentResolver.openOutputStream(u)?.use { o ->
                    FileInputStream(src).use { it.copyTo(o) }
                }
            } catch (e: Exception) {
                ok = false
            }
            runOnUiThread {
                busyMsg = null
                if (!ok) {
                    Toast.makeText(this, tr("Could not save", "Не получилось сохранить"), Toast.LENGTH_LONG).show()
                } else {
                    InkNotify.event(this, "pdf", tr("PDF saved", "PDF сохранён"), tr("Your PDF file was saved.", "Ваш PDF файл сохранён."))
                    savedDlg = u
                }
            }
        }.start()
    }
}

// Password field for the Main dialogs (InkWave style).
@Composable
private fun MnField(value: String, onChange: (String) -> Unit, hint: String) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        textStyle = TextStyle(color = Ink.colors.text, fontSize = 16.sp),
        cursorBrush = SolidColor(Ink.colors.primary),
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { inner ->
            androidx.compose.foundation.layout.Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Ink.colors.bg)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                if (value.isEmpty()) InkText(hint, size = 16, color = Ink.colors.subtle)
                inner()
            }
        }
    )
}
