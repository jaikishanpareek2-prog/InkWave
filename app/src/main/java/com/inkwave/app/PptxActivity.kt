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

/** PDF to PowerPoint: one slide per page with editable text boxes, pictures and OCR for scans. No internet. Very long PDFs are converted in parts. */
class PptxActivity : ComponentActivity() {
    private var busy by mutableStateOf<String?>(null)
    private var note by mutableStateOf("")
    private var pictures by mutableStateOf(false)
    private var done by mutableStateOf<Uri?>(null)
    private var doneNote by mutableStateOf("")
    private var failed by mutableStateOf(false)
    private var baseName = "document"
    private var job: JobCancel? = null
    private val MIME = "application/vnd.openxmlformats-officedocument.presentationml.presentation"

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
        val withPics = pictures
        Thread {
            var code = 0 // 0 ok, 1 locked, 2 too big, 3 failed, -1 cancelled
            var res: PdfToPptx.Result? = null
            val f = TempFiles.fresh(cacheDir, "p_src", ".pdf")
            val o = TempFiles.fresh(cacheDir, "p_out", ".pptx")
            try {
                contentResolver.openInputStream(src)?.use { i -> FileOutputStream(f).use { w -> i.copyTo(w) } } ?: throw java.io.IOException("no input")
                if (!MemGuard.pdfFits(f.length(), Runtime.getRuntime().maxMemory())) throw OutOfMemoryError("file too big")
                res = PdfToPptx.convert(this, f, o, withPics, cancel) { p, n, ocr ->
                    onUi {
                        if (busy != null) busy = if (ocr) tr("Reading scanned pages… $p / $n", "Читаю сканы… $p / $n") else tr("Making slides… $p / $n", "Делаю слайды… $p / $n")
                    }
                }
                contentResolver.openOutputStream(dest)?.use { w -> o.inputStream().use { it.copyTo(w) } } ?: throw java.io.IOException("no output")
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
                        if (r != null && r.skippedPictures > 0) extra.append(tr("${r.skippedPictures} pictures could not be used. ", "Не удалось взять картинок: ${r.skippedPictures}. "))
                        if (r != null && r.docPages > r.pages) extra.append(tr("Only the first ${r.pages} of ${r.docPages} pages were converted. Pages ${r.pages + 1} to ${r.docPages} are not in the file; split the PDF to convert them. ", "Преобразованы только первые ${r.pages} из ${r.docPages} страниц. Страницы с ${r.pages + 1} по ${r.docPages} не вошли в файл; разделите PDF, чтобы преобразовать их. "))
                        doneNote = tr("${r?.pages ?: 0} slides, ${r?.pictures ?: 0} pictures. ", "Слайдов: ${r?.pages ?: 0}, картинок: ${r?.pictures ?: 0}. ") + extra
                        Toast.makeText(this, tr("PowerPoint file saved", "Файл PowerPoint сохранён"), Toast.LENGTH_LONG).show()
                    }
                    1 -> note = tr("This PDF has a password. Remove it with Unlock first.", "Этот PDF закрыт паролем. Сначала сними пароль через Разблокировать.")
                    2 -> note = tr("This file is too big for the phone memory. Try splitting it into smaller parts first.", "Этот файл слишком большой для памяти телефона. Сначала разделите его на части.")
                    else -> note = tr("The PowerPoint file could not be made.", "Не удалось сделать файл PowerPoint.")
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
            Toast.makeText(this, tr("No app can open PowerPoint files. Install one, or share the file.", "Нет приложения для PowerPoint. Установите его или отправьте файл."), Toast.LENGTH_LONG).show()
        }
    }

    @Composable
    private fun Screen() {
        val c = Ink.colors
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding()) {
            ScTopBar(tr("PDF to PowerPoint", "PDF в PowerPoint")) { if (busy == null) finish() }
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
                    tr("One slide per page. Text becomes real text boxes in the same place, pictures stay where they were. Charts and drawings come out as pictures or are lost, fonts can differ a little.", "Один слайд на страницу. Текст становится текстовыми блоками на тех же местах, картинки остаются на местах. Диаграммы и рисунки могут стать картинками или пропасть, шрифты могут немного отличаться."),
                    size = 14, color = c.subtle
                )
                Spacer(Modifier.height(14.dp))
                InkGroup {
                    InkToggleRow(RowPos.ONLY, tr("Keep scanned pages as pictures", "Сканы оставить картинками"), tr("Off: scanned pages are read with OCR and become editable text", "Выключено: сканы читаются через OCR и становятся текстом"), pictures, { pictures = it }) { InkIcon(IconKind.IMAGE, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) }
                }
                Spacer(Modifier.height(16.dp))
                InkButton(tr("Make PowerPoint file", "Сделать файл PowerPoint"), { if (busy == null) saver.launch("$baseName.pptx") }, Modifier.fillMaxWidth())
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
            val i = Intent(a, PptxActivity::class.java)
            i.data = uri
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.startActivity(i)
        }
    }
}
