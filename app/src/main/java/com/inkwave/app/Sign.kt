package com.inkwave.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.LruCache
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.compose.ui.graphics.Color as CColor

class SigPlace(var file: File, var cx: Float, var cy: Float, var w: Float, var rot: Float)

object SigKit {
    private val cache = LruCache<String, Bitmap>(8)

    fun dir(c: Context): File {
        val d = File(c.filesDir, "signatures")
        d.mkdirs()
        return d
    }

    fun list(c: Context): List<File> {
        val all = dir(c).listFiles() ?: return emptyList()
        return all.filter { it.name.endsWith(".png") }.sortedByDescending { it.lastModified() }
    }

    fun cleanName(s: String): String = s.replace(Regex("\\s+"), " ").trim().take(40)

    private fun side(f: File): File = File(f.parentFile, f.nameWithoutExtension + ".txt")

    fun nameOf(f: File, index: Int): String {
        val n = try { if (side(f).exists()) cleanName(side(f).readText()) else "" } catch (e: Exception) { "" }
        return if (n.isNotEmpty()) n else tr("Signature ", "Подпись ") + index
    }

    fun rename(f: File, name: String) {
        val n = cleanName(name)
        try { if (n.isEmpty()) side(f).delete() else side(f).writeText(n) } catch (e: Exception) { }
    }

    fun remove(f: File) {
        f.delete()
        side(f).delete()
    }

    fun bitmap(f: File): Bitmap? {
        val k = f.absolutePath + "|" + f.lastModified()
        val c = cache.get(k)
        if (c != null) return c
        val b = SafeBitmap.decode(f.absolutePath)
        if (b != null) cache.put(k, b)
        return b
    }

    fun draw(c: Canvas, sp: SigPlace, w: Float, h: Float) {
        val b = bitmap(sp.file) ?: return
        val dw = w * sp.w
        val dh = dw * b.height / b.width
        val pnt = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        c.save()
        c.translate(sp.cx * w, sp.cy * h)
        c.rotate(sp.rot)
        c.drawBitmap(b, null, RectF(-dw / 2f, -dh / 2f, dw / 2f, dh / 2f), pnt)
        c.restore()
    }

    private fun chipView(act: Activity, text: String, f: () -> Unit): TextView {
        val d = act.resources.displayMetrics.density
        val t = TextView(act)
        t.text = text
        t.setTextColor(nativeInkPalette(act).onPrimary)
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        t.gravity = Gravity.CENTER
        t.setPadding((14 * d).toInt(), 0, (14 * d).toInt(), 0)
        val g = GradientDrawable()
        g.setColor(nativeInkPalette(act).primary)
        g.cornerRadius = 22 * d
        t.background = g
        t.setOnClickListener { f() }
        TouchPad.expand(t, 6)
        return t
    }

    fun newDialog(act: Activity, done: (File) -> Unit) {
        val d = act.resources.displayMetrics.density
        val pad = SignaturePad(act)
        val box = LinearLayout(act)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding((18 * d).toInt(), (10 * d).toInt(), (18 * d).toInt(), 0)
        val hint = TextView(act)
        hint.text = tr("Sign with your finger inside the box.", "Распишись пальцем внутри рамки.")
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        hint.setTextColor(nativeInkPalette(act).subtle)
        hint.setPadding(0, 0, 0, (8 * d).toInt())
        box.addView(hint, LinearLayout.LayoutParams(MATCH, WRAP))
        box.addView(pad, LinearLayout.LayoutParams(MATCH, (190 * d).toInt()))
        val row = LinearLayout(act)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER
        val items = ArrayList<TextView>()
        items.add(chipView(act, tr("Blue", "Синий")) { pad.ink = Color.rgb(20, 40, 130) })
        items.add(chipView(act, tr("Black", "Чёрный")) { pad.ink = Color.rgb(20, 20, 24) })
        items.add(chipView(act, tr("Undo", "Отмена")) { pad.undo() })
        items.add(chipView(act, tr("Clear", "Стереть")) { pad.clear() })
        for (t in items) {
            val lp = LinearLayout.LayoutParams(0, (38 * d).toInt(), 1f)
            lp.setMargins((3 * d).toInt(), (10 * d).toInt(), (3 * d).toInt(), 0)
            row.addView(t, lp)
        }
        box.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
        val nd = InkDlg.builder(act)
            .setTitle(tr("New signature", "Новая подпись"))
            .setView(box)
            .setPositiveButton(tr("Save", "Сохранить")) { _, _ ->
                val b = pad.toBitmap()
                if (b == null) {
                    Toast.makeText(act, tr("Please sign first", "Сначала распишись"), Toast.LENGTH_LONG).show()
                } else {
                    val f = File(dir(act), "sig_" + System.currentTimeMillis() + ".png")
                    FileOutputStream(f).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    done(f)
                }
            }
            .setNegativeButton(tr("Cancel", "Отмена"), null)
        InkDlg.show(nd, act)
    }

