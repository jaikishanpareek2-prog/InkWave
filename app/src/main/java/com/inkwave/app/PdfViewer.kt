package com.inkwave.app

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.LruCache
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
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
import java.io.FileOutputStream
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Pure helpers for the viewer, kept apart so they can be tested without a phone. */
object PdfViewMath {
    const val MIN_ZOOM = 1f
    const val MAX_ZOOM = 4f

    fun clampZoom(z: Float): Float = if (z.isNaN()) MIN_ZOOM else z.coerceIn(MIN_ZOOM, MAX_ZOOM)

    /** Double tap: zoom in to 2x from anything below 1.5x, otherwise back to 1x. */
    fun doubleTapZoom(current: Float): Float = if (current < 1.5f) 2f else 1f

    /** Height of a page shown [widthDp] wide, from the page's own size. Never zero. */
    fun pageHeight(widthDp: Float, pageW: Int, pageH: Int): Float =
        if (pageW <= 0 || pageH <= 0) widthDp * 1.414f else widthDp * pageH / pageW

    /** Pixel width to render a page at: the shown width, never more than [cap], never less than 64. */
    fun renderWidth(widthDp: Float, density: Float, cap: Int): Int = min((widthDp * density).toInt(), cap).coerceAtLeast(64)

    fun pageLabel(index: Int, count: Int): String = (index + 1).coerceIn(1, count.coerceAtLeast(1)).toString() + " / " + count
}

/** Opens a PDF in InkWave. Only content:// links are accepted, because this screen can be reached from other apps. */
class PdfViewActivity : ComponentActivity() {
    private var uri: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        uri = intent.data?.takeIf { it.scheme == "content" }
        val u = uri
        setContent {
            val ctx = LocalContext.current
            val cfg = remember { ThemeStore.load(ctx) }
            InkWaveTheme(cfg) {
                InkSystemBars()
                PdfViewScreen(
                    uri = u,
                    onBack = { finish() },
                    onShare = { name, cu -> if (needsContent(cu)) Unit else shareUri(cu, name) },
                    onPrint = { name, cu -> printUri(cu, name) },
                    onOther = { cu -> if (needsContent(cu)) Unit else openElsewhere(cu) },
                    onTool = { id, cu -> if (needsContent(cu)) Unit else DocTools.launch(this@PdfViewActivity, id, cu) }
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) File(cacheDir, copyName(this)).delete()
    }

    // After a password is entered the readable copy is a private file; other apps and tools cannot be handed that.
    private fun needsContent(u: Uri): Boolean {
        if (u.scheme == "content") return false
        Toast.makeText(this, tr("This unlocked copy can be read and printed here. To share it or use a tool, open the PDF from InkWave's tools after removing the password.", "Эту разблокированную копию можно читать и печатать здесь. Чтобы поделиться или открыть инструмент, сначала снимите пароль."), Toast.LENGTH_LONG).show()
        return true
    }

    private fun shareUri(u: Uri, name: String) {
        try {
            val i = Intent(Intent.ACTION_SEND)
            i.type = "application/pdf"
            i.putExtra(Intent.EXTRA_STREAM, u)
            i.putExtra(Intent.EXTRA_SUBJECT, name)
            i.clipData = ClipData.newRawUri("", u)
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(i, tr("Share PDF", "Поделиться PDF")))
        } catch (e: Exception) {
            Toast.makeText(this, tr("Could not share", "Не получилось поделиться"), Toast.LENGTH_LONG).show()
        }
    }

    private fun printUri(u: Uri, name: String) {
        try {
            InkWavePrinter.printPdf(this, u, name)
        } catch (e: Exception) {
            Toast.makeText(this, tr("Could not start printing", "Не удалось запустить печать"), Toast.LENGTH_LONG).show()
        }
    }

