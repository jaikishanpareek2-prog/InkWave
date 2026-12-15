package com.inkwave.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import java.io.File
import java.io.FileInputStream
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Opens a Word (.doc, .docx) or Excel (.xls, .xlsx) file inside InkWave, shows it as pages, and can save it as a PDF.
// It is a simple view: complex layouts will look simpler than in Word or Excel.

class OfficeActivity : ComponentActivity() {
    private var pdfFile: File? = null
    private var docTitle = "document"

    private val saver = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { u ->
        if (u != null) saveTo(u)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        // This screen is exported for "open with". Only content:// links are accepted; file:// and other schemes are refused.
        val uri: Uri? = intent.data?.takeIf { it.scheme == "content" }
        setContent {
            val ctx = LocalContext.current
            val cfg = remember { ThemeStore.load(ctx) }
            InkWaveTheme(cfg) {
                InkSystemBars()
                OfficeScreen(
                    uri = uri,
                    onBack = { finish() },
                    onReady = { f, t ->
                        pdfFile = f
                        docTitle = t
                    },
                    onSave = { saver.launch(docTitle + ".pdf") }
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            val v = pdfFile
            if (v != null) { TempFiles.delete(OfficeKit.saveCopyOf(v)); TempFiles.delete(v) }
        }
    }

    private fun saveTo(u: Uri) {
        val view = pdfFile ?: return
        val sv = OfficeKit.saveCopyOf(view)
        val src = if (sv.exists()) sv else view
        Thread {
            var ok = true
            try {
                (contentResolver.openOutputStream(u) ?: throw java.io.IOException("no output")).use { o ->
                    FileInputStream(src).use { it.copyTo(o) }
                }
            } catch (e: Exception) {
                ok = false
            }
            runOnUiThread {
                if (ok) InkNotify.event(this, "pdf", tr("PDF saved", "PDF сохранён"), tr("Your PDF file was saved.", "Ваш PDF файл сохранён."))
                Toast.makeText(
                    this,
                    if (ok) tr("Saved", "Сохранено") else tr("Could not save", "Не получилось сохранить"),
                    Toast.LENGTH_LONG
                ).show()
            }
        }.start()
    }
}

private sealed class OfState {
    object Loading : OfState()
    class Fail(val msg: String) : OfState()
    class Ready(val file: File, val kind: Int) : OfState()
}

private fun ofMsg(code: String): String = when (code) {
    "locked", "legacy" -> tr(
        "This file is password protected. InkWave cannot open protected files. Remove the password in Word or Excel, then open it again.",
        "Файл защищён паролем. InkWave не открывает защищённые файлы. Снимите пароль в Word или Excel и откройте снова."
    )
    "unsupported" -> tr(
        "InkWave opens Word (.doc, .docx) and Excel (.xls, .xlsx) files.",
        "InkWave открывает файлы Word (.doc, .docx) и Excel (.xls, .xlsx)."
    )
    "toobig" -> tr("This file is too big to open safely on this phone.", "Этот файл слишком большой, чтобы безопасно открыть его на этом телефоне.")
    else -> tr("Could not read this file. It may be damaged.", "Не удалось прочитать файл. Возможно, он повреждён.")
}

private fun ofName(ctx: Context, uri: Uri): String {
    var n = ""
    try {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) n = c.getString(0) ?: ""
        }
    } catch (e: Exception) {
    }
    if (n.isEmpty()) n = uri.lastPathSegment ?: "document"
    val dot = n.lastIndexOf('.')
    if (dot > 0) n = n.substring(0, dot)
    n = n.replace(Regex("[^\\p{L}\\p{N} _.-]"), "_")
    return if (n.isBlank()) "document" else n
}

private class OfHolder(val r: PdfRenderer, val pfd: ParcelFileDescriptor, val dims: List<IntArray>) {
    fun render(i: Int, wPx: Int): Bitmap? {
        return synchronized(this) {
            try {
                val p = r.openPage(i)
                try {
                    val h = (wPx.toFloat() * p.height / p.width).toInt().coerceAtLeast(1)
                    val b = Bitmap.createBitmap(wPx, h, Bitmap.Config.ARGB_8888)
                    b.eraseColor(android.graphics.Color.WHITE)
                    p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    b
                } finally {
                    p.close()
                }
            } catch (e: Throwable) { Diag.handle(e);
                null
            }
        }
    }

    fun close() {
        synchronized(this) {
            try {
                r.close()
            } catch (e: Exception) {
            }
            try {
                pfd.close()
            } catch (e: Exception) {
            }
        }
    }
}

