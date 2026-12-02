package com.inkwave.app

import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotation
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.util.LruCache
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

class Doc(val uri: Uri, val pfd: ParcelFileDescriptor, val r: PdfRenderer)

class PageRef(val doc: Int, val idx: Int, var rot: Int, var sel: Boolean)

class PageThumb(context: Context) : View(context) {
    var bmp: Bitmap? = null
    var rot = 0
    var sel = false
    var lift = false
    var num = 0
    var cCard = Color.rgb(34, 30, 92)
    var cRing = AQUA
    var cOn = INDIGO
    var cBadge = Color.argb(220, 20, 18, 58)
    var cBadgeText = Color.WHITE
    var cLift = SAFFRON
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dp = resources.displayMetrics.density

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val ww = MeasureSpec.getSize(wSpec)
        setMeasuredDimension(ww, (ww * 1.38f).toInt())
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = 18f * dp
        p.style = Paint.Style.FILL
        p.color = cCard
        c.drawRoundRect(RectF(0f, 0f, w, h), r, r, p)
        val b = bmp
        if (b != null) {
            val pad = 8f * dp
            val aw = w - 2f * pad
            val ah = h - 2f * pad
            val swap = rot % 180 != 0
            val bw = if (swap) b.height.toFloat() else b.width.toFloat()
            val bh = if (swap) b.width.toFloat() else b.height.toFloat()
            val sc = min(aw / bw, ah / bh)
            c.save()
            c.translate(w / 2f, h / 2f)
            c.rotate(rot.toFloat())
            val dw = b.width * sc
            val dh = b.height * sc
            p.color = Color.WHITE
            c.drawBitmap(b, null, RectF(-dw / 2f, -dh / 2f, dw / 2f, dh / 2f), p)
            c.restore()
        } else {
            p.color = Color.argb(70, 255, 255, 255)
            c.drawCircle(w / 2f, h / 2f, 9f * dp, p)
        }
        p.color = cBadge
        c.drawRoundRect(RectF(6f * dp, h - 26f * dp, 36f * dp, h - 6f * dp), 10f * dp, 10f * dp, p)
        p.color = cBadgeText
        p.textSize = 11.5f * dp
        p.textAlign = Paint.Align.CENTER
        c.drawText(num.toString(), 21f * dp, h - 11.5f * dp, p)
        p.textAlign = Paint.Align.LEFT
        if (lift) {
            p.style = Paint.Style.FILL
            p.color = Color.argb(60, 255, 200, 80)
            c.drawRoundRect(RectF(0f, 0f, w, h), r, r, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 3f * dp
            p.color = cLift
            c.drawRoundRect(RectF(1.5f * dp, 1.5f * dp, w - 1.5f * dp, h - 1.5f * dp), r, r, p)
            p.style = Paint.Style.FILL
        }
        if (sel) {
            p.style = Paint.Style.FILL
            p.color = Color.argb(46, Color.red(cRing), Color.green(cRing), Color.blue(cRing))
            c.drawRoundRect(RectF(0f, 0f, w, h), r, r, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 3.5f * dp
            p.color = cRing
            c.drawRoundRect(RectF(1.5f * dp, 1.5f * dp, w - 1.5f * dp, h - 1.5f * dp), r, r, p)
            p.style = Paint.Style.FILL
            c.drawCircle(w - 19f * dp, 19f * dp, 11f * dp, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2.5f * dp
            p.strokeCap = Paint.Cap.ROUND
            p.strokeJoin = Paint.Join.ROUND
            p.color = cOn
            c.drawLine(w - 24f * dp, 19f * dp, w - 20f * dp, 23f * dp, p)
            c.drawLine(w - 20f * dp, 23f * dp, w - 13f * dp, 14f * dp, p)
            p.style = Paint.Style.FILL
        }
    }
}

class ToolActivity : ComponentActivity() {
    private val docs = CopyOnWriteArrayList<Doc>()
    private val pages = ArrayList<PageRef>()
    private val exec = Executors.newSingleThreadExecutor()
    private val cache = LruCache<Int, Bitmap>(80)
    private val pending = HashSet<Int>()
    private val ui = Handler(Looper.getMainLooper())
    private var notifyQueued = false
    private var tool = 0
    private var busyMsg by mutableStateOf<String?>(null)
    private var dlg by mutableStateOf<ToolDlg?>(null)
    private var outPdf: File? = null
    private var rev by mutableIntStateOf(0)
    private var undoMsg by mutableStateOf<String?>(null)
    private var dragIdx by mutableIntStateOf(-1)
    private val undoStack = ArrayList<List<PageRef>>()
    private var hideUndo: Runnable? = null
    private var dragMoved = false
    private val dens get() = resources.displayMetrics.density
    private val palette by lazy { nativeInkPalette(this) }

    private fun d(v: Int): Int = (v * dens).toInt()

    private fun isEditor(): Boolean = tool == 0 || tool == 1 || tool == 2 || tool == 3 || tool == 11 || tool == 12 || tool == 15

    private fun title(): String = when (tool) {
        0 -> tr("Merge PDFs", "Объединить PDF")
        1 -> tr("Split a PDF", "Разделить PDF")
        2 -> tr("Rotate pages", "Повернуть страницы")
        3 -> tr("Reorder pages", "Порядок страниц")
        15 -> tr("Delete pages", "Удалить страницы")
        11 -> tr("Sign a PDF", "Подписать PDF")
        12 -> tr("Markup a PDF", "Пометки в PDF")
        5 -> tr("PDF to images", "PDF в фото")
        7 -> tr("Watermark", "Водяной знак")
        else -> tr("Page numbers", "Номера страниц")
    }

    private fun toast(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    }


    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        tool = intent.getIntExtra("tool", 0)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        val act = this
        setContent {
            InkWaveTheme(ThemeStore.load(act)) {
                InkSystemBars()
                ToolScreen()
                ToolDialogs()
            }
        }
        val given = intent.data
        if (given != null) addDocs(listOf(given)) else pick()
    }

    private fun inkBuilder(): AlertDialog.Builder {
        val c = palette.surface2
        val lum = Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)
        val th = if (lum > 1275) android.R.style.Theme_Material_Light_Dialog_Alert else android.R.style.Theme_Material_Dialog_Alert
        return AlertDialog.Builder(this, th)
    }

