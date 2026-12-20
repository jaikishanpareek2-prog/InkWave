package com.inkwave.desktop

import com.inkwave.app.RedactLogic
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.graphics.blend.BlendMode
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import org.apache.pdfbox.text.PDFTextStripper
import org.apache.pdfbox.text.TextPosition
import org.apache.pdfbox.util.Matrix
import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File

/** Signing, marking up pages and safe redaction. Boxes are in fractions of the page as it looks on screen. */
object MarkOps {
    const val HIGHLIGHT = 0
    const val BOX = 1
    const val TEXT = 2
    const val SIGN = 3

    class Mark(val page: Int, val kind: Int, val box: RedactLogic.Box, val text: String = "", val image: BufferedImage? = null)

    /** Page size as shown, with turning applied. */
    fun visible(p: PDPage): Pair<Float, Float> {
        val b = p.cropBox
        val r = ((p.rotation % 360) + 360) % 360
        return if (r == 90 || r == 270) b.height to b.width else b.width to b.height
    }

    /** Matrix that puts local (0,0) at the bottom left corner of a box as seen on screen, with local axes along the screen. */
    private fun anchor(p: PDPage, fx: Float, fy: Float): Matrix {
        val cb = p.cropBox
        val rot = ((p.rotation % 360) + 360) % 360
        val (xf, yf) = when (rot) {
            90 -> fy to 1 - fx
            180 -> 1 - fx to 1 - fy
            270 -> 1 - fy to fx
            else -> fx to fy
        }
        val x = cb.lowerLeftX + xf * cb.width
        val y = cb.upperRightY - yf * cb.height
        val m = Matrix.getTranslateInstance(x, y)
        if (rot != 0) m.rotate(Math.toRadians(-rot.toDouble()))
        return m
    }

    /** Draws a transparent signature picture from strokes. Null when there is nothing drawn. */
    fun signatureImage(strokes: List<List<Pair<Float, Float>>>, scale: Int = 3): BufferedImage? {
        val pts = strokes.flatten()
        if (pts.size < 2) return null
        val pad = 6f
        val minX = pts.minOf { it.first } - pad; val maxX = pts.maxOf { it.first } + pad
        val minY = pts.minOf { it.second } - pad; val maxY = pts.maxOf { it.second } + pad
        val w = ((maxX - minX) * scale).toInt().coerceAtLeast(8)
        val h = ((maxY - minY) * scale).toInt().coerceAtLeast(8)
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.color = Color(20, 30, 90)
        g.stroke = BasicStroke(2.4f * scale, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        for (s in strokes) {
            if (s.size == 1) { val p = s[0]; g.fillOval(((p.first - minX) * scale - scale).toInt(), ((p.second - minY) * scale - scale).toInt(), 2 * scale, 2 * scale) }
            for (i in 1 until s.size) g.drawLine(((s[i - 1].first - minX) * scale).toInt(), ((s[i - 1].second - minY) * scale).toInt(), ((s[i].first - minX) * scale).toInt(), ((s[i].second - minY) * scale).toInt())
        }
        g.dispose()
        return img
    }

    fun apply(src: File, out: File, marks: List<Mark>) {
        require(marks.isNotEmpty()) { "Nothing to save" }
        Loader.loadPDF(src).use { doc ->
            val font = StampOps.font(doc)
            for ((pi, list) in marks.groupBy { it.page }) {
                val page = doc.getPage(pi)
                val (vw, vh) = visible(page)
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    for (m in list) {
                        val w = (m.box.r - m.box.l) * vw
                        val h = (m.box.b - m.box.t) * vh
                        cs.saveGraphicsState()
                        cs.transform(anchor(page, m.box.l, m.box.b))
                        when (m.kind) {
                            HIGHLIGHT -> {
                                val gs = PDExtendedGraphicsState()
                                gs.nonStrokingAlphaConstant = 0.45f
                                gs.setBlendMode(BlendMode.MULTIPLY)
                                cs.setGraphicsStateParameters(gs)
                                cs.setNonStrokingColor(1f, 0.92f, 0.1f)
                                cs.addRect(0f, 0f, w, h); cs.fill()
                            }
                            BOX -> {
                                cs.setStrokingColor(0.85f, 0.1f, 0.1f); cs.setLineWidth(1.6f)
                                cs.addRect(0f, 0f, w, h); cs.stroke()
                            }
                            TEXT -> {
                                val t = StampOps.safe(font, m.text)
                                if (t.isNotEmpty()) {
                                    val sw = font.getStringWidth(t) / 1000f
                                    val size = minOf(h * 0.8f, if (sw > 0) w / sw else 99f).coerceIn(4f, 60f)
                                    cs.beginText(); cs.setFont(font, size); cs.setNonStrokingColor(0.05f, 0.05f, 0.05f)
                                    cs.newLineAtOffset(0f, h * 0.2f); cs.showText(t); cs.endText()
                                }
                            }
                            SIGN -> m.image?.let { img ->
                                val s = minOf(w / img.width, h / img.height)
                                val iw = img.width * s; val ih = img.height * s
                                cs.drawImage(LosslessFactory.createFromImage(doc, img), (w - iw) / 2, (h - ih) / 2, iw, ih)
                            }
                        }
                        cs.restoreGraphicsState()
                    }
                }
            }
            doc.save(out)
        }
    }

