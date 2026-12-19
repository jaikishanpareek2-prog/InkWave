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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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

/** Enhance scan: cleans every page of a scanned PDF (Magic colour, Sharp text, Shadows out, Document, Black and white) and can straighten tilted pages. */
class EnhanceActivity : ComponentActivity() {
    private val looks = intArrayOf(14, 16, 15, 2, 3)
    private var look by mutableStateOf(0)
    private var straighten by mutableStateOf(true)
    private var busy by mutableStateOf<String?>(null)
    private var note by mutableStateOf("")
    private var report by mutableStateOf("")
    private var savedUri by mutableStateOf<Uri?>(null)
    private var failed by mutableStateOf(false)
    private var before by mutableStateOf<Bitmap?>(null)
    private var after by mutableStateOf<Bitmap?>(null)
    private var baseName = "document"
    private var job: JobCancel? = null
    private var local: File? = null
    private var token = 0
    private var srcBytes = 0L

    private val saver = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { u -> if (u != null) run(u) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        inkWindow()
        PDFBoxResourceLoader.init(applicationContext)
        val u = intent.data
        if (u == null) failed = true else {
            baseName = ExtractLogic.safeBase(DocText.displayName(this, u).removeSuffix(".pdf").removeSuffix(".PDF"))
            Thread {
                val f = TempFiles.fresh(cacheDir, "en_src", ".pdf")
                try {
                    contentResolver.openInputStream(u)?.use { i -> FileOutputStream(f).use { o -> i.copyTo(o) } } ?: throw java.io.IOException("no input")
                    srcBytes = f.length()
                    local = f
                    onUi { preview() }
                } catch (e: Throwable) {
                    Diag.handle(e)
                    onUi { failed = true }
                }
            }.start()
        }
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
        token++
        local?.let { TempFiles.delete(it) }
        super.onDestroy()
    }

    private fun renderPage(r: PdfRenderer, i: Int, longSide: Int): Bitmap {
        val pg = r.openPage(i)
        try {
            val w = pg.width
            val h = pg.height
            val sz = PdfImport.pixelSize(w, h, longSide)
            val scale = minOf(sz[0].toFloat() / w, 200f / 72f)
            val bm = Bitmap.createBitmap(maxOf(1, Math.round(w * scale)), maxOf(1, Math.round(h * scale)), Bitmap.Config.ARGB_8888)
            bm.eraseColor(android.graphics.Color.WHITE)
            pg.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
            return bm
        } finally {
            pg.close()
        }
    }

    private fun clean(bm: Bitmap, filter: Int, straight: Boolean): Bitmap {
        var cur = bm
        if (straight) {
            val d = try { CvFilters.deskew(cur) } catch (e: Throwable) { Diag.handle(e); cur }
            if (d !== cur) { cur.recycle(); cur = d }
        }
        val f = ScanImg.applyFilter(cur, filter)
        if (f !== cur) cur.recycle()
        return f
    }

    /** Shows the first page before and after, so you can pick the look. */
    private fun preview() {
        val f = local ?: return
        val my = ++token
        val flt = looks[look]
        val st = straighten
        Thread {
            var pfd: ParcelFileDescriptor? = null
            var r: PdfRenderer? = null
            var b: Bitmap? = null
            var a: Bitmap? = null
            try {
                pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
                r = PdfRenderer(pfd)
                if (r.pageCount > 0) {
                    val raw = renderPage(r, 0, 900)
                    b = raw.copy(Bitmap.Config.ARGB_8888, false)
                    a = clean(raw, flt, st)
                }
            } catch (e: SecurityException) {
                onUi { note = tr("This PDF has a password. Remove it with Unlock first.", "Этот PDF закрыт паролем. Сначала сними пароль через Разблокировать.") }
            } catch (e: Throwable) {
                Diag.handle(e)
            } finally {
                try { r?.close() } catch (e: Throwable) { }
                try { pfd?.close() } catch (e: Throwable) { }
            }
            val bb = b
            val aa = a
            onUi { if (my == token) { before = bb; after = aa } }
        }.start()
    }

