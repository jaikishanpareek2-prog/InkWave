package com.inkwave.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

// Pure helpers for the photo list, tested without a phone.
object PhotoOrder {
    fun <T> move(list: MutableList<T>, from: Int, to: Int): Boolean {
        if (from !in list.indices || to !in list.indices || from == to) return false
        list.add(to, list.removeAt(from))
        return true
    }

    fun rotate(current: Int, delta: Int): Int = (((current + delta) % 360) + 360) % 360

    fun marginPoints(choice: Int): Float = when (choice) {
        0 -> 0f
        2 -> 28f
        else -> 12f
    }
}

class PhotoItem(val uri: Uri, rot: Int = 0) {
    var rot by mutableIntStateOf(rot)
}

object PhotoLoad {
    // Reads a photo with its camera rotation plus the rotation chosen by the user, never larger than maxSide.
    fun decode(c: Context, u: Uri, maxSide: Int, extraRot: Int): Bitmap? {
        try {
            val opt = BitmapFactory.Options()
            opt.inJustDecodeBounds = true
            c.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, opt) }
            if (opt.outWidth <= 0 || opt.outHeight <= 0) return null
            var ss = 1
            while (maxOf(opt.outWidth, opt.outHeight) / ss > maxSide * 2) ss *= 2
            val o2 = BitmapFactory.Options()
            o2.inSampleSize = ss
            var bmp: Bitmap = c.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, o2) } ?: return null
            var rot = 0
            try {
                c.contentResolver.openInputStream(u)?.use { s ->
                    val ex = android.media.ExifInterface(s)
                    when (ex.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                        6 -> rot = 90
                        3 -> rot = 180
                        8 -> rot = 270
                    }
                }
            } catch (e: Exception) {
            }
            val total = PhotoOrder.rotate(rot, extraRot)
            val big = maxOf(bmp.width, bmp.height)
            val sc = if (big > maxSide) maxSide.toFloat() / big else 1f
            if (total != 0 || sc < 1f) {
                val m = Matrix()
                m.postRotate(total.toFloat())
                m.postScale(sc, sc)
                val b2 = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
                if (b2 !== bmp) bmp.recycle()
                bmp = b2
            }
            return bmp
        } catch (e: Throwable) { Diag.handle(e);
            return null
        }
    }
}

class PhotosToPdfActivity : ComponentActivity() {
    private val items = mutableStateListOf<PhotoItem>()
    private var sizeSel by mutableIntStateOf(0)
    private var marginSel by mutableIntStateOf(1)
    private var busyMsg by mutableStateOf<String?>(null)
    private var tapped by mutableIntStateOf(-1)
    private var savedUri by mutableStateOf<Uri?>(null)
    private var job: JobCancel? = null
    private var outFile: File? = null

