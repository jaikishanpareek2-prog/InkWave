package com.inkwave.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import java.io.File
import java.io.FileOutputStream

/** The batch queue: one action on many PDFs, results saved to a folder you pick. Originals are never changed. */
class BatchActivity : ComponentActivity() {
    private val items = ArrayList<BatchLogic.Item>()
    private var tick by mutableStateOf(0)
    private var action by mutableStateOf(BatchLogic.Action.SHRINK_BALANCED)
    private var password by mutableStateOf("")
    private var folder by mutableStateOf<Uri?>(null)
    private var running by mutableStateOf(false)
    private var finished by mutableStateOf(false)
    private var job: JobCancel? = null
    private val used = HashSet<String>()

    private val picker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { list ->
        for (u in list) {
            if (items.none { it.uri == u.toString() }) items.add(BatchLogic.Item(u.toString(), nameOf(u)))
        }
        finished = false
        tick++
    }
    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) folder = u
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        PDFBoxResourceLoader.init(applicationContext)
        setContent {
            InkWaveTheme(ThemeStore.load(LocalContext.current)) {
                InkSystemBars()
                BackHandler { if (running) job?.cancel() else finish() }
                PageFrame { Screen() }
            }
        }
    }

    private fun nameOf(u: Uri): String {
        try {
            contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) return it.getString(0) ?: "document.pdf"
            }
        } catch (e: Exception) {
        }
        return u.lastPathSegment ?: "document.pdf"
    }

    private fun start() {
        val tree = folder ?: return
        if (running) return
        if (action == BatchLogic.Action.LOCK && password.length < 4) {
            Toast.makeText(this, tr("Choose a password of at least 4 characters", "Выберите пароль не короче 4 символов"), Toast.LENGTH_LONG).show()
            return
        }
        val j = JobCancel()
        job = j
        running = true
        finished = false
        val act = action
        val pw = password
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        Thread {
            while (true) {
                val idx = BatchLogic.nextWaiting(items)
                if (idx < 0 || j.cancelled) break
                val it = items[idx]
                it.state = BatchLogic.State.RUNNING
                runOnUiThread { tick++ }
                val tmpIn = TempFiles.fresh(cacheDir, "batch_in", ".pdf")
                val tmpOut = TempFiles.fresh(cacheDir, "batch_out", ".pdf")
                try {
                    contentResolver.openInputStream(Uri.parse(it.uri))!!.use { s -> FileOutputStream(tmpIn).use { o -> s.copyTo(o) } }
                    it.before = tmpIn.length()
                    val err = BatchPdf.run(tmpIn, tmpOut, act, pw) { j.check() }
                    if (err != null) {
                        it.state = BatchLogic.State.FAILED
                        it.note = if (err == "locked") tr("Locked PDF, unlock it first", "PDF защищён, сначала снимите защиту") else err
                    } else {
                        val nm = BatchLogic.outName(it.name, act, used)
                        val dst = DocumentsContract.createDocument(contentResolver, parent, "application/pdf", nm)
                        if (dst == null) {
                            it.state = BatchLogic.State.FAILED
                            it.note = tr("Could not create the file in that folder", "Не удалось создать файл в этой папке")
                        } else {
                            contentResolver.openOutputStream(dst)!!.use { o -> File(tmpOut.absolutePath).inputStream().use { s -> s.copyTo(o) } }
                            it.after = tmpOut.length()
                            it.state = BatchLogic.State.DONE
                            it.note = nm
                        }
                    }
                } catch (e: JobCancelled) {
                    it.state = BatchLogic.State.WAITING
                } catch (e: Throwable) { Diag.handle(e);
                    it.state = BatchLogic.State.FAILED
                    it.note = tr("Could not process this PDF", "Не удалось обработать этот PDF")
                } finally {
                    TempFiles.delete(tmpIn)
                    TempFiles.delete(tmpOut)
                }
                runOnUiThread { tick++ }
            }
            runOnUiThread { running = false; finished = true; tick++ }
        }.start()
    }

    private fun label(a: BatchLogic.Action): String = when (a) {
        BatchLogic.Action.SHRINK_SMALL -> tr("Compress: smallest", "Сжать: минимум")
        BatchLogic.Action.SHRINK_BALANCED -> tr("Compress: balanced", "Сжать: баланс")
        BatchLogic.Action.SHRINK_GENTLE -> tr("Compress: gentle", "Сжать: бережно")
        BatchLogic.Action.ROTATE_90 -> tr("Rotate right", "Повернуть вправо")
        BatchLogic.Action.ROTATE_180 -> tr("Rotate 180", "Повернуть на 180")
        BatchLogic.Action.ROTATE_270 -> tr("Rotate left", "Повернуть влево")
        BatchLogic.Action.CLEAN -> tr("Remove hidden details", "Убрать скрытые данные")
        BatchLogic.Action.LOCK -> tr("Lock with a password", "Защитить паролем")
    }

    @Composable
    private fun Screen() {
        val c = Ink.colors
        val t = tick
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding().imePadding()) {
            ScTopBar(tr("Batch queue", "Очередь файлов"), if (items.isEmpty()) null else items.size.toString()) { if (running) job?.cancel() else finish() }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                InkText(tr("Pick several PDFs, one action, one folder. Your originals are never changed.", "Выберите несколько PDF, одно действие и папку. Оригиналы не меняются."), size = 14, color = c.subtle)
                Spacer(Modifier.height(12.dp))
                if (!running) ScChip(tr("Add PDFs", "Добавить PDF"), leading = IconKind.PLUS) { picker.launch(arrayOf("application/pdf")) }
                Spacer(Modifier.height(14.dp))
                for (it in items.toList()) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            InkText(it.name, size = 15, color = c.text, maxLines = 1)
                            val sub = when (it.state) {
                                BatchLogic.State.WAITING -> tr("Waiting", "Ждёт")
                                BatchLogic.State.RUNNING -> tr("Working…", "Работаю…")
                                BatchLogic.State.DONE -> tr("Done", "Готово") + "  " + BatchLogic.size(it.before) + " → " + BatchLogic.size(it.after)
                                BatchLogic.State.FAILED -> tr("Failed: ", "Ошибка: ") + it.note
                                BatchLogic.State.SKIPPED -> tr("Skipped", "Пропущен")
                            }
                            InkText(sub, size = 12, color = if (it.state == BatchLogic.State.FAILED) c.error else c.subtle, maxLines = 2)
                        }
                        if (!running && it.state != BatchLogic.State.RUNNING) {
                            ScTextBtn(tr("Remove", "Убрать"), { items.remove(it); tick++ })
                        }
                    }
                }
                if (items.isNotEmpty() && !running) {
                    Spacer(Modifier.height(16.dp))
                    InkText(tr("Action", "Действие"), size = 13, color = c.subtle)
                    Spacer(Modifier.height(6.dp))
                    for (a in BatchLogic.Action.values()) {
                        ScChip(label(a), Modifier.padding(bottom = 6.dp), selected = action == a) { action = a }
                    }
                    if (action == BatchLogic.Action.LOCK) {
                        Spacer(Modifier.height(8.dp))
                        ScField(password, { password = it }, tr("Password", "Пароль"), Modifier.fillMaxWidth(), password = true)
                    }
                    Spacer(Modifier.height(12.dp))
                    ScChip(if (folder == null) tr("Choose folder for results", "Выбрать папку для результатов") else tr("Folder chosen. Change", "Папка выбрана. Изменить")) { folderPicker.launch(null) }
                }
                if (finished) {
                    val s = BatchLogic.summary(items)
                    Spacer(Modifier.height(16.dp))
                    InkText(
                        tr("${s.done} done, ${s.failed} failed", "Готово: ${s.done}, ошибок: ${s.failed}") +
                            (if (s.saved > 0) tr(". Saved ", ". Сэкономлено ") + BatchLogic.size(s.saved) else ""),
                        size = 16, color = c.text
                    )
                    if (s.failed > 0) {
                        Spacer(Modifier.height(8.dp))
                        ScChip(tr("Try the failed ones again", "Повторить неудачные")) { BatchLogic.requeueFailed(items); finished = false; tick++ }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
            Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.End) {
                if (running) {
                    InkButton(tr("Stop", "Стоп"), { job?.cancel() }, Modifier, false)
                } else if (items.any { it.state == BatchLogic.State.WAITING }) {
                    InkButton(tr("Start", "Начать"), { if (folder == null) Toast.makeText(this@BatchActivity, tr("Choose a folder first", "Сначала выберите папку"), Toast.LENGTH_SHORT).show() else start() }, Modifier, true)
                }
            }
        }
    }

    companion object {
        fun open(a: Activity) {
            a.startActivity(Intent(a, BatchActivity::class.java))
        }
    }
}
