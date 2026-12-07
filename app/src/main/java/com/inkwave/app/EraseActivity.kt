package com.inkwave.app

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as ACanvas
import android.graphics.Paint as APaint
import android.graphics.Path as APath
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Smart Erase: paint over something you do not want in a photo, and InkWave fills it in from around it. Works offline. */
class EraseActivity : ComponentActivity() {
    private class Stroke2(val pts: ArrayList<Offset>, val radius: Float)

    private var bmp by mutableStateOf<Bitmap?>(null)
    private val undo = ArrayList<Bitmap>()
    private var undoCount by mutableIntStateOf(0)
    private val strokes = mutableStateListOf<Stroke2>()
    private var brush by mutableFloatStateOf(0.35f)
    private var moveMode by mutableStateOf(false)
    private var busy by mutableStateOf<String?>(null)
    private var job: JobCancel? = null
    private var savedUri by mutableStateOf<Uri?>(null)
    private var leaveDlg by mutableStateOf(false)
    private var changed = false
    private var loadFailed by mutableStateOf(false)

    private val saver = registerForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { u ->
        val b = bmp
        if (u != null && b != null) save(u, b)
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        val u = intent.data
        if (bmp == null) {
            if (u == null) loadFailed = true else {
                busy = tr("Opening photo…", "Открываю фото…")
                Thread {
                    val r = PhotoLoad.decode(this, u, 2200, 0)
                    runOnUiThread {
                        busy = null
                        if (r == null) loadFailed = true else bmp = r
                    }
                }.start()
            }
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
                        InkText(tr("Your erased picture has not been saved yet.", "Стёртые места ещё не сохранены."), size = 15, color = Ink.colors.text)
                    }
                }
                val su = savedUri
                if (su != null) {
                    ScDialog(
                        title = tr("Picture saved", "Фото сохранено"),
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
                                    startActivity(Intent.createChooser(i, tr("Share picture", "Поделиться фото")))
                                } catch (e: Exception) {
                                    android.widget.Toast.makeText(this@EraseActivity, tr("Could not share", "Не получилось поделиться"), android.widget.Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun tryLeave() { if (changed) leaveDlg = true else finish() }

    @Composable
    private fun Screen() {
        val c = Ink.colors
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding()) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                ScRound(Modifier.semantics { contentDescription = tr("Back", "Назад") }, onClick = { if (busy == null) tryLeave() }) { InkIcon(IconKind.BACK, c.text, Modifier.size(26.dp)) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    InkText(tr("Smart Erase", "Умное стирание"), size = 26, weight = FontWeight.Bold, maxLines = 1)
                    InkText(tr("Paint over what you want gone, then tap Erase.", "Закрась лишнее и нажми «Стереть»."), size = 13, color = c.subtle, maxLines = 2)
                }
                ScChip(tr("Save", "Сохранить")) {
                    if (busy == null && bmp != null) saver.launch("InkWave_" + SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date()) + ".jpg")
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val b = bmp
                if (b != null) Painter(b)
                else if (loadFailed) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    InkText(tr("This photo could not be opened.", "Не удалось открыть это фото."), size = 15, color = c.subtle)
                }
            }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(c.surface2).padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ExpToggleGroup(listOf(tr("Paint", "Рисовать"), tr("Move and zoom", "Двигать и приблизить")), if (moveMode) 1 else 0, 2) { moveMode = it == 1 }
                InkSlider(tr("Brush size", "Размер кисти"), brush, 0.05f, 1f, null) { brush = it }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    ScChip(tr("Undo", "Отмена"), Modifier.weight(1f)) { undoLast() }
                    ScChip(tr("Clear paint", "Убрать краску"), Modifier.weight(1f)) { strokes.clear() }
                }
                InkButton(tr("Erase", "Стереть"), { runErase() }, Modifier.fillMaxWidth())
                InkText(
                    if (moveMode) tr("Drag to move, pinch to zoom.", "Тяни, чтобы двигать, щипок для масштаба.")
                    else tr("Paint with one finger. Zoom in for small spots.", "Рисуй одним пальцем. Приближай для мелких мест."),
                    size = 12, color = c.subtle
                )
            }
        }
    }

    @Composable
    private fun Painter(b: Bitmap) {
        var w by remember { mutableFloatStateOf(1f) }
        var h by remember { mutableFloatStateOf(1f) }
        var zoom by remember { mutableFloatStateOf(1f) }
        var pan by remember { mutableStateOf(Offset.Zero) }
        val base = minOf(w / b.width, h / b.height).coerceAtLeast(0.0001f)
        val s = base * zoom
        val ox = (w - b.width * s) / 2f + pan.x
        val oy = (h - b.height * s) / 2f + pan.y
        fun toImg(p: Offset) = Offset((p.x - ox) / s, (p.y - oy) / s)
        val brushImg = { (6f + brush * 70f) * (b.width.coerceAtLeast(b.height) / 1000f) }
        Canvas(
            Modifier.fillMaxSize().background(Color(0xFF202124)).onSizeChanged { w = it.width.toFloat(); h = it.height.toFloat() }
                .then(
                    if (moveMode) Modifier.pointerInput(b) {
                        detectTransformGestures { centroid, pz, z, _ ->
                            val nz = (zoom * z).coerceIn(1f, 10f)
                            val f = nz / zoom
                            pan = Offset(centroid.x - w / 2f - (centroid.x - w / 2f - pan.x) * f + pz.x, centroid.y - h / 2f - (centroid.y - h / 2f - pan.y) * f + pz.y)
                            zoom = nz
                        }
                    } else Modifier.pointerInput(b) {
                        detectDragGestures(
                            onDragStart = { p -> strokes.add(Stroke2(arrayListOf(toImg(p)), brushImg())) },
                            onDrag = { change, _ ->
                                if (strokes.isNotEmpty()) {
                                    val st = strokes.last()
                                    st.pts.add(toImg(change.position))
                                    strokes[strokes.size - 1] = Stroke2(st.pts, st.radius)
                                }
                            }
                        )
                    }
                )
        ) {
            drawIntoCanvas { cv ->
                val m = android.graphics.Matrix()
                m.postScale(s, s)
                m.postTranslate(ox, oy)
                cv.nativeCanvas.drawBitmap(b, m, null)
            }
            for (st in strokes) {
                val col = Color(0xCCFF3B5C)
                if (st.pts.size == 1) {
                    drawCircle(col, st.radius * s, Offset(st.pts[0].x * s + ox, st.pts[0].y * s + oy))
                } else {
                    val p = androidx.compose.ui.graphics.Path()
                    p.moveTo(st.pts[0].x * s + ox, st.pts[0].y * s + oy)
                    for (k in 1 until st.pts.size) p.lineTo(st.pts[k].x * s + ox, st.pts[k].y * s + oy)
                    drawPath(p, col, style = Stroke(width = st.radius * 2f * s, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                }
            }
        }
    }

    private fun undoLast() {
        if (strokes.isNotEmpty()) { strokes.removeAt(strokes.size - 1); return }
        if (undo.isNotEmpty()) {
            bmp = undo.removeAt(undo.size - 1)
            undoCount = undo.size
            changed = undo.isNotEmpty()
        }
    }

    private fun runErase() {
        val src = bmp ?: return
        if (busy != null) return
        if (strokes.isEmpty()) {
            android.widget.Toast.makeText(this, tr("Paint over something first", "Сначала закрась то, что нужно стереть"), android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val list = strokes.map { Stroke2(ArrayList(it.pts), it.radius) }
        val j = JobCancel()
        job = j
        busy = tr("Erasing…", "Стираю…")
        Thread {
            var out: Bitmap? = null
            var failed = false
            try {
                val w = src.width
                val h = src.height
                val mb = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val cv = ACanvas(mb)
                val pt = APaint(APaint.ANTI_ALIAS_FLAG)
                pt.color = 0xFFFFFFFF.toInt()
                pt.style = APaint.Style.STROKE
                pt.strokeCap = APaint.Cap.ROUND
                pt.strokeJoin = APaint.Join.ROUND
                val fill = APaint(APaint.ANTI_ALIAS_FLAG)
                fill.color = 0xFFFFFFFF.toInt()
                for (st in list) {
                    if (st.pts.size == 1) cv.drawCircle(st.pts[0].x, st.pts[0].y, st.radius, fill)
                    else {
                        val p = APath()
                        p.moveTo(st.pts[0].x, st.pts[0].y)
                        for (k in 1 until st.pts.size) p.lineTo(st.pts[k].x, st.pts[k].y)
                        pt.strokeWidth = st.radius * 2f
                        cv.drawPath(p, pt)
                    }
                }
                val mp = IntArray(w * h)
                mb.getPixels(mp, 0, w, 0, 0, w, h)
                mb.recycle()
                val mask = BooleanArray(w * h) { (mp[it] ushr 24) > 40 }
                val grown = Inpaint.grow(mask, w, h, 2)
                val px = IntArray(w * h)
                src.getPixels(px, 0, w, 0, 0, w, h)
                val n = Inpaint.fill(px, w, h, grown, radius = 6, grain = true, stop = { j.check() })
                if (n > 0) {
                    out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    out.setPixels(px, 0, w, 0, 0, w, h)
                }
            } catch (e: JobCancelled) {
                out = null
            } catch (e: Throwable) { Diag.handle(e);
                failed = true
            }
            runOnUiThread {
                if (j.cancelled) return@runOnUiThread
                busy = null
                val o = out
                if (o != null) {
                    undo.add(src)
                    while (undo.size > 4) undo.removeAt(0).recycle()
                    undoCount = undo.size
                    bmp = o
                    strokes.clear()
                    changed = true
                } else {
                    android.widget.Toast.makeText(
                        this,
                        if (failed) tr("Not enough memory for this photo", "Не хватило памяти для этого фото") else tr("Nothing to erase here", "Здесь нечего стирать"),
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            }
        }.start()
    }

    private fun save(u: Uri, b: Bitmap) {
        busy = tr("Saving…", "Сохраняю…")
        Thread {
            var ok = true
            try {
                contentResolver.openOutputStream(u)?.use { o -> b.compress(Bitmap.CompressFormat.JPEG, 95, o) } ?: run { ok = false }
            } catch (e: Exception) {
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
            val i = Intent(a, EraseActivity::class.java)
            i.data = uri
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.startActivity(i)
        }
    }
}
