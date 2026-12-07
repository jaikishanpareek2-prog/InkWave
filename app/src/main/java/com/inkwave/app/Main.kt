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
    Tool(4, "Photos to PDF", "Фото в PDF", "Photos to pages", "Фото в страницы", SKY, AQUA, true),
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
    Tool(16, "Edit PDF", "Править PDF", "Change text, add text and photos", "Меняй текст, добавляй текст и фото", AQUA, CORAL, true),
    Tool(17, "Crop pages", "Обрезать страницы", "Cut the edges of pages", "Обрежь края страниц", SKY, SAFFRON, true),
    Tool(18, "Multi page layout", "Несколько на листе", "Many pages on one sheet", "Много страниц на одном листе", ORCHID, AQUA, true),
    Tool(19, "Smart Erase", "Умное стирание", "Remove things from a photo", "Убери лишнее с фото", CORAL, SAFFRON, true),
    Tool(20, "ID photo", "Фото на документы", "Passport size, plain background", "Размер паспорта, ровный фон", SKY, CORAL, true),
    Tool(21, "Scan codes", "Сканер кодов", "QR codes and barcodes", "QR коды и штрихкоды", AQUA, ORCHID, true),
    Tool(22, "Fill form", "Заполнить форму", "Type into PDF forms", "Заполни форму в PDF", SAFFRON, SKY, true),
    Tool(23, "PDF details", "Свойства PDF", "Title, author, hidden info", "Название, автор, скрытые данные", ORCHID, AQUA, true),
    Tool(24, "Cloud folders", "Облачные папки", "Nextcloud and WebDAV", "Nextcloud и WebDAV", SKY, AQUA, true),
    Tool(25, "Receipts and cards", "Чеки и визитки", "Read a photo into fields", "Фото в поля", SKY, ORCHID, true),
    Tool(26, "Batch queue", "Очередь файлов", "One action on many PDFs", "Одно действие для многих PDF", AQUA, SKY, true),
    Tool(27, "Recovery center", "Центр восстановления", "Bring back drafts and trash", "Вернуть черновики и корзину", ORCHID, AQUA, true),
    Tool(28, "Extra reading", "Дополнительное чтение", "More languages, best quality", "Больше языков, лучшее качество", SKY, ORCHID, true)
)