    private fun run(dest: Uri) {
        val f = local ?: return
        val cancel = JobCancel()
        job = cancel
        val flt = looks[look]
        val st = straighten
        note = ""
        report = ""
        busy = tr("Working…", "Работаю…")
        Thread {
            var code = 0 // 0 ok, 2 locked, 3 failed, 4 too big, -1 cancelled
            var pages = 0
            var newBytes = 0L
            val out = TempFiles.fresh(cacheDir, "en_out", ".pdf")
            var pfd: ParcelFileDescriptor? = null
            var r: PdfRenderer? = null
            try {
                if (!MemGuard.pdfFits(f.length(), Runtime.getRuntime().maxMemory())) throw OutOfMemoryError("too big")
                pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
                r = PdfRenderer(pfd)
                val n = r.pageCount
                if (n == 0) throw java.io.IOException("empty")
                PDDocument().use { doc ->
                    for (i in 0 until n) {
                        cancel.check()
                        val d = i + 1
                        onUi { if (busy != null) busy = tr("Cleaning page $d / $n", "Чищу страницу $d / $n") }
                        val pg = r.openPage(i)
                        val w = pg.width
                        val h = pg.height
                        pg.close()
                        val bm = clean(renderPage(r, i, 3000), flt, st)
                        val img = JPEGFactory.createFromImage(doc, bm, 0.88f)
                        bm.recycle()
                        val page = PDPage(PDRectangle(w.toFloat(), h.toFloat()))
                        doc.addPage(page)
                        PDPageContentStream(doc, page).use { cs -> cs.drawImage(img, 0f, 0f, w.toFloat(), h.toFloat()) }
                    }
                    FileOutputStream(out).use { doc.save(it) }
                }
                pages = n
                newBytes = out.length()
                contentResolver.openOutputStream(dest)?.use { o -> out.inputStream().use { it.copyTo(o) } } ?: throw java.io.IOException("no output")
            } catch (e: JobCancelled) {
                code = -1
            } catch (e: SecurityException) {
                code = 2
            } catch (e: InvalidPasswordException) {
                code = 2
            } catch (e: OutOfMemoryError) {
                code = 4
            } catch (e: Throwable) {
                Diag.handle(e)
                code = 3
            } finally {
                try { r?.close() } catch (e: Throwable) { }
                try { pfd?.close() } catch (e: Throwable) { }
                TempFiles.delete(out)
            }
            val c = code
            val pn = pages
            val nb = newBytes
            onUi {
                busy = null
                if (cancel.cancelled || c == -1) return@onUi
                when (c) {
                    0 -> {
                        report = tr("$pn pages cleaned. Size: ${fileSizeText(srcBytes)} before, ${fileSizeText(nb)} now. Pages are saved as pictures, so text can no longer be selected.", "Страниц очищено: $pn. Размер: было ${fileSizeText(srcBytes)}, стало ${fileSizeText(nb)}. Страницы сохранены картинками, текст выделить нельзя.")
                        savedUri = dest
                    }
                    2 -> note = tr("This PDF has a password. Remove it with Unlock first.", "Этот PDF закрыт паролем. Сначала сними пароль через Разблокировать.")
                    4 -> note = tr("This file is too big for the phone memory. Try splitting it into smaller parts first.", "Этот файл слишком большой для памяти телефона. Сначала разделите его на части.")
                    else -> note = tr("The file could not be saved.", "Не удалось сохранить файл.")
                }
            }
        }.start()
    }

    @Composable
    private fun Pic(b: Bitmap?, label: String, mod: Modifier) {
        val c = Ink.colors
        Column(mod, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(14.dp)).background(c.surface3), contentAlignment = Alignment.Center) {
                if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) else InkText("…", size = 16, color = c.subtle)
            }
            InkText(label, size = 13, color = c.subtle, modifier = Modifier.padding(top = 4.dp))
        }
    }

    @Composable
    private fun Screen() {
        val c = Ink.colors
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding()) {
            ScTopBar(tr("Enhance scan", "Улучшить скан")) { if (busy == null) finish() }
            if (failed) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    InkText(tr("This file could not be read.", "Не удалось прочитать этот файл."), size = 16, color = c.subtle, align = TextAlign.Center)
                }
                return@Column
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
                FileCard(intent.data, baseName)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pic(before, tr("Before", "До"), Modifier.weight(1f))
                    Pic(after, tr("After", "После"), Modifier.weight(1f))
                }
                Spacer(Modifier.height(14.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val names = listOf(tr("Magic colour", "Магия цвета"), tr("Sharp text", "Чёткий текст"), tr("Shadows out", "Без теней"), tr("Document", "Документ"), tr("Black and white", "Чёрно-белый"))
                    for (k in names.indices) ScChip(names[k], selected = look == k) { look = k; preview() }
                }
                Spacer(Modifier.height(10.dp))
                ScChip(tr("Straighten tilted pages", "Выровнять наклон"), selected = straighten) { straighten = !straighten; preview() }
                Spacer(Modifier.height(8.dp))
                InkText(tr("The preview shows page 1. The original file is not changed, a new PDF is saved.", "Показана страница 1. Исходный файл не меняется, сохраняется новый PDF."), size = 13, color = c.subtle)
                Spacer(Modifier.height(16.dp))
                InkButton(tr("Clean all pages and save", "Очистить все страницы и сохранить"), { if (busy == null && local != null) saver.launch("$baseName-clean.pdf") }, Modifier.fillMaxWidth())
                if (report.isNotEmpty()) InkText(report, size = 14, color = c.subtle, modifier = Modifier.padding(top = 14.dp))
                if (note.isNotEmpty()) InkText(note, size = 13, color = c.error, modifier = Modifier.padding(top = 14.dp))
            }
        }
    }

    companion object {
        fun open(a: Activity, uri: Uri) {
            val i = Intent(a, EnhanceActivity::class.java)
            i.data = uri
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.startActivity(i)
        }
    }
}
