package com.inkwave.app

import com.inkwave.app.EditPdfActivity.PageAdapter
import com.inkwave.app.EditPdfActivity.TS
import com.inkwave.app.EditPdfActivity.TextDlgData
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.text.InputType
import android.util.LruCache
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotation
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat

// Parts of EditPdfActivity moved out of EditPdf.kt so each file has one job. They behave exactly as before.

@Composable
internal fun EditPdfActivity.EditScreen() {
    val c = Ink.colors
    val names = listOf(tr("Add text", "Добавить текст"), tr("Add image", "Добавить фото"), tr("Pages", "Страницы"))
    Box(
        Modifier
            .fillMaxSize()
            .background(c.bg)
            .systemBarsPadding()
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScRound(description = tr("Back", "Назад"), onClick = { askLeave() }) { InkIcon(IconKind.BACK, c.text, Modifier.size(22.dp)) }
                InkText(tr("Edit PDF", "Править PDF"), Modifier.weight(1f).padding(start = 12.dp), size = 20, color = c.text, maxLines = 1)
                ScRound(Modifier.alpha(if (undoOn) 1f else 0.4f).semantics { contentDescription = tr("Undo", "Отменить") }, onClick = { if (undoOn) undo() }) {
                    InkIcon(IconKind.UNDO, c.text, Modifier.size(22.dp))
                }
                Spacer(Modifier.width(8.dp))
                EpBigButton(tr("Save", "Сохранить"), primary = true) { save() }
            }
            AndroidView(
                factory = { ctx ->
                    val lv = ListView(ctx)
                    lv.divider = ColorDrawable(Color.TRANSPARENT)
                    lv.dividerHeight = d(12)
                    lv.setPadding(d(10), d(10), d(10), d(10))
                    lv.clipToPadding = false
                    lv.selector = ColorDrawable(Color.TRANSPARENT)
                    val ad = PageAdapter()
                    adapter = ad
                    lv.adapter = ad
                    list = lv
                    lv
                },
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
            if (hintOn) {
                InkText(
                    tr("Tap any text with a dotted box to change it", "Нажми на текст в рамке, чтобы изменить его"),
                    Modifier.fillMaxWidth().background(c.surface2).padding(horizontal = 12.dp, vertical = 8.dp),
                    size = 13,
                    color = c.subtle,
                    align = TextAlign.Center
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(c.surface)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScAction(names[0], IconKind.TEXT, Modifier.weight(1f)) { startAddText() }
                ScAction(names[1], IconKind.IMAGE, Modifier.weight(1f)) { pickImage() }
                ScAction(names[2], IconKind.LIBRARY, Modifier.weight(1f)) { showPagesDialog() }
            }
        }
        EditDialogs()
    }
}

