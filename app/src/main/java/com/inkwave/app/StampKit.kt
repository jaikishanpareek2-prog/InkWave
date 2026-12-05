package com.inkwave.app

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas as UiCanvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp

typealias PageOverlay = (Canvas, Int, Int, Float, Float) -> Unit

class WmStyle(val color: Int = 0, val strength: Int = 1, val layout: Int = 0, val size: Int = 1, val firstOnly: Boolean = false)

class NumStyle(val fmt: Int = 0, val pos: Int = 4, val size: Int = 1, val start: Int = 1, val skipFirst: Boolean = false)

class WmGeom(val size: Float, val rot: Float, val cx: Float, val cy: Float)

// Watermark and page number drawing for the page tools. The maths is pure so it can be tested.
object Stamp {
    val WM_COLORS = intArrayOf(Color.rgb(110, 110, 120), Color.rgb(200, 40, 40), Color.rgb(40, 90, 200), Color.rgb(0, 0, 0))

    fun wmAlpha(strength: Int): Int = when (strength) {
        0 -> 45
        2 -> 120
        else -> 75
    }

    // layout 0 diagonal, 1 straight in the middle, 2 straight near the top.
    // textW100 is the width of the text when drawn at size 100.
    fun wmGeom(layout: Int, sizeSel: Int, textW100: Float, w: Float, h: Float): WmGeom {
        val f = when (sizeSel) {
            0 -> 0.45f
            2 -> 0.85f
            else -> 0.62f
        }
        val tw = if (textW100 < 1f) 1f else textW100
        if (layout == 0) {
            val diag = Math.sqrt((w * w + h * h).toDouble()).toFloat()
            val s = Math.min(100f * (f * diag) / tw, Math.min(w, h) * 0.30f)
            return WmGeom(s, -40f, w / 2f, h / 2f)
        }
        val s = Math.min(100f * (f * 0.9f * w) / tw, h * 0.18f)
        return WmGeom(s, 0f, w / 2f, if (layout == 2) h * 0.18f else h / 2f)
    }

    fun watermark(text: String, st: WmStyle): PageOverlay {
        val pnt = Paint(Paint.ANTI_ALIAS_FLAG)
        pnt.color = Color.argb(wmAlpha(st.strength), Color.red(WM_COLORS[st.color.coerceIn(0, 3)]), Color.green(WM_COLORS[st.color.coerceIn(0, 3)]), Color.blue(WM_COLORS[st.color.coerceIn(0, 3)]))
        pnt.typeface = Typeface.DEFAULT_BOLD
        pnt.textAlign = Paint.Align.CENTER
        return { c, i, _, w, h ->
            if (!(st.firstOnly && i != 0)) {
                pnt.textSize = 100f
                val g = wmGeom(st.layout, st.size, pnt.measureText(text), w, h)
                pnt.textSize = g.size
                c.save()
                c.translate(g.cx, g.cy)
                c.rotate(g.rot)
                c.drawText(text, 0f, g.size * 0.35f, pnt)
                c.restore()
            }
        }
    }

    // Number shown on page index i of n, or null when the page is skipped. total is the last number shown.
    fun numberFor(i: Int, n: Int, start: Int, skipFirst: Boolean): Pair<Int?, Int> {
        return if (skipFirst) Pair(if (i == 0) null else start + i - 1, start + n - 2)
        else Pair(start + i, start + n - 1)
    }

    // fmt 0: 7, 1: Page 7, 2: 7 / 12, 3: Page 7 of 12
    fun numText(fmt: Int, number: Int, total: Int, ru: Boolean): String = when (fmt) {
        1 -> (if (ru) "Стр. " else "Page ") + number
        2 -> "$number / $total"
        3 -> (if (ru) "Стр. " else "Page ") + number + (if (ru) " из " else " of ") + total
        else -> number.toString()
    }

    // pos 0..2 top left, centre, right; 3..5 bottom left, centre, right. Returns x, y of the baseline and 0 left, 1 centre, 2 right.
    fun numAnchor(pos: Int, w: Float, h: Float, textSize: Float): Triple<Float, Float, Int> {
        val m = Math.max(18f, Math.min(w, h) * 0.045f)
        val col = pos % 3
        val x = when (col) {
            0 -> m
            2 -> w - m
            else -> w / 2f
        }
        val y = if (pos < 3) m * 0.8f + textSize else h - m * 0.8f
        return Triple(x, y, col)
    }

    fun numTextSize(sizeSel: Int, w: Float, h: Float): Float {
        val f = when (sizeSel) {
            0 -> 0.020f
            2 -> 0.036f
            else -> 0.026f
        }
        return Math.max(10f, Math.min(w, h) * f)
    }

    fun numbers(st: NumStyle, ru: Boolean): PageOverlay {
        val pnt = Paint(Paint.ANTI_ALIAS_FLAG)
        pnt.color = Color.rgb(60, 60, 70)
        return { c, i, n, w, h ->
            val (num, total) = numberFor(i, n, st.start, st.skipFirst)
            if (num != null) {
                val ts = numTextSize(st.size, w, h)
                pnt.textSize = ts
                val a = numAnchor(st.pos, w, h, ts)
                pnt.textAlign = when (a.third) {
                    0 -> Paint.Align.LEFT
                    2 -> Paint.Align.RIGHT
                    else -> Paint.Align.CENTER
                }
                c.drawText(numText(st.fmt, num, total, ru), a.first, a.second, pnt)
            }
        }
    }
}

// A small sample page that shows the watermark or page number the way it will look.
@Composable
fun StampPreview(overlay: PageOverlay, modifier: Modifier = Modifier, pageIndex: Int = 0, pages: Int = 3) {
    val c = Ink.colors
    Box(modifier.fillMaxWidth().aspectRatio(0.72f).clip(Ink.shapes.chip).background(androidx.compose.ui.graphics.Color.White)) {
        UiCanvas(Modifier.fillMaxWidth().aspectRatio(0.72f)) {
            val bar = androidx.compose.ui.graphics.Color(0xFFE3E3E8)
            var y = size.height * 0.12f
            for (k in 0 until 9) {
                val ww = size.width * (if (k % 4 == 3) 0.45f else 0.78f)
                drawRect(bar, Offset(size.width * 0.11f, y), Size(ww, size.height * 0.018f))
                y += size.height * 0.07f
            }
            drawIntoCanvas { cv -> overlay(cv.nativeCanvas, pageIndex, pages, size.width, size.height) }
        }
    }
}
