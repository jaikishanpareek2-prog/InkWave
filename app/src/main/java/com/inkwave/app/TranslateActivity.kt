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
import androidx.compose.foundation.layout.imePadding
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
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.io.FileOutputStream

/**
 * Translate document: finds the text of a PDF, scan or photo (reading scans on the phone), lets the person fix it,
 * translates it (full version, internet) and saves the result as text or PDF. The free version stops after the reading.
 */
class TranslateActivity : ComponentActivity() {
    private var state by mutableStateOf(0) // 0 loading, 1 ready, 2 no text, 3 locked, 4 failed
    private var busy by mutableStateOf<String?>(null)
    private var src by mutableStateOf("")
    private var out by mutableStateOf("")
    private var from by mutableStateOf("auto")
    private var to by mutableStateOf("en")
    private var engine by mutableStateOf(0)
    private var server by mutableStateOf("")
    private var key by mutableStateOf("")
    private var note by mutableStateOf("")
    private var cutNote by mutableStateOf(false)
    private var scanned by mutableStateOf(false)
    private var savedUri by mutableStateOf<Uri?>(null)
    private var job: JobCancel? = null
    private var baseName = "document"
    private var uri: Uri? = null

    private val textSaver = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { u ->
        if (u != null) {
            try {
                contentResolver.openOutputStream(u)?.use { it.write(shown().toByteArray(Charsets.UTF_8)) }
                Toast.makeText(this, tr("Saved", "Сохранено"), Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, tr("Could not save", "Не удалось сохранить"), Toast.LENGTH_LONG).show()
            }
        }
    }
    private val pdfSaver = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { u ->
        if (u != null) writePdf(u)
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        val p = getSharedPreferences("translate", Context.MODE_PRIVATE)
        engine = p.getInt("engine", if (TranslateOnline.available) TranslateOnline.ENGINE_GOOGLE else 0)
        server = p.getString("server", "") ?: ""
        key = p.getString("key", "") ?: ""
        to = p.getString("to", null) ?: (if (java.util.Locale.getDefault().language == "ru") "ru" else "en")
        if (TranslateLogic.lang(to) == null) to = "en"
        uri = intent.data
        val u = uri
        if (u == null) state = 4 else load(u)
        setContent {
            InkWaveTheme(ThemeStore.load(LocalContext.current)) {
                InkSystemBars()
                BackHandler { if (busy == null) finish() else job?.cancel() }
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

    private fun persist() {
        getSharedPreferences("translate", Context.MODE_PRIVATE).edit()
            .putInt("engine", engine).putString("server", server).putString("key", key).putString("to", to).apply()
    }

    private fun shown(): String = out.ifBlank { src }

    private fun readLang(sample: String): String {
        val l = TranslateLogic.lang(from)?.tess
        if (l != null) return l
        if (from != "auto" || sample.isBlank()) return "eng+rus"
        return TranslateLogic.guessReadCode(sample)
    }

    private fun load(u: Uri) {
        val cancel = JobCancel()
        job = cancel
        busy = tr("Reading the text…", "Читаю текст…")
        state = 0
        Thread {
            var st = 4
            var text = ""
            var cut = false
            var wasScanned = false
            try {
                try {
                    contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) baseName = it.getString(0).orEmpty().substringBeforeLast('.').ifBlank { "document" }
                    }
                } catch (e: Exception) {
                }
                val mime = contentResolver.getType(u) ?: ""
                if (mime.startsWith("image/")) {
                    wasScanned = true
                    val bm = PhotoLoad.decode(this, u, 2200, 0)
                    if (bm != null) {
                        text = OcrKit.readText(this, bm, readLang(""), false)
                        bm.recycle()
                    }
                    st = if (text.isBlank()) 2 else 1
                } else {
                    val f = TempFiles.fresh(cacheDir, "tr_src", ".pdf")
                    try {
                        contentResolver.openInputStream(u)?.use { i -> FileOutputStream(f).use { o -> i.copyTo(o) } } ?: throw java.io.IOException("no input")
                        PDFBoxResourceLoader.init(applicationContext)
                        val pages = ArrayList<String>()
                        PDDocument.load(f).use { doc ->
                            val total = doc.numberOfPages
                            val n = minOf(total, MAX_PAGES)
                            if (total > n) cut = true
                            val ts = PDFTextStripper()
                            for (p in 1..n) {
                                cancel.check()
                                runOnUiThread { if (busy != null) busy = tr("Reading the text… $p / $n", "Читаю текст… $p / $n") }
                                ts.startPage = p
                                ts.endPage = p
                                pages.add(ts.getText(doc).trim())
                            }
                        }
                        val need = pages.indices.filter { pages[it].length < 20 }
                        if (need.isNotEmpty()) {
                            wasScanned = true
                            val pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
                            val r = PdfRenderer(pfd)
                            try {
                                val sample = pages.filter { it.length >= 20 }.joinToString(" ")
                                for ((k, idx) in need.withIndex()) {
                                    cancel.check()
                                    runOnUiThread { if (busy != null) busy = tr("Reading scanned pages… ${k + 1} / ${need.size}", "Читаю сканы… ${k + 1} / ${need.size}") }
                                    val pg = r.openPage(idx)
                                    try {
                                        val sz = PdfImport.pixelSize(pg.width, pg.height, 2000)
                                        val bm = Bitmap.createBitmap(sz[0], sz[1], Bitmap.Config.ARGB_8888)
                                        bm.eraseColor(android.graphics.Color.WHITE)
                                        pg.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                        pages[idx] = OcrKit.readText(this, bm, readLang(sample), false)
                                        bm.recycle()
                                    } finally {
                                        pg.close()
                                    }
                                }
                            } finally {
                                r.close()
                            }
                        }
                        text = pages.filter { it.isNotBlank() }.joinToString("\n\n")
                        st = if (text.isBlank()) 2 else 1
                    } finally {
                        TempFiles.delete(f)
                    }
                }
                if (text.length > MAX_CHARS) { text = text.substring(0, MAX_CHARS); cut = true }
            } catch (e: JobCancelled) {
                st = -1
            } catch (e: InvalidPasswordException) {
                st = 3
            } catch (e: Throwable) { Diag.handle(e);
                st = 4
            }
            runOnUiThread {
                if (cancel.cancelled) {
                    if (state == 0) finish()
                    return@runOnUiThread
                }
                busy = null
                src = text
                out = ""
                cutNote = cut
                scanned = wasScanned
                state = if (st < 0) 4 else st
            }
        }.start()
    }

    private fun translate() {
        if (busy != null) return
        if (src.isBlank()) return
        if (from == to) {
            note = tr("Choose two different languages.", "Выберите разные языки.")
            return
        }
        persist()
        note = ""
        val paras = TranslateLogic.paragraphs(src)
        val max = if (engine == TranslateOnline.ENGINE_PUBLIC) TranslateLogic.MYMEMORY_CHUNK else if (engine == TranslateOnline.ENGINE_GOOGLE) 1500 else TranslateLogic.LIBRE_CHUNK
        val pieces = paras.map { TranslateLogic.chunk(it, max) }
        val total = pieces.sumOf { it.size }
        val cancel = JobCancel()
        job = cancel
        val eng = engine
        val srv = server
        val k = key
        val f = from
        val t = to
        busy = tr("Translating… 0 / $total", "Перевожу… 0 / $total")
        Thread {
            var err = 0
            val sb = StringBuilder()
            var done = 0
            try {
                for (ps in pieces) {
                    val parts = ArrayList<String>()
                    for (p in ps) {
                        cancel.check()
                        val r = TranslateOnline.translate(p, f, t, eng, srv, k)
                        val txt = r.text
                        if (txt == null) { err = r.error; break }
                        parts.add(txt.trim())
                        done++
                        val d = done
                        runOnUiThread { if (busy != null) busy = tr("Translating… $d / $total", "Перевожу… $d / $total") }
                        if (eng == TranslateOnline.ENGINE_PUBLIC || eng == TranslateOnline.ENGINE_GOOGLE) Thread.sleep(150)
                    }
                    if (err != 0) break
                    if (sb.isNotEmpty()) sb.append("\n\n")
                    sb.append(parts.joinToString(" "))
                }
            } catch (e: JobCancelled) {
                err = -1
            } catch (e: Throwable) { Diag.handle(e);
                err = TranslateLogic.Reply.NETWORK
            }
            runOnUiThread {
                if (cancel.cancelled || err == -1) return@runOnUiThread
                busy = null
                if (err == 0) {
                    out = sb.toString()
                    note = ""
                } else {
                    note = when (err) {
                        TranslateLogic.Reply.LIMIT -> tr("The service has reached its limit. Try later, or use your own server.", "Сервис достиг лимита. Попробуйте позже или используйте свой сервер.")
                        TranslateLogic.Reply.REFUSED -> tr("The service did not accept the request. Check the server address, the key and the languages.", "Сервис не принял запрос. Проверьте адрес сервера, ключ и языки.")
                        else -> tr("Could not reach the translation service. Check the internet.", "Не удалось связаться с сервисом перевода. Проверьте интернет.")
                    }
                }
            }
        }.start()
    }

    private fun pdfName(): String =
        baseName.replace(Regex("[^A-Za-z0-9А-Яа-яЁё]+"), "_").trim('_').ifBlank { "document" } + (if (out.isNotBlank()) "_" + to else "_text") + ".pdf"

    private fun writePdf(u: Uri) {
        val text = shown()
        val cancel = JobCancel()
        job = cancel
        busy = tr("Making the PDF…", "Создаю PDF…")
        Thread {
            var ok = false
            val f = TempFiles.fresh(cacheDir, "tr_out", ".pdf")
            try {
                if (TextPdf.make(this, text, f) { cancel.cancelled }) {
                    contentResolver.openOutputStream(u)?.use { o -> f.inputStream().use { it.copyTo(o) } }
                    ok = true
                }
            } catch (e: Throwable) { Diag.handle(e);
                ok = false
            } finally {
                TempFiles.delete(f)
            }
            runOnUiThread {
                if (cancel.cancelled) return@runOnUiThread
                busy = null
                if (ok) savedUri = u else Toast.makeText(this, tr("Could not save the PDF", "Не удалось сохранить PDF"), Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    private fun share() {
        try {
            val i = Intent(Intent.ACTION_SEND)
            i.type = "text/plain"
            i.putExtra(Intent.EXTRA_TEXT, shown())
            startActivity(Intent.createChooser(i, tr("Share", "Поделиться")))
        } catch (e: Exception) {
        }
    }

    private fun copy() {
        val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("InkWave", shown()))
        Toast.makeText(this, tr("Copied", "Скопировано"), Toast.LENGTH_SHORT).show()
    }

    @Composable
    private fun Screen() {
        val c = Ink.colors
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding().imePadding()) {
            ScTopBar(tr("Translate document", "Перевод документа")) { if (busy == null) finish() }
            when (state) {
                1 -> Body()
                2 -> Message(tr("No text was found. For a photo or a scan, try a sharper picture with good light.", "Текст не найден. Для фото или скана попробуйте более чёткий снимок при хорошем свете."))
                3 -> Message(tr("This PDF has a password. Remove it with Unlock first.", "Этот PDF закрыт паролем. Сначала сними пароль через Разблокировать."))
                4 -> Message(tr("This file could not be read.", "Не удалось прочитать этот файл."))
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
    private fun Label(t: String) {
        InkText(t, size = 13, weight = FontWeight.Bold, color = Ink.colors.subtle, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
    }

    @Composable
    private fun Body() {
        val c = Ink.colors
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            Label(tr("Text found (you can fix it)", "Найденный текст (можно исправить)"))
            ScArea(src, { src = it; out = ""; note = "" }, tr("Text", "Текст"))
            InkText(tr("${src.length} characters", "Знаков: ${src.length}"), size = 12, color = c.subtle, modifier = Modifier.padding(top = 4.dp))
            if (cutNote) InkText(tr("The document is long, so only the first part was read.", "Документ длинный, прочитана только первая часть."), size = 12, color = c.subtle)
            if (scanned) {
                Row(Modifier.padding(top = 8.dp)) {
                    ScChip(tr("Read again", "Прочитать снова")) { uri?.let { load(it) } }
                }
                InkText(tr("Scans are read on your phone as English and Russian. Pick the language below first if the text looks wrong.", "Сканы читаются на телефоне как английский и русский. Если текст неверный, сначала выберите язык ниже."), size = 12, color = c.subtle, modifier = Modifier.padding(top = 4.dp))
            }
            Label(tr("From", "С языка"))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScChip(tr("Auto", "Авто"), selected = from == "auto") { from = "auto" }
                for (l in TranslateLogic.LANGS) ScChip(tr(l.en, l.ru), selected = from == l.code) { from = l.code }
            }
            Label(tr("To", "На язык"))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (l in TranslateLogic.LANGS) ScChip(tr(l.en, l.ru), selected = to == l.code) { to = l.code; persist() }
            }
            if (TranslateOnline.available) {
                Label(tr("Service", "Сервис"))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScChip(tr("Public service", "Общий сервис"), selected = engine == TranslateOnline.ENGINE_PUBLIC) { engine = TranslateOnline.ENGINE_PUBLIC; persist() }
                    ScChip(tr("My own server", "Мой сервер"), selected = engine == TranslateOnline.ENGINE_OWN) { engine = TranslateOnline.ENGINE_OWN; persist() }
                    ScChip(tr("On this phone", "На этом телефоне"), selected = engine == TranslateOnline.ENGINE_OFFLINE) { engine = TranslateOnline.ENGINE_OFFLINE; persist() }
                    ScChip(tr("Google (web)", "Google (веб)"), selected = engine == TranslateOnline.ENGINE_GOOGLE) { engine = TranslateOnline.ENGINE_GOOGLE; persist() }
                }
                if (engine == TranslateOnline.ENGINE_OFFLINE) InkText(tr("No limit. Each language downloads once (about 30 MB), then it works offline.", "Без лимита. Каждый язык скачивается один раз (около 30 МБ), потом работает без интернета."), size = 12, color = c.subtle, modifier = Modifier.padding(top = 6.dp))
                if (engine == TranslateOnline.ENGINE_GOOGLE) InkText(tr("Google Translate quality. Needs internet. Very long texts may be slowed or paused by Google.", "Качество Google Translate. Нужен интернет. Очень длинные тексты Google может замедлить или приостановить."), size = 12, color = c.subtle, modifier = Modifier.padding(top = 6.dp))
                if (engine == TranslateOnline.ENGINE_OWN) {
                    Spacer(Modifier.height(8.dp))
                    ScField(server, { server = it }, tr("Server address (LibreTranslate)", "Адрес сервера (LibreTranslate)"), Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    ScField(key, { key = it }, tr("Key, if the server needs one", "Ключ, если сервер требует"), Modifier.fillMaxWidth(), password = true)
                    InkText(tr("The key stays on this phone only.", "Ключ хранится только на этом телефоне."), size = 12, color = c.subtle, modifier = Modifier.padding(top = 4.dp))
                } else if (engine == TranslateOnline.ENGINE_PUBLIC) {
                    InkText(
                        tr("The free public service takes about ${TranslateLogic.MYMEMORY_DAILY} characters a day.", "Бесплатный общий сервис принимает около ${TranslateLogic.MYMEMORY_DAILY} знаков в день."),
                        size = 12, color = c.subtle, modifier = Modifier.padding(top = 6.dp)
                    )
                    if (src.length > TranslateLogic.MYMEMORY_DAILY) InkText(
                        tr("This text is longer, so it may stop part way. A server of your own has no such limit.", "Этот текст длиннее, перевод может остановиться на середине. У собственного сервера такого лимита нет."),
                        size = 12, color = c.error
                    )
                }
                InkText(
                    if (engine == TranslateOnline.ENGINE_OFFLINE) tr("Translation runs on this phone. Only the language pack is downloaded, once.", "Перевод идёт на этом телефоне. Скачивается только языковой пакет, один раз.") else tr("Translating sends this text to the service you chose over the internet. Nothing else leaves your phone.", "При переводе этот текст уходит по интернету выбранному сервису. Больше ничего не покидает телефон."),
                    size = 12, color = c.subtle, modifier = Modifier.padding(top = 8.dp)
                )
                Spacer(Modifier.height(10.dp))
                InkButton(tr("Translate", "Перевести"), { translate() }, Modifier.fillMaxWidth())
            } else {
                Spacer(Modifier.height(12.dp))
                InkText(tr("Translating needs the full version, which uses the internet. Here you can still read the text and save it.", "Для перевода нужна полная версия, она использует интернет. Здесь можно прочитать текст и сохранить его."), size = 13, color = c.subtle)
            }
            if (note.isNotEmpty()) InkText(note, size = 14, color = c.error, modifier = Modifier.padding(top = 8.dp))
            if (out.isNotEmpty()) {
                Label(tr("Translation (you can fix it)", "Перевод (можно исправить)"))
                ScArea(out, { out = it }, tr("Translation", "Перевод"))
                InkText(tr("Machine translation can miss meaning. Check important text.", "Машинный перевод может исказить смысл. Важный текст проверьте."), size = 12, color = c.subtle, modifier = Modifier.padding(top = 4.dp))
            }
            Label(if (out.isNotEmpty()) tr("Save the translation", "Сохранить перевод") else tr("Save the text", "Сохранить текст"))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScChip(tr("Save PDF", "Сохранить PDF")) { if (busy == null) pdfSaver.launch(pdfName()) }
                ScChip(tr("Save text", "Сохранить текст")) { textSaver.launch(pdfName().removeSuffix(".pdf") + ".txt") }
                ScChip(tr("Copy", "Копировать")) { copy() }
                ScChip(tr("Share", "Поделиться")) { share() }
            }
            Spacer(Modifier.height(30.dp))
        }
    }

    companion object {
        const val MAX_PAGES = 60
        const val MAX_CHARS = 100_000
        fun open(a: Activity, uri: Uri) {
            val i = Intent(a, TranslateActivity::class.java)
            i.data = uri
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.startActivity(i)
        }
    }
}
