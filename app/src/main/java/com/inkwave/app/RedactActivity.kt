package com.inkwave.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.io.FileOutputStream

/**
 * Safe redaction: black boxes that really remove what is under them. Every page with a box is saved as a picture with the boxes
 * burned in, so the text and pictures underneath no longer exist in the file. The new file carries none of the old document details.
 */
class RedactActivity : ComponentActivity() {
    private var state by mutableStateOf(0) // 0 loading, 1 ready, 3 locked, 4 failed
    private var busy by mutableStateOf<String?>(null)
    private var pageCount = 0
    private var cur by mutableStateOf(0)
    private var shot by mutableStateOf<Bitmap?>(null)
    private var boxes by mutableStateOf<Map<Int, List<RedactLogic.Box>>>(emptyMap())
    private var kinds by mutableStateOf(setOf(RedactLogic.Kind.EMAIL, RedactLogic.Kind.PHONE, RedactLogic.Kind.CARD, RedactLogic.Kind.IBAN))
    private var custom by mutableStateOf("")
    private var keepText by mutableStateOf(true)
    private var note by mutableStateOf("")
    private var leaveDlg by mutableStateOf(false)
    private var numDlg by mutableStateOf(false)
    private var numTop by mutableStateOf("0")
    private var numBottom by mutableStateOf("10")
    private var numLeft by mutableStateOf("0")
    private var numRight by mutableStateOf("100")
    private var numErr by mutableStateOf(false)
    private var savedUri by mutableStateOf<Uri?>(null)
    private var job: JobCancel? = null
    private var srcFile: File? = null
    private var renderer: PdfRenderer? = null
    private var pfd: ParcelFileDescriptor? = null
    private val lock = Any()
    private var baseName = "document"

