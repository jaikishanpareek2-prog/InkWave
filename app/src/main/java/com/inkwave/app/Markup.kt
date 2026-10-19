package com.inkwave.app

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

class MarkupActivity : Activity() {
    private val dens get() = resources.displayMetrics.density
    private var mv: MarkView? = null
    private val toolChips = ArrayList<TextView>()
    private val toolIds = ArrayList<Int>()
    private val swatches = ArrayList<View>()
    private var undoBtn: TextView? = null
    private var redoBtn: TextView? = null
    private val palette = intArrayOf(
        Color.rgb(25, 25, 25), Color.rgb(230, 40, 40), Color.rgb(30, 90, 220),
        Color.rgb(30, 160, 80), Color.rgb(255, 214, 0), Color.rgb(255, 140, 0), Color.rgb(150, 60, 200)
    )

    private fun d(v: Int): Int = (v * dens).toInt()

    private fun styleChip(t: TextView, on: Boolean) {
        val g = if (on) GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(CORAL, SAFFRON)) else GradientDrawable()
        if (!on) g.setColor(Color.rgb(48, 43, 118))
        g.cornerRadius = d(14).toFloat()
        t.background = g
        t.setTextColor(if (on) INDIGO else Color.WHITE)
    }

    private fun makeChip(text: String, f: () -> Unit): TextView {
        val t = TextView(this)
        t.text = text
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        t.gravity = Gravity.CENTER
        t.setPadding(d(6), 0, d(6), 0)
        t.maxLines = 1
        styleChip(t, false)
        t.setOnClickListener { f() }
        return t
    }

    private fun refreshHistory() {
        val v = mv ?: return
        undoBtn?.alpha = if (v.canUndo()) 1f else 0.4f
        redoBtn?.alpha = if (v.canRedo()) 1f else 0.4f
    }

    private fun refreshTools() {
        val v = mv ?: return
        for (i in 0 until toolChips.size) styleChip(toolChips[i], toolIds[i] == v.tool)
    }

    private fun pickColor(i: Int) {
        val v = mv ?: return
        v.color = palette[i]
        for (k in 0 until swatches.size) {
            val sv = swatches[k]
            if (sv is SwatchView) {
                sv.on = (k == i)
                sv.invalidate()
            }
        }
    }

    private fun pickTool(t: Int) {
        val v = mv ?: return
        if (t == MarkKit.HI && v.tool != MarkKit.HI) {
            pickColor(4)
        } else if (t != MarkKit.HI && v.tool == MarkKit.HI && v.color == palette[4]) {
            pickColor(1)
        }
        v.tool = t
        refreshTools()
    }

    private fun askText(v: MarkView, nx: Float, ny: Float) {
        val et = EditText(this)
        et.hint = tr("Type your text", "Напиши текст")
        et.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        et.maxLines = 4
        val box = LinearLayout(this)
        box.setPadding(d(22), d(8), d(22), 0)
        box.addView(et, LinearLayout.LayoutParams(MATCH, WRAP))
        val dlg = AlertDialog.Builder(this)
            .setTitle(tr("Text on the page", "Текст на странице"))
            .setView(box)
            .setPositiveButton("OK") { _, _ ->
                val s = et.text.toString().trim()
                if (s.isNotEmpty()) v.addText(nx, ny, s)
            }
            .setNegativeButton(tr("Cancel", "Отмена"), null)
            .create()
        dlg.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        dlg.show()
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
        window.statusBarColor = Color.rgb(42, 27, 110)
        window.navigationBarColor = INDIGO
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(INDIGO)

        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        top.setPadding(d(14), d(12), d(14), d(10))
        top.setBackgroundColor(Color.rgb(42, 27, 110))
        val back = TextView(this)
        back.text = "‹"
        back.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
        back.setTextColor(Color.WHITE)
        back.gravity = Gravity.CENTER
        val bbg = GradientDrawable()
        bbg.shape = GradientDrawable.OVAL
        bbg.setColor(Color.argb(40, 255, 255, 255))
        back.background = bbg
        back.setOnClickListener { onBackPressed() }
        top.addView(back, LinearLayout.LayoutParams(d(42), d(42)))
        val tt = TextView(this)
        tt.text = tr("Markup", "Пометки")
        tt.setTextColor(Color.WHITE)
        tt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
        tt.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        tt.setPadding(d(12), 0, 0, 0)
        top.addView(tt, LinearLayout.LayoutParams(0, WRAP, 1f))
        root.addView(top, LinearLayout.LayoutParams(MATCH, WRAP))

        val v = MarkView(this)
        v.bmp = pageBmp
        v.items = ArrayList(MarkKit.initial)
        v.setBackgroundColor(Color.rgb(12, 11, 34))
        v.onTextTap = { nx, ny -> askText(v, nx, ny) }
        v.onHistory = { refreshHistory() }
        mv = v
        root.addView(v, LinearLayout.LayoutParams(MATCH, 0, 1f))

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.VERTICAL
        bar.setPadding(d(12), d(8), d(12), d(12))
        bar.setBackgroundColor(Color.rgb(28, 25, 76))

        val rowA = LinearLayout(this)
        rowA.orientation = LinearLayout.HORIZONTAL
        val rowB = LinearLayout(this)
        rowB.orientation = LinearLayout.HORIZONTAL
        val labels = arrayOf(tr("✏ Pen", "✏ Ручка"), tr("Highlight", "Маркер"), tr("T Text", "T Текст"), tr("➜ Arrow", "➜ Стрелка"), tr("▭ Box", "▭ Рамка"), tr("◯ Circle", "◯ Круг"), tr("⌫ Eraser", "⌫ Ластик"))
        val ids = intArrayOf(MarkKit.PEN, MarkKit.HI, MarkKit.TEXT, MarkKit.ARROW, MarkKit.BOX, MarkKit.OVAL, MarkKit.ERASE)
        for (i in 0 until labels.size) {
            val ch = makeChip(labels[i]) { pickTool(ids[i]) }
            toolChips.add(ch)
            toolIds.add(ids[i])
            val lp = LinearLayout.LayoutParams(0, d(42), 1f)
            lp.setMargins(d(3), d(3), d(3), d(3))
            if (i < 4) rowA.addView(ch, lp) else rowB.addView(ch, lp)
        }
        bar.addView(rowA, LinearLayout.LayoutParams(MATCH, WRAP))
        bar.addView(rowB, LinearLayout.LayoutParams(MATCH, WRAP))

        val sw = LinearLayout(this)
        sw.orientation = LinearLayout.HORIZONTAL
        sw.gravity = Gravity.CENTER
        for (i in 0 until palette.size) {
            val dot = SwatchView(this)
            dot.fill = palette[i]
            dot.setOnClickListener { pickColor(i) }
            swatches.add(dot)
            val lp = LinearLayout.LayoutParams(d(38), d(38))
            lp.setMargins(d(5), d(8), d(5), d(8))
            sw.addView(dot, lp)
        }
        bar.addView(sw, LinearLayout.LayoutParams(MATCH, WRAP))

        val sizeRow = LinearLayout(this)
        sizeRow.orientation = LinearLayout.HORIZONTAL
        sizeRow.gravity = Gravity.CENTER_VERTICAL
        val lb = TextView(this)
        lb.text = tr("Size", "Размер")
        lb.setTextColor(Color.WHITE)
        lb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        sizeRow.addView(lb, LinearLayout.LayoutParams(d(60), WRAP))
        val sk = SeekBar(this)
        sk.max = 19
        sk.progress = 5
        v.level = 6
        sk.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                v.level = p + 1
            }

            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        sizeRow.addView(sk, LinearLayout.LayoutParams(0, WRAP, 1f))
        bar.addView(sizeRow, LinearLayout.LayoutParams(MATCH, WRAP))

        val btnRow = LinearLayout(this)
        btnRow.orientation = LinearLayout.HORIZONTAL
        val ub = makeChip("↶ " + tr("Undo", "Назад")) { v.undo() }
        undoBtn = ub
        val u1 = LinearLayout.LayoutParams(0, d(48), 1f)
        u1.setMargins(d(4), d(8), d(4), 0)
        btnRow.addView(ub, u1)
        val rb = makeChip("↷ " + tr("Redo", "Вперёд")) { v.redo() }
        redoBtn = rb
        val u2 = LinearLayout.LayoutParams(0, d(48), 1f)
        u2.setMargins(d(4), d(8), d(4), 0)
        btnRow.addView(rb, u2)
        val ok = makeChip(tr("Done ✓", "Готово ✓")) {
            MarkKit.result = ArrayList(v.items)
            setResult(RESULT_OK, Intent())
            finish()
        }
        styleChip(ok, true)
        val u3 = LinearLayout.LayoutParams(0, d(48), 1f)
        u3.setMargins(d(4), d(8), d(4), 0)
        btnRow.addView(ok, u3)
        bar.addView(btnRow, LinearLayout.LayoutParams(MATCH, WRAP))
        root.addView(bar, LinearLayout.LayoutParams(MATCH, WRAP))
        setContentView(root)
        pickColor(1)
        refreshTools()
        refreshHistory()
    }

    override fun onBackPressed() {
        val v = mv
        if (v != null && v.changed) {
            AlertDialog.Builder(this)
                .setMessage(tr("Leave without saving your drawing?", "Выйти без сохранения рисунка?"))
                .setPositiveButton(tr("Leave", "Выйти")) { _, _ -> finish() }
                .setNegativeButton(tr("Stay", "Остаться"), null)
                .show()
        } else {
            finish()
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
