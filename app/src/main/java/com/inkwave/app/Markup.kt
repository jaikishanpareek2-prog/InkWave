package com.inkwave.app

import java.io.File
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.compose.ui.graphics.Color as CColor

// Markup: pen, highlighter, text, arrow, box, circle, eraser. Coordinates are 0..1 of the page.
class MarkItem(val kind: Int, val color: Int, val width: Float, val pts: FloatArray, val text: String, val size: Float)

object MarkKit {
    const val PEN = 0
    const val HI = 1
    const val TEXT = 2
    const val ARROW = 3
    const val BOX = 4
    const val OVAL = 5
    const val ERASE = 6

    var initial: ArrayList<MarkItem> = ArrayList()
    var result: ArrayList<MarkItem>? = null

    fun draw(c: Canvas, items: List<MarkItem>, w: Float, h: Float) {
        for (m in items) drawOne(c, m, w, h)
    }

    fun drawOne(c: Canvas, m: MarkItem, w: Float, h: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        val n = m.pts.size / 2
        if (n == 0) return
        if (m.kind == PEN || m.kind == HI) {
            p.style = Paint.Style.STROKE
            if (m.kind == HI) {
                p.color = Color.argb(100, Color.red(m.color), Color.green(m.color), Color.blue(m.color))
                p.strokeWidth = m.width * w * 6f
                p.strokeCap = Paint.Cap.BUTT
            } else {
                p.color = m.color
                p.strokeWidth = m.width * w
            }
            if (n == 1) {
                p.style = Paint.Style.FILL
                c.drawCircle(m.pts[0] * w, m.pts[1] * h, p.strokeWidth / 2f, p)
            } else {
                val path = Path()
                path.moveTo(m.pts[0] * w, m.pts[1] * h)
                for (i in 1 until n) {
                    val x0 = m.pts[(i - 1) * 2] * w
                    val y0 = m.pts[(i - 1) * 2 + 1] * h
                    val x1 = m.pts[i * 2] * w
                    val y1 = m.pts[i * 2 + 1] * h
                    path.quadTo(x0, y0, (x0 + x1) / 2f, (y0 + y1) / 2f)
                }
                path.lineTo(m.pts[(n - 1) * 2] * w, m.pts[(n - 1) * 2 + 1] * h)
                c.drawPath(path, p)
            }
        } else if (m.kind == TEXT) {
            p.style = Paint.Style.FILL
            p.color = m.color
            val ts = m.size * w
            p.textSize = ts
            p.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            val lines = m.text.split("\n")
            for ((i, ln) in lines.withIndex()) {
                c.drawText(ln, m.pts[0] * w, m.pts[1] * h + ts * (1f + 1.15f * i), p)
            }
        } else {
            if (n < 2) return
            val x1 = m.pts[0] * w
            val y1 = m.pts[1] * h
            val x2 = m.pts[2] * w
            val y2 = m.pts[3] * h
            p.style = Paint.Style.STROKE
            p.color = m.color
            p.strokeWidth = m.width * w
            if (m.kind == ARROW) {
                c.drawLine(x1, y1, x2, y2, p)
                val ang = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
                val hl = (m.width * w * 5f + 0.012f * w).toDouble()
                val a1 = ang + 2.62
                val a2 = ang - 2.62
                c.drawLine(x2, y2, x2 + (hl * cos(a1)).toFloat(), y2 + (hl * sin(a1)).toFloat(), p)
                c.drawLine(x2, y2, x2 + (hl * cos(a2)).toFloat(), y2 + (hl * sin(a2)).toFloat(), p)
            } else {
                val r = RectF(min(x1, x2), min(y1, y2), max(x1, x2), max(y1, y2))
                if (m.kind == BOX) c.drawRect(r, p) else c.drawOval(r, p)
            }
        }
    }

    private fun segDist(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax
        val dy = by - ay
        val l2 = dx * dx + dy * dy
        var t = if (l2 == 0f) 0f else ((px - ax) * dx + (py - ay) * dy) / l2
        if (t < 0f) t = 0f
        if (t > 1f) t = 1f
        return hypot(px - (ax + t * dx), py - (ay + t * dy))
    }

