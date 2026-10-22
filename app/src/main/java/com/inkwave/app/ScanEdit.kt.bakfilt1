package com.inkwave.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class ScanEditActivity : Activity() {
    private val exec = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())
    private var idx = 0
    private var token = 0
    private var img: ImageView? = null
    private var nameTv: TextView? = null
    private var counter: TextView? = null
    private var editLayer: LinearLayout? = null
    private var cropLayer: LinearLayout? = null
    private var cropView: CropView? = null
    private val thumbViews = ArrayList<ImageView>()
    private val thumbFrames = ArrayList<FrameLayout>()
    private var busy: AlertDialog? = null
    private var scanName = ""
    private var lastBmp: Bitmap? = null
    private var pressing = false
    private var undoBanner: TextView? = null
    private var hideUndo: Runnable? = null
    private var lastDeleted: ScanPage? = null
    private var lastDelIdx = 0
    private val dens get() = resources.displayMetrics.density

    private fun d(v: Int): Int = (v * dens).toInt()

    private fun toast(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    }

    private fun page(): ScanPage = ScanSession.pages[idx]

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (ScanSession.pages.isEmpty()) {
            finish()
            return
        }
        window.statusBarColor = Color.rgb(42, 27, 110)
        window.navigationBarColor = INDIGO
        scanName = tr("Scan ", "Скан ") + SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val root = FrameLayout(this)
        root.setBackgroundColor(INDIGO)

        val el = LinearLayout(this)
        el.orientation = LinearLayout.VERTICAL
        editLayer = el

        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        top.setPadding(d(14), d(12), d(14), d(8))
        top.setBackgroundColor(Color.rgb(42, 27, 110))
        top.addView(roundBtn("‹") { finish() }, LinearLayout.LayoutParams(d(42), d(42)))
        val nt = TextView(this)
        nt.text = scanName + "  ✎"
        nt.setTextColor(Color.WHITE)
        nt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        nt.setPadding(d(12), 0, 0, 0)
        nt.maxLines = 1
        nt.setOnClickListener { rename() }
        nameTv = nt
        top.addView(nt, LinearLayout.LayoutParams(0, WRAP, 1f))
        el.addView(top, LinearLayout.LayoutParams(MATCH, WRAP))

        val iv = ImageView(this)
        iv.scaleType = ImageView.ScaleType.FIT_CENTER
        iv.setBackgroundColor(Color.rgb(12, 11, 34))
        iv.setPadding(d(10), d(10), d(10), d(10))
        img = iv
        val imgBox = FrameLayout(this)
        imgBox.addView(iv, FrameLayout.LayoutParams(MATCH, MATCH))
        val del = roundBtn("🗑") { deletePage() }
        imgBox.addView(del, FrameLayout.LayoutParams(d(42), d(42), Gravity.TOP or Gravity.START).also { it.setMargins(d(12), d(12), 0, 0) })
        val ub = TextView(this)
        ub.setTextColor(INDIGO)
        ub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        ub.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        ub.gravity = Gravity.CENTER
        ub.setPadding(d(16), d(10), d(16), d(10))
        val ubg = GradientDrawable()
        ubg.setColor(SAFFRON)
        ubg.cornerRadius = d(14).toFloat()
        ub.background = ubg
        ub.visibility = View.GONE
        ub.setOnClickListener { undoDelete() }
        undoBanner = ub
        val ubp = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        ubp.bottomMargin = d(14)
        imgBox.addView(ub, ubp)
        el.addView(imgBox, LinearLayout.LayoutParams(MATCH, 0, 1f))

        val nav = LinearLayout(this)
        nav.orientation = LinearLayout.HORIZONTAL
        nav.gravity = Gravity.CENTER
        nav.setPadding(0, d(8), 0, d(6))
        nav.addView(chip("◀") { go(-1) }, LinearLayout.LayoutParams(d(46), d(38)))
        val ct = TextView(this)
        ct.setTextColor(Color.WHITE)
        ct.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        ct.gravity = Gravity.CENTER
        counter = ct
        nav.addView(ct, LinearLayout.LayoutParams(d(64), WRAP))
        nav.addView(chip("▶") { go(1) }, LinearLayout.LayoutParams(d(46), d(38)))
        val cmp = chip(tr("Compare", "Сравнить")) {}
        cmp.setOnTouchListener { _, e ->
            if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                showOriginal(true)
            } else if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
                showOriginal(false)
            }
            true
        }
        val cl = LinearLayout.LayoutParams(WRAP, d(38))
        cl.leftMargin = d(18)
        nav.addView(cmp, cl)
        el.addView(nav, LinearLayout.LayoutParams(MATCH, WRAP))

        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        val fr = LinearLayout(this)
        fr.orientation = LinearLayout.HORIZONTAL
        fr.setPadding(d(10), d(4), d(10), d(4))
        val fn = if (tr("a", "b") == "a") FILTERS_EN else FILTERS_RU
        for (i in 0 until fn.size) {
            val col = LinearLayout(this)
            col.orientation = LinearLayout.VERTICAL
            col.gravity = Gravity.CENTER_HORIZONTAL
            val frame = FrameLayout(this)
            frame.setPadding(d(3), d(3), d(3), d(3))
            val tv = ImageView(this)
            tv.scaleType = ImageView.ScaleType.CENTER_CROP
            tv.setBackgroundColor(Color.rgb(34, 30, 92))
            frame.addView(tv, FrameLayout.LayoutParams(d(62), d(80)))
            frame.setOnClickListener { pickFilter(i) }
            thumbViews.add(tv)
            thumbFrames.add(frame)
            col.addView(frame)
            val lb = TextView(this)
            lb.text = fn[i]
            lb.setTextColor(Color.argb(220, 255, 255, 255))
            lb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            lb.gravity = Gravity.CENTER
            col.addView(lb, LinearLayout.LayoutParams(d(68), WRAP))
            val lp = LinearLayout.LayoutParams(WRAP, WRAP)
            lp.rightMargin = d(6)
            fr.addView(col, lp)
        }
        hs.addView(fr)
        el.addView(hs, LinearLayout.LayoutParams(MATCH, WRAP))

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.VERTICAL
        bar.setPadding(d(12), d(8), d(12), d(12))
        bar.setBackgroundColor(Color.rgb(28, 25, 76))
        val hs2 = HorizontalScrollView(this)
        hs2.isHorizontalScrollBarEnabled = false
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        val names = arrayOf(tr("Retake", "Переснять"), tr("Left", "Влево"), tr("Right", "Вправо"), tr("Crop", "Рамка"), tr("+ Page", "+ Страница"), tr("Copy page", "Копия"), tr("◀ Move", "◀ Сдвинуть"), tr("Move ▶", "Сдвинуть ▶"), tr("Sign ✍", "Подпись ✍"), tr("Markup ✏", "Пометки ✏"), tr("Read text", "Читать текст"))
        val acts = arrayOf<() -> Unit>({ retake() }, { rotate(-90) }, { rotate(90) }, { openCrop() }, { addPage() }, { duplicatePage() }, { movePage(-1) }, { movePage(1) }, { signMenu() }, { openMarkup() }, { readText() })
        for (i in 0 until names.size) {
            val lp = LinearLayout.LayoutParams(WRAP, d(40))
            lp.rightMargin = d(8)
            row.addView(chip(names[i], acts[i]), lp)
        }
        hs2.addView(row)
        bar.addView(hs2, LinearLayout.LayoutParams(MATCH, WRAP))
        val saveBtn = TextView(this)
        saveBtn.text = tr("Save scan ✓", "Сохранить скан ✓")
        saveBtn.setTextColor(INDIGO)
        saveBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        saveBtn.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        saveBtn.gravity = Gravity.CENTER
        val sg = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(CORAL, SAFFRON))
        sg.cornerRadius = d(16).toFloat()
        saveBtn.background = sg
        saveBtn.setOnClickListener { save() }
        val sp = LinearLayout.LayoutParams(MATCH, d(50))
        sp.topMargin = d(10)
        bar.addView(saveBtn, sp)
        el.addView(bar, LinearLayout.LayoutParams(MATCH, WRAP))
        root.addView(el, FrameLayout.LayoutParams(MATCH, MATCH))

        val cr = LinearLayout(this)
        cr.orientation = LinearLayout.VERTICAL
        cr.setBackgroundColor(INDIGO)
        cr.visibility = View.GONE
        cropLayer = cr
        val ctop = TextView(this)
        ctop.text = tr("Drag the corners", "Перетащи углы")
        ctop.setTextColor(Color.WHITE)
        ctop.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        ctop.gravity = Gravity.CENTER
        ctop.setPadding(0, d(22), 0, d(12))
        ctop.setBackgroundColor(Color.rgb(42, 27, 110))
        cr.addView(ctop, LinearLayout.LayoutParams(MATCH, WRAP))
        val cv = CropView(this)
        cropView = cv
        cr.addView(cv, LinearLayout.LayoutParams(MATCH, 0, 1f))
        val cb = LinearLayout(this)
        cb.orientation = LinearLayout.HORIZONTAL
        cb.gravity = Gravity.CENTER
        cb.setPadding(d(12), d(10), d(12), d(14))
        cb.setBackgroundColor(Color.rgb(28, 25, 76))
        val cnames = arrayOf(tr("Cancel", "Отмена"), tr("Auto", "Авто"), tr("All", "Всё"), tr("Apply ✓", "Готово ✓"))
        val cacts = arrayOf<() -> Unit>({ closeCrop() }, { cropAuto() }, { cropAll() }, { applyCrop() })
        for (i in 0 until 4) {
            val lp = LinearLayout.LayoutParams(0, d(44), 1f)
            lp.setMargins(d(4), 0, d(4), 0)
            cb.addView(chip(cnames[i], cacts[i]), lp)
        }
        cr.addView(cb, LinearLayout.LayoutParams(MATCH, WRAP))
        root.addView(cr, FrameLayout.LayoutParams(MATCH, MATCH))
        setContentView(root)
        updateCounter()
        render(true)
    }

    private fun roundBtn(text: String, f: () -> Unit): TextView {
        val t = TextView(this)
        t.text = text
        t.setTextColor(Color.WHITE)
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
        t.gravity = Gravity.CENTER
        val g = GradientDrawable()
        g.shape = GradientDrawable.OVAL
        g.setColor(Color.argb(90, 20, 18, 58))
        t.background = g
        t.setOnClickListener { f() }
        return t
    }

    private fun chip(text: String, f: () -> Unit): TextView {
        val t = TextView(this)
        t.text = text
        t.setTextColor(Color.WHITE)
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        t.gravity = Gravity.CENTER
        t.setPadding(d(14), 0, d(14), 0)
        val g = GradientDrawable()
        g.setColor(Color.rgb(48, 43, 118))
        g.cornerRadius = d(14).toFloat()
        g.setStroke(d(1), Color.argb(50, 255, 255, 255))
        t.background = g
        t.setOnClickListener { f() }
        return t
    }

    private fun updateCounter() {
        counter?.text = (idx + 1).toString() + " / " + ScanSession.pages.size
    }

    private fun updateSelection() {
        val f = page().filter
        for (i in 0 until thumbFrames.size) {
            val g = GradientDrawable()
            g.cornerRadius = d(10).toFloat()
            if (i == f) g.setStroke(d(3), AQUA)
            thumbFrames[i].background = g
        }
    }

    private fun go(dir: Int) {
        val n = idx + dir
        if (n < 0 || n >= ScanSession.pages.size) return
        idx = n
        updateCounter()
        render(true)
    }

    private fun pickFilter(i: Int) {
        page().filter = i
        updateSelection()
        render(false)
    }

    private fun rotate(deg: Int) {
        val p = page()
        p.rot = ((p.rot + deg) % 360 + 360) % 360
        clearSigs()
        render(true)
    }

    private fun render(withThumbs: Boolean) {
        val my = ++token
        val pg = page()
        val snap = pg.snap()
        val needAuto = pg.corners == null && !pg.auto
        exec.execute {
            if (needAuto) {
                val small = ScanImg.decode(snap.raw, 900)
                if (small != null) snap.corners = ScanImg.autoCorners(small)
            }
            val bmp = ScanImg.process(snap, 1500, true)
            var thumbs: Array<Bitmap>? = null
            if (withThumbs) {
                val base = ScanImg.process(snap, 170, false)
                if (base != null) {
                    try {
                        thumbs = Array(9) { ScanImg.applyFilter(base, it) }
                    } catch (e: Throwable) {
                        thumbs = null
                    }
                }
            }
            ui.post {
                if (my == token) {
                    if (needAuto && snap.corners != null && pg.corners == null) {
                        pg.corners = snap.corners
                        pg.auto = true
                    }
                    if (bmp != null) {
                        lastBmp = bmp
                        if (!pressing) img?.setImageBitmap(bmp)
                    }
                    val th = thumbs
                    if (th != null) {
                        for (i in 0 until 9) thumbViews[i].setImageBitmap(th[i])
                    }
                    updateSelection()
                }
            }
        }
    }

    private fun showOriginal(on: Boolean) {
        pressing = on
        if (on) {
            val pg = page()
            val snap = ScanPage(pg.raw, null, 0, pg.rot)
            exec.execute {
                val b = ScanImg.process(snap, 1500, false)
                ui.post {
                    if (pressing && b != null) img?.setImageBitmap(b)
                }
            }
        } else {
            val b = lastBmp
            if (b != null) img?.setImageBitmap(b)
        }
    }

    private fun deletePage() {
        if (ScanSession.pages.size <= 1) {
            AlertDialog.Builder(this)
                .setMessage(tr("This is the last page. Delete it and close the scan?", "Это последняя страница. Удалить её и закрыть скан?"))
                .setPositiveButton(tr("Delete", "Удалить")) { _, _ ->
                    ScanSession.pages.clear()
                    finish()
                }
                .setNegativeButton(tr("Cancel", "Отмена"), null)
                .show()
            return
        }
        lastDeleted = ScanSession.pages.removeAt(idx)
        lastDelIdx = idx
        if (idx >= ScanSession.pages.size) idx = ScanSession.pages.size - 1
        updateCounter()
        render(true)
        showUndo(tr("Page deleted", "Страница удалена"))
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

    private fun undoDelete() {
        val pg = lastDeleted ?: return
        lastDeleted = null
        hideUndoBanner()
        val at = if (lastDelIdx > ScanSession.pages.size) ScanSession.pages.size else lastDelIdx
        ScanSession.pages.add(at, pg)
        idx = at
        updateCounter()
        render(true)
    }

    private fun duplicatePage() {
        val cp = page().snap()
        ScanSession.pages.add(idx + 1, cp)
        idx += 1
        updateCounter()
        render(true)
        toast(tr("Page copied ✓", "Страница скопирована ✓"))
    }

    private fun movePage(dir: Int) {
        val to = idx + dir
        if (to < 0 || to >= ScanSession.pages.size) return
        java.util.Collections.swap(ScanSession.pages, idx, to)
        idx = to
        updateCounter()
        render(true)
    }

    private var ocrSrc: Bitmap? = null
    private var ocrText = ""
    private var ocrLang = "eng"
    private var ocrBlock = false
    private var ocrDialog: AlertDialog? = null

    private fun readText() {
        val sn = page().snap()
        sn.sigs.clear()
        sn.marks.clear()
        showBusy(tr("Preparing the page...", "Готовлю страницу..."))
        exec.execute {
            val bmp = ScanImg.ocrBitmap(sn)
            runOnUiThread {
                busy?.dismiss()
                if (bmp == null) {
                    toast(tr("Could not prepare the page", "Не получилось подготовить страницу"))
                } else {
                    ocrSrc = bmp
                    runOcr("eng")
                }
            }
        }
    }

    private fun ocrNote(): String = tr("Check the text before you use it. Sharp, flat, well lit photos read best.", "Проверь текст перед использованием. Лучше всего читаются чёткие, ровные и хорошо освещённые фото.") + "\n\n"

    private fun runOcr(lang: String) {
        val src = ocrSrc ?: return
        showBusy(tr("Reading the text...", "Читаю текст..."))
        exec.execute {
            val txt = try {
                OcrKit.readText(this, src, lang, ocrBlock)
            } catch (e: Throwable) {
                ""
            }
            runOnUiThread {
                busy?.dismiss()
                if (txt.isBlank()) {
                    toast(tr("No text found. Try a sharper photo", "Текст не найден. Попробуй более чёткое фото"))
                } else {
                    ocrLang = lang
                    ocrText = txt
                    showOcrDialog()
                }
            }
        }
    }

    private fun langChip(text: String, on: Boolean, f: () -> Unit): TextView {
        val t = TextView(this)
        t.text = text
        t.gravity = Gravity.CENTER
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        t.setTextColor(if (on) INDIGO else Color.WHITE)
        val g = GradientDrawable()
        g.setColor(if (on) SAFFRON else Color.rgb(48, 43, 118))
        g.cornerRadius = d(14).toFloat()
        t.background = g
        t.setOnClickListener { f() }
        return t
    }

    private fun showOcrDialog() {
        val tv = TextView(this)
        tv.setTextIsSelectable(true)
        tv.setTextColor(Color.WHITE)
        tv.setPadding(d(22), d(12), d(22), d(12))
        tv.text = ocrNote() + ocrText
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(d(22), d(12), d(22), 0)
        val eng = langChip("English", ocrLang == "eng") { runOcr("eng") }
        val rus = langChip("Русский", ocrLang == "rus") { runOcr("rus") }
        val tab = langChip(tr("Table", "Таблица"), ocrBlock) {
            ocrBlock = !ocrBlock
            runOcr(ocrLang)
        }
        val lp1 = LinearLayout.LayoutParams(0, d(38), 1f)
        lp1.setMargins(0, 0, d(4), 0)
        val lp2 = LinearLayout.LayoutParams(0, d(38), 1f)
        lp2.setMargins(d(4), 0, d(4), 0)
        val lp3 = LinearLayout.LayoutParams(0, d(38), 1f)
        lp3.setMargins(d(4), 0, 0, 0)
        row.addView(eng, lp1)
        row.addView(rus, lp2)
        row.addView(tab, lp3)
        val sv = android.widget.ScrollView(this)
        sv.addView(tv)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
        col.addView(sv, LinearLayout.LayoutParams(MATCH, WRAP))
        ocrDialog?.dismiss()
        ocrDialog = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(tr("Text from the page", "Текст со страницы"))
            .setView(col)
            .setPositiveButton(tr("Copy", "Копировать")) { _, _ -> copyOcr() }
            .setNeutralButton(tr("Share", "Поделиться")) { _, _ -> shareOcr() }
            .setNegativeButton(tr("Close", "Закрыть"), null)
            .show()
    }

    private fun copyOcr() {
        val cm = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("InkWave", ocrText))
        toast(tr("Copied ✓", "Скопировано ✓"))
    }

    private fun shareOcr() {
        val i = Intent(Intent.ACTION_SEND)
        i.type = "text/plain"
        i.putExtra(Intent.EXTRA_TEXT, ocrText)
        startActivity(Intent.createChooser(i, tr("Share text", "Поделиться текстом")))
    }

    private fun openMarkup() {
        val pg = page()
        val sn = pg.snap()
        sn.marks.clear()
        showBusy(tr("Preparing the page...", "Готовлю страницу..."))
        exec.execute {
            var ok = false
            try {
                val bmp = ScanImg.process(sn, 1500, true)
                if (bmp != null) {
                    FileOutputStream(File(cacheDir, "markup_page.jpg")).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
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
                    MarkKit.initial = ArrayList(pg.marks)
                    MarkKit.result = null
                    val mi = Intent(this, MarkupActivity::class.java)
                    mi.putExtra("page", File(cacheDir, "markup_page.jpg").absolutePath)
                    startActivityForResult(mi, 71)
                }
            }
        }
    }

    private fun retake() {
        val i = Intent(this, CameraActivity::class.java)
        i.putExtra("replace", idx)
        i.putExtra("fromEdit", true)
        i.putExtra("mode", 0)
        startActivityForResult(i, 41)
    }

    private fun addPage() {
        val i = Intent(this, CameraActivity::class.java)
        i.putExtra("fromEdit", true)
        i.putExtra("mode", 1)
        startActivityForResult(i, 42)
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (res != RESULT_OK) return
        if (req == 61) {
            val sf = pendingSig
            if (sf != null && data != null) {
                page().sigs.add(SigPlace(sf, data.getFloatExtra("cx", 0.5f), data.getFloatExtra("cy", 0.75f), data.getFloatExtra("w", 0.35f), data.getFloatExtra("rot", 0f)))
                render(false)
            }
            return
        }
        if (req == 71) {
            val got = MarkKit.result
            if (got != null) {
                page().marks.clear()
                page().marks.addAll(got)
                MarkKit.result = null
                render(false)
            }
            return
        }
        if (req == 42) idx = ScanSession.pages.size - 1
        if (req == 41 || req == 42) {
            updateCounter()
            render(true)
        }
    }

    private fun openCrop() {
        val pg = page()
        editLayer?.visibility = View.GONE
        cropLayer?.visibility = View.VISIBLE
        val cv = cropView ?: return
        cv.bmp = null
        exec.execute {
            val b = ScanImg.decode(pg.raw, 1400)
            val c = pg.corners
            val cc = c?.copyOf() ?: (if (b != null) ScanImg.autoCorners(b) else floatArrayOf(0.04f, 0.04f, 0.96f, 0.04f, 0.96f, 0.96f, 0.04f, 0.96f))
            ui.post {
                cv.corners = cc
                cv.bmp = b
            }
        }
    }

    private fun closeCrop() {
        cropLayer?.visibility = View.GONE
        editLayer?.visibility = View.VISIBLE
    }

    private fun cropAuto() {
        val cv = cropView ?: return
        val b = cv.bmp ?: return
        exec.execute {
            val c = ScanImg.autoCorners(b)
            ui.post { cv.corners = c }
        }
    }

    private fun cropAll() {
        cropView?.corners = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)
    }

    private fun applyCrop() {
        val cv = cropView ?: return
        val p = page()
        p.corners = cv.corners.copyOf()
        p.auto = true
        clearSigs()
        closeCrop()
        render(true)
    }

    private var pendingSig: File? = null

    private fun clearSigs() {
        val p = page()
        if (p.sigs.isNotEmpty() || p.marks.isNotEmpty()) {
            p.sigs.clear()
            p.marks.clear()
            toast(tr("Signature and markup removed because the page changed. Sign and mark last", "Подпись и пометки убраны, потому что страница изменилась. Подписывай и рисуй в конце"))
        }
    }

    private fun signMenu() {
        val p = page()
        if (p.sigs.isEmpty()) {
            chooseSig()
            return
        }
        AlertDialog.Builder(this)
            .setItems(arrayOf(tr("Add another signature", "Добавить ещё подпись"), tr("Remove signatures", "Убрать подписи"))) { _, w ->
                if (w == 0) {
                    chooseSig()
                } else {
                    p.sigs.clear()
                    render(false)
                }
            }
            .show()
    }

    private fun chooseSig() {
        SigKit.pick(this) { f -> startPlace(f) }
    }

    private fun startPlace(f: File) {
        pendingSig = f
        showBusy(tr("Preparing...", "Готовлю..."))
        val pg = page()
        val snap = ScanPage(pg.raw, pg.corners?.copyOf(), pg.filter, pg.rot)
        exec.execute {
            var ok = false
            try {
                val b = ScanImg.process(snap, 1400, true)
                if (b != null) {
                    FileOutputStream(File(cacheDir, "sign_page.jpg")).use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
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

    private fun rename() {
        val et = EditText(this)
        et.setText(scanName)
        et.setSingleLine(true)
        val box = LinearLayout(this)
        box.setPadding(d(22), d(8), d(22), 0)
        box.addView(et, LinearLayout.LayoutParams(MATCH, WRAP))
        AlertDialog.Builder(this)
            .setTitle(tr("Name of the scan", "Название скана"))
            .setView(box)
            .setPositiveButton("OK") { _, _ ->
                val n = et.text.toString().trim().replace("\n", " ")
                if (n.isNotEmpty()) {
                    scanName = n
                    nameTv?.text = scanName + "  ✎"
                }
            }
            .setNegativeButton(tr("Cancel", "Отмена"), null)
            .show()
    }

    private fun showBusy(msg: String) {
        busy?.dismiss()
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER_HORIZONTAL
        col.setPadding(d(24), d(20), d(24), d(8))
        col.addView(ScanBeamView(this), LinearLayout.LayoutParams(d(150), d(190)))
        val tv = TextView(this)
        tv.text = msg
        tv.setTextColor(Color.WHITE)
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        tv.gravity = Gravity.CENTER
        tv.setPadding(0, d(14), 0, d(10))
        col.addView(tv, LinearLayout.LayoutParams(WRAP, WRAP))
        busy = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setView(col).setCancelable(false).create()
        busy?.show()
    }

    private fun save() {
        showBusy(tr("Saving your scan...", "Сохраняю скан..."))
        val snap = ScanSession.pages.map { it.snap() }
        val id = "s" + System.currentTimeMillis()
        val name = scanName
        val idm = ScanSession.idMode
        exec.execute {
            var ok = true
            try {
                val dir = File(ScanImg.scansDir(this), id)
                dir.mkdirs()
                val outs = ArrayList<Bitmap>()
                for (p in snap) {
                    val b = ScanImg.process(p, 2000, true)
                    if (b != null) outs.add(b)
                }
                if (outs.isEmpty()) throw Exception("no pages")
                val finals: List<Bitmap> = if (idm) listOf(ScanImg.composeId(outs)) else outs
                for ((i, b) in finals.withIndex()) {
                    FileOutputStream(File(dir, "p" + i + ".jpg")).use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                }
                val th = ScanImg.limit(finals[0], 260)
                FileOutputStream(File(dir, "thumb.jpg")).use { th.compress(Bitmap.CompressFormat.JPEG, 80, it) }
                if (!ScanImg.makePdf(finals, File(dir, "scan.pdf"))) throw Exception("pdf")
                File(dir, "meta.txt").writeText(name + "\n" + System.currentTimeMillis() + "\n" + finals.size + "\n")
            } catch (e: Throwable) {
                ok = false
            }
            runOnUiThread {
                busy?.dismiss()
                if (!ok) {
                    toast(tr("Could not save the scan", "Не получилось сохранить скан"))
                } else {
                    AlertDialog.Builder(this)
                        .setMessage(tr("Your scan is saved ✓", "Скан сохранён ✓"))
                        .setPositiveButton(tr("My scans", "Мои сканы")) { _, _ ->
                            ScanSession.reset()
                            startActivity(Intent(this, LibraryActivity::class.java))
                            finish()
                        }
                        .setNegativeButton(tr("Close", "Закрыть")) { _, _ ->
                            ScanSession.reset()
                            finish()
                        }
                        .setCancelable(false)
                        .show()
                }
            }
        }
    }

    override fun onBackPressed() {
        val cl = cropLayer
        if (cl != null && cl.visibility == View.VISIBLE) closeCrop() else super.onBackPressed()
    }

    override fun onDestroy() {
        super.onDestroy()
        busy?.dismiss()
        exec.shutdown()
    }
}
