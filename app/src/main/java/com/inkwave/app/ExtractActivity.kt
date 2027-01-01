package com.inkwave.app

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Extract: save all the text of a PDF, scan or photo as a .txt file, and save the pictures inside a PDF as one zip.
 * Works on the phone, no limits and no internet.
 */
class ExtractActivity : ComponentActivity() {
    private var state by mutableStateOf(0) // 0 ready, 4 failed
    private var busy by mutableStateOf<String?>(null)
    private var note by mutableStateOf("")
    private var isPdf by mutableStateOf(true)
    private var baseName = "document"
    private var job: JobCancel? = null

    private val textSaver = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { u -> if (u != null) saveText(u) }
    private val zipSaver = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { u -> if (u != null) savePictures(u) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        inkWindow()
        PDFBoxResourceLoader.init(applicationContext)
        val u = intent.data
        if (u == null) state = 4 else {
            baseName = ExtractLogic.safeBase(DocText.displayName(this, u))
            isPdf = (contentResolver.getType(u) ?: "").let { !it.startsWith("image/") && !it.startsWith("text/") }
        }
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

    private fun finishWith(ok: Boolean, okMsg: String, failMsg: String) {
        busy = null
        note = if (ok) "" else failMsg
        if (ok) Toast.makeText(this, okMsg, Toast.LENGTH_LONG).show()
    }

    private fun saveText(u: Uri) {
        val src = intent.data ?: return
        val cancel = JobCancel()
        job = cancel
        busy = tr("Reading the text…", "Читаю текст…")
        Thread {
            var msgEn = ""
            var msgRu = ""
            var ok = false
            try {
                val r = DocText.read(this, src, cancel, { m -> onUi { if (busy != null) busy = m } }, 2000, 5_000_000)
                when (r.state) {
                    1 -> {
                        contentResolver.openOutputStream(u)?.use { it.write(r.text.toByteArray(Charsets.UTF_8)) } ?: throw java.io.IOException("no output")
                        ok = true
                        if (r.scanned) { msgEn = "Saved. Scans were read on the phone, so check for mistakes."; msgRu = "Сохранено. Сканы прочитаны на телефоне, проверьте ошибки." }
                    }
                    2 -> { msgEn = "No text was found."; msgRu = "Текст не найден." }
                    3 -> { msgEn = "This PDF has a password. Remove it with Unlock first."; msgRu = "Этот PDF закрыт паролем. Сначала сними пароль через Разблокировать." }
                    -1 -> { onUi { busy = null }; return@Thread }
                    else -> { msgEn = "This file could not be read."; msgRu = "Не удалось прочитать файл." }
                }
            } catch (e: Throwable) { Diag.handle(e);
                msgEn = "The text could not be saved."; msgRu = "Не удалось сохранить текст."
            }
            onUi {
                if (cancel.cancelled) return@onUi
                finishWith(ok, if (msgEn.isEmpty()) tr("Text saved", "Текст сохранён") else tr(msgEn, msgRu), tr(msgEn, msgRu))
            }
        }.start()
    }

    private class Counter { var saved = 0; var skipped = 0; var page = 0; var onPage = 0 }

    private fun collect(res: PDResources?, depth: Int, seen: HashSet<Any>, zip: ZipOutputStream, ct: Counter, cancel: JobCancel) {
        if (res == null || depth > 4) return
        for (name in res.xObjectNames) {
            cancel.check()
            if (ct.saved >= ExtractLogic.MAX_IMAGES) return
            val x = try { res.getXObject(name) } catch (e: Throwable) { Diag.handle(e); ct.skipped++; continue }
            if (x is PDFormXObject) {
                if (seen.add(x.cosObject)) collect(x.resources, depth + 1, seen, zip, ct, cancel)
            } else if (x is PDImageXObject) {
                if (!seen.add(x.cosObject)) continue
                if (!ExtractLogic.worthSaving(x.width, x.height)) continue
                var bm: Bitmap? = null
                var data: ByteArray? = null
                var ext = "jpg"
                try {
                    bm = x.image
                    val png = bm.hasAlpha()
                    ext = if (png) "png" else "jpg"
                    // the picture is made first, so a picture that cannot be read is skipped and never leaves a half written entry in the zip
                    val bo = java.io.ByteArrayOutputStream()
                    if (!(if (png) bm.compress(Bitmap.CompressFormat.PNG, 100, bo) else bm.compress(Bitmap.CompressFormat.JPEG, 95, bo))) throw java.io.IOException("compress")
                    data = bo.toByteArray()
                } catch (e: OutOfMemoryError) {
                    ct.skipped++
                } catch (e: JobCancelled) {
                    throw e
                } catch (e: Throwable) { Diag.handle(e);
                    ct.skipped++
                } finally {
                    bm?.recycle()
                }
                if (data != null) {
                    // only a failure while writing the zip stops the job
                    ct.onPage++
                    zip.putNextEntry(ZipEntry(ExtractLogic.imageName(ct.page, ct.onPage, ext)))
                    zip.write(data)
                    zip.closeEntry()
                    ct.saved++
                }
            }
            }
        }
    }