    fun pick(act: Activity, onPick: (File) -> Unit) {
        val files = list(act)
        if (files.isEmpty()) {
            newDialog(act, onPick)
            return
        }
        val d = act.resources.displayMetrics.density
        val box = LinearLayout(act)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding((16 * d).toInt(), (8 * d).toInt(), (16 * d).toInt(), (8 * d).toInt())
        var dlg: AlertDialog? = null
        val nb = chipView(act, tr("+ New signature", "+ Новая подпись")) {
            dlg?.dismiss()
            newDialog(act, onPick)
        }
        box.addView(nb, LinearLayout.LayoutParams(MATCH, (44 * d).toInt()))
        for (f in files) {
            val row = LinearLayout(act)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            val iv = ImageView(act)
            iv.scaleType = ImageView.ScaleType.FIT_CENTER
            iv.setBackgroundColor(Color.rgb(250, 248, 240))
            iv.setPadding((6 * d).toInt(), (4 * d).toInt(), (6 * d).toInt(), (4 * d).toInt())
            val bm = bitmap(f)
            if (bm != null) iv.setImageBitmap(bm)
            iv.setOnClickListener {
                dlg?.dismiss()
                onPick(f)
            }
            row.addView(iv, LinearLayout.LayoutParams(0, (64 * d).toInt(), 1f))
            val x = TextView(act)
            x.text = "✕"
            x.setTextColor(nativeInkPalette(act).text)
            x.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            x.gravity = Gravity.CENTER
            x.contentDescription = tr("Delete signature", "Удалить подпись")
            x.setOnClickListener {
                val b = InkDlg.builder(act)
                b.setTitle(tr("Delete this signature?", "Удалить эту подпись?"))
                b.setMessage(tr("It will be removed from your saved signatures. This cannot be undone.", "Она будет удалена из сохранённых подписей. Это нельзя отменить."))
                b.setPositiveButton(tr("Delete", "Удалить")) { _, _ ->
                    remove(f)
                    dlg?.dismiss()
                    pick(act, onPick)
                }
                b.setNegativeButton(tr("Keep", "Оставить"), null)
                InkDlg.show(b, act)
            }
            row.addView(x, LinearLayout.LayoutParams((44 * d).toInt(), (44 * d).toInt()))
            val lp = LinearLayout.LayoutParams(MATCH, WRAP)
            lp.topMargin = (10 * d).toInt()
            box.addView(row, lp)
        }
        val sv = ScrollView(act)
        sv.addView(box)
        val b = InkDlg.builder(act)
            .setTitle(tr("Choose a signature", "Выбери подпись"))
            .setView(sv)
            .setNegativeButton(tr("Close", "Закрыть"), null)
            .create()
        dlg = b
        b.show()
        InkDlg.style(b, act)
    }
}

class SignaturePad(context: Context) : View(context) {
    var ink = Color.rgb(20, 40, 130)
    private val strokes = ArrayList<ArrayList<FloatArray>>()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val seg = android.graphics.Path()
    private val dp = resources.displayMetrics.density
    private var lastX = 0f
    private var lastY = 0f
    private var lastT = 0L
    private var lastW = 3f

    init {
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
    }

    fun clear() {
        strokes.clear()
        invalidate()
    }

    fun undo() {
        if (strokes.isNotEmpty()) strokes.removeAt(strokes.size - 1)
        invalidate()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val s = ArrayList<FloatArray>()
                lastW = 3.4f * dp
                s.add(floatArrayOf(e.x, e.y, lastW, (ink and 0xFFFFFF).toFloat()))
                strokes.add(s)
                lastX = e.x
                lastY = e.y
                lastT = e.eventTime
            }
            MotionEvent.ACTION_MOVE -> {
                if (strokes.isNotEmpty()) {
                    val dt = max(1L, e.eventTime - lastT).toFloat()
                    val speed = hypot(e.x - lastX, e.y - lastY) / dt
                    val target = (4.4f - speed * 1.5f).coerceIn(1.6f, 4.4f) * dp
                    lastW = lastW * 0.7f + target * 0.3f
                    strokes[strokes.size - 1].add(floatArrayOf(e.x, e.y, lastW, (ink and 0xFFFFFF).toFloat()))
                    lastX = e.x
                    lastY = e.y
                    lastT = e.eventTime
                    invalidate()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> invalidate()
        }
        return true
    }

