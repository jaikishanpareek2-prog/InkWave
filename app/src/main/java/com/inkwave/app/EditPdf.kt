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

// Edit PDF: tap text to change it, add text, add pictures, move or delete pages.
// Edited pages are redrawn as pictures (old text is really gone), other pages stay untouched.

class EBlock(val x: Float, var x2: Float, val y: Float, val fs: Float, var text: String, val bold: Boolean, val italic: Boolean, val font: Int) {
    var topOv = Float.NaN
    var botOv = Float.NaN
    fun top(): Float = if (topOv.isNaN()) y - fs * 0.9f else topOv
    fun bottom(): Float = if (botOv.isNaN()) y + fs * 0.28f else botOv
}

class EItem(
    val kind: Int, // 0 changed original text, 1 new text, 2 picture
    val block: Int,
    var x: Float, var y: Float, var w: Float, var h: Float,
    var text: String, var size: Float,
    var bold: Boolean, var italic: Boolean, var color: Int, var align: Int, var font: Int,
    var imgId: Int, var deleted: Boolean, var bg: Int, var base: Float
) {
    fun copy(): EItem = EItem(kind, block, x, y, w, h, text, size, bold, italic, color, align, font, imgId, deleted, bg, base)
}

class EPage(val src: Int) {
    val items = ArrayList<EItem>()
    fun copy(): EPage {
        val p = EPage(src)
        for (i in items) p.items.add(i.copy())
        return p
    }
}

