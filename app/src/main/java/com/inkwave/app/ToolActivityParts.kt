package com.inkwave.app

import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.multipdf.LayerUtility
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.util.Matrix as PdfMatrix
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotation
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.util.LruCache
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.Toast
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

// Parts of ToolActivity moved out of Tools.kt so each file has one job. They behave exactly as before.

@Composable
internal fun ToolActivity.PageCell(i: Int, rv: Int) {
    val pr = pages.getOrNull(i) ?: return
    val c = Ink.colors
    val bmp = thumb(pr)
    val lifted = i == dragIdx
    val sel = pr.sel
    val rot = pr.rot
    val shape = RoundedCornerShape(22.dp)
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val ring = if (lifted) c.text else c.primary
    val tint = c.primary.copy(alpha = 0.18f)
    val dot = c.subtle.copy(alpha = 0.35f)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f / 1.38f)
            .scTap(onLong = { startDrag(i) }) { toggleSel(i) }
            .clip(shape)
            .background(c.surface3)
            .drawBehind {
                val w = size.width
                val h = size.height
                if (bmp != null) {
                    drawIntoCanvas { cv ->
                        val a = cv.nativeCanvas
                        val pad = 8.dp.toPx()
                        val aw = w - 2f * pad
                        val ah = h - 2f * pad
                        val swap = rot % 180 != 0
                        val bw = if (swap) bmp.height.toFloat() else bmp.width.toFloat()
                        val bh = if (swap) bmp.width.toFloat() else bmp.height.toFloat()
                        val sc = min(aw / bw, ah / bh)
                        a.save()
                        a.translate(w / 2f, h / 2f)
                        a.rotate(rot.toFloat())
                        val dw = bmp.width * sc
                        val dh = bmp.height * sc
                        paint.color = Color.WHITE
                        a.drawBitmap(bmp, null, RectF(-dw / 2f, -dh / 2f, dw / 2f, dh / 2f), paint)
                        a.restore()
                    }
                } else {
                    drawCircle(dot, radius = 9.dp.toPx(), center = center)
                }
                if (sel) drawRect(tint)
            }
            .then(if (sel || lifted) Modifier.border(3.dp, ring, shape) else Modifier)
    ) {
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .padding(6.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(c.surface2)
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) { InkText((i + 1).toString(), size = 12, color = c.text) }
        if (sel) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(c.primary),
                contentAlignment = Alignment.Center
            ) { Box(Modifier.size(8.dp).clip(CircleShape).background(c.onPrimary)) }
        }
    }
}

internal fun ToolActivity.addDocs(uris: List<Uri>) {
    showBusy(tr("Opening...", "Открываю..."))
    exec.execute {
        var failed = false
        val added = ArrayList<PageRef>()
        for (u in uris) {
            try {
                val pfd = contentResolver.openFileDescriptor(u, "r") ?: throw Exception("no file")
                val r = PdfRenderer(pfd)
                val di = docs.size
                docs.add(Doc(u, pfd, r))
                for (i in 0 until r.pageCount) added.add(PageRef(di, i, 0, false))
            } catch (e: Exception) {
                failed = true
            }
        }
        runOnUiThread {
            busyMsg = null
            if (failed) toast(tr("A PDF could not be opened (it may be locked)", "Не удалось открыть PDF (возможно, он закрыт паролем)"))
            if (added.isEmpty()) {
                if (pages.isEmpty()) finish()
            } else {
                pushUndo()
                pages.addAll(added)
                refresh()
                if (!isEditor()) afterLoad()
            }
        }
    }
}