    private fun paintStrokes(c: Canvas, ox: Float, oy: Float) {
        p.style = Paint.Style.STROKE
        for (s in strokes) {
            if (s.size == 1) {
                p.style = Paint.Style.FILL
                p.color = (255 shl 24) or s[0][3].toInt()
                c.drawCircle(s[0][0] - ox, s[0][1] - oy, s[0][2] / 2f, p)
                p.style = Paint.Style.STROKE
            } else {
                // Smooth curve through the midpoints of the touch points, with the width of each point.
                p.color = (255 shl 24) or s[0][3].toInt()
                var px = s[0][0] - ox
                var py = s[0][1] - oy
                for (i in 1 until s.size) {
                    val cx = s[i][0] - ox
                    val cy = s[i][1] - oy
                    val last = i == s.size - 1
                    val ex = if (last) cx else (cx + s[i + 1][0] - ox) / 2f
                    val ey = if (last) cy else (cy + s[i + 1][1] - oy) / 2f
                    p.strokeWidth = s[i][2]
                    seg.reset()
                    seg.moveTo(px, py)
                    if (last) seg.lineTo(ex, ey) else seg.quadTo(cx, cy, ex, ey)
                    c.drawPath(seg, p)
                    px = ex
                    py = ey
                }
            }
        }
    }

    override fun onDraw(c: Canvas) {
        p.style = Paint.Style.FILL
        p.color = Color.rgb(250, 248, 240)
        c.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), 14f * dp, 14f * dp, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.5f * dp
        p.color = Color.rgb(205, 200, 190)
        c.drawLine(18f * dp, height * 0.72f, width - 18f * dp, height * 0.72f, p)
        paintStrokes(c, 0f, 0f)
    }

    fun toBitmap(): Bitmap? {
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var any = false
        for (s in strokes) {
            for (pt in s) {
                any = true
                minX = min(minX, pt[0])
                minY = min(minY, pt[1])
                maxX = max(maxX, pt[0])
                maxY = max(maxY, pt[1])
            }
        }
        if (!any) return null
        val pad = 8f * dp
        val x0 = minX - pad
        val y0 = minY - pad
        // Saved at 3 times the drawn size so the signature stays sharp when it is enlarged on a page.
        val k = 3f
        val bw = max(8, ((maxX - minX + 2f * pad) * k).toInt())
        val bh = max(8, ((maxY - minY + 2f * pad) * k).toInt())
        val out = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        cv.scale(k, k)
        paintStrokes(cv, x0, y0)
        return out
    }
}

class SigPlaceView(context: Context) : View(context) {
    var page: Bitmap? = null
        set(v) {
            field = v
            invalidate()
        }
    var sig: Bitmap? = null
        set(v) {
            field = v
            invalidate()
        }
    var cx = 0.5f
    var cy = 0.78f
    var sw = 0.35f
    var rot = 0f
    var frame = AQUA
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dst = RectF()
    private val dp = resources.displayMetrics.density

    private fun fit() {
        val b = page ?: return
        val pad = 14f * dp
        val s = min((width - 2f * pad) / b.width, (height - 2f * pad) / b.height)
        val dw = b.width * s
        val dh = b.height * s
        val l = (width - dw) / 2f
        val t = (height - dh) / 2f
        dst.set(l, t, l + dw, t + dh)
    }

    override fun onDraw(c: Canvas) {
        val b = page ?: return
        fit()
        c.drawBitmap(b, null, dst, p)
        val s = sig ?: return
        val dw = dst.width() * sw
        val dh = dw * s.height / s.width
        c.save()
        c.translate(dst.left + cx * dst.width(), dst.top + cy * dst.height())
        c.rotate(rot)
        val r = RectF(-dw / 2f, -dh / 2f, dw / 2f, dh / 2f)
        c.drawBitmap(s, null, r, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.5f * dp
        p.color = frame
        c.drawRect(r, p)
        p.style = Paint.Style.FILL
        c.restore()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN || e.actionMasked == MotionEvent.ACTION_MOVE) {
            fit()
            if (dst.width() > 0f && dst.height() > 0f) {
                cx = ((e.x - dst.left) / dst.width()).coerceIn(0f, 1f)
                cy = ((e.y - dst.top) / dst.height()).coerceIn(0f, 1f)
                invalidate()
            }
            return true
        }
        return super.onTouchEvent(e)
    }
}

