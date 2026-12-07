package com.inkwave.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.text.InputType
import android.util.LruCache
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotation
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat

// Drawing helpers and the page view of Edit PDF.

object EditDraw {
    fun lum(c: Int): Int = Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)

    internal val faces = arrayOfNulls<Typeface>(12)

    fun face(font: Int, bold: Boolean, italic: Boolean): Typeface {
        val fi = if (font == 1) 1 else if (font == 2) 2 else 0
        val key = fi * 4 + (if (bold) 1 else 0) + (if (italic) 2 else 0)
        val hit = faces[key]
        if (hit != null) return hit
        val st = if (bold && italic) Typeface.BOLD_ITALIC else if (bold) Typeface.BOLD else if (italic) Typeface.ITALIC else Typeface.NORMAL
        val fam = if (font == 1) Typeface.SERIF else if (font == 2) Typeface.MONOSPACE else Typeface.SANS_SERIF
        val tf = Typeface.create(fam, st)
        faces[key] = tf
        return tf
    }

    // Paints are reused for every drawing call (one set per thread) so scrolling stays smooth.
    internal class Paints {
        val img = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val fill = Paint()
        val text = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = RectF()
    }

    internal val tp: ThreadLocal<Paints> = ThreadLocal.withInitial { Paints() }

    fun fit(e: EItem) {
        if (e.kind != 1) return
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.typeface = face(e.font, e.bold, e.italic)
        p.textSize = e.size
        val ls = e.text.split("\n")
        var mw = 0f
        for (l in ls) mw = max(mw, p.measureText(l))
        e.w = max(mw, e.size)
        e.h = ls.size * e.size * 1.2f
    }

    fun drawItem(c: Canvas, e: EItem, imgs: Map<Int, Bitmap>) {
        val ps = tp.get() ?: return
        if (e.kind == 2) {
            val b = imgs[e.imgId] ?: return
            ps.rect.set(e.x, e.y, e.x + e.w, e.y + e.h)
            c.drawBitmap(b, null, ps.rect, ps.img)
            return
        }
        if (e.kind == 0) {
            ps.fill.style = Paint.Style.FILL
            ps.fill.color = e.bg
            c.drawRect(e.x - 1.2f, e.y - 1.2f, e.x + e.w + 1.2f, e.y + e.h + 1.2f, ps.fill)
        }
        if (e.deleted || e.text.isEmpty()) return
        val p = ps.text
        p.typeface = face(e.font, e.bold, e.italic)
        p.textSize = e.size
        p.color = e.color
        val lineH = e.size * 1.2f
        val t = e.text
        if (t.indexOf('\n') < 0) {
            drawLine(c, e, t, 0, p, lineH)
        } else {
            val ls = t.split("\n")
            for (i in ls.indices) drawLine(c, e, ls[i], i, p, lineH)
        }
    }

    internal fun drawLine(c: Canvas, e: EItem, s: String, i: Int, p: Paint, lineH: Float) {
        val wd = p.measureText(s)
        val sx = if (e.align == 1) e.x + e.w / 2f - wd / 2f else if (e.align == 2) e.x + e.w - wd else e.x
        val base = (if (e.kind == 0) e.base else e.y + e.size) + i * lineH
        c.drawText(s, sx, base, p)
    }

    fun sampleBg(b: Bitmap, sc: Float, l: Float, t: Float, r: Float, bt: Float): Int {
        val vals = ArrayList<Int>()
        val pad = 2
        val x0 = (l * sc).toInt() - pad
        val x1 = (r * sc).toInt() + pad
        val y0 = (t * sc).toInt() - pad
        val y1 = (bt * sc).toInt() + pad
        val sx = max(1, (x1 - x0) / 12)
        val sy = max(1, (y1 - y0) / 6)
        var x = x0
        while (x <= x1) {
            if (x >= 0 && x < b.width) {
                if (y0 >= 0 && y0 < b.height) vals.add(b.getPixel(x, y0))
                if (y1 >= 0 && y1 < b.height) vals.add(b.getPixel(x, y1))
            }
            x += sx
        }
        var y = y0
        while (y <= y1) {
            if (y >= 0 && y < b.height) {
                if (x0 >= 0 && x0 < b.width) vals.add(b.getPixel(x0, y))
                if (x1 >= 0 && x1 < b.width) vals.add(b.getPixel(x1, y))
            }
            y += sy
        }
        if (vals.isEmpty()) return Color.WHITE
        vals.sortBy { lum(it) }
        return vals[vals.size / 2] or (0xFF shl 24)
    }

    fun sampleInk(b: Bitmap, sc: Float, l: Float, t: Float, r: Float, bt: Float, bg: Int): Int {
        val x0 = max(0, (l * sc).toInt())
        val x1 = min(b.width - 1, (r * sc).toInt())
        val y0 = max(0, (t * sc).toInt())
        val y1 = min(b.height - 1, (bt * sc).toInt())
        if (x1 <= x0 || y1 <= y0) return Color.BLACK
        val stepX = max(1, (x1 - x0) / 80)
        val stepY = max(1, (y1 - y0) / 20)
        var best = Color.BLACK
        var bd = -1
        val bl = lum(bg)
        var y = y0
        while (y <= y1) {
            var x = x0
            while (x <= x1) {
                val p = b.getPixel(x, y)
                val dd = abs(lum(p) - bl)
                if (dd > bd) {
                    bd = dd
                    best = p
                }
                x += stepX
            }
            y += stepY
        }
        if (bd < 60) return Color.BLACK
        return best or (0xFF shl 24)
    }
}