    // px, py, w, h are in the same pixel space as the drawn page
    fun hit(m: MarkItem, px: Float, py: Float, w: Float, h: Float, thr: Float): Boolean {
        val n = m.pts.size / 2
        var res = false
        if (n == 0) return false
        if (m.kind == PEN || m.kind == HI) {
            val reach = thr + (if (m.kind == HI) m.width * w * 3f else m.width * w / 2f)
            if (n == 1) {
                res = hypot(px - m.pts[0] * w, py - m.pts[1] * h) <= reach
            } else {
                for (i in 1 until n) {
                    val dd = segDist(px, py, m.pts[(i - 1) * 2] * w, m.pts[(i - 1) * 2 + 1] * h, m.pts[i * 2] * w, m.pts[i * 2 + 1] * h)
                    if (dd <= reach) res = true
                }
            }
        } else if (m.kind == TEXT) {
            val tp = Paint(Paint.ANTI_ALIAS_FLAG)
            val ts = m.size * w
            tp.textSize = ts
            var mw = 0f
            val lines = m.text.split("\n")
            for (ln in lines) mw = max(mw, tp.measureText(ln))
            val x = m.pts[0] * w
            val y = m.pts[1] * h
            val bottom = y + ts * (1f + 1.15f * (lines.size - 1)) + ts * 0.3f
            res = px >= x - thr && px <= x + mw + thr && py >= y - thr && py <= bottom + thr
        } else if (n >= 2) {
            val x1 = m.pts[0] * w
            val y1 = m.pts[1] * h
            val x2 = m.pts[2] * w
            val y2 = m.pts[3] * h
            if (m.kind == MarkKit.ARROW) {
                res = segDist(px, py, x1, y1, x2, y2) <= thr + m.width * w
            } else {
                val l = min(x1, x2)
                val r = max(x1, x2)
                val t = min(y1, y2)
                val b = max(y1, y2)
                val outer = px >= l - thr && px <= r + thr && py >= t - thr && py <= b + thr
                val inner = px > l + thr && px < r - thr && py > t + thr && py < b - thr
                res = outer && !inner
            }
        }
        return res
    }
}

class MarkView(context: Context) : View(context) {
    var bmp: Bitmap? = null
    var items = ArrayList<MarkItem>()
    var tool = MarkKit.PEN
    var color = Color.rgb(230, 40, 40)
    var level = 6
    var changed = false
    var onTextTap: ((Float, Float) -> Unit)? = null
    var onHistory: (() -> Unit)? = null
    private val undoSt = ArrayList<List<MarkItem>>()
    private val redoSt = ArrayList<List<MarkItem>>()
    private val rect = RectF()
    private val bp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val pts = ArrayList<Float>()
    private var cur: MarkItem? = null
    private var sx = 0f
    private var sy = 0f
    private var erased = false
    private var moved = false
    private val dp = resources.displayMetrics.density

    fun canUndo(): Boolean = undoSt.isNotEmpty()
    fun canRedo(): Boolean = redoSt.isNotEmpty()

    private fun penWidth(): Float = level * 0.0009f
    private fun textSize(): Float = 0.014f + level * 0.0022f

    private fun push() {
        undoSt.add(ArrayList(items))
        redoSt.clear()
        changed = true
        onHistory?.invoke()
    }

    fun undo() {
        if (undoSt.isEmpty()) return
        redoSt.add(ArrayList(items))
        items = ArrayList(undoSt.removeAt(undoSt.size - 1))
        invalidate()
        onHistory?.invoke()
    }

    fun redo() {
        if (redoSt.isEmpty()) return
        undoSt.add(ArrayList(items))
        items = ArrayList(redoSt.removeAt(redoSt.size - 1))
        invalidate()
        onHistory?.invoke()
    }

    fun addText(nx: Float, ny: Float, s: String) {
        push()
        items.add(MarkItem(MarkKit.TEXT, color, 0f, floatArrayOf(nx, ny), s, textSize()))
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        val b = bmp ?: return
        val pad = 10f * dp
        val aw = width - 2f * pad
        val ah = height - 2f * pad
        val sc = min(aw / b.width, ah / b.height)
        val dw = b.width * sc
        val dh = b.height * sc
        rect.set((width - dw) / 2f, (height - dh) / 2f, (width + dw) / 2f, (height + dh) / 2f)
        c.drawBitmap(b, null, rect, bp)
        c.save()
        c.clipRect(rect)
        c.translate(rect.left, rect.top)
        MarkKit.draw(c, items, dw, dh)
        val cu = cur
        if (cu != null) MarkKit.drawOne(c, cu, dw, dh)
        c.restore()
    }

    private fun buildCur(nx: Float, ny: Float) {
        val arr: FloatArray = if (tool == MarkKit.PEN || tool == MarkKit.HI) pts.toFloatArray() else floatArrayOf(sx, sy, nx, ny)
        cur = MarkItem(tool, color, penWidth(), arr, "", 0f)
        invalidate()
    }

    private fun finishCur() {
        val cu = cur
        cur = null
        if (cu != null) {
            val ok = if (cu.kind == MarkKit.PEN || cu.kind == MarkKit.HI) true else moved
            if (ok) {
                push()
                items.add(cu)
            }
        }
        invalidate()
    }

