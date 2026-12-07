package com.inkwave.app

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as ACanvas
import android.graphics.Matrix
import android.graphics.Paint as APaint
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** ID photo: cut the person out, pick a plain background, crop to a passport size, save one photo or a print sheet. Works offline. */
class IdPhotoActivity : ComponentActivity() {
    private var src by mutableStateOf<Bitmap?>(null)
    private var srcPx: IntArray? = null
    private var prob: FloatArray? = null
    private var comp by mutableStateOf<Bitmap?>(null)
    private var sizeIdx by mutableIntStateOf(0)
    private var bgIdx by mutableIntStateOf(0)
    private var edge by mutableFloatStateOf(0.45f)
    private var zoom by mutableFloatStateOf(1f)
    private var panX by mutableFloatStateOf(0f)
    private var panY by mutableFloatStateOf(0f)
    private var busy by mutableStateOf<String?>(null)
    private var job: JobCancel? = null
    private var savedUri by mutableStateOf<Uri?>(null)
    private var saveDlg by mutableStateOf(false)
    private var leaveDlg by mutableStateOf(false)
    private var loadFailed by mutableStateOf(false)
    private var modelMissing by mutableStateOf(false)
    private var cutFailed by mutableStateOf(false)
    private var changed = false
    private var building = false
    private var dirty = false
    private var pending = 0