class EditPageView(context: Context) : View(context) {
    var page: EPage? = null
    var blocks: List<EBlock> = emptyList()
    var bmp: Bitmap? = null
    var ptW = 595f
    var ptH = 842f
    var imgs: Map<Int, Bitmap> = emptyMap()
    var onBlock: ((EPage, Int) -> Unit)? = null
    var onItem: ((EPage, EItem) -> Unit)? = null
    var onEmpty: ((EPage, Float, Float) -> Unit)? = null
    var onDragStart: (() -> Unit)? = null
    var addModeOn: () -> Boolean = { false }

    internal val dens = context.resources.displayMetrics.density
    internal val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    internal val boxP = Paint(Paint.ANTI_ALIAS_FLAG)
    internal val rf = RectF()
    internal val edited = HashSet<Int>()
    internal var dashVs = -1f
    internal var dashFx: DashPathEffect? = null
    internal val slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    internal var downX = 0f
    internal var downY = 0f
    internal var moved = false
    internal var dragItem: EItem? = null
    internal var startX = 0f
    internal var startY = 0f

    override fun onMeasure(ws: Int, hs: Int) {
        val w = MeasureSpec.getSize(ws)
        val h = (w * ptH / ptW).toInt()
        setMeasuredDimension(w, max(h, 1))
    }

    override fun onDraw(c: Canvas) {
        val b = bmp
        if (b != null) {
            rf.set(0f, 0f, width.toFloat(), height.toFloat())
            c.drawBitmap(b, null, rf, paint)
        } else {
            c.drawColor(Color.WHITE)
        }
        val vs = width / ptW
        val pg = page ?: return
        c.save()
        c.scale(vs, vs)
        edited.clear()
        for (e in pg.items) if (e.kind == 0) edited.add(e.block)
        boxP.style = Paint.Style.STROKE
        boxP.strokeWidth = 1.2f * dens / vs
        if (dashVs != vs) {
            dashVs = vs
            dashFx = DashPathEffect(floatArrayOf(5f * dens / vs, 3.5f * dens / vs), 0f)
        }
        boxP.pathEffect = dashFx
        boxP.color = Color.argb(210, 60, 130, 255)
        for (i in blocks.indices) {
            if (edited.contains(i)) continue
            val bl = blocks[i]
            rf.set(bl.x - 1.5f, bl.top() - 1f, bl.x2 + 1.5f, bl.bottom() + 1f)
            c.drawRoundRect(rf, 2f, 2f, boxP)
        }
        for (e in pg.items) EditDraw.drawItem(c, e, imgs)
        boxP.color = Color.argb(220, 255, 140, 0)
        for (e in pg.items) {
            if (e.kind == 0) {
                rf.set(e.x - 1.5f, e.y - 1f, e.x + max(e.w, 4f) + 1.5f, e.y + e.h + 1f)
                c.drawRoundRect(rf, 2f, 2f, boxP)
            } else {
                rf.set(e.x - 2f, e.y - 2f, e.x + e.w + 2f, e.y + e.h + 2f)
                c.drawRoundRect(rf, 2f, 2f, boxP)
            }
        }
        c.restore()
    }

    internal fun inside(e: EItem, px: Float, py: Float): Boolean {
        val m = 4f
        return px >= e.x - m && px <= e.x + e.w + m && py >= e.y - m && py <= e.y + e.h + m
    }

    internal fun hitMovable(px: Float, py: Float): EItem? {
        val pg = page ?: return null
        for (i in pg.items.indices.reversed()) {
            val e = pg.items[i]
            if (e.kind != 0 && inside(e, px, py)) return e
        }
        return null
    }

    internal fun hitAny(px: Float, py: Float): EItem? {
        val pg = page ?: return null
        for (i in pg.items.indices.reversed()) {
            val e = pg.items[i]
            if (inside(e, px, py)) return e
        }
        return null
    }

    internal fun hitBlock(px: Float, py: Float): Int {
        for (i in blocks.indices) {
            val b = blocks[i]
            if (px >= b.x - 3f && px <= b.x2 + 3f && py >= b.top() - 3f && py <= b.bottom() + 3f) return i
        }
        return -1
    }

    override fun performClick(): Boolean {
        return super.performClick()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val vs = width / ptW
        val px = e.x / vs
        val py = e.y / vs
        val pg = page ?: return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x
                downY = e.y
                moved = false
                val di = if (addModeOn()) null else hitMovable(px, py)
                dragItem = di
                if (di != null) {
                    startX = di.x
                    startY = di.y
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val di = dragItem
                if (di != null) {
                    if (!moved && hypot(e.x - downX, e.y - downY) > slop) {
                        moved = true
                        onDragStart?.invoke()
                    }
                    if (moved) {
                        di.x = min(max(0f, startX + (e.x - downX) / vs), max(0f, ptW - di.w))
                        di.y = min(max(0f, startY + (e.y - downY) / vs), max(0f, ptH - di.h))
                        invalidate()
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                if (!moved) {
                    performClick()
                    if (addModeOn()) {
                        onEmpty?.invoke(pg, px, py)
                    } else {
                        val hi = hitAny(px, py)
                        if (hi != null) {
                            onItem?.invoke(pg, hi)
                        } else {
                            val bi = hitBlock(px, py)
                            if (bi >= 0) onBlock?.invoke(pg, bi) else onEmpty?.invoke(pg, px, py)
                        }
                    }
                }
                dragItem = null
            }
            MotionEvent.ACTION_CANCEL -> {
                dragItem = null
            }
        }
        return true
    }
}