    private fun eraseAt(nx: Float, ny: Float) {
        val w = rect.width()
        val h = rect.height()
        val thr = 14f * dp
        for (i in items.size - 1 downTo 0) {
            if (MarkKit.hit(items[i], nx * w, ny * h, w, h, thr)) {
                if (!erased) {
                    push()
                    erased = true
                }
                items.removeAt(i)
                invalidate()
                break
            }
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (bmp == null || rect.width() < 1f) return true
        val nx = ((e.x - rect.left) / rect.width()).coerceIn(0f, 1f)
        val ny = ((e.y - rect.top) / rect.height()).coerceIn(0f, 1f)
        val act = e.actionMasked
        if (act == MotionEvent.ACTION_DOWN) {
            sx = nx
            sy = ny
            moved = false
            erased = false
            pts.clear()
            pts.add(nx)
            pts.add(ny)
            if (tool == MarkKit.ERASE) {
                eraseAt(nx, ny)
            } else if (tool != MarkKit.TEXT) {
                buildCur(nx, ny)
            }
        } else if (act == MotionEvent.ACTION_MOVE) {
            if (hypot((nx - sx) * rect.width(), (ny - sy) * rect.height()) > 6f * dp) moved = true
            if (tool == MarkKit.ERASE) {
                eraseAt(nx, ny)
            } else if (tool == MarkKit.PEN || tool == MarkKit.HI) {
                pts.add(nx)
                pts.add(ny)
                buildCur(nx, ny)
            } else if (tool != MarkKit.TEXT) {
                buildCur(nx, ny)
            }
        } else if (act == MotionEvent.ACTION_UP) {
            if (tool == MarkKit.TEXT) {
                if (!moved) onTextTap?.invoke(nx, ny)
            } else if (tool != MarkKit.ERASE) {
                finishCur()
            }
        } else if (act == MotionEvent.ACTION_CANCEL) {
            cur = null
            invalidate()
        }
        return true
    }
}

// Multi line text field for the Markup text dialog (InkWave style).
@Composable
private fun MkTextField(value: String, onChange: (String) -> Unit, hint: String) {
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try {
            fr.requestFocus()
        } catch (e: Exception) {
        }
    }
    BasicTextField(
        value = value,
        onValueChange = onChange,
        maxLines = 4,
        textStyle = TextStyle(color = Ink.colors.text, fontSize = 16.sp),
        cursorBrush = SolidColor(Ink.colors.primary),
        modifier = Modifier.fillMaxWidth().focusRequester(fr),
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(Ink.shapes.medium)
                    .background(Ink.colors.bg)
                    .padding(horizontal = 16.dp, vertical = 13.dp)
            ) {
                if (value.isEmpty()) InkText(hint, size = 16, color = Ink.colors.subtle)
                inner()
            }
        }
    )
}

class MarkupActivity : ComponentActivity() {
    override fun onDestroy() {
        super.onDestroy()
        // The page picture was only a hand over from the previous screen.
        if (isFinishing) {
            val pg = intent.getStringExtra("page")
            if (pg != null && File(pg).parentFile?.absolutePath == cacheDir.absolutePath) TempFiles.delete(File(pg))
        }
    }
    private var mv: MarkView? = null
    private var hist by mutableIntStateOf(0)
    private var curTool by mutableIntStateOf(MarkKit.PEN)
    private var colorIdx by mutableIntStateOf(1)
    private var textAt by mutableStateOf<FloatArray?>(null)
    private var leaveAsk by mutableStateOf(false)
    private val palette = intArrayOf(
        Color.rgb(25, 25, 25), Color.rgb(230, 40, 40), Color.rgb(30, 90, 220),
        Color.rgb(30, 160, 80), Color.rgb(255, 214, 0), Color.rgb(255, 140, 0), Color.rgb(150, 60, 200)
    )

    private fun pickColor(i: Int) {
        colorIdx = i
        mv?.color = palette[i]
    }

    private fun pickTool(t: Int) {
        val v = mv ?: return
        if (t == MarkKit.HI && v.tool != MarkKit.HI) {
            pickColor(4)
        } else if (t != MarkKit.HI && v.tool == MarkKit.HI && v.color == palette[4]) {
            pickColor(1)
        }
        v.tool = t
        curTool = t
    }