    private val saver = registerForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { u ->
        if (u != null) save(u, pending)
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        val u = intent.data
        if (src == null) {
            if (u == null) loadFailed = true else load(u)
        }
        setContent {
            InkWaveTheme(ThemeStore.load(LocalContext.current)) {
                InkSystemBars()
                BackHandler { if (busy == null) tryLeave() }
                Screen()
                val m = busy
                if (m != null) BusyDialog(m, { job?.cancel(); busy = null })
                if (leaveDlg) {
                    ScDialog(
                        title = tr("Leave without saving?", "Выйти без сохранения?"),
                        onDismiss = { leaveDlg = false },
                        confirm = { ScTextBtn(tr("Leave", "Выйти"), { leaveDlg = false; finish() }) },
                        dismiss = { ScTextBtn(tr("Stay", "Остаться"), { leaveDlg = false }) }
                    ) {
                        InkText(tr("Your photo has not been saved yet.", "Фото ещё не сохранено."), size = 15, color = Ink.colors.text)
                    }
                }
                if (saveDlg) SaveDialog()
                val su = savedUri
                if (su != null) {
                    ScDialog(
                        title = tr("Saved", "Сохранено"),
                        onDismiss = { savedUri = null; finish() },
                        dismiss = { ScTextBtn(tr("Done", "Готово"), { savedUri = null; finish() }) }
                    ) {
                        Column {
                            ScRow(tr("Share", "Поделиться")) {
                                try {
                                    val i = Intent(Intent.ACTION_SEND)
                                    i.type = "image/jpeg"
                                    i.putExtra(Intent.EXTRA_STREAM, su)
                                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    startActivity(Intent.createChooser(i, tr("Share photo", "Поделиться фото")))
                                } catch (e: Exception) {
                                    android.widget.Toast.makeText(this@IdPhotoActivity, tr("Could not share", "Не получилось поделиться"), android.widget.Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun tryLeave() { if (changed) leaveDlg = true else finish() }

    private fun load(u: Uri) {
        val j = JobCancel()
        job = j
        busy = tr("Opening photo…", "Открываю фото…")
        Thread {
            val bm = PhotoLoad.decode(this, u, 1280, 0)
            if (bm == null) {
                runOnUiThread { busy = null; loadFailed = true }
                return@Thread
            }
            val w = bm.width
            val h = bm.height
            val px = IntArray(w * h)
            bm.getPixels(px, 0, w, 0, 0, w, h)
            runOnUiThread {
                if (j.cancelled) return@runOnUiThread
                src = bm
                srcPx = px
                busy = if (IdSegmenter.available(this)) tr("Finding the person…", "Ищу человека…") else null
            }
            if (!IdSegmenter.available(this)) {
                runOnUiThread { modelMissing = true }
                return@Thread
            }
            var result: FloatArray? = null
            try {
                val p = IdSegmenter.probability(this, bm) { j.check() }
                if (p != null) {
                    j.check()
                    val long = maxOf(w, h)
                    result = Matte.guided(Matte.luma(px), p, w, h, maxOf(4, long / 150), 1e-3f)
                }
            } catch (e: JobCancelled) {
                return@Thread
            } catch (e: Throwable) { Diag.handle(e);
                result = null
            }
            runOnUiThread {
                if (j.cancelled) return@runOnUiThread
                busy = null
                val r = result
                if (r == null) cutFailed = true else {
                    prob = r
                    changed = true
                    centre(r, w, h)
                    rebuild()
                }
            }
        }.start()
    }

    /** Puts the person in the middle of the frame, sideways. Up and down stays with the user. */
    private fun centre(p: FloatArray, w: Int, h: Int) {
        var lo = w
        var hi = -1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) if (p[row + x] > 0.5f) { if (x < lo) lo = x; if (x > hi) hi = x }
        }
        if (hi <= lo) return
        val cx = (lo + hi) / 2f
        val sz = IdPhoto.SIZES[sizeIdx]
        val cover = maxOf(sz.aspect / w, 1f / h)
        panX = ((w / 2f - cx) * cover * zoom / sz.aspect).coerceIn(-1f, 1f)
    }

    private fun rebuild() {
        val p = prob ?: return
        val px = srcPx ?: return
        val b = src ?: return
        if (building) { dirty = true; return }
        building = true
        dirty = false
        val bg = IdPhoto.BGS[bgIdx].rgb
        val e = edge
        Thread {
            var bm: Bitmap? = null
            try {
                val out = Matte.compose(px, Matte.alpha(p, e), bg)
                bm = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
                bm.setPixels(out, 0, b.width, 0, 0, b.width, b.height)
            } catch (t: Throwable) { Diag.handle(t);
                bm = null
            }
            runOnUiThread {
                building = false
                if (bm != null) comp = bm
                if (dirty) rebuild()
            }
        }.start()
    }

    private fun bgRgb(): Int = if (comp != null) IdPhoto.BGS[bgIdx].rgb else 0xFFFFFF

    @Composable
    private fun Screen() {
        val c = Ink.colors
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding()) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                ScRound(Modifier.semantics { contentDescription = tr("Back", "Назад") }, onClick = { if (busy == null) tryLeave() }) { InkIcon(IconKind.BACK, c.text, Modifier.size(26.dp)) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    InkText(tr("ID photo", "Фото на документы"), size = 26, weight = FontWeight.Bold, maxLines = 1)
                    InkText(tr("Drag and pinch to fit the face in the oval.", "Двигай и щипком меняй масштаб, чтобы лицо было в овале."), size = 13, color = c.subtle, maxLines = 2)
                }
                ScChip(tr("Save", "Сохранить")) { if (busy == null && src != null) saveDlg = true }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val b = comp ?: src
                if (b != null) Preview(b)
                else if (loadFailed) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    InkText(tr("This photo could not be opened.", "Не удалось открыть это фото."), size = 15, color = c.subtle)
                }
            }
            Column(Modifier.fillMaxWidth().background(c.surface2).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in IdPhoto.SIZES.indices) {
                        ScChip(IdPhoto.SIZES[i].label, selected = i == sizeIdx) { sizeIdx = i }
                    }
                }
                val sz = IdPhoto.SIZES[sizeIdx]
                InkText(tr(sz.en, sz.ru), size = 12, color = c.subtle, maxLines = 1)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    for (i in IdPhoto.BGS.indices) {
                        val bg = IdPhoto.BGS[i]
                        val name = tr(bg.en, bg.ru)
                        Box(
                            Modifier.size(38.dp).clip(CircleShape).background(Color(0xFF000000.toInt() or bg.rgb))
                                .border(if (i == bgIdx) 3.dp else 1.dp, if (i == bgIdx) c.primary else c.outline, CircleShape)
                                .semantics { contentDescription = name }
                                .pointerInput(i) { detectTapGestures { bgIdx = i; rebuild() } }
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    ScChip(tr("Reset", "Сбросить")) {
                        zoom = 1f; panX = 0f; panY = 0f
                        val p = prob
                        val b = src
                        if (p != null && b != null) centre(p, b.width, b.height)
                    }
                }
                if (prob != null) InkSlider(tr("Edge", "Край"), edge, 0f, 1f, null) { edge = it; rebuild() }
                val note = when {
                    cutFailed -> tr("Could not find a person. Try a photo with a clear face in even light. You can still crop.", "Не получилось найти человека. Попробуй фото с чётким лицом при ровном свете. Обрезать всё равно можно.")
                    modelMissing -> tr("The cut out model is not in this build, so only cropping works.", "Модели вырезания нет в этой сборке, работает только обрезка.")
                    else -> tr("Rules differ by country. Check what your office asks for.", "Правила зависят от страны. Проверь, что требует твоё ведомство.")
                }
                InkText(note, size = 12, color = c.subtle)
            }
        }
    }

    @Composable
    private fun Preview(b: Bitmap) {
        var w by remember { mutableFloatStateOf(1f) }
        var h by remember { mutableFloatStateOf(1f) }
        val sz = IdPhoto.SIZES[sizeIdx]
        val density = androidx.compose.ui.platform.LocalDensity.current.density
        val margin = 20f * density
        val availW = (w - 2 * margin).coerceAtLeast(10f)
        val availH = (h - 2 * margin).coerceAtLeast(10f)
        val fw = minOf(availW, availH * sz.aspect)
        val fh = fw / sz.aspect
        val fl = (w - fw) / 2f
        val ft = (h - fh) / 2f
        val bgc = bgRgb()
        Canvas(
            Modifier.fillMaxSize().background(Color(0xFF202124)).onSizeChanged { w = it.width.toFloat(); h = it.height.toFloat() }
                .pointerInput(sizeIdx) {
                    detectTransformGestures { _, pan, z, _ ->
                        zoom = (zoom * z).coerceIn(0.5f, 6f)
                        panX = (panX + pan.x / fw).coerceIn(-2f, 2f)
                        panY = (panY + pan.y / fh).coerceIn(-2f, 2f)
                    }
                }
        ) {
            val r = IdCrop.rect(b.width, b.height, sz.aspect, zoom, panX, panY)
            val sc = fw / (r[2] - r[0])
            val m = Matrix()
            m.postTranslate(-r[0], -r[1])
            m.postScale(sc, sc)
            m.postTranslate(fl, ft)
            drawIntoCanvas { cv ->
                val n = cv.nativeCanvas
                val dim = APaint(APaint.FILTER_BITMAP_FLAG)
                dim.alpha = 90
                n.drawBitmap(b, m, dim)
                n.save()
                n.clipRect(fl, ft, fl + fw, ft + fh)
                n.drawColor(0xFF000000.toInt() or bgc)
                n.drawBitmap(b, m, APaint(APaint.FILTER_BITMAP_FLAG))
                n.restore()
            }
            drawRect(Color.White, Offset(fl, ft), Size(fw, fh), style = Stroke(2f * density))
            val oh = fh * 0.68f
            val ow = minOf(oh * 0.74f, fw * 0.85f)
            drawOval(
                Color.White.copy(alpha = 0.9f),
                Offset(fl + (fw - ow) / 2f, ft + fh * 0.46f - oh / 2f),
                Size(ow, oh),
                style = Stroke(2f * density, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f * density, 10f * density)))
            )
        }
    }