@Composable
internal fun ToolActivity.ToolDialogs() {
    val c = Ink.colors
    val b = busyMsg
    if (b != null) BusyDialog(b, cancelAction)
    when (val d = dlg) {
        null -> {}
        is ToolDlg.Delete -> ScDialog(
            title = tr("Delete pages", "Удалить страницы"),
            onDismiss = { dlg = null },
            confirm = { ScTextBtn(tr("Delete", "Удалить"), { dlg = null; doDelete(d.s) }) },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null }) }
        ) {
            InkText(tr("Delete " + d.s.size + " selected page(s)? You can undo this.", "Удалить выбранные страницы: " + d.s.size + "? Это можно отменить."), size = 15, color = c.text)
        }
        is ToolDlg.Watermark -> {
            var txt by remember { mutableStateOf("") }
            var col by remember { mutableIntStateOf(0) }
            var strength by remember { mutableIntStateOf(1) }
            var layout by remember { mutableIntStateOf(0) }
            var size by remember { mutableIntStateOf(1) }
            var first by remember { mutableStateOf(false) }
            var mode by remember { mutableIntStateOf(0) }
            var rng by remember { mutableStateOf("") }
            var par by remember { mutableIntStateOf(0) }
            val pic = wmPicture
            val st = WmStyle(col, strength, layout, size, first)
            ScDialog(
                title = tr("Watermark", "Водяной знак"),
                onDismiss = { },
                cancelable = false,
                confirm = {
                    ScTextBtn(tr("Apply", "Применить"), {
                        val w = txt.trim()
                        if (!PageRange.valid(rng)) {
                            toast(tr("Check the page range", "Проверьте диапазон страниц"))
                        } else if (mode == 1 && pic == null) {
                            toast(tr("Choose a picture", "Выберите картинку"))
                        } else if (mode == 0 && w.isEmpty()) {
                            toast(tr("Please type a word", "Напиши слово"))
                        } else {
                            dlg = null
                            val base = if (mode == 1 && pic != null) Stamp.picture(pic, strength, layout, size, first) else Stamp.watermark(w, st)
                            runExport(pages.toList(), Stamp.limit(base, rng, par))
                        }
                    })
                },
                dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null; finish() }) }
            ) {
                Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScChoice(tr("Text", "Текст"), mode == 0, height = 38, hpad = 14) { mode = 0 }
                        ScChoice(tr("Picture", "Картинка"), mode == 1, height = 38, hpad = 14) { mode = 1 }
                    }
                    if (mode == 0) {
                        ToolField(txt, { txt = it }, tr("For example: CONFIDENTIAL", "Например: КОПИЯ"))
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            ScChoice(if (pic == null) tr("Choose a picture", "Выбрать картинку") else tr("Change picture", "Другая картинка"), false, height = 38, hpad = 14) { pickWatermarkPicture() }
                            if (pic != null) InkText(tr("Picture ready", "Картинка выбрана"), size = 13, color = c.subtle)
                        }
                    }
                    val shown = txt.trim().ifEmpty { tr("SAMPLE", "ОБРАЗЕЦ") }
                    val ov = remember(shown, col, strength, layout, size, first, mode, pic, rng, par) {
                        Stamp.limit(if (mode == 1 && pic != null) Stamp.picture(pic, strength, layout, size, first) else Stamp.watermark(shown, st), rng, par)
                    }
                    Box(Modifier.fillMaxWidth(0.55f).align(Alignment.CenterHorizontally)) { StampPreview(ov) }
                    InkText(tr("Colour", "Цвет"), size = 13, weight = androidx.compose.ui.text.font.FontWeight.Bold, color = c.subtle)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        for (k in 0..3) {
                            Box(
                                Modifier.size(40.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color(Stamp.WM_COLORS[k]))
                                    .border(if (col == k) 4.dp else 0.dp, c.primary, CircleShape)
                                    .scTap { col = k }
                            )
                        }
                    }
                    InkText(tr("Strength", "Насыщенность"), size = 13, weight = androidx.compose.ui.text.font.FontWeight.Bold, color = c.subtle)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScChoice(tr("Light", "Слабая"), strength == 0, height = 38, hpad = 14) { strength = 0 }
                        ScChoice(tr("Medium", "Средняя"), strength == 1, height = 38, hpad = 14) { strength = 1 }
                        ScChoice(tr("Strong", "Сильная"), strength == 2, height = 38, hpad = 14) { strength = 2 }
                    }
                    InkText(tr("Position", "Положение"), size = 13, weight = androidx.compose.ui.text.font.FontWeight.Bold, color = c.subtle)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScChoice(tr("Diagonal", "Наискосок"), layout == 0, height = 38, hpad = 12) { layout = 0 }
                        ScChoice(tr("Middle", "По центру"), layout == 1, height = 38, hpad = 12) { layout = 1 }
                        ScChoice(tr("Top", "Сверху"), layout == 2, height = 38, hpad = 12) { layout = 2 }
                    }
                    InkText(tr("Size", "Размер"), size = 13, weight = androidx.compose.ui.text.font.FontWeight.Bold, color = c.subtle)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScChoice(tr("Small", "Малый"), size == 0, height = 38, hpad = 14) { size = 0 }
                        ScChoice(tr("Medium", "Средний"), size == 1, height = 38, hpad = 14) { size = 1 }
                        ScChoice(tr("Large", "Большой"), size == 2, height = 38, hpad = 14) { size = 2 }
                    }
                    InkText(tr("Pages", "Страницы"), size = 13, weight = androidx.compose.ui.text.font.FontWeight.Bold, color = c.subtle)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScChoice(tr("All pages", "Все"), !first, height = 38, hpad = 14) { first = false }
                        ScChoice(tr("First page only", "Только первая"), first, height = 38, hpad = 14) { first = true }
                    }
                    PageSpecRows(rng, { rng = it }, par, { par = it })
                }
            }
        }
        is ToolDlg.Numbers -> {
            var fmt by remember { mutableIntStateOf(0) }
            var pos by remember { mutableIntStateOf(4) }
            var size by remember { mutableIntStateOf(1) }
            var startTxt by remember { mutableStateOf("1") }
            var skip by remember { mutableStateOf(false) }
            var rng by remember { mutableStateOf("") }
            var par by remember { mutableIntStateOf(0) }
            val ru = tr("en", "ru") == "ru"
            val st = NumStyle(fmt, pos, size, (startTxt.toIntOrNull() ?: 1).coerceIn(0, 9999), skip)
            ScDialog(
                title = tr("Page numbers", "Номера страниц"),
                onDismiss = { },
                cancelable = false,
                confirm = {
                    ScTextBtn(tr("Apply", "Применить"), {
                        if (!PageRange.valid(rng)) toast(tr("Check the page range", "Проверьте диапазон страниц"))
                        else { dlg = null; runExport(pages.toList(), Stamp.limit(Stamp.numbers(st, ru), rng, par)) }
                    })
                },
                dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null; finish() }) }
            ) {
                Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val ov = remember(fmt, pos, size, startTxt, skip, rng, par) { Stamp.limit(Stamp.numbers(st, ru), rng, par) }
                    Box(Modifier.fillMaxWidth(0.55f).align(Alignment.CenterHorizontally)) { StampPreview(ov, pageIndex = if (skip) 1 else 0, pages = 12) }
                    InkText(tr("Style", "Вид"), size = 13, weight = androidx.compose.ui.text.font.FontWeight.Bold, color = c.subtle)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScChoice("7", fmt == 0, height = 38, hpad = 14) { fmt = 0 }
                        ScChoice(tr("Page 7", "Стр. 7"), fmt == 1, height = 38, hpad = 12) { fmt = 1 }
                        ScChoice("7 / 12", fmt == 2, height = 38, hpad = 12) { fmt = 2 }
                    }
                    Row {
                        ScChoice(tr("Page 7 of 12", "Стр. 7 из 12"), fmt == 3, height = 38, hpad = 14) { fmt = 3 }
                    }
                    InkText(tr("Top", "Сверху"), size = 13, weight = androidx.compose.ui.text.font.FontWeight.Bold, color = c.subtle)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScChoice(tr("Left", "Слева"), pos == 0, height = 38, hpad = 14) { pos = 0 }
                        ScChoice(tr("Centre", "Центр"), pos == 1, height = 38, hpad = 14) { pos = 1 }
                        ScChoice(tr("Right", "Справа"), pos == 2, height = 38, hpad = 14) { pos = 2 }
                    }
                    InkText(tr("Bottom", "Снизу"), size = 13, weight = androidx.compose.ui.text.font.FontWeight.Bold, color = c.subtle)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScChoice(tr("Left", "Слева"), pos == 3, height = 38, hpad = 14) { pos = 3 }
                        ScChoice(tr("Centre", "Центр"), pos == 4, height = 38, hpad = 14) { pos = 4 }
                        ScChoice(tr("Right", "Справа"), pos == 5, height = 38, hpad = 14) { pos = 5 }
                    }
                    InkText(tr("Size", "Размер"), size = 13, weight = androidx.compose.ui.text.font.FontWeight.Bold, color = c.subtle)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScChoice(tr("Small", "Малый"), size == 0, height = 38, hpad = 14) { size = 0 }
                        ScChoice(tr("Medium", "Средний"), size == 1, height = 38, hpad = 14) { size = 1 }
                        ScChoice(tr("Large", "Большой"), size == 2, height = 38, hpad = 14) { size = 2 }
                    }
                    InkText(tr("Start at number", "Начать с номера"), size = 13, weight = androidx.compose.ui.text.font.FontWeight.Bold, color = c.subtle)
                    ToolField(startTxt, { v -> startTxt = v.filter { it.isDigit() }.take(4) }, "1")
                    Row {
                        ScChoice(tr("Skip the first page", "Пропустить первую страницу"), skip, height = 38, hpad = 14) { skip = !skip }
                    }
                    PageSpecRows(rng, { rng = it }, par, { par = it })
                }
            }
        }
        is ToolDlg.Header -> HeaderDialog()
        is ToolDlg.Crop -> CropDialog()
        is ToolDlg.Layout -> LayoutDialog()
        is ToolDlg.Saved -> SavedPdfDialog(this, d.u) { dlg = null }
        is ToolDlg.Leave -> ScDialog(
            title = tr("Leave without saving?", "Выйти без сохранения?"),
            onDismiss = { dlg = null },
            confirm = { ScTextBtn(tr("Leave", "Выйти"), { dlg = null; finish() }) },
            dismiss = { ScTextBtn(tr("Stay", "Остаться"), { dlg = null }) }
        ) {
            InkText(tr("Your changes to these pages have not been saved. If you leave now, they will be lost.", "Изменения страниц не сохранены. Если выйти сейчас, они будут потеряны."), size = 15, color = c.text)
        }
        is ToolDlg.Message -> ScDialog(
            onDismiss = { },
            cancelable = false,
            confirm = { ScTextBtn(tr("Close", "Закрыть"), { dlg = null; finish() }) }
        ) {
            InkText(d.text, size = 15, color = c.text)
        }
    }
}