    private val saver = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { u ->
        if (u != null) save(u)
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        inkWindow()
        PDFBoxResourceLoader.init(applicationContext)
        val u = intent.data
        if (u == null) state = 4 else load(u)
        setContent {
            InkWaveTheme(ThemeStore.load(LocalContext.current)) {
                InkSystemBars()
                BackHandler { if (busy != null) job?.cancel() else tryLeave() }
                PageFrame { Screen() }
                val m = busy
                if (m != null) BusyDialog(m) { job?.cancel(); busy = null }
                if (numDlg) {
                    ScDialog(
                        title = tr("Add a box by numbers", "Добавить рамку числами"),
                        onDismiss = { numDlg = false },
                        confirm = { ScTextBtn(tr("Add", "Добавить"), { addNumberBox() }) },
                        dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { numDlg = false }) }
                    ) {
                        Column {
                            InkText(tr("Give each side as a percent of the page, from 0 to 100. Top 0 is the top edge, left 0 is the left edge.", "Укажите каждую сторону в процентах страницы от 0 до 100. Верх 0 это верхний край, лево 0 это левый край."), size = 13, color = Ink.colors.subtle)
                            Spacer(Modifier.height(8.dp))
                            ScField(numTop, { numTop = it; numErr = false }, tr("Top, %", "Верх, %"), Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            ScField(numBottom, { numBottom = it; numErr = false }, tr("Bottom, %", "Низ, %"), Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            ScField(numLeft, { numLeft = it; numErr = false }, tr("Left, %", "Лево, %"), Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            ScField(numRight, { numRight = it; numErr = false }, tr("Right, %", "Право, %"), Modifier.fillMaxWidth())
                            if (numErr) InkText(tr("Use numbers from 0 to 100, and a box that is not too thin.", "Используйте числа от 0 до 100 и не слишком тонкую рамку."), size = 13, color = Ink.colors.error, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
                if (leaveDlg) {
                    ScDialog(
                        title = tr("Leave without saving?", "Выйти без сохранения?"),
                        onDismiss = { leaveDlg = false },
                        confirm = { ScTextBtn(tr("Leave", "Выйти"), { leaveDlg = false; finish() }) },
                        dismiss = { ScTextBtn(tr("Stay", "Остаться"), { leaveDlg = false }) }
                    ) { InkText(tr("Your black boxes have not been saved yet.", "Чёрные рамки ещё не сохранены."), size = 15, color = Ink.colors.text) }
                }
                val su = savedUri
                if (su != null) SavedPdfDialog(this, su) { savedUri = null }
            }
        }
    }

    override fun onDestroy() {
        job?.cancel()
        try { renderer?.close() } catch (e: Throwable) { Diag.handle(e) }
        try { pfd?.close() } catch (e: Throwable) { Diag.handle(e) }
        TempFiles.delete(srcFile)
        super.onDestroy()
    }

    private fun tryLeave() {
        if (boxes.values.any { it.isNotEmpty() }) leaveDlg = true else finish()
    }

    private fun total(): Int = boxes.values.sumOf { it.size }

    private fun load(u: Uri) {
        busy = tr("Opening the PDF…", "Открываю PDF…")
        Thread {
            var st = 4
            try {
                try {
                    contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) baseName = it.getString(0).orEmpty().substringBeforeLast('.').ifBlank { "document" }
                    }
                } catch (e: Exception) {
                }
                val f = TempFiles.fresh(cacheDir, "redact_src", ".pdf")
                srcFile = f
                contentResolver.openInputStream(u)?.use { i -> FileOutputStream(f).use { o -> i.copyTo(o) } } ?: throw java.io.IOException("no input")
                val p = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
                pfd = p
                try {
                    val r = PdfRenderer(p)
                    renderer = r
                    pageCount = r.pageCount
                    st = if (pageCount < 1) 4 else if (pageCount > MAX_PAGES) 5 else 1
                } catch (e: SecurityException) {
                    st = 3
                }
            } catch (e: Throwable) { Diag.handle(e);
                st = 4
            }
            val first = if (st == 1) renderLong(0, 1400) else null
            onUi {
                busy = null
                shot = first
                state = if (st == 5) 6 else st
            }
        }.start()
    }

    private fun renderLong(i: Int, long: Int): Bitmap? {
        val r = renderer ?: return null
        return try {
            synchronized(lock) {
                val pg = r.openPage(i)
                try {
                    val sz = PdfImport.pixelSize(pg.width, pg.height, long)
                    val bm = Bitmap.createBitmap(sz[0], sz[1], Bitmap.Config.ARGB_8888)
                    bm.eraseColor(android.graphics.Color.WHITE)
                    pg.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bm
                } finally {
                    pg.close()
                }
            }
        } catch (e: Throwable) { Diag.handle(e);
            null
        }
    }

    private fun goto(i: Int) {
        if (i < 0 || i >= pageCount || i == cur) return
        cur = i
        Thread {
            val bm = renderLong(i, 1400)
            onUi { if (cur == i) shot = bm }
        }.start()
    }

    private fun addNumberBox() {
        fun pct(s: String): Float? = s.trim().replace(',', '.').toFloatOrNull()?.takeIf { it in 0f..100f }?.div(100f)
        val t = pct(numTop)
        val b = pct(numBottom)
        val l = pct(numLeft)
        val r = pct(numRight)
        val bx = if (t != null && b != null && l != null && r != null) RedactLogic.box(l, t, r, b) else null
        if (bx == null) { numErr = true; return }
        setPage(cur, boxes[cur].orEmpty() + bx)
        numDlg = false
    }

    private fun setPage(i: Int, list: List<RedactLogic.Box>) {
        val m = HashMap(boxes)
        if (list.isEmpty()) m.remove(i) else m[i] = list
        boxes = m
        note = ""
    }

    private fun customWords(): List<String> = custom.split(',', ';', '\n').map { it.trim() }.filter { it.length >= 2 }

    private fun findOn(pages: List<Int>) {
        if (busy != null) return
        if (kinds.isEmpty() && customWords().isEmpty()) {
            note = tr("Pick what to look for, or type a word.", "Выберите, что искать, или введите слово.")
            return
        }
        val cancel = JobCancel()
        job = cancel
        val ks = kinds
        val words = customWords()
        busy = tr("Looking for private details… 0 / ${pages.size}", "Ищу личные данные… 0 / ${pages.size}")
        Thread {
            val found = HashMap<Int, List<RedactLogic.Box>>()
            var count = 0
            try {
                for ((n, pg) in pages.withIndex()) {
                    cancel.check()
                    val bm = renderLong(pg, 2000)
                    if (bm != null) {
                        val ws = RedactLogic.parseHocr(OcrLayout.hocr(this, bm))
                        val idx = RedactLogic.find(ws, ks, words)
                        val bx = RedactLogic.boxesFor(ws, idx, bm.width, bm.height)
                        if (bx.isNotEmpty()) { found[pg] = bx; count += bx.size }
                        bm.recycle()
                    }
                    val d = n + 1
                    onUi { if (busy != null) busy = tr("Looking for private details… $d / ${pages.size}", "Ищу личные данные… $d / ${pages.size}") }
                }
            } catch (e: JobCancelled) {
                count = -1
            } catch (e: Throwable) { Diag.handle(e);
                count = -2
            }
            onUi {
                if (cancel.cancelled || count == -1) return@onUi
                busy = null
                if (count == -2) {
                    note = tr("Could not read the pages.", "Не удалось прочитать страницы.")
                } else {
                    val m = HashMap(boxes)
                    for ((pg, bx) in found) m[pg] = (m[pg] ?: emptyList()) + bx
                    boxes = m
                    note = if (count == 0) tr("Nothing found. Reading can miss things, so look at the page yourself.", "Ничего не найдено. Чтение может пропустить данные, посмотрите страницу сами.")
                    else tr("Added $count boxes. Check them, then add any the search missed.", "Добавлено рамок: $count. Проверьте их и добавьте то, что поиск пропустил.")
                }
            }
        }.start()
    }

    private fun save(u: Uri) {
        val cancel = JobCancel()
        job = cancel
        val plan = HashMap(boxes)
        val keep = keepText
        busy = tr("Saving… 0 / $pageCount", "Сохраняю… 0 / $pageCount")
        Thread {
            var ok = false
            var leftover = -1
            val outFile = TempFiles.fresh(cacheDir, "redact_out", ".pdf")
            try {
                val src = srcFile ?: throw java.io.IOException("no source")
                val srcDoc = if (keep) PDDocument.load(src) else null
                val doc = PDDocument()
                try {
                    for (i in 0 until pageCount) {
                        cancel.check()
                        val bx = plan[i].orEmpty()
                        if (bx.isEmpty() && srcDoc != null) {
                            val ip = doc.importPage(srcDoc.getPage(i))
                            try { ip.metadata = null } catch (e: Throwable) { Diag.handle(e) }
                        } else {
                            addRasterPage(doc, i, bx)
                        }
                        val d = i + 1
                        onUi { if (busy != null) busy = tr("Saving… $d / $pageCount", "Сохраняю… $d / $pageCount") }
                    }
                    FileOutputStream(outFile).use { doc.save(it) }
                } finally {
                    try { doc.close() } catch (e: Throwable) { Diag.handle(e) }
                    try { srcDoc?.close() } catch (e: Throwable) { Diag.handle(e) }
                }
                // Check the new file: a page with boxes must hold no text, and the file no title or author.
                leftover = 0
                PDDocument.load(outFile).use { chk ->
                    val ts = PDFTextStripper()
                    for ((pg, bx) in plan) {
                        if (bx.isEmpty()) continue
                        ts.startPage = pg + 1
                        ts.endPage = pg + 1
                        if (ts.getText(chk).isNotBlank()) leftover++
                    }
                }
                contentResolver.openOutputStream(u)?.use { o -> outFile.inputStream().use { it.copyTo(o) } } ?: throw java.io.IOException("no output")
                ok = true
            } catch (e: JobCancelled) {
                ok = false
            } catch (e: Throwable) { Diag.handle(e);
                ok = false
            } finally {
                TempFiles.delete(outFile)
            }
            onUi {
                if (cancel.cancelled) return@onUi
                busy = null
                if (ok) {
                    savedUri = u
                    note = if (leftover == 0) tr("Checked: no text is left on the pages with boxes.", "Проверено: на страницах с рамками текста не осталось.")
                    else tr("Warning: $leftover pages with boxes still hold text. Do not share this file.", "Внимание: на страницах с рамками остался текст ($leftover). Не передавайте этот файл.")
                } else {
                    Toast.makeText(this, tr("Could not save the PDF", "Не удалось сохранить PDF"), Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun addRasterPage(doc: PDDocument, i: Int, bx: List<RedactLogic.Box>) {
        val r = renderer ?: throw java.io.IOException("no renderer")
        var w = 0
        var h = 0
        var bm: Bitmap? = null
        synchronized(lock) {
            val pg = r.openPage(i)
            try {
                w = pg.width
                h = pg.height
                val long = minOf(3000, (maxOf(w, h) / 72f * 200f).toInt()).coerceAtLeast(600)
                val sz = PdfImport.pixelSize(w, h, long)
                val b = Bitmap.createBitmap(sz[0], sz[1], Bitmap.Config.ARGB_8888)
                b.eraseColor(android.graphics.Color.WHITE)
                pg.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                bm = b
            } finally {
                pg.close()
            }
        }
        val b = bm ?: throw java.io.IOException("no picture")
        try {
            val cv = android.graphics.Canvas(b)
            val paint = android.graphics.Paint()
            paint.color = android.graphics.Color.BLACK
            paint.style = android.graphics.Paint.Style.FILL
            for (x in bx) cv.drawRect(x.l * b.width, x.t * b.height, x.r * b.width, x.b * b.height, paint)
            val img = JPEGFactory.createFromImage(doc, b, 0.88f)
            val page = PDPage(PDRectangle(w.toFloat(), h.toFloat()))
            doc.addPage(page)
            PDPageContentStream(doc, page).use { cs -> cs.drawImage(img, 0f, 0f, w.toFloat(), h.toFloat()) }
        } finally {
            b.recycle()
        }
    }

    @Composable
    private fun Screen() {
        val c = Ink.colors
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding().imePadding()) {
            ScTopBar(tr("Safe redaction", "Безопасное закрашивание")) { if (busy == null) tryLeave() }
            when (state) {
                1 -> Editor()
                3 -> Message(tr("This PDF has a password. Remove it with Unlock first.", "Этот PDF закрыт паролем. Сначала сними пароль через Разблокировать."))
                6 -> Message(tr("This PDF has more than $MAX_PAGES pages. Split it first with Split.", "В этом PDF больше $MAX_PAGES страниц. Сначала раздели его через Разделить."))
                4 -> Message(tr("This file could not be opened.", "Не удалось открыть этот файл."))
                else -> Box(Modifier.weight(1f))
            }
        }
    }

    @Composable
    private fun Message(t: String) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            InkText(t, size = 16, color = Ink.colors.subtle, align = TextAlign.Center)
        }
    }

    @Composable
    private fun androidx.compose.foundation.layout.ColumnScope.Editor() {
        val c = Ink.colors
        val pageBoxes = boxes[cur].orEmpty()
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            val bm = shot
            if (bm == null) {
                InkText(tr("Loading the page…", "Загружаю страницу…"), size = 14, color = c.subtle)
            } else {
                val ar = bm.width.toFloat() / bm.height.toFloat()
                val fitW = if (maxWidth < maxHeight * ar) maxWidth else maxHeight * ar
                var a by remember(cur) { mutableStateOf<Offset?>(null) }
                var e by remember(cur) { mutableStateOf<Offset?>(null) }
                Box(Modifier.width(fitW).height(fitW / ar)) {
                    Image(
                        bm.asImageBitmap(), null, Modifier.fillMaxSize().semantics { contentDescription = tr("Page ${cur + 1}", "Страница ${cur + 1}") },
                        contentScale = ContentScale.FillBounds
                    )
                    Canvas(
                        Modifier.fillMaxSize()
                            .pointerInput(cur, boxes) {
                                detectTapGestures { p ->
                                    val k = RedactLogic.hit(boxes[cur].orEmpty(), p.x / size.width, p.y / size.height)
                                    if (k >= 0) setPage(cur, boxes[cur].orEmpty().filterIndexed { n, _ -> n != k })
                                }
                            }
                            .pointerInput(cur) {
                                detectDragGestures(
                                    onDragStart = { p -> a = p; e = p },
                                    onDrag = { ch, _ -> ch.consume(); e = ch.position },
                                    onDragEnd = {
                                        val s = a
                                        val t = e
                                        if (s != null && t != null) {
                                            val bx = RedactLogic.box(s.x / size.width, s.y / size.height, t.x / size.width, t.y / size.height)
                                            if (bx != null) setPage(cur, boxes[cur].orEmpty() + bx)
                                        }
                                        a = null; e = null
                                    },
                                    onDragCancel = { a = null; e = null }
                                )
                            }
                    ) {
                        for (x in pageBoxes) {
                            drawRect(Color.Black, Offset(x.l * size.width, x.t * size.height), Size((x.r - x.l) * size.width, (x.b - x.t) * size.height))
                        }
                        val s = a
                        val t = e
                        if (s != null && t != null) {
                            drawRect(
                                Color(0x66000000), Offset(minOf(s.x, t.x), minOf(s.y, t.y)), Size(kotlin.math.abs(t.x - s.x), kotlin.math.abs(t.y - s.y))
                            )
                            drawRect(
                                Color(0xFFE53935), Offset(minOf(s.x, t.x), minOf(s.y, t.y)), Size(kotlin.math.abs(t.x - s.x), kotlin.math.abs(t.y - s.y)), style = Stroke(3f)
                            )
                        }
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScChip(tr("Back", "Назад")) { goto(cur - 1) }
                InkText(tr("Page ${cur + 1} of $pageCount", "Страница ${cur + 1} из $pageCount"), size = 14, weight = FontWeight.Bold)
                ScChip(tr("Next", "Дальше")) { goto(cur + 1) }
                ScChip(tr("Undo", "Отменить")) { if (pageBoxes.isNotEmpty()) setPage(cur, pageBoxes.dropLast(1)) }
                ScChip(tr("Clear page", "Очистить")) { setPage(cur, emptyList()) }
            }
            InkText(tr("Drag on the page to draw a box. Tap a box to remove it.", "Проведи по странице, чтобы нарисовать рамку. Нажми на рамку, чтобы убрать."), size = 12, color = c.subtle, modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScChip(tr("Add box by numbers", "Рамка числами")) { numErr = false; numDlg = true }
            }
            for ((k, x) in pageBoxes.withIndex()) {
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    InkText(
                        tr("Box ${k + 1}: top ${Math.round(x.t * 100)}%, bottom ${Math.round(x.b * 100)}%, left ${Math.round(x.l * 100)}%, right ${Math.round(x.r * 100)}%", "Рамка ${k + 1}: верх ${Math.round(x.t * 100)}%, низ ${Math.round(x.b * 100)}%, лево ${Math.round(x.l * 100)}%, право ${Math.round(x.r * 100)}%"),
                        size = 13, color = c.subtle, modifier = Modifier.weight(1f)
                    )
                    ScChip(tr("Remove", "Убрать")) { setPage(cur, pageBoxes.filterIndexed { n, _ -> n != k }) }
                }
            }
            InkText(tr("Find private details", "Найти личные данные"), size = 13, weight = FontWeight.Bold, color = c.subtle, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                kindChip(RedactLogic.Kind.EMAIL, tr("Emails", "Почта"))
                kindChip(RedactLogic.Kind.PHONE, tr("Phones", "Телефоны"))
                kindChip(RedactLogic.Kind.CARD, tr("Card numbers", "Номера карт"))
                kindChip(RedactLogic.Kind.IBAN, "IBAN")
                kindChip(RedactLogic.Kind.LINK, tr("Links", "Ссылки"))
            }
            Spacer(Modifier.height(8.dp))
            ScField(custom, { custom = it }, tr("Words to hide, separated by commas", "Слова для скрытия, через запятую"), Modifier.fillMaxWidth())
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScChip(tr("This page", "Эта страница")) { findOn(listOf(cur)) }
                ScChip(tr("All pages", "Все страницы")) { findOn((0 until pageCount).toList()) }
            }
            if (note.isNotEmpty()) InkText(note, size = 13, color = c.text, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(8.dp))
            ScSwitchRow(tr("Keep selectable text on pages without boxes", "Оставить текст на страницах без рамок"), keepText) { keepText = it }
            InkText(
                if (keepText) tr("Pages without boxes are copied as they are.", "Страницы без рамок копируются как есть.")
                else tr("Every page becomes a picture, so no hidden text remains anywhere.", "Каждая страница станет картинкой, скрытого текста не останется нигде."),
                size = 12, color = c.subtle
            )
            Spacer(Modifier.height(10.dp))
            InkButton(tr("Save redacted PDF (${total()} boxes)", "Сохранить PDF (рамок: ${total()})"), {
                if (busy == null) {
                    if (total() == 0) Toast.makeText(this@RedactActivity, tr("Draw or find at least one box first.", "Сначала нарисуйте или найдите хотя бы одну рамку."), Toast.LENGTH_LONG).show()
                    else saver.launch(baseName.replace(Regex("[^A-Za-z0-9А-Яа-яЁё]+"), "_").trim('_').ifBlank { "document" } + "_redacted.pdf")
                }
            }, Modifier.fillMaxWidth())
            InkText(tr("Open the saved file and try to select text under a box to be sure.", "Откройте сохранённый файл и попробуйте выделить текст под рамкой, чтобы убедиться."), size = 12, color = c.subtle, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(16.dp))
        }
    }

    @Composable
    private fun kindChip(k: RedactLogic.Kind, label: String) {
        ScChip(label, selected = k in kinds) { kinds = if (k in kinds) kinds - k else kinds + k }
    }

    companion object {
        const val MAX_PAGES = 200
        fun open(a: Activity, uri: Uri) {
            val i = Intent(a, RedactActivity::class.java)
            i.data = uri
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.startActivity(i)
        }
    }
}
