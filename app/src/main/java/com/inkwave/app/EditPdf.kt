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



class EditPdfActivity : ComponentActivity() {
    internal val ui = Handler(Looper.getMainLooper())
    internal val exec = Executors.newSingleThreadExecutor()
    internal val palette by lazy { nativeInkPalette(this) }
    internal val dens get() = resources.displayMetrics.density
    internal var srcFile: File? = null
    internal var pfd: ParcelFileDescriptor? = null
    internal var renderer: PdfRenderer? = null
    internal var pdDoc: PDDocument? = null
    internal val sizes = ArrayList<FloatArray>()
    internal var pages = ArrayList<EPage>()
    internal val blocksOf = ConcurrentHashMap<Int, List<EBlock>>()
    internal val cache = LruCache<Int, Bitmap>(8)
    internal val pendingR = HashSet<Int>()
    internal val imgs = HashMap<Int, Bitmap>()
    internal var imgSeq = 1
    internal val undoStack = ArrayList<List<EPage>>()
    internal var list: ListView? = null
    internal var adapter: PageAdapter? = null
    internal var addMode = false
    internal var undoOn by mutableStateOf(false)
    internal var hintOn by mutableStateOf(false)
    internal var busyMsg by mutableStateOf<String?>(null)
    internal var savedUri by mutableStateOf<Uri?>(null)
    internal var leaveAsk by mutableStateOf(false)
    internal var imgDlg by mutableStateOf<Pair<EPage, EItem>?>(null)
    internal var pagesDlg by mutableStateOf<Int?>(null)
    internal var textDlg by mutableStateOf<TextDlgData?>(null)
    internal var outFile: File? = null
    internal var rasterAsk by mutableStateOf(0)
    internal var restoreAsk by mutableStateOf(false)
    internal var pendingRestore: EditDraft.Parsed? = null
    internal val draftImgs = HashSet<Int>()
    internal var fallbackUsed = false

    internal fun d(v: Int): Int = (v * dens).toInt()

    internal fun toast(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    }

    internal fun setChipOn(t: TextView, on: Boolean) {
        t.setTextColor(if (on) palette.onPrimary else palette.text)
        val bg = GradientDrawable()
        bg.setColor(if (on) palette.primary else palette.surface2)
        bg.cornerRadius = d(24).toFloat()
        bg.setStroke(d(1), if (on) palette.primary else palette.outline)
        t.background = bg
    }

    internal fun chipView(text: String, on: Boolean, f: (TextView) -> Unit): TextView {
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

    internal fun makePageView(): EditPageView {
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



    internal fun askLeave() {
        if (undoStack.isEmpty()) finish() else leaveAsk = true
    }

    internal fun pickPdf() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "application/pdf"
        startActivityForResult(i, 20)
    }

    internal fun pickImage() {
        if (pages.isEmpty()) return
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "image/*"
        startActivityForResult(i, 21)
    }

    internal fun startAddText() {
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

    internal fun showBusy(msg: String) {
        busyMsg = msg
    }



    internal fun ocrBlocks(src: Int): List<EBlock> {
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


    internal fun snapshot(): List<EPage> = pages.map { it.copy() }

    internal fun pushUndo() {
        undoStack.add(snapshot())
        if (undoStack.size > 40) undoStack.removeAt(0)
        updateUndo()
    }

    internal fun undo() {
        if (undoStack.isEmpty()) return
        val s = undoStack.removeAt(undoStack.size - 1)
        pages = ArrayList(s)
        refreshList()
    }

    internal fun updateUndo() {
        undoOn = undoStack.isNotEmpty()
    }

    internal fun refreshList() {
        adapter?.notifyDataSetChanged()
        updateUndo()
    }

    internal fun currentPage(): Int {
        val l = list ?: return 0
        var p = l.firstVisiblePosition
        val c0 = l.getChildAt(0)
        if (c0 != null && c0.bottom < l.height / 3 && p + 1 < pages.size) p++
        return max(0, min(p, pages.size - 1))
    }

    internal fun swatch(color: Int, on: Boolean): View {
        val v = View(this)
        val g = GradientDrawable()
        g.shape = GradientDrawable.OVAL
        g.setColor(color)
        g.setStroke(if (on) d(4) else d(1), if (on) palette.primary else palette.outline)
        v.background = g
        return v
    }

    internal class TS(var size: Float, var bold: Boolean, var italic: Boolean, var color: Int, var align: Int, var font: Int)

    internal fun showTextDialog(pg: EPage, existing: EItem?, bi: Int, nx: Float, ny: Float) {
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

    internal class TextDlgData(
        val pg: EPage, val existing: EItem?, val bi: Int, val blk: EBlock?, val nx: Float, val ny: Float,
        val defColor: Int, val st: TS, val startText: String, val title: String, val canRemove: Boolean, val cols: IntArray
    )


    internal fun blockItem(pg: EPage, blk: EBlock, bi: Int, txt: String, st: TS, deleted: Boolean): EItem {
        val sz = sizes[pg.src]
        val bm = cache.get(pg.src)
        val bgc = if (bm != null) EditDraw.sampleBg(bm, bm.width / sz[0], blk.x, blk.top(), blk.x2, blk.bottom()) else Color.WHITE
        return EItem(0, bi, blk.x, blk.top(), blk.x2 - blk.x, blk.bottom() - blk.top(), txt, st.size, st.bold, st.italic, st.color, st.align, st.font, 0, deleted, bgc, blk.y)
    }


    internal fun removeText(pg: EPage, existing: EItem?, bi: Int, blk: EBlock?) {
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

    internal fun showImageDialog(pg: EPage, e: EItem) {
        imgDlg = Pair(pg, e)
    }

    internal fun imageAction(pg: EPage, e: EItem, w: Int) {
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


    internal fun showPagesDialog() {
        if (pages.isEmpty()) return
        pagesDlg = currentPage()
    }

    internal fun pageAction(cur: Int, w: Int) {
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

    internal fun save() {
        if (pages.isEmpty()) return
        if (undoStack.isEmpty()) {
            toast(tr("No changes yet", "Изменений пока нет"))
            return
        }
        val changed = pages.count { it.items.isNotEmpty() }
        if (changed > 0) rasterAsk = changed else doSave()
    }

    internal fun doSave() {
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

    internal fun rasterPage(r: PdfRenderer, doc: PdfDocument, pg: EPage, number: Int): Boolean {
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


    internal fun saveTo(u: Uri) {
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
    internal fun saveDraft() {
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
internal fun EpBigButton(text: String, modifier: Modifier = Modifier, primary: Boolean = false, onClick: () -> Unit) {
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
internal fun EpTextField(value: String, onChange: (String) -> Unit, hint: String) {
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