internal fun ToolActivity.startSign() {
    val sel = pages.filter { it.sel }
    if (sel.size != 1) {
        toast(tr("Tap ONE page to sign", "Нажми на ОДНУ страницу для подписи"))
        return
    }
    val target = sel[0]
    SigKit.pick(this) { f ->
        signFile = f
        signPageIdx = pages.indexOf(target)
        showBusy(tr("Preparing the page...", "Готовлю страницу..."))
        exec.execute {
            var ok = false
            try {
                val bmp = renderScaled(target.doc, target.idx, dpiScale(110f), PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                if (bmp != null) {
                    val rb = ScanImg.rotate(bmp, target.rot)
                    FileOutputStream(File(cacheDir, "sign_page.jpg")).use { rb.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                    ok = true
                }
            } catch (e: Throwable) { Diag.handle(e);
                ok = false
            }
            runOnUiThread {
                busyMsg = null
                if (!ok) {
                    toast(tr("Could not prepare the page", "Не получилось подготовить страницу"))
                } else {
                    val i = Intent(this, SignPlaceActivity::class.java)
                    i.putExtra("page", File(cacheDir, "sign_page.jpg").absolutePath)
                    i.putExtra("sig", f.absolutePath)
                    startActivityForResult(i, 61)
                }
            }
        }
    }
}

internal fun ToolActivity.startMarkup() {
    val sel = pages.filter { it.sel }
    if (sel.size != 1) {
        toast(tr("Tap ONE page to draw on", "Нажми на ОДНУ страницу для пометок"))
        return
    }
    val target = sel[0]
    markPageIdx = pages.indexOf(target)
    showBusy(tr("Preparing the page...", "Готовлю страницу..."))
    exec.execute {
        var ok = false
        try {
            val bmp = renderScaled(target.doc, target.idx, dpiScale(110f), PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            if (bmp != null) {
                val rb = ScanImg.rotate(bmp, target.rot)
                FileOutputStream(File(cacheDir, "markup_page.jpg")).use { rb.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                ok = true
            }
        } catch (e: Throwable) { Diag.handle(e);
            ok = false
        }
        runOnUiThread {
            busyMsg = null
            if (!ok) {
                toast(tr("Could not prepare the page", "Не получилось подготовить страницу"))
            } else {
                MarkKit.initial = ArrayList()
                MarkKit.result = null
                val mi = Intent(this, MarkupActivity::class.java)
                mi.putExtra("page", File(cacheDir, "markup_page.jpg").absolutePath)
                startActivityForResult(mi, 62)
            }
        }
    }
}

internal fun ToolActivity.runExport(refs: List<PageRef>, overlay: ((Canvas, Int, Int, Float, Float) -> Unit)?) {
    showBusy(tr("Making your PDF...", "Создаю PDF..."), true)
    TempFiles.delete(outPdf)
    val out = TempFiles.fresh(cacheDir, "tool_out", ".pdf")
    outPdf = out
    val j = startJob()
    val snap = refs.map { PageRef(it.doc, it.idx, it.rot, false) }
    exec.execute {
        var ok = false
        if (overlay == null && (tool == 0 || tool == 1 || tool == 2 || tool == 3 || tool == 15)) {
            ok = try {
                buildPdfKeep(snap, out) { n ->
                    j.check()
                    runOnUiThread { if (!j.cancelled) busyMsg = tr("Page ", "Страница ") + n + " / " + snap.size }
                }
            } catch (e: Throwable) { Diag.handle(e);
                false
            }
        }
        if (!ok && !j.cancelled) {
            ok = try {
                buildPdf(snap, overlay, out) { n ->
                    j.check()
                    runOnUiThread { if (!j.cancelled) busyMsg = tr("Page ", "Страница ") + n + " / " + snap.size }
                }
            } catch (e: JobCancelled) {
                false
            }
        }
        runOnUiThread {
            if (j.cancelled) {
                TempFiles.delete(out)
                return@runOnUiThread
            }
            busyMsg = null
            if (!ok) {
                toast(tr("Could not make the PDF", "Не получилось создать PDF"))
            } else {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
                i.addCategory(Intent.CATEGORY_OPENABLE)
                i.type = "application/pdf"
                i.putExtra(Intent.EXTRA_TITLE, "InkWave_" + stamp + ".pdf")
                startActivityForResult(i, 11)
            }
        }
    }
}

internal fun ToolActivity.buildPdfKeep(refs: List<PageRef>, out: File, onProg: (Int) -> Unit): Boolean {
    val target = PDDocument()
    val sources = HashMap<Int, PDDocument>()
    try {
        var n = 0
        for (pr in refs) {
            var src = sources[pr.doc]
            if (src == null) {
                val st = contentResolver.openInputStream(docs[pr.doc].uri) ?: return false
                val loaded = st.use { s -> PDDocument.load(s) }
                sources[pr.doc] = loaded
                src = loaded
            }
            if (src.isEncrypted) return false
            if (pr.idx < 0 || pr.idx >= src.numberOfPages) return false
            val np = target.importPage(src.getPage(pr.idx))
            np.setAnnotations(keepableAnnotations(np))
            val rot = ((pr.rot % 360) + 360) % 360
            if (rot != 0) np.setRotation(((np.getRotation() + rot) % 360 + 360) % 360)
            n++
            onProg(n)
        }
        if (n == 0) return false
        FileOutputStream(out).use { o -> target.save(o) }
        return true
    } catch (e: Throwable) { Diag.handle(e);
        return false
    } finally {
        try {
            target.close()
        } catch (e: Throwable) { Diag.handle(e);
        }
        for (sd in sources.values) {
            try {
                sd.close()
            } catch (e: Throwable) { Diag.handle(e);
            }
        }
    }
}

internal fun ToolActivity.buildPdf(refs: List<PageRef>, overlay: ((Canvas, Int, Int, Float, Float) -> Unit)?, out: File, onProg: (Int) -> Unit): Boolean {
    val doc = PdfDocument()
    try {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        var n = 0
        for (pr in refs) {
            val sz = pageSize(pr.doc, pr.idx)
            val pw0 = sz[0]
            val ph0 = sz[1]
            val bmp = renderScaled(pr.doc, pr.idx, dpiScale(150f), PdfRenderer.Page.RENDER_MODE_FOR_PRINT) ?: return false  // a page that cannot be drawn is a failure, never a quiet gap
            val rot = ((pr.rot % 360) + 360) % 360
            val ow = if (rot % 180 == 0) pw0 else ph0
            val oh = if (rot % 180 == 0) ph0 else pw0
            val pg = doc.startPage(PdfDocument.PageInfo.Builder(ow, oh, n + 1).create())
            val cv = pg.canvas
            val m = Matrix()
            m.postScale(pw0.toFloat() / bmp.width, ph0.toFloat() / bmp.height)
            if (rot == 90) {
                m.postRotate(90f)
                m.postTranslate(ph0.toFloat(), 0f)
            } else if (rot == 180) {
                m.postRotate(180f)
                m.postTranslate(pw0.toFloat(), ph0.toFloat())
            } else if (rot == 270) {
                m.postRotate(270f)
                m.postTranslate(0f, pw0.toFloat())
            }
            cv.drawBitmap(bmp, m, paint)
            if (overlay != null) overlay(cv, n, refs.size, ow.toFloat(), oh.toFloat())
            doc.finishPage(pg)
            bmp.recycle()
            n++
            onProg(n)
        }
        if (n == 0) return false
        FileOutputStream(out).use { doc.writeTo(it) }
        return true
    } catch (e: Exception) {
        return false
    } finally {
        doc.close()
    }
}

@Composable
internal fun ToolActivity.CropDialog() {
    val c = Ink.colors
    val rv = rev
    var l by remember { mutableFloatStateOf(0f) }
    var t by remember { mutableFloatStateOf(0f) }
    var r by remember { mutableFloatStateOf(0f) }
    var b by remember { mutableFloatStateOf(0f) }
    val targets = cropTargets()
    val first = targets.firstOrNull()
    val bmp = if (first != null) thumb(first) else null
    val frame = c.primary.toArgb()
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val summary = if (pages.any { it.sel }) tr("Crop " + targets.size + " selected page(s)", "Обрезать выбранные страницы: " + targets.size) else tr("Crop all " + pages.size + " pages", "Обрезать все страницы: " + pages.size)
    ScDialog(
        title = tr("Crop pages", "Обрезать страницы"),
        onDismiss = { dlg = null },
        confirm = { ScTextBtn(tr("Crop", "Обрезать"), { dlg = null; runCrop(l, t, r, b) }) },
        dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null }) }
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            InkText(summary, size = 14, color = c.subtle)
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surface3)
                    .drawBehind {
                        val w = size.width
                        val h = size.height
                        val bm = bmp
                        if (bm != null) {
                            drawIntoCanvas { cv ->
                                val a = cv.nativeCanvas
                                val pad = 10.dp.toPx()
                                val sc = min((w - 2f * pad) / bm.width, (h - 2f * pad) / bm.height)
                                val dw = bm.width * sc
                                val dh = bm.height * sc
                                val x0 = (w - dw) / 2f
                                val y0 = (h - dh) / 2f
                                paint.style = Paint.Style.FILL
                                paint.color = Color.WHITE
                                a.drawBitmap(bm, null, RectF(x0, y0, x0 + dw, y0 + dh), paint)
                                val cl = x0 + dw * l
                                val cr = x0 + dw * (1f - r)
                                val ct = y0 + dh * t
                                val cb = y0 + dh * (1f - b)
                                paint.color = Color.argb(120, 0, 0, 0)
                                a.drawRect(x0, y0, x0 + dw, ct, paint)
                                a.drawRect(x0, cb, x0 + dw, y0 + dh, paint)
                                a.drawRect(x0, ct, cl, cb, paint)
                                a.drawRect(cr, ct, x0 + dw, cb, paint)
                                paint.color = frame
                                paint.style = Paint.Style.STROKE
                                paint.strokeWidth = 2.5f * density
                                a.drawRect(cl, ct, cr, cb, paint)
                            }
                        }
                    }
            )
            Spacer(Modifier.height(8.dp))
            CropSlider(tr("Top", "Сверху"), t) { t = it }
            CropSlider(tr("Bottom", "Снизу"), b) { b = it }
            CropSlider(tr("Left", "Слева"), l) { l = it }
            CropSlider(tr("Right", "Справа"), r) { r = it }
            Spacer(Modifier.height(4.dp))
            InkText(tr("The cut edges are hidden, not erased.", "Обрезанные края скрыты, а не стёрты."), size = 12, color = c.subtle)
        }
    }
}

