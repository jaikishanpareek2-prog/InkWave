package com.inkwave.app

import android.graphics.Canvas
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

class HfStyle(val header: String, val footer: String, val hPos: Int = 1, val fPos: Int = 1, val size: Int = 1)

class WmGeom(val size: Float, val rot: Float, val cx: Float, val cy: Float)

// Watermark and page number drawing for the page tools. The maths is pure so it can be tested.
object Stamp {
    private fun rgb(r: Int, g: Int, b: Int): Int = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    val WM_COLORS = intArrayOf(rgb(110, 110, 120), rgb(200, 40, 40), rgb(40, 90, 200), rgb(0, 0, 0))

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
        pnt.color = (wmAlpha(st.strength) shl 24) or (WM_COLORS[st.color.coerceIn(0, 3)] and 0xFFFFFF)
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

    /** Only the pages the range and the all, odd or even choice allow get the stamp. */
    fun limit(ov: PageOverlay, range: String, parity: Int): PageOverlay =
        { c, i, n, w, h -> if (PageRange.includes(range, parity, i, n)) ov(c, i, n, w, h) }

    /** A picture (logo, stamp, signature scan) as a watermark. Strength 0 light, 1 medium, 2 strong; layout and size as for text. */
    fun picture(bmp: android.graphics.Bitmap, strength: Int, layout: Int, sizeSel: Int, firstOnly: Boolean): PageOverlay {
        val pnt = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        pnt.alpha = when (strength) { 0 -> 60; 2 -> 190; else -> 120 }
        val frac = when (sizeSel) { 0 -> 0.30f; 2 -> 0.75f; else -> 0.50f }
        return { c, i, _, w, h ->
            if (!(firstOnly && i != 0) && bmp.width > 0 && bmp.height > 0) {
                var dw = frac * w
                var dh = dw * bmp.height / bmp.width
                if (dh > 0.7f * h) { dw *= 0.7f * h / dh; dh = 0.7f * h }
                val cy = if (layout == 2) h * 0.08f + dh / 2f else h / 2f
                c.save()
                c.translate(w / 2f, cy)
                if (layout == 0) c.rotate(-40f)
                c.drawBitmap(bmp, null, android.graphics.RectF(-dw / 2f, -dh / 2f, dw / 2f, dh / 2f), pnt)
                c.restore()
            }
        }
    }

    /** Header and footer text. {page}, {total} and {date} in the text are replaced on every page. */
    fun headerFooter(st: HfStyle, date: String): PageOverlay {
        val pnt = Paint(Paint.ANTI_ALIAS_FLAG)
        pnt.color = rgb(60, 60, 70)
        fun draw(c: Canvas, template: String, pos: Int, i: Int, n: Int, w: Float, h: Float) {
            val text = PageRange.expand(template, i + 1, n, date).trim()
            if (text.isEmpty()) return
            var ts = numTextSize(st.size, w, h)
            val a = numAnchor(pos, w, h, ts)
            val room = w - 2f * Math.max(18f, Math.min(w, h) * 0.045f)
            pnt.textSize = ts
            while (pnt.measureText(text) > room && ts > 6f) {
                ts *= 0.92f
                pnt.textSize = ts
            }
            val y = if (pos < 3) numAnchor(pos, w, h, ts).second else a.second
            pnt.textAlign = when (a.third) {
                0 -> Paint.Align.LEFT
                2 -> Paint.Align.RIGHT
                else -> Paint.Align.CENTER
            }
            c.drawText(text, a.first, y, pnt)
        }
        return { c, i, n, w, h ->
            draw(c, st.header, st.hPos.coerceIn(0, 2), i, n, w, h)
            draw(c, st.footer, 3 + st.fPos.coerceIn(0, 2), i, n, w, h)
        }
    }

    fun numbers(st: NumStyle, ru: Boolean): PageOverlay {
        val pnt = Paint(Paint.ANTI_ALIAS_FLAG)
        pnt.color = rgb(60, 60, 70)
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