object EditDraw {
    fun lum(c: Int): Int = Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)

    private val faces = arrayOfNulls<Typeface>(12)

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
    private class Paints {
        val img = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val fill = Paint()
        val text = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = RectF()
    }

    private val tp: ThreadLocal<Paints> = ThreadLocal.withInitial { Paints() }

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

    private fun drawLine(c: Canvas, e: EItem, s: String, i: Int, p: Paint, lineH: Float) {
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

    private val dens = context.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val boxP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rf = RectF()
    private val edited = HashSet<Int>()
    private var dashVs = -1f
    private var dashFx: DashPathEffect? = null
    private val slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var downX = 0f
    private var downY = 0f
    private var moved = false
    private var dragItem: EItem? = null
    private var startX = 0f
    private var startY = 0f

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

    private fun inside(e: EItem, px: Float, py: Float): Boolean {
        val m = 4f
        return px >= e.x - m && px <= e.x + e.w + m && py >= e.y - m && py <= e.y + e.h + m
    }

    private fun hitMovable(px: Float, py: Float): EItem? {
        val pg = page ?: return null
        for (i in pg.items.indices.reversed()) {
            val e = pg.items[i]
            if (e.kind != 0 && inside(e, px, py)) return e
        }
        return null
    }

    private fun hitAny(px: Float, py: Float): EItem? {
        val pg = page ?: return null
        for (i in pg.items.indices.reversed()) {
            val e = pg.items[i]
            if (inside(e, px, py)) return e
        }
        return null
    }

    private fun hitBlock(px: Float, py: Float): Int {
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

class EditPdfActivity : ComponentActivity() {
    private val ui = Handler(Looper.getMainLooper())
    private val exec = Executors.newSingleThreadExecutor()
    private val palette by lazy { nativeInkPalette(this) }
    private val dens get() = resources.displayMetrics.density
    private var srcFile: File? = null
    private var pfd: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null
    private var pdDoc: PDDocument? = null
    private val sizes = ArrayList<FloatArray>()
    private var pages = ArrayList<EPage>()
    private val blocksOf = ConcurrentHashMap<Int, List<EBlock>>()
    private val cache = LruCache<Int, Bitmap>(8)
    private val pendingR = HashSet<Int>()
    private val imgs = HashMap<Int, Bitmap>()
    private var imgSeq = 1
    private val undoStack = ArrayList<List<EPage>>()
    private var list: ListView? = null
    private var adapter: PageAdapter? = null
    private var addMode = false
    private var undoOn by mutableStateOf(false)
    private var hintOn by mutableStateOf(false)
    private var busyMsg by mutableStateOf<String?>(null)
    private var savedUri by mutableStateOf<Uri?>(null)
    private var leaveAsk by mutableStateOf(false)
    private var imgDlg by mutableStateOf<Pair<EPage, EItem>?>(null)
    private var pagesDlg by mutableStateOf<Int?>(null)
    private var textDlg by mutableStateOf<TextDlgData?>(null)
    private var outFile: File? = null
    private var rasterAsk by mutableStateOf(0)
    private var restoreAsk by mutableStateOf(false)
    private var pendingRestore: EditDraft.Parsed? = null
    private val draftImgs = HashSet<Int>()
    private var fallbackUsed = false

    private fun d(v: Int): Int = (v * dens).toInt()

    private fun toast(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    }

    private fun setChipOn(t: TextView, on: Boolean) {
        t.setTextColor(if (on) palette.onPrimary else palette.text)
        val bg = GradientDrawable()
        bg.setColor(if (on) palette.primary else palette.surface2)
        bg.cornerRadius = d(24).toFloat()
        bg.setStroke(d(1), if (on) palette.primary else palette.outline)
        t.background = bg
    }

    private fun chipView(text: String, on: Boolean, f: (TextView) -> Unit): TextView {
        val t = TextView(this)
        t.text = text
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        t.setTypeface(t.typeface, Typeface.BOLD)
        t.gravity = Gravity.CENTER
        t.setPadding(d(16), 0, d(16), 0)
        setChipOn(t, on)
        t.setOnClickListener { f(t) }
        return t
    }

    inner class PageAdapter : BaseAdapter() {
        override fun getCount(): Int = pages.size
        override fun getItem(i: Int): Any = pages[i]
        override fun getItemId(i: Int): Long = i.toLong()
        override fun getView(i: Int, cv: View?, parent: ViewGroup?): View {
            val v = (cv as? EditPageView) ?: makePageView()
            val pg = pages[i]
            val sz = sizes[pg.src]
            v.page = pg
            v.ptW = sz[0]
            v.ptH = sz[1]
            v.imgs = imgs
            v.blocks = blocksOf[pg.src] ?: emptyList()
            v.bmp = cache.get(pg.src)
            if (v.bmp == null || !blocksOf.containsKey(pg.src)) queueRender(pg.src)
            v.requestLayout()
            v.invalidate()
            return v
        }
    }

    private fun makePageView(): EditPageView {
        val v = EditPageView(this)
        v.layoutParams = AbsListView.LayoutParams(MATCH, WRAP)
        v.onBlock = { pg, bi -> showTextDialog(pg, null, bi, 0f, 0f) }
        v.onItem = { pg, item -> if (item.kind == 2) showImageDialog(pg, item) else showTextDialog(pg, item, -1, 0f, 0f) }
        v.onEmpty = { pg, x, y ->
            if (addMode) {
                addMode = false
                showTextDialog(pg, null, -1, x, y)
            }
        }
        v.addModeOn = { addMode }
        v.onDragStart = { pushUndo() }
        return v
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        PDFBoxResourceLoader.init(applicationContext)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                askLeave()
            }
        })
        val act = this
        setContent {
            InkWaveTheme(ThemeStore.load(act)) {
                InkSystemBars()
                EditScreen()
            }
        }
        val given = intent.data
        if (given != null) loadPdf(given) else if (EditDraft.keep(cacheDir)) restoreAsk = true else pickPdf()
    }

    @Composable
    private fun EditScreen() {
        val c = Ink.colors
        val names = listOf(tr("Add text", "Добавить текст"), tr("Add image", "Добавить фото"), tr("Pages", "Страницы"))
        Box(
            Modifier
                .fillMaxSize()
                .background(c.bg)
                .systemBarsPadding()
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ScRound(description = tr("Back", "Назад"), onClick = { askLeave() }) { InkIcon(IconKind.BACK, c.text, Modifier.size(22.dp)) }
                    InkText(tr("Edit PDF", "Править PDF"), Modifier.weight(1f).padding(start = 12.dp), size = 20, color = c.text, maxLines = 1)
                    ScRound(Modifier.alpha(if (undoOn) 1f else 0.4f).semantics { contentDescription = tr("Undo", "Отменить") }, onClick = { if (undoOn) undo() }) {
                        InkIcon(IconKind.UNDO, c.text, Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    EpBigButton(tr("Save", "Сохранить"), primary = true) { save() }
                }
                AndroidView(
                    factory = { ctx ->
                        val lv = ListView(ctx)
                        lv.divider = ColorDrawable(Color.TRANSPARENT)
                        lv.dividerHeight = d(12)
                        lv.setPadding(d(10), d(10), d(10), d(10))
                        lv.clipToPadding = false
                        lv.selector = ColorDrawable(Color.TRANSPARENT)
                        val ad = PageAdapter()
                        adapter = ad
                        lv.adapter = ad
                        list = lv
                        lv
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
                if (hintOn) {
                    InkText(
                        tr("Tap any text with a dotted box to change it", "Нажми на текст в рамке, чтобы изменить его"),
                        Modifier.fillMaxWidth().background(c.surface2).padding(horizontal = 12.dp, vertical = 8.dp),
                        size = 13,
                        color = c.subtle,
                        align = TextAlign.Center
                    )
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(c.surface)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScAction(names[0], IconKind.TEXT, Modifier.weight(1f)) { startAddText() }
                    ScAction(names[1], IconKind.IMAGE, Modifier.weight(1f)) { pickImage() }
                    ScAction(names[2], IconKind.LIBRARY, Modifier.weight(1f)) { showPagesDialog() }
                }
            }
            EditDialogs()
        }
    }

    @Composable
    private fun EditDialogs() {
        val c = Ink.colors
        val td = textDlg
        if (td != null) TextDialog(td)
        val bm = busyMsg
        if (bm != null) BusyDialog(bm, null)
        val su = savedUri
        if (su != null) SavedPdfDialog(this@EditPdfActivity, su) { savedUri = null }
        if (rasterAsk > 0) {
            val n = rasterAsk
            ScDialog(
                title = tr("Save your changes?", "Сохранить изменения?"),
                onDismiss = { rasterAsk = 0 },
                confirm = { ScTextBtn(tr("Continue", "Продолжить"), { rasterAsk = 0; doSave() }) },
                dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { rasterAsk = 0 }) }
            ) {
                InkText(
                    tr(
                        n.toString() + " page(s) you changed will be saved as pictures, so their text can no longer be selected or searched. Pages you did not change stay exactly as they were.",
                        n.toString() + " стр. с вашими правками сохранятся как картинки, поэтому их текст нельзя будет выделять и искать. Страницы без правок останутся как были."
                    ), size = 15, color = c.text
                )
            }
        }
        if (restoreAsk) {
            ScDialog(
                title = tr("Continue your unfinished edit?", "Продолжить незаконченную правку?"),
                cancelable = false,
                onDismiss = { },
                confirm = { ScTextBtn(tr("Continue", "Продолжить"), { restoreAsk = false; restoreDraft() }) },
                dismiss = { ScTextBtn(tr("Start new", "Начать заново"), { restoreAsk = false; EditDraft.clear(cacheDir); pickPdf() }) }
            ) { InkText(tr("InkWave kept your last changes when it was closed.", "InkWave сохранил ваши последние правки, когда приложение закрылось."), size = 15, color = c.text) }
        }
        if (leaveAsk) {
            ScDialog(
                title = tr("Leave without saving?", "Выйти без сохранения?"),
                onDismiss = { leaveAsk = false },
                confirm = { ScTextBtn(tr("Leave", "Выйти"), { EditDraft.clear(cacheDir); finish() }) },
                dismiss = { ScTextBtn(tr("Stay", "Остаться"), { leaveAsk = false }) }
            ) { InkText(tr("Your changes will be lost.", "Изменения будут потеряны."), size = 16, color = c.text) }
        }
        val im = imgDlg
        if (im != null) {
            ScDialog(
                title = tr("Picture", "Фото"),
                onDismiss = { imgDlg = null },
                dismiss = { ScTextBtn(tr("Close", "Закрыть"), { imgDlg = null }) }
            ) {
                Column {
                    ScRow(tr("Bigger", "Больше")) { imgDlg = null; imageAction(im.first, im.second, 0) }
                    ScRow(tr("Smaller", "Меньше")) { imgDlg = null; imageAction(im.first, im.second, 1) }
                    ScRow(tr("Remove picture", "Убрать фото"), danger = true) { imgDlg = null; imageAction(im.first, im.second, 2) }
                }
            }
        }
        val pc = pagesDlg
        if (pc != null) {
            ScDialog(
                title = tr("Page ", "Страница ") + (pc + 1) + " / " + pages.size,
                onDismiss = { pagesDlg = null },
                dismiss = { ScTextBtn(tr("Close", "Закрыть"), { pagesDlg = null }) }
            ) {
                Column {
                    ScRow(tr("Move up", "Выше")) { pagesDlg = null; pageAction(pc, 0) }
                    ScRow(tr("Move down", "Ниже")) { pagesDlg = null; pageAction(pc, 1) }
                    ScRow(tr("Delete this page", "Удалить страницу"), danger = true) { pagesDlg = null; pageAction(pc, 2) }
                }
            }
        }
    }

    private fun askLeave() {
        if (undoStack.isEmpty()) finish() else leaveAsk = true
    }

    private fun pickPdf() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "application/pdf"
        startActivityForResult(i, 20)
    }

    private fun pickImage() {
        if (pages.isEmpty()) return
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "image/*"
        startActivityForResult(i, 21)
    }

    private fun startAddText() {
        if (pages.isEmpty()) return
        addMode = true
        toast(tr("Tap the page where the text should go", "Нажми на страницу, куда поставить текст"))
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (res != RESULT_OK || data == null) {
            if (req == 20 && pages.isEmpty()) finish()
            return
        }
        val u = data.data ?: return
        if (req == 20) loadPdf(u) else if (req == 21) addImage(u) else if (req == 22) saveTo(u)
    }

    private fun showBusy(msg: String) {
        busyMsg = msg
    }

    private fun loadPdf(u: Uri) {
        showBusy(tr("Opening your PDF...", "Открываю PDF..."))
        exec.execute {
            var ok = false
            try {
                TempFiles.delete(srcFile)
                val f = TempFiles.fresh(cacheDir, "edit_src", ".pdf")
                val st = contentResolver.openInputStream(u) ?: throw Exception("open")
                st.use { s -> FileOutputStream(f).use { o -> s.copyTo(o) } }
                val p = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
                val r = PdfRenderer(p)
                val szs = ArrayList<FloatArray>()
                for (i in 0 until r.pageCount) {
                    val pg = r.openPage(i)
                    szs.add(floatArrayOf(pg.width.toFloat(), pg.height.toFloat()))
                    pg.close()
                }
                var doc: PDDocument? = null
                try {
                    doc = FileInputStream(f).use { PDDocument.load(it) }
                } catch (t: Throwable) { Diag.handle(t);
                    doc = null
                }
                srcFile = f
                pfd = p
                renderer = r
                pdDoc = doc
                sizes.clear()
                sizes.addAll(szs)
                ok = szs.isNotEmpty()
            } catch (t: Throwable) { Diag.handle(t);
                ok = false
            }
            ui.post {
                busyMsg = null
                if (!ok) {
                    toast(tr("Could not open this PDF. If it has a password, use Unlock first.", "Не удалось открыть PDF. Если у него есть пароль, сначала сними его."))
                    if (pages.isEmpty()) finish()
                } else {
                    blocksOf.clear()
                    cache.evictAll()
                    undoStack.clear()
                    pages = ArrayList()
                    for (i in 0 until sizes.size) pages.add(EPage(i))
                    val pr = pendingRestore
                    pendingRestore = null
                    if (pr != null && pr.pages.all { it.src in 0 until sizes.size }) {
                        undoStack.add(snapshot())
                        pages = ArrayList(pr.pages)
                        imgSeq = max(imgSeq, pr.imgSeq)
                        updateUndo()
                        toast(tr("Your unfinished edit is back", "Ваша правка восстановлена"))
                    } else {
                        if (pr != null) imgs.clear()
                        EditDraft.clear(cacheDir)
                        draftImgs.clear()
                    }
                    hintOn = pr == null
                    refreshList()
                }
            }
        }
    }

    private fun queueRender(src: Int) {
        if (!pendingR.add(src)) return
        exec.execute {
            try {
                val r = renderer
                if (r != null && src < sizes.size) {
                    if (cache.get(src) == null) {
                        val sz = sizes[src]
                        val bw = min(1300, (resources.displayMetrics.widthPixels * 1.4f).toInt())
                        val sc = bw / sz[0]
                        val bh = max(1, (sz[1] * sc).toInt())
                        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        val pg = r.openPage(src)
                        try {
                            pg.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        } finally {
                            pg.close()
                        }
                        cache.put(src, bmp)
                    }
                    if (!blocksOf.containsKey(src)) {
                        var bl = extractBlocks(src)
                        if (bl.size < 2) {
                            ui.post {
                                adapter?.notifyDataSetChanged()
                                toast(tr("Reading the scanned page, please wait...", "Читаю отсканированную страницу, подождите..."))
                            }
                            bl = ocrBlocks(src)
                        }
                        blocksOf[src] = bl
                    }
                }
            } catch (t: Throwable) { Diag.handle(t);
                if (!blocksOf.containsKey(src)) blocksOf[src] = emptyList()
            }
            ui.post {
                pendingR.remove(src)
                adapter?.notifyDataSetChanged()
            }
        }
    }

    private fun ocrBlocks(src: Int): List<EBlock> {
        val r = renderer ?: return emptyList()
        val sz = sizes[src]
        val sc = min(2400f / max(sz[0], sz[1]), 3.4f)
        val bw = max(1, (sz[0] * sc).toInt())
        val bh = max(1, (sz[1] * sc).toInt())
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        val pg = r.openPage(src)
        try {
            pg.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        } finally {
            pg.close()
        }
        var out: List<EBlock> = emptyList()
        try {
            out = OcrLayout.parse(OcrLayout.hocr(this, bmp), sc)
        } catch (t: Throwable) { Diag.handle(t);
        } finally {
            bmp.recycle()
        }
        return out
    }

    private fun extractBlocks(src: Int): List<EBlock> {
        val doc = pdDoc ?: return emptyList()
        val words = ArrayList<EBlock>()
        try {
            val st = object : PDFTextStripper() {
                override fun writeString(text: String, textPositions: List<TextPosition>) {
                    if (textPositions.isEmpty() || text.isBlank()) return
                    val a = textPositions[0]
                    val z = textPositions[textPositions.size - 1]
                    val fs = a.fontSizeInPt
                    if (fs <= 1f) return
                    var nm = ""
                    try {
                        nm = a.font.name ?: ""
                    } catch (t: Throwable) { Diag.handle(t);
                    }
                    val low = nm.lowercase()
                    val bold = low.contains("bold") || low.contains("black") || low.contains("heavy")
                    val italic = low.contains("italic") || low.contains("oblique")
                    val fk = if (low.contains("courier") || low.contains("mono")) 2 else if (low.contains("times") || low.contains("serif") || low.contains("georgia") || low.contains("garamond") || low.contains("cambria") || low.contains("book")) 1 else 0
                    words.add(EBlock(a.xDirAdj, z.xDirAdj + z.widthDirAdj, a.yDirAdj, fs, text.trim(), bold, italic, fk))
                }
            }
            st.setSortByPosition(true)
            st.setStartPage(src + 1)
            st.setEndPage(src + 1)
            st.getText(doc)
        } catch (t: Throwable) { Diag.handle(t);
        }
        val out = ArrayList<EBlock>()
        for (w in words) {
            if (out.size >= 500) break
            val last = if (out.isEmpty()) null else out[out.size - 1]
            if (last != null && abs(w.y - last.y) < last.fs * 0.4f && w.x - last.x2 < last.fs * 0.9f && w.x - last.x2 > -last.fs * 0.6f) {
                last.text = last.text + " " + w.text
                last.x2 = max(last.x2, w.x2)
            } else {
                out.add(w)
            }
        }
        return out
    }

    private fun snapshot(): List<EPage> = pages.map { it.copy() }

    private fun pushUndo() {
        undoStack.add(snapshot())
        if (undoStack.size > 40) undoStack.removeAt(0)
        updateUndo()
    }

    private fun undo() {
        if (undoStack.isEmpty()) return
        val s = undoStack.removeAt(undoStack.size - 1)
        pages = ArrayList(s)
        refreshList()
    }

    private fun updateUndo() {
        undoOn = undoStack.isNotEmpty()
    }

    private fun refreshList() {
        adapter?.notifyDataSetChanged()
        updateUndo()
    }

    private fun currentPage(): Int {
        val l = list ?: return 0
        var p = l.firstVisiblePosition
        val c0 = l.getChildAt(0)
        if (c0 != null && c0.bottom < l.height / 3 && p + 1 < pages.size) p++
        return max(0, min(p, pages.size - 1))
    }

    private fun swatch(color: Int, on: Boolean): View {
        val v = View(this)
        val g = GradientDrawable()
        g.shape = GradientDrawable.OVAL
        g.setColor(color)
        g.setStroke(if (on) d(4) else d(1), if (on) palette.primary else palette.outline)
        v.background = g
        return v
    }

    private class TS(var size: Float, var bold: Boolean, var italic: Boolean, var color: Int, var align: Int, var font: Int)

    private fun showTextDialog(pg: EPage, existing: EItem?, bi: Int, nx: Float, ny: Float) {
        val blk: EBlock? = if (existing != null && existing.kind == 0) blocksOf[pg.src]?.getOrNull(existing.block) else if (bi >= 0) blocksOf[pg.src]?.getOrNull(bi) else null
        val sz = sizes[pg.src]
        val bm = cache.get(pg.src)
        var defColor = Color.BLACK
        if (blk != null && bm != null) {
            val sc = bm.width / sz[0]
            val bgc = EditDraw.sampleBg(bm, sc, blk.x, blk.top(), blk.x2, blk.bottom())
            defColor = EditDraw.sampleInk(bm, sc, blk.x, blk.top(), blk.x2, blk.bottom(), bgc)
        }
        val st: TS
        val startText: String
        if (existing != null) {
            st = TS(existing.size, existing.bold, existing.italic, existing.color, existing.align, existing.font)
            startText = if (existing.deleted) "" else existing.text
        } else if (blk != null) {
            st = TS(blk.fs, blk.bold, blk.italic, defColor, 0, blk.font)
            startText = blk.text
        } else {
            st = TS(14f, false, false, Color.BLACK, 0, 0)
            startText = ""
        }
        val cols = intArrayOf(defColor, Color.rgb(20, 20, 20), Color.rgb(220, 40, 40), Color.rgb(30, 90, 220), Color.rgb(30, 150, 80), Color.rgb(255, 140, 0), Color.rgb(150, 60, 200), Color.rgb(120, 120, 120), Color.WHITE)
        val title = if (existing == null && blk == null) tr("New text", "Новый текст") else tr("Change text", "Изменить текст")
        textDlg = TextDlgData(pg, existing, bi, blk, nx, ny, defColor, st, startText, title, existing != null || blk != null, cols)
    }

    private class TextDlgData(
        val pg: EPage, val existing: EItem?, val bi: Int, val blk: EBlock?, val nx: Float, val ny: Float,
        val defColor: Int, val st: TS, val startText: String, val title: String, val canRemove: Boolean, val cols: IntArray
    )

    @Composable
    private fun TextDialog(td: TextDlgData) {
        val c = Ink.colors
        var text by remember(td) { mutableStateOf(td.startText) }
        var bold by remember(td) { mutableStateOf(td.st.bold) }
        var italic by remember(td) { mutableStateOf(td.st.italic) }
        var font by remember(td) { mutableStateOf(td.st.font) }
        var fsize by remember(td) { mutableStateOf(td.st.size) }
        var color by remember(td) { mutableStateOf(td.st.color) }
        var align by remember(td) { mutableStateOf(td.st.align) }
        val fontNames = listOf("Sans", "Serif", "Mono")
        val an = listOf(tr("Left", "Влево"), tr("Center", "Центр"), tr("Right", "Вправо"))
        ScDialog(
            title = td.title,
            onDismiss = { textDlg = null },
            confirm = {
                ScTextBtn(tr("OK", "ОК"), {
                    val st = TS(fsize, bold, italic, color, align, font)
                    textDlg = null
                    applyText(td.pg, td.existing, td.bi, td.blk, td.nx, td.ny, text, st, td.defColor)
                })
            },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { textDlg = null }) }
        ) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                EpTextField(text, { text = it }, tr("Type your text", "Напиши текст"))
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ScChoice("B", bold) { bold = !bold }
                    ScChoice("I", italic) { italic = !italic }
                    ScChip(fontNames[font], height = 44) { font = (font + 1) % 3 }
                    ScChip("A−", height = 44) { fsize = max(4f, fsize - 1f) }
                    InkText(fsize.toInt().toString(), Modifier.width(36.dp), size = 15, color = c.text, align = TextAlign.Center)
                    ScChip("A+", height = 44) { fsize = min(120f, fsize + 1f) }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (col in td.cols) {
                        val on = color == col
                        Box(
                            Modifier
                                .size(36.dp)
                                .scTap { color = col }
                                .clip(CircleShape)
                                .background(androidx.compose.ui.graphics.Color(col))
                                .border(if (on) 3.dp else 1.dp, if (on) c.primary else c.outline, CircleShape)
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in 0 until 3) ScChoice(an[i], align == i, Modifier.weight(1f)) { align = i }
                }
                if (td.canRemove) {
                    Spacer(Modifier.height(8.dp))
                    ScRow(tr("Remove text", "Убрать текст"), danger = true) {
                        textDlg = null
                        removeText(td.pg, td.existing, td.bi, td.blk)
                    }
                }
            }
        }
    }

    private fun blockItem(pg: EPage, blk: EBlock, bi: Int, txt: String, st: TS, deleted: Boolean): EItem {
        val sz = sizes[pg.src]
        val bm = cache.get(pg.src)
        val bgc = if (bm != null) EditDraw.sampleBg(bm, bm.width / sz[0], blk.x, blk.top(), blk.x2, blk.bottom()) else Color.WHITE
        return EItem(0, bi, blk.x, blk.top(), blk.x2 - blk.x, blk.bottom() - blk.top(), txt, st.size, st.bold, st.italic, st.color, st.align, st.font, 0, deleted, bgc, blk.y)
    }

    private fun applyText(pg: EPage, existing: EItem?, bi: Int, blk: EBlock?, nx: Float, ny: Float, txt: String, st: TS, defColor: Int) {
        if (existing != null) {
            pushUndo()
            existing.text = txt
            existing.size = st.size
            existing.bold = st.bold
            existing.italic = st.italic
            existing.color = st.color
            existing.align = st.align
            existing.font = st.font
            existing.deleted = false
            if (existing.kind == 1) {
                EditDraw.fit(existing)
                val sz = sizes[pg.src]
                existing.x = min(max(0f, existing.x), max(0f, sz[0] - existing.w))
                existing.y = min(max(0f, existing.y), max(0f, sz[1] - existing.h))
            }
        } else if (blk != null) {
            val same = txt == blk.text && st.size == blk.fs && st.bold == blk.bold && st.italic == blk.italic && st.font == blk.font && st.align == 0 && st.color == defColor
            if (same) return
            pushUndo()
            pg.items.add(blockItem(pg, blk, bi, txt, st, false))
        } else {
            if (txt.isBlank()) return
            pushUndo()
            val sz = sizes[pg.src]
            val e = EItem(1, -1, nx, ny - st.size * 0.6f, 10f, 10f, txt, st.size, st.bold, st.italic, st.color, st.align, st.font, 0, false, Color.WHITE, 0f)
            EditDraw.fit(e)
            e.x = min(max(0f, e.x), max(0f, sz[0] - e.w))
            e.y = min(max(0f, e.y), max(0f, sz[1] - e.h))
            pg.items.add(e)
        }
        hintOn = false
        refreshList()
    }

    private fun removeText(pg: EPage, existing: EItem?, bi: Int, blk: EBlock?) {
        pushUndo()
        if (existing != null) {
            if (existing.kind == 1) {
                pg.items.remove(existing)
            } else {
                existing.deleted = true
                existing.text = ""
            }
        } else if (blk != null) {
            val st = TS(blk.fs, blk.bold, blk.italic, Color.BLACK, 0, blk.font)
            pg.items.add(blockItem(pg, blk, bi, "", st, true))
        }
        hintOn = false
        refreshList()
    }

    private fun showImageDialog(pg: EPage, e: EItem) {
        imgDlg = Pair(pg, e)
    }

    private fun imageAction(pg: EPage, e: EItem, w: Int) {
        pushUndo()
        if (w == 2) {
            pg.items.remove(e)
        } else {
            val f = if (w == 0) 1.2f else 0.83f
            val sz = sizes[pg.src]
            val cx = e.x + e.w / 2f
            val cy = e.y + e.h / 2f
            e.w = min(max(10f, e.w * f), sz[0])
            e.h = min(max(10f, e.h * f), sz[1])
            e.x = min(max(0f, cx - e.w / 2f), max(0f, sz[0] - e.w))
            e.y = min(max(0f, cy - e.h / 2f), max(0f, sz[1] - e.h))
        }
        refreshList()
    }

    private fun addImage(u: Uri) {
        val pos = currentPage()
        exec.execute {
            var bmp: Bitmap? = null
            try {
                val o = BitmapFactory.Options()
                o.inJustDecodeBounds = true
                contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, o) }
                var s = 1
                while (max(o.outWidth, o.outHeight) / s > 1600) s *= 2
                val o2 = BitmapFactory.Options()
                o2.inSampleSize = s
                var b = contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, o2) }
                if (b != null) {
                    var ori = 1
                    try {
                        val ex = contentResolver.openInputStream(u)?.use { ExifInterface(it) }
                        if (ex != null) ori = ex.getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
                    } catch (t: Throwable) { Diag.handle(t);
                    }
                    val deg = if (ori == 6) 90f else if (ori == 3) 180f else if (ori == 8) 270f else 0f
                    if (deg != 0f) {
                        val m = Matrix()
                        m.postRotate(deg)
                        val rb = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
                        if (rb !== b) b.recycle()
                        b = rb
                    }
                }
                bmp = b
            } catch (t: Throwable) { Diag.handle(t);
                bmp = null
            }
            ui.post {
                val b = bmp
                if (b == null || pos < 0 || pos >= pages.size) {
                    toast(tr("Could not open this picture", "Не удалось открыть фото"))
                } else {
                    val pg = pages[pos]
                    val sz = sizes[pg.src]
                    var w = sz[0] * 0.4f
                    var h = w * b.height / b.width
                    if (h > sz[1] * 0.6f) {
                        h = sz[1] * 0.6f
                        w = h * b.width / b.height
                    }
                    val id = imgSeq++
                    imgs[id] = b
                    pushUndo()
                    pg.items.add(EItem(2, -1, (sz[0] - w) / 2f, (sz[1] - h) / 2f, w, h, "", 0f, false, false, 0, 0, 0, id, false, Color.WHITE, 0f))
                    hintOn = false
                    refreshList()
                }
            }
        }
    }

    private fun showPagesDialog() {
        if (pages.isEmpty()) return
        pagesDlg = currentPage()
    }

    private fun pageAction(cur: Int, w: Int) {
        if (w == 0 && cur > 0) {
            pushUndo()
            java.util.Collections.swap(pages, cur, cur - 1)
            refreshList()
            list?.setSelection(cur - 1)
        } else if (w == 1 && cur < pages.size - 1) {
            pushUndo()
            java.util.Collections.swap(pages, cur, cur + 1)
            refreshList()
            list?.setSelection(cur + 1)
        } else if (w == 2) {
            if (pages.size <= 1) {
                toast(tr("A PDF needs at least one page", "В PDF должна остаться хотя бы одна страница"))
            } else {
                pushUndo()
                pages.removeAt(cur)
                refreshList()
            }
        }
    }

    private fun save() {
        if (pages.isEmpty()) return
        if (undoStack.isEmpty()) {
            toast(tr("No changes yet", "Изменений пока нет"))
            return
        }
        val changed = pages.count { it.items.isNotEmpty() }
        if (changed > 0) rasterAsk = changed else doSave()
    }

    private fun doSave() {
        if (pages.isEmpty()) return
        val snap = snapshot()
        fallbackUsed = false
        showBusy(tr("Making your PDF...", "Создаю PDF..."))
        TempFiles.delete(outFile)
        val out = TempFiles.fresh(cacheDir, "edit_out", ".pdf")
        outFile = out
        exec.execute {
            val ok = try {
                buildOutput(snap, out)
            } catch (t: Throwable) { Diag.handle(t);
                false
            }
            ui.post {
                busyMsg = null
                if (!ok) {
                    toast(tr("Could not make the PDF", "Не получилось создать PDF"))
                } else {
                    val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
                    i.addCategory(Intent.CATEGORY_OPENABLE)
                    i.type = "application/pdf"
                    i.putExtra(Intent.EXTRA_TITLE, "InkWave_edit_" + System.currentTimeMillis() / 1000 + ".pdf")
                    startActivityForResult(i, 22)
                }
            }
        }
    }

    private fun rasterPage(r: PdfRenderer, doc: PdfDocument, pg: EPage, number: Int): Boolean {
        val sz = sizes[pg.src]
        val pw = max(1, Math.round(sz[0]))
        val ph = max(1, Math.round(sz[1]))
        val sc = min(150f / 72f, 2600f / max(sz[0], sz[1]))
        val bw = max(1, (sz[0] * sc).toInt())
        val bh = max(1, (sz[1] * sc).toInt())
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        val page = r.openPage(pg.src)
        try {
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
        } finally {
            page.close()
        }
        val cv = Canvas(bmp)
        cv.scale(sc, sc)
        for (e in pg.items) EditDraw.drawItem(cv, e, imgs)
        val info = PdfDocument.PageInfo.Builder(pw, ph, number + 1).create()
        val p = doc.startPage(info)
        val m = Matrix()
        m.postScale(pw.toFloat() / bw, ph.toFloat() / bh)
        p.canvas.drawBitmap(bmp, m, Paint(Paint.FILTER_BITMAP_FLAG))
        doc.finishPage(p)
        bmp.recycle()
        return true
    }

    private fun buildOutput(snap: List<EPage>, out: File): Boolean {
        val r = renderer ?: return false
        val sf = srcFile ?: return false
        val editedFile = TempFiles.fresh(cacheDir, "edit_pages", ".pdf")
        val edIdx = HashMap<Int, Int>()
        var k = 0
        val ed = PdfDocument()
        try {
            for (pos in snap.indices) {
                if (snap[pos].items.isEmpty()) continue
                rasterPage(r, ed, snap[pos], k)
                edIdx[pos] = k
                k++
            }
            if (k > 0) FileOutputStream(editedFile).use { ed.writeTo(it) }
        } finally {
            ed.close()
        }
        var ok = false
        var sd: PDDocument? = null
        var ep: PDDocument? = null
        var target: PDDocument? = null
        try {
            val sdd = FileInputStream(sf).use { PDDocument.load(it) }
            sd = sdd
            var epd: PDDocument? = null
            if (k > 0) {
                epd = FileInputStream(editedFile).use { PDDocument.load(it) }
                ep = epd
            }
            if (sdd.isEncrypted) throw Exception("encrypted")
            val tg = PDDocument()
            target = tg
            for (pos in snap.indices) {
                val ei = edIdx[pos]
                val np = if (ei != null && epd != null) tg.importPage(epd.getPage(ei)) else tg.importPage(sdd.getPage(snap[pos].src))
                val keep = ArrayList<PDAnnotation>()
                if (ei == null || epd == null) {
                    // Pages you did not change keep their web links and markings.
                    try {
                        for (a in np.annotations) {
                            val isUri = a is com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink &&
                                a.destination == null && a.action is com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionURI
                            if (PdfKeep.keepSubtype(a.subtype, isUri)) {
                                a.cosObject.removeItem(com.tom_roush.pdfbox.cos.COSName.P)
                                a.cosObject.removeItem(com.tom_roush.pdfbox.cos.COSName.getPDFName("Popup"))
                                keep.add(a)
                            }
                        }
                    } catch (t: Throwable) { Diag.handle(t);
                        keep.clear()
                    }
                }
                np.setAnnotations(keep)
            }
            FileOutputStream(out).use { tg.save(it) }
            ok = true
        } catch (t: Throwable) { Diag.handle(t);
            ok = false
        } finally {
            try {
                target?.close()
            } catch (t: Throwable) { Diag.handle(t);
            }
            try {
                ep?.close()
            } catch (t: Throwable) { Diag.handle(t);
            }
            try {
                sd?.close()
            } catch (t: Throwable) { Diag.handle(t);
            }
            TempFiles.delete(editedFile)
        }
        if (ok) return true
        fallbackUsed = true
        val all = PdfDocument()
        try {
            for (pos in snap.indices) rasterPage(r, all, snap[pos], pos)
            FileOutputStream(out).use { all.writeTo(it) }
            return true
        } catch (t: Throwable) { Diag.handle(t);
            return false
        } finally {
            all.close()
        }
    }

    private fun saveTo(u: Uri) {
        val src = outFile ?: return
        showBusy(tr("Saving...", "Сохраняю..."))
        Thread {
            var ok = true
            try {
                contentResolver.openOutputStream(u)?.use { o ->
                    FileInputStream(src).use { it.copyTo(o) }
                }
            } catch (t: Throwable) { Diag.handle(t);
                ok = false
            }
            runOnUiThread {
                busyMsg = null
                if (!ok) {
                    toast(tr("Could not save", "Не получилось сохранить"))
                } else {
                    InkNotify.event(this, "pdf", tr("PDF saved", "PDF сохранён"), tr("Your PDF file was saved.", "Ваш PDF файл сохранён."))
                    savedUri = u
                    EditDraft.clear(cacheDir)
                    draftImgs.clear()
                    if (fallbackUsed) toast(tr("Note: every page was saved as a picture, because this PDF could not be kept as it was.", "Внимание: все страницы сохранены как картинки, потому что этот PDF не удалось сохранить как был."))
                }
            }
        }.start()
    }

    override fun onStop() {
        super.onStop()
        if (!isFinishing && undoStack.isNotEmpty() && pages.isNotEmpty() && savedUri == null) saveDraft()
    }

    // Writes the unfinished edit to the cache so it can come back after Android closes the app.
    private fun saveDraft() {
        val text = EditDraft.serialize(pages, imgSeq)
        val src = srcFile ?: return
        val need = HashMap<Int, Bitmap>()
        for (p in pages) for (e in p.items) if (e.kind == 2) {
            val b = imgs[e.imgId]
            if (b != null && !draftImgs.contains(e.imgId)) need[e.imgId] = b
        }
        val cache = cacheDir
        Thread {
            try {
                val d = EditDraft.dir(cache)
                d.mkdirs()
                val sf = File(d, EditDraft.SRC)
                if (!sf.exists()) src.copyTo(sf, overwrite = true)
                for ((id, b) in need) {
                    FileOutputStream(File(d, "img_" + id + ".png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    ui.post { draftImgs.add(id) }
                }
                val tmp = File(d, EditDraft.STATE + ".tmp")
                tmp.writeText(text)
                if (!tmp.renameTo(File(d, EditDraft.STATE))) tmp.delete()
            } catch (t: Throwable) { Diag.handle(t);
            }
        }.start()
    }

    private fun restoreDraft() {
        showBusy(tr("Opening your unfinished edit...", "Открываю незаконченную правку..."))
        val cache = cacheDir
        exec.execute {
            var parsed: EditDraft.Parsed? = null
            val loaded = HashMap<Int, Bitmap>()
            try {
                parsed = EditDraft.parse(File(EditDraft.dir(cache), EditDraft.STATE).readText())
                if (parsed != null) {
                    for (id in parsed.imgIds) {
                        val b = BitmapFactory.decodeFile(File(EditDraft.dir(cache), "img_" + id + ".png").absolutePath)
                        if (b == null) { parsed = null; break }
                        loaded[id] = b
                    }
                }
            } catch (t: Throwable) { Diag.handle(t);
                parsed = null
            }
            ui.post {
                busyMsg = null
                val pr = parsed
                if (pr == null) {
                    EditDraft.clear(cache)
                    toast(tr("The unfinished edit could not be restored.", "Не удалось восстановить правку."))
                    pickPdf()
                } else {
                    imgs.putAll(loaded)
                    draftImgs.addAll(loaded.keys)
                    pendingRestore = pr
                    loadPdf(Uri.fromFile(File(EditDraft.dir(cache), EditDraft.SRC)))
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        exec.shutdown()
        try {
            renderer?.close()
        } catch (t: Throwable) { Diag.handle(t);
        }
        try {
            pfd?.close()
        } catch (t: Throwable) { Diag.handle(t);
        }
        try {
            pdDoc?.close()
        } catch (t: Throwable) { Diag.handle(t);
        }
        if (isFinishing) {
            TempFiles.delete(srcFile)
            TempFiles.delete(outFile)
        }
    }
}

// Big rounded button (InkWave style, follows the theme).
@Composable
private fun EpBigButton(text: String, modifier: Modifier = Modifier, primary: Boolean = false, onClick: () -> Unit) {
    val bg = if (primary) Ink.colors.primary else Ink.colors.secondaryContainer
    val fg = if (primary) Ink.colors.onPrimary else Ink.colors.text
    Box(
        modifier
            .height(52.dp)
            .scTap(onClick = onClick)
            .clip(Ink.shapes.button)
            .background(bg)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) { InkText(text, size = 15, weight = FontWeight.Bold, color = fg, maxLines = 1) }
}

// Multi line text field for the Edit PDF text dialog (InkWave style).
@Composable
private fun EpTextField(value: String, onChange: (String) -> Unit, hint: String) {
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
        maxLines = 5,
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