@Composable
internal fun ToolActivity.LayoutDialog() {
    val c = Ink.colors
    var per by remember { mutableIntStateOf(1) }
    var paper by remember { mutableIntStateOf(0) }
    var border by remember { mutableStateOf(true) }
    val nums = listOf(2, 4, 6)
    val sheets = (pages.size + nums[per] - 1) / nums[per]
    ScDialog(
        title = tr("Multi page layout", "Несколько страниц на листе"),
        onDismiss = { dlg = null },
        confirm = { ScTextBtn(tr("Make PDF", "Создать PDF"), { dlg = null; runLayout(nums[per], paper, border) }) },
        dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null }) }
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InkText(tr("Pages on one sheet", "Страниц на листе"), size = 14, color = c.subtle)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in 0..2) ScChoice(nums[i].toString(), per == i, Modifier.weight(1f)) { per = i }
            }
            InkText(tr("Paper", "Бумага"), size = 14, color = c.subtle)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScChoice("A4", paper == 0, Modifier.weight(1f)) { paper = 0 }
                ScChoice("Letter", paper == 1, Modifier.weight(1f)) { paper = 1 }
            }
            InkText(tr("Lines around the pages", "Рамки вокруг страниц"), size = 14, color = c.subtle)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScChoice(tr("On", "Есть"), border, Modifier.weight(1f)) { border = true }
                ScChoice(tr("Off", "Нет"), !border, Modifier.weight(1f)) { border = false }
            }
            InkText(tr("Result: ", "Итого: ") + pages.size + tr(" pages on ", " стр. на ") + sheets + tr(" sheet(s)", " лист(ах)"), size = 14, color = c.text)
        }
    }
}