    private fun leave() {
        val v = mv
        if (v != null && v.changed) leaveAsk = true else finish()
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val pagePath = intent.getStringExtra("page") ?: ""
        val pageBmp = try {
            BitmapFactory.decodeFile(pagePath)
        } catch (e: Throwable) {
            null
        }
        if (pageBmp == null) {
            finish()
            return
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                leave()
            }
        })
        val act = this
        setContent {
            InkWaveTheme(ThemeStore.load(act)) {
                InkSystemBars()
                MarkScreen(pageBmp)
            }
        }
    }

    @Composable
    private fun MarkScreen(pageBmp: Bitmap) {
        val c = Ink.colors
        val histNow = hist
        var sizeV by remember { mutableFloatStateOf(6f) }
        val labels = arrayOf(
            tr("Pen", "Ручка"), tr("Highlight", "Маркер"), tr("Text", "Текст"), tr("Arrow", "Стрелка"),
            tr("Box", "Рамка"), tr("Circle", "Круг"), tr("Eraser", "Ластик")
        )
        val ids = intArrayOf(MarkKit.PEN, MarkKit.HI, MarkKit.TEXT, MarkKit.ARROW, MarkKit.BOX, MarkKit.OVAL, MarkKit.ERASE)
        val canU = histNow >= 0 && mv?.canUndo() == true
        val canR = histNow >= 0 && mv?.canRedo() == true
        Box(
            Modifier
                .fillMaxSize()
                .background(c.bg)
                .systemBarsPadding()
        ) {
            Column(Modifier.fillMaxSize()) {
                ScTopBar(tr("Markup", "Пометки")) { leave() }
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                        .clip(Ink.shapes.card)
                        .background(c.surface3)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            val v = MarkView(ctx)
                            v.bmp = pageBmp
                            v.items = ArrayList(MarkKit.initial)
                            v.color = palette[1]
                            v.level = 6
                            v.onTextTap = { nx, ny -> textAt = floatArrayOf(nx, ny) }
                            v.onHistory = { hist++ }
                            mv = v
                            v
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                        .background(c.surface2)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (i in 0 until 4) ScChip(labels[i], Modifier.weight(1f), selected = curTool == ids[i], hpad = 4, height = 48) { pickTool(ids[i]) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (i in 4 until 7) ScChip(labels[i], Modifier.weight(1f), selected = curTool == ids[i], hpad = 4, height = 48) { pickTool(ids[i]) }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        for (i in 0 until palette.size) {
                            val on = colorIdx == i
                            val ring by animateDpAsState(if (on) 4.dp else 1.dp, spring(dampingRatio = 0.6f, stiffness = 800f), label = "swatch")
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .scTap { pickColor(i) }
                                    .clip(CircleShape)
                                    .background(CColor(palette[i]))
                                    .border(ring, if (on) c.text else c.outline, CircleShape)
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        InkText(tr("Size", "Размер"), Modifier.width(64.dp), size = 15, weight = FontWeight.Bold, color = c.text)
                        Slider(
                            value = sizeV,
                            onValueChange = {
                                sizeV = it
                                mv?.level = it.toInt()
                            },
                            valueRange = 1f..20f,
                            steps = 18,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = c.primary,
                                activeTrackColor = c.primary,
                                inactiveTrackColor = c.surface3
                            )
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SgBigButton("↶ " + tr("Undo", "Назад"), Modifier.weight(1f).alpha(if (canU) 1f else 0.4f)) { if (canU) mv?.undo() }
                        SgBigButton("↷ " + tr("Redo", "Вперёд"), Modifier.weight(1f).alpha(if (canR) 1f else 0.4f)) { if (canR) mv?.redo() }
                        SgBigButton(tr("Done", "Готово"), Modifier.weight(1f), primary = true) {
                            val v = mv
                            if (v != null) MarkKit.result = ArrayList(v.items)
                            setResult(RESULT_OK, Intent())
                            finish()
                        }
                    }
                }
            }
            MarkDialogs()
        }
    }

    @Composable
    private fun MarkDialogs() {
        val ta = textAt
        if (ta != null) {
            var s by remember { mutableStateOf("") }
            ScDialog(
                title = tr("Text on the page", "Текст на странице"),
                onDismiss = { textAt = null },
                confirm = {
                    ScTextBtn("OK", {
                        val t = s.trim()
                        if (t.isNotEmpty()) mv?.addText(ta[0], ta[1], t)
                        textAt = null
                    })
                },
                dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { textAt = null }) }
            ) { MkTextField(s, { s = it }, tr("Type your text", "Напиши текст")) }
        }
        if (leaveAsk) {
            ScDialog(
                onDismiss = { leaveAsk = false },
                confirm = { ScTextBtn(tr("Leave", "Выйти"), { finish() }) },
                dismiss = { ScTextBtn(tr("Stay", "Остаться"), { leaveAsk = false }) }
            ) { InkText(tr("Leave without saving your drawing?", "Выйти без сохранения рисунка?"), size = 16, color = Ink.colors.text) }
        }
    }
}

class SwatchView(context: Context) : View(context) {
    var fill = Color.BLACK
    var on = false
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dp = resources.displayMetrics.density

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = min(width, height) / 2f - 4f * dp
        p.style = Paint.Style.FILL
        p.color = fill
        c.drawCircle(cx, cy, r, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = (if (on) 3f else 1f) * dp
        p.color = if (on) Color.WHITE else Color.argb(90, 255, 255, 255)
        c.drawCircle(cx, cy, r + (if (on) 1.5f else 0.5f) * dp, p)
    }
}
