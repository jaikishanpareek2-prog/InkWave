package com.inkwave.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import java.io.File

/**
 * Compare two PDFs: finds what words were added, removed or changed, lists the changes and marks them on the pages.
 * Text PDFs are read directly, scans on the phone. The full version can also write a short summary (internet, your own service).
 */
class CompareActivity : ComponentActivity() {
    private var state by mutableStateOf(0) // 0 choose, 1 result, 2 problem
    private var busy by mutableStateOf<String?>(null)
    private var oldUri by mutableStateOf<Uri?>(null)
    private var newUri by mutableStateOf<Uri?>(null)
    private var oldName by mutableStateOf("")
    private var newName by mutableStateOf("")
    private var problem by mutableStateOf("")
    private var ignoreFine by mutableStateOf(false)
    private var view by mutableStateOf(0) // 0 changes, 1 old, 2 new
    private var pageOld by mutableStateOf(0)
    private var pageNew by mutableStateOf(0)
    private var shot by mutableStateOf<Bitmap?>(null)
    private var hunks by mutableStateOf<List<DiffLogic.Hunk>>(emptyList())
    private var tooMany by mutableStateOf(false)
    private var note by mutableStateOf("")
    private var scannedNote by mutableStateOf(false)
    private var cutNote by mutableStateOf(false)
    private var summary by mutableStateOf("")
    private var aiUrl by mutableStateOf("")
    private var aiKey by mutableStateOf("")
    private var aiModel by mutableStateOf("")
    private var oldMarks by mutableStateOf<Map<Int, List<RedactLogic.Box>>>(emptyMap())
    private var newMarks by mutableStateOf<Map<Int, List<RedactLogic.Box>>>(emptyMap())
    private var savedUri by mutableStateOf<Uri?>(null)
    private var job: JobCancel? = null
    private var srcOld: PageSource? = null
    private var srcNew: PageSource? = null
    private var docOld: PdfWords.Doc? = null
    private var docNew: PdfWords.Doc? = null

