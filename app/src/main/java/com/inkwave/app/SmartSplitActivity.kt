package com.inkwave.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Smart Split: cut a PDF every N pages, by file size, at bookmarks or at blank pages. Parts come as one zip. On the phone, no limits. */
class SmartSplitActivity : ComponentActivity() {
    private var mode by mutableStateOf(0) // 0 every N, 1 size, 2 bookmarks, 3 blank pages
    private var amount by mutableStateOf("10")
    private var busy by mutableStateOf<String?>(null)
    private var note by mutableStateOf("")
    private var done by mutableStateOf<Uri?>(null)
    private var doneNote by mutableStateOf("")
    private var failed by mutableStateOf(false)
    private var baseName = "document"
    private var job: JobCancel? = null

    private val saver = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { u -> if (u != null) run(u) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        inkWindow()
        PDFBoxResourceLoader.init(applicationContext)
        val u = intent.data
        if (u == null) failed = true else baseName = ExtractLogic.safeBase(DocText.displayName(this, u).removeSuffix(".pdf").removeSuffix(".PDF"))
        setContent {
            InkWaveTheme(ThemeStore.load(LocalContext.current)) {
                InkSystemBars()
                BackHandler { if (busy != null) job?.cancel() else finish() }
                PageFrame { Screen() }
                val m = busy
                if (m != null) BusyDialog(m) { job?.cancel(); busy = null }
            }
        }
    }

    override fun onDestroy() {
        job?.cancel()
        super.onDestroy()
    }

    private class Plan(val parts: List<SplitPlan.Part>, val titles: List<String?>)

    private fun save(doc: PDDocument, from: Int, to: Int, out: File) {
        PDDocument().use { nd ->
            for (i in from..to) nd.importPage(doc.getPage(i))
            FileOutputStream(out).use { nd.save(it) }
        }
    }

    private fun outlineStarts(doc: PDDocument): List<Pair<Int, String>> {
        val ol: PDDocumentOutline = doc.documentCatalog.documentOutline ?: return emptyList()
        val res = ArrayList<Pair<Int, String>>()
        var item = ol.firstChild
        var guard = 0
        while (item != null && guard++ < 5000) {
            try {
                val pg = item.findDestinationPage(doc)
                val idx = if (pg != null) doc.pages.indexOf(pg) else -1
                if (idx >= 0) res.add(idx to (item.title ?: ""))
            } catch (e: Throwable) {
                Diag.handle(e)
            }
            item = item.nextSibling
        }
        return res.distinctBy { it.first }.sortedBy { it.first }
    }

