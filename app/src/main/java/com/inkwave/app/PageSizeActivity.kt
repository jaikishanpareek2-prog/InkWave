package com.inkwave.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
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
import androidx.compose.ui.unit.dp
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.multipdf.LayerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.util.Matrix
import java.io.FileOutputStream

/**
 * Page size: puts every page on a sheet of one size (A4, Letter, your own), with margins, either the whole page
 * (Fit) or the sheet filled (Fill, edges cut). Text stays text. The original is not changed.
 */
class PageSizeActivity : ComponentActivity() {
    private var sizeCode by mutableStateOf("a4")
    private var wText by mutableStateOf("210")
    private var hText by mutableStateOf("297")
    private var orient by mutableStateOf(PageSizeLogic.AUTO)
    private var mode by mutableStateOf(PageSizeLogic.FIT)
    private var marginText by mutableStateOf("0")
    private var info by mutableStateOf("")
    private var note by mutableStateOf("")
    private var busy by mutableStateOf<String?>(null)
    private var savedUri by mutableStateOf<Uri?>(null)
    private var job: JobCancel? = null
    private var baseName = "document"

    private val saver = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { u -> if (u != null) run(u) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        inkWindow()
        PDFBoxResourceLoader.init(applicationContext)
        intent.data?.let { baseName = ExtractLogic.safeBase(DocText.displayName(this, it)) }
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
        super.onDestroy()
    }

    private fun baseSize(): Pair<Float, Float>? =
        if (sizeCode == "custom") PageSizeLogic.custom(wText, hText)
        else PageSizeLogic.SIZES.firstOrNull { it.code == sizeCode }?.let { Pair(it.w, it.h) }

    private fun run(u: Uri) {
        val src = intent.data ?: return
        val base = baseSize()
        val mm = PageSizeLogic.margin(marginText)
        if (base == null) { note = tr("The size is not valid. Use millimetres from 20 to 3000.", "Размер не подходит. Укажите миллиметры от 20 до 3000."); return }
        if (mm == null) { note = tr("The margin must be from 0 to 50 mm.", "Поле должно быть от 0 до 50 мм."); return }
        note = ""
        val margin = PageSizeLogic.mmToPt(mm)
        val o = orient
        val md = mode
        val cancel = JobCancel()
        job = cancel
        busy = tr("Working…", "Работаю…")
        Thread {
            var result = 0 // 0 ok, 2 locked, 3 failed, -1 cancelled
            var pages = 0
            val f = TempFiles.fresh(cacheDir, "ps_src", ".pdf")
            val out = TempFiles.fresh(cacheDir, "ps_out", ".pdf")
            try {
                contentResolver.openInputStream(src)?.use { i -> FileOutputStream(f).use { os -> i.copyTo(os) } } ?: throw java.io.IOException("no input")
                if (!MemGuard.pdfFits(f.length(), Runtime.getRuntime().maxMemory())) throw OutOfMemoryError("file too big")
                PDDocument.load(f).use { sd ->
                    PDDocument().use { nd ->
                        val lu = LayerUtility(nd)
                        val n = sd.numberOfPages
                        for (i in 0 until n) {
                            cancel.check()
                            val d = i + 1
                            onUi { if (busy != null) busy = tr("Page $d / $n", "Страница $d / $n") }
                            val sp = sd.getPage(i)
                            val box = sp.cropBox ?: sp.mediaBox
                            val rot = ((sp.rotation % 360) + 360) % 360
                            val sw = if (rot == 90 || rot == 270) box.height else box.width
                            val sh = if (rot == 90 || rot == 270) box.width else box.height
                            val sheet = PageSizeLogic.sheet(base.first, base.second, sw, sh, o)
                            // a margin can never eat the whole sheet (a small sheet with a big margin used to give a blank page)
                            val mg = margin.coerceIn(0f, (minOf(sheet.first, sheet.second) / 2f - 1f).coerceAtLeast(0f))
                            val pl = PageSizeLogic.place(sw, sh, sheet.first, sheet.second, mg, md)
                            val form = lu.importPageAsForm(sd, i)
                            val np = PDPage(PDRectangle(sheet.first, sheet.second))
                            nd.addPage(np)
                            PDPageContentStream(nd, np).use { cs ->
                                // keep whatever lies outside the margins out of view when filling
                                if (md == PageSizeLogic.FILL || mg > 0f) {
                                    cs.addRect(mg, mg, sheet.first - 2 * mg, sheet.second - 2 * mg)
                                    cs.clip()
                                }
                                cs.saveGraphicsState()
                                val ox = if (rot == 0) -box.lowerLeftX else 0f
                                val oy = if (rot == 0) -box.lowerLeftY else 0f
                                cs.transform(Matrix(pl.scale, 0f, 0f, pl.scale, pl.dx + ox * pl.scale, pl.dy + oy * pl.scale))
                                cs.drawForm(form)
                                cs.restoreGraphicsState()
                            }
                            pages++
                        }
                        if (pages == 0) throw java.io.IOException("no pages")
                        FileOutputStream(out).use { nd.save(it) }
                    }
                }
                contentResolver.openOutputStream(u)?.use { o2 -> out.inputStream().use { it.copyTo(o2) } } ?: throw java.io.IOException("no output")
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
                TempFiles.delete(out)
            }
            val res = result
            onUi {
                busy = null
                if (cancel.cancelled || res == -1) return@onUi
                when (res) {
                    0 -> { info = tr("$pages pages saved.", "Сохранено страниц: $pages."); savedUri = u }
                    4 -> note = tr("This file is too big for the phone memory. Try splitting it into smaller parts first.", "Этот файл слишком большой для памяти телефона. Сначала разделите его на части.")
                    2 -> note = tr("This PDF has a password. Remove it with Unlock first.", "Этот PDF закрыт паролем. Сначала сними пароль через Разблокировать.")
                    else -> note = tr("The file could not be saved.", "Не удалось сохранить файл.")
                }
            }
        }.start()
    }