// Big rounded button shared by the Sign and Markup screens (InkWave style, follows the theme).
@Composable
internal fun SgBigButton(text: String, modifier: Modifier = Modifier, primary: Boolean = false, onClick: () -> Unit) {
    val bg = if (primary) Ink.colors.primary else Ink.colors.secondaryContainer
    val fg = if (primary) Ink.colors.onPrimary else Ink.colors.text
    Box(
        modifier
            .height(56.dp)
            .scTap(onClick = onClick)
            .clip(Ink.shapes.button)
            .background(bg),
        contentAlignment = Alignment.Center
    ) { InkText(text, size = 16, weight = FontWeight.Bold, color = fg, maxLines = 1) }
}

class SignPlaceActivity : ComponentActivity() {
    override fun onDestroy() {
        super.onDestroy()
        // The page picture was only a hand over from the previous screen.
        if (isFinishing) {
            val pg = intent.getStringExtra("page")
            if (pg != null && File(pg).parentFile?.absolutePath == cacheDir.absolutePath) TempFiles.delete(File(pg))
        }
    }
    private var placeView: SigPlaceView? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val pagePath = intent.getStringExtra("page") ?: ""
        val sigPath = intent.getStringExtra("sig") ?: ""
        val pageBmp = SafeBitmap.decode(pagePath)
        val sigBmp = SigKit.bitmap(File(sigPath))
        if (pageBmp == null || sigBmp == null) {
            finish()
            return
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        val act = this
        setContent {
            InkWaveTheme(ThemeStore.load(act)) {
                InkSystemBars()
                PlaceScreen(pageBmp, sigBmp)
            }
        }
    }

    private fun applyResult() {
        val v = placeView
        val i = intent
        i.putExtra("cx", v?.cx ?: 0.5f)
        i.putExtra("cy", v?.cy ?: 0.78f)
        i.putExtra("w", v?.sw ?: 0.35f)
        i.putExtra("rot", v?.rot ?: 0f)
        setResult(RESULT_OK, i)
        finish()
    }

    @Composable
    private fun PlaceScreen(pageBmp: Bitmap, sigBmp: Bitmap) {
        val c = Ink.colors
        var sizeV by remember { mutableFloatStateOf(35f) }
        var rotV by remember { mutableFloatStateOf(0f) }
        val frame = c.primary.toArgb()
        Column(
            Modifier
                .fillMaxSize()
                .background(c.bg)
                .systemBarsPadding()
        ) {
            ScTopBar(tr("Signature", "Подпись")) { finish() }
            InkText(
                tr("Drag the signature to the right place", "Перетащи подпись на нужное место"),
                Modifier.padding(horizontal = 20.dp),
                size = 15,
                color = c.subtle
            )
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(14.dp)
                    .clip(Ink.shapes.card)
                    .background(c.surface3)
            ) {
                AndroidView(
                    factory = { ctx ->
                        val v = SigPlaceView(ctx)
                        v.page = pageBmp
                        v.sig = sigBmp
                        placeView = v
                        v
                    },
                    modifier = Modifier.fillMaxSize(),
                    update = {
                        it.sw = sizeV / 100f
                        it.rot = rotV
                        it.frame = frame
                        it.invalidate()
                    }
                )
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .background(c.surface2)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    InkText(tr("Size", "Размер"), Modifier.width(64.dp), size = 15, weight = FontWeight.Bold, color = c.text)
                    Slider(
                        value = sizeV,
                        onValueChange = { sizeV = it },
                        valueRange = 10f..90f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = c.primary,
                            activeTrackColor = c.primary,
                            inactiveTrackColor = c.surface3
                        )
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScChip("5°", Modifier.weight(1f), leading = IconKind.ROTATE_L, height = 48) { rotV -= 5f }
                    ScChip(tr("Straight", "Ровно"), Modifier.weight(1f), height = 48) { rotV = 0f }
                    ScChip("5°", Modifier.weight(1f), leading = IconKind.ROTATE_R, height = 48) { rotV += 5f }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SgBigButton(tr("Cancel", "Отмена"), Modifier.weight(1f)) { finish() }
                    SgBigButton(tr("Apply", "Готово"), Modifier.weight(1f), primary = true) { applyResult() }
                }
            }
        }
    }
}