@Composable
internal fun EditPdfActivity.EditDialogs() {
    val c = Ink.colors
    val td = textDlg
    if (td != null) TextDialog(td)
    val bm = busyMsg
    if (bm != null) BusyDialog(bm, null)
    val su = savedUri
    if (su != null) SavedPdfDialog(this@EditPdfActivity, su) { savedUri = null }
    if (rasterAsk > 0) {
        val n = rasterAsk
        ScDialog(
            title = tr("Save your changes?", "Сохранить изменения?"),
            onDismiss = { rasterAsk = 0 },
            confirm = { ScTextBtn(tr("Continue", "Продолжить"), { rasterAsk = 0; doSave() }) },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { rasterAsk = 0 }) }
        ) {
            InkText(
                tr(
                    n.toString() + " page(s) you changed will be saved as pictures, so their text can no longer be selected or searched. Pages you did not change stay exactly as they were.",
                    n.toString() + " стр. с вашими правками сохранятся как картинки, поэтому их текст нельзя будет выделять и искать. Страницы без правок останутся как были."
                ), size = 15, color = c.text
            )
        }
    }
    if (restoreAsk) {
        ScDialog(
            title = tr("Continue your unfinished edit?", "Продолжить незаконченную правку?"),
            cancelable = false,
            onDismiss = { },
            confirm = { ScTextBtn(tr("Continue", "Продолжить"), { restoreAsk = false; restoreDraft() }) },
            dismiss = { ScTextBtn(tr("Start new", "Начать заново"), { restoreAsk = false; EditDraft.clear(cacheDir); pickPdf() }) }
        ) { InkText(tr("InkWave kept your last changes when it was closed.", "InkWave сохранил ваши последние правки, когда приложение закрылось."), size = 15, color = c.text) }
    }
    if (leaveAsk) {
        ScDialog(
            title = tr("Leave without saving?", "Выйти без сохранения?"),
            onDismiss = { leaveAsk = false },
            confirm = { ScTextBtn(tr("Leave", "Выйти"), { EditDraft.clear(cacheDir); finish() }) },
            dismiss = { ScTextBtn(tr("Stay", "Остаться"), { leaveAsk = false }) }
        ) { InkText(tr("Your changes will be lost.", "Изменения будут потеряны."), size = 16, color = c.text) }
    }
    val im = imgDlg
    if (im != null) {
        ScDialog(
            title = tr("Picture", "Фото"),
            onDismiss = { imgDlg = null },
            dismiss = { ScTextBtn(tr("Close", "Закрыть"), { imgDlg = null }) }
        ) {
            Column {
                ScRow(tr("Bigger", "Больше")) { imgDlg = null; imageAction(im.first, im.second, 0) }
                ScRow(tr("Smaller", "Меньше")) { imgDlg = null; imageAction(im.first, im.second, 1) }
                ScRow(tr("Remove picture", "Убрать фото"), danger = true) { imgDlg = null; imageAction(im.first, im.second, 2) }
            }
        }
    }
    val pc = pagesDlg
    if (pc != null) {
        ScDialog(
            title = tr("Page ", "Страница ") + (pc + 1) + " / " + pages.size,
            onDismiss = { pagesDlg = null },
            dismiss = { ScTextBtn(tr("Close", "Закрыть"), { pagesDlg = null }) }
        ) {
            Column {
                ScRow(tr("Move up", "Выше")) { pagesDlg = null; pageAction(pc, 0) }
                ScRow(tr("Move down", "Ниже")) { pagesDlg = null; pageAction(pc, 1) }
                ScRow(tr("Delete this page", "Удалить страницу"), danger = true) { pagesDlg = null; pageAction(pc, 2) }
            }
        }
    }
}

internal fun EditPdfActivity.loadPdf(u: Uri) {
    showBusy(tr("Opening your PDF...", "Открываю PDF..."))
    exec.execute {
        var ok = false
        try {
            TempFiles.delete(srcFile)
            val f = TempFiles.fresh(cacheDir, "edit_src", ".pdf")
            val st = contentResolver.openInputStream(u) ?: throw Exception("open")
            st.use { s -> FileOutputStream(f).use { o -> s.copyTo(o) } }
            val p = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
            val r = PdfRenderer(p)
            val szs = ArrayList<FloatArray>()
            for (i in 0 until r.pageCount) {
                val pg = r.openPage(i)
                szs.add(floatArrayOf(pg.width.toFloat(), pg.height.toFloat()))
                pg.close()
            }
            var doc: PDDocument? = null
            try {
                doc = FileInputStream(f).use { PDDocument.load(it) }
            } catch (t: Throwable) { Diag.handle(t);
                doc = null
            }
            srcFile = f
            pfd = p
            renderer = r
            pdDoc = doc
            sizes.clear()
            sizes.addAll(szs)
            ok = szs.isNotEmpty()
        } catch (t: Throwable) { Diag.handle(t);
            ok = false
        }
        ui.post {
            busyMsg = null
            if (!ok) {
                toast(tr("Could not open this PDF. If it has a password, use Unlock first.", "Не удалось открыть PDF. Если у него есть пароль, сначала сними его."))
                if (pages.isEmpty()) finish()
            } else {
                blocksOf.clear()
                cache.evictAll()
                undoStack.clear()
                pages = ArrayList()
                for (i in 0 until sizes.size) pages.add(EPage(i))
                val pr = pendingRestore
                pendingRestore = null
                if (pr != null && pr.pages.all { it.src in 0 until sizes.size }) {
                    undoStack.add(snapshot())
                    pages = ArrayList(pr.pages)
                    imgSeq = max(imgSeq, pr.imgSeq)
                    updateUndo()
                    toast(tr("Your unfinished edit is back", "Ваша правка восстановлена"))
                } else {
                    if (pr != null) imgs.clear()
                    EditDraft.clear(cacheDir)
                    draftImgs.clear()
                }
                hintOn = pr == null
                refreshList()
            }
        }
    }
}