    private fun savePictures(u: Uri) {
        val src = intent.data ?: return
        val cancel = JobCancel()
        job = cancel
        busy = tr("Looking for pictures…", "Ищу картинки…")
        Thread {
            val ct = Counter()
            var result = 0 // 0 ok, 1 none, 2 locked, 3 failed
            val f = TempFiles.fresh(cacheDir, "ex_src", ".pdf")
            val zipFile = TempFiles.fresh(cacheDir, "ex_out", ".zip")
            try {
                contentResolver.openInputStream(src)?.use { i -> FileOutputStream(f).use { o -> i.copyTo(o) } } ?: throw java.io.IOException("no input")
                if (!MemGuard.pdfFits(f.length(), Runtime.getRuntime().maxMemory())) throw OutOfMemoryError("file too big")
                PDDocument.load(f).use { doc ->
                    ZipOutputStream(FileOutputStream(zipFile)).use { zip ->
                        val seen = HashSet<Any>()
                        val n = doc.numberOfPages
                        for (p in 0 until n) {
                            cancel.check()
                            ct.page = p + 1
                            ct.onPage = 0
                            val d = p + 1
                            onUi { if (busy != null) busy = tr("Looking for pictures… $d / $n · found ${ct.saved}", "Ищу картинки… $d / $n · найдено ${ct.saved}") }
                            collect(doc.getPage(p).resources, 0, seen, zip, ct, cancel)
                        }
                        if (ct.saved == 0) zip.putNextEntry(ZipEntry("empty.txt")).also { zip.closeEntry() }
                    }
                }
                if (ct.saved == 0) result = 1
                else contentResolver.openOutputStream(u)?.use { o -> zipFile.inputStream().use { it.copyTo(o) } } ?: throw java.io.IOException("no output")
            } catch (e: JobCancelled) {
                result = -1
            } catch (e: InvalidPasswordException) {
                result = 2
            } catch (e: OutOfMemoryError) {
                result = 4
            } catch (e: Throwable) { Diag.handle(e);
                result = 3
            } finally {
                TempFiles.delete(f)
                TempFiles.delete(zipFile)
            }
            val res = result
            onUi {
                if (cancel.cancelled || res == -1) { busy = null; return@onUi }
                val skipNote = if (ct.skipped > 0) tr(" ${ct.skipped} could not be read.", " Не удалось прочитать: ${ct.skipped}.") else ""
                when (res) {
                    0 -> finishWith(true, tr("Saved ${ct.saved} pictures.", "Сохранено картинок: ${ct.saved}.") + skipNote, "")
                    1 -> finishWith(false, "", tr("No pictures were found in this PDF.", "В этом PDF нет картинок.") + skipNote)
                    2 -> finishWith(false, "", tr("This PDF has a password. Remove it with Unlock first.", "Этот PDF закрыт паролем. Сначала сними пароль через Разблокировать."))
                    4 -> finishWith(false, "", tr("This file is too big for the phone memory. Try splitting it into smaller parts first.", "Этот файл слишком большой для памяти телефона. Сначала разделите его на части."))
                    else -> finishWith(false, "", tr("The pictures could not be saved.", "Не удалось сохранить картинки."))
                }
            }
        }.start()
    }

    @Composable
    private fun Screen() {
        val c = Ink.colors
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding()) {
            ScTopBar(tr("Extract text and pictures", "Текст и картинки")) { if (busy == null) finish() }
            if (state == 4) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    InkText(tr("This file could not be read.", "Не удалось прочитать этот файл."), size = 16, color = c.subtle, align = TextAlign.Center)
                }
                return@Column
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
                FileCard(intent.data, baseName)
                Spacer(Modifier.height(14.dp))
                InkText(tr("Text", "Текст"), size = 13, weight = androidx.compose.ui.text.font.FontWeight.Bold, color = c.subtle)
                InkText(tr("Saves all the words as a .txt file. Scans and photos are read on the phone, so mistakes are possible.", "Сохраняет все слова в файл .txt. Сканы и фото читаются на телефоне, возможны ошибки."), size = 14, color = c.subtle, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
                InkButton(tr("Save text", "Сохранить текст"), { if (busy == null) textSaver.launch("$baseName.txt") }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(22.dp))
                InkText(tr("Pictures", "Картинки"), size = 13, weight = androidx.compose.ui.text.font.FontWeight.Bold, color = c.subtle)
                InkText(
                    if (isPdf) tr("Saves the pictures inside the PDF in their own quality, all in one zip. Tiny pictures such as lines are skipped.", "Сохраняет картинки из PDF в их качестве, всё в одном zip. Мелкие картинки, например линии, пропускаются.")
                    else tr("Pictures can only be taken from a PDF.", "Картинки можно взять только из PDF."),
                    size = 14, color = c.subtle, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                )
                if (isPdf) InkButton(tr("Save pictures (zip)", "Сохранить картинки (zip)"), { if (busy == null) zipSaver.launch("$baseName-pictures.zip") }, Modifier.fillMaxWidth())
                if (note.isNotEmpty()) InkText(note, size = 13, color = c.error, modifier = Modifier.padding(top = 14.dp))
            }
        }
    }

    companion object {
        fun open(a: Activity, uri: Uri) {
            val i = Intent(a, ExtractActivity::class.java)
            i.data = uri
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.startActivity(i)
        }
    }
}