internal fun ToolActivity.runCustom(total: Int, keep: (File, (Int) -> Unit) -> Boolean, fallback: (File, (Int) -> Unit) -> Boolean) {
    showBusy(tr("Making your PDF...", "Создаю PDF..."), true)
    TempFiles.delete(outPdf)
    val out = TempFiles.fresh(cacheDir, "tool_out", ".pdf")
    outPdf = out
    val j = startJob()
    exec.execute {
        val prog: (Int) -> Unit = { n ->
            j.check()
            runOnUiThread { if (!j.cancelled) busyMsg = tr("Page ", "Страница ") + n + " / " + total }
        }
        var ok = try {
            keep(out, prog)
        } catch (e: Throwable) { Diag.handle(e);
            false
        }
        if (!ok && !j.cancelled) {
            ok = try {
                fallback(out, prog)
            } catch (e: Throwable) { Diag.handle(e);
                false
            }
        }
        runOnUiThread {
            if (j.cancelled) {
                TempFiles.delete(out)
                return@runOnUiThread
            }
            busyMsg = null
            if (!ok) {
                toast(tr("Could not make the PDF", "Не получилось создать PDF"))
            } else {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
                i.addCategory(Intent.CATEGORY_OPENABLE)
                i.type = "application/pdf"
                i.putExtra(Intent.EXTRA_TITLE, "InkWave_" + stamp + ".pdf")
                startActivityForResult(i, 11)
            }
        }
    }
}