    private fun openElsewhere(u: Uri) {
        try {
            val i = Intent(Intent.ACTION_VIEW)
            i.setDataAndType(u, "application/pdf")
            i.clipData = ClipData.newRawUri("", u)
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(i, tr("Open with", "Открыть в")))
        } catch (e: Exception) {
            Toast.makeText(this, tr("No other PDF app found", "Другого приложения для PDF нет"), Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        /** Each viewer screen has its own private copy, so two open PDFs never share or delete each other's file. */
        fun copyName(owner: Any?) = "viewer_copy_" + System.identityHashCode(owner) + ".pdf"

        /** Opens [u] (a content:// link) in InkWave's own viewer. */
        fun open(ctx: Context, u: Uri) {
            val i = Intent(ctx, PdfViewActivity::class.java)
            i.data = u
            i.clipData = ClipData.newRawUri("", u)
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ctx.startActivity(i)
        }
    }
}

private sealed class PvState {
    object Loading : PvState()
    class Fail(val msg: String) : PvState()
    object Locked : PvState()
    class Ready(val doc: PvDoc, val name: String, val bytes: Long) : PvState()
}

private class PvDoc(val r: PdfRenderer, val pfd: ParcelFileDescriptor, val dims: List<IntArray>) {
    private val cache = object : LruCache<String, Bitmap>(40 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    @Volatile private var closed = false

    fun render(i: Int, wPx: Int): Bitmap? {
        val key = i.toString() + "@" + wPx
        synchronized(cache) { cache.get(key)?.let { return it } }
        return synchronized(this) {
            if (closed) return null
            try {
                val p = r.openPage(i)
                try {
                    val h = (wPx.toLong() * p.height / p.width).toInt().coerceIn(1, 6000)
                    val b = Bitmap.createBitmap(wPx, h, Bitmap.Config.ARGB_8888)
                    b.eraseColor(android.graphics.Color.WHITE)
                    p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    synchronized(cache) { cache.put(key, b) }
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
            closed = true
            try { r.close() } catch (e: Exception) {}
            try { pfd.close() } catch (e: Exception) {}
        }
        synchronized(cache) { cache.evictAll() }
    }
}

private const val PV_MAX_COPY = 250L * 1024L * 1024L

private fun pvName(ctx: Context, uri: Uri): String {
    var n = ""
    try {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) n = c.getString(0) ?: ""
        }
    } catch (e: Exception) {
    }
    if (n.isEmpty() && uri.authority == "com.inkwave.app.scans") {
        // Our own scans: take the name from the scan's meta file.
        val id = uri.pathSegments.firstOrNull()
        if (id != null) {
            try {
                val m = File(File(ScanImg.scansDir(ctx), id), "meta.txt")
                if (m.exists()) n = m.readLines().firstOrNull() ?: ""
            } catch (e: Exception) {
            }
        }
    }
    if (n.isEmpty()) n = uri.lastPathSegment ?: "document"
    if (n.endsWith(".pdf", ignoreCase = true)) n = n.dropLast(4)
    return if (n.isBlank()) "document" else n
}

private fun pvSize(ctx: Context, uri: Uri): Long {
    try {
        ctx.contentResolver.openFileDescriptor(uri, "r")?.use { return it.statSize.coerceAtLeast(0L) }
    } catch (e: Exception) {
    }
    return 0L
}

private fun pvOpen(ctx: Context, uri: Uri, nameUri: Uri = uri): PvState {
    var owner: Context = ctx
    while (owner is android.content.ContextWrapper && owner !is android.app.Activity) owner = owner.baseContext
    var pfd: ParcelFileDescriptor? = null
    try {
        // PdfRenderer closes the descriptor it is given, so test on one descriptor and read with a fresh one.
        var seekable = false
        val probe = ctx.contentResolver.openFileDescriptor(uri, "r")
        if (probe != null) {
            try {
                PdfRenderer(probe).close()
                seekable = true
            } catch (e: java.io.IOException) {
                try { probe.close() } catch (x: Exception) {}
            } catch (e: IllegalArgumentException) {
                // a pipe is not seekable: take the private copy below
                try { probe.close() } catch (x: Exception) {}
            }
        }
        if (seekable) pfd = ctx.contentResolver.openFileDescriptor(uri, "r")
        if (pfd == null) {
            // Not seekable (for example a pipe from another app): work on a private copy.
            val copy = File(ctx.cacheDir, PdfViewActivity.copyName(owner))
            var total = 0L
            val input = ctx.contentResolver.openInputStream(uri) ?: return PvState.Fail(pvMsg("broken"))
            input.use { i ->
                FileOutputStream(copy).use { o ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = i.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > PV_MAX_COPY) {
                            copy.delete()
                            return PvState.Fail(pvMsg("toobig"))
                        }
                        o.write(buf, 0, n)
                    }
                }
            }
            pfd = ParcelFileDescriptor.open(copy, ParcelFileDescriptor.MODE_READ_ONLY)
        }
        val r = PdfRenderer(pfd!!)
        if (r.pageCount < 1) {
            r.close()
            pfd.close()
            return PvState.Fail(pvMsg("empty"))
        }
        val dims = ArrayList<IntArray>(r.pageCount)
        for (i in 0 until r.pageCount) {
            val p = r.openPage(i)
            dims.add(intArrayOf(p.width, p.height))
            p.close()
        }
        return PvState.Ready(PvDoc(r, pfd, dims), pvName(ctx, nameUri), pvSize(ctx, uri))
    } catch (e: SecurityException) {
        try { pfd?.close() } catch (x: Exception) {}
        return PvState.Locked
    } catch (e: Throwable) { Diag.handle(e);
        try { pfd?.close() } catch (x: Exception) {}
        return PvState.Fail(pvMsg("broken"))
    }
}