@Composable
private fun OfficeScreen(uri: Uri?, onBack: () -> Unit, onReady: (File, String) -> Unit, onSave: () -> Unit) {
    val c = Ink.colors
    val ctx = LocalContext.current
    val name = remember(uri) { if (uri != null) ofName(ctx, uri) else "document" }
    val state by produceState<OfState>(OfState.Loading, uri) {
        value = withContext(Dispatchers.IO) {
            if (uri == null) {
                OfState.Fail(ofMsg("unsupported"))
            } else {
                val out = TempFiles.fresh(ctx.cacheDir, "office_view", ".pdf")
                val r = OfficeKit.load(ctx, uri, out)
                if (r.ok) OfState.Ready(out, r.kind) else OfState.Fail(ofMsg(r.error))
            }
        }
        val v = value
        if (v is OfState.Ready) onReady(v.file, name)
    }
    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScRound(Modifier.semantics { contentDescription = tr("Back", "Назад") }, onClick = onBack) {
                    InkIcon(IconKind.BACK, c.text, Modifier.size(24.dp))
                }
                Spacer(Modifier.width(12.dp))
                InkText(name, modifier = Modifier.weight(1f), size = 24, weight = FontWeight.Bold, maxLines = 1)
            }
            val st = state
            if (st is OfState.Ready) {
                PagesView(st, Modifier.weight(1f), onSave)
            } else if (st is OfState.Fail) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().padding(28.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    InkCard(shape = Ink.shapes.hero, color = c.secondaryContainer) {
                        InkText(st.msg, size = 16, align = TextAlign.Center)
                    }
                    Spacer(Modifier.height(20.dp))
                    InkButton(tr("Back", "Назад"), onBack, filled = true)
                }
            } else {
                Column(
                    Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ExWaveBar(Modifier.width(120.dp).height(28.dp))
                    Spacer(Modifier.height(16.dp))
                    InkText(tr("Opening your file...", "Открываю файл..."), size = 16, weight = FontWeight.Medium, color = c.subtle)
                }
            }
        }
    }
}

@Composable
private fun PagesView(st: OfState.Ready, modifier: Modifier, onSave: () -> Unit) {
    val c = Ink.colors
    val density = LocalDensity.current.density
    val screenW = LocalConfiguration.current.screenWidthDp
    var zoom by rememberSaveable { mutableStateOf(0) }
    val holder = remember(st.file) {
        try {
            val pfd = ParcelFileDescriptor.open(st.file, ParcelFileDescriptor.MODE_READ_ONLY)
            val r = PdfRenderer(pfd)
            val dims = ArrayList<IntArray>()
            for (i in 0 until r.pageCount) {
                val p = r.openPage(i)
                dims.add(intArrayOf(p.width, p.height))
                p.close()
            }
            OfHolder(r, pfd, dims)
        } catch (e: Throwable) { Diag.handle(e);
            null
        }
    }
    DisposableEffect(holder) {
        onDispose { holder?.close() }
    }
    if (holder == null) {
        Box(modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
            InkText(ofMsg("broken"), align = TextAlign.Center)
        }
        return
    }
    val factors = floatArrayOf(1f, 1.6f, 2.4f)
    val pageW = (screenW - 24f) * factors[zoom.coerceIn(0, 2)]
    Column(modifier) {
        Box(Modifier.weight(1f).fillMaxWidth().horizontalScroll(rememberScrollState())) {
            LazyColumn(
                Modifier.width((pageW + 24f).dp),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    InkText(
                        if (st.kind == 4 || st.kind == 5) tr(
                            "Old format file. InkWave shows text, tables and cell colours. Pictures and special layout are not shown.",
                            "Файл старого формата. InkWave показывает текст, таблицы и цвета ячеек. Картинки и особое оформление не показываются."
                        ) else tr(
                            "Simple view. Complex layouts may look different from the original.",
                            "Упрощённый вид. Сложное оформление может отличаться от оригинала."
                        ),
                        size = 13, color = c.subtle, modifier = Modifier.width(pageW.dp)
                    )
                }
                items(holder.dims.size) { i -> PageItem(holder, i, pageW, density) }
            }
        }
        // Bottom bar: zoom as a toggle group, and a full width save button.
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(c.surface2)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                val labels = listOf("100%", "160%", "240%")
                for (i in 0 until 3) ExToggle(labels[i], zoom == i) { zoom = i }
            }
            Spacer(Modifier.height(12.dp))
            InkButton(tr("Save as PDF", "Сохранить в PDF"), onSave, Modifier.fillMaxWidth(), filled = true)
        }
    }
}

@Composable
private fun PageItem(h: OfHolder, i: Int, wDp: Float, density: Float) {
    val wPx = min((wDp * density).toInt(), 2400)
    val bmp by produceState<Bitmap?>(null, i, wPx) {
        value = withContext(Dispatchers.IO) { h.render(i, wPx) }
    }
    val d = h.dims[i]
    val hDp = wDp * d[1] / d[0]
    Box(
        Modifier
            .width(wDp.dp)
            .height(hDp.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(androidx.compose.ui.graphics.Color.White)
    ) {
        val b = bmp
        if (b != null) {
            Image(
                bitmap = b.asImageBitmap(),
                contentDescription = tr("Page ", "Страница ") + (i + 1),
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
