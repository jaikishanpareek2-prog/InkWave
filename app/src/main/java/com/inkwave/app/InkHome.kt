package com.inkwave.app

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.border
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected as semSelected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The new InkWave Home (Compose). It reuses the old screens and tools through HomeActions.

class HomeActions(
    val scan: () -> Unit,
    val tool: (Int) -> Unit,
    val library: () -> Unit,
    val settings: () -> Unit
)

class RecentDoc(val id: String, val name: String, val created: Long, val pages: Int, val thumb: ImageBitmap?)
class RecentData(val docs: List<RecentDoc>, val total: Int)

fun loadRecents(ctx: Context, limit: Int): RecentData {
    val out = ArrayList<RecentDoc>()
    var total = 0
    val dirs = try {
        ScanImg.scansDir(ctx).listFiles()
    } catch (e: Exception) {
        null
    }
    if (dirs != null) {
        val metas = ArrayList<RecentDoc>()
        for (dd in dirs) {
            try {
                val meta = File(dd, "meta.txt")
                if (dd.isDirectory && meta.exists()) {
                    val ls = meta.readLines()
                    val name = if (ls.isNotEmpty() && ls[0].isNotBlank()) ls[0] else dd.name
                    val created = if (ls.size > 1) (ls[1].trim().toLongOrNull() ?: 0L) else 0L
                    val pages = if (ls.size > 2) (ls[2].trim().toIntOrNull() ?: 1) else 1
                    metas.add(RecentDoc(dd.name, name, created, pages, null))
                    total++
                }
            } catch (e: Exception) {
            }
        }
        metas.sortByDescending { it.created }
        for (r in metas.take(limit)) {
            val tb = try {
                BitmapFactory.decodeFile(File(File(ScanImg.scansDir(ctx), r.id), "thumb.jpg").absolutePath)
            } catch (e: Throwable) { Diag.handle(e);
                null
            }
            out.add(RecentDoc(r.id, r.name, r.created, r.pages, tb?.asImageBitmap()))
        }
    }
    return RecentData(out, total)
}

fun openScanPdf(ctx: Context, id: String) {
    try {
        PdfViewActivity.open(ctx, Uri.parse("content://com.inkwave.app.scans/" + id + "/scan.pdf"))
    } catch (e: Exception) {
        Toast.makeText(ctx, tr("Could not open the PDF", "Не удалось открыть PDF"), Toast.LENGTH_LONG).show()
    }
}

fun ComponentActivity.setInkHome(a: HomeActions) {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    window.statusBarColor = android.graphics.Color.TRANSPARENT
    window.navigationBarColor = android.graphics.Color.TRANSPARENT
    setContent {
        val ctx = LocalContext.current
        var cfg by remember { mutableStateOf(ThemeStore.load(ctx)) }
        var tick by remember { mutableStateOf(0) }
        val owner = LocalLifecycleOwner.current
        DisposableEffect(owner) {
            val obs = LifecycleEventObserver { _, e ->
                if (e == Lifecycle.Event.ON_RESUME) {
                    cfg = ThemeStore.load(ctx)
                    tick = tick + 1
                }
            }
            owner.lifecycle.addObserver(obs)
            onDispose { owner.lifecycle.removeObserver(obs) }
        }
        InkWaveTheme(cfg) {
            InkSystemBars()
            InkHome(a, tick)
        }
    }
}

// ---------- icons ----------

enum class IconKind { SCAN, SLIDERS, SEARCH, DROP, BACK, CHEVRON, LOCK, INFO, FOLDER, HAPTIC, WAVE, COMPACT, SPARK, CONTRAST, HOME, SHAPES, GEAR, PRINTER, BELL, CLOUD, SHIELD, LIBRARY, PALETTE, CLOSE, FLASH, IMAGE, ROTATE_L, ROTATE_R, CROP, PLUS, COPY, PEN, MARKUP, TEXT, TRASH, UNDO, SELECT, STAR, MORE }