private fun pvMsg(code: String): String = when (code) {
    "locked" -> tr(
        "This PDF is password protected. Remove the password with Unlock in Tools, then open it again.",
        "Этот PDF защищён паролем. Снимите пароль через «Снять пароль» в инструментах и откройте снова."
    )
    "toobig" -> tr("This file is too big to open safely on this phone.", "Этот файл слишком большой, чтобы безопасно открыть его на этом телефоне.")
    "empty" -> tr("This PDF has no pages.", "В этом PDF нет страниц.")
    "nolink" -> tr("InkWave could not get access to this file.", "InkWave не получил доступ к этому файлу.")
    else -> tr("Could not read this PDF. It may be damaged.", "Не удалось прочитать PDF. Возможно, он повреждён.")
}

private fun pvSizeText(b: Long): String =
    if (b <= 0L) "" else if (b < 1024L * 1024L) (b / 1024L).coerceAtLeast(1L).toString() + " KB" else String.format(java.util.Locale.US, "%.1f MB", b / 1048576.0)

@Composable
private fun PdfViewScreen(uri: Uri?, onBack: () -> Unit, onShare: (String, Uri) -> Unit, onPrint: (String, Uri) -> Unit, onOther: (Uri) -> Unit, onTool: (Int, Uri) -> Unit) {
    val c = Ink.colors
    val ctx = LocalContext.current
    var openUri by remember(uri) { mutableStateOf(uri) }
    var unlockedFile by remember { mutableStateOf<File?>(null) }
    val state by produceState<PvState>(PvState.Loading, openUri) {
        val ou = openUri
        value = withContext(Dispatchers.IO) { if (ou == null || uri == null) PvState.Fail(pvMsg("nolink")) else pvOpen(ctx, ou, uri) }
    }
    val st = state
    DisposableEffect(st) {
        onDispose { if (st is PvState.Ready) st.doc.close() }
    }
    DisposableEffect(Unit) {
        onDispose { TempFiles.delete(unlockedFile) }
    }
    Box(Modifier.fillMaxSize().background(c.bg)) {
        when (st) {
            is PvState.Ready -> PvReader(st, uri, openUri, onBack, onShare, onPrint, onOther, onTool)
            is PvState.Locked -> {
                var pw by remember { mutableStateOf("") }
                var err by remember { mutableStateOf<String?>(null) }
                var busy by remember { mutableStateOf(false) }
                val scope2 = rememberCoroutineScope()
                fun go() {
                    if (busy || uri == null || pw.isEmpty()) return
                    busy = true
                    err = null
                    scope2.launch {
                        val out = TempFiles.fresh(ctx.cacheDir, "viewer", ".pdf")
                        val r = withContext(Dispatchers.IO) { PvUnlock.unlock(ctx, uri, pw, out) }
                        busy = false
                        if (r == PvUnlockResult.OK) {
                            TempFiles.delete(unlockedFile)
                            unlockedFile = out
                            openUri = Uri.fromFile(out)
                        } else {
                            TempFiles.delete(out)
                            err = if (r == PvUnlockResult.WRONG) tr("That password is not right. Please try again.", "Пароль неверный. Попробуйте ещё раз.") else tr("Could not open this PDF.", "Не удалось открыть этот PDF.")
                        }
                    }
                }
                Column(
                    Modifier.fillMaxSize().systemBarsPadding().padding(28.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    InkCard(shape = Ink.shapes.hero, color = c.secondaryContainer) {
                        InkText(tr("This PDF is protected", "Этот PDF защищён"), size = 20, weight = FontWeight.Bold, align = TextAlign.Center)
                        Spacer(Modifier.height(6.dp))
                        InkText(tr("Type its password to read it. InkWave opens a private copy for viewing and does not change your file.", "Введите пароль, чтобы прочитать. InkWave открывает личную копию для просмотра и не меняет ваш файл."), size = 15, color = c.subtle, align = TextAlign.Center)
                        Spacer(Modifier.height(14.dp))
                        ScField(pw, { pw = it; err = null }, tr("Password", "Пароль"), Modifier.fillMaxWidth(), autoFocus = true, password = true)
                        val e0 = err
                        if (e0 != null) {
                            Spacer(Modifier.height(8.dp))
                            InkText(e0, size = 14, color = c.error)
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    InkButton(if (busy) tr("Opening...", "Открываю...") else tr("Open", "Открыть"), { go() }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                    InkButton(tr("Back", "Назад"), onBack, filled = false)
                }
            }
            is PvState.Fail -> Column(
                Modifier.fillMaxSize().systemBarsPadding(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                InkStatePanel(StateKind.ERROR, tr("This PDF could not be opened", "Не удалось открыть этот PDF"), st.msg, IconKind.INFO, tr("Back", "Назад"), onBack)
            }
            else -> Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ExWaveBar(Modifier.width(120.dp).height(28.dp))
                Spacer(Modifier.height(16.dp))
                InkText(tr("Opening your PDF...", "Открываю PDF..."), size = 16, weight = FontWeight.Medium, color = c.subtle)
            }
        }
    }
}

@Composable
private fun PvReader(st: PvState.Ready, uri: Uri?, cur: Uri?, onBack: () -> Unit, onShare: (String, Uri) -> Unit, onPrint: (String, Uri) -> Unit, onOther: (Uri) -> Unit, onTool: (Int, Uri) -> Unit) {
    val c = Ink.colors
    val density = LocalDensity.current.density
    val screenW = LocalConfiguration.current.screenWidthDp
    val doc = st.doc
    val count = doc.dims.size
    var zoom by remember { mutableFloatStateOf(1f) }
    var live by remember { mutableFloatStateOf(1f) }
    var chrome by remember { mutableStateOf(true) }
    var menu by remember { mutableStateOf(false) }
    var tools by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var importJob by remember { mutableStateOf<JobCancel?>(null) }
    val ctx = LocalContext.current
    val canImport = uri != null && uri.authority != "com.inkwave.app.scans"
    var info by remember { mutableStateOf(false) }
    var jump by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val current by remember { derivedStateOf { list.firstVisibleItemIndex.coerceIn(0, count - 1) } }
    val pageW = (screenW - 24f) * zoom
    var searchOpen by remember { mutableStateOf(false) }
    var contentsOpen by remember { mutableStateOf(false) }
    var thumbsOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var textInfo by remember { mutableStateOf<PvTextInfo?>(null) }
    var textFailed by remember { mutableStateOf(false) }
    var textProgress by remember { mutableStateOf<String?>(null) }
    val resumeKey = uri?.toString() ?: ""
    var marks by remember { mutableStateOf(BookmarkStore.load(ctx, resumeKey)) }
    var bmOpen by remember { mutableStateOf(false) }
    var lookOpen by remember { mutableStateOf(false) }
    var lookMode by remember { mutableIntStateOf(ReadingLook.loadMode(ctx)) }
    var lookDim by remember { mutableFloatStateOf(ReadingLook.loadDim(ctx)) }
    var lookFollow by remember { mutableStateOf(ReadingLook.loadFollow(ctx)) }
    val phoneDark = androidx.compose.foundation.isSystemInDarkTheme()
    val look = ReadingLook.effective(lookMode, lookFollow, phoneDark)
    var bmRename by remember { mutableStateOf<Int?>(null) }
    var bmName by remember { mutableStateOf("") }
    val bmSaver = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/pdf")) { dst ->
        if (dst != null && uri != null) {
            scope.launch {
                val r = withContext(Dispatchers.IO) { BookmarkExport.write(ctx, cur ?: uri, marks, dst) }
                Toast.makeText(
                    ctx,
                    when (r) {
                        0 -> tr("Saved a copy with your bookmarks", "Копия с закладками сохранена")
                        1 -> pvMsg("locked")
                        else -> tr("Could not save the copy", "Не удалось сохранить копию")
                    },
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
    // Come back to the page you were reading.
    LaunchedEffect(Unit) {
        val p = if (resumeKey.isEmpty()) null else ResumeStore.load(ctx, resumeKey)
        if (p != null && p in 1 until count) list.scrollToItem(p)
    }
    LaunchedEffect(current) {
        kotlinx.coroutines.delay(700)
        if (resumeKey.isNotEmpty()) ResumeStore.save(ctx, resumeKey, current)
    }
    DisposableEffect(Unit) {
        onDispose { if (resumeKey.isNotEmpty()) ResumeStore.save(ctx, resumeKey, list.firstVisibleItemIndex.coerceIn(0, count - 1)) }
    }
    // The text and the contents list are read once, the first time they are needed.
    LaunchedEffect(searchOpen || contentsOpen) {
        if ((searchOpen || contentsOpen) && textInfo == null && !textFailed && uri != null) {
            textProgress = tr("Reading text...", "Читаю текст...")
            val r = withContext(Dispatchers.IO) {
                PvText.load(ctx, cur ?: uri, { a, b -> textProgress = tr("Reading text ", "Читаю текст ") + a + " / " + b }, { false })
            }
            textProgress = null
            if (r == null) textFailed = true else textInfo = r
        }
    }

    Box(Modifier.fillMaxSize().background(if (look == ReadingLook.NIGHT) Color(0xFF0D0D11) else Color.Transparent)) {
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    // Two fingers zoom. One finger is left alone so the page still scrolls.
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var scale = 1f
                        var pinched = false
                        do {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            if (ev.changes.count { it.pressed } >= 2) {
                                val z = ev.calculateZoom()
                                if (z != 1f) {
                                    pinched = true
                                    scale = (scale * z).coerceIn(0.5f, 6f)
                                    live = PdfViewMath.clampZoom(zoom * scale) / zoom
                                    ev.changes.forEach { it.consume() }
                                }
                            }
                        } while (ev.changes.any { it.pressed })
                        if (pinched) {
                            zoom = PdfViewMath.clampZoom(zoom * scale)
                            live = 1f
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { chrome = !chrome },
                        onDoubleTap = { zoom = PdfViewMath.doubleTapZoom(zoom) }
                    )
                }
        ) {
            Box(Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
                LazyColumn(
                    Modifier
                        .width((pageW + 24f).dp)
                        .graphicsLayer {
                            scaleX = live
                            scaleY = live
                            transformOrigin = TransformOrigin(0f, 0f)
                        },
                    state = list,
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 84.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(count, key = { it }) { i -> PvPage(doc, i, pageW, density, look, lookDim) }
                }
            }
        }
        if (chrome) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(c.bg.copy(alpha = 0.92f))
                    .systemBarsPadding()
                    .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 8.dp)
                    .align(Alignment.TopCenter),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScRound(Modifier.semantics { contentDescription = tr("Back", "Назад") }, onClick = onBack) {
                    InkIcon(IconKind.BACK, c.text, Modifier.size(24.dp))
                }
                Spacer(Modifier.width(12.dp))
                InkText(st.name, modifier = Modifier.weight(1f), size = 20, weight = FontWeight.Bold, maxLines = 1)
                Spacer(Modifier.width(8.dp))
                ScRound(Modifier.semantics { contentDescription = tr("Search in this PDF", "Поиск в этом PDF") }, onClick = { searchOpen = true }) {
                    InkIcon(IconKind.SEARCH, c.text, Modifier.size(22.dp))
                }
                Spacer(Modifier.width(6.dp))
                ScRound(Modifier.semantics { contentDescription = tr("Print", "Печать") }, onClick = { onPrint(st.name, cur ?: uri!!) }) {
                    InkIcon(IconKind.PRINTER, c.text, Modifier.size(22.dp))
                }
                Spacer(Modifier.width(6.dp))
                ScRound(Modifier.semantics { contentDescription = tr("More", "Ещё") }, onClick = { menu = true }) {
                    InkIcon(IconKind.MORE, c.text, Modifier.size(24.dp))
                }
            }
            Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(c.surface2)
                        .scTap { jump = true }
                        .padding(horizontal = 22.dp, vertical = 12.dp)
                        .semantics { contentDescription = tr("Go to page", "Перейти на страницу") }
                ) {
                    InkText(PdfViewMath.pageLabel(current, count), size = 16, weight = FontWeight.Bold)
                }
                ZoomBtn("−", tr("Zoom out", "Уменьшить")) { zoom = PdfViewMath.clampZoom(zoom - 0.25f) }
                val marked = BookmarkLogic.has(marks, current)
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(if (marked) c.primary else c.surface2)
                        .scTap {
                            marks = BookmarkLogic.toggle(marks, current, tr("Page " + (current + 1), "Страница " + (current + 1)))
                            BookmarkStore.save(ctx, resumeKey, marks)
                        }
                        .semantics { contentDescription = if (marked) tr("Remove bookmark", "Убрать закладку") else tr("Add bookmark", "Добавить закладку") },
                    contentAlignment = Alignment.Center
                ) {
                    BookmarkGlyph(marked, if (marked) c.onPrimary else c.text, Modifier.size(22.dp))
                }
                ZoomBtn("+", tr("Zoom in", "Увеличить")) { zoom = PdfViewMath.clampZoom(zoom + 0.25f) }
            }
        }
    }

    if (menu) {
        ScDialog(
            title = st.name,
            onDismiss = { menu = false },
            dismiss = { ScTextBtn(tr("Close", "Закрыть"), { menu = false }) }
        ) {
            Column {
                if (canImport) ScRow(tr("Add to My scans", "Добавить в Мои сканы")) {
                    menu = false
                    importing = true
                    val jc = JobCancel()
                    importJob = jc
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { PdfImport.import(ctx, (cur ?: uri)!!, st.name, jc) }
                        importing = false
                        importJob = null
                        val msg = when (r) {
                            is PdfImport.Result.Cancelled -> tr("Cancelled", "Отменено")
                            is PdfImport.Result.Ok -> tr("Added to My scans", "Добавлено в «Мои сканы»")
                            is PdfImport.Result.Locked -> pvMsg("locked")
                            is PdfImport.Result.TooManyPages -> tr("Too many pages to add (the limit is " + PdfImport.MAX_PAGES + ")", "Слишком много страниц (максимум " + PdfImport.MAX_PAGES + ")")
                            is PdfImport.Result.TooBig -> pvMsg("toobig")
                            is PdfImport.Result.NoSpace -> tr("Not enough free space: about " + r.needMb + " MB needed, " + r.freeMb + " MB free", "Не хватает места: нужно около " + r.needMb + " МБ, свободно " + r.freeMb + " МБ")
                            else -> tr("Could not add this PDF", "Не удалось добавить этот PDF")
                        }
                        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                    }
                }
                ScRow(tr("Pages overview", "Обзор страниц")) { menu = false; thumbsOpen = true }
                ScRow(tr("Contents", "Содержание")) { menu = false; contentsOpen = true }
                ScRow(tr("Bookmarks", "Закладки") + (if (marks.isEmpty()) "" else " (" + marks.size + ")")) { menu = false; bmOpen = true }
                ScRow(tr("Reading look", "Вид чтения")) { menu = false; lookOpen = true }
                ScRow(tr("Tools", "Инструменты")) { menu = false; tools = true }
                ScRow(tr("Share", "Поделиться")) { menu = false; onShare(st.name, cur ?: uri!!) }
                ScRow(tr("Print", "Печать")) { menu = false; onPrint(st.name, cur ?: uri!!) }
                ScRow(tr("Open in another app", "Открыть в другом приложении")) { menu = false; onOther(cur ?: uri!!) }
                ScRow(tr("Document info", "О документе")) { menu = false; info = true }
            }
        }
    }
    if (importing) {
        BusyDialog(
            tr("Adding to My scans...", "Добавляю в «Мои сканы»..."),
            { importJob?.cancel(); importing = false }
        )
    }
    if (tools) {
        DocToolsDialog(onDismiss = { tools = false }, onPick = { id -> tools = false; onTool(id, cur ?: uri!!) })
    }
    if (info) {
        ScDialog(
            title = tr("Document info", "О документе"),
            onDismiss = { info = false },
            dismiss = { ScTextBtn(tr("Close", "Закрыть"), { info = false }) }
        ) {
            Column {
                InkText(st.name, size = 16, weight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                InkText(tr("Pages: ", "Страниц: ") + count, size = 15)
                val sz = pvSizeText(st.bytes)
                if (sz.isNotEmpty()) InkText(tr("Size: ", "Размер: ") + sz, size = 15)
            }
        }
    }
    if (searchOpen) {
        val ti = textInfo
        val hits = remember(ti, query) { if (ti == null) emptyList() else PvText.hits(ti.pages, query) }
        ScDialog(
            title = tr("Search in this PDF", "Поиск в этом PDF"),
            onDismiss = { searchOpen = false },
            dismiss = { ScTextBtn(tr("Close", "Закрыть"), { searchOpen = false }) }
        ) {
            Column {
                ScField(query, { query = it }, tr("Word or words to find", "Слово или слова для поиска"), Modifier.fillMaxWidth(), autoFocus = true)
                Spacer(Modifier.height(8.dp))
                val tp = textProgress
                if (tp != null) {
                    InkText(tp, size = 14, color = c.subtle)
                } else if (textFailed) {
                    InkText(tr("Could not read the text of this PDF.", "Не удалось прочитать текст этого PDF."), size = 14, color = c.subtle)
                } else if (ti != null && !ti.hasText) {
                    InkText(tr("This PDF has no text to search. It is probably made of pictures. Scans made in InkWave can be searched from Home or My scans.", "В этом PDF нет текста для поиска, скорее всего это картинки. Сканы InkWave можно искать с главного экрана или в «Моих сканах»."), size = 14, color = c.subtle)
                } else if (query.isNotBlank() && hits.isEmpty()) {
                    InkText(tr("Nothing found.", "Ничего не найдено."), size = 14, color = c.subtle)
                } else if (hits.isNotEmpty()) {
                    InkText(hits.size.toString() + tr(" pages found", " стр. найдено"), size = 13, weight = FontWeight.Bold, color = c.primary)
                    Column(Modifier.height(260.dp).verticalScroll(rememberScrollState())) {
                        for (h in hits) {
                            Column(
                                Modifier.fillMaxWidth().scTap {
                                    searchOpen = false
                                    scope.launch { list.scrollToItem(h.first) }
                                }.padding(vertical = 8.dp)
                            ) {
                                InkText(tr("Page ", "Страница ") + (h.first + 1), size = 14, weight = FontWeight.Bold, maxLines = 1)
                                InkText(h.second, size = 13, color = c.subtle, maxLines = 2)
                            }
                        }
                    }
                }
            }
        }
    }
    if (contentsOpen) {
        val ti = textInfo
        ScDialog(
            title = tr("Contents", "Содержание"),
            onDismiss = { contentsOpen = false },
            dismiss = { ScTextBtn(tr("Close", "Закрыть"), { contentsOpen = false }) }
        ) {
            val tp = textProgress
            if (tp != null) {
                InkText(tp, size = 14, color = c.subtle)
            } else if (ti == null || ti.outline.isEmpty()) {
                InkText(tr("This PDF has no contents list.", "В этом PDF нет содержания."), size = 14, color = c.subtle)
            } else {
                Column(Modifier.height(320.dp).verticalScroll(rememberScrollState())) {
                    for (o in ti.outline) {
                        Row(
                            Modifier.fillMaxWidth().scTap {
                                contentsOpen = false
                                scope.launch { list.scrollToItem(o.page.coerceIn(0, count - 1)) }
                            }.padding(start = (o.level * 16).dp, top = 9.dp, bottom = 9.dp)
                        ) {
                            InkText(o.title, size = 15, weight = if (o.level == 0) FontWeight.Bold else FontWeight.Medium, maxLines = 2, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            InkText((o.page + 1).toString(), size = 13, color = c.subtle)
                        }
                    }
                }
            }
        }
    }
    if (lookOpen) {
        ScDialog(
            title = tr("Reading look", "Вид чтения"),
            onDismiss = { lookOpen = false },
            dismiss = { ScTextBtn(tr("Done", "Готово"), { lookOpen = false }) }
        ) {
            Column {
                val names = listOf(tr("Normal", "Обычный"), tr("Night", "Ночной"), tr("Sepia", "Сепия"))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (k in 0..2) {
                        ScChip(names[k], Modifier.weight(1f), selected = lookMode == k) {
                            lookMode = k
                            ReadingLook.save(ctx, lookMode, lookDim, lookFollow)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                InkSlider(tr("Dimmer ", "Затемнение ") + (lookDim * 100 / 0.6f).toInt() + "%", lookDim, 0f, 0.6f, null) {
                    lookDim = it
                    ReadingLook.save(ctx, lookMode, lookDim, lookFollow)
                }
                ScSwitchRow(tr("Night when the phone is in dark mode", "Ночной, когда телефон в тёмной теме"), lookFollow) {
                    lookFollow = it
                    ReadingLook.save(ctx, lookMode, lookDim, lookFollow)
                }
                InkText(tr("Night turns the page dark with light text. It only changes how you see the page, never the file.", "Ночной режим делает страницу тёмной со светлым текстом. Меняется только вид, файл остаётся прежним."), size = 12, color = c.subtle)
            }
        }
    }
    if (bmOpen) {
        ScDialog(
            title = tr("Bookmarks", "Закладки"),
            onDismiss = { bmOpen = false },
            dismiss = { ScTextBtn(tr("Close", "Закрыть"), { bmOpen = false }) }
        ) {
            Column {
                if (marks.isEmpty()) {
                    InkText(tr("No bookmarks yet. Tap the ribbon next to the page number to mark a page.", "Закладок пока нет. Нажми на ленточку рядом с номером страницы, чтобы отметить страницу."), size = 14, color = c.subtle)
                } else {
                    Column(Modifier.height(280.dp).verticalScroll(rememberScrollState())) {
                        for (m in marks) {
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(
                                    Modifier.weight(1f).scTap {
                                        bmOpen = false
                                        scope.launch { list.scrollToItem(m.page.coerceIn(0, count - 1)) }
                                    }.padding(vertical = 6.dp)
                                ) {
                                    InkText(m.name, size = 15, weight = FontWeight.Medium, maxLines = 2)
                                    InkText(tr("Page ", "Страница ") + (m.page + 1), size = 12, color = c.subtle)
                                }
                                ScTextBtn(tr("Rename", "Имя"), { bmName = m.name; bmRename = m.page })
                                ScTextBtn(tr("Delete", "Удалить"), {
                                    marks = BookmarkLogic.remove(marks, m.page)
                                    BookmarkStore.save(ctx, resumeKey, marks)
                                })
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                if (!BookmarkLogic.has(marks, current)) ScRow(tr("Add a bookmark here (page ", "Добавить закладку здесь (страница ") + (current + 1) + ")") {
                    marks = BookmarkLogic.toggle(marks, current, tr("Page " + (current + 1), "Страница " + (current + 1)))
                    BookmarkStore.save(ctx, resumeKey, marks)
                }
                if (marks.isNotEmpty() && uri != null) ScRow(tr("Save a copy with these bookmarks", "Сохранить копию с этими закладками")) {
                    bmOpen = false
                    bmSaver.launch(st.name.removeSuffix(".pdf").removeSuffix(".PDF") + "-bookmarks.pdf")
                }
            }
        }
    }
    val rn = bmRename
    if (rn != null) {
        ScDialog(
            title = tr("Bookmark name", "Название закладки"),
            onDismiss = { bmRename = null },
            confirm = {
                ScTextBtn(tr("Save", "Сохранить"), {
                    marks = BookmarkLogic.rename(marks, rn, bmName)
                    BookmarkStore.save(ctx, resumeKey, marks)
                    bmRename = null
                })
            },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { bmRename = null }) }
        ) { ScField(bmName, { bmName = it }, tr("Name", "Название"), autoFocus = true) }
    }
    if (thumbsOpen) {
        ScDialog(
            title = tr("Pages overview", "Обзор страниц"),
            onDismiss = { thumbsOpen = false },
            dismiss = { ScTextBtn(tr("Close", "Закрыть"), { thumbsOpen = false }) }
        ) {
            androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                androidx.compose.foundation.lazy.grid.GridCells.Fixed(3),
                Modifier.height(380.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(count, key = { it }) { i ->
                    val tb by produceState<Bitmap?>(null, i) { value = withContext(Dispatchers.IO) { doc.render(i, 240) } }
                    val d = doc.dims[i]
                    Column(
                        Modifier.scTap {
                            thumbsOpen = false
                            scope.launch { list.scrollToItem(i) }
                        },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(d[0].toFloat() / d[1].toFloat().coerceAtLeast(1f))
                                .clip(RoundedCornerShape(8.dp)).background(Color.White)
                                .then(if (i == current) Modifier.border(3.dp, c.primary, RoundedCornerShape(8.dp)) else Modifier)
                        ) {
                            val tb0 = tb
                            if (tb0 != null) Image(tb0.asImageBitmap(), null, Modifier.fillMaxSize())
                        }
                        InkText((i + 1).toString(), size = 12, color = if (i == current) c.primary else c.subtle, maxLines = 1)
                    }
                }
            }
        }
    }
    if (jump) {
        var target by remember { mutableFloatStateOf(current.toFloat()) }
        ScDialog(
            title = tr("Go to page", "Перейти на страницу"),
            onDismiss = { jump = false },
            confirm = {
                ScTextBtn(tr("Go", "Перейти"), {
                    jump = false
                    scope.launch { list.scrollToItem(target.toInt().coerceIn(0, count - 1)) }
                })
            },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { jump = false }) }
        ) {
            Column {
                InkText(PdfViewMath.pageLabel(target.toInt(), count), size = 18, weight = FontWeight.Bold)
                if (count > 1) {
                    Slider(
                        value = target,
                        onValueChange = { target = it },
                        valueRange = 0f..(count - 1).toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = c.primary,
                            activeTrackColor = c.primary,
                            inactiveTrackColor = c.surface2
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun PvPage(doc: PvDoc, i: Int, wDp: Float, density: Float, look: Int = 0, dim: Float = 0f) {
    val wPx = PdfViewMath.renderWidth(wDp, density, 2000)
    val bmp by produceState<Bitmap?>(null, i, wPx) {
        value = withContext(Dispatchers.IO) { doc.render(i, wPx) }
    }
    val d = doc.dims[i]
    val hDp = PdfViewMath.pageHeight(wDp, d[0], d[1])
    Box(
        Modifier
            .width(wDp.dp)
            .height(hDp.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
    ) {
        val b = bmp
        if (b != null) {
            Image(
                bitmap = b.asImageBitmap(),
                contentDescription = tr("Page ", "Страница ") + (i + 1),
                modifier = Modifier.fillMaxSize(),
                colorFilter = ReadingLook.matrix(look)?.let { androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(it)) }
            )
        }
        if (dim > 0.01f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
    }
}


/** A small ribbon, filled when the page is bookmarked. */
@Composable
fun BookmarkGlyph(filled: Boolean, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width
        val h = size.height
        val p = androidx.compose.ui.graphics.Path()
        p.moveTo(w * 0.22f, h * 0.08f)
        p.lineTo(w * 0.78f, h * 0.08f)
        p.lineTo(w * 0.78f, h * 0.92f)
        p.lineTo(w * 0.5f, h * 0.7f)
        p.lineTo(w * 0.22f, h * 0.92f)
        p.close()
        if (filled) drawPath(p, color) else drawPath(p, color, style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.1f))
    }
}

// Round zoom button for people who cannot pinch. Pinch and double tap still work.
@Composable
private fun ZoomBtn(sign: String, label: String, onClick: () -> Unit) {
    val c = Ink.colors
    Box(
        Modifier
            .size(46.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(c.surface2)
            .scTap(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        InkText(sign, size = 22, weight = FontWeight.Bold, color = c.text)
    }
}