internal fun ToolActivity.cropRect(box: PDRectangle, rotIn: Int, m: FloatArray): PDRectangle {
    val rot = ((rotIn % 360) + 360) % 360
    val bw = box.width
    val bh = box.height
    val dw = if (rot == 90 || rot == 270) bh else bw
    val dh = if (rot == 90 || rot == 270) bw else bh
    val xa = m[0] * dw
    val xb = dw * (1f - m[2])
    val ya = m[3] * dh
    val yb = dh * (1f - m[1])
    fun toU(x: Float, y: Float): Float = when (rot) {
        90 -> bw - y
        180 -> bw - x
        270 -> y
        else -> x
    }
    fun toV(x: Float, y: Float): Float = when (rot) {
        90 -> x
        180 -> bh - y
        270 -> bh - x
        else -> y
    }
    val u1 = toU(xa, ya)
    val u2 = toU(xb, yb)
    val v1 = toV(xa, ya)
    val v2 = toV(xb, yb)
    val ux0 = min(u1, u2)
    val ux1 = max(u1, u2)
    val vy0 = min(v1, v2)
    val vy1 = max(v1, v2)
    return PDRectangle(box.lowerLeftX + ux0, box.lowerLeftY + vy0, ux1 - ux0, vy1 - vy0)
}

internal fun ToolActivity.buildPdfCrop(refs: List<PageRef>, flags: BooleanArray, m: FloatArray, out: File, onProg: (Int) -> Unit): Boolean {
    val target = PDDocument()
    val sources = HashMap<Int, PDDocument>()
    try {
        var n = 0
        for ((k, pr) in refs.withIndex()) {
            var src = sources[pr.doc]
            if (src == null) {
                val st = contentResolver.openInputStream(docs[pr.doc].uri) ?: return false
                val loaded = st.use { s -> PDDocument.load(s) }
                sources[pr.doc] = loaded
                src = loaded
            }
            if (src.isEncrypted) return false
            if (pr.idx < 0 || pr.idx >= src.numberOfPages) return false
            val np = target.importPage(src.getPage(pr.idx))
            np.setAnnotations(keepableAnnotations(np))
            val rot = ((pr.rot % 360) + 360) % 360
            if (rot != 0) np.setRotation(((np.getRotation() + rot) % 360 + 360) % 360)
            if (flags[k]) {
                val nb = cropRect(np.getCropBox(), np.getRotation(), m)
                np.setCropBox(nb)
                np.setMediaBox(nb)
            }
            n++
            onProg(n)
        }
        if (n == 0) return false
        FileOutputStream(out).use { o -> target.save(o) }
        return true
    } catch (e: Throwable) { Diag.handle(e);
        return false
    } finally {
        try {
            target.close()
        } catch (e: Throwable) { Diag.handle(e);
        }
        for (sd in sources.values) {
            try {
                sd.close()
            } catch (e: Throwable) { Diag.handle(e);
            }
        }
    }
}

