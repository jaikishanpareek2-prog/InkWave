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
import android.app.AlertDialog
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
import android.graphics.drawable.GradientDrawable
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.util.LruCache
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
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

// The small page picture view used by the page tools.

class PageThumb(context: Context) : View(context) {
    var bmp: Bitmap? = null
    var rot = 0
    var sel = false
    var lift = false
    var num = 0
    var cCard = Color.rgb(34, 30, 92)
    var cRing = AQUA
    var cOn = INDIGO
    var cBadge = Color.argb(220, 20, 18, 58)
    var cBadgeText = Color.WHITE
    var cLift = SAFFRON
    internal val p = Paint(Paint.ANTI_ALIAS_FLAG)
    internal val dp = resources.displayMetrics.density

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val ww = MeasureSpec.getSize(wSpec)
        setMeasuredDimension(ww, (ww * 1.38f).toInt())
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = 18f * dp
        p.style = Paint.Style.FILL
        p.color = cCard
        c.drawRoundRect(RectF(0f, 0f, w, h), r, r, p)
        val b = bmp
        if (b != null) {
            val pad = 8f * dp
            val aw = w - 2f * pad
            val ah = h - 2f * pad
            val swap = rot % 180 != 0
            val bw = if (swap) b.height.toFloat() else b.width.toFloat()
            val bh = if (swap) b.width.toFloat() else b.height.toFloat()
            val sc = min(aw / bw, ah / bh)
            c.save()
            c.translate(w / 2f, h / 2f)
            c.rotate(rot.toFloat())
            val dw = b.width * sc
            val dh = b.height * sc
            p.color = Color.WHITE
            c.drawBitmap(b, null, RectF(-dw / 2f, -dh / 2f, dw / 2f, dh / 2f), p)
            c.restore()
        } else {
            p.color = Color.argb(70, 255, 255, 255)
            c.drawCircle(w / 2f, h / 2f, 9f * dp, p)
        }
        p.color = cBadge
        c.drawRoundRect(RectF(6f * dp, h - 26f * dp, 36f * dp, h - 6f * dp), 10f * dp, 10f * dp, p)
        p.color = cBadgeText
        p.textSize = 11.5f * dp
        p.textAlign = Paint.Align.CENTER
        c.drawText(num.toString(), 21f * dp, h - 11.5f * dp, p)
        p.textAlign = Paint.Align.LEFT
        if (lift) {
            p.style = Paint.Style.FILL
            p.color = Color.argb(60, 255, 200, 80)
            c.drawRoundRect(RectF(0f, 0f, w, h), r, r, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 3f * dp
            p.color = cLift
            c.drawRoundRect(RectF(1.5f * dp, 1.5f * dp, w - 1.5f * dp, h - 1.5f * dp), r, r, p)
            p.style = Paint.Style.FILL
        }
        if (sel) {
            p.style = Paint.Style.FILL
            p.color = Color.argb(46, Color.red(cRing), Color.green(cRing), Color.blue(cRing))
            c.drawRoundRect(RectF(0f, 0f, w, h), r, r, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 3.5f * dp
            p.color = cRing
            c.drawRoundRect(RectF(1.5f * dp, 1.5f * dp, w - 1.5f * dp, h - 1.5f * dp), r, r, p)
            p.style = Paint.Style.FILL
            c.drawCircle(w - 19f * dp, 19f * dp, 11f * dp, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2.5f * dp
            p.strokeCap = Paint.Cap.ROUND
            p.strokeJoin = Paint.Join.ROUND
            p.color = cOn
            c.drawLine(w - 24f * dp, 19f * dp, w - 20f * dp, 23f * dp, p)
            c.drawLine(w - 20f * dp, 23f * dp, w - 13f * dp, 14f * dp, p)
            p.style = Paint.Style.FILL
        }
    }
}