    private fun AlertDialog.Builder.inkShow(): AlertDialog {
        val dlg = create()
        dlg.show()
        try {
            val bg = GradientDrawable()
            bg.setColor(palette.surface2)
            bg.cornerRadius = d(32).toFloat()
            dlg.window?.setBackgroundDrawable(bg)
            dlg.getButton(android.content.DialogInterface.BUTTON_POSITIVE)?.setTextColor(palette.primary)
            dlg.getButton(android.content.DialogInterface.BUTTON_NEGATIVE)?.setTextColor(palette.primary)
            dlg.getButton(android.content.DialogInterface.BUTTON_NEUTRAL)?.setTextColor(palette.primary)
        } catch (e: Throwable) {
        }
        return dlg
    }


    // ---------- screen (InkWave style, same logic as before) ----------

    @Composable
    private fun ToolScreen() {
        val rv = rev
        BackHandler(enabled = undoStack.isNotEmpty() && dlg == null && busyMsg == null) { dlg = ToolDlg.Leave }
        val sel = pages.count { it.sel }
        val c = Ink.colors
        Column(
            Modifier
                .fillMaxSize()
                .background(c.bg)
                .systemBarsPadding()
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScRound(onClick = { finish() }) { InkIcon(IconKind.BACK, c.text, Modifier.size(22.dp)) }
                InkText(title(), Modifier.weight(1f).padding(start = 12.dp), size = 20, color = c.text, maxLines = 1)
                if (pages.isNotEmpty()) {
                    ScPill(pages.size.toString() + tr(" pages", " стр.") + (if (sel > 0) " · " + sel + tr(" selected", " выбрано") else ""), hpad = 12, height = 32)
                }
            }
            if (isEditor()) EditorBody(rv) else SimpleBody()
        }
    }

    @Composable
    private fun ColumnScope.SimpleBody() {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            InkText(tr("Choose a PDF to start.", "Выбери PDF, чтобы начать."), size = 16, color = Ink.colors.text)
            Spacer(Modifier.height(20.dp))
            InkButton(tr("Choose PDF", "Выбрать PDF"), { pick() }, Modifier.fillMaxWidth().height(56.dp))
        }
    }

    private fun hitIndex(gs: LazyGridState, p: Offset): Int {
        for (info in gs.layoutInfo.visibleItemsInfo) {
            val o = info.offset
            val s = info.size
            if (p.x >= o.x && p.x < o.x + s.width && p.y >= o.y && p.y < o.y + s.height) return info.index
        }
        return -1
    }

    private fun toggleSel(i: Int) {
        if (i >= 0 && i < pages.size) {
            pages[i].sel = !pages[i].sel
            refresh()
        }
    }

    private fun startDrag(i: Int) {
        if (i >= 0 && i < pages.size) {
            dragIdx = i
            dragMoved = false
            rev++
        }
    }

    private fun dragTo(to: Int) {
        val from = dragIdx
        if (from < 0 || to < 0 || to >= pages.size || to == from) return
        if (!dragMoved) {
            pushUndo()
            dragMoved = true
        }
        val moved = pages.removeAt(from)
        pages.add(to, moved)
        dragIdx = to
        rev++
    }

    private fun endDrag() {
        dragIdx = -1
        rev++
    }

    @Composable
    private fun ColumnScope.EditorBody(rv: Int) {
        val c = Ink.colors
        val gs = rememberLazyGridState()
        val names = ArrayList<String>()
        val icons = ArrayList<IconKind>()
        val acts = ArrayList<() -> Unit>()
        fun add(n: String, i: IconKind, f: () -> Unit) {
            names.add(n)
            icons.add(i)
            acts.add(f)
        }
        add(tr("All", "Все"), IconKind.SELECT) { toggleAll() }
        if (tool != 15) add(tr("Rotate", "Повернуть"), IconKind.ROTATE_R) { rotateSel() }
        add(tr("Delete", "Удалить"), IconKind.TRASH) { deleteSel() }
        if (tool != 15) add(tr("Duplicate", "Копия"), IconKind.COPY) { duplicateSel() }
        add(tr("Undo", "Отменить"), IconKind.UNDO) { undo() }
        if (tool == 0 || tool == 3) {
            add(tr("Earlier", "Раньше"), IconKind.BACK) { moveSel(-1) }
            add(tr("Later", "Позже"), IconKind.CHEVRON) { moveSel(1) }
        }
        if (tool == 0) add(tr("Add PDF", "Добавить PDF"), IconKind.PLUS) { pick() }
        val label = if (tool == 1) tr("Save selected pages", "Сохранить выбранные") else if (tool == 11) tr("Place signature", "Поставить подпись") else if (tool == 12) tr("Draw on the page", "Рисовать на странице") else tr("Save PDF", "Сохранить PDF")
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            state = gs,
            userScrollEnabled = dragIdx < 0,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(dragIdx >= 0) {
                    if (dragIdx >= 0) {
                        val edge = 70.dp.toPx()
                        val step = 24.dp.toPx()
                        awaitPointerEventScope {
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull() ?: continue
                                if (!ch.pressed || dragIdx < 0) {
                                    endDrag()
                                    break
                                }
                                dragTo(hitIndex(gs, ch.position))
                                if (ch.position.y < edge) {
                                    gs.dispatchRawDelta(-step)
                                } else if (ch.position.y > size.height - edge) {
                                    gs.dispatchRawDelta(step)
                                }
                                ch.consume()
                            }
                        }
                    }
                },
            contentPadding = PaddingValues(start = 14.dp, top = 12.dp, end = 14.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(pages.size) { i -> PageCell(i, rv) }
        }
        val um = undoMsg
        if (um != null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 6.dp)
                    .scTap { undo() }
                    .clip(RoundedCornerShape(24.dp))
                    .background(c.primary)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                InkText(um, size = 15, weight = androidx.compose.ui.text.font.FontWeight.Bold, color = c.onPrimary)
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(c.surface2)
                .padding(14.dp)
        ) {
            LazyRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(names.size) { i ->
                    ScAction(names[i], icons[i], tone = c.surface3) { acts[i]() }
                }
            }
            Spacer(Modifier.height(10.dp))
            InkButton(label, { save() }, Modifier.fillMaxWidth().height(56.dp))
        }
    }

    @Composable
    private fun PageCell(i: Int, rv: Int) {
        val pr = pages.getOrNull(i) ?: return
        val c = Ink.colors
        val bmp = thumb(pr)
        val lifted = i == dragIdx
        val sel = pr.sel
        val rot = pr.rot
        val shape = RoundedCornerShape(22.dp)
        val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
        val ring = if (lifted) c.text else c.primary
        val tint = c.primary.copy(alpha = 0.18f)
        val dot = c.subtle.copy(alpha = 0.35f)
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f / 1.38f)
                .scTap(onLong = { startDrag(i) }) { toggleSel(i) }
                .clip(shape)
                .background(c.surface3)
                .drawBehind {
                    val w = size.width
                    val h = size.height
                    if (bmp != null) {
                        drawIntoCanvas { cv ->
                            val a = cv.nativeCanvas
                            val pad = 8.dp.toPx()
                            val aw = w - 2f * pad
                            val ah = h - 2f * pad
                            val swap = rot % 180 != 0
                            val bw = if (swap) bmp.height.toFloat() else bmp.width.toFloat()
                            val bh = if (swap) bmp.width.toFloat() else bmp.height.toFloat()
                            val sc = min(aw / bw, ah / bh)
                            a.save()
                            a.translate(w / 2f, h / 2f)
                            a.rotate(rot.toFloat())
                            val dw = bmp.width * sc
                            val dh = bmp.height * sc
                            paint.color = Color.WHITE
                            a.drawBitmap(bmp, null, RectF(-dw / 2f, -dh / 2f, dw / 2f, dh / 2f), paint)
                            a.restore()
                        }
                    } else {
                        drawCircle(dot, radius = 9.dp.toPx(), center = center)
                    }
                    if (sel) drawRect(tint)
                }
                .then(if (sel || lifted) Modifier.border(3.dp, ring, shape) else Modifier)
        ) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.surface2)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) { InkText((i + 1).toString(), size = 12, color = c.text) }
            if (sel) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(c.primary),
                    contentAlignment = Alignment.Center
                ) { Box(Modifier.size(8.dp).clip(CircleShape).background(c.onPrimary)) }
            }
        }
    }

    private fun refresh() {
        rev++
    }

    private fun toggleAll() {
        val any = pages.any { !it.sel }
        for (p in pages) p.sel = any
        refresh()
    }

    private fun rotateSel() {
        val s = pages.filter { it.sel }
        val list = if (s.isEmpty()) pages.toList() else s
        pushUndo()
        for (p in list) p.rot = (p.rot + 90) % 360
        refresh()
    }

    private fun deleteSel() {
        val s = pages.filter { it.sel }
        if (s.isEmpty()) {
            toast(tr("Tap the pages you want to delete first", "Сначала нажми на страницы, которые хочешь удалить"))
            return
        }
        if (tool == 15) {
            dlg = ToolDlg.Delete(s)
        } else {
            doDelete(s)
        }
    }

    private fun doDelete(s: List<PageRef>) {
        pushUndo()
        pages.removeAll(s.toSet())
        refresh()
        showUndo(if (s.size == 1) tr("Page deleted", "Страница удалена") else tr("Pages deleted: ", "Страниц удалено: ") + s.size)
    }

    private fun moveSel(dir: Int) {
        pushUndo()
        if (dir < 0) {
            for (i in 1 until pages.size) {
                if (pages[i].sel && !pages[i - 1].sel) java.util.Collections.swap(pages, i, i - 1)
            }
        } else {
            for (i in pages.size - 2 downTo 0) {
                if (pages[i].sel && !pages[i + 1].sel) java.util.Collections.swap(pages, i, i + 1)
            }
        }
        refresh()
    }

    private fun snapPages(): List<PageRef> = pages.map { PageRef(it.doc, it.idx, it.rot, it.sel) }

    private fun pushUndo() {
        undoStack.add(snapPages())
        if (undoStack.size > 30) undoStack.removeAt(0)
    }

    private fun undo() {
        if (undoStack.isEmpty()) {
            toast(tr("Nothing to undo", "Нечего отменять"))
            return
        }
        val prev = undoStack.removeAt(undoStack.size - 1)
        pages.clear()
        pages.addAll(prev)
        hideUndoBanner()
        refresh()
    }

    private fun showUndo(msg: String) {
        undoMsg = msg + "   ·   " + tr("Tap to undo", "Нажми, чтобы отменить")
        val old = hideUndo
        if (old != null) ui.removeCallbacks(old)
        val r = Runnable { undoMsg = null }
        hideUndo = r
        ui.postDelayed(r, 6000L)
    }

    private fun hideUndoBanner() {
        val old = hideUndo
        if (old != null) ui.removeCallbacks(old)
        undoMsg = null
    }

    private fun duplicateSel() {
        if (pages.none { it.sel }) {
            toast(tr("Tap the pages you want to copy first", "Сначала нажми на страницы, которые хочешь скопировать"))
            return
        }
        pushUndo()
        val made = ArrayList<PageRef>()
        for (p in pages) {
            made.add(p)
            if (p.sel) made.add(PageRef(p.doc, p.idx, p.rot, false))
        }
        pages.clear()
        pages.addAll(made)
        refresh()
        toast(tr("Copied", "Скопировано"))
    }

    private fun thumb(pr: PageRef): Bitmap? {
        val key = pr.doc * 100000 + pr.idx
        val c = cache.get(key)
        if (c != null) return c
        if (pending.add(key)) {
            exec.execute {
                val bmp = try {
                    renderScaled(pr.doc, pr.idx, { w, _ -> 260f / w }, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                } catch (e: Exception) {
                    null
                }
                ui.post {
                    pending.remove(key)
                    if (bmp != null) cache.put(key, bmp)
                    queueNotify()
                }
            }
        }
        return null
    }

    private fun queueNotify() {
        if (notifyQueued) return
        notifyQueued = true
        ui.postDelayed({
            notifyQueued = false
            rev++
        }, 120L)
    }

    private fun renderScaled(di: Int, idx: Int, scaleFor: (Int, Int) -> Float, mode: Int): Bitmap? {
        val page = docs[di].r.openPage(idx)
        try {
            val sc = scaleFor(page.width, page.height)
            val bw = max(1, (page.width * sc).toInt())
            val bh = max(1, (page.height * sc).toInt())
            val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.WHITE)
            page.render(bmp, null, null, mode)
            return bmp
        } catch (e: Exception) {
            return null
        } finally {
            page.close()
        }
    }

    private fun pageSize(di: Int, idx: Int): IntArray {
        val page = docs[di].r.openPage(idx)
        try {
            return intArrayOf(page.width, page.height)
        } finally {
            page.close()
        }
    }

    private fun dpiScale(dpi: Float): (Int, Int) -> Float = { w, h ->
        val s = dpi / 72f
        val side = max(w, h) * s
        if (side > 2600f) s * 2600f / side else s
    }

    // Cancel for the long runs (make a PDF, make pictures).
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
        TempFiles.delete(outPdf)
        outPdf = null
        toast(tr("Cancelled", "Отменено"))
    }

    private fun showBusy(msg: String, cancelable: Boolean = false) {
        cancelAction = if (cancelable) ({ cancelJob() }) else null
        busyMsg = msg
    }

    private fun pick() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "application/pdf"
        if (tool == 0) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        startActivityForResult(i, 10)
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (res != RESULT_OK || data == null) {
            if (req == 10 && pages.isEmpty()) finish()
            return
        }
        if (req == 10) {
            val list = ArrayList<Uri>()
            val cd = data.clipData
            if (cd != null) {
                for (i in 0 until cd.itemCount) list.add(cd.getItemAt(i).uri)
            } else {
                val u = data.data
                if (u != null) list.add(u)
            }
            if (list.isNotEmpty()) addDocs(list)
        } else if (req == 11) {
            val u = data.data
            if (u != null) saveTo(u)
        } else if (req == 12) {
            val u = data.data
            if (u != null) exportImages(u)
        } else if (req == 62) {
            val got = MarkKit.result
            MarkKit.result = null
            if (got != null && got.isNotEmpty() && markPageIdx >= 0) {
                runExport(pages.toList(), markOverlay(got, markPageIdx))
            }
        } else if (req == 61) {
            val sf = signFile
            if (sf != null) {
                val sp = SigPlace(sf, data.getFloatExtra("cx", 0.5f), data.getFloatExtra("cy", 0.75f), data.getFloatExtra("w", 0.35f), data.getFloatExtra("rot", 0f))
                runExport(pages.toList(), signOverlay(sp, signPageIdx))
            }
        }
    }

    private fun addDocs(uris: List<Uri>) {
        showBusy(tr("Opening...", "Открываю..."))
        exec.execute {
            var failed = false
            val added = ArrayList<PageRef>()
            for (u in uris) {
                try {
                    val pfd = contentResolver.openFileDescriptor(u, "r") ?: throw Exception("no file")
                    val r = PdfRenderer(pfd)
                    val di = docs.size
                    docs.add(Doc(u, pfd, r))
                    for (i in 0 until r.pageCount) added.add(PageRef(di, i, 0, false))
                } catch (e: Exception) {
                    failed = true
                }
            }
            runOnUiThread {
                busyMsg = null
                if (failed) toast(tr("A PDF could not be opened (it may be locked)", "Не удалось открыть PDF (возможно, он закрыт паролем)"))
                if (added.isEmpty()) {
                    if (pages.isEmpty()) finish()
                } else {
                    pushUndo()
                    pages.addAll(added)
                    refresh()
                    if (!isEditor()) afterLoad()
                }
            }
        }
    }

    private fun afterLoad() {
        if (tool == 5) {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            startActivityForResult(i, 12)
        } else if (tool == 7) {
            askWatermark()
        } else if (tool == 8) {
            askNumbers()
        } else if (tool == 13) {
            val doc = docs.firstOrNull()
            if (doc != null) {
                InkWavePrinter.printPdf(
                    this,
                    doc.uri,
                    tr("InkWave document", "Документ InkWave")
                )
            } else {
                toast(tr("Choose a PDF to print", "Выберите PDF для печати"))
            }
        }
    }

    private fun askWatermark() {
        dlg = ToolDlg.Watermark
    }

    private fun askNumbers() {
        dlg = ToolDlg.Numbers
    }

    @Composable
    private fun ToolDialogs() {
        val c = Ink.colors
        val b = busyMsg
        if (b != null) BusyDialog(b, cancelAction)
        when (val d = dlg) {
            null -> {}
            is ToolDlg.Delete -> ScDialog(
                title = tr("Delete pages", "Удалить страницы"),
                onDismiss = { dlg = null },
                confirm = { ScTextBtn(tr("Delete", "Удалить"), { dlg = null; doDelete(d.s) }) },
                dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null }) }
            ) {
                InkText(tr("Delete " + d.s.size + " selected page(s)? You can undo this.", "Удалить выбранные страницы: " + d.s.size + "? Это можно отменить."), size = 15, color = c.text)
            }
            is ToolDlg.Watermark -> {
                var txt by remember { mutableStateOf("") }
                ScDialog(
                    title = tr("Watermark text", "Текст водяного знака"),
                    onDismiss = { },
                    cancelable = false,
                    confirm = {
                        ScTextBtn(tr("Apply", "Применить"), {
                            val w = txt.trim()
                            if (w.isEmpty()) {
                                toast(tr("Please type a word", "Напиши слово"))
                            } else {
                                dlg = null
                                runExport(pages.toList(), wmOverlay(w))
                            }
                        })
                    },
                    dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null; finish() }) }
                ) {
                    ToolField(txt, { txt = it }, tr("For example: CONFIDENTIAL", "Например: КОПИЯ"))
                }
            }
            is ToolDlg.Numbers -> {
                var chosen by remember { mutableIntStateOf(0) }
                val items = listOf(
                    tr("1, 2, 3  (bottom center)", "1, 2, 3  (внизу по центру)"),
                    tr("1 / 10  (bottom center)", "1 / 10  (внизу по центру)"),
                    tr("1, 2, 3  (bottom right)", "1, 2, 3  (внизу справа)"),
                    tr("1 / 10  (bottom right)", "1 / 10  (внизу справа)")
                )
                ScDialog(
                    title = tr("Page numbers", "Номера страниц"),
                    onDismiss = { },
                    cancelable = false,
                    confirm = { ScTextBtn(tr("Apply", "Применить"), { dlg = null; runExport(pages.toList(), numOverlay(chosen)) }) },
                    dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null; finish() }) }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (i in items.indices) {
                            val on = i == chosen
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .inkClick(onClick = { chosen = i })
                                    .clip(RoundedCornerShape(if (on) 50 else 28))
                                    .background(if (on) c.primary else c.surface3)
                                    .padding(horizontal = 20.dp, vertical = 14.dp)
                            ) {
                                InkText(items[i], size = 15, weight = if (on) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Medium, color = if (on) c.onPrimary else c.text)
                            }
                        }
                    }
                }
            }
            is ToolDlg.Saved -> ScDialog(
                title = tr("Your PDF is saved", "PDF сохранён"),
                onDismiss = { dlg = null },
                confirm = {
                    ScTextBtn(tr("Open", "Открыть"), {
                        dlg = null
                        try {
                            PdfViewActivity.open(this, d.u)
                        } catch (e: Exception) {
                            toast(tr("Could not open the PDF", "Не удалось открыть PDF"))
                        }
                    })
                },
                dismiss = { ScTextBtn(tr("Close", "Закрыть"), { dlg = null }) }
            ) {
                ScTextBtn(tr("Print", "Печать"), {
                    dlg = null
                    try {
                        InkWavePrinter.printPdf(this@ToolActivity, d.u, "InkWave")
                    } catch (e: Exception) {
                        toast(tr("Could not start printing", "Не удалось запустить печать"))
                    }
                })
            }
            is ToolDlg.Leave -> ScDialog(
                title = tr("Leave without saving?", "Выйти без сохранения?"),
                onDismiss = { dlg = null },
                confirm = { ScTextBtn(tr("Leave", "Выйти"), { dlg = null; finish() }) },
                dismiss = { ScTextBtn(tr("Stay", "Остаться"), { dlg = null }) }
            ) {
                InkText(tr("Your changes to these pages have not been saved. If you leave now, they will be lost.", "Изменения страниц не сохранены. Если выйти сейчас, они будут потеряны."), size = 15, color = c.text)
            }
            is ToolDlg.Message -> ScDialog(
                onDismiss = { },
                cancelable = false,
                confirm = { ScTextBtn(tr("Close", "Закрыть"), { dlg = null; finish() }) }
            ) {
                InkText(d.text, size = 15, color = c.text)
            }
        }
    }

    private fun wmOverlay(text: String): (Canvas, Int, Int, Float, Float) -> Unit {
        val pnt = Paint(Paint.ANTI_ALIAS_FLAG)
        pnt.color = Color.argb(75, 110, 110, 120)
        pnt.typeface = Typeface.DEFAULT_BOLD
        pnt.textAlign = Paint.Align.CENTER
        return { c, _, _, w, h ->
            pnt.textSize = 100f
            val tw = max(1f, pnt.measureText(text))
            val diag = Math.sqrt((w * w + h * h).toDouble()).toFloat()
            var size = 100f * (0.62f * diag) / tw
            size = min(size, min(w, h) * 0.30f)
            pnt.textSize = size
            c.save()
            c.translate(w / 2f, h / 2f)
            c.rotate(-40f)
            c.drawText(text, 0f, size * 0.35f, pnt)
            c.restore()
        }
    }

    private fun numOverlay(mode: Int): (Canvas, Int, Int, Float, Float) -> Unit {
        val pnt = Paint(Paint.ANTI_ALIAS_FLAG)
        pnt.color = Color.rgb(60, 60, 70)
        return { c, i, n, w, h ->
            pnt.textSize = max(10f, min(w, h) * 0.024f)
            val txt = if (mode % 2 == 1) "" + (i + 1) + " / " + n else "" + (i + 1)
            val right = mode >= 2
            pnt.textAlign = if (right) Paint.Align.RIGHT else Paint.Align.CENTER
            val x = if (right) w - 32f else w / 2f
            c.drawText(txt, x, h - 26f, pnt)
        }
    }

    private var signFile: File? = null
    private var signPageIdx = -1

    private fun signOverlay(sp: SigPlace, idx: Int): (Canvas, Int, Int, Float, Float) -> Unit {
        return { c, i, _, w, h ->
            if (i == idx) SigKit.draw(c, sp, w, h)
        }
    }

    private fun startSign() {
        val sel = pages.filter { it.sel }
        if (sel.size != 1) {
            toast(tr("Tap ONE page to sign", "Нажми на ОДНУ страницу для подписи"))
            return
        }
        val target = sel[0]
        SigKit.pick(this) { f ->
            signFile = f
            signPageIdx = pages.indexOf(target)
            showBusy(tr("Preparing the page...", "Готовлю страницу..."))
            exec.execute {
                var ok = false
                try {
                    val bmp = renderScaled(target.doc, target.idx, dpiScale(110f), PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    if (bmp != null) {
                        val rb = ScanImg.rotate(bmp, target.rot)
                        FileOutputStream(File(cacheDir, "sign_page.jpg")).use { rb.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                        ok = true
                    }
                } catch (e: Throwable) {
                    ok = false
                }
                runOnUiThread {
                    busyMsg = null
                    if (!ok) {
                        toast(tr("Could not prepare the page", "Не получилось подготовить страницу"))
                    } else {
                        val i = Intent(this, SignPlaceActivity::class.java)
                        i.putExtra("page", File(cacheDir, "sign_page.jpg").absolutePath)
                        i.putExtra("sig", f.absolutePath)
                        startActivityForResult(i, 61)
                    }
                }
            }
        }
    }

    private var markPageIdx = -1

    private fun markOverlay(items: List<MarkItem>, idx: Int): (Canvas, Int, Int, Float, Float) -> Unit {
        return { c, i, _, w, h ->
            if (i == idx) MarkKit.draw(c, items, w, h)
        }
    }

    private fun startMarkup() {
        val sel = pages.filter { it.sel }
        if (sel.size != 1) {
            toast(tr("Tap ONE page to draw on", "Нажми на ОДНУ страницу для пометок"))
            return
        }
        val target = sel[0]
        markPageIdx = pages.indexOf(target)
        showBusy(tr("Preparing the page...", "Готовлю страницу..."))
        exec.execute {
            var ok = false
            try {
                val bmp = renderScaled(target.doc, target.idx, dpiScale(110f), PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                if (bmp != null) {
                    val rb = ScanImg.rotate(bmp, target.rot)
                    FileOutputStream(File(cacheDir, "markup_page.jpg")).use { rb.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                    ok = true
                }
            } catch (e: Throwable) {
                ok = false
            }
            runOnUiThread {
                busyMsg = null
                if (!ok) {
                    toast(tr("Could not prepare the page", "Не получилось подготовить страницу"))
                } else {
                    MarkKit.initial = ArrayList()
                    MarkKit.result = null
                    val mi = Intent(this, MarkupActivity::class.java)
                    mi.putExtra("page", File(cacheDir, "markup_page.jpg").absolutePath)
                    startActivityForResult(mi, 62)
                }
            }
        }
    }

    private fun save() {
        if (tool == 11) {
            startSign()
            return
        }
        if (tool == 12) {
            startMarkup()
            return
        }
        val refs: List<PageRef> = if (tool == 1) pages.filter { it.sel } else pages.toList()
        if (refs.isEmpty()) {
            if (tool == 1) toast(tr("Tap the pages you want to keep", "Нажми на страницы, которые хочешь оставить"))
            else toast(tr("There are no pages to save", "Нет страниц для сохранения"))
            return
        }
        runExport(refs, null)
    }

    private fun runExport(refs: List<PageRef>, overlay: ((Canvas, Int, Int, Float, Float) -> Unit)?) {
        showBusy(tr("Making your PDF...", "Создаю PDF..."), true)
        TempFiles.delete(outPdf)
        val out = TempFiles.fresh(cacheDir, "tool_out", ".pdf")
        outPdf = out
        val j = startJob()
        val snap = refs.map { PageRef(it.doc, it.idx, it.rot, false) }
        exec.execute {
            var ok = false
            if (overlay == null && (tool == 0 || tool == 1 || tool == 2 || tool == 3 || tool == 15)) {
                ok = try {
                    buildPdfKeep(snap, out) { n ->
                        j.check()
                        runOnUiThread { if (!j.cancelled) busyMsg = tr("Page ", "Страница ") + n + " / " + snap.size }
                    }
                } catch (e: Throwable) {
                    false
                }
            }
            if (!ok && !j.cancelled) {
                ok = try {
                    buildPdf(snap, overlay, out) { n ->
                        j.check()
                        runOnUiThread { if (!j.cancelled) busyMsg = tr("Page ", "Страница ") + n + " / " + snap.size }
                    }
                } catch (e: JobCancelled) {
                    false
                }
            }
            runOnUiThread {
                if (j.cancelled) {
                    TempFiles.delete(out)
                    return@runOnUiThread
                }
                busyMsg = null
                if (!ok) {
                    toast(tr("Could not make the PDF", "Не получилось создать PDF"))
                } else {
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                    val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
                    i.addCategory(Intent.CATEGORY_OPENABLE)
                    i.type = "application/pdf"
                    i.putExtra(Intent.EXTRA_TITLE, "InkWave_" + stamp + ".pdf")
                    startActivityForResult(i, 11)
                }
            }
        }
    }

    // Copies the real pages (text, links, quality stay). Returns false if PdfBox cannot do this file.
    private fun buildPdfKeep(refs: List<PageRef>, out: File, onProg: (Int) -> Unit): Boolean {
        val target = PDDocument()
        val sources = HashMap<Int, PDDocument>()
        try {
            var n = 0
            for (pr in refs) {
                var src = sources[pr.doc]
                if (src == null) {
                    val st = contentResolver.openInputStream(docs[pr.doc].uri) ?: return false
                    val loaded = st.use { s -> PDDocument.load(s) }
                    sources[pr.doc] = loaded
                    src = loaded
                }
                if (src.isEncrypted) return false
                if (pr.idx < 0 || pr.idx >= src.numberOfPages) return false
                val np = target.importPage(src.getPage(pr.idx))
                np.setAnnotations(ArrayList<PDAnnotation>())
                val rot = ((pr.rot % 360) + 360) % 360
                if (rot != 0) np.setRotation(((np.getRotation() + rot) % 360 + 360) % 360)
                n++
                onProg(n)
            }
            if (n == 0) return false
            FileOutputStream(out).use { o -> target.save(o) }
            return true
        } catch (e: Throwable) {
            return false
        } finally {
            try {
                target.close()
            } catch (e: Throwable) {
            }
            for (sd in sources.values) {
                try {
                    sd.close()
                } catch (e: Throwable) {
                }
            }
        }
    }

    private fun buildPdf(refs: List<PageRef>, overlay: ((Canvas, Int, Int, Float, Float) -> Unit)?, out: File, onProg: (Int) -> Unit): Boolean {
        val doc = PdfDocument()
        try {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            var n = 0
            for (pr in refs) {
                val sz = pageSize(pr.doc, pr.idx)
                val pw0 = sz[0]
                val ph0 = sz[1]
                val bmp = renderScaled(pr.doc, pr.idx, dpiScale(150f), PdfRenderer.Page.RENDER_MODE_FOR_PRINT) ?: continue
                val rot = ((pr.rot % 360) + 360) % 360
                val ow = if (rot % 180 == 0) pw0 else ph0
                val oh = if (rot % 180 == 0) ph0 else pw0
                val pg = doc.startPage(PdfDocument.PageInfo.Builder(ow, oh, n + 1).create())
                val cv = pg.canvas
                val m = Matrix()
                m.postScale(pw0.toFloat() / bmp.width, ph0.toFloat() / bmp.height)
                if (rot == 90) {
                    m.postRotate(90f)
                    m.postTranslate(ph0.toFloat(), 0f)
                } else if (rot == 180) {
                    m.postRotate(180f)
                    m.postTranslate(pw0.toFloat(), ph0.toFloat())
                } else if (rot == 270) {
                    m.postRotate(270f)
                    m.postTranslate(0f, pw0.toFloat())
                }
                cv.drawBitmap(bmp, m, paint)
                if (overlay != null) overlay(cv, n, refs.size, ow.toFloat(), oh.toFloat())
                doc.finishPage(pg)
                bmp.recycle()
                n++
                onProg(n)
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
        val src = outPdf ?: return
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
                    toast(tr("Could not save", "Не получилось сохранить"))
                } else {
                    InkNotify.event(this, "pdf", tr("PDF saved", "PDF сохранён"), tr("Your PDF file was saved.", "Ваш PDF файл сохранён."))
                    dlg = ToolDlg.Saved(u)
                }
            }
        }.start()
    }

    private fun exportImages(tree: Uri) {
        showBusy(tr("Making pictures...", "Создаю картинки..."), true)
        val j = startJob()
        val snap = pages.toList()
        exec.execute {
            var okCount = 0
            try {
                val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                for ((n, pr) in snap.withIndex()) {
                    if (j.cancelled) break
                    val bmp = renderScaled(pr.doc, pr.idx, dpiScale(150f), PdfRenderer.Page.RENDER_MODE_FOR_PRINT) ?: continue
                    val name = "InkWave_" + stamp + "_" + (n + 1).toString().padStart(3, '0') + ".jpg"
                    val u = DocumentsContract.createDocument(contentResolver, parent, "image/jpeg", name)
                    if (u != null) {
                        contentResolver.openOutputStream(u)?.use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                        okCount++
                    }
                    bmp.recycle()
                    val done = n + 1
                    runOnUiThread { if (!j.cancelled) busyMsg = tr("Picture ", "Картинка ") + done + " / " + snap.size }
                }
            } catch (e: Exception) {
            }
            runOnUiThread {
                if (j.cancelled) {
                    if (okCount > 0) toast(tr("Cancelled. " + okCount + " pictures were already saved", "Отменено. Уже сохранено картинок: " + okCount))
                    return@runOnUiThread
                }
                busyMsg = null
                val msg = if (okCount > 0) tr("Saved " + okCount + " pictures", "Сохранено картинок: " + okCount) else tr("Could not save the pictures", "Не получилось сохранить картинки")
                dlg = ToolDlg.Message(msg)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) TempFiles.delete(outPdf)
        busyMsg = null
        exec.shutdown()
        for (dd in docs) {
            try {
                dd.r.close()
                dd.pfd.close()
            } catch (e: Exception) {
            }
        }
    }
}
// BATCH_PAGES_SHARE_DONE

private sealed class ToolDlg {
    class Delete(val s: List<PageRef>) : ToolDlg()
    class Saved(val u: Uri) : ToolDlg()
    class Message(val text: String) : ToolDlg()
    object Watermark : ToolDlg()
    object Numbers : ToolDlg()
    object Leave : ToolDlg()
}

@Composable
private fun ToolField(value: String, onChange: (String) -> Unit, hint: String) {
    val c = Ink.colors
    androidx.compose.foundation.text.BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(
            color = c.text,
            fontSize = androidx.compose.ui.unit.TextUnit(16f, androidx.compose.ui.unit.TextUnitType.Sp),
            fontFamily = InkFonts.family(Ink.cfg.font)
        ),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(c.primary),
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(c.surface3)
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                if (value.isEmpty()) InkText(hint, size = 16, color = c.subtle, maxLines = 1)
                inner()
            }
        }
    )
}
