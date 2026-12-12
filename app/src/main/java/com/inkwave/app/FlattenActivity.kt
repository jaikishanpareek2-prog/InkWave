package com.inkwave.app

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import java.io.File
import java.io.FileOutputStream

/**
 * Flatten and fix: make form fields part of the page, turn every page into a picture (nothing can be edited or copied),
 * or rebuild a damaged PDF that will not open. The original file is not changed.
 */
class FlattenActivity : ComponentActivity() {
    private var mode by mutableStateOf(0) // 0 fix, 1 flatten forms, 2 everything as pictures
    private var busy by mutableStateOf<String?>(null)
    private var note by mutableStateOf("")
    private var savedUri by mutableStateOf<Uri?>(null)
    private var report by mutableStateOf("")
    private var job: JobCancel? = null
    private var baseName = "document"

    private val saver = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { u -> if (u != null) run(u) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        inkWindow()
        PDFBoxResourceLoader.init(applicationContext)
        intent.data?.let { baseName = ExtractLogic.safeBase(DocText.displayName(this, it)) }
        setContent {
            InkWaveTheme(ThemeStore.load(LocalContext.current)) {
                InkSystemBars()
                BackHandler { if (busy != null) job?.cancel() else finish() }
                PageFrame { Screen() }
                val m = busy
                if (m != null) BusyDialog(m) { job?.cancel(); busy = null }
                val su = savedUri
                if (su != null) SavedPdfDialog(this, su) { savedUri = null }
            }
        }
    }

    override fun onDestroy() {
        job?.cancel()
        super.onDestroy()
    }

    /** Every page as a picture in a new PDF. Returns the number of pages, or -1 when the pages cannot be drawn. */
    private fun rasterize(f: File, out: File, cancel: JobCancel, label: String): Int {
        var pfd: ParcelFileDescriptor? = null
        var r: PdfRenderer? = null
        try {
            pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
            r = PdfRenderer(pfd)
            val n = r.pageCount
            if (n == 0) return -1
            PDDocument().use { doc ->
                for (i in 0 until n) {
                    cancel.check()
                    onUi { if (busy != null) busy = "$label ${i + 1} / $n" }
                    val pg = r.openPage(i)
                    try {
                        val w = pg.width
                        val h = pg.height
                        val sz = PdfImport.pixelSize(w, h, 3000)
                        // about 200 dpi, never more than 3000 pixels on the long side
                        val scale = minOf(sz[0].toFloat() / w, 200f / 72f)
                        val pw = maxOf(1, Math.round(w * scale))
                        val ph = maxOf(1, Math.round(h * scale))
                        val bm = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
                        bm.eraseColor(android.graphics.Color.WHITE)
                        pg.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        val img = JPEGFactory.createFromImage(doc, bm, 0.9f)
                        bm.recycle()
                        val page = PDPage(PDRectangle(w.toFloat(), h.toFloat()))
                        doc.addPage(page)
                        PDPageContentStream(doc, page).use { cs -> cs.drawImage(img, 0f, 0f, w.toFloat(), h.toFloat()) }
                    } finally {
                        pg.close()
                    }
                }
                FileOutputStream(out).use { doc.save(it) }
            }
            return n
        } finally {
            try { r?.close() } catch (e: Throwable) { Diag.handle(e) }
            try { pfd?.close() } catch (e: Throwable) { Diag.handle(e) }
        }
    }

    private fun pagesOf(f: File): Int = try { PDDocument.load(f).use { it.numberOfPages } } catch (e: Exception) { -1 }