// Headers say what you can do here; the short chip names are only for filtering.
val SECTIONS = listOf(
    Triple("Arrange your pages", "Наведите порядок в страницах", listOf(0, 1, 2, 3, 15, 17, 18)),
    Triple("Change the file type", "Смените формат файла", listOf(4, 5, 14)),
    Triple("Change and mark up", "Правка и пометки", listOf(16, 6, 7, 8, 12, 19, 20, 23, 26)),
    Triple("Keep it private", "Защитите документ", listOf(9, 10, 11, 27)),
    Triple("Put it on paper", "Вывод на бумагу", listOf(13)),
    Triple("Read and fill in", "Читай и заполняй", listOf(21, 22, 25) + (if (CloudDav.available) listOf(24) else emptyList()) + (if (PackFetch.available) listOf(28) else emptyList()))
)
val SECTION_CHIPS = listOf(
    "Pages" to "Страницы",
    "Convert" to "Формат",
    "Edit" to "Правка",
    "Privacy" to "Защита",
    "Print" to "Печать",
    "Read" to "Чтение"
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
            21 -> {
                val q = 0.26f * s
                for (cx in floatArrayOf(0.2f, 0.54f)) for (cy in floatArrayOf(0.2f, 0.54f)) {
                    if (cx > 0.5f && cy > 0.5f) continue
                    c.drawRoundRect(x + cx * s, y + cy * s, x + cx * s + q, y + cy * s + q, rr, rr, g)
                }
                c.drawLine(x + 0.56f * s, y + 0.70f * s, x + 0.80f * s, y + 0.70f * s, g)
                c.drawLine(x + 0.68f * s, y + 0.56f * s, x + 0.68f * s, y + 0.82f * s, g)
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

class MainActivity : ComponentActivity() {
    private var tmpPdf: File? = null
    private var busyMsg by mutableStateOf<String?>(null)
    private var levelDlg by mutableStateOf<Uri?>(null)
    private var compressRes by mutableStateOf<Triple<Uri, Long, Long>?>(null)
    private var compressNote by mutableStateOf<String?>(null)
    private var pwDlg by mutableStateOf<Uri?>(null)
    private var savedDlg by mutableStateOf<Uri?>(null)
    private val dens get() = resources.displayMetrics.density

    private fun d(v: Int): Int = (v * dens).toInt()

    private var shownSig = 0
    private var docMode = false

    // Cancel for long runs (Compress, Protect, Unlock, make a PDF).
    @Volatile private var job: JobCancel? = null
    private var cancelAction by mutableStateOf<(() -> Unit)?>(null)

    private fun startJob(): JobCancel {
        job?.cancel()
        val j = JobCancel()
        job = j
        return j
    }

    private fun cancelJob() {
        job?.cancel()
        job = null
        cancelAction = null
        busyMsg = null
        TempFiles.delete(tmpPdf)
        tmpPdf = null
        Toast.makeText(this, tr("Cancelled", "Отменено"), Toast.LENGTH_SHORT).show()
        finishIfDoc()
    }

    // When this screen was opened from a document, it closes itself at the end of the tool's steps.
    private fun finishIfDoc() {
        if (docMode) finish()
    }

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
        val docId = intent.getIntExtra("docTool", -1)
        val docUri = intent.data
        if (docId >= 0 && docUri != null && DocTools.usesHome(docId)) {
            // Started from a document: no home screen, just this tool's own steps, then back to the document.
            docMode = true
            window.decorView.post {
                pwTool = docId
                if (docId == 6) askLevel(docUri) else askPassword(docUri)
            }
            return
        }
        setInkHome(
            HomeActions(
                scan = { startScan() },
                tool = { id -> openTool(TOOLS[id]) },
                library = { startActivity(Intent(this, LibraryActivity::class.java)) },
                settings = { startActivity(Intent(this, SettingsActivity::class.java)) }
            )
        )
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
        if (t.id == 19) {
            val ei = Intent(Intent.ACTION_OPEN_DOCUMENT)
            ei.addCategory(Intent.CATEGORY_OPENABLE)
            ei.type = "image/*"
            startActivityForResult(ei, 5)
            return
        }
        if (t.id == 28) {
            ModelsActivity.open(this)
            return
        }
        if (t.id == 26) {
            BatchActivity.open(this)
            return
        }
        if (t.id == 27) {
            RecoveryActivity.open(this)
            return
        }
        if (t.id == 25) {
            val ri = Intent(Intent.ACTION_OPEN_DOCUMENT)
            ri.addCategory(Intent.CATEGORY_OPENABLE)
            ri.type = "image/*"
            startActivityForResult(ri, 9)
            return
        }
        if (t.id == 24) {
            CloudDav.open(this, null)
            return
        }
        if (t.id == 23) {
            val mi = Intent(Intent.ACTION_OPEN_DOCUMENT)
            mi.addCategory(Intent.CATEGORY_OPENABLE)
            mi.type = "application/pdf"
            startActivityForResult(mi, 8)
            return
        }
        if (t.id == 21) {
            QrActivity.open(this)
            return
        }
        if (t.id == 22) {
            val fi = Intent(Intent.ACTION_OPEN_DOCUMENT)
            fi.addCategory(Intent.CATEGORY_OPENABLE)
            fi.type = "application/pdf"
            startActivityForResult(fi, 7)
            return
        }
        if (t.id == 20) {
            val ei = Intent(Intent.ACTION_OPEN_DOCUMENT)
            ei.addCategory(Intent.CATEGORY_OPENABLE)
            ei.type = "image/*"
            startActivityForResult(ei, 6)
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

    private var langStamp = AppLang.stamp

    override fun onResume() {
        super.onResume()
        if (langStamp != AppLang.stamp) { langStamp = AppLang.stamp; recreate() }
        Mx.invalidate()
        if (Mx.signature() != shownSig) recreate()
    }

    override fun onStop() {
        super.onStop()
        RecentWidget.refresh(applicationContext)
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (res != RESULT_OK || data == null) {
            if (req == 2) {
                // The save place was not chosen, so the finished file is not needed any more.
                TempFiles.delete(tmpPdf)
                tmpPdf = null
                finishIfDoc()
            }
            return
        }
        if (req == 1) {
            val list = ArrayList<Uri>()
            val cd = data.clipData
            if (cd != null) {
                for (i in 0 until cd.itemCount) list.add(cd.getItemAt(i).uri)
            } else {
                val u = data.data
                if (u != null) list.add(u)
            }
            if (list.isNotEmpty()) { PhotosToPdfActivity.open(this, list); finish() }
        } else if (req == 2) {
            val u = data.data
            if (u != null) saveTo(u)
        } else if (req == 3) {
            val u = data.data
            if (u != null) {
                if (pwTool == 6) askLevel(u) else askPassword(u)
            }
        } else if (req == 5) {
            val u = data.data
            if (u != null) EraseActivity.open(this, u)
        } else if (req == 6) {
            val u = data.data
            if (u != null) IdPhotoActivity.open(this, u)
        } else if (req == 7) {
            val u = data.data
            if (u != null) FormFillActivity.open(this, u)
        } else if (req == 9) {
            val u = data.data
            if (u != null) DocReadActivity.open(this, u, false)
        } else if (req == 8) {
            val u = data.data
            if (u != null) MetaActivity.open(this, u)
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
        if (bm != null) BusyDialog(bm, cancelAction)
        val lv = levelDlg
        if (lv != null) {
            val names = listOf(tr("Small file", "Маленький файл"), tr("Balanced", "Баланс"), tr("Best quality", "Лучшее качество"))
            val subs = listOf(
                tr("Smallest size, pictures a little softer", "Самый маленький размер, картинки чуть мягче"),
                tr("Good for sharing and email", "Хорошо для отправки и почты"),
                tr("Almost like the original", "Почти как оригинал")
            )
            val curBytes = remember(lv) { try { contentResolver.openFileDescriptor(lv, "r")?.use { it.statSize } ?: -1L } catch (e: Exception) { -1L } }
            val curMb = if (curBytes > 0) (curBytes / 1048576.0).toFloat() else 0f
            var targetMb by remember(lv) { mutableStateOf(if (curMb > 0.7f) (curMb * 0.4f).coerceAtLeast(0.3f) else 0.3f) }
            ScDialog(
                title = tr("Compress the PDF", "Сжать PDF"),
                onDismiss = { levelDlg = null; finishIfDoc() },
                dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { levelDlg = null; finishIfDoc() }) }
            ) {
                Column {
                    if (curBytes > 0) {
                        InkText(tr("Now ", "Сейчас ") + String.format(Locale.US, "%.1f", curMb) + " MB", size = 14, color = c.subtle)
                        Spacer(Modifier.height(4.dp))
                    }
                    for (i in names.indices) {
                        Column(Modifier.fillMaxWidth().scTap(onClick = { levelDlg = null; runCompress(lv, i) }).padding(vertical = 10.dp)) {
                            InkText(names[i], size = 16, weight = FontWeight.Medium, color = c.text, maxLines = 1)
                            InkText(subs[i], size = 13, color = c.subtle, maxLines = 2)
                        }
                    }
                    if (curMb > 0.5f) {
                        Spacer(Modifier.height(6.dp))
                        InkText(tr("Or pick a size you need", "Или выбери нужный размер"), size = 14, weight = FontWeight.Medium, color = c.text)
                        InkSlider(
                            tr("About ", "Около ") + String.format(Locale.US, "%.1f", targetMb) + " MB",
                            targetMb, 0.3f, curMb.coerceAtLeast(0.5f), null
                        ) { targetMb = it }
                        InkText(tr("InkWave tries the best quality that fits. Text only PDFs cannot get much smaller.", "InkWave подбирает лучшее качество, которое подходит. Если в PDF только текст, он почти не уменьшится."), size = 12, color = c.subtle)
                        Spacer(Modifier.height(8.dp))
                        InkButton(tr("Compress to about ", "Сжать до ") + String.format(Locale.US, "%.1f", targetMb) + " MB", {
                            levelDlg = null
                            runCompress(lv, -1, (targetMb * 1048576f).toLong())
                        }, Modifier.fillMaxWidth())
                    }
                }
            }
        }
        val cr = compressRes
        if (cr != null) {
            val pct = if (cr.second > 0) ((1.0 - cr.third.toDouble() / cr.second) * 100).toInt() else 0
            ScDialog(
                title = tr("Smaller file is ready", "Файл стал меньше"),
                onDismiss = {},
                confirm = { ScTextBtn(tr("Save", "Сохранить"), { compressRes = null; savePicked() }) },
                dismiss = { ScTextBtn(tr("Try another", "Другой вариант"), { compressRes = null; levelDlg = cr.first }) }
            ) {
                Column {
                    InkText(
                        String.format(Locale.US, "%.1f", cr.second / 1048576.0) + " MB  →  " + String.format(Locale.US, "%.1f", cr.third / 1048576.0) + " MB",
                        size = 20, weight = FontWeight.Bold, color = c.text
                    )
                    if (pct > 0) InkText(tr("$pct% smaller", "На $pct% меньше"), size = 14, color = c.subtle)
                    if (compressNote != null) InkText(compressNote!!, size = 13, color = c.error)
                    Spacer(Modifier.height(4.dp))
                    ScRow(tr("Discard", "Отменить"), danger = true) {
                        compressRes = null
                        TempFiles.delete(tmpPdf)
                        tmpPdf = null
                        finishIfDoc()
                    }
                }
            }
        }
        val pw = pwDlg
        if (pw != null) PasswordDialog(pw)
        val sv = savedDlg
        if (sv != null) SavedPdfDialog(this, sv) { savedDlg = null; finishIfDoc() }
    }

    @Composable
    private fun PasswordDialog(src: Uri) {
        val c = Ink.colors
        val protect = pwTool == 9
        var p1 by remember(src) { mutableStateOf("") }
        var p2 by remember(src) { mutableStateOf("") }
        var okPrint by remember(src) { mutableStateOf(true) }
        var okCopy by remember(src) { mutableStateOf(true) }
        var okEdit by remember(src) { mutableStateOf(true) }
        var err by remember(src) { mutableStateOf<String?>(null) }
        ScDialog(
            title = if (protect) tr("Protect with a password", "Защитить паролем") else tr("Unlock the PDF", "Разблокировать PDF"),
            onDismiss = { pwDlg = null; finishIfDoc() },
            confirm = {
                ScTextBtn(tr("Continue", "Продолжить"), {
                    if (p1.isEmpty()) {
                        err = tr("Please type a password", "Введи пароль")
                    } else if (protect && p1 != p2) {
                        err = tr("The two passwords are different", "Пароли не совпадают")
                    } else {
                        pwDlg = null
                        runPassword(src, p1, protect, ProtectOpts(okPrint, okCopy, okEdit))
                    }
                })
            },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { pwDlg = null; finishIfDoc() }) }
        ) {
            Column {
                MnField(p1, { p1 = it; err = null }, tr("Password", "Пароль"))
                if (protect) {
                    Spacer(Modifier.height(10.dp))
                    MnField(p2, { p2 = it; err = null }, tr("Type it again", "Повтори пароль"))
                    Spacer(Modifier.height(12.dp))
                    InkText(tr("People who open it may", "Тот, кто откроет файл, сможет"), size = 13, weight = androidx.compose.ui.text.font.FontWeight.Bold, color = c.subtle)
                    ScSwitchRow(tr("Print", "Печатать"), okPrint) { okPrint = it }
                    ScSwitchRow(tr("Copy text", "Копировать текст"), okCopy) { okCopy = it }
                    ScSwitchRow(tr("Edit and annotate", "Менять и делать пометки"), okEdit) { okEdit = it }
                    if (!(okPrint && okCopy && okEdit)) {
                        InkText(tr("These limits work in most PDF apps, but the password is what really keeps the file safe.", "Эти ограничения работают в большинстве PDF приложений, но по-настоящему файл защищает пароль."), size = 12, color = c.subtle)
                    }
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

    private fun savePicked() {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "application/pdf"
        i.putExtra(Intent.EXTRA_TITLE, "InkWave_compressed_" + stamp + ".pdf")
        startActivityForResult(i, 2)
    }

    /** One pass: shrink the pictures of [src] into [out]. Returns 0 when done, 3 for a locked PDF. */
    private fun compressOnce(src: Uri, maxSide: Int, q: Float, out: File, j: JobCancel, tag: String): Int {
        val st = contentResolver.openInputStream(src) ?: throw Exception("open")
        val doc = st.use { s -> PDDocument.load(s) }
        try {
            if (doc.isEncrypted) return 3
            val done = HashMap<Any, PDImageXObject>()
            val pageTotal = doc.numberOfPages
            for (pi in 0 until pageTotal) {
                j.check()
                runOnUiThread { if (!j.cancelled) busyMsg = tr("Making the file smaller... ", "Уменьшаю файл... ") + tag + (pi + 1) + " / " + pageTotal }
                val res = doc.getPage(pi).resources ?: continue
                for (nm in res.xObjectNames.toList()) {
                    j.check()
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
            return 0
        } finally {
            doc.close()
        }
    }

    /** From best quality to smallest. A chosen size is matched with the best rung that fits. */
    private val ladder = listOf(2400 to 0.88f, 2000 to 0.8f, 1600 to 0.7f, 1300 to 0.6f, 1000 to 0.5f, 800 to 0.4f, 640 to 0.3f)

    private fun runCompress(src: Uri, level: Int, target: Long = 0L) {
        showBusy(tr("Making the file smaller...", "Уменьшаю файл..."))
        TempFiles.delete(tmpPdf)
        val out = TempFiles.fresh(cacheDir, "tool", ".pdf")
        tmpPdf = out
        val j = startJob()
        Thread {
            var err = 0
            var osz = -1L
            var nsz = -1L
            var note: String? = null
            try {
                osz = contentResolver.openFileDescriptor(src, "r")?.use { it.statSize } ?: -1L
                if (target <= 0L) {
                    val maxSide = if (level == 0) 1000 else if (level == 1) 1600 else 2400
                    val q = if (level == 0) 0.5f else if (level == 1) 0.7f else 0.85f
                    err = compressOnce(src, maxSide, q, out, j, "")
                    if (err == 0) {
                        nsz = out.length()
                        if (osz > 0 && nsz >= osz * 0.97) err = 5
                    }
                } else if (osz in 1..target) {
                    err = 6
                } else {
                    // Binary search for the best rung whose file fits the wanted size.
                    var lo = 0
                    var hi = ladder.size - 1
                    var fit = -1
                    var last = -1
                    var lastSize = -1L
                    var tries = 0
                    // The smallest rung first: if even that is too big, say so.
                    err = compressOnce(src, ladder[hi].first, ladder[hi].second, out, j, "1/4  ")
                    last = hi
                    lastSize = out.length()
                    tries++
                    if (err == 0) {
                        if (lastSize > target) {
                            fit = hi
                            note = tr("This is the smallest InkWave can make it without losing the text.", "Это самый маленький размер, при котором текст сохраняется.")
                        } else {
                            fit = hi
                            hi -= 1
                            while (lo <= hi && tries < 4) {
                                val mid = (lo + hi) / 2
                                err = compressOnce(src, ladder[mid].first, ladder[mid].second, out, j, (tries + 1).toString() + "/4  ")
                                last = mid
                                lastSize = out.length()
                                tries++
                                if (err != 0) break
                                if (lastSize <= target) { fit = mid; hi = mid - 1 } else lo = mid + 1
                            }
                            if (err == 0 && last != fit) {
                                err = compressOnce(src, ladder[fit].first, ladder[fit].second, out, j, "")
                                lastSize = out.length()
                            }
                        }
                        nsz = lastSize
                        if (err == 0 && osz > 0 && nsz >= osz * 0.97) err = 5
                    }
                }
            } catch (e: Throwable) { Diag.handle(e);
                err = 1
            }
            val o1 = osz
            val n1 = nsz
            val nt = note
            runOnUiThread {
                if (j.cancelled) {
                    TempFiles.delete(out)
                    return@runOnUiThread
                }
                busyMsg = null
                if (err == 0) {
                    compressNote = nt
                    compressRes = Triple(src, o1, n1)
                } else {
                    val msg = when (err) {
                        3 -> tr("This PDF has a password. Use Unlock first", "У этого PDF есть пароль. Сначала сними его через «Разблокировать»")
                        5 -> tr("This PDF is already small, so nothing was changed", "Этот PDF уже небольшой, ничего не изменено")
                        6 -> tr("This PDF is already under that size", "Этот PDF уже меньше этого размера")
                        else -> tr("Could not compress the PDF", "Не получилось сжать PDF")
                    }
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                    finishIfDoc()
                }
            }
        }.start()
    }

    private var pwTool = 0

    private fun askPassword(src: Uri) {
        pwDlg = src
    }

    private fun runPassword(src: Uri, pw: String, protect: Boolean, opts: ProtectOpts = ProtectOpts()) {
        showBusy(tr("Working on your PDF...", "Обрабатываю PDF..."))
        TempFiles.delete(tmpPdf)
        val out = TempFiles.fresh(cacheDir, "tool", ".pdf")
        tmpPdf = out
        val j = startJob()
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
                            val pol = StandardProtectionPolicy(ProtectRules.ownerFor(pw, opts), pw, ProtectRules.apply(AccessPermission(), opts))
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
            } catch (e: Throwable) { Diag.handle(e);
                err = 1
            }
            runOnUiThread {
                if (j.cancelled) {
                    TempFiles.delete(out)
                    return@runOnUiThread
                }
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
                    finishIfDoc()
                }
            }
        }.start()
    }

    private fun showBusy(msg: String, cancelable: Boolean = true) {
        cancelAction = if (cancelable) ({ cancelJob() }) else null
        busyMsg = msg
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
            for ((ui, u) in uris.withIndex()) {
                job?.check()
                val cj = job
                runOnUiThread { if (cj != null && !cj.cancelled) busyMsg = tr("Making your PDF... ", "Создаю PDF... ") + (ui + 1) + " / " + uris.size }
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
        showBusy(tr("Saving...", "Сохраняю..."), false)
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
                TempFiles.delete(src)
                if (tmpPdf == src) tmpPdf = null
                if (!ok) {
                    Toast.makeText(this, tr("Could not save", "Не получилось сохранить"), Toast.LENGTH_LONG).show()
                    finishIfDoc()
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
