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
import androidx.compose.foundation.layout.heightIn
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
import com.tom_roush.pdfbox.multipdf.LayerUtility
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.util.Matrix as PdfMatrix
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotation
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
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.util.LruCache
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.GridView
import android.widget.HorizontalScrollView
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


class ToolActivity : ComponentActivity() {
    internal val docs = CopyOnWriteArrayList<Doc>()
    internal val pages = ArrayList<PageRef>()
    internal val exec = Executors.newSingleThreadExecutor()
    // counted in bytes (about 24 MB), so big thumbnails can never fill the phone's memory
    internal val cache = object : LruCache<Int, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.allocationByteCount
    }
    internal val pending = HashSet<Int>()
    internal val failed = HashMap<Int, Int>()
    // Page pictures have their own workers so saving never blocks them.
    // Newest request first: the pages on screen now are drawn before the ones scrolled past.
    internal val thumbQ = java.util.ArrayDeque<Pair<Int, PageRef>>()
    internal val thumbPool = Executors.newFixedThreadPool(2)
    @Volatile internal var thumbDead = false
    internal val ui = Handler(Looper.getMainLooper())
    internal var notifyQueued = false
    internal var tool = 0
    internal var busyMsg by mutableStateOf<String?>(null)
    internal var dlg by mutableStateOf<ToolDlg?>(null)
    internal var wmPicture by mutableStateOf<Bitmap?>(null)
    internal var outPdf: File? = null
    internal var rev by mutableIntStateOf(0)
    internal var undoMsg by mutableStateOf<String?>(null)
    internal var dragIdx by mutableIntStateOf(-1)
    internal val undoStack = ArrayList<List<PageRef>>()
    internal var hideUndo: Runnable? = null
    internal var dragMoved = false
    internal val dens get() = resources.displayMetrics.density
    internal val palette by lazy { nativeInkPalette(this) }

    internal fun d(v: Int): Int = (v * dens).toInt()

    internal fun isEditor(): Boolean = tool == 0 || tool == 1 || tool == 2 || tool == 3 || tool == 11 || tool == 12 || tool == 15 || tool == 17 || tool == 18

    internal fun title(): String = when (tool) {
        0 -> tr("Merge PDFs", "Объединить PDF")
        1 -> tr("Split a PDF", "Разделить PDF")
        2 -> tr("Rotate pages", "Повернуть страницы")
        3 -> tr("Reorder pages", "Порядок страниц")
        15 -> tr("Delete pages", "Удалить страницы")
        17 -> tr("Crop pages", "Обрезать страницы")
        18 -> tr("Multi page layout", "Несколько страниц на листе")
        11 -> tr("Sign a PDF", "Подписать PDF")
        12 -> tr("Markup a PDF", "Пометки в PDF")
        5 -> tr("PDF to images", "PDF в фото")
        7 -> tr("Watermark", "Водяной знак")
        32 -> tr("Header and footer", "Колонтитулы")
        else -> tr("Page numbers", "Номера страниц")
    }

    internal fun toast(s: String) {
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

    // ---------- screen (InkWave style, same logic as before) ----------

    @Composable
    internal fun ToolScreen() {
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
                ScRound(description = tr("Back", "Назад"), onClick = { finish() }) { InkIcon(IconKind.BACK, c.text, Modifier.size(22.dp)) }
                InkText(title(), Modifier.weight(1f).padding(start = 12.dp), size = 20, color = c.text, maxLines = 1)
                if (pages.isNotEmpty()) {
                    ScPill(pages.size.toString() + tr(" pages", " стр.") + (if (sel > 0) " · " + sel + tr(" selected", " выбрано") else ""), hpad = 12, height = 32)
                }
            }
            if (isEditor()) EditorBody(rv) else SimpleBody()
        }
    }

    @Composable
    internal fun ColumnScope.SimpleBody() {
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

    internal fun hitIndex(gs: LazyGridState, p: Offset): Int {
        for (info in gs.layoutInfo.visibleItemsInfo) {
            val o = info.offset
            val s = info.size
            if (p.x >= o.x && p.x < o.x + s.width && p.y >= o.y && p.y < o.y + s.height) return info.index
        }
        return -1
    }

    internal fun toggleSel(i: Int) {
        if (i >= 0 && i < pages.size) {
            pages[i].sel = !pages[i].sel
            refresh()
        }
    }

    internal fun startDrag(i: Int) {
        if (i >= 0 && i < pages.size) {
            dragIdx = i
            dragMoved = false
            rev++
        }
    }

    internal fun dragTo(to: Int) {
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

    internal fun endDrag() {
        dragIdx = -1
        rev++
    }

    @Composable
    internal fun ColumnScope.EditorBody(rv: Int) {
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
        if (tool != 15 && tool != 17 && tool != 18) add(tr("Rotate", "Повернуть"), IconKind.ROTATE_R) { rotateSel() }
        if (tool != 17) add(tr("Delete", "Удалить"), IconKind.TRASH) { deleteSel() }
        if (tool != 15 && tool != 17 && tool != 18) add(tr("Duplicate", "Копия"), IconKind.COPY) { duplicateSel() }
        if (tool != 17) add(tr("Undo", "Отменить"), IconKind.UNDO) { undo() }
        if (tool == 0 || tool == 3 || tool == 18) {
            add(tr("Earlier", "Раньше"), IconKind.BACK) { moveSel(-1) }
            add(tr("Later", "Позже"), IconKind.CHEVRON) { moveSel(1) }
        }
        if (tool == 0) add(tr("Add PDF", "Добавить PDF"), IconKind.PLUS) { pick() }
        val label = if (tool == 17) tr("Crop pages", "Обрезать страницы") else if (tool == 18) tr("Choose layout", "Выбрать раскладку") else if (tool == 1) tr("Save selected pages", "Сохранить выбранные") else if (tool == 11) tr("Place signature", "Поставить подпись") else if (tool == 12) tr("Draw on the page", "Рисовать на странице") else tr("Save PDF", "Сохранить PDF")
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
            items(pages.size) { i -> androidx.compose.foundation.layout.Box(Modifier.expEnter()) { PageCell(i, rv) } }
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


    internal fun refresh() {
        rev++
    }

    internal fun toggleAll() {
        val any = pages.any { !it.sel }
        for (p in pages) p.sel = any
        refresh()
    }

    internal fun rotateSel() {
        val s = pages.filter { it.sel }
        val list = if (s.isEmpty()) pages.toList() else s
        pushUndo()
        for (p in list) p.rot = (p.rot + 90) % 360
        refresh()
    }

    internal fun deleteSel() {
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

    internal fun doDelete(s: List<PageRef>) {
        pushUndo()
        pages.removeAll(s.toSet())
        refresh()
        showUndo(if (s.size == 1) tr("Page deleted", "Страница удалена") else tr("Pages deleted: ", "Страниц удалено: ") + s.size)
    }

    internal fun moveSel(dir: Int) {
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

    internal fun snapPages(): List<PageRef> = pages.map { PageRef(it.doc, it.idx, it.rot, it.sel) }

    internal fun pushUndo() {
        undoStack.add(snapPages())
        if (undoStack.size > 30) undoStack.removeAt(0)
    }

    internal fun undo() {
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

    internal fun showUndo(msg: String) {
        undoMsg = msg + "   ·   " + tr("Tap to undo", "Нажми, чтобы отменить")
        val old = hideUndo
        if (old != null) ui.removeCallbacks(old)
        val r = Runnable { undoMsg = null }
        hideUndo = r
        ui.postDelayed(r, 6000L)
    }

    internal fun hideUndoBanner() {
        val old = hideUndo
        if (old != null) ui.removeCallbacks(old)
        undoMsg = null
    }

    internal fun duplicateSel() {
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

    internal fun thumb(pr: PageRef): Bitmap? {
        val key = pr.doc * 100000 + pr.idx
        val c = cache.get(key)
        if (c != null) return c
        if ((failed[key] ?: 0) >= 3) return null
        if (pending.add(key)) {
            synchronized(thumbQ) { thumbQ.addFirst(key to pr) }
            thumbPool.execute { runThumb() }
        }
        return null
    }

    private fun runThumb() {
        val job = synchronized(thumbQ) { thumbQ.pollFirst() } ?: return
        val key = job.first
        val pr = job.second
        if (thumbDead) return
        val bmp = try {
            renderScaled(pr.doc, pr.idx, { w, _ -> 260f / w }, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        } catch (e: Throwable) {
            null
        }
        ui.post {
            pending.remove(key)
            if (bmp != null) cache.put(key, bmp) else failed[key] = (failed[key] ?: 0) + 1
            queueNotify()
        }
    }

    internal fun queueNotify() {
        if (notifyQueued) return
        notifyQueued = true
        ui.postDelayed({
            notifyQueued = false
            rev++
        }, 120L)
    }

    internal fun renderScaled(di: Int, idx: Int, scaleFor: (Int, Int) -> Float, mode: Int): Bitmap? {
        val rd = docs[di].r
        synchronized(rd) {
        val page = rd.openPage(idx)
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
    }

    internal fun pageSize(di: Int, idx: Int): IntArray {
        val rd = docs[di].r
        synchronized(rd) {
            val page = rd.openPage(idx)
            try {
                return intArrayOf(page.width, page.height)
            } finally {
                page.close()
            }
        }
    }

    internal fun dpiScale(dpi: Float): (Int, Int) -> Float = { w, h ->
        val s = dpi / 72f
        val side = max(w, h) * s
        if (side > 2600f) s * 2600f / side else s
    }

    // Cancel for the long runs (make a PDF, make pictures).
    @Volatile internal var job: JobCancel? = null
    internal var cancelAction by mutableStateOf<(() -> Unit)?>(null)

    internal fun startJob(): JobCancel {
        job?.cancel()
        val j = JobCancel()
        job = j
        return j
    }

    internal fun cancelJob() {
        job?.cancel()
        job = null
        cancelAction = null
        busyMsg = null
        TempFiles.delete(outPdf)
        outPdf = null
        toast(tr("Cancelled", "Отменено"))
    }

    internal fun showBusy(msg: String, cancelable: Boolean = false) {
        cancelAction = if (cancelable) ({ cancelJob() }) else null
        busyMsg = msg
    }

    internal fun pick() {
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
        } else if (req == 63) {
            val u = data.data
            if (u != null) {
                val bm = try { PhotoLoad.decode(this, u, 1200, 0) } catch (e: Throwable) { Diag.handle(e); null }
                if (bm != null) wmPicture = bm else toast(tr("Could not open the picture", "Не удалось открыть картинку"))
            }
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


    internal fun afterLoad() {
        if (tool == 5) {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            startActivityForResult(i, 12)
        } else if (tool == 7) {
            askWatermark()
        } else if (tool == 8) {
            askNumbers()
        } else if (tool == 32) {
            dlg = ToolDlg.Header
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

    internal fun pickWatermarkPicture() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "image/*"
        startActivityForResult(i, 63)
    }

    internal fun askWatermark() {
        dlg = ToolDlg.Watermark
    }

    internal fun askNumbers() {
        dlg = ToolDlg.Numbers
    }


    internal var signFile: File? = null
    internal var signPageIdx = -1

    internal fun signOverlay(sp: SigPlace, idx: Int): (Canvas, Int, Int, Float, Float) -> Unit {
        return { c, i, _, w, h ->
            if (i == idx) SigKit.draw(c, sp, w, h)
        }
    }


    internal var markPageIdx = -1

    internal fun markOverlay(items: List<MarkItem>, idx: Int): (Canvas, Int, Int, Float, Float) -> Unit {
        return { c, i, _, w, h ->
            if (i == idx) MarkKit.draw(c, items, w, h)
        }
    }


    internal fun save() {
        if (tool == 17) {
            askCrop()
            return
        }
        if (tool == 18) {
            askLayout()
            return
        }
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


    // Copies the real pages (text, links, quality stay). Returns false if PdfBox cannot do this file.


    // ---------- Crop pages and Multi page layout ----------

    internal fun cropTargets(): List<PageRef> {
        val s = pages.filter { it.sel }
        return if (s.isEmpty()) pages.toList() else s
    }

    internal fun askCrop() {
        if (pages.isEmpty()) {
            toast(tr("There are no pages to crop", "Нет страниц для обрезки"))
            return
        }
        dlg = ToolDlg.Crop
    }

    internal fun askLayout() {
        if (pages.isEmpty()) {
            toast(tr("There are no pages to save", "Нет страниц для сохранения"))
            return
        }
        dlg = ToolDlg.Layout
    }

    @Composable
    internal fun CropSlider(label: String, v: Float, onChange: (Float) -> Unit) {
        val c = Ink.colors
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            InkText(label, Modifier.width(78.dp), size = 14, color = c.text, maxLines = 1)
            Slider(
                value = v,
                onValueChange = onChange,
                valueRange = 0f..0.45f,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(thumbColor = c.primary, activeTrackColor = c.primary, inactiveTrackColor = c.outline)
            )
            InkText((v * 100f).toInt().toString() + "%", Modifier.width(44.dp), size = 14, color = c.subtle, maxLines = 1)
        }
    }



    internal fun runCrop(l: Float, t: Float, r: Float, b: Float) {
        val snap = pages.map { PageRef(it.doc, it.idx, it.rot, false) }
        val anySel = pages.any { it.sel }
        val flags = BooleanArray(pages.size) { !anySel || pages[it].sel }
        val m = floatArrayOf(l, t, r, b)
        runCustom(
            snap.size,
            { out, prog -> buildPdfCrop(snap, flags, m, out, prog) },
            { out, prog -> buildCropImages(snap, flags, m, out, prog) }
        )
    }

    internal fun runLayout(per: Int, paper: Int, border: Boolean) {
        val snap = pages.map { PageRef(it.doc, it.idx, it.rot, false) }
        runCustom(
            snap.size,
            { out, prog -> buildLayout(snap, per, paper, border, out, prog) },
            { out, prog -> buildLayoutImages(snap, per, paper, border, out, prog) }
        )
    }

    // Same steps as runExport: busy dialog with Cancel, temp file, then the save picker.

    // margins m = left, top, right, bottom as fractions of the page as you see it

    // Keeps the real pages and only sets a smaller visible area.

    // Picture method when PdfBox cannot read the file.

    internal fun layoutGrid(per: Int): IntArray = when (per) {
        2 -> intArrayOf(2, 1)
        4 -> intArrayOf(2, 2)
        else -> intArrayOf(3, 2)
    }

    // 2 and 6 pages sit best on a landscape sheet, 4 pages on a portrait sheet.
    internal fun sheetSize(per: Int, paper: Int): FloatArray {
        val pw = if (paper == 0) 595.28f else 612f
        val ph = if (paper == 0) 841.89f else 792f
        return if (per == 4) floatArrayOf(pw, ph) else floatArrayOf(ph, pw)
    }

    // left, bottom, width, height of the k-th cell, counted from the bottom left of the sheet
    internal fun cellOf(k: Int, per: Int, sw: Float, sh: Float): FloatArray {
        val g = layoutGrid(per)
        val cols = g[0]
        val rows = g[1]
        val mg = 24f
        val gap = 12f
        val cw = (sw - 2f * mg - (cols - 1) * gap) / cols
        val ch = (sh - 2f * mg - (rows - 1) * gap) / rows
        val col = k % cols
        val row = k / cols
        return floatArrayOf(mg + col * (cw + gap), sh - mg - (row + 1) * ch - row * gap, cw, ch)
    }

    // Keeps the real pages (text and quality stay sharp) and places them on new sheets.

    // Picture method when PdfBox cannot read the file.

    internal fun saveTo(u: Uri) {
        val src = outPdf ?: return
        showBusy(tr("Saving...", "Сохраняю..."))
        Thread {
            var ok = true
            try {
                (contentResolver.openOutputStream(u) ?: throw java.io.IOException("no output")).use { o ->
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


    override fun onDestroy() {
        super.onDestroy()
        thumbDead = true
        synchronized(thumbQ) { thumbQ.clear() }
        thumbPool.shutdown()
        val fin = isFinishing
        busyMsg = null
        // Cleanup runs behind any work that is still going, so it is not cut off in the middle.
        val toClose = ArrayList(docs)
        val out = outPdf
        exec.execute {
            if (fin) TempFiles.delete(out)
            for (dd in toClose) {
                try {
                    synchronized(dd.r) { dd.r.close() }
                    dd.pfd.close()
                } catch (e: Exception) {
                }
            }
        }
        exec.shutdown()
    }
}
// BATCH_PAGES_SHARE_DONE

internal sealed class ToolDlg {
    class Delete(val s: List<PageRef>) : ToolDlg()
    class Saved(val u: Uri) : ToolDlg()
    class Message(val text: String) : ToolDlg()
    object Watermark : ToolDlg()
    object Numbers : ToolDlg()
    object Header : ToolDlg()
    object Crop : ToolDlg()
    object Layout : ToolDlg()
    object Leave : ToolDlg()
}

@Composable
internal fun ToolField(value: String, onChange: (String) -> Unit, hint: String) {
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


/** Annotations that are safe to carry into a new document. Links and form widgets point into the old file, so they are dropped. */
internal fun keepableAnnotations(page: com.tom_roush.pdfbox.pdmodel.PDPage): ArrayList<PDAnnotation> {
    val keep = ArrayList<PDAnnotation>()
    try {
        for (a in page.annotations) {
            val t = a.subtype
            if (t == "Link" || t == "Widget" || t == "Popup") continue
            keep.add(a)
        }
    } catch (e: Exception) { keep.clear() }
    return keep
}
