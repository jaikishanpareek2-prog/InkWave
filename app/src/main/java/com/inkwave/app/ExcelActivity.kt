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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import java.io.FileOutputStream

/** PDF to Excel: finds tables and makes an .xlsx on the phone. No internet. Very long PDFs are converted in parts. */
private class NoTables : Exception()

class ExcelActivity : ComponentActivity() {
    private var busy by mutableStateOf<String?>(null)
    private var note by mutableStateOf("")
        private var done by mutableStateOf<Uri?>(null)
    private var doneNote by mutableStateOf("")
    private var failed by mutableStateOf(false)
    private var baseName = "document"
    private var job: JobCancel? = null
    private val MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    private val saver = registerForActivityResult(ActivityResultContracts.CreateDocument(MIME)) { u -> if (u != null) convert(u) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        inkWindow()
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

    private fun convert(dest: Uri) {
        val src = intent.data ?: return
        val cancel = JobCancel()
        job = cancel
        note = ""
        done = null
        busy = tr("Reading the PDF…", "Читаю PDF…")
        Thread {
            var code = 0 // 0 ok, 1 locked, 2 too big, 3 failed, -1 cancelled
            var res: PdfToExcel.Result? = null
            val f = TempFiles.fresh(cacheDir, "x_src", ".pdf")
            val o = TempFiles.fresh(cacheDir, "x_out", ".xlsx")
            try {
                contentResolver.openInputStream(src)?.use { i -> FileOutputStream(f).use { w -> i.copyTo(w) } } ?: throw java.io.IOException("no input")
                if (!MemGuard.pdfFits(f.length(), Runtime.getRuntime().maxMemory())) throw OutOfMemoryError("file too big")
                res = PdfToExcel.convert(this, f, o, cancel) { p, n, ocr ->
                    onUi {
                        if (busy != null) busy = if (ocr) tr("Reading scanned pages… $p / $n", "Читаю сканы… $p / $n") else tr("Finding tables… $p / $n", "Ищу таблицы… $p / $n")
                    }
                }
                if (res != null && res!!.tables == 0) throw NoTables()
                contentResolver.openOutputStream(dest)?.use { w -> o.inputStream().use { it.copyTo(w) } } ?: throw java.io.IOException("no output")
            } catch (e: NoTables) {
                code = 4
                try { android.provider.DocumentsContract.deleteDocument(contentResolver, dest) } catch (x: Throwable) { }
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
                TempFiles.delete(o)
            }
            val r = res
            onUi {
                busy = null
                if (cancel.cancelled || code == -1) return@onUi
                when (code) {
                    0 -> {
                        done = dest
                        val extra = StringBuilder()
                        if (r != null && r.scanned > 0) extra.append(tr("Scanned pages were read on the phone, so check them for mistakes. ", "Сканы прочитаны на телефоне, проверьте их на ошибки. "))
                        extra.append(tr("Check tables with merged cells, they can come out a little off. ", "Проверьте таблицы с объединёнными ячейками, они могут выйти неточно. "))
                        if (r != null && r.docPages > r.pages) extra.append(tr("Only the first ${r.pages} of ${r.docPages} pages were converted. Pages ${r.pages + 1} to ${r.docPages} are not in the file; split the PDF to convert them. ", "Преобразованы только первые ${r.pages} из ${r.docPages} страниц. Страницы с ${r.pages + 1} по ${r.docPages} не вошли в файл; разделите PDF, чтобы преобразовать их. "))
                        doneNote = tr("${r?.tables ?: 0} tables on ${r?.sheets ?: 0} sheets. ", "Таблиц: ${r?.tables ?: 0}, листов: ${r?.sheets ?: 0}. ") + extra
                        Toast.makeText(this, tr("Excel file saved", "Файл Excel сохранён"), Toast.LENGTH_LONG).show()
                    }
                    4 -> note = tr("No tables were found in this PDF.", "В этом PDF таблицы не найдены.")
                    1 -> note = tr("This PDF has a password. Remove it with Unlock first.", "Этот PDF закрыт паролем. Сначала сними пароль через Разблокировать.")
                    2 -> note = tr("This file is too big for the phone memory. Try splitting it into smaller parts first.", "Этот файл слишком большой для памяти телефона. Сначала разделите его на части.")
                    else -> note = tr("The Excel file could not be made.", "Не удалось сделать файл Excel.")
                }
            }
        }.start()
    }

    private fun openDone(share: Boolean) {
        val u = done ?: return
        try {
            val i = Intent(if (share) Intent.ACTION_SEND else Intent.ACTION_VIEW)
            if (share) { i.type = MIME; i.putExtra(Intent.EXTRA_STREAM, u) } else i.setDataAndType(u, MIME)
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(if (share) Intent.createChooser(i, null) else i)
        } catch (e: Exception) {
            Toast.makeText(this, tr("No app can open Excel files. Install one, or share the file.", "Нет приложения для Excel. Установите его или отправьте файл."), Toast.LENGTH_LONG).show()
        }
    }

    @Composable
    private fun Screen() {
        val c = Ink.colors
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding()) {
            ScTopBar(tr("PDF to Excel", "PDF в Excel")) { if (busy == null) finish() }
            if (failed) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    InkText(tr("This file could not be read.", "Не удалось прочитать этот файл."), size = 16, color = c.subtle, align = TextAlign.Center)
                }
                return@Column
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
                FileCard(intent.data, baseName)
                Spacer(Modifier.height(10.dp))
                InkText(
                    tr("Finds tables from the layout of the text and makes an .xlsx, one sheet per page. Numbers become real numbers, so formulas work. Scanned pages are read with OCR.", "Находит таблицы по расположению текста и делает .xlsx, один лист на страницу. Числа сохраняются как числа, формулы работают. Сканы читаются через OCR."),
                    size = 14, color = c.subtle
                )
                Spacer(Modifier.height(16.dp))
                InkButton(tr("Make Excel file", "Сделать файл Excel"), { if (busy == null) saver.launch("$baseName.xlsx") }, Modifier.fillMaxWidth())
                if (done != null) {
                    Spacer(Modifier.height(18.dp))
                    InkText(tr("Done 🌷", "Готово 🌷"), size = 16, weight = FontWeight.Bold, color = c.text)
                    InkText(doneNote, size = 14, color = c.subtle, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
                    InkButton(tr("Open", "Открыть"), { openDone(false) }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    InkButton(tr("Share", "Поделиться"), { openDone(true) }, Modifier.fillMaxWidth())
                }
                if (note.isNotEmpty()) InkText(note, size = 13, color = c.error, modifier = Modifier.padding(top = 14.dp))
            }
        }
    }

    companion object {
        fun open(a: Activity, uri: Uri) {
            val i = Intent(a, ExcelActivity::class.java)
            i.data = uri
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.startActivity(i)
        }
    }
}