internal fun ToolActivity.buildCropImages(refs: List<PageRef>, flags: BooleanArray, m: FloatArray, out: File, onProg: (Int) -> Unit): Boolean {
    val doc = PdfDocument()
    try {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        var n = 0
        for ((k, pr) in refs.withIndex()) {
            val sz = pageSize(pr.doc, pr.idx)
            val bmp0 = renderScaled(pr.doc, pr.idx, dpiScale(150f), PdfRenderer.Page.RENDER_MODE_FOR_PRINT) ?: return false  // a page that cannot be drawn is a failure, never a quiet gap
            val rot = ((pr.rot % 360) + 360) % 360
            val bmp = if (rot == 0) {
                bmp0
            } else {
                val mx = Matrix()
                mx.postRotate(rot.toFloat())
                val r2 = Bitmap.createBitmap(bmp0, 0, 0, bmp0.width, bmp0.height, mx, true)
                bmp0.recycle()
                r2
            }
            val pw = if (rot % 180 == 0) sz[0] else sz[1]
            val ph = if (rot % 180 == 0) sz[1] else sz[0]
            val ml = if (flags[k]) m[0] else 0f
            val mt = if (flags[k]) m[1] else 0f
            val mr = if (flags[k]) m[2] else 0f
            val mb = if (flags[k]) m[3] else 0f
            val ow = max(1, (pw * (1f - ml - mr)).toInt())
            val oh = max(1, (ph * (1f - mt - mb)).toInt())
            val srcRect = android.graphics.Rect(
                (bmp.width * ml).toInt(),
                (bmp.height * mt).toInt(),
                (bmp.width * (1f - mr)).toInt(),
                (bmp.height * (1f - mb)).toInt()
            )
            val pg = doc.startPage(PdfDocument.PageInfo.Builder(ow, oh, n + 1).create())
            pg.canvas.drawBitmap(bmp, srcRect, RectF(0f, 0f, ow.toFloat(), oh.toFloat()), paint)
            doc.finishPage(pg)
            bmp.recycle()
            n++
            onProg(n)
        }
        if (n == 0) return false
        FileOutputStream(out).use { doc.writeTo(it) }
        return true
    } catch (e: JobCancelled) {
        throw e
    } catch (e: Exception) {
        return false
    } finally {
        doc.close()
    }
}

internal fun ToolActivity.buildLayout(refs: List<PageRef>, per: Int, paper: Int, border: Boolean, out: File, onProg: (Int) -> Unit): Boolean {
    val target = PDDocument()
    val lu = LayerUtility(target)
    val sources = HashMap<Int, PDDocument>()
    val origRot = HashMap<Int, Int>()
    var cs: PDPageContentStream? = null
    try {
        val ss = sheetSize(per, paper)
        var n = 0
        for ((i, pr) in refs.withIndex()) {
            var src = sources[pr.doc]
            if (src == null) {
                val st = contentResolver.openInputStream(docs[pr.doc].uri) ?: return false
                val loaded = st.use { s -> PDDocument.load(s) }
                sources[pr.doc] = loaded
                src = loaded
            }
            if (src.isEncrypted) return false
            if (pr.idx < 0 || pr.idx >= src.numberOfPages) return false
            val pg = src.getPage(pr.idx)
            val key = pr.doc * 100000 + pr.idx
            val r: Int = origRot[key] ?: run {
                val v = ((pg.getRotation() % 360) + 360) % 360
                origRot[key] = v
                pg.setRotation(0)
                v
            }
            val box = pg.getCropBox()
            val bw = box.width
            val bh = box.height
            val k = i % per
            if (k == 0) {
                cs?.close()
                val sheet = PDPage(PDRectangle(ss[0], ss[1]))
                target.addPage(sheet)
                cs = PDPageContentStream(target, sheet)
            }
            val cur = cs ?: return false
            val form = lu.importPageAsForm(src, pr.idx)
            val dw = if (r == 90 || r == 270) bh else bw
            val dh = if (r == 90 || r == 270) bw else bh
            val cell = cellOf(k, per, ss[0], ss[1])
            val s = min(cell[2] / dw, cell[3] / dh)
            val px = cell[0] + (cell[2] - dw * s) / 2f
            val py = cell[1] + (cell[3] - dh * s) / 2f
            val x0 = box.lowerLeftX
            val y0 = box.lowerLeftY
            val mat = when (r) {
                90 -> PdfMatrix(0f, -s, s, 0f, px - s * y0, py + s * (bw + x0))
                180 -> PdfMatrix(-s, 0f, 0f, -s, px + s * (bw + x0), py + s * (bh + y0))
                270 -> PdfMatrix(0f, s, -s, 0f, px + s * (bh + y0), py - s * x0)
                else -> PdfMatrix(s, 0f, 0f, s, px - s * x0, py - s * y0)
            }
            cur.saveGraphicsState()
            cur.transform(mat)
            cur.drawForm(form)
            cur.restoreGraphicsState()
            if (border) {
                cur.setStrokingColor(0.55f, 0.55f, 0.6f)
                cur.setLineWidth(0.6f)
                cur.addRect(px, py, dw * s, dh * s)
                cur.stroke()
            }
            n++
            onProg(n)
        }
        cs?.close()
        cs = null
        if (n == 0) return false
        FileOutputStream(out).use { o -> target.save(o) }
        return true
    } catch (e: Throwable) { Diag.handle(e);
        return false
    } finally {
        try {
            cs?.close()
        } catch (e: Throwable) { Diag.handle(e);
        }
        try {
            target.close()
        } catch (e: Throwable) { Diag.handle(e);
        }
        for (sd in sources.values) {
            try {
                sd.close()
            } catch (e: Throwable) { Diag.handle(e);
            }
        }
    }
}