    private val addPicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { list ->
        for (u in list) items.add(PhotoItem(u))
    }
    private val savePicker = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { u ->
        val src = outFile
        if (u == null || src == null) {
            TempFiles.delete(src)
            outFile = null
        } else {
            saveTo(u, src)
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (items.isEmpty()) {
            val cd = intent.clipData
            if (cd != null) for (i in 0 until cd.itemCount) items.add(PhotoItem(cd.getItemAt(i).uri))
            else intent.data?.let { items.add(PhotoItem(it)) }
        }
        setContent {
            val ctx = LocalContext.current
            InkWaveTheme(ThemeStore.load(ctx)) {
                InkSystemBars()
                BackHandler { finish() }
                PageFrame { Screen() }
                val bm = busyMsg
                if (bm != null) BusyDialog(bm, { job?.cancel(); busyMsg = null })
                val t = tapped
                if (t in items.indices) ItemDlg(t)
                val su = savedUri
                if (su != null) SavedPdfDialog(this@PhotosToPdfActivity, su) { savedUri = null; finish() }
            }
        }
    }

    @Composable
    private fun Screen() {
        val c = Ink.colors
        Box(Modifier.fillMaxSize().background(c.bg).systemBarsPadding()) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ScRound(Modifier.semantics { contentDescription = tr("Back", "Назад") }, onClick = { finish() }) { InkIcon(IconKind.BACK, c.text, Modifier.size(26.dp)) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        InkText(tr("Photos to PDF", "Фото в PDF"), size = 26, weight = FontWeight.Bold, maxLines = 1)
                        InkText(items.size.toString() + tr(" pages. Tap a photo to rotate, move or remove it.", " стр. Нажмите на фото, чтобы повернуть, переместить или убрать."), size = 13, color = c.subtle, maxLines = 2)
                    }
                    ScChip(tr("Add", "Добавить"), leading = IconKind.PLUS) { addPicker.launch(arrayOf("image/*")) }
                }
                if (items.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        InkText(tr("No photos yet. Tap Add.", "Фото пока нет. Нажмите «Добавить»."), size = 15, color = c.subtle)
                    }
                } else {
                    LazyVerticalGrid(
                        GridCells.Fixed(3),
                        Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(items, key = { _, it -> System.identityHashCode(it) }) { i, it -> androidx.compose.foundation.layout.Box(Modifier.expEnter()) { Thumb(i, it) } }
                    }
                }
                Column(Modifier.fillMaxWidth().background(c.surface2).padding(16.dp)) {
                    InkText(tr("Page size", "Размер страницы"), size = 13, weight = FontWeight.Bold, color = c.subtle)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScChoice("A4", sizeSel == 0, height = 40, hpad = 14) { sizeSel = 0 }
                        ScChoice("Letter", sizeSel == 1, height = 40, hpad = 14) { sizeSel = 1 }
                        ScChoice(tr("Like the photo", "По фото"), sizeSel == 2, height = 40, hpad = 14) { sizeSel = 2 }
                    }
                    Spacer(Modifier.height(10.dp))
                    InkText(tr("Margin", "Поля"), size = 13, weight = FontWeight.Bold, color = c.subtle)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScChoice(tr("None", "Нет"), marginSel == 0, height = 40, hpad = 14) { marginSel = 0 }
                        ScChoice(tr("Small", "Малые"), marginSel == 1, height = 40, hpad = 14) { marginSel = 1 }
                        ScChoice(tr("Wide", "Широкие"), marginSel == 2, height = 40, hpad = 14) { marginSel = 2 }
                    }
                    Spacer(Modifier.height(14.dp))
                    InkButton(tr("Make PDF", "Создать PDF"), { if (items.isNotEmpty()) makePdf() }, Modifier.fillMaxWidth())
                }
            }
        }
    }

    @Composable
    private fun Thumb(i: Int, it: PhotoItem) {
        val c = Ink.colors
        val ctx = LocalContext.current
        val bmp by produceState<Bitmap?>(null, it.uri, it.rot) {
            value = withContext(Dispatchers.IO) { PhotoLoad.decode(ctx, it.uri, 360, it.rot) }
        }
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.75f).clip(Ink.shapes.chip).background(c.surface3)
                .scTap { tapped = i }
                .semantics { contentDescription = tr("Photo ", "Фото ") + (i + 1) }
        ) {
            val b0 = bmp
            if (b0 != null) Image(b0.asImageBitmap(), null, Modifier.fillMaxSize().padding(4.dp), contentScale = ContentScale.Fit)
            Box(Modifier.align(Alignment.BottomStart).padding(5.dp).clip(CircleShape).background(c.bg.copy(alpha = 0.85f)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                InkText((i + 1).toString(), size = 12, weight = FontWeight.Bold, maxLines = 1)
            }
        }
    }

    @Composable
    private fun ItemDlg(i: Int) {
        val it = items[i]
        ScDialog(
            title = tr("Photo ", "Фото ") + (i + 1),
            onDismiss = { tapped = -1 },
            dismiss = { ScTextBtn(tr("Close", "Закрыть"), { tapped = -1 }) }
        ) {
            Column {
                ScRow(tr("Rotate left", "Повернуть влево")) { it.rot = PhotoOrder.rotate(it.rot, -90) }
                ScRow(tr("Rotate right", "Повернуть вправо")) { it.rot = PhotoOrder.rotate(it.rot, 90) }
                if (i > 0) ScRow(tr("Move earlier", "Переместить раньше")) { PhotoOrder.move(items, i, i - 1); tapped = i - 1 }
                if (i < items.size - 1) ScRow(tr("Move later", "Переместить позже")) { PhotoOrder.move(items, i, i + 1); tapped = i + 1 }
                ScRow(tr("Remove from PDF", "Убрать из PDF"), danger = true) { tapped = -1; items.removeAt(i) }
            }
        }
    }

    private fun makePdf() {
        val snap = items.map { Pair(it.uri, it.rot) }
        val spec = PdfFromJpegs.Spec(sizeSel, PhotoOrder.marginPoints(marginSel))
        val j = JobCancel()
        job = j
        busyMsg = tr("Making your PDF...", "Создаю PDF...")
        TempFiles.delete(outFile)
        val out = TempFiles.fresh(cacheDir, "photos", ".pdf")
        outFile = out
        Thread {
            val tmp = ArrayList<File>()
            var ok = true
            try {
                for ((n, p) in snap.withIndex()) {
                    if (j.cancelled) break
                    runOnUiThread { if (!j.cancelled) busyMsg = tr("Making your PDF... ", "Создаю PDF... ") + (n + 1) + " / " + snap.size }
                    val bmp = PhotoLoad.decode(this, p.first, 2400, p.second)
                    if (bmp == null) { ok = false; break }
                    val f = TempFiles.fresh(cacheDir, "photo", ".jpg")
                    tmp.add(f)
                    FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                    bmp.recycle()
                }
                if (ok && !j.cancelled) ok = PdfFromJpegs.make(this, tmp, out, spec) { j.cancelled }
            } catch (e: Throwable) { Diag.handle(e);
                ok = false
            }
            for (f in tmp) TempFiles.delete(f)
            runOnUiThread {
                if (j.cancelled) {
                    TempFiles.delete(out)
                    outFile = null
                    busyMsg = null
                    return@runOnUiThread
                }
                busyMsg = null
                if (!ok) {
                    TempFiles.delete(out)
                    outFile = null
                    android.widget.Toast.makeText(this, tr("Could not make the PDF. A photo may be damaged or not readable.", "Не получилось создать PDF. Возможно, фото повреждено или не читается."), android.widget.Toast.LENGTH_LONG).show()
                } else {
                    val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmm", java.util.Locale.US).format(java.util.Date())
                    savePicker.launch("InkWave_" + stamp + ".pdf")
                }
            }
        }.start()
    }

    private fun saveTo(u: Uri, src: File) {
        busyMsg = tr("Saving...", "Сохраняю...")
        Thread {
            var ok = true
            try {
                contentResolver.openOutputStream(u)?.use { o -> src.inputStream().use { it.copyTo(o) } } ?: run { ok = false }
            } catch (e: Exception) {
                ok = false
            }
            runOnUiThread {
                busyMsg = null
                TempFiles.delete(src)
                outFile = null
                if (!ok) {
                    android.widget.Toast.makeText(this, tr("Could not save", "Не получилось сохранить"), android.widget.Toast.LENGTH_LONG).show()
                } else {
                    InkNotify.event(this, "pdf", tr("PDF saved", "PDF сохранён"), tr("Your PDF file was saved.", "Ваш PDF файл сохранён."))
                    savedUri = u
                }
            }
        }.start()
    }

    override fun onDestroy() {
        super.onDestroy()
        job?.cancel()
    }

    companion object {
        fun open(a: Activity, uris: List<Uri>) {
            val i = Intent(a, PhotosToPdfActivity::class.java)
            val cd = android.content.ClipData.newRawUri("", uris[0])
            for (k in 1 until uris.size) cd.addItem(android.content.ClipData.Item(uris[k]))
            i.clipData = cd
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.startActivity(i)
        }
    }
}
