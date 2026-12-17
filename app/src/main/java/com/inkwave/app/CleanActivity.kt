package com.inkwave.app

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.FileOutputStream

/**
 * Clean up pages: finds blank pages and repeated pages in a PDF and shows them with a picture. You choose which to
 * remove and save a new PDF. Nothing is removed without your tick, and the original file is not changed.
 */
class CleanActivity : ComponentActivity() {
    private var state by mutableStateOf(0) // 0 loading, 1 ready, 3 locked, 4 failed, 5 too many pages
    private var busy by mutableStateOf<String?>(null)
    private var level by mutableStateOf(PageCompareLogic.NORMAL)
    private var wantBlank by mutableStateOf(true)
    private var wantRepeat by mutableStateOf(true)
    private var findings by mutableStateOf<List<PageCompareLogic.Finding>>(emptyList())
    private var removeSet by mutableStateOf<Set<Int>>(emptySet())
    private var thumbs by mutableStateOf<Map<Int, Bitmap>>(emptyMap())
    private var pageCount by mutableStateOf(0)
    private var note by mutableStateOf("")
    private var savedUri by mutableStateOf<Uri?>(null)
    private var baseName = "document"
    private var job: JobCancel? = null
    private var src: PageSource? = null
    private var inks: List<PageCompareLogic.PageInk> = emptyList()