internal fun EditPdfActivity.queueRender(src: Int) {
    if (!pendingR.add(src)) return
    exec.execute {
        try {
            val r = renderer
            if (r != null && src < sizes.size) {
                if (cache.get(src) == null) {
                    val sz = sizes[src]
                    val bw = min(1300, (resources.displayMetrics.widthPixels * 1.4f).toInt())
                    val sc = bw / sz[0]
                    val bh = max(1, (sz[1] * sc).toInt())
                    val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    val pg = r.openPage(src)
                    try {
                        pg.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    } finally {
                        pg.close()
                    }
                    cache.put(src, bmp)
                }
                if (!blocksOf.containsKey(src)) {
                    var bl = extractBlocks(src)
                    if (bl.size < 2) {
                        ui.post {
                            adapter?.notifyDataSetChanged()
                            toast(tr("Reading the scanned page, please wait...", "Читаю отсканированную страницу, подождите..."))
                        }
                        bl = ocrBlocks(src)
                    }
                    blocksOf[src] = bl
                }
            }
        } catch (t: Throwable) { Diag.handle(t);
            if (!blocksOf.containsKey(src)) blocksOf[src] = emptyList()
        }
        ui.post {
            pendingR.remove(src)
            adapter?.notifyDataSetChanged()
        }
    }
}

internal fun EditPdfActivity.extractBlocks(src: Int): List<EBlock> {
    val doc = pdDoc ?: return emptyList()
    val words = ArrayList<EBlock>()
    try {
        val st = object : PDFTextStripper() {
            override fun writeString(text: String, textPositions: List<TextPosition>) {
                if (textPositions.isEmpty() || text.isBlank()) return
                val a = textPositions[0]
                val z = textPositions[textPositions.size - 1]
                val fs = a.fontSizeInPt
                if (fs <= 1f) return
                var nm = ""
                try {
                    nm = a.font.name ?: ""
                } catch (t: Throwable) { Diag.handle(t);
                }
                val low = nm.lowercase()
                val bold = low.contains("bold") || low.contains("black") || low.contains("heavy")
                val italic = low.contains("italic") || low.contains("oblique")
                val fk = if (low.contains("courier") || low.contains("mono")) 2 else if (low.contains("times") || low.contains("serif") || low.contains("georgia") || low.contains("garamond") || low.contains("cambria") || low.contains("book")) 1 else 0
                words.add(EBlock(a.xDirAdj, z.xDirAdj + z.widthDirAdj, a.yDirAdj, fs, text.trim(), bold, italic, fk))
            }
        }
        st.setSortByPosition(true)
        st.setStartPage(src + 1)
        st.setEndPage(src + 1)
        st.getText(doc)
    } catch (t: Throwable) { Diag.handle(t);
    }
    val out = ArrayList<EBlock>()
    for (w in words) {
        if (out.size >= 500) break
        val last = if (out.isEmpty()) null else out[out.size - 1]
        if (last != null && abs(w.y - last.y) < last.fs * 0.4f && w.x - last.x2 < last.fs * 0.9f && w.x - last.x2 > -last.fs * 0.6f) {
            last.text = last.text + " " + w.text
            last.x2 = max(last.x2, w.x2)
        } else {
            out.add(w)
        }
    }
    return out
}

@Composable
internal fun EditPdfActivity.TextDialog(td: TextDlgData) {
    val c = Ink.colors
    var text by remember(td) { mutableStateOf(td.startText) }
    var bold by remember(td) { mutableStateOf(td.st.bold) }
    var italic by remember(td) { mutableStateOf(td.st.italic) }
    var font by remember(td) { mutableStateOf(td.st.font) }
    var fsize by remember(td) { mutableStateOf(td.st.size) }
    var color by remember(td) { mutableStateOf(td.st.color) }
    var align by remember(td) { mutableStateOf(td.st.align) }
    val fontNames = listOf("Sans", "Serif", "Mono")
    val an = listOf(tr("Left", "Влево"), tr("Center", "Центр"), tr("Right", "Вправо"))
    ScDialog(
        title = td.title,
        onDismiss = { textDlg = null },
        confirm = {
            ScTextBtn(tr("OK", "ОК"), {
                val st = TS(fsize, bold, italic, color, align, font)
                textDlg = null
                applyText(td.pg, td.existing, td.bi, td.blk, td.nx, td.ny, text, st, td.defColor)
            })
        },
        dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { textDlg = null }) }
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            EpTextField(text, { text = it }, tr("Type your text", "Напиши текст"))
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScChoice("B", bold) { bold = !bold }
                ScChoice("I", italic) { italic = !italic }
                ScChip(fontNames[font], height = 44) { font = (font + 1) % 3 }
                ScChip("A−", height = 44) { fsize = max(4f, fsize - 1f) }
                InkText(fsize.toInt().toString(), Modifier.width(36.dp), size = 15, color = c.text, align = TextAlign.Center)
                ScChip("A+", height = 44) { fsize = min(120f, fsize + 1f) }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (col in td.cols) {
                    val on = color == col
                    Box(
                        Modifier
                            .size(36.dp)
                            .scTap { color = col }
                            .clip(CircleShape)
                            .background(androidx.compose.ui.graphics.Color(col))
                            .border(if (on) 3.dp else 1.dp, if (on) c.primary else c.outline, CircleShape)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in 0 until 3) ScChoice(an[i], align == i, Modifier.weight(1f)) { align = i }
            }
            if (td.canRemove) {
                Spacer(Modifier.height(8.dp))
                ScRow(tr("Remove text", "Убрать текст"), danger = true) {
                    textDlg = null
                    removeText(td.pg, td.existing, td.bi, td.blk)
                }
            }
        }
    }
}

