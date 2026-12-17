package com.inkwave.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import java.io.File
import java.io.FileOutputStream
import java.text.DateFormat

/** Edit a PDF's details (title, author, subject, keywords) and remove hidden ones. */
class MetaActivity : ComponentActivity() {
    private var state by mutableStateOf(0) // 0 loading, 1 ready, 3 locked, 4 failed
    private var busy by mutableStateOf<String?>(null)
    private var title by mutableStateOf("")
    private var author by mutableStateOf("")
    private var subject by mutableStateOf("")
    private var keywords by mutableStateOf("")
    private var creator = ""
    private var producer = ""
    private var created = ""
    private var modified = ""
    private var infoShown by mutableStateOf(false)
    private var strip by mutableStateOf(false)
    private var lookupText by mutableStateOf("")
    private var lookupBusy by mutableStateOf(false)
    private var changed by mutableStateOf(false)
    private var leaveDlg by mutableStateOf(false)
    private var savedUri by mutableStateOf<Uri?>(null)
    private var srcFile: File? = null
    private var outFile: File? = null
    private var baseName = "document"

    private val saver = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { u ->
        if (u != null) writeOut(u)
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
                BackHandler { if (busy == null) tryLeave() }
                PageFrame { Screen() }
                val m = busy
                if (m != null) BusyDialog(m, null)
                if (leaveDlg) {
                    ScDialog(
                        title = tr("Leave without saving?", "Выйти без сохранения?"),
                        onDismiss = { leaveDlg = false },
                        confirm = { ScTextBtn(tr("Leave", "Выйти"), { leaveDlg = false; finish() }) },
                        dismiss = { ScTextBtn(tr("Stay", "Остаться"), { leaveDlg = false }) }
                    ) { InkText(tr("Your changes have not been saved yet.", "Изменения ещё не сохранены."), size = 15, color = Ink.colors.text) }
                }
                val su = savedUri
                if (su != null) {
                    ScDialog(
                        title = tr("Saved", "Сохранено"),
                        onDismiss = { savedUri = null; finish() },
                        dismiss = { ScTextBtn(tr("Done", "Готово"), { savedUri = null; finish() }) }
                    ) {
                        ScRow(tr("Share", "Поделиться")) {
                            try {
                                val i = Intent(Intent.ACTION_SEND)
                                i.type = "application/pdf"
                                i.putExtra(Intent.EXTRA_STREAM, su)
                                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                startActivity(Intent.createChooser(i, tr("Share PDF", "Поделиться PDF")))
                            } catch (e: Exception) {
                                Toast.makeText(this@MetaActivity, tr("Could not share", "Не получилось поделиться"), Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
            }
        }
    }

    private fun tryLeave() {
        if (changed) leaveDlg = true else finish()
    }

    private fun load(u: Uri) {
        busy = tr("Opening the PDF…", "Открываю PDF…")
        Thread {
            var st = 4
            var t = ""; var a = ""; var s = ""; var k = ""
            try {
                try {
                    contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) baseName = it.getString(0).orEmpty().removeSuffix(".pdf").removeSuffix(".PDF").ifBlank { "document" }
                    }
                } catch (e: Exception) {
                }
                val f = TempFiles.fresh(cacheDir, "meta_src", ".pdf")
                contentResolver.openInputStream(u)?.use { i -> FileOutputStream(f).use { o -> i.copyTo(o) } }
                srcFile = f
                if (!MemGuard.pdfFits(f.length(), Runtime.getRuntime().maxMemory())) throw OutOfMemoryError("file too big")
                PDDocument.load(f).use { doc ->
                    val info = doc.documentInformation
                    t = info.title ?: ""
                    a = info.author ?: ""
                    s = info.subject ?: ""
                    k = info.keywords ?: ""
                    creator = info.creator ?: ""
                    producer = info.producer ?: ""
                    val df = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                    created = info.creationDate?.time?.let { df.format(it) } ?: ""
                    modified = info.modificationDate?.time?.let { df.format(it) } ?: ""
                    st = 1
                }
            } catch (e: InvalidPasswordException) {
                st = 3
            } catch (e: Throwable) { Diag.handle(e);
                st = 4
            }
            runOnUiThread {
                title = t; author = a; subject = s; keywords = k
                infoShown = creator.isNotEmpty() || producer.isNotEmpty() || created.isNotEmpty() || modified.isNotEmpty()
                state = st
                busy = null
            }
        }.start()
    }

    private fun lookup() {
        val id = MetaId.detect(lookupText)
        if (id == null) {
            Toast.makeText(this, tr("Type a valid ISBN or DOI", "Введи правильный ISBN или DOI"), Toast.LENGTH_LONG).show()
            return
        }
        lookupBusy = true
        Thread {
            val f = MetaOnline.lookup(id)
            runOnUiThread {
                lookupBusy = false
                if (f == null) {
                    Toast.makeText(this, tr("Nothing found, or no connection", "Ничего не найдено или нет связи"), Toast.LENGTH_LONG).show()
                } else {
                    title = f.title
                    if (f.author.isNotEmpty()) author = f.author
                    if (f.subject.isNotEmpty()) subject = f.subject
                    if (f.keywords.isNotEmpty()) keywords = f.keywords
                    changed = true
                }
            }
        }.start()
    }

    private fun save() {
        val src = srcFile ?: return
        busy = tr("Saving details…", "Сохраняю свойства…")
        val t = title.trim(); val a = author.trim(); val s = subject.trim(); val k = keywords.trim()
        val clean = strip
        Thread {
            var out: File? = null
            try {
                val o = TempFiles.fresh(cacheDir, "meta_out", ".pdf")
                if (!MemGuard.pdfFits(src.length(), Runtime.getRuntime().maxMemory())) throw OutOfMemoryError("file too big")
                PDDocument.load(src).use { doc ->
                    val info = doc.documentInformation
                    info.title = t.ifEmpty { null }
                    info.author = a.ifEmpty { null }
                    info.subject = s.ifEmpty { null }
                    info.keywords = k.ifEmpty { null }
                    if (clean) {
                        info.creator = null
                        info.producer = null
                        info.creationDate = null
                        info.modificationDate = null
                        doc.documentCatalog.metadata = null
                    }
                    FileOutputStream(o).use { doc.save(it) }
                }
                out = o
            } catch (e: Throwable) { Diag.handle(e);
                out = null
            }
            runOnUiThread {
                busy = null
                val f = out
                if (f == null) {
                    Toast.makeText(this, tr("Could not save the details", "Не удалось сохранить свойства"), Toast.LENGTH_LONG).show()
                } else {
                    outFile = f
                    saver.launch("$baseName-edited.pdf")
                }
            }
        }.start()
    }

    private fun writeOut(u: Uri) {
        val f = outFile ?: return
        busy = tr("Saving…", "Сохраняю…")
        Thread {
            var ok = true
            try {
                contentResolver.openOutputStream(u)?.use { o -> f.inputStream().use { it.copyTo(o) } } ?: run { ok = false }
            } catch (e: Exception) {
                ok = false
            }
            runOnUiThread {
                busy = null
                if (ok) savedUri = u else Toast.makeText(this, tr("Could not save the file", "Не удалось сохранить файл"), Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    @androidx.compose.runtime.Composable
    private fun Screen() {
        val c = Ink.colors
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding().imePadding()) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                ScRound(Modifier.semantics { contentDescription = tr("Back", "Назад") }, onClick = { if (busy == null) tryLeave() }) { InkIcon(IconKind.BACK, c.text, Modifier.size(26.dp)) }
                Spacer(Modifier.width(12.dp))
                InkText(tr("PDF details", "Свойства PDF"), size = 26, weight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
                if (state == 1) ScChip(tr("Save", "Сохранить"), selected = true) { if (busy == null) save() }
            }
            when (state) {
                1 -> Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (MetaOnline.available) {
                        Card {
                            InkText(tr("Fill from the web", "Заполнить из интернета"), size = 14, weight = FontWeight.Bold, color = c.text)
                            ScField(lookupText, { lookupText = it }, tr("ISBN of a book or DOI of an article", "ISBN книги или DOI статьи"))
                            ScChip(if (lookupBusy) tr("Looking…", "Ищу…") else tr("Look up", "Найти")) { if (!lookupBusy) lookup() }
                            InkText(tr("Sends only the number you typed to Open Library or Crossref.", "Отправляется только введённый номер, в Open Library или Crossref."), size = 12, color = c.subtle)
                        }
                    }
                    Card {
                        Field(tr("Title", "Название"), title) { title = it; changed = true }
                        Field(tr("Author", "Автор"), author) { author = it; changed = true }
                        Field(tr("Subject", "Тема"), subject) { subject = it; changed = true }
                        Field(tr("Keywords", "Ключевые слова"), keywords) { keywords = it; changed = true }
                    }
                    Card {
                        ScSwitchRow(tr("Remove hidden details", "Убрать скрытые данные"), strip) { strip = it; changed = true }
                        InkText(tr("Clears the program name, the dates and the hidden XML data.", "Стирает имя программы, даты и скрытые XML данные."), size = 12, color = c.subtle)
                        if (infoShown) {
                            Spacer(Modifier.height(6.dp))
                            if (creator.isNotEmpty()) InkText(tr("Made with: ", "Создано в: ") + creator, size = 13, color = c.subtle)
                            if (producer.isNotEmpty()) InkText(tr("Produced by: ", "Сформировано: ") + producer, size = 13, color = c.subtle)
                            if (created.isNotEmpty()) InkText(tr("Created: ", "Создан: ") + created, size = 13, color = c.subtle)
                            if (modified.isNotEmpty()) InkText(tr("Changed: ", "Изменён: ") + modified, size = 13, color = c.subtle)
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
                3 -> Msg(tr("This PDF has a password. Remove it with Unlock first.", "Этот PDF закрыт паролем. Сначала сними пароль через Разблокировать."))
                4 -> Msg(tr("This file could not be opened.", "Не удалось открыть этот файл."))
                else -> Spacer(Modifier.weight(1f))
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Card(content: @androidx.compose.runtime.Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Ink.colors.surface2).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content
        )
    }

    @androidx.compose.runtime.Composable
    private fun Field(label: String, value: String, onChange: (String) -> Unit) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            InkText(label, size = 13, weight = FontWeight.Bold, color = Ink.colors.subtle)
            ScField(value, onChange, label)
        }
    }

    @androidx.compose.runtime.Composable
    private fun Msg(t: String) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            InkText(t, size = 16, color = Ink.colors.subtle, align = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }

    companion object {
        fun open(a: Activity, uri: Uri) {
            val i = Intent(a, MetaActivity::class.java)
            i.data = uri
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.startActivity(i)
        }
    }
}