    private val saver = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { u -> if (u != null) save(u) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        inkWindow()
        PDFBoxResourceLoader.init(applicationContext)
        val u = intent.data
        if (u == null) state = 4 else {
            baseName = ExtractLogic.safeBase(DocText.displayName(this, u))
            load(u)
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
        val s = src
        src = null
        if (s != null) Thread { s.close() }.start()
        super.onDestroy()
    }

    private fun grayOf(bm: Bitmap): ByteArray {
        val small = Bitmap.createScaledBitmap(bm, PageCompareLogic.W, PageCompareLogic.H, true)
        val px = IntArray(PageCompareLogic.W * PageCompareLogic.H)
        small.getPixels(px, 0, PageCompareLogic.W, 0, 0, PageCompareLogic.W, PageCompareLogic.H)
        if (small !== bm) small.recycle()
        val g = ByteArray(px.size)
        for (i in px.indices) {
            val c = px[i]
            val r = (c shr 16) and 0xFF
            val gr = (c shr 8) and 0xFF
            val b = c and 0xFF
            g[i] = ((r * 299 + gr * 587 + b * 114) / 1000).toByte()
        }
        return g
    }

    private fun load(u: Uri) {
        val cancel = JobCancel()
        job = cancel
        busy = tr("Looking at the pages…", "Смотрю страницы…")
        Thread {
            var st = 1
            var list: List<PageCompareLogic.PageInk> = emptyList()
            var ps: PageSource? = null
            try {
                ps = PageSource.open(this, u, "clean")
                val n = ps.pageCount
                if (n > PageCompareLogic.MAX_PAGES) {
                    st = 5
                } else {
                    val tmp = ArrayList<PageCompareLogic.PageInk>(n)
                    for (i in 0 until n) {
                        cancel.check()
                        val d = i + 1
                        onUi { if (busy != null) busy = tr("Looking at the pages… $d / $n", "Смотрю страницы… $d / $n") }
                        val bm = ps.render(i, 220) ?: throw java.io.IOException("page $i")
                        tmp.add(PageCompareLogic.from(grayOf(bm)))
                        bm.recycle()
                    }
                    list = tmp
                }
            } catch (e: JobCancelled) {
                st = -1
            } catch (e: PageSource.Locked) {
                st = 3
            } catch (e: OutOfMemoryError) {
                st = 4
            } catch (e: Throwable) { Diag.handle(e);
                st = 4
            }
            val keep = ps
            val stFinal = st
            val listFinal = list
            onUi {
                busy = null
                if (cancel.cancelled || stFinal == -1) { keep?.let { s -> Thread { s.close() }.start() }; finish(); return@onUi }
                if (stFinal == 1) {
                    src = keep
                    inks = listFinal
                    pageCount = listFinal.size
                    state = 1
                    recheck()
                } else {
                    keep?.let { s -> Thread { s.close() }.start() }
                    state = stFinal
                }
            }
        }.start()
    }

    /** Runs the check again with the current choices and makes the pictures for the pages it found. */
    private fun recheck() {
        val f = PageCompareLogic.find(inks, level, wantBlank, wantRepeat)
        findings = f
        removeSet = f.map { it.page }.toSet()
        note = ""
        val need = f.map { it.page }.filter { it !in thumbs }.take(150)
        val s = src ?: return
        if (need.isEmpty()) return
        Thread {
            val made = HashMap<Int, Bitmap>()
            for (p in need) {
                val bm = (try { s.render(p, 200) } catch (e: Throwable) { Diag.handle(e); null }) ?: continue
                made[p] = bm
            }
            onUi { thumbs = thumbs + made }
        }.start()
    }

    private fun save(u: Uri) {
        val s = src ?: return
        val drop = removeSet.sortedDescending()
        if (drop.isEmpty()) return
        if (drop.size >= pageCount) { note = tr("At least one page must stay.", "Должна остаться хотя бы одна страница."); return }
        val cancel = JobCancel()
        job = cancel
        busy = tr("Saving…", "Сохраняю…")
        Thread {
            var result = 0
            val out = TempFiles.fresh(cacheDir, "clean_out", ".pdf")
            try {
                if (!MemGuard.pdfFits(s.file.length(), Runtime.getRuntime().maxMemory())) throw OutOfMemoryError("file too big")
                PDDocument.load(s.file).use { doc ->
                    for (p in drop) { cancel.check(); doc.removePage(p) }
                    FileOutputStream(out).use { doc.save(it) }
                }
                contentResolver.openOutputStream(u)?.use { o -> out.inputStream().use { it.copyTo(o) } } ?: throw java.io.IOException("no output")
            } catch (e: JobCancelled) {
                result = -1
            } catch (e: OutOfMemoryError) {
                result = 4
            } catch (e: Throwable) { Diag.handle(e);
                result = 3
            } finally {
                TempFiles.delete(out)
            }
            val res = result
            onUi {
                busy = null
                if (cancel.cancelled || res == -1) return@onUi
                when (res) {
                    0 -> savedUri = u
                    4 -> note = tr("This file is too big for the phone memory. Try splitting it into smaller parts first.", "Этот файл слишком большой для памяти телефона. Сначала разделите его на части.")
                    else -> note = tr("The file could not be saved.", "Не удалось сохранить файл.")
                }
            }
        }.start()
    }

    private fun toggle(p: Int) {
        removeSet = if (p in removeSet) removeSet - p else removeSet + p
        note = ""
    }

    @Composable
    private fun Screen() {
        val c = Ink.colors
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding()) {
            ScTopBar(tr("Clean up pages", "Очистка страниц")) { if (busy == null) finish() }
            when (state) {
                1 -> Ready()
                3 -> Message(tr("This PDF has a password. Remove it with Unlock first.", "Этот PDF закрыт паролем. Сначала сними пароль через Разблокировать."))
                4 -> Message(tr("This file could not be read.", "Не удалось прочитать этот файл."))
                5 -> Message(tr("This PDF has more than ${PageCompareLogic.MAX_PAGES} pages. Split it into smaller parts first.", "В этом PDF больше ${PageCompareLogic.MAX_PAGES} страниц. Сначала разделите его на части."))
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
    private fun androidx.compose.foundation.layout.ColumnScope.Ready() {
        val c = Ink.colors
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)) {
            InkText(baseName + " · " + tr("$pageCount pages", "страниц: $pageCount"), size = 15, weight = FontWeight.Bold, color = c.text)
            Row(Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScChip(tr("Blank pages", "Пустые"), selected = wantBlank) { wantBlank = !wantBlank; recheck() }
                ScChip(tr("Repeated pages", "Повторы"), selected = wantRepeat) { wantRepeat = !wantRepeat; recheck() }
            }
            Row(Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScChip(tr("Strict", "Строго"), selected = level == PageCompareLogic.STRICT) { level = PageCompareLogic.STRICT; recheck() }
                ScChip(tr("Normal", "Обычно"), selected = level == PageCompareLogic.NORMAL) { level = PageCompareLogic.NORMAL; recheck() }
                ScChip(tr("Loose", "Мягко"), selected = level == PageCompareLogic.LOOSE) { level = PageCompareLogic.LOOSE; recheck() }
            }
            InkText(
                if (findings.isEmpty()) tr("Nothing found with these settings.", "С такими настройками ничего не найдено.")
                else tr("Found ${findings.size} pages. Tap a page to keep or remove it.", "Найдено страниц: ${findings.size}. Нажмите на страницу, чтобы оставить или убрать."),
                size = 13, color = c.subtle, modifier = Modifier.padding(top = 8.dp)
            )
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(findings, key = { it.page }) { f ->
                val removing = f.page in removeSet
                Row(
                    Modifier.fillMaxWidth().background(if (removing) c.primary.copy(alpha = 0.16f) else c.bg, Ink.shapes.chip)
                        .scTap { toggle(f.page) }.padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
                ) {
                    val bm = thumbs[f.page]
                    if (bm != null) Image(bm.asImageBitmap(), null, Modifier.width(64.dp).height(90.dp), contentScale = ContentScale.Fit)
                    else Spacer(Modifier.size(width = 64.dp, height = 90.dp))
                    Column(Modifier.weight(1f)) {
                        InkText(tr("Page ${f.page + 1}", "Страница ${f.page + 1}"), size = 15, weight = FontWeight.Bold, color = c.text)
                        InkText(
                            if (f.dupOf < 0) tr("Blank", "Пустая") else tr("Same as page ${f.dupOf + 1}", "Как страница ${f.dupOf + 1}"),
                            size = 13, color = c.subtle
                        )
                    }
                    ScChip(if (removing) tr("Remove", "Убрать") else tr("Keep", "Оставить"), selected = removing) { toggle(f.page) }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)) {
            if (note.isNotEmpty()) InkText(note, size = 13, color = c.error, modifier = Modifier.padding(bottom = 6.dp))
            if (removeSet.isNotEmpty()) InkButton(
                tr("Save new PDF without ${removeSet.size} pages", "Сохранить новый PDF без страниц: ${removeSet.size}"),
                { if (busy == null) saver.launch("$baseName-clean.pdf") }, Modifier.fillMaxWidth()
            )
            InkText(tr("Check the pictures before saving. A page with only a faint line can look blank, and two pages with tiny differences can look repeated. Your original file is not changed.", "Проверьте картинки перед сохранением. Страница с еле заметной линией может выглядеть пустой, а две страницы с мелкими отличиями повтором. Исходный файл не изменится."), size = 12, color = c.subtle, modifier = Modifier.padding(top = 6.dp))
        }
    }

    companion object {
        fun open(a: Activity, uri: Uri) {
            val i = Intent(a, CleanActivity::class.java)
            i.data = uri
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.startActivity(i)
        }
    }
}