    @Composable
    private fun SaveDialog() {
        val sz = IdPhoto.SIZES[sizeIdx]
        val s1 = IdSheet.plan(100f, 150f, sz.wMm, sz.hMm)
        val s2 = IdSheet.plan(210f, 297f, sz.wMm, sz.hMm)
        fun go(kind: Int) {
            saveDlg = false
            pending = kind
            val tag = (if (sz.wMm == sz.wMm.toInt().toFloat()) sz.wMm.toInt().toString() else sz.wMm.toString()) + "x" +
                (if (sz.hMm == sz.hMm.toInt().toFloat()) sz.hMm.toInt().toString() else sz.hMm.toString())
            saver.launch("InkWave_ID_" + tag + (if (kind == 0) "" else if (kind == 1) "_sheet10x15" else "_sheetA4") + "_" + SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date()) + ".jpg")
        }
        ScDialog(
            title = tr("Save", "Сохранить"),
            onDismiss = { saveDlg = false },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { saveDlg = false }) }
        ) {
            Column {
                ScRow(tr("One photo (", "Одно фото (") + sz.label + tr(", 300 dpi)", ", 300 dpi)")) { go(0) }
                if (s1.count > 0) ScRow(tr("Print sheet 10 × 15 cm (", "Лист для печати 10 × 15 см (") + s1.count + tr(" photos)", " фото)")) { go(1) }
                if (s2.count > 0) ScRow(tr("Print sheet A4 (", "Лист для печати A4 (") + s2.count + tr(" photos)", " фото)")) { go(2) }
            }
        }
    }

    private fun renderPhoto(): Bitmap? {
        val b = comp ?: src ?: return null
        val sz = IdPhoto.SIZES[sizeIdx]
        val ow = IdPhoto.px(sz.wMm)
        val oh = IdPhoto.px(sz.hMm)
        val r = IdCrop.rect(b.width, b.height, sz.aspect, zoom, panX, panY)
        val out = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
        val cv = ACanvas(out)
        cv.drawColor(0xFF000000.toInt() or bgRgb())
        val m = Matrix()
        m.postTranslate(-r[0], -r[1])
        val sc = ow / (r[2] - r[0])
        m.postScale(sc, sc)
        cv.drawBitmap(b, m, APaint(APaint.FILTER_BITMAP_FLAG or APaint.ANTI_ALIAS_FLAG))
        return out
    }

    private fun renderSheet(photo: Bitmap, kind: Int): Bitmap? {
        val sz = IdPhoto.SIZES[sizeIdx]
        val plan = if (kind == 1) IdSheet.plan(100f, 150f, sz.wMm, sz.hMm) else IdSheet.plan(210f, 297f, sz.wMm, sz.hMm)
        if (plan.count == 0) return null
        val sw = IdPhoto.px(plan.sheetWmm)
        val sh = IdPhoto.px(plan.sheetHmm)
        val out = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
        val cv = ACanvas(out)
        cv.drawColor(0xFFFFFFFF.toInt())
        val line = APaint()
        line.style = APaint.Style.STROKE
        line.strokeWidth = 1f
        line.color = 0xFF9E9E9E.toInt()
        for (row in 0 until plan.rows) for (col in 0 until plan.cols) {
            val x = IdPhoto.px(plan.x0 + col * (plan.photoW + plan.gap))
            val y = IdPhoto.px(plan.y0 + row * (plan.photoH + plan.gap))
            cv.drawBitmap(photo, x.toFloat(), y.toFloat(), null)
            cv.drawRect(x - 0.5f, y - 0.5f, x + photo.width + 0.5f, y + photo.height + 0.5f, line)
        }
        return out
    }

    private fun save(u: Uri, kind: Int) {
        busy = tr("Saving…", "Сохраняю…")
        Thread {
            var ok = true
            try {
                val photo = renderPhoto() ?: throw IllegalStateException()
                val page = if (kind == 0) photo else (renderSheet(photo, kind) ?: throw IllegalStateException())
                val bo = ByteArrayOutputStream()
                page.compress(Bitmap.CompressFormat.JPEG, 95, bo)
                val data = Jfif.setDpi(bo.toByteArray(), IdPhoto.DPI)
                contentResolver.openOutputStream(u)?.use { o -> o.write(data) } ?: run { ok = false }
            } catch (e: Throwable) { Diag.handle(e);
                ok = false
            }
            runOnUiThread {
                busy = null
                if (ok) { changed = false; savedUri = u }
                else android.widget.Toast.makeText(this, tr("Could not save", "Не получилось сохранить"), android.widget.Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    companion object {
        fun open(a: Activity, uri: Uri) {
            val i = Intent(a, IdPhotoActivity::class.java)
            i.data = uri
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.startActivity(i)
        }
    }
}