    @Composable
    private fun Screen() {
        val c = Ink.colors
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding().imePadding()) {
            ScTopBar(tr("Page size", "Размер страниц")) { if (busy == null) finish() }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
                InkText(baseName, size = 17, weight = FontWeight.Bold, color = c.text)
                Spacer(Modifier.height(12.dp))
                Label(tr("Sheet size", "Размер листа"))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (s in PageSizeLogic.SIZES) ScChip(tr(s.en, s.ru), selected = sizeCode == s.code) { sizeCode = s.code; note = "" }
                    ScChip(tr("Custom", "Свой"), selected = sizeCode == "custom") { sizeCode = "custom"; note = "" }
                }
                if (sizeCode == "custom") {
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { ScField(wText, { wText = it }, tr("Width, mm", "Ширина, мм"), Modifier.fillMaxWidth()) }
                        Box(Modifier.weight(1f)) { ScField(hText, { hText = it }, tr("Height, mm", "Высота, мм"), Modifier.fillMaxWidth()) }
                    }
                }
                Label(tr("Direction", "Ориентация"))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScChip(tr("Follow each page", "Как у страницы"), selected = orient == PageSizeLogic.AUTO) { orient = PageSizeLogic.AUTO }
                    ScChip(tr("Portrait", "Книжная"), selected = orient == PageSizeLogic.PORTRAIT) { orient = PageSizeLogic.PORTRAIT }
                    ScChip(tr("Landscape", "Альбомная"), selected = orient == PageSizeLogic.LANDSCAPE) { orient = PageSizeLogic.LANDSCAPE }
                }
                Label(tr("How the page sits on the sheet", "Как страница ложится на лист"))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScChip(tr("Fit: whole page", "Вписать: вся страница"), selected = mode == PageSizeLogic.FIT) { mode = PageSizeLogic.FIT }
                    ScChip(tr("Fill: no empty bands", "Заполнить: без полос"), selected = mode == PageSizeLogic.FILL) { mode = PageSizeLogic.FILL }
                }
                InkText(
                    if (mode == PageSizeLogic.FIT) tr("Nothing is cut. Empty bands can appear on two sides.", "Ничего не обрезается. С двух сторон могут появиться пустые полосы.")
                    else tr("The sheet is fully covered, and the edges of the page that do not fit are cut off.", "Лист закрыт полностью, края страницы, которые не помещаются, обрезаются."),
                    size = 13, color = c.subtle, modifier = Modifier.padding(top = 6.dp)
                )
                Label(tr("Margin, mm", "Поля, мм"))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (m in listOf("0", "5", "10", "20")) ScChip("$m", selected = marginText == m) { marginText = m }
                }
                Box(Modifier.padding(top = 8.dp)) { ScField(marginText, { marginText = it }, tr("Margin, mm (0 to 50)", "Поля, мм (от 0 до 50)"), Modifier.fillMaxWidth()) }
                Spacer(Modifier.height(18.dp))
                InkButton(tr("Save new PDF", "Сохранить новый PDF"), { if (busy == null) saver.launch("$baseName-" + (if (sizeCode == "custom") "custom" else sizeCode) + ".pdf") }, Modifier.fillMaxWidth())
                if (info.isNotEmpty()) InkText(info, size = 13, color = c.subtle, modifier = Modifier.padding(top = 12.dp))
                if (note.isNotEmpty()) InkText(note, size = 13, color = c.error, modifier = Modifier.padding(top = 12.dp))
                InkText(tr("Your original file is not changed. Page contents are not redrawn, they are only moved and scaled.", "Исходный файл не изменится. Содержимое страниц не перерисовывается, оно только сдвигается и масштабируется."), size = 12, color = c.subtle, modifier = Modifier.padding(top = 10.dp))
            }
        }
    }

    @Composable
    private fun Label(t: String) {
        InkText(t, size = 13, weight = FontWeight.Bold, color = Ink.colors.subtle, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
    }

    companion object {
        fun open(a: Activity, uri: Uri) {
            val i = Intent(a, PageSizeActivity::class.java)
            i.data = uri
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.startActivity(i)
        }
    }
}