internal fun ToolActivity.buildLayoutImages(refs: List<PageRef>, per: Int, paper: Int, border: Boolean, out: File, onProg: (Int) -> Unit): Boolean {
    val doc = PdfDocument()
    try {
        val ss = sheetSize(per, paper)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val line = Paint(Paint.ANTI_ALIAS_FLAG)
        line.style = Paint.Style.STROKE
        line.strokeWidth = 0.6f
        line.color = Color.rgb(140, 140, 150)
        var n = 0
        var sheetNo = 0
        var page: PdfDocument.Page? = null
        for ((i, pr) in refs.withIndex()) {
            val k = i % per
            if (k == 0) {
                val prev = page
                if (prev != null) doc.finishPage(prev)
                sheetNo++
                val np = doc.startPage(PdfDocument.PageInfo.Builder(ss[0].toInt(), ss[1].toInt(), sheetNo).create())
                np.canvas.drawColor(Color.WHITE)
                page = np
            }
            val cur = page ?: return false
            val bmp = renderScaled(pr.doc, pr.idx, dpiScale(150f), PdfRenderer.Page.RENDER_MODE_FOR_PRINT) ?: return false
            val cell = cellOf(k, per, ss[0], ss[1])
            val s = min(cell[2] / bmp.width, cell[3] / bmp.height)
            val dw = bmp.width * s
            val dh = bmp.height * s
            val left = cell[0] + (cell[2] - dw) / 2f
            val top = ss[1] - (cell[1] + cell[3]) + (cell[3] - dh) / 2f
            val dst = RectF(left, top, left + dw, top + dh)
            cur.canvas.drawBitmap(bmp, null, dst, paint)
            if (border) cur.canvas.drawRect(dst, line)
            bmp.recycle()
            n++
            onProg(n)
        }
        val last = page
        if (last != null) doc.finishPage(last)
        if (n == 0) return false
        FileOutputStream(out).use { doc.writeTo(it) }
        return true
    } catch (e: JobCancelled) {
        throw e
    } catch (e: Exception) {
        return false
    } finally {
        doc.close()
    }
}

internal fun ToolActivity.exportImages(tree: Uri) {
    showBusy(tr("Making pictures...", "Создаю картинки..."), true)
    val j = startJob()
    val snap = pages.toList()
    exec.execute {
        var okCount = 0
        try {
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
            for ((n, pr) in snap.withIndex()) {
                if (j.cancelled) break
                val bmp = renderScaled(pr.doc, pr.idx, dpiScale(150f), PdfRenderer.Page.RENDER_MODE_FOR_PRINT) ?: continue
                val name = "InkWave_" + stamp + "_" + (n + 1).toString().padStart(3, '0') + ".jpg"
                val u = DocumentsContract.createDocument(contentResolver, parent, "image/jpeg", name)
                if (u != null) {
                    // counted as saved only when the picture was really written
                    val wrote = try { contentResolver.openOutputStream(u)?.use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) } == true } catch (e: Exception) { Diag.handle(e); false }
                    if (wrote) okCount++
                }
                bmp.recycle()
                val done = n + 1
                runOnUiThread { if (!j.cancelled) busyMsg = tr("Picture ", "Картинка ") + done + " / " + snap.size }
            }
        } catch (e: Exception) {
        }
        runOnUiThread {
            if (j.cancelled) {
                if (okCount > 0) toast(tr("Cancelled. " + okCount + " pictures were already saved", "Отменено. Уже сохранено картинок: " + okCount))
                return@runOnUiThread
            }
            busyMsg = null
            val msg = if (okCount > 0) tr("Saved " + okCount + " pictures", "Сохранено картинок: " + okCount) else tr("Could not save the pictures", "Не получилось сохранить картинки")
            dlg = ToolDlg.Message(msg)
        }
    }
}