    private fun run(u: Uri) {
        val src = intent.data ?: return
        val cancel = JobCancel()
        job = cancel
        val m = mode
        busy = tr("Working…", "Работаю…")
        Thread {
            var result = 0 // 0 ok, 2 locked, 3 failed, -1 cancelled
            var en = ""
            var ru = ""
            val f = TempFiles.fresh(cacheDir, "fl_src", ".pdf")
            val out = TempFiles.fresh(cacheDir, "fl_out", ".pdf")
            try {
                contentResolver.openInputStream(src)?.use { i -> FileOutputStream(f).use { o -> i.copyTo(o) } } ?: throw java.io.IOException("no input")
                if (m != 2 && !MemGuard.pdfFits(f.length(), Runtime.getRuntime().maxMemory())) { result = 4 }
                else if (m == 2) {
                    val n = rasterize(f, out, cancel, tr("Flattening page", "Склеиваю страницу"))
                    if (n < 0) result = 3 else { en = "$n pages saved as pictures. Text can no longer be selected."; ru = "Страниц сохранено картинками: $n. Текст больше нельзя выделить." }
                } else if (m == 1) {
                    var fields = 0
                    PDDocument.load(f).use { doc ->
                        val form = doc.documentCatalog.acroForm
                        if (form != null) {
                            fields = form.fields.size
                            if (fields > 0) form.flatten()
                        }
                        FileOutputStream(out).use { doc.save(it) }
                    }
                    if (fields == 0) { en = "This PDF has no form fields, so the page is saved as it was."; ru = "В этом PDF нет полей формы, страницы сохранены как есть." }
                    else { en = "$fields form fields are now part of the page. Text stays selectable."; ru = "Полей формы, ставших частью страницы: $fields. Текст остаётся выделяемым." }
                } else {
                    val total: Int
                    var done = false
                    var way = 0
                    try {
                        total = PDDocument.load(f).use { it.numberOfPages }
                        PDDocument.load(f).use { doc -> FileOutputStream(out).use { doc.save(it) } }
                        if (pagesOf(out) == total && total > 0) { done = true; way = 1 }
                    } catch (e: InvalidPasswordException) {
                        throw e
                    } catch (e: Exception) { Diag.handle(e) }
                    if (!done) {
                        // second try: copy the pages that can be read into a new file
                        try {
                            var kept = 0
                            var lost = 0
                            PDDocument.load(f).use { doc ->
                                PDDocument().use { nd ->
                                    for (i in 0 until doc.numberOfPages) {
                                        cancel.check()
                                        try { nd.importPage(doc.getPage(i)); kept++ } catch (e: JobCancelled) { throw e } catch (e: Exception) { Diag.handle(e); lost++ }
                                    }
                                    if (kept > 0) FileOutputStream(out).use { nd.save(it) }
                                }
                            }
                            if (kept > 0 && pagesOf(out) == kept) {
                                done = true; way = 2
                                en = if (lost == 0) "The file was rebuilt page by page." else "The file was rebuilt, but $lost pages could not be saved."
                                ru = if (lost == 0) "Файл пересобран постранично." else "Файл пересобран, но $lost страниц сохранить не удалось."
                            }
                        } catch (e: InvalidPasswordException) {
                            throw e
                        } catch (e: JobCancelled) {
                            throw e
                        } catch (e: Exception) { Diag.handle(e) }
                    }
                    if (!done) {
                        // last try: draw the pages as the phone shows them (text is lost)
                        val n = rasterize(f, out, cancel, tr("Rebuilding page", "Пересобираю страницу"))
                        if (n > 0) { way = 3; en = "The file could only be rebuilt as pictures of its pages. Text can no longer be selected."; ru = "Файл удалось пересобрать только картинками страниц. Текст больше нельзя выделить." }
                        else result = 3
                    }
                    if (result == 0 && way == 1) { en = "The file was rebuilt and checked. All pages are there."; ru = "Файл пересобран и проверен. Все страницы на месте." }
                }
                if (result == 0) contentResolver.openOutputStream(u)?.use { o -> out.inputStream().use { it.copyTo(o) } } ?: throw java.io.IOException("no output")
            } catch (e: JobCancelled) {
                result = -1
            } catch (e: InvalidPasswordException) {
                result = 2
            } catch (e: OutOfMemoryError) {
                result = 4
            } catch (e: Throwable) { Diag.handle(e);
                result = 3
            } finally {
                TempFiles.delete(f)
                TempFiles.delete(out)
            }
            val res = result
            onUi {
                if (cancel.cancelled || res == -1) { busy = null; return@onUi }
                busy = null
                when (res) {
                    0 -> { note = ""; report = tr(en, ru); savedUri = u }
                    4 -> note = tr("This file is too big for the phone memory. Try splitting it into smaller parts first.", "Этот файл слишком большой для памяти телефона. Сначала разделите его на части.")
                    2 -> note = tr("This PDF has a password. Remove it with Unlock first.", "Этот PDF закрыт паролем. Сначала сними пароль через Разблокировать.")
                    else -> note = if (m == 0) tr("This file could not be repaired. It may be too badly damaged.", "Этот файл не удалось починить. Возможно, он слишком сильно повреждён.") else tr("The file could not be saved.", "Не удалось сохранить файл.")
                }
            }
        }.start()
    }

    @Composable
    private fun Screen() {
        val c = Ink.colors
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding()) {
            ScTopBar(tr("Flatten and fix", "Склеить и починить")) { if (busy == null) finish() }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
                InkText(baseName, size = 17, weight = FontWeight.Bold, color = c.text)
                Spacer(Modifier.height(14.dp))
                val items = listOf(
                    Triple(0, tr("Fix a damaged PDF", "Починить повреждённый PDF"), tr("Rebuilds a file that will not open or shows errors, and checks that all pages are there.", "Пересобирает файл, который не открывается или даёт ошибки, и проверяет, что все страницы на месте.")),
                    Triple(1, tr("Flatten form fields", "Склеить поля формы"), tr("Typed answers and ticks become part of the page, so nobody can change them. Text stays selectable. Sticky notes and other marks are kept as they are.", "Введённые ответы и галочки становятся частью страницы, их нельзя изменить. Текст остаётся выделяемым. Заметки и другие пометки остаются как есть.")),
                    Triple(2, tr("Everything as pictures", "Всё картинками"), tr("Every page, with its fields and marks, becomes a picture. Nothing can be edited, but text can no longer be selected or searched.", "Каждая страница вместе с полями и пометками становится картинкой. Ничего нельзя изменить, но текст нельзя выделить и искать."))
                )
                for ((id, title, text) in items) {
                    ScChip(title, selected = mode == id) { mode = id; note = "" }
                    InkText(if (mode == id) text else "", size = 14, color = c.subtle, modifier = Modifier.padding(top = if (mode == id) 6.dp else 0.dp, bottom = 10.dp))
                }
                Spacer(Modifier.height(6.dp))
                InkButton(tr("Save new PDF", "Сохранить новый PDF"), { if (busy == null) saver.launch("$baseName-" + (if (mode == 0) "fixed" else "flat") + ".pdf") }, Modifier.fillMaxWidth())
                if (report.isNotEmpty()) InkText(report, size = 13, color = c.subtle, modifier = Modifier.padding(top = 14.dp))
                if (note.isNotEmpty()) InkText(note, size = 13, color = c.error, modifier = Modifier.padding(top = 14.dp))
                InkText(tr("Your original file is not changed.", "Исходный файл не изменится."), size = 12, color = c.subtle, modifier = Modifier.padding(top = 10.dp))
            }
        }
    }

    companion object {
        fun open(a: Activity, uri: Uri) {
            val i = Intent(a, FlattenActivity::class.java)
            i.data = uri
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.startActivity(i)
        }
    }
}
