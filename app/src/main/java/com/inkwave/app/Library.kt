package com.inkwave.app

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.LruCache
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ScanItem(val id: String, var name: String, val created: Long, val pages: Int)

class LibraryActivity : Activity() {
    private val items = ArrayList<ScanItem>()
    private val shown = ArrayList<ScanItem>()
    private val thumbs = LruCache<String, Bitmap>(40)
    private var adapter: LAdapter? = null
    private var emptyTv: TextView? = null
    private var countTv: TextView? = null
    private var query = ""
    private var saveItem: ScanItem? = null
    private val favs = HashSet<String>()
    private val folderOf = HashMap<String, String>()
    private val folders = ArrayList<String>()
    private var showFav = false
    private var curFolder: String? = null
    private var chipRow: LinearLayout? = null
    private val dens get() = resources.displayMetrics.density

    private fun d(v: Int): Int = (v * dens).toInt()

    private fun toast(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    }

    inner class LAdapter : BaseAdapter() {
        override fun getCount(): Int = shown.size
        override fun getItem(i: Int): Any = shown[i]
        override fun getItemId(i: Int): Long = i.toLong()
        override fun getView(i: Int, cv: View?, parent: ViewGroup?): View {
            val si = shown[i]
            val row = LinearLayout(this@LibraryActivity)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(d(12), d(12), d(12), d(12))
            val bg = GradientDrawable()
            bg.setColor(Color.rgb(34, 30, 92))
            bg.cornerRadius = d(18).toFloat()
            row.background = bg
            val iv = ImageView(this@LibraryActivity)
            iv.scaleType = ImageView.ScaleType.CENTER_CROP
            iv.setBackgroundColor(Color.rgb(20, 18, 58))
            val tb = thumb(si)
            if (tb != null) iv.setImageBitmap(tb)
            row.addView(iv, LinearLayout.LayoutParams(d(62), d(84)))
            val col = LinearLayout(this@LibraryActivity)
            col.orientation = LinearLayout.VERTICAL
            col.setPadding(d(14), 0, 0, 0)
            val n = TextView(this@LibraryActivity)
            n.text = (if (favs.contains(si.id)) "★ " else "") + si.name
            n.setTextColor(Color.WHITE)
            n.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            n.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            n.maxLines = 2
            col.addView(n)
            val s = TextView(this@LibraryActivity)
            s.text = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(si.created)) + "  ·  " + si.pages + tr(" pages", " стр.") + (if (folderOf[si.id] != null) "  ·  📁 " + folderOf[si.id] else "")
            s.setTextColor(Color.argb(180, 255, 255, 255))
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            col.addView(s)
            row.addView(col, LinearLayout.LayoutParams(0, WRAP, 1f))
            val more = TextView(this@LibraryActivity)
            more.text = "⋮"
            more.setTextColor(Color.WHITE)
            more.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            more.gravity = Gravity.CENTER
            more.contentDescription = tr("Document actions", "Действия с документом")
            more.setOnClickListener { actions(si) }
            val print = TextView(this@LibraryActivity)
            print.text = "🖨"
            print.setTextColor(Color.WHITE)
            print.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            print.gravity = Gravity.CENTER
            print.contentDescription = tr("Print document", "Распечатать документ")
            print.setOnClickListener { printPdf(si) }
            row.addView(print, LinearLayout.LayoutParams(d(40), d(48)))
            row.addView(more, LinearLayout.LayoutParams(d(36), d(48)))
            val wrap = LinearLayout(this@LibraryActivity)
            wrap.setPadding(d(14), d(5), d(14), d(5))
            wrap.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
            row.setOnClickListener { actions(shown[i]) }
            return wrap
        }
    }

    private fun thumb(si: ScanItem): Bitmap? {
        val c = thumbs.get(si.id)
        if (c != null) return c
        return try {
            val b = BitmapFactory.decodeFile(File(File(ScanImg.scansDir(this), si.id), "thumb.jpg").absolutePath)
            if (b != null) thumbs.put(si.id, b)
            b
        } catch (e: Throwable) {
            null
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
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
        back.setOnClickListener { finish() }
        top.addView(back, LinearLayout.LayoutParams(d(42), d(42)))
        val tt = TextView(this)
        tt.text = tr("My scans", "Мои сканы")
        tt.setTextColor(Color.WHITE)
        tt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
        tt.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        tt.setPadding(d(12), 0, 0, 0)
        top.addView(tt, LinearLayout.LayoutParams(0, WRAP, 1f))
        val ct = TextView(this)
        ct.setTextColor(Color.argb(190, 255, 255, 255))
        ct.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        countTv = ct
        top.addView(ct)
        root.addView(top, LinearLayout.LayoutParams(MATCH, WRAP))

        val sb = LinearLayout(this)
        sb.orientation = LinearLayout.HORIZONTAL
        sb.gravity = Gravity.CENTER_VERTICAL
        val sbg = GradientDrawable()
        sbg.setColor(Color.rgb(34, 30, 92))
        sbg.cornerRadius = d(16).toFloat()
        sbg.setStroke(d(1), Color.argb(46, 255, 255, 255))
        sb.background = sbg
        sb.setPadding(d(14), d(2), d(14), d(2))
        val et = EditText(this)
        et.background = null
        et.hint = tr("Search scans", "Поиск по сканам")
        et.setHintTextColor(Color.argb(165, 255, 255, 255))
        et.setTextColor(Color.WHITE)
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        et.setSingleLine(true)
        et.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b2: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                query = (s?.toString() ?: "").trim().lowercase()
                applyFilter()
            }
        })
        sb.addView(et, LinearLayout.LayoutParams(MATCH, WRAP))
        val sbp = LinearLayout.LayoutParams(MATCH, WRAP)
        sbp.setMargins(d(14), d(12), d(14), d(6))
        root.addView(sb, sbp)

        val chipScroll = HorizontalScrollView(this)
        chipScroll.isHorizontalScrollBarEnabled = false
        val cr = LinearLayout(this)
        cr.orientation = LinearLayout.HORIZONTAL
        chipRow = cr
        chipScroll.addView(cr)
        val csp = LinearLayout.LayoutParams(MATCH, WRAP)
        csp.setMargins(d(14), d(4), d(14), d(6))
        root.addView(chipScroll, csp)

        val lv = ListView(this)
        lv.divider = null
        lv.setBackgroundColor(INDIGO)
        val ad = LAdapter()
        adapter = ad
        lv.adapter = ad
        val ev = TextView(this)
        ev.text = tr("No scans yet. Tap Scan documents on the home screen", "Сканов пока нет. Нажми «Сканировать» на главном экране")
        ev.setTextColor(Color.argb(200, 255, 255, 255))
        ev.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        ev.gravity = Gravity.CENTER
        ev.setPadding(d(30), d(40), d(30), 0)
        emptyTv = ev
        root.addView(ev, LinearLayout.LayoutParams(MATCH, WRAP))
        root.addView(lv, LinearLayout.LayoutParams(MATCH, 0, 1f))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    private fun load() {
        loadLib()
        items.clear()
        val dirs = ScanImg.scansDir(this).listFiles()
        if (dirs != null) {
            for (dd in dirs) {
                try {
                    val meta = File(dd, "meta.txt")
                    if (dd.isDirectory && meta.exists()) {
                        val ls = meta.readLines()
                        val name = if (ls.isNotEmpty() && ls[0].isNotBlank()) ls[0] else dd.name
                        val created = if (ls.size > 1) (ls[1].trim().toLongOrNull() ?: 0L) else 0L
                        val pages = if (ls.size > 2) (ls[2].trim().toIntOrNull() ?: 1) else 1
                        items.add(ScanItem(dd.name, name, created, pages))
                    }
                } catch (e: Exception) {
                }
            }
        }
        items.sortByDescending { it.created }
        buildChips()
        applyFilter()
    }

    private fun applyFilter() {
        shown.clear()
        for (si in items) {
            if (query.isNotEmpty() && !si.name.lowercase().contains(query)) continue
            if (showFav && !favs.contains(si.id)) continue
            val cf = curFolder
            if (cf != null && folderOf[si.id] != cf) continue
            shown.add(si)
        }
        if (!showFav && curFolder == null) {
            shown.sortWith(compareByDescending<ScanItem> { favs.contains(it.id) }.thenByDescending { it.created })
        }
        adapter?.notifyDataSetChanged()
        countTv?.text = items.size.toString()
        val isEmpty = items.isEmpty()
        val emptyFolder = !isEmpty && shown.isEmpty()
        emptyTv?.text = if (isEmpty) tr("No scans yet. Tap Scan documents on the home screen", "Сканов пока нет. Нажми «Сканировать» на главном экране") else tr("Nothing here yet. Move scans here from the row menu", "Здесь пока пусто. Перенеси сюда сканы через меню строки")
        emptyTv?.visibility = if (isEmpty || emptyFolder) View.VISIBLE else View.GONE
    }

    private fun uriOf(si: ScanItem): Uri = Uri.parse("content://com.inkwave.app.scans/" + si.id + "/scan.pdf")

    private fun actions(si: ScanItem) {
        val favLabel = if (favs.contains(si.id)) tr("Remove from favorites", "Убрать из избранного") else tr("Add to favorites ★", "В избранное ★")
        val names = arrayOf(tr("Open", "Открыть"), tr("Print", "Печать"), tr("Share PDF", "Поделиться PDF"), tr("Share as pictures", "Поделиться картинками"), favLabel, tr("Move to folder...", "В папку..."), tr("Save a copy...", "Сохранить копию..."), tr("Searchable PDF...", "PDF с поиском..."), tr("Rename", "Переименовать"), tr("Delete", "Удалить"))
        AlertDialog.Builder(this)
            .setTitle(si.name)
            .setItems(names) { _, w ->
                when (w) {
                    0 -> openPdf(si)
                    1 -> printPdf(si)
                    2 -> sharePdf(si)
                    3 -> shareImages(si)
                    4 -> toggleFav(si)
                    5 -> moveToFolder(si)
                    6 -> saveCopy(si)
                    7 -> searchable(si)
                    8 -> rename(si)
                    9 -> confirmDelete(si)
                    else -> confirmDelete(si)
                }
            }
            .show()
    }

    private fun printPdf(si: ScanItem) {
        try {
            InkWavePrinter.printPdf(this, uriOf(si), si.name)
        } catch (e: Exception) {
            toast(tr("Could not start printing", "Не удалось запустить печать"))
        }
    }

    private fun openPdf(si: ScanItem) {
        try {
            val i = Intent(Intent.ACTION_VIEW)
            i.setDataAndType(uriOf(si), "application/pdf")
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(i)
        } catch (e: Exception) {
            toast(tr("No PDF viewer found", "Нет приложения для PDF"))
        }
    }

    private fun sharePdf(si: ScanItem) {
        try {
            val u = uriOf(si)
            val i = Intent(Intent.ACTION_SEND)
            i.type = "application/pdf"
            i.putExtra(Intent.EXTRA_STREAM, u)
            i.clipData = ClipData.newRawUri("", u)
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(i, tr("Share PDF", "Поделиться PDF")))
        } catch (e: Exception) {
            toast(tr("Could not share", "Не получилось поделиться"))
        }
    }

    private fun shareImages(si: ScanItem) {
        try {
            val dir = File(ScanImg.scansDir(this), si.id)
            val uris = ArrayList<Uri>()
            var n = 0
            while (File(dir, "p" + n + ".jpg").exists()) {
                uris.add(Uri.parse("content://com.inkwave.app.scans/" + si.id + "/p" + n + ".jpg"))
                n++
            }
            if (uris.isEmpty()) {
                toast(tr("No pictures found for this scan", "Для этого скана нет картинок"))
                return
            }
            val i = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE)
            i.type = "image/jpeg"
            val cd = ClipData.newRawUri("", uris[0])
            for (k in 1 until uris.size) cd.addItem(ClipData.Item(uris[k]))
            i.clipData = cd
            if (uris.size == 1) {
                i.putExtra(Intent.EXTRA_STREAM, uris[0])
            } else {
                i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            }
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(i, tr("Share pictures", "Поделиться картинками")))
        } catch (e: Exception) {
            toast(tr("Could not share", "Не получилось поделиться"))
        }
    }

    private fun libFile(): File = File(filesDir, "library.txt")

    private fun loadLib() {
        favs.clear()
        folderOf.clear()
        folders.clear()
        try {
            val f = libFile()
            if (f.exists()) {
                for (ln in f.readLines()) {
                    val a = ln.split("\t")
                    if (a.size >= 2 && a[0] == "F") {
                        if (!folders.contains(a[1])) folders.add(a[1])
                    } else if (a.size >= 2 && a[0] == "V") {
                        favs.add(a[1])
                    } else if (a.size >= 3 && a[0] == "S") {
                        folderOf[a[1]] = a[2]
                    }
                }
            }
        } catch (e: Exception) {
        }
    }

    private fun saveLib() {
        try {
            val sb = StringBuilder()
            for (fo in folders) sb.append("F\t").append(fo).append("\n")
            for (id in favs) sb.append("V\t").append(id).append("\n")
            for ((id, fo) in folderOf) sb.append("S\t").append(id).append("\t").append(fo).append("\n")
            libFile().writeText(sb.toString())
        } catch (e: Exception) {
        }
    }

    private fun chipView(text: String, on: Boolean, f: () -> Unit): TextView {
        val t = TextView(this)
        t.text = text
        t.setTextColor(if (on) INDIGO else Color.WHITE)
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        t.gravity = Gravity.CENTER
        t.setPadding(d(14), 0, d(14), 0)
        val g = GradientDrawable()
        if (on) {
            g.setColor(SAFFRON)
        } else {
            g.setColor(Color.rgb(48, 43, 118))
            g.setStroke(d(1), Color.argb(50, 255, 255, 255))
        }
        g.cornerRadius = d(14).toFloat()
        t.background = g
        t.setOnClickListener { f() }
        return t
    }

    private fun addChip(row: LinearLayout, v: TextView) {
        val lp = LinearLayout.LayoutParams(WRAP, d(36))
        lp.rightMargin = d(8)
        row.addView(v, lp)
    }

    private fun buildChips() {
        val row = chipRow ?: return
        row.removeAllViews()
        val cf0 = curFolder
        if (cf0 != null && !folders.contains(cf0)) curFolder = null
        addChip(row, chipView(tr("All", "Все"), !showFav && curFolder == null) {
            showFav = false
            curFolder = null
            buildChips()
            applyFilter()
        })
        addChip(row, chipView("★ " + tr("Favorites", "Избранное"), showFav) {
            showFav = true
            curFolder = null
            buildChips()
            applyFilter()
        })
        for (fo in folders) {
            val cv = chipView("📁 " + fo, !showFav && curFolder == fo) {
                showFav = false
                curFolder = fo
                buildChips()
                applyFilter()
            }
            cv.setOnLongClickListener {
                folderMenu(fo)
                true
            }
            addChip(row, cv)
        }
        addChip(row, chipView("+ " + tr("Folder", "Папка"), false) { askFolderName(null, null) })
    }

    private fun toggleFav(si: ScanItem) {
        if (favs.contains(si.id)) {
            favs.remove(si.id)
        } else {
            favs.add(si.id)
        }
        saveLib()
        applyFilter()
    }

    private fun moveToFolder(si: ScanItem) {
        val opts = ArrayList<String>()
        opts.add(tr("No folder", "Без папки"))
        for (fo in folders) opts.add("📁 " + fo)
        opts.add(tr("+ New folder...", "+ Новая папка..."))
        AlertDialog.Builder(this)
            .setTitle(tr("Move to folder", "Переместить в папку"))
            .setItems(opts.toTypedArray()) { _, w ->
                if (w == 0) {
                    folderOf.remove(si.id)
                    saveLib()
                    applyFilter()
                } else if (w <= folders.size) {
                    folderOf[si.id] = folders[w - 1]
                    saveLib()
                    applyFilter()
                } else {
                    askFolderName(null, si)
                }
            }
            .show()
    }

    private fun askFolderName(old: String?, move: ScanItem?) {
        val et = EditText(this)
        et.setSingleLine(true)
        et.hint = tr("Folder name", "Название папки")
        if (old != null) et.setText(old)
        val box = LinearLayout(this)
        box.setPadding(d(22), d(8), d(22), 0)
        box.addView(et, LinearLayout.LayoutParams(MATCH, WRAP))
        AlertDialog.Builder(this)
            .setTitle(if (old == null) tr("New folder", "Новая папка") else tr("Rename folder", "Переименовать папку"))
            .setView(box)
            .setPositiveButton("OK") { _, _ ->
                val nm = et.text.toString().replace("\t", " ").replace("\n", " ").trim()
                if (nm.isNotEmpty()) {
                    if (old == null) {
                        if (!folders.contains(nm)) folders.add(nm)
                        if (move != null) folderOf[move.id] = nm
                    } else if (nm != old && !folders.contains(nm)) {
                        val k = folders.indexOf(old)
                        if (k >= 0) {
                            folders[k] = nm
                            for (e in folderOf.keys.toList()) {
                                if (folderOf[e] == old) folderOf[e] = nm
                            }
                            if (curFolder == old) curFolder = nm
                        }
                    }
                    saveLib()
                    buildChips()
                    applyFilter()
                }
            }
            .setNegativeButton(tr("Cancel", "Отмена"), null)
            .show()
    }

    private fun folderMenu(fo: String) {
        AlertDialog.Builder(this)
            .setTitle(fo)
            .setItems(arrayOf(tr("Rename folder", "Переименовать папку"), tr("Delete folder", "Удалить папку"))) { _, w ->
                if (w == 0) {
                    askFolderName(fo, null)
                } else {
                    AlertDialog.Builder(this)
                        .setMessage(tr("Delete this folder? Your scans stay in My scans.", "Удалить папку? Сканы останутся в «Мои сканы»."))
                        .setPositiveButton(tr("Delete", "Удалить")) { _, _ ->
                            folders.remove(fo)
                            for (e in folderOf.keys.toList()) {
                                if (folderOf[e] == fo) folderOf.remove(e)
                            }
                            if (curFolder == fo) curFolder = null
                            saveLib()
                            buildChips()
                            applyFilter()
                        }
                        .setNegativeButton(tr("Cancel", "Отмена"), null)
                        .show()
                }
            }
            .show()
    }

    private fun saveCopy(si: ScanItem) {
        saveItem = si
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "application/pdf"
        i.putExtra(Intent.EXTRA_TITLE, si.name.replace(Regex("[^\\p{L}\\p{N} _.-]"), "_") + ".pdf")
        startActivityForResult(i, 51)
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req == 52 && res == RESULT_OK && data != null) {
            val su = data.data
            val sf = searchOut
            if (su != null && sf != null) saveSearchTo(su, sf)
            return
        }
        if (req == 51 && res == RESULT_OK && data != null) {
            val u = data.data
            val si = saveItem
            if (u != null && si != null) {
                Thread {
                    var ok = true
                    try {
                        val src = File(File(ScanImg.scansDir(this), si.id), "scan.pdf")
                        contentResolver.openOutputStream(u)?.use { o -> FileInputStream(src).use { i -> i.copyTo(o) } }
                    } catch (e: Exception) {
                        ok = false
                    }
                    runOnUiThread {
                        toast(if (ok) tr("Saved ✓", "Сохранено ✓") else tr("Could not save", "Не получилось сохранить"))
                    }
                }.start()
            }
        }
    }

    private var searchOut: File? = null

    private fun searchable(si: ScanItem) {
        AlertDialog.Builder(this)
            .setTitle(tr("Searchable PDF", "PDF с поиском"))
            .setItems(arrayOf("English", "Русский")) { _, w -> startSearchable(si, if (w == 0) "eng" else "rus") }
            .show()
    }

    private fun startSearchable(si: ScanItem, lang: String) {
        val out = File(cacheDir, "inkwave_search.pdf")
        searchOut = out
        val bd = AlertDialog.Builder(this).setMessage(tr("Reading the pages...", "Читаю страницы...")).setCancelable(false).create()
        bd.show()
        Thread {
            val ok = try {
                SearchPdf.build(this, File(ScanImg.scansDir(this), si.id), lang, out) { n, total ->
                    runOnUiThread { bd.setMessage(tr("Page ", "Страница ") + n + " / " + total) }
                }
            } catch (e: Throwable) {
                false
            }
            runOnUiThread {
                bd.dismiss()
                if (!ok) {
                    toast(tr("Could not make the searchable PDF", "Не получилось создать PDF с поиском"))
                } else {
                    val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
                    i.addCategory(Intent.CATEGORY_OPENABLE)
                    i.type = "application/pdf"
                    i.putExtra(Intent.EXTRA_TITLE, si.name.replace(Regex("[^\\p{L}\\p{N} _.-]"), "_") + "_search.pdf")
                    startActivityForResult(i, 52)
                }
            }
        }.start()
    }

    private fun saveSearchTo(u: Uri, src: File) {
        Thread {
            var ok = true
            try {
                contentResolver.openOutputStream(u)?.use { o -> FileInputStream(src).use { i -> i.copyTo(o) } }
            } catch (e: Exception) {
                ok = false
            }
            runOnUiThread {
                toast(if (ok) tr("Saved ✓", "Сохранено ✓") else tr("Could not save", "Не получилось сохранить"))
            }
        }.start()
    }

    private fun rename(si: ScanItem) {
        val et = EditText(this)
        et.setText(si.name)
        et.setSingleLine(true)
        val box = LinearLayout(this)
        box.setPadding(d(22), d(8), d(22), 0)
        box.addView(et, LinearLayout.LayoutParams(MATCH, WRAP))
        AlertDialog.Builder(this)
            .setTitle(tr("Rename", "Переименовать"))
            .setView(box)
            .setPositiveButton("OK") { _, _ ->
                val n = et.text.toString().trim().replace("\n", " ")
                if (n.isNotEmpty()) {
                    try {
                        val meta = File(File(ScanImg.scansDir(this), si.id), "meta.txt")
                        meta.writeText(n + "\n" + si.created + "\n" + si.pages + "\n")
                        si.name = n
                        applyFilter()
                    } catch (e: Exception) {
                        toast(tr("Could not rename", "Не получилось переименовать"))
                    }
                }
            }
            .setNegativeButton(tr("Cancel", "Отмена"), null)
            .show()
    }

    private fun confirmDelete(si: ScanItem) {
        AlertDialog.Builder(this)
            .setMessage(tr("Delete this scan?", "Удалить этот скан?"))
            .setPositiveButton(tr("Delete", "Удалить")) { _, _ ->
                File(ScanImg.scansDir(this), si.id).deleteRecursively()
                thumbs.remove(si.id)
                favs.remove(si.id)
                folderOf.remove(si.id)
                saveLib()
                load()
            }
            .setNegativeButton(tr("Cancel", "Отмена"), null)
            .show()
    }
}