    private fun run(dest: Uri) {
        val src = intent.data ?: return
        val m = mode
        val num = amount.trim().replace(',', '.').toDoubleOrNull() ?: 0.0
        if ((m == 0 || m == 1) && num <= 0.0) {
            note = tr("Type a number bigger than zero.", "Введите число больше нуля.")
            return
        }
        val cancel = JobCancel()
        job = cancel
        note = ""
        done = null
        busy = tr("Reading the PDF…", "Читаю PDF…")
        Thread {
            var code = 0 // 0 ok, 1 locked, 2 too big, 3 failed, 4 nothing to cut, -1 cancelled
            var made = 0
            val f = TempFiles.fresh(cacheDir, "ss_src", ".pdf")
            val zipFile = TempFiles.fresh(cacheDir, "ss_out", ".zip")
            val tmp = TempFiles.fresh(cacheDir, "ss_part", ".pdf")
            try {
                contentResolver.openInputStream(src)?.use { i -> FileOutputStream(f).use { o -> i.copyTo(o) } } ?: throw java.io.IOException("no input")
                if (!MemGuard.pdfFits(f.length(), Runtime.getRuntime().maxMemory())) throw OutOfMemoryError("file too big")
                PDDocument.load(f).use { doc ->
                    val total = doc.numberOfPages
                    var titles: Map<Int, String> = emptyMap()
                    val parts: List<SplitPlan.Part>
                    when (m) {
                        0 -> parts = SplitPlan.everyN(total, num.toInt())
                        2 -> {
                            val st = outlineStarts(doc)
                            titles = st.associate { it.first to it.second }
                            parts = if (st.isEmpty()) emptyList() else SplitPlan.byStarts(total, st.map { it.first })
                        }
                        3 -> {
                            val ps = PageSource.open(this, src, "ss_blank")
                            try {
                                val blank = BooleanArray(total)
                                for (i in 0 until minOf(total, ps.pageCount)) {
                                    cancel.check()
                                    val d = i + 1
                                    onUi { if (busy != null) busy = tr("Looking for blank pages… $d / $total", "Ищу пустые страницы… $d / $total") }
                                    val bm = ps.render(i, 220) ?: continue
                                    val small = android.graphics.Bitmap.createScaledBitmap(bm, PageCompareLogic.W, PageCompareLogic.H, true)
                                    val px = IntArray(PageCompareLogic.W * PageCompareLogic.H)
                                    small.getPixels(px, 0, PageCompareLogic.W, 0, 0, PageCompareLogic.W, PageCompareLogic.H)
                                    val g = ByteArray(px.size) { k -> (((px[k] shr 16 and 0xFF) * 299 + (px[k] shr 8 and 0xFF) * 587 + (px[k] and 0xFF) * 114) / 1000).toByte() }
                                    if (small !== bm) small.recycle()
                                    bm.recycle()
                                    blank[i] = PageCompareLogic.isBlank(PageCompareLogic.from(g), 1)
                                }
                                parts = if (blank.none { it }) emptyList() else SplitPlan.atBlanks(total, blank)
                            } finally {
                                Thread { ps.close() }.start()
                            }
                        }
                        else -> {
                            val maxB = (num * 1024 * 1024).toLong()
                            val list = ArrayList<SplitPlan.Part>()
                            val guess = SplitPlan.guessPages(f.length(), total, maxB)
                            var s = 0
                            while (s < total) {
                                cancel.check()
                                val d = s + 1
                                onUi { if (busy != null) busy = tr("Measuring parts… page $d / $total", "Измеряю части… страница $d / $total") }
                                var k = minOf(guess, total - s)
                                var best = 1
                                var tries = 0
                                var lastOk = 0
                                while (tries++ < 6) {
                                    save(doc, s, s + k - 1, tmp)
                                    val size = tmp.length()
                                    if (size <= maxB) {
                                        lastOk = k
                                        if (s + k >= total || size > maxB * 0.85) break
                                        val nk = SplitPlan.adjust(k, size, maxB, total - s)
                                        if (nk <= k) break
                                        k = nk
                                    } else {
                                        if (k == 1) { break }
                                        val nk = SplitPlan.adjust(k, size, maxB, total - s)
                                        k = if (nk >= k) k - 1 else nk
                                    }
                                }
                                best = if (lastOk > 0) lastOk else 1
                                list.add(SplitPlan.Part(s, s + best - 1))
                                s += best
                            }
                            parts = list
                        }
                    }
                    if (parts.size < 2) { code = 4; return@use }
                    ZipOutputStream(FileOutputStream(zipFile)).use { zip ->
                        for ((i, p) in parts.withIndex()) {
                            cancel.check()
                            val d = i + 1
                            onUi { if (busy != null) busy = tr("Saving part $d / ${parts.size}", "Сохраняю часть $d / ${parts.size}") }
                            save(doc, p.from, p.to, tmp)
                            zip.putNextEntry(ZipEntry(SplitPlan.partName(baseName, i, parts.size, titles[p.from])))
                            tmp.inputStream().use { it.copyTo(zip) }
                            zip.closeEntry()
                            made++
                        }
                    }
                }
                if (code == 0) contentResolver.openOutputStream(dest)?.use { o -> zipFile.inputStream().use { it.copyTo(o) } } ?: throw java.io.IOException("no output")
            } catch (e: JobCancelled) {
                code = -1
            } catch (e: InvalidPasswordException) {
                code = 1
            } catch (e: OutOfMemoryError) {
                code = 2
            } catch (e: Throwable) {
                Diag.handle(e)
                code = 3
            } finally {
                TempFiles.delete(f)
                TempFiles.delete(zipFile)
                TempFiles.delete(tmp)
            }
            val c = code
            val n = made
            onUi {
                busy = null
                if (cancel.cancelled || c == -1) return@onUi
                when (c) {
                    0 -> {
                        done = dest
                        doneNote = tr("$n files saved in one zip.", "Файлов в одном zip: $n.")
                        Toast.makeText(this, tr("Split done", "Разделено"), Toast.LENGTH_LONG).show()
                    }
                    1 -> note = tr("This PDF has a password. Remove it with Unlock first.", "Этот PDF закрыт паролем. Сначала сними пароль через Разблокировать.")
                    2 -> note = tr("This file is too big for the phone memory.", "Этот файл слишком большой для памяти телефона.")
                    4 -> note = when (m) {
                        2 -> tr("This PDF has no bookmarks to cut at, or only one part came out.", "В этом PDF нет закладок для разделения, или получилась одна часть.")
                        3 -> tr("No blank pages were found, so there is nothing to cut.", "Пустых страниц нет, разделять нечего.")
                        else -> tr("With this number everything stays in one file. Try a smaller number.", "С этим числом всё остаётся одним файлом. Введите число меньше.")
                    }
                    else -> note = tr("The PDF could not be split.", "Не удалось разделить PDF.")
                }
            }
        }.start()
    }

