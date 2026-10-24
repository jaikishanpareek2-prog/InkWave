package com.inkwave.app

import android.app.Activity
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

class ToolActivity : Activity() {
    private val docs = CopyOnWriteArrayList<Doc>()
    private val pages = ArrayList<PageRef>()
    private val exec = Executors.newSingleThreadExecutor()
    private val cache = LruCache<Int, Bitmap>(80)
    private val pending = HashSet<Int>()
    private val ui = Handler(Looper.getMainLooper())
    private var notifyQueued = false
    private var tool = 0
    private var busy: AlertDialog? = null
    private var outPdf: File? = null
    private var grid: GridView? = null
    private var adapter: PageAdapter? = null
    private var countTv: TextView? = null
    private val undoStack = ArrayList<List<PageRef>>()
    private var undoBanner: TextView? = null
    private var hideUndo: Runnable? = null
    private var dragIdx = -1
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

    inner class PageAdapter : BaseAdapter() {
        override fun getCount(): Int = pages.size
        override fun getItem(i: Int): Any = pages[i]
        override fun getItemId(i: Int): Long = i.toLong()
        override fun getView(i: Int, cv: View?, parent: ViewGroup?): View {
            val v = (cv as? PageThumb) ?: PageThumb(this@ToolActivity)
            val pr = pages[i]
            v.num = i + 1
            v.rot = pr.rot
            v.sel = pr.sel
            v.lift = (i == dragIdx)
            v.cCard = palette.surface2
            v.cRing = palette.primary
            v.cOn = palette.onPrimary
            v.cBadge = palette.surface
            v.cBadgeText = palette.text
            v.cLift = palette.text
            v.bmp = thumb(pr)
            v.invalidate()
            return v
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        tool = intent.getIntExtra("tool", 0)
        window.statusBarColor = palette.bg
        window.navigationBarColor = palette.bg
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(palette.bg)

        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        top.setPadding(d(14), d(12), d(14), d(12))
        val topBg = GradientDrawable()
        topBg.setColor(palette.surface)
        val rad = d(26).toFloat()
        topBg.cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, rad, rad, rad, rad)
        top.background = topBg
        val back = TextView(this)
        back.text = "‹"
        back.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
        back.setTextColor(palette.text)
        back.gravity = Gravity.CENTER
        val bbg = GradientDrawable()
        bbg.shape = GradientDrawable.OVAL
        bbg.setColor(palette.surface2)
        back.background = bbg
        back.setOnClickListener { finish() }
        top.addView(back, LinearLayout.LayoutParams(d(42), d(42)))
        val tt = TextView(this)
        tt.text = title()
        tt.setTextColor(palette.text)
        tt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
        tt.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        tt.setPadding(d(12), 0, 0, 0)
        top.addView(tt, LinearLayout.LayoutParams(0, WRAP, 1f))
        val ct = TextView(this)
        ct.setTextColor(palette.subtle)
        ct.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        ct.setPadding(d(12), d(6), d(12), d(6))
        val ctBg = GradientDrawable()
        ctBg.setColor(palette.surface2)
        ctBg.cornerRadius = d(16).toFloat()
        ct.background = ctBg
        ct.visibility = View.GONE
        countTv = ct
        top.addView(ct)
        root.addView(top, LinearLayout.LayoutParams(MATCH, WRAP))

        if (isEditor()) buildEditor(root) else buildSimple(root)
        setContentView(root)
        pick()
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
            bg.cornerRadius = d(28).toFloat()
            dlg.window?.setBackgroundDrawable(bg)
            dlg.getButton(android.content.DialogInterface.BUTTON_POSITIVE)?.setTextColor(palette.primary)
            dlg.getButton(android.content.DialogInterface.BUTTON_NEGATIVE)?.setTextColor(palette.primary)
            dlg.getButton(android.content.DialogInterface.BUTTON_NEUTRAL)?.setTextColor(palette.primary)
        } catch (e: Throwable) {
        }
        return dlg
    }

    private fun chip(text: String, f: () -> Unit): TextView {
        val t = TextView(this)
        t.text = text
        t.setTextColor(palette.text)
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        t.gravity = Gravity.CENTER
        t.setPadding(d(16), 0, d(16), 0)
        val bg = GradientDrawable()
        bg.setColor(palette.surface2)
        bg.cornerRadius = d(20).toFloat()
        bg.setStroke(d(1), palette.outline)
        t.background = bg
        t.setOnClickListener { f() }
        return t
    }

    private fun bigButton(text: String, f: () -> Unit): TextView {
        val t = TextView(this)
        t.text = text
        t.setTextColor(palette.onPrimary)
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        t.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        t.gravity = Gravity.CENTER
        val bg = GradientDrawable()
        bg.setColor(palette.primary)
        bg.cornerRadius = d(26).toFloat()
        t.background = bg
        t.setOnClickListener { f() }
        return t
    }

    private fun buildEditor(root: LinearLayout) {
        val g = GridView(this)
        g.numColumns = 3
        g.horizontalSpacing = d(12)
        g.verticalSpacing = d(12)
        g.setPadding(d(14), d(12), d(14), d(12))
        g.clipToPadding = false
        g.selector = ColorDrawable(Color.TRANSPARENT)
        val ad = PageAdapter()
        adapter = ad
        g.adapter = ad
        g.setOnItemClickListener { _, _, pos, _ ->
            if (pos >= 0 && pos < pages.size) {
                pages[pos].sel = !pages[pos].sel
                ad.notifyDataSetChanged()
                updateCount()
            }
        }
        g.setOnItemLongClickListener { _, _, pos, _ ->
            if (pos >= 0 && pos < pages.size) {
                dragIdx = pos
                dragMoved = false
                ad.notifyDataSetChanged()
                true
            } else {
                false
            }
        }
        g.setOnTouchListener { _, e ->
            if (dragIdx < 0) {
                false
            } else {
                val act = e.actionMasked
                if (act == MotionEvent.ACTION_MOVE) {
                    val to = g.pointToPosition(e.x.toInt(), e.y.toInt())
                    if (to >= 0 && to < pages.size && to != dragIdx) {
                        if (!dragMoved) {
                            pushUndo()
                            dragMoved = true
                        }
                        val moved = pages.removeAt(dragIdx)
                        pages.add(to, moved)
                        dragIdx = to
                        ad.notifyDataSetChanged()
                    }
                    val edge = d(70)
                    if (e.y < edge) {
                        g.scrollListBy(-d(24))
                    } else if (e.y > g.height - edge) {
                        g.scrollListBy(d(24))
                    }
                } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                    dragIdx = -1
                    ad.notifyDataSetChanged()
                    updateCount()
                }
                true
            }
        }
        grid = g
        root.addView(g, LinearLayout.LayoutParams(MATCH, 0, 1f))

        val ub = TextView(this)
        ub.setTextColor(palette.onPrimary)
        ub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        ub.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        ub.gravity = Gravity.CENTER
        ub.setPadding(d(16), d(10), d(16), d(10))
        val ubg = GradientDrawable()
        ubg.setColor(palette.primary)
        ubg.cornerRadius = d(20).toFloat()
        ub.background = ubg
        ub.visibility = View.GONE
        ub.setOnClickListener { undo() }
        undoBanner = ub
        val ubp = LinearLayout.LayoutParams(MATCH, WRAP)
        ubp.setMargins(d(14), d(2), d(14), d(6))
        root.addView(ub, ubp)

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.VERTICAL
        bar.setPadding(d(14), d(14), d(14), d(14))
        val barBg = GradientDrawable()
        barBg.setColor(palette.surface)
        val brad = d(26).toFloat()
        barBg.cornerRadii = floatArrayOf(brad, brad, brad, brad, 0f, 0f, 0f, 0f)
        bar.background = barBg
        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        val names = ArrayList<String>()
        val acts = ArrayList<() -> Unit>()
        names.add(tr("All", "Все"))
        acts.add { toggleAll() }
        if (tool != 15) {
            names.add(tr("Rotate", "Повернуть"))
            acts.add { rotateSel() }
        }
        names.add(tr("Delete", "Удалить"))
        acts.add { deleteSel() }
        if (tool != 15) {
            names.add(tr("Duplicate", "Копия"))
            acts.add { duplicateSel() }
        }
        names.add(tr("Undo", "Отменить"))
        acts.add { undo() }
        if (tool == 0 || tool == 3) {
            names.add("◀")
            acts.add { moveSel(-1) }
            names.add("▶")
            acts.add { moveSel(1) }
        }
        if (tool == 0) {
            names.add("+ PDF")
            acts.add { pick() }
        }
        for (i in 0 until names.size) {
            val lp = LinearLayout.LayoutParams(WRAP, d(40))
            lp.rightMargin = d(8)
            row.addView(chip(names[i], acts[i]), lp)
        }
        hs.addView(row)
        bar.addView(hs, LinearLayout.LayoutParams(MATCH, WRAP))
        val label = if (tool == 1) tr("Save selected pages", "Сохранить выбранные") else if (tool == 11) tr("Place signature ✍", "Поставить подпись ✍") else if (tool == 12) tr("Draw on the page ✏", "Рисовать на странице ✏") else tr("Save PDF", "Сохранить PDF")
        val lpS = LinearLayout.LayoutParams(MATCH, d(50))
        lpS.topMargin = d(10)
        bar.addView(bigButton(label) { save() }, lpS)
        root.addView(bar, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    private fun buildSimple(root: LinearLayout) {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER
        box.setPadding(d(30), d(30), d(30), d(30))
        val tv = TextView(this)
        tv.text = tr("Choose a PDF to start.", "Выбери PDF, чтобы начать.")
        tv.setTextColor(palette.text)
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        tv.gravity = Gravity.CENTER
        box.addView(tv, LinearLayout.LayoutParams(MATCH, WRAP))
        val lp = LinearLayout.LayoutParams(MATCH, d(50))
        lp.topMargin = d(20)
        box.addView(bigButton(tr("Choose PDF", "Выбрать PDF")) { pick() }, lp)
        root.addView(box, LinearLayout.LayoutParams(MATCH, 0, 1f))
    }

    private fun updateCount() {
        val sel = pages.count { it.sel }
        val s = pages.size.toString() + tr(" pages", " стр.")
        countTv?.text = if (sel > 0) s + " · " + sel + " ✓" else s
        countTv?.visibility = View.VISIBLE
    }

    private fun refresh() {
        adapter?.notifyDataSetChanged()
        updateCount()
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
            inkBuilder()
                .setTitle(tr("Delete pages", "Удалить страницы"))
                .setMessage(tr("Delete " + s.size + " selected page(s)? You can undo this.", "Удалить выбранные страницы: " + s.size + "? Это можно отменить."))
                .setPositiveButton(tr("Delete", "Удалить")) { _, _ -> doDelete(s) }
                .setNegativeButton(tr("Cancel", "Отмена"), null)
                .inkShow()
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
        val ub = undoBanner ?: return
        ub.text = msg + "   ·   " + tr("Tap to undo", "Нажми, чтобы отменить")
        ub.visibility = View.VISIBLE
        val old = hideUndo
        if (old != null) ui.removeCallbacks(old)
        val r = Runnable { ub.visibility = View.GONE }
        hideUndo = r
        ui.postDelayed(r, 6000L)
    }

    private fun hideUndoBanner() {
        val old = hideUndo
        if (old != null) ui.removeCallbacks(old)
        undoBanner?.visibility = View.GONE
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
        toast(tr("Copied ✓", "Скопировано ✓"))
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
            adapter?.notifyDataSetChanged()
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

    private fun showBusy(msg: String) {
        busy?.dismiss()
        busy = inkBuilder().setMessage(msg).setCancelable(false).create()
        busy?.show()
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
                busy?.dismiss()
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
        val et = EditText(this)
        et.hint = tr("For example: CONFIDENTIAL", "Например: КОПИЯ")
        et.setSingleLine(true)
        val box = LinearLayout(this)
        box.setPadding(d(22), d(8), d(22), 0)
        box.addView(et, LinearLayout.LayoutParams(MATCH, WRAP))
        inkBuilder()
            .setTitle(tr("Watermark text", "Текст водяного знака"))
            .setView(box)
            .setPositiveButton(tr("Apply", "Применить")) { _, _ ->
                val txt = et.text.toString().trim()
                if (txt.isEmpty()) {
                    toast(tr("Please type a word", "Напиши слово"))
                    askWatermark()
                } else {
                    runExport(pages.toList(), wmOverlay(txt))
                }
            }
            .setNegativeButton(tr("Cancel", "Отмена")) { _, _ -> finish() }
            .setCancelable(false)
            .inkShow()
    }

    private fun askNumbers() {
        val items = arrayOf(
            tr("1, 2, 3  (bottom center)", "1, 2, 3  (внизу по центру)"),
            tr("1 / 10  (bottom center)", "1 / 10  (внизу по центру)"),
            tr("1, 2, 3  (bottom right)", "1, 2, 3  (внизу справа)"),
            tr("1 / 10  (bottom right)", "1 / 10  (внизу справа)")
        )
        var chosen = 0
        inkBuilder()
            .setTitle(tr("Page numbers", "Номера страниц"))
            .setSingleChoiceItems(items, 0) { _, w -> chosen = w }
            .setPositiveButton(tr("Apply", "Применить")) { _, _ -> runExport(pages.toList(), numOverlay(chosen)) }
            .setNegativeButton(tr("Cancel", "Отмена")) { _, _ -> finish() }
            .setCancelable(false)
            .inkShow()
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
                    busy?.dismiss()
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
                busy?.dismiss()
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
        showBusy(tr("Making your PDF...", "Создаю PDF..."))
        val out = File(cacheDir, "inkwave_out.pdf")
        outPdf = out
        val snap = refs.map { PageRef(it.doc, it.idx, it.rot, false) }
        exec.execute {
            var ok = false
            if (overlay == null && (tool == 0 || tool == 1 || tool == 2 || tool == 3 || tool == 15)) {
                ok = try {
                    buildPdfKeep(snap, out) { n ->
                        runOnUiThread { busy?.setMessage(tr("Page ", "Страница ") + n + " / " + snap.size) }
                    }
                } catch (e: Throwable) {
                    false
                }
            }
            if (!ok) {
                ok = buildPdf(snap, overlay, out) { n ->
                    runOnUiThread { busy?.setMessage(tr("Page ", "Страница ") + n + " / " + snap.size) }
                }
            }
            runOnUiThread {
                busy?.dismiss()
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
                busy?.dismiss()
                if (!ok) {
                    toast(tr("Could not save", "Не получилось сохранить"))
                } else {
                    InkNotify.event(this, "pdf", tr("PDF saved", "PDF сохранён"), tr("Your PDF file was saved.", "Ваш PDF файл сохранён."))
                    inkBuilder()
                        .setMessage(tr("Your PDF is saved ✓", "PDF сохранён ✓"))
                        .setPositiveButton(tr("Open", "Открыть")) { _, _ ->
                            try {
                                val v = Intent(Intent.ACTION_VIEW)
                                v.setDataAndType(u, "application/pdf")
                                v.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                startActivity(v)
                            } catch (e: Exception) {
                                toast(tr("No PDF viewer found", "Нет приложения для PDF"))
                            }
                        }
                        .setNeutralButton(tr("Print", "Печать")) { _, _ ->
                            try {
                                InkWavePrinter.printPdf(this, u, "InkWave")
                            } catch (e: Exception) {
                                toast(tr("Could not start printing", "Не удалось запустить печать"))
                            }
                        }
                        .setNegativeButton(tr("Close", "Закрыть"), null)
                        .inkShow()
                }
            }
        }.start()
    }

    private fun exportImages(tree: Uri) {
        showBusy(tr("Making pictures...", "Создаю картинки..."))
        val snap = pages.toList()
        exec.execute {
            var okCount = 0
            try {
                val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                for ((n, pr) in snap.withIndex()) {
                    val bmp = renderScaled(pr.doc, pr.idx, dpiScale(150f), PdfRenderer.Page.RENDER_MODE_FOR_PRINT) ?: continue
                    val name = "InkWave_" + stamp + "_" + (n + 1).toString().padStart(3, '0') + ".jpg"
                    val u = DocumentsContract.createDocument(contentResolver, parent, "image/jpeg", name)
                    if (u != null) {
                        contentResolver.openOutputStream(u)?.use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                        okCount++
                    }
                    bmp.recycle()
                    val done = n + 1
                    runOnUiThread { busy?.setMessage(tr("Picture ", "Картинка ") + done + " / " + snap.size) }
                }
            } catch (e: Exception) {
            }
            runOnUiThread {
                busy?.dismiss()
                val msg = if (okCount > 0) tr("Saved " + okCount + " pictures ✓", "Сохранено картинок: " + okCount + " ✓") else tr("Could not save the pictures", "Не получилось сохранить картинки")
                inkBuilder()
                    .setMessage(msg)
                    .setPositiveButton(tr("Close", "Закрыть")) { _, _ -> finish() }
                    .setCancelable(false)
                    .inkShow()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        busy?.dismiss()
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