@Composable
fun InkIcon(kind: IconKind, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        val sw = s * 0.09f
        val st = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (kind) {
            IconKind.SCAN -> {
                val k = s * 0.26f
                val a = s * 0.14f
                val b = s * 0.86f
                val p = Path()
                p.moveTo(a, a + k); p.lineTo(a, a); p.lineTo(a + k, a)
                p.moveTo(b - k, a); p.lineTo(b, a); p.lineTo(b, a + k)
                p.moveTo(b, b - k); p.lineTo(b, b); p.lineTo(b - k, b)
                p.moveTo(a + k, b); p.lineTo(a, b); p.lineTo(a, b - k)
                drawPath(p, tint, style = st)
                drawLine(tint, Offset(s * 0.3f, s * 0.5f), Offset(s * 0.7f, s * 0.5f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            IconKind.SLIDERS -> {
                val ys = floatArrayOf(0.26f, 0.5f, 0.74f)
                val xs = floatArrayOf(0.66f, 0.34f, 0.58f)
                for (i in 0..2) {
                    drawLine(tint, Offset(s * 0.16f, s * ys[i]), Offset(s * 0.84f, s * ys[i]), strokeWidth = sw, cap = StrokeCap.Round)
                    drawCircle(tint, radius = s * 0.09f, center = Offset(s * xs[i], s * ys[i]))
                }
            }
            IconKind.SEARCH -> {
                drawCircle(tint, radius = s * 0.26f, center = Offset(s * 0.44f, s * 0.44f), style = st)
                drawLine(tint, Offset(s * 0.64f, s * 0.64f), Offset(s * 0.86f, s * 0.86f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            IconKind.DROP -> {
                val p = Path()
                p.moveTo(s * 0.5f, s * 0.14f)
                p.cubicTo(s * 0.84f, s * 0.50f, s * 0.76f, s * 0.86f, s * 0.5f, s * 0.86f)
                p.cubicTo(s * 0.24f, s * 0.86f, s * 0.16f, s * 0.50f, s * 0.5f, s * 0.14f)
                p.close()
                drawPath(p, tint, style = st)
            }
            IconKind.BACK -> {
                val p = Path()
                p.moveTo(s * 0.62f, s * 0.2f); p.lineTo(s * 0.32f, s * 0.5f); p.lineTo(s * 0.62f, s * 0.8f)
                drawPath(p, tint, style = st)
            }
            IconKind.CHEVRON -> {
                val p = Path()
                p.moveTo(s * 0.38f, s * 0.2f); p.lineTo(s * 0.68f, s * 0.5f); p.lineTo(s * 0.38f, s * 0.8f)
                drawPath(p, tint, style = st)
            }
            IconKind.LOCK -> {
                drawRoundRect(tint, topLeft = Offset(s * 0.24f, s * 0.46f), size = Size(s * 0.52f, s * 0.36f), cornerRadius = CornerRadius(s * 0.06f), style = st)
                drawArc(tint, 180f, 180f, false, topLeft = Offset(s * 0.34f, s * 0.2f), size = Size(s * 0.32f, s * 0.46f), style = st)
            }
            IconKind.INFO -> {
                drawCircle(tint, radius = s * 0.36f, center = Offset(s * 0.5f, s * 0.5f), style = st)
                drawLine(tint, Offset(s * 0.5f, s * 0.46f), Offset(s * 0.5f, s * 0.68f), strokeWidth = sw, cap = StrokeCap.Round)
                drawCircle(tint, radius = sw * 0.6f, center = Offset(s * 0.5f, s * 0.32f))
            }
            IconKind.HAPTIC -> {
                drawRoundRect(tint, topLeft = Offset(s * 0.34f, s * 0.18f), size = Size(s * 0.32f, s * 0.64f), cornerRadius = CornerRadius(s * 0.07f), style = st)
                drawArc(tint, 120f, 120f, false, topLeft = Offset(s * 0.10f, s * 0.35f), size = Size(s * 0.20f, s * 0.30f), style = st)
                drawArc(tint, -60f, 120f, false, topLeft = Offset(s * 0.70f, s * 0.35f), size = Size(s * 0.20f, s * 0.30f), style = st)
            }
            IconKind.WAVE -> {
                val p = Path()
                p.moveTo(s * 0.14f, s * 0.5f)
                p.cubicTo(s * 0.26f, s * 0.22f, s * 0.38f, s * 0.22f, s * 0.5f, s * 0.5f)
                p.cubicTo(s * 0.62f, s * 0.78f, s * 0.74f, s * 0.78f, s * 0.86f, s * 0.5f)
                drawPath(p, tint, style = st)
            }
            IconKind.COMPACT -> {
                drawLine(tint, Offset(s * 0.22f, s * 0.36f), Offset(s * 0.78f, s * 0.36f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(s * 0.22f, s * 0.64f), Offset(s * 0.78f, s * 0.64f), strokeWidth = sw, cap = StrokeCap.Round)
                val p = Path()
                p.moveTo(s * 0.40f, s * 0.12f); p.lineTo(s * 0.5f, s * 0.22f); p.lineTo(s * 0.60f, s * 0.12f)
                p.moveTo(s * 0.40f, s * 0.88f); p.lineTo(s * 0.5f, s * 0.78f); p.lineTo(s * 0.60f, s * 0.88f)
                drawPath(p, tint, style = st)
            }
            IconKind.SPARK -> {
                val p = Path()
                p.moveTo(s * 0.5f, s * 0.12f); p.lineTo(s * 0.58f, s * 0.42f); p.lineTo(s * 0.88f, s * 0.5f)
                p.lineTo(s * 0.58f, s * 0.58f); p.lineTo(s * 0.5f, s * 0.88f); p.lineTo(s * 0.42f, s * 0.58f)
                p.lineTo(s * 0.12f, s * 0.5f); p.lineTo(s * 0.42f, s * 0.42f)
                p.close()
                drawPath(p, tint, style = st)
            }
            IconKind.CONTRAST -> {
                drawCircle(tint, radius = s * 0.34f, center = Offset(s * 0.5f, s * 0.5f), style = st)
                drawArc(tint, 90f, 180f, true, topLeft = Offset(s * 0.16f, s * 0.16f), size = Size(s * 0.68f, s * 0.68f))
            }
            IconKind.HOME -> {
                val p = Path()
                p.moveTo(s * 0.16f, s * 0.5f); p.lineTo(s * 0.5f, s * 0.18f); p.lineTo(s * 0.84f, s * 0.5f)
                p.moveTo(s * 0.26f, s * 0.44f); p.lineTo(s * 0.26f, s * 0.82f); p.lineTo(s * 0.74f, s * 0.82f); p.lineTo(s * 0.74f, s * 0.44f)
                drawPath(p, tint, style = st)
            }
            IconKind.SHAPES -> {
                drawCircle(tint, radius = s * 0.18f, center = Offset(s * 0.34f, s * 0.34f), style = st)
                drawRoundRect(tint, topLeft = Offset(s * 0.46f, s * 0.46f), size = Size(s * 0.38f, s * 0.38f), cornerRadius = CornerRadius(s * 0.06f), style = st)
            }
            IconKind.GEAR -> {
                for (i in 0 until 8) {
                    val a = (i * 45.0) * PI / 180.0
                    val ca = cos(a).toFloat()
                    val sa = sin(a).toFloat()
                    drawLine(tint, Offset(s * (0.5f + 0.31f * ca), s * (0.5f + 0.31f * sa)), Offset(s * (0.5f + 0.41f * ca), s * (0.5f + 0.41f * sa)), strokeWidth = sw * 1.6f, cap = StrokeCap.Round)
                }
                drawCircle(tint, radius = s * 0.29f, center = Offset(s * 0.5f, s * 0.5f), style = st)
                drawCircle(tint, radius = s * 0.11f, center = Offset(s * 0.5f, s * 0.5f), style = st)
            }
            IconKind.PRINTER -> {
                drawRoundRect(tint, topLeft = Offset(s * 0.30f, s * 0.16f), size = Size(s * 0.40f, s * 0.22f), cornerRadius = CornerRadius(s * 0.04f), style = st)
                drawRoundRect(tint, topLeft = Offset(s * 0.16f, s * 0.38f), size = Size(s * 0.68f, s * 0.28f), cornerRadius = CornerRadius(s * 0.06f), style = st)
                drawRoundRect(tint, topLeft = Offset(s * 0.30f, s * 0.58f), size = Size(s * 0.40f, s * 0.26f), cornerRadius = CornerRadius(s * 0.04f), style = st)
            }
            IconKind.BELL -> {
                val p = Path()
                p.moveTo(s * 0.24f, s * 0.70f)
                p.cubicTo(s * 0.32f, s * 0.62f, s * 0.32f, s * 0.46f, s * 0.34f, s * 0.38f)
                p.cubicTo(s * 0.38f, s * 0.20f, s * 0.62f, s * 0.20f, s * 0.66f, s * 0.38f)
                p.cubicTo(s * 0.68f, s * 0.46f, s * 0.68f, s * 0.62f, s * 0.76f, s * 0.70f)
                p.close()
                drawPath(p, tint, style = st)
                drawArc(tint, 20f, 140f, false, topLeft = Offset(s * 0.40f, s * 0.70f), size = Size(s * 0.20f, s * 0.20f), style = st)
            }
            IconKind.CLOUD -> {
                val p = Path()
                p.moveTo(s * 0.28f, s * 0.74f)
                p.cubicTo(s * 0.08f, s * 0.74f, s * 0.08f, s * 0.46f, s * 0.30f, s * 0.48f)
                p.cubicTo(s * 0.32f, s * 0.24f, s * 0.68f, s * 0.22f, s * 0.70f, s * 0.46f)
                p.cubicTo(s * 0.94f, s * 0.44f, s * 0.94f, s * 0.74f, s * 0.72f, s * 0.74f)
                p.close()
                drawPath(p, tint, style = st)
            }
            IconKind.SHIELD -> {
                val p = Path()
                p.moveTo(s * 0.5f, s * 0.14f)
                p.lineTo(s * 0.80f, s * 0.26f)
                p.lineTo(s * 0.80f, s * 0.50f)
                p.cubicTo(s * 0.80f, s * 0.70f, s * 0.66f, s * 0.82f, s * 0.5f, s * 0.88f)
                p.cubicTo(s * 0.34f, s * 0.82f, s * 0.20f, s * 0.70f, s * 0.20f, s * 0.50f)
                p.lineTo(s * 0.20f, s * 0.26f)
                p.close()
                drawPath(p, tint, style = st)
                val ck = Path()
                ck.moveTo(s * 0.38f, s * 0.50f); ck.lineTo(s * 0.47f, s * 0.60f); ck.lineTo(s * 0.64f, s * 0.40f)
                drawPath(ck, tint, style = st)
            }
            IconKind.LIBRARY -> {
                val back = Path()
                back.moveTo(s * 0.32f, s * 0.28f); back.lineTo(s * 0.32f, s * 0.16f); back.lineTo(s * 0.78f, s * 0.16f)
                back.lineTo(s * 0.78f, s * 0.64f); back.lineTo(s * 0.64f, s * 0.64f)
                drawPath(back, tint, style = st)
                drawRoundRect(tint, topLeft = Offset(s * 0.18f, s * 0.28f), size = Size(s * 0.46f, s * 0.58f), cornerRadius = CornerRadius(s * 0.05f), style = st)
                drawLine(tint, Offset(s * 0.28f, s * 0.48f), Offset(s * 0.54f, s * 0.48f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(s * 0.28f, s * 0.62f), Offset(s * 0.54f, s * 0.62f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            IconKind.PALETTE -> {
                drawCircle(tint, radius = s * 0.34f, center = Offset(s * 0.5f, s * 0.5f), style = st)
                drawCircle(tint, radius = sw * 0.75f, center = Offset(s * 0.38f, s * 0.42f))
                drawCircle(tint, radius = sw * 0.75f, center = Offset(s * 0.56f, s * 0.34f))
                drawCircle(tint, radius = sw * 0.75f, center = Offset(s * 0.66f, s * 0.50f))
                drawCircle(tint, radius = sw * 0.75f, center = Offset(s * 0.42f, s * 0.64f))
            }
            IconKind.CLOSE -> {
                drawLine(tint, Offset(s * 0.24f, s * 0.24f), Offset(s * 0.76f, s * 0.76f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(s * 0.76f, s * 0.24f), Offset(s * 0.24f, s * 0.76f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            IconKind.FLASH -> {
                val p = Path()
                p.moveTo(s * 0.58f, s * 0.12f); p.lineTo(s * 0.26f, s * 0.56f); p.lineTo(s * 0.48f, s * 0.56f)
                p.lineTo(s * 0.40f, s * 0.88f); p.lineTo(s * 0.74f, s * 0.42f); p.lineTo(s * 0.52f, s * 0.42f)
                p.close()
                drawPath(p, tint, style = st)
            }
            IconKind.IMAGE -> {
                drawRoundRect(tint, topLeft = Offset(s * 0.14f, s * 0.2f), size = androidx.compose.ui.geometry.Size(s * 0.72f, s * 0.6f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(s * 0.1f), style = st)
                val p = Path()
                p.moveTo(s * 0.2f, s * 0.72f); p.lineTo(s * 0.42f, s * 0.46f); p.lineTo(s * 0.58f, s * 0.64f); p.lineTo(s * 0.68f, s * 0.54f); p.lineTo(s * 0.8f, s * 0.72f)
                drawPath(p, tint, style = st)
                drawCircle(tint, radius = sw * 0.8f, center = Offset(s * 0.68f, s * 0.35f))
            }
            IconKind.ROTATE_L, IconKind.ROTATE_R -> {
                val flip = if (kind == IconKind.ROTATE_R) -1f else 1f
                fun x(v: Float) = if (flip > 0f) s * v else s * (1f - v)
                val p = Path()
                p.moveTo(x(0.30f), s * 0.34f)
                p.cubicTo(x(0.42f), s * 0.18f, x(0.74f), s * 0.18f, x(0.82f), s * 0.46f)
                p.cubicTo(x(0.88f), s * 0.72f, x(0.62f), s * 0.88f, x(0.40f), s * 0.80f)
                drawPath(p, tint, style = st)
                val a = Path()
                a.moveTo(x(0.14f), s * 0.20f); a.lineTo(x(0.30f), s * 0.34f); a.lineTo(x(0.16f), s * 0.46f)
                drawPath(a, tint, style = st)
            }
            IconKind.CROP -> {
                drawLine(tint, Offset(s * 0.30f, s * 0.12f), Offset(s * 0.30f, s * 0.70f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(s * 0.30f, s * 0.70f), Offset(s * 0.88f, s * 0.70f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(s * 0.12f, s * 0.30f), Offset(s * 0.70f, s * 0.30f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(s * 0.70f, s * 0.30f), Offset(s * 0.70f, s * 0.88f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            IconKind.PLUS -> {
                drawLine(tint, Offset(s * 0.5f, s * 0.2f), Offset(s * 0.5f, s * 0.8f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(s * 0.2f, s * 0.5f), Offset(s * 0.8f, s * 0.5f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            IconKind.COPY -> {
                drawRoundRect(tint, topLeft = Offset(s * 0.34f, s * 0.14f), size = Size(s * 0.50f, s * 0.56f), cornerRadius = CornerRadius(s * 0.08f), style = st)
                drawRoundRect(tint, topLeft = Offset(s * 0.16f, s * 0.30f), size = Size(s * 0.50f, s * 0.56f), cornerRadius = CornerRadius(s * 0.08f), style = st)
            }
            IconKind.PEN -> {
                val p = Path()
                p.moveTo(s * 0.12f, s * 0.70f)
                p.cubicTo(s * 0.26f, s * 0.30f, s * 0.38f, s * 0.30f, s * 0.40f, s * 0.54f)
                p.cubicTo(s * 0.42f, s * 0.74f, s * 0.56f, s * 0.66f, s * 0.66f, s * 0.46f)
                p.cubicTo(s * 0.72f, s * 0.34f, s * 0.78f, s * 0.40f, s * 0.88f, s * 0.50f)
                drawPath(p, tint, style = st)
                drawLine(tint, Offset(s * 0.14f, s * 0.86f), Offset(s * 0.86f, s * 0.86f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            IconKind.MARKUP -> {
                val p = Path()
                p.moveTo(s * 0.20f, s * 0.80f); p.lineTo(s * 0.24f, s * 0.60f); p.lineTo(s * 0.66f, s * 0.18f)
                p.lineTo(s * 0.82f, s * 0.34f); p.lineTo(s * 0.40f, s * 0.76f); p.close()
                drawPath(p, tint, style = st)
                drawLine(tint, Offset(s * 0.56f, s * 0.28f), Offset(s * 0.72f, s * 0.44f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            IconKind.TEXT -> {
                drawLine(tint, Offset(s * 0.20f, s * 0.24f), Offset(s * 0.80f, s * 0.24f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(s * 0.5f, s * 0.24f), Offset(s * 0.5f, s * 0.80f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(s * 0.38f, s * 0.80f), Offset(s * 0.62f, s * 0.80f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            IconKind.TRASH -> {
                drawLine(tint, Offset(s * 0.16f, s * 0.26f), Offset(s * 0.84f, s * 0.26f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(s * 0.38f, s * 0.26f), Offset(s * 0.38f, s * 0.16f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(s * 0.62f, s * 0.26f), Offset(s * 0.62f, s * 0.16f), strokeWidth = sw, cap = StrokeCap.Round)
                val p = Path()
                p.moveTo(s * 0.24f, s * 0.26f); p.lineTo(s * 0.30f, s * 0.84f); p.lineTo(s * 0.70f, s * 0.84f); p.lineTo(s * 0.76f, s * 0.26f)
                drawPath(p, tint, style = st)
            }
            IconKind.UNDO -> {
                val p = Path()
                p.moveTo(s * 0.34f, s * 0.22f); p.lineTo(s * 0.18f, s * 0.38f); p.lineTo(s * 0.34f, s * 0.54f)
                drawPath(p, tint, style = st)
                val q = Path()
                q.moveTo(s * 0.20f, s * 0.38f)
                q.lineTo(s * 0.58f, s * 0.38f)
                q.cubicTo(s * 0.84f, s * 0.38f, s * 0.84f, s * 0.78f, s * 0.58f, s * 0.78f)
                q.lineTo(s * 0.36f, s * 0.78f)
                drawPath(q, tint, style = st)
            }
            IconKind.SELECT -> {
                drawRoundRect(tint, topLeft = Offset(s * 0.16f, s * 0.16f), size = Size(s * 0.68f, s * 0.68f), cornerRadius = CornerRadius(s * 0.12f), style = st)
                drawRoundRect(tint, topLeft = Offset(s * 0.34f, s * 0.34f), size = Size(s * 0.32f, s * 0.32f), cornerRadius = CornerRadius(s * 0.05f))
            }
            IconKind.STAR -> {
                val p = Path()
                for (i in 0 until 10) {
                    val ang = Math.toRadians((-90.0 + i * 36.0))
                    val r = if (i % 2 == 0) s * 0.38f else s * 0.16f
                    val x = s * 0.5f + (r * Math.cos(ang)).toFloat()
                    val y = s * 0.54f + (r * Math.sin(ang)).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
                drawPath(p, tint, style = st)
            }
            IconKind.MORE -> {
                drawCircle(tint, radius = sw * 0.62f, center = Offset(s * 0.5f, s * 0.22f))
                drawCircle(tint, radius = sw * 0.62f, center = Offset(s * 0.5f, s * 0.5f))
                drawCircle(tint, radius = sw * 0.62f, center = Offset(s * 0.5f, s * 0.78f))
            }
            IconKind.FOLDER -> {
                val p = Path()
                p.moveTo(s * 0.16f, s * 0.30f); p.lineTo(s * 0.40f, s * 0.30f); p.lineTo(s * 0.48f, s * 0.40f)
                p.lineTo(s * 0.84f, s * 0.40f); p.lineTo(s * 0.84f, s * 0.76f); p.lineTo(s * 0.16f, s * 0.76f)
                p.close()
                drawPath(p, tint, style = st)
            }
        }
    }
}

// The tool pictures from the old screens, drawn through the shared painter.
@Composable
fun ToolGlyph(id: Int, tint: Color, size: Dp) {
    val painter = remember { GlyphPainter() }
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val col = tint.toArgb()
        drawIntoCanvas { cv -> painter.draw(cv.nativeCanvas, id, 0f, 0f, s, col) }
    }
}

@Composable
fun CookieBadge(size: Dp, bg: Color, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.size(size).background(bg, PolarShape(Ink.cfg.iconShape)), contentAlignment = Alignment.Center, content = content)
}

// Three friendly tones taken from the theme.
private fun toneBg(i: Int, c: InkColors): Color = when (((i % 3) + 3) % 3) {
    0 -> c.primaryContainer
    1 -> c.secondaryContainer
    else -> c.tertiaryContainer
}

private fun toneFg(i: Int, c: InkColors): Color = when (((i % 3) + 3) % 3) {
    0 -> c.onPrimaryContainer
    1 -> c.secondary
    else -> c.tertiary
}

// ---------- small pieces ----------

@Composable
fun Entrance(index: Int, content: @Composable () -> Unit) {
    val m = Ink.motion
    var shown by rememberSaveable { mutableStateOf(!m.animated) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (!shown) {
            delay(60L * index)
            shown = true
        }
    }
    val a by animateFloatAsState(if (shown) 1f else 0f, m.effects<Float>(), label = "enterFade")
    val y by animateFloatAsState(if (shown) 0f else 1f, m.spatial<Float>(), label = "enterMove")
    Box(
        Modifier.graphicsLayer {
            alpha = a.coerceIn(0f, 1f)
            translationY = y * 48f
        }
    ) { content() }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    InkText(
        text, modifier = modifier.padding(horizontal = 22.dp),
        size = 24, weight = FontWeight.Bold
    )
}

private fun dateLine(): String {
    val loc = if (tr("a", "b") == "a") Locale.ENGLISH else Locale("ru")
    return SimpleDateFormat("EEEE, d MMMM", loc).format(Date()).replaceFirstChar { it.uppercase() }
}

private fun greeting(): String {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        h < 5 -> tr("Good night", "Доброй ночи")
        h < 12 -> tr("Good morning", "Доброе утро")
        h < 18 -> tr("Good afternoon", "Добрый день")
        else -> tr("Good evening", "Добрый вечер")
    }
}



@Composable
private fun HomeHeader(a: HomeActions) {
    val c = Ink.colors
    Row(
        Modifier.fillMaxWidth().padding(start = 22.dp, end = 18.dp, top = 18.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            InkWordmark(34)
            Spacer(Modifier.height(6.dp))
            InkText(greeting(), Modifier.padding(start = 2.dp), size = 16, weight = FontWeight.Medium, color = c.text, maxLines = 1)
            InkText(dateLine(), Modifier.padding(start = 2.dp), size = 13, color = c.subtle, maxLines = 1)
        }
    }
}

@Composable
private fun SearchPill(query: String, onChange: (String) -> Unit) {
    val c = Ink.colors
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(50))
            .background(c.surface3)
            .border(1.dp, c.outline.copy(alpha = 0.35f), RoundedCornerShape(50))
            .padding(start = 20.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        InkIcon(IconKind.SEARCH, c.subtle, Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                InkText(tr("Search tools, scans and settings", "Поиск: инструменты, сканы, настройки"), size = 16, color = c.subtle, maxLines = 1)
            }
            BasicTextField(
                value = query,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = c.text, fontSize = 16.sp, fontFamily = InkFonts.family(Ink.cfg.font)),
                cursorBrush = SolidColor(c.primary),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotEmpty()) {
            Box(
                Modifier
                    .size(48.dp)
                    .inkClick(onClick = { onChange("") })
                    .semantics { contentDescription = tr("Clear", "Очистить") },
                contentAlignment = Alignment.Center
            ) {
                InkIcon(IconKind.CLOSE, c.subtle, Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun Hero(onScan: () -> Unit) {
    val c = Ink.colors
    val sh = Ink.shapes
    val m = Ink.motion
    val bob: State<Float>? = if (m.mode == MotionMode.FULL) {
        rememberInfiniteTransition(label = "bob").animateFloat(
            initialValue = 0f,
            targetValue = -6f,
            animationSpec = infiniteRepeatable(tween(2300, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "bobY"
        )
    } else null
    Box(
        Modifier
            .padding(horizontal = 18.dp)
            .fillMaxWidth()
            .heightIn(min = 170.dp)
            .clip(sh.hero)
            .background(c.primaryContainer)
    ) {
        InkWaveBackdrop(Modifier.matchParentSize(), single = true)
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    InkText(tr("Ready to scan?", "Готовы сканировать?"), size = 28, weight = FontWeight.Bold, color = c.onPrimaryContainer)
                    Spacer(Modifier.height(4.dp))
                    InkText(tr("Point, hold steady, done.", "Наведите, держите ровно, готово."), size = 14, color = c.onPrimaryContainer.copy(alpha = 0.85f))
                }
                Spacer(Modifier.width(12.dp))
                val heroSpin: State<Float>? = if (m.mode == MotionMode.FULL) {
                    rememberInfiniteTransition(label = "heroSpin").animateFloat(
                        initialValue = 0f, targetValue = 360f,
                        animationSpec = infiniteRepeatable(tween(20000, easing = LinearEasing), RepeatMode.Restart), label = "heroSpinZ"
                    )
                } else null
                Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.matchParentSize().graphicsLayer { rotationZ = heroSpin?.value ?: 0f }.background(c.primary.copy(alpha = 0.22f), PolarShape(Ink.cfg.iconShape)))
                    InkIcon(IconKind.SCAN, c.onPrimaryContainer, Modifier.size(40.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            InkExtendedFab(
                text = tr("Scan document", "Сканировать"),
                icon = IconKind.SCAN,
                onClick = onScan,
                modifier = Modifier.graphicsLayer { translationY = (bob?.value ?: 0f) * density }
            )
        }
    }
}

private class QuickItem(val title: String, val glyph: Int, val scan: Boolean, val onClick: () -> Unit)

// Search also finds settings pages.
private class SettingsHit(val en: String, val ru: String, val kw: String, val icon: IconKind, val go: (Context) -> Unit)

private val SETTINGS_HITS: List<SettingsHit> = listOf(
    SettingsHit("Make it yours", "Сделайте своим", "theme mode dark light colors color palette font shapes motion look style", IconKind.PALETTE) { ctx ->
        ctx.startActivity(Intent(ctx, ThemeStudioActivity::class.java))
    },
    SettingsHit("App Lock", "Блокировка приложения", "lock pin fingerprint security password protect", IconKind.LOCK) { ctx ->
        ctx.startActivity(Intent(ctx, AppLockSettingsActivity::class.java))
    },
    SettingsHit("Backup and Restore", "Резервное копирование", "backup restore cloud recover save", IconKind.CLOUD) { ctx ->
        ctx.startActivity(Intent(ctx, BackupRestoreActivity::class.java))
    },
    SettingsHit("Notifications", "Уведомления", "notifications alerts sound", IconKind.BELL) { ctx ->
        ctx.startActivity(Intent(ctx, NotificationSettingsActivity::class.java))
    },
    SettingsHit("Settings", "Настройки", "settings scanner printer print privacy about documents storage language english russian accessibility text size font contrast", IconKind.INFO) { ctx ->
        ctx.startActivity(Intent(ctx, SettingsActivity::class.java))
    }
)

@Composable
private fun SettingsHitRow(h: SettingsHit, onClick: () -> Unit) {
    val c = Ink.colors
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 5.dp)
            .inkClick(onClick = onClick)
            .semantics { contentDescription = tr(h.en, h.ru) }
            .clip(Ink.shapes.card)
            .background(c.surface2)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CookieBadge(42.dp, c.primaryContainer) { InkIcon(h.icon, c.onPrimaryContainer, Modifier.size(22.dp)) }
        Spacer(Modifier.width(14.dp))
        InkText(tr(h.en, h.ru), size = 16, weight = FontWeight.Bold)
    }
}

@Composable
private fun ScanHitRow(h: ScanHit, onClick: () -> Unit) {
    val c = Ink.colors
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 5.dp)
            .inkClick(onClick = onClick)
            .semantics { contentDescription = h.name }
            .clip(Ink.shapes.card)
            .background(c.surface2)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CookieBadge(42.dp, c.primaryContainer) { InkIcon(IconKind.LIBRARY, c.onPrimaryContainer, Modifier.size(22.dp)) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            InkText(h.name, size = 16, weight = FontWeight.Bold, maxLines = 1)
            InkText(if (h.snippet.isNotEmpty()) h.snippet else h.pages.toString() + tr(" pages", " стр."), size = 13, color = c.subtle, maxLines = 2)
        }
        InkIcon(IconKind.CHEVRON, c.subtle, Modifier.size(20.dp))
    }
}

@Composable
private fun QuickCard(item: QuickItem, index: Int) {
    val c = Ink.colors
    val sh = Ink.shapes
    val shape: Shape = if (index % 2 == 0) sh.card else sh.cardAlt
    Column(
        Modifier
            .width(116.dp)
            .height(136.dp)
            .inkClick(onClick = item.onClick)
            .semantics { contentDescription = item.title }
            .clip(shape)
            .background(c.surface2)
            .padding(14.dp),
        horizontalAlignment = Alignment.Start
    ) {
        CookieBadge(48.dp, toneBg(index, c)) {
            if (item.scan) InkIcon(IconKind.SCAN, toneFg(index, c), Modifier.size(28.dp))
            else ToolGlyph(item.glyph, toneFg(index, c), 30.dp)
        }
        Spacer(Modifier.weight(1f))
        InkText(item.title, size = 14, weight = FontWeight.Bold, maxLines = 2)
    }
}

@Composable
private fun RecentCard(doc: RecentDoc, onClick: () -> Unit) {
    val c = Ink.colors
    val sh = Ink.shapes
    Column(
        Modifier
            .width(120.dp)
            .inkClick(onClick = onClick)
            .semantics { contentDescription = doc.name }
    ) {
        Box(
            Modifier.fillMaxWidth().height(146.dp).clip(sh.large).background(c.surface3),
            contentAlignment = Alignment.Center
        ) {
            val t = doc.thumb
            if (t != null) {
                Image(bitmap = t, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                CookieBadge(48.dp, c.primaryContainer) { ToolGlyph(8, c.onPrimaryContainer, 28.dp) }
            }
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(c.bg.copy(alpha = 0.72f))
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                InkText(doc.pages.toString() + tr(" p.", " стр."), size = 11, weight = FontWeight.Medium)
            }
        }
        Spacer(Modifier.height(8.dp))
        InkText(doc.name, size = 13, weight = FontWeight.Medium, maxLines = 2)
    }
}

@Composable
private fun EmptyWorkspace(onScan: () -> Unit) {
    val c = Ink.colors
    val sh = Ink.shapes
    val m = Ink.motion
    val sway: State<Float>? = if (m.mode == MotionMode.FULL) {
        rememberInfiniteTransition(label = "sway").animateFloat(
            initialValue = -2f,
            targetValue = 2f,
            animationSpec = infiniteRepeatable(tween(3200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "swayR"
        )
    } else null
    Column(
        Modifier
            .padding(horizontal = 18.dp)
            .fillMaxWidth()
            .clip(sh.cardAlt)
            .background(c.surface2)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.height(110.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val rots = floatArrayOf(-10f, 0f, 10f)
            val cols = listOf(c.tertiaryContainer, c.secondaryContainer, c.primaryContainer)
            for (i in 0..2) {
                Box(
                    Modifier
                        .size(width = 70.dp, height = 90.dp)
                        .graphicsLayer { rotationZ = rots[i] + (sway?.value ?: 0f) * (i - 1) }
                        .clip(RoundedCornerShape(16.dp))
                        .background(cols[i])
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        InkText(tr("Your workspace is empty", "Здесь пока пусто"), size = 20, weight = FontWeight.Medium, align = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        InkText(
            tr("Scan your first document and InkWave keeps everything organized for you.", "Отсканируйте первый документ, и InkWave всё аккуратно сохранит."),
            size = 14, color = c.subtle, align = TextAlign.Center
        )
    }
}

private fun sectionHue(id: Int): Float {
    return when (SECTIONS.indexOfFirst { it.third.contains(id) }) {
        0 -> 40f
        1 -> 150f
        2 -> 215f
        3 -> 330f
        5 -> 190f
        else -> 270f
    }
}

// Each section has its own soft colour, so the boxes are clearly visible in light, dark and OLED mode.
@Composable
private fun ToolTile(tool: Tool, onClick: () -> Unit, modifier: Modifier) {
    val c = Ink.colors
    val compact = Ink.cfg.compact
    val t = inkTints(sectionHue(tool.id), c.dark)
    Column(
        modifier
            .inkClick(onClick = onClick)
            .semantics { contentDescription = tr(tool.en, tool.ru) }
            .clip(RoundedCornerShape(28.dp))
            .background(t.tile)
            .padding(horizontal = 8.dp, vertical = if (compact) 8.dp else 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CookieBadge(if (compact) 40.dp else 50.dp, t.badge) {
            val gs = if (compact) 24.dp else 29.dp
            if (tool.id == 17) InkIcon(IconKind.CROP, t.fg, Modifier.size(gs))
            else if (tool.id == 18) InkIcon(IconKind.COPY, t.fg, Modifier.size(gs))
            else ToolGlyph(tool.id, t.fg, gs)
        }
        Spacer(Modifier.height(if (compact) 6.dp else 10.dp))
        InkText(tr(tool.en, tool.ru), size = 14, weight = FontWeight.Bold, color = t.fg, align = TextAlign.Center, maxLines = 2)
    }
}

// Chips that wrap onto a second row, so none is cut off and nothing needs sliding.
@Composable
private fun ChipFlow(modifier: Modifier = Modifier, gap: Dp = 8.dp, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content = content, modifier = modifier) { measurables, constraints ->
        val g = gap.roundToPx()
        val placed = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val pos = ArrayList<IntArray>()
        var x = 0
        var y = 0
        var rowH = 0
        for (p in placed) {
            if (x > 0 && x + p.width > constraints.maxWidth) {
                x = 0
                y += rowH + g
                rowH = 0
            }
            pos.add(intArrayOf(x, y))
            x += p.width + g
            rowH = maxOf(rowH, p.height)
        }
        val h = if (placed.isEmpty()) 0 else y + rowH
        layout(constraints.maxWidth, h) {
            for (i in placed.indices) placed[i].placeRelative(pos[i][0], pos[i][1])
        }
    }
}

// Filter chip: the chosen one is a rich full pill, the others are soft shapes with a thin outline. No tick mark.
@Composable
private fun HomeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = Ink.colors
    val m = Ink.motion
    val bg by androidx.compose.animation.animateColorAsState(if (selected) c.primary else c.surface3, m.soft<Color>(220), label = "homeChip")
    val pct by androidx.compose.animation.core.animateFloatAsState(if (selected) 50f else 30f, m.fastSpatial<Float>(), label = "homeChipShape")
    val shape = RoundedCornerShape(percent = pct.toInt().coerceIn(0, 50))
    Box(
        Modifier
            .inkClick(onClick = onClick)
            .semantics(mergeDescendants = true) { semSelected = selected }
            .height(44.dp)
            .widthIn(min = 60.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, if (selected) Color.Transparent else c.outline.copy(alpha = 0.55f), shape)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        InkText(label, size = 14, weight = if (selected) FontWeight.Bold else FontWeight.Medium, color = if (selected) c.onPrimary else c.text, maxLines = 1)
    }
}

private fun LazyListScope.toolRows(list: List<Tool>, onTool: (Int) -> Unit) {
    items(list.chunked(3)) { row ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 13.dp)) {
            row.forEachIndexed { ci, t ->
                ToolTile(t, { onTool(t.id) }, Modifier.weight(1f).fillMaxHeight().padding(5.dp).expEnter(ci))
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f).padding(5.dp)) }
        }
    }
}

// ---------- the screen ----------

@Composable
fun InkHome(a: HomeActions, refresh: Int) {
    val c = Ink.colors
    val ctx = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var sec by rememberSaveable { mutableStateOf(-1) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // The old recent list stays while the new one loads, so the page does not jump back to the top.
    var dataState by remember { mutableStateOf(RecentData(emptyList(), 0)) }
    androidx.compose.runtime.LaunchedEffect(refresh) {
        dataState = withContext(Dispatchers.IO) { loadRecents(ctx, 12) }
    }
    val data = dataState
    // Reads the text of scans that have none yet, one at a time, while Home is open.
    var reading by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    androidx.compose.runtime.LaunchedEffect(refresh) {
        val job = this.coroutineContext[kotlinx.coroutines.Job]!!
        withContext(Dispatchers.Default) {
            if (!IndexPrefs.enabled(ctx)) { reading = null; return@withContext }
            val todo = ScanIndexer.pending(ScanImg.scansDir(ctx))
            for ((i, d) in todo.withIndex()) {
                if (!job.isActive) break
                reading = Pair(i + 1, todo.size)
                ScanIndexer.index(ctx, d) { !job.isActive }
            }
            reading = null
        }
    }
    val hits by produceState(emptyList<ScanHit>(), query, reading == null) {
        val qq = query.trim()
        if (qq.isEmpty()) { value = emptyList() } else {
            delay(200)
            value = withContext(Dispatchers.IO) { ScanSearch.search(ScanImg.scansDir(ctx), qq) }
        }
    }
    var recentIds by remember(refresh) { mutableStateOf(RecentTools.load(ctx)) }
    val openTool: (Int) -> Unit = { id -> RecentTools.record(ctx, id); a.tool(id) }
    val quick = listOf(
        QuickItem(tr("Photos to PDF", "Фото в PDF"), 4, false) { openTool(4) },
        QuickItem(tr("Compress", "Сжать"), 6, false) { openTool(6) },
        QuickItem(tr("Protect", "Защитить"), 9, false) { openTool(9) },
        QuickItem(tr("Merge", "Объединить"), 0, false) { openTool(0) },
        QuickItem(tr("Sign", "Подписать"), 11, false) { openTool(11) }
    )
    // Position of the "All tools" title in the list below: 2 fixed rows, the optional reading row, then 12 rows.
    val toolsIndex = 14 + (if (reading != null) 1 else 0) + (if (recentIds.isNotEmpty()) 1 else 0)
    val searching = query.trim().isNotEmpty()
    val onTools by androidx.compose.runtime.remember {
        androidx.compose.runtime.derivedStateOf { listState.firstVisibleItemIndex >= toolsIndex - 3 }
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val keyboardUp = WindowInsets.ime.getBottom(density) > 0
    Box(Modifier.fillMaxSize().background(c.bg)) {
        LazyColumn(
            Modifier.fillMaxSize().systemBarsPadding(),
            state = listState,
            contentPadding = PaddingValues(bottom = 110.dp)
        ) {
            item { Entrance(0) { HomeHeader(a) } }
            item { Entrance(1) { SearchPill(query) { query = it } } }
            val rd = reading
            if (rd != null) {
                item {
                    Box(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                        ScPill(tr("Reading scanned text for search ", "Читаю текст сканов для поиска ") + rd.first + " / " + rd.second, leading = IconKind.SEARCH)
                    }
                }
            }
            val q = query.trim().lowercase()
            if (q.isNotEmpty()) {
                val found = TOOLS.filter { (it.id != 24 || CloudDav.available) && (it.id != 28 || PackFetch.available) && (it.en.lowercase().contains(q) || it.ru.lowercase().contains(q)) }
                val foundSettings = SETTINGS_HITS.filter { h -> (h.en + " " + h.kw).lowercase().contains(q) || h.ru.lowercase().contains(q) }
                item { Spacer(Modifier.height(14.dp)) }
                if (found.isEmpty() && foundSettings.isEmpty() && hits.isEmpty()) {
                    item {
                        InkText(tr("Nothing found", "Ничего не найдено"), modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp), size = 14, color = c.subtle)
                    }
                } else {
                    if (hits.isNotEmpty()) {
                        item { SectionTitle(tr("Your scans", "Ваши сканы")) }
                        item { Spacer(Modifier.height(6.dp)) }
                        items(hits.take(20), key = { "hit_" + it.id }) { h -> ScanHitRow(h) { openScanPdf(ctx, h.id) } }
                        item { Spacer(Modifier.height(12.dp)) }
                    }
                    if (found.isNotEmpty()) toolRows(found) { openTool(it) }
                    if (foundSettings.isNotEmpty()) {
                        item { Spacer(Modifier.height(12.dp)) }
                        item { SectionTitle(tr("Settings", "Настройки")) }
                        item { Spacer(Modifier.height(6.dp)) }
                        items(foundSettings) { h -> SettingsHitRow(h) { h.go(ctx) } }
                    }
                }
            } else {
                item { Spacer(Modifier.height(18.dp)) }
                item { Entrance(2) { Hero { a.scan() } } }
                item { Spacer(Modifier.height(22.dp)) }
                item { Entrance(3) { SectionTitle(tr("Quick actions", "Быстрые действия")) } }
                item { Spacer(Modifier.height(10.dp)) }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(quick.size) { i -> QuickCard(quick[i], i) }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
                if (recentIds.isNotEmpty()) {
                    item {
                        Column {
                            SectionTitle(tr("Recently used tools", "Недавние инструменты"))
                            Spacer(Modifier.height(10.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(recentIds) { id ->
                                    val t = TOOLS[id]
                                    HomeChip(tr(t.en, t.ru), false, { openTool(id) })
                                }
                            }
                            Spacer(Modifier.height(24.dp))
                        }
                    }
                }
                item {
                    SectionTitle(
                        if (data.total > 0) tr("Recent documents", "Недавние документы") + "  " + data.total
                        else tr("Recent documents", "Недавние документы")
                    )
                }
                item { Spacer(Modifier.height(10.dp)) }
                if (data.docs.isEmpty()) {
                    item { EmptyWorkspace { a.scan() } }
                } else {
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(data.docs) { d -> RecentCard(d) { openScanPdf(ctx, d.id) } }
                        }
                    }
                }
                item { Spacer(Modifier.height(34.dp)) }
                item { SectionTitle(tr("All tools", "Все инструменты")) }
                item { Spacer(Modifier.height(12.dp)) }
                item {
                    ChipFlow(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
                        HomeChip(tr("All", "Все"), sec == -1, { sec = -1 })
                        for (i in SECTIONS.indices) {
                            HomeChip(tr(SECTION_CHIPS[i].first, SECTION_CHIPS[i].second), sec == i, { sec = i })
                        }
                    }
                }
                for (si in SECTIONS.indices) {
                    if (sec != -1 && sec != si) continue
                    val s = SECTIONS[si]
                    if (sec == -1) item {
                        InkText(tr(s.first, s.second), modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 20.dp, bottom = 6.dp), size = 18, weight = FontWeight.Bold, color = c.text)
                    } else item { Spacer(Modifier.height(10.dp)) }
                    toolRows(s.third.map { TOOLS[it] }) { openTool(it) }
                }
            }
        }
        if (!keyboardUp) {
            InkBottomBar(
                selected = if (!searching && onTools) HomeTab.TOOLS else HomeTab.HOME,
                onHome = { query = ""; scope.launch { listState.animateScrollToItem(0) } },
                onDocs = { a.library() },
                onScan = { a.scan() },
                onTools = { query = ""; sec = -1; scope.launch { listState.animateScrollToItem(toolsIndex) } },
                onSettings = { a.settings() },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}