internal fun EditPdfActivity.applyText(pg: EPage, existing: EItem?, bi: Int, blk: EBlock?, nx: Float, ny: Float, txt: String, st: TS, defColor: Int) {
    if (existing != null) {
        pushUndo()
        existing.text = txt
        existing.size = st.size
        existing.bold = st.bold
        existing.italic = st.italic
        existing.color = st.color
        existing.align = st.align
        existing.font = st.font
        existing.deleted = false
        if (existing.kind == 1) {
            EditDraw.fit(existing)
            val sz = sizes[pg.src]
            existing.x = min(max(0f, existing.x), max(0f, sz[0] - existing.w))
            existing.y = min(max(0f, existing.y), max(0f, sz[1] - existing.h))
        }
    } else if (blk != null) {
        val same = txt == blk.text && st.size == blk.fs && st.bold == blk.bold && st.italic == blk.italic && st.font == blk.font && st.align == 0 && st.color == defColor
        if (same) return
        pushUndo()
        pg.items.add(blockItem(pg, blk, bi, txt, st, false))
    } else {
        if (txt.isBlank()) return
        pushUndo()
        val sz = sizes[pg.src]
        val e = EItem(1, -1, nx, ny - st.size * 0.6f, 10f, 10f, txt, st.size, st.bold, st.italic, st.color, st.align, st.font, 0, false, Color.WHITE, 0f)
        EditDraw.fit(e)
        e.x = min(max(0f, e.x), max(0f, sz[0] - e.w))
        e.y = min(max(0f, e.y), max(0f, sz[1] - e.h))
        pg.items.add(e)
    }
    hintOn = false
    refreshList()
}

internal fun EditPdfActivity.addImage(u: Uri) {
    val pos = currentPage()
    exec.execute {
        var bmp: Bitmap? = null
        try {
            val o = BitmapFactory.Options()
            o.inJustDecodeBounds = true
            contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, o) }
            var s = 1
            while (max(o.outWidth, o.outHeight) / s > 1600) s *= 2
            val o2 = BitmapFactory.Options()
            o2.inSampleSize = s
            var b = contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, o2) }
            if (b != null) {
                var ori = 1
                try {
                    val ex = contentResolver.openInputStream(u)?.use { ExifInterface(it) }
                    if (ex != null) ori = ex.getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
                } catch (t: Throwable) { Diag.handle(t);
                }
                val deg = if (ori == 6) 90f else if (ori == 3) 180f else if (ori == 8) 270f else 0f
                if (deg != 0f) {
                    val m = Matrix()
                    m.postRotate(deg)
                    val rb = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
                    if (rb !== b) b.recycle()
                    b = rb
                }
            }
            bmp = b
        } catch (t: Throwable) { Diag.handle(t);
            bmp = null
        }
        ui.post {
            val b = bmp
            if (b == null || pos < 0 || pos >= pages.size) {
                toast(tr("Could not open this picture", "Не удалось открыть фото"))
            } else {
                val pg = pages[pos]
                val sz = sizes[pg.src]
                var w = sz[0] * 0.4f
                var h = w * b.height / b.width
                if (h > sz[1] * 0.6f) {
                    h = sz[1] * 0.6f
                    w = h * b.width / b.height
                }
                val id = imgSeq++
                imgs[id] = b
                pushUndo()
                pg.items.add(EItem(2, -1, (sz[0] - w) / 2f, (sz[1] - h) / 2f, w, h, "", 0f, false, false, 0, 0, 0, id, false, Color.WHITE, 0f))
                hintOn = false
                refreshList()
            }
        }
    }
}