    private val pickOld = registerForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) { oldUri = u; oldName = nameOf(u) }
    }
    private val pickNew = registerForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) { newUri = u; newName = nameOf(u) }
    }
    private val reportSaver = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { u ->
        if (u != null) saveReport(u)
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        inkWindow()
        val p = getSharedPreferences("compare_ai", Context.MODE_PRIVATE)
        aiUrl = p.getString("url", "") ?: ""
        val locked = p.getString("key_enc", null)
        val legacy = p.getString("key", "") ?: ""
        aiKey = if (locked != null) (SecretBox.unlock(locked) ?: "") else legacy
        if (locked == null && legacy.isNotEmpty()) {
            // an older version kept the key as plain text: lock it now
            val l = SecretBox.lock(legacy)
            if (l != null) p.edit().putString("key_enc", l).remove("key").apply()
        }
        aiModel = p.getString("model", "") ?: ""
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
        srcOld?.close()
        srcNew?.close()
        super.onDestroy()
    }

    private fun nameOf(u: Uri): String {
        try {
            contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) return it.getString(0).orEmpty().ifBlank { "PDF" }
            }
        } catch (e: Exception) {
        }
        return u.lastPathSegment ?: "PDF"
    }

    private fun key(s: String): String =
        if (ignoreFine) s.lowercase().trim { !it.isLetterOrDigit() }.ifEmpty { s } else s

    private fun compare() {
        val a = oldUri ?: return
        val b = newUri ?: return
        if (busy != null) return
        val cancel = JobCancel()
        job = cancel
        busy = tr("Opening the files…", "Открываю файлы…")
        Thread {
            var st = 1
            var msg = ""
            var po: PageSource? = null
            var pn: PageSource? = null
            var d1: PdfWords.Doc? = null
            var d2: PdfWords.Doc? = null
            try {
                val s1 = PageSource.open(this, a, "cmp_old")
                po = s1
                val s2 = PageSource.open(this, b, "cmp_new")
                pn = s2
                val label = { which: String, whichRu: String -> { n: Int, t: Int, scan: Boolean ->
                    onUi {
                        if (busy != null) busy = if (scan) tr("Reading scanned pages of $which… $n / $t", "Читаю сканы ($whichRu)… $n / $t")
                        else tr("Reading $which… $n / $t", "Читаю $whichRu… $n / $t")
                    }
                } }
                d1 = PdfWords.extract(this, s1, cancel, label("the old file", "старый файл"))
                d2 = PdfWords.extract(this, s2, cancel, label("the new file", "новый файл"))
            } catch (e: JobCancelled) {
                st = -1
            } catch (e: PageSource.Locked) {
                st = 2; msg = tr("One of the files has a password. Remove it with Unlock first.", "Один из файлов закрыт паролем. Сначала сними пароль через Разблокировать.")
            } catch (e: InvalidPasswordException) {
                st = 2; msg = tr("One of the files has a password. Remove it with Unlock first.", "Один из файлов закрыт паролем. Сначала сними пароль через Разблокировать.")
            } catch (e: Throwable) { Diag.handle(e);
                st = 2; msg = tr("One of the files could not be read.", "Один из файлов не удалось прочитать.")
            }
            val fo = po
            val fn = pn
            val g1 = d1
            val g2 = d2
            val fst = st
            onUi {
                if (cancel.cancelled || fst == -1) {
                    fo?.close(); fn?.close()
                    return@onUi
                }
                busy = null
                if (fst != 1 || fo == null || fn == null || g1 == null || g2 == null) {
                    fo?.close(); fn?.close()
                    problem = msg
                    state = 2
                    return@onUi
                }
                srcOld?.close(); srcNew?.close()
                srcOld = fo; srcNew = fn
                docOld = g1; docNew = g2
                scannedNote = g1.scannedPages + g2.scannedPages > 0
                cutNote = g1.cut || g2.cut
                summary = ""
                note = ""
                runDiff()
                view = 0
                pageOld = 0; pageNew = 0
                state = 1
                loadShot()
            }
        }.start()
    }

    private fun runDiff() {
        val d1 = docOld ?: return
        val d2 = docNew ?: return
        val r = DiffLogic.diff(d1.toks.map { key(it.text) }, d2.toks.map { key(it.text) })
        hunks = r.hunks
        tooMany = r.tooMany
        oldMarks = DiffLogic.marks(d1.toks, r.hunks.filter { it.oldTo > it.oldFrom }.map { it.oldFrom until it.oldTo })
        newMarks = DiffLogic.marks(d2.toks, r.hunks.filter { it.newTo > it.newFrom }.map { it.newFrom until it.newTo })
    }

    private fun loadShot() {
        val v = view
        if (v == 0) { shot = null; return }
        val src = if (v == 1) srcOld else srcNew
        val i = if (v == 1) pageOld else pageNew
        shot = null
        Thread {
            val bm = try { src?.render(i, 1400) } catch (e: Throwable) { Diag.handle(e); null }
            onUi { if (view == v && (if (v == 1) pageOld else pageNew) == i) shot = bm }
        }.start()
    }

    private fun setView(v: Int, page: Int = -1) {
        view = v
        if (page >= 0) { if (v == 1) pageOld = page else if (v == 2) pageNew = page }
        loadShot()
    }

    private fun step(delta: Int) {
        val src = if (view == 1) srcOld else srcNew
        val max = (src?.pageCount ?: 1) - 1
        if (view == 1) pageOld = (pageOld + delta).coerceIn(0, max) else pageNew = (pageNew + delta).coerceIn(0, max)
        loadShot()
    }

    private fun nextChange(dir: Int) {
        val marks = if (view == 1) oldMarks else newMarks
        val cur = if (view == 1) pageOld else pageNew
        val keys = marks.keys.sorted()
        val t = if (dir > 0) keys.firstOrNull { it > cur } else keys.lastOrNull { it < cur }
        if (t == null) {
            Toast.makeText(this, tr("No more changes in this direction", "В эту сторону изменений больше нет"), Toast.LENGTH_SHORT).show()
            return
        }
        if (view == 1) pageOld = t else pageNew = t
        loadShot()
    }

    private fun reportText(): String {
        val o = docOld?.toks ?: emptyList()
        val n = docNew?.toks ?: emptyList()
        return DiffLogic.report(oldName, newName, o, n, hunks, tooMany, tr("en", "ru") == "ru")
    }

    private fun saveReport(u: Uri) {
        val cancel = JobCancel()
        job = cancel
        busy = tr("Making the report…", "Создаю отчёт…")
        val text = reportText()
        Thread {
            var ok = false
            val f = TempFiles.fresh(cacheDir, "cmp_report", ".pdf")
            try {
                if (TextPdf.make(this, text, f) { cancel.cancelled }) {
                    (contentResolver.openOutputStream(u) ?: throw java.io.IOException("no output")).use { o -> f.inputStream().use { it.copyTo(o) } }
                    ok = true
                }
            } catch (e: Throwable) { Diag.handle(e);
                ok = false
            } finally {
                TempFiles.delete(f)
            }
            onUi {
                if (cancel.cancelled) return@onUi
                busy = null
                if (ok) savedUri = u else Toast.makeText(this, tr("Could not save the report", "Не удалось сохранить отчёт"), Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    private fun summarize() {
        if (busy != null || hunks.isEmpty()) return
        getSharedPreferences("compare_ai", Context.MODE_PRIVATE).edit().putString("url", aiUrl).also { ed ->
            val l = if (aiKey.isEmpty()) null else SecretBox.lock(aiKey)
            if (l != null) ed.putString("key_enc", l).remove("key") else ed.remove("key_enc").remove("key")
        }.putString("model", aiModel).apply()
        val cancel = JobCancel()
        job = cancel
        busy = tr("Writing the summary…", "Пишу краткое описание…")
        val text = reportText()
        val ru = tr("en", "ru") == "ru"
        val u = aiUrl
        val k = aiKey
        val m = aiModel
        Thread {
            val r = try { CompareOnline.summarize(text, ru, u, k, m) } catch (e: Throwable) { Diag.handle(e); TranslateLogic.Reply(null, TranslateLogic.Reply.NETWORK) }
            onUi {
                if (cancel.cancelled) return@onUi
                busy = null
                val t = r.text
                if (t != null) { summary = t; note = "" } else {
                    note = when (r.error) {
                        TranslateLogic.Reply.LIMIT -> tr("The service has reached its limit. Try later.", "Сервис достиг лимита. Попробуйте позже.")
                        TranslateLogic.Reply.REFUSED -> tr("The service did not accept the request. Check the address, the key and the model name.", "Сервис не принял запрос. Проверьте адрес, ключ и название модели.")
                        else -> tr("Could not reach the service. Check the internet.", "Не удалось связаться с сервисом. Проверьте интернет.")
                    }
                }
            }
        }.start()
    }

    @Composable
    private fun Screen() {
        val c = Ink.colors
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding().imePadding()) {
            ScTopBar(tr("Compare PDFs", "Сравнение PDF")) { if (busy == null) finish() }
            when (state) {
                0 -> Choose()
                1 -> Result()
                else -> Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        InkText(problem, size = 16, color = c.subtle, align = TextAlign.Center)
                        Spacer(Modifier.height(14.dp))
                        ScChip(tr("Back", "Назад")) { state = 0 }
                    }
                }
            }
        }
    }

    @Composable
    private fun Choose() {
        val c = Ink.colors
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            InkText(tr("Pick the older and the newer version of a document. I find the words that were added, removed or changed.", "Выберите старую и новую версии документа. Я найду добавленные, удалённые и изменённые слова."), size = 15, color = c.text, modifier = Modifier.padding(top = 8.dp, bottom = 16.dp))
            InkText(tr("Old version", "Старая версия"), size = 13, weight = FontWeight.Bold, color = c.subtle, modifier = Modifier.padding(bottom = 6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ScChip(if (oldUri == null) tr("Choose a PDF", "Выбрать PDF") else tr("Change", "Другой")) { pickOld.launch(arrayOf("application/pdf")) }
                if (oldUri != null) InkText(oldName, size = 14, color = c.text, maxLines = 2, modifier = Modifier.weight(1f))
            }
            InkText(tr("New version", "Новая версия"), size = 13, weight = FontWeight.Bold, color = c.subtle, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ScChip(if (newUri == null) tr("Choose a PDF", "Выбрать PDF") else tr("Change", "Другой")) { pickNew.launch(arrayOf("application/pdf")) }
                if (newUri != null) InkText(newName, size = 14, color = c.text, maxLines = 2, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(16.dp))
            ScSwitchRow(tr("Ignore capital letters and punctuation", "Не учитывать заглавные буквы и знаки"), ignoreFine) { ignoreFine = it }
            Spacer(Modifier.height(16.dp))
            InkButton(tr("Compare", "Сравнить"), {
                if (oldUri == null || newUri == null) Toast.makeText(this@CompareActivity, tr("Choose both files first", "Сначала выберите оба файла"), Toast.LENGTH_SHORT).show()
                else compare()
            }, Modifier.fillMaxWidth())
            InkText(tr("Up to ${PdfWords.MAX_PAGES} pages of each file are compared. Text PDFs are read directly; scans are read on your phone as English and Russian, which is less exact.", "Сравниваются до ${PdfWords.MAX_PAGES} страниц каждого файла. Текстовые PDF читаются напрямую, сканы читаются на телефоне как английский и русский, это менее точно."), size = 12, color = c.subtle, modifier = Modifier.padding(top = 10.dp))
            Spacer(Modifier.height(30.dp))
        }
    }

    @Composable
    private fun Result() {
        val c = Ink.colors
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScChip(tr("Changes", "Изменения"), selected = view == 0) { setView(0) }
                ScChip(tr("Old pages", "Старые страницы"), selected = view == 1) { setView(1) }
                ScChip(tr("New pages", "Новые страницы"), selected = view == 2) { setView(2) }
            }
            Spacer(Modifier.height(8.dp))
            if (view == 0) Changes() else Pages()
        }
    }

    @Composable
    private fun androidx.compose.foundation.layout.ColumnScope.Changes() {
        val c = Ink.colors
        val o = docOld?.toks ?: emptyList()
        val n = docNew?.toks ?: emptyList()
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Column {
                    if (hunks.isEmpty()) {
                        InkText(tr("No differences in the text were found.", "Различий в тексте не найдено."), size = 16, weight = FontWeight.Bold, color = c.text)
                    } else {
                        InkText(
                            tr("${hunks.size} changes: ${DiffLogic.addedWords(hunks)} words added, ${DiffLogic.removedWords(hunks)} removed", "Изменений: ${hunks.size}. Добавлено слов: ${DiffLogic.addedWords(hunks)}, удалено: ${DiffLogic.removedWords(hunks)}"),
                            size = 16, weight = FontWeight.Bold, color = c.text
                        )
                    }
                    if (tooMany) InkText(tr("The files differ so much that the words could not be matched one by one.", "Файлы сильно различаются, слова не удалось сопоставить по одному."), size = 12, color = c.error, modifier = Modifier.padding(top = 4.dp))
                    if (scannedNote) InkText(tr("Some pages were read from scans, so small differences may be reading mistakes.", "Часть страниц прочитана со сканов, мелкие различия могут быть ошибками чтения."), size = 12, color = c.subtle, modifier = Modifier.padding(top = 4.dp))
                    if (cutNote) InkText(tr("Only the first ${PdfWords.MAX_PAGES} pages of a long file were compared.", "Из длинного файла сравнены только первые ${PdfWords.MAX_PAGES} страниц."), size = 12, color = c.subtle, modifier = Modifier.padding(top = 4.dp))
                    Spacer(Modifier.height(6.dp))
                    ScSwitchRow(tr("Ignore capital letters and punctuation", "Не учитывать заглавные буквы и знаки"), ignoreFine) { ignoreFine = it; runDiff() }
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScChip(tr("Save report PDF", "Сохранить отчёт PDF")) {
                            if (busy == null) reportSaver.launch((oldName.substringBeforeLast('.') + "_vs_" + newName.substringBeforeLast('.')).replace(Regex("[^A-Za-z0-9А-Яа-яЁё]+"), "_").trim('_') + ".pdf")
                        }
                        ScChip(tr("New files", "Другие файлы")) { state = 0 }
                    }
                    if (CompareOnline.available && hunks.isNotEmpty()) Summary()
                }
            }
            itemsIndexed(hunks) { k, h ->
                val po = DiffLogic.pageOf(o, h.oldFrom, h.oldTo)
                val pn = DiffLogic.pageOf(n, h.newFrom, h.newTo)
                val label = when (h.kind) {
                    DiffLogic.Kind.ADDED -> tr("Added", "Добавлено")
                    DiffLogic.Kind.REMOVED -> tr("Removed", "Удалено")
                    DiffLogic.Kind.CHANGED -> tr("Changed", "Изменено")
                }
                val tone = when (h.kind) {
                    DiffLogic.Kind.ADDED -> Color(0xFF2E7D32)
                    DiffLogic.Kind.REMOVED -> Color(0xFFC62828)
                    DiffLogic.Kind.CHANGED -> Color(0xFFB26A00)
                }
                Column(
                    Modifier.fillMaxWidth().background(c.surface2, Ink.shapes.chip).scTap {
                        if (h.kind == DiffLogic.Kind.REMOVED) setView(1, po) else setView(2, pn)
                    }.padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        InkText("${k + 1}. $label", size = 14, weight = FontWeight.Bold, color = tone, modifier = Modifier.weight(1f))
                        InkText(tr("old p. ${po + 1}, new p. ${pn + 1}", "стар. ${po + 1}, нов. ${pn + 1}"), size = 12, color = c.subtle)
                    }
                    if (h.oldTo > h.oldFrom) InkText(tr("Was: ", "Было: ") + DiffLogic.snippet(o, h.oldFrom, h.oldTo), size = 14, color = c.text, maxLines = 4, modifier = Modifier.padding(top = 4.dp))
                    if (h.newTo > h.newFrom) InkText(tr("Now: ", "Стало: ") + DiffLogic.snippet(n, h.newFrom, h.newTo), size = 14, color = c.text, maxLines = 4, modifier = Modifier.padding(top = 4.dp))
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    @Composable
    private fun Summary() {
        val c = Ink.colors
        Column(Modifier.padding(top = 14.dp)) {
            InkText(tr("Short summary (uses the internet)", "Краткое описание (нужен интернет)"), size = 13, weight = FontWeight.Bold, color = c.subtle)
            Spacer(Modifier.height(6.dp))
            ScField(aiUrl, { aiUrl = it }, tr("Service address, like https://api.openai.com/v1", "Адрес сервиса, например https://api.openai.com/v1"), Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            ScField(aiKey, { aiKey = it }, tr("Key", "Ключ"), Modifier.fillMaxWidth(), password = true)
            Spacer(Modifier.height(6.dp))
            ScField(aiModel, { aiModel = it }, tr("Model name", "Название модели"), Modifier.fillMaxWidth())
            InkText(tr("Only the list of changed passages is sent to the service you set up, never the pages. The key stays on this phone.", "Сервису, который вы указали, отправляется только список изменённых фрагментов, страницы не отправляются. Ключ хранится на этом телефоне."), size = 12, color = c.subtle, modifier = Modifier.padding(top = 4.dp))
            Row(Modifier.padding(top = 8.dp)) { ScChip(tr("Write summary", "Описать изменения")) { summarize() } }
            if (note.isNotEmpty()) InkText(note, size = 13, color = c.error, modifier = Modifier.padding(top = 6.dp))
            if (summary.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                ScArea(summary, { summary = it }, tr("Summary", "Описание"), minHeight = 100, maxHeight = 260)
                InkText(tr("A written summary can be wrong. The list below is exact.", "Описание может быть неточным. Список ниже точный."), size = 12, color = c.subtle, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }

    @Composable
    private fun androidx.compose.foundation.layout.ColumnScope.Pages() {
        val c = Ink.colors
        val old = view == 1
        val page = if (old) pageOld else pageNew
        val marks = (if (old) oldMarks else newMarks)[page].orEmpty()
        val count = (if (old) srcOld else srcNew)?.pageCount ?: 1
        val tone = if (old) Color(0x66E53935) else Color(0x6643A047)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            val bm = shot
            if (bm == null) {
                InkText(tr("Loading the page…", "Загружаю страницу…"), size = 14, color = c.subtle)
            } else {
                val ar = bm.width.toFloat() / bm.height.toFloat()
                val fitW = if (maxWidth < maxHeight * ar) maxWidth else maxHeight * ar
                Box(Modifier.width(fitW).height(fitW / ar)) {
                    Image(
                        bm.asImageBitmap(), null, Modifier.fillMaxSize().semantics { contentDescription = (if (old) tr("Old page ", "Старая страница ") else tr("New page ", "Новая страница ")) + (page + 1) },
                        contentScale = ContentScale.FillBounds
                    )
                    Canvas(Modifier.fillMaxSize()) {
                        // colour is not the only sign: old words get a dashed frame, new words a solid frame
                        val edge = tone.copy(alpha = 1f)
                        val dash = if (old) androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 7f)) else null
                        for (x in marks) {
                            val tl = Offset(x.l * size.width, x.t * size.height)
                            val sz = Size((x.r - x.l) * size.width, (x.b - x.t) * size.height)
                            drawRect(tone, tl, sz)
                            drawRect(edge, tl, sz, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f, pathEffect = dash))
                        }
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().heightIn(max = 190.dp).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScChip(tr("Back", "Назад")) { step(-1) }
                InkText(tr("Page ${page + 1} of $count", "Страница ${page + 1} из $count"), size = 14, weight = FontWeight.Bold)
                ScChip(tr("Next", "Дальше")) { step(1) }
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScChip(tr("Previous change", "Прошлое изменение")) { nextChange(-1) }
                ScChip(tr("Next change", "Следующее изменение")) { nextChange(1) }
            }
            InkText(
                if (old) tr("Red marks with a dashed frame are words that are gone in the new file.", "Красные отметки с пунктирной рамкой: слова, которых нет в новом файле.")
                else tr("Green marks with a solid frame are words that are new.", "Зелёные отметки со сплошной рамкой: новые слова."),
                size = 12, color = c.subtle, modifier = Modifier.padding(top = 6.dp)
            )
            if (marks.isEmpty() && ((if (old) docOld else docNew)?.scannedPages ?: 0) > 0) InkText(tr("Scanned pages are marked from the reading on your phone.", "Сканы отмечаются по результату чтения на телефоне."), size = 12, color = c.subtle)
        }
    }

    companion object {
        fun open(a: Activity) {
            a.startActivity(Intent(a, CompareActivity::class.java))
        }
    }
}
