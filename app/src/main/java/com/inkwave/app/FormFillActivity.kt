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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDChoice
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDNonTerminalField
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDPushButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDSignatureField
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import java.io.File
import java.io.FileOutputStream

/** One field of a PDF form. */
class FormItem(
    val name: String,
    val label: String,
    val type: Int, // 0 text, 1 check box, 2 radio buttons, 3 choice
    val options: List<String>,
    val exports: List<String>,
    val readOnly: Boolean,
    val page: Int,
    val initial: String
) {
    var value by mutableStateOf(initial)
    val changed: Boolean get() = value != initial
}

/** Fill in a PDF form: type into fields, tick boxes, pick choices, save a filled copy. */
class FormFillActivity : ComponentActivity() {
    private var items by mutableStateOf<List<FormItem>>(emptyList())
    private var pageCount = 0
    private var skipped = 0
    private var state by mutableStateOf(0) // 0 loading, 1 ready, 2 no fields, 3 locked, 4 failed
    private var busy by mutableStateOf<String?>(null)
    private var flatten by mutableStateOf(false)
    private var leaveDlg by mutableStateOf(false)
    private var savedUri by mutableStateOf<Uri?>(null)
    private var problems by mutableStateOf<List<String>>(emptyList())
    private var srcFile: File? = null
    private var outFile: File? = null
    private var baseName = "form"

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
                    ) { InkText(tr("What you typed has not been saved yet.", "Введённое ещё не сохранено."), size = 15, color = Ink.colors.text) }
                }
                val su = savedUri
                if (su != null) {
                    ScDialog(
                        title = tr("Saved", "Сохранено"),
                        onDismiss = { savedUri = null; finish() },
                        dismiss = { ScTextBtn(tr("Done", "Готово"), { savedUri = null; finish() }) }
                    ) {
                        Column {
                            if (problems.isNotEmpty()) {
                                InkText(
                                    tr("These fields could not take all of your text, because the form has no font for those letters:", "Эти поля не приняли весь текст, потому что в форме нет шрифта для этих букв:"),
                                    size = 14, color = Ink.colors.text
                                )
                                InkText(problems.joinToString(", "), size = 14, color = Ink.colors.error, maxLines = 6)
                                Spacer(Modifier.height(8.dp))
                            }
                            ScRow(tr("Share", "Поделиться")) {
                                try {
                                    val i = Intent(Intent.ACTION_SEND)
                                    i.type = "application/pdf"
                                    i.putExtra(Intent.EXTRA_STREAM, su)
                                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    startActivity(Intent.createChooser(i, tr("Share PDF", "Поделиться PDF")))
                                } catch (e: Exception) {
                                    Toast.makeText(this@FormFillActivity, tr("Could not share", "Не получилось поделиться"), Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun tryLeave() {
        if (items.any { it.changed }) leaveDlg = true else finish()
    }

    private fun load(u: Uri) {
        busy = tr("Opening the form…", "Открываю форму…")
        Thread {
            var st = 4
            val list = ArrayList<FormItem>()
            try {
                try {
                    contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) baseName = it.getString(0).orEmpty().removeSuffix(".pdf").removeSuffix(".PDF").ifBlank { "form" }
                    }
                } catch (e: Exception) {
                }
                val f = TempFiles.fresh(cacheDir, "form_src", ".pdf")
                contentResolver.openInputStream(u)?.use { i -> FileOutputStream(f).use { o -> i.copyTo(o) } }
                srcFile = f
                if (!MemGuard.pdfFits(f.length(), Runtime.getRuntime().maxMemory())) throw OutOfMemoryError("file too big")
                PDDocument.load(f).use { doc ->
                    pageCount = doc.numberOfPages
                    val acro = doc.documentCatalog.acroForm
                    if (acro == null) st = 2 else {
                        for (fld in acro.fieldTree) {
                            if (fld is PDNonTerminalField) continue
                            val label = (fld.alternateFieldName ?: "").ifBlank { fld.fullyQualifiedName ?: "" }
                            val page = try {
                                val w = fld.widgets.firstOrNull()?.page
                                if (w != null) doc.pages.indexOf(w).coerceAtLeast(0) else 0
                            } catch (e: Exception) { 0 }
                            val name = fld.fullyQualifiedName ?: continue
                            when (fld) {
                                is PDTextField -> list.add(FormItem(name, label, 0, emptyList(), emptyList(), fld.isReadOnly, page, fld.value ?: ""))
                                is PDCheckBox -> list.add(FormItem(name, label, 1, emptyList(), emptyList(), fld.isReadOnly, page, if (fld.isChecked) "1" else "0"))
                                is PDRadioButton -> {
                                    val ons = fld.onValues.toList()
                                    val cur = fld.value ?: ""
                                    list.add(FormItem(name, label, 2, ons, ons, fld.isReadOnly, page, if (cur == "Off") "" else cur))
                                }
                                is PDChoice -> {
                                    val ex = fld.optionsExportValues ?: emptyList()
                                    val dis = fld.optionsDisplayValues ?: ex
                                    val show = if (dis.size == ex.size) dis else ex
                                    list.add(FormItem(name, label, 3, show, ex, fld.isReadOnly, page, fld.value?.firstOrNull() ?: ""))
                                }
                                is PDPushButton, is PDSignatureField -> skipped++
                                else -> skipped++
                            }
                        }
                        st = if (list.isEmpty()) 2 else 1
                    }
                }
            } catch (e: InvalidPasswordException) {
                st = 3
            } catch (e: Throwable) { Diag.handle(e);
                st = 4
            }
            runOnUiThread {
                items = list
                state = st
                busy = null
            }
        }.start()
    }

    private fun save() {
        val src = srcFile ?: return
        busy = tr("Filling the form…", "Заполняю форму…")
        val snapshot = items.map { Triple(it.name, it.type, it.value) to it.initial }
        val flat = flatten
        Thread {
            val bad = ArrayList<String>()
            var out: File? = null
            try {
                val o = TempFiles.fresh(cacheDir, "form_out", ".pdf")
                if (!MemGuard.pdfFits(src.length(), Runtime.getRuntime().maxMemory())) throw OutOfMemoryError("file too big")
                PDDocument.load(src).use { doc ->
                    val acro = doc.documentCatalog.acroForm
                    if (acro != null) {
                        val map = HashMap<String, Pair<Triple<String, Int, String>, String>>()
                        for (p in snapshot) map[p.first.first] = p
                        var font: PDType0Font? = null
                        var fontTried = false
                        for (fld in acro.fieldTree) {
                            if (fld is PDNonTerminalField) continue
                            val p = map[fld.fullyQualifiedName ?: continue] ?: continue
                            val v = p.first.third
                            if (v == p.second) continue
                            try {
                                when (fld) {
                                    is PDCheckBox -> if (v == "1") fld.check() else fld.unCheck()
                                    is PDRadioButton -> if (v.isNotEmpty()) fld.setValue(v)
                                    is PDTextField -> {
                                        try {
                                            fld.setValue(v)
                                        } catch (e: IllegalArgumentException) {
                                            // The form's own font lacks these letters: use a font from the phone.
                                            if (!fontTried) {
                                                fontTried = true
                                                font = loadPhoneFont(doc)
                                            }
                                            val ft = font ?: throw e
                                            val res = acro.defaultResources ?: PDResources().also { acro.defaultResources = it }
                                            val fname = res.add(ft)
                                            fld.defaultAppearance = "/" + fname.name + " 0 Tf 0 g"
                                            fld.setValue(v)
                                        }
                                    }
                                    is PDChoice -> fld.setValue(v)
                                }
                            } catch (e: Exception) {
                                bad.add(p.first.first)
                            }
                        }
                        // viewers that rebuild the look of fields from their values show what was typed
                        if (!flat) acro.setNeedAppearances(true)
                        if (flat) acro.flatten()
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
                    Toast.makeText(this, tr("Could not fill this form", "Не удалось заполнить форму"), Toast.LENGTH_LONG).show()
                } else {
                    outFile = f
                    problems = bad
                    saver.launch("$baseName-filled.pdf")
                }
            }
        }.start()
    }

    private fun loadPhoneFont(doc: PDDocument): PDType0Font? {
        for (n in listOf("Roboto-Regular.ttf", "NotoSans-Regular.ttf", "DroidSans.ttf", "RobotoStatic-Regular.ttf")) {
            val f = File("/system/fonts/$n")
            if (f.exists()) {
                try {
                    return PDType0Font.load(doc, f)
                } catch (e: Exception) {
                }
            }
        }
        return null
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
                Column(Modifier.weight(1f)) {
                    InkText(tr("Fill form", "Заполнить форму"), size = 26, weight = FontWeight.Bold, maxLines = 1)
                    if (state == 1) {
                        val filled = items.count { it.changed }
                        InkText(tr("${items.size} fields, $filled changed", "Полей: ${items.size}, изменено: $filled"), size = 13, color = c.subtle, maxLines = 1)
                    }
                }
                if (state == 1) ScChip(tr("Save", "Сохранить"), selected = true) { if (busy == null) save() }
            }
            when (state) {
                1 -> {
                    LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface2).padding(16.dp)) {
                                ScSwitchRow(tr("Lock the fields after saving", "Закрепить поля после сохранения"), flatten) { flatten = it }
                                InkText(
                                    if (flatten) tr("The answers become part of the page and cannot be edited later.", "Ответы станут частью страницы, их нельзя будет изменить.")
                                    else tr("The filled copy stays editable.", "Заполненную копию можно будет править."),
                                    size = 12, color = c.subtle
                                )
                                if (skipped > 0) InkText(tr("$skipped signature or button fields are not shown. Use Sign for signatures.", "Полей подписи и кнопок не показано: $skipped. Для подписи есть инструмент Подписать."), size = 12, color = c.subtle)
                            }
                        }
                        val sorted = items.sortedBy { it.page }
                        items(sorted) { f ->
                            FieldCard(f, showPage = sorted.firstOrNull { it.page == f.page } === f)
                        }
                        item { Spacer(Modifier.height(24.dp)) }
                    }
                }
                2 -> Message(tr("This PDF has no form fields to fill in. You can add text with Edit PDF.", "В этом PDF нет полей для заполнения. Текст можно добавить через Править PDF."))
                3 -> Message(tr("This PDF has a password. Remove it with Unlock first.", "Этот PDF закрыт паролем. Сначала сними пароль через Разблокировать."))
                4 -> Message(tr("This file could not be opened.", "Не удалось открыть этот файл."))
                else -> Box(Modifier.weight(1f))
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Message(t: String) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            InkText(t, size = 16, color = Ink.colors.subtle, align = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }

    @androidx.compose.runtime.Composable
    private fun FieldCard(f: FormItem, showPage: Boolean) {
        val c = Ink.colors
        Column {
            if (showPage) InkText(tr("Page ${f.page + 1}", "Страница ${f.page + 1}"), size = 13, weight = FontWeight.Bold, color = c.subtle, modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 4.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface2).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InkText(f.label, size = 14, weight = FontWeight.Bold, color = c.text, maxLines = 3)
                when (f.type) {
                    0 -> if (f.readOnly) InkText(f.value.ifEmpty { "-" }, size = 16, color = c.subtle) else ScField(f.value, { f.value = it }, tr("Type here", "Пиши здесь"))
                    1 -> ScSwitchRow(if (f.value == "1") tr("Ticked", "Отмечено") else tr("Not ticked", "Не отмечено"), f.value == "1") { if (!f.readOnly) f.value = if (it) "1" else "0" }
                    else -> Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (i in f.options.indices) {
                            val ex = f.exports.getOrElse(i) { f.options[i] }
                            ScChip(f.options[i], selected = f.value == ex) { if (!f.readOnly) f.value = if (f.value == ex && f.type == 3) "" else ex }
                        }
                    }
                }
            }
        }
    }

    companion object {
        fun open(a: Activity, uri: Uri) {
            val i = Intent(a, FormFillActivity::class.java)
            i.data = uri
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.startActivity(i)
        }
    }
}