internal fun EditPdfActivity.buildOutput(snap: List<EPage>, out: File): Boolean {
    val r = renderer ?: return false
    val sf = srcFile ?: return false
    val editedFile = TempFiles.fresh(cacheDir, "edit_pages", ".pdf")
    val edIdx = HashMap<Int, Int>()
    var k = 0
    val ed = PdfDocument()
    try {
        for (pos in snap.indices) {
            if (snap[pos].items.isEmpty()) continue
            rasterPage(r, ed, snap[pos], k)
            edIdx[pos] = k
            k++
        }
        if (k > 0) FileOutputStream(editedFile).use { ed.writeTo(it) }
    } finally {
        ed.close()
    }
    var ok = false
    var sd: PDDocument? = null
    var ep: PDDocument? = null
    var target: PDDocument? = null
    try {
        val sdd = FileInputStream(sf).use { PDDocument.load(it) }
        sd = sdd
        var epd: PDDocument? = null
        if (k > 0) {
            epd = FileInputStream(editedFile).use { PDDocument.load(it) }
            ep = epd
        }
        if (sdd.isEncrypted) throw Exception("encrypted")
        val tg = PDDocument()
        target = tg
        for (pos in snap.indices) {
            val ei = edIdx[pos]
            val np = if (ei != null && epd != null) tg.importPage(epd.getPage(ei)) else tg.importPage(sdd.getPage(snap[pos].src))
            val keep = ArrayList<PDAnnotation>()
            if (ei == null || epd == null) {
                // Pages you did not change keep their web links and markings.
                try {
                    for (a in np.annotations) {
                        val isUri = a is com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink &&
                            a.destination == null && a.action is com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionURI
                        if (PdfKeep.keepSubtype(a.subtype, isUri)) {
                            a.cosObject.removeItem(com.tom_roush.pdfbox.cos.COSName.P)
                            a.cosObject.removeItem(com.tom_roush.pdfbox.cos.COSName.getPDFName("Popup"))
                            keep.add(a)
                        }
                    }
                } catch (t: Throwable) { Diag.handle(t);
                    keep.clear()
                }
            }
            np.setAnnotations(keep)
        }
        FileOutputStream(out).use { tg.save(it) }
        ok = true
    } catch (t: Throwable) { Diag.handle(t);
        ok = false
    } finally {
        try {
            target?.close()
        } catch (t: Throwable) { Diag.handle(t);
        }
        try {
            ep?.close()
        } catch (t: Throwable) { Diag.handle(t);
        }
        try {
            sd?.close()
        } catch (t: Throwable) { Diag.handle(t);
        }
        TempFiles.delete(editedFile)
    }
    if (ok) return true
    fallbackUsed = true
    val all = PdfDocument()
    try {
        for (pos in snap.indices) rasterPage(r, all, snap[pos], pos)
        FileOutputStream(out).use { all.writeTo(it) }
        return true
    } catch (t: Throwable) { Diag.handle(t);
        return false
    } finally {
        all.close()
    }
}

internal fun EditPdfActivity.restoreDraft() {
    showBusy(tr("Opening your unfinished edit...", "Открываю незаконченную правку..."))
    val cache = cacheDir
    exec.execute {
        var parsed: EditDraft.Parsed? = null
        val loaded = HashMap<Int, Bitmap>()
        try {
            parsed = EditDraft.parse(File(EditDraft.dir(cache), EditDraft.STATE).readText())
            if (parsed != null) {
                for (id in parsed.imgIds) {
                    val b = BitmapFactory.decodeFile(File(EditDraft.dir(cache), "img_" + id + ".png").absolutePath)
                    if (b == null) { parsed = null; break }
                    loaded[id] = b
                }
            }
        } catch (t: Throwable) { Diag.handle(t);
            parsed = null
        }
        ui.post {
            busyMsg = null
            val pr = parsed
            if (pr == null) {
                EditDraft.clear(cache)
                toast(tr("The unfinished edit could not be restored.", "Не удалось восстановить правку."))
                pickPdf()
            } else {
                imgs.putAll(loaded)
                draftImgs.addAll(loaded.keys)
                pendingRestore = pr
                loadPdf(Uri.fromFile(File(EditDraft.dir(cache), EditDraft.SRC)))
            }
        }
    }
}