    // ---------- redaction ----------

    private class WordCatcher : PDFTextStripper() {
        val words = ArrayList<RedactLogic.Word>()
        override fun writeString(text: String?, ps: MutableList<TextPosition>?) {
            val list = ps ?: return
            var cur = ArrayList<TextPosition>()
            fun flush() {
                if (cur.isEmpty()) return
                val t = cur.joinToString("") { it.unicode }
                val x0 = cur.minOf { it.xDirAdj }
                val x1 = cur.maxOf { it.xDirAdj + it.widthDirAdj }
                val base = cur.maxOf { it.yDirAdj }
                val hgt = cur.maxOf { it.heightDir }
                words.add(RedactLogic.Word(t, x0 * 10, (base - hgt) * 10, x1 * 10, (base + hgt * 0.25f) * 10))
                cur = ArrayList()
            }
            for (p in list) if (p.unicode.isBlank()) flush() else cur.add(p)
            flush()
        }
    }

    /** Boxes for private details on every page, found in the words of the file. Scans without text give nothing. */
    fun findPrivate(src: File, kinds: Set<RedactLogic.Kind>, custom: List<String>): Map<Int, List<RedactLogic.Box>> {
        val res = LinkedHashMap<Int, List<RedactLogic.Box>>()
        Loader.loadPDF(src).use { doc ->
            for (i in 0 until doc.numberOfPages) {
                val c = WordCatcher()
                c.sortByPosition = true
                c.startPage = i + 1; c.endPage = i + 1
                c.getText(doc)
                val (vw, vh) = visible(doc.getPage(i))
                val idx = RedactLogic.find(c.words, kinds, custom)
                val boxes = RedactLogic.boxesFor(c.words, idx, (vw * 10).toInt(), (vh * 10).toInt())
                if (boxes.isNotEmpty()) res[i] = boxes
            }
        }
        return res
    }

    /** Pages with boxes become pictures with solid black rectangles, so the hidden text is really gone from them. */
    fun redact(src: File, out: File, boxes: Map<Int, List<RedactLogic.Box>>, dpi: Int = 200) {
        require(boxes.values.any { it.isNotEmpty() }) { "No boxes" }
        Loader.loadPDF(src).use { doc ->
            val r = PDFRenderer(doc)
            for ((pi, list) in boxes) {
                if (list.isEmpty()) continue
                val old = doc.getPage(pi)
                val (vw, vh) = visible(old)
                val img = r.renderImageWithDPI(pi, dpi.toFloat(), ImageType.RGB)
                val g = img.createGraphics()
                g.color = Color.BLACK
                for (b in list) g.fillRect((b.l * img.width).toInt(), (b.t * img.height).toInt(), ((b.r - b.l) * img.width).toInt() + 1, ((b.b - b.t) * img.height).toInt() + 1)
                g.dispose()
                val np = PDPage(PDRectangle(vw, vh))
                PDPageContentStream(doc, np).use { cs -> cs.drawImage(LosslessFactory.createFromImage(doc, img), 0f, 0f, vw, vh) }
                doc.pages.insertBefore(np, old)
                doc.removePage(old)
            }
            doc.save(out)
        }
    }
}