    private fun share() {
        val u = done ?: return
        try {
            val i = Intent(Intent.ACTION_SEND)
            i.type = "application/zip"
            i.putExtra(Intent.EXTRA_STREAM, u)
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(i, null))
        } catch (e: Exception) {
            Toast.makeText(this, tr("Could not share the file.", "Не удалось отправить файл."), Toast.LENGTH_LONG).show()
        }
    }

    @Composable
    private fun Screen() {
        val c = Ink.colors
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding()) {
            ScTopBar(tr("Smart Split", "Умное разделение")) { if (busy == null) finish() }
            if (failed) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    InkText(tr("This file could not be read.", "Не удалось прочитать этот файл."), size = 16, color = c.subtle, align = TextAlign.Center)
                }
                return@Column
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
                InkText(baseName, size = 17, weight = FontWeight.Bold, color = c.text)
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScChip(tr("Every N pages", "Каждые N страниц"), selected = mode == 0) { mode = 0; note = "" }
                    ScChip(tr("By file size", "По размеру"), selected = mode == 1) { mode = 1; note = "" }
                    ScChip(tr("By bookmarks", "По закладкам"), selected = mode == 2) { mode = 2; note = "" }
                    ScChip(tr("At blank pages", "По пустым страницам"), selected = mode == 3) { mode = 3; note = "" }
                }
                Spacer(Modifier.height(12.dp))
                InkText(
                    when (mode) {
                        0 -> tr("Every part gets this many pages.", "В каждой части будет столько страниц.")
                        1 -> tr("Every part stays under this size in MB. Good for email limits.", "Каждая часть будет меньше этого размера в МБ. Удобно для почты.")
                        2 -> tr("A new file starts at each top level bookmark, named after it.", "Новый файл начинается с каждой закладки верхнего уровня, с её названием.")
                        else -> tr("Cuts where a blank page is. The blank pages are left out.", "Режет там, где пустая страница. Пустые страницы не попадают в файлы.")
                    },
                    size = 14, color = c.subtle
                )
                if (mode <= 1) {
                    Spacer(Modifier.height(10.dp))
                    ToolField(amount, { amount = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(6) }, if (mode == 0) tr("Pages per part", "Страниц в части") else tr("Size in MB", "Размер в МБ"))
                }
                Spacer(Modifier.height(16.dp))
                InkButton(tr("Split and save zip", "Разделить и сохранить zip"), { if (busy == null) saver.launch("$baseName-split.zip") }, Modifier.fillMaxWidth())
                if (done != null) {
                    Spacer(Modifier.height(18.dp))
                    InkText(tr("Done 🌷", "Готово 🌷"), size = 16, weight = FontWeight.Bold, color = c.text)
                    InkText(doneNote, size = 14, color = c.subtle, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
                    InkButton(tr("Share", "Поделиться"), { share() }, Modifier.fillMaxWidth())
                }
                if (note.isNotEmpty()) InkText(note, size = 13, color = c.error, modifier = Modifier.padding(top = 14.dp))
            }
        }
    }

    companion object {
        fun open(a: Activity, uri: Uri) {
            val i = Intent(a, SmartSplitActivity::class.java)
            i.data = uri
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.startActivity(i)
        }
    }
}
