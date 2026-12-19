package com.inkwave.desktop

import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.font.PDFont
import org.apache.pdfbox.pdmodel.font.PDType0Font
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import org.apache.pdfbox.util.Matrix
import java.io.File

/** Text on pages: page numbers, header and footer, watermark. Works on turned pages too. */
object StampOps {
    private val FONT_FILES = listOf(
        "C:\\Windows\\Fonts\\arial.ttf", "C:\\Windows\\Fonts\\segoeui.ttf", "C:\\Windows\\Fonts\\calibri.ttf",
        "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", "/usr/share/fonts/dejavu/DejaVuSans.ttf"
    )

    /** A font that can write Latin and Cyrillic when the computer has one, else the plain PDF font. */
    fun font(doc: PDDocument): PDFont {
        for (p in FONT_FILES) {
            val f = File(p)
            if (f.isFile) try { return PDType0Font.load(doc, f) } catch (e: Exception) { /* try the next one */ }
        }
        return PDType1Font(Standard14Fonts.FontName.HELVETICA)
    }

    /** Text the font can write. Letters it cannot write become a question mark so the save never fails. */
    fun safe(font: PDFont, s: String): String {
        val sb = StringBuilder()
        for (ch in s) {
            val t = ch.toString()
            try { font.encode(t); sb.append(ch) } catch (e: Exception) { sb.append('?') }
        }
        return sb.toString()
    }

    class Frame(val w: Float, val h: Float)

    /** Moves the drawing frame so that (0,0) is the bottom left of the page as it is SEEN, and returns its size. */
    fun frame(cs: PDPageContentStream, page: PDPage): Frame {
        val b = page.cropBox
        val rot = ((page.rotation % 360) + 360) % 360
        val w = b.width
        val h = b.height
        cs.transform(Matrix(1f, 0f, 0f, 1f, b.lowerLeftX, b.lowerLeftY))
        return when (rot) {
            90 -> { cs.transform(Matrix(0f, 1f, -1f, 0f, w, 0f)); Frame(h, w) }
            180 -> { cs.transform(Matrix(-1f, 0f, 0f, -1f, w, h)); Frame(w, h) }
            270 -> { cs.transform(Matrix(0f, -1f, 1f, 0f, 0f, h)); Frame(h, w) }
            else -> Frame(w, h)
        }
    }

    fun fill(t: String, n: Int, total: Int): String = t.replace("{n}", n.toString()).replace("{total}", total.toString())

    private fun width(font: PDFont, text: String, size: Float): Float = font.getStringWidth(text) / 1000f * size

    /** pos: 0 left, 1 centre, 2 right. top: true for the header line. Draws one line of text. */
    private fun line(cs: PDPageContentStream, f: Frame, font: PDFont, text: String, size: Float, pos: Int, top: Boolean, margin: Float) {
        if (text.isEmpty()) return
        val w = width(font, text, size)
        val x = when (pos) { 0 -> margin; 1 -> (f.w - w) / 2f; else -> f.w - margin - w }
        val y = if (top) f.h - margin - size else margin
        cs.beginText()
        cs.setFont(font, size)
        cs.newLineAtOffset(x, y)
        cs.showText(text)
        cs.endText()
    }

    /** Header and footer: six texts. {n} is the page number and {total} the page count. */
    fun headerFooter(
        src: File, out: File, headLeft: String, headCentre: String, headRight: String,
        footLeft: String, footCentre: String, footRight: String, size: Float = 10f, margin: Float = 28f, startNumber: Int = 1
    ) {
        Loader.loadPDF(src).use { doc ->
            val font = font(doc)
            val total = doc.numberOfPages
            for (i in 0 until total) {
                val page = doc.getPage(i)
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    val f = frame(cs, page)
                    val n = startNumber + i
                    val tt = total + startNumber - 1
                    cs.setNonStrokingColor(0f, 0f, 0f)
                    line(cs, f, font, safe(font, fill(headLeft, n, tt)), size, 0, true, margin)
                    line(cs, f, font, safe(font, fill(headCentre, n, tt)), size, 1, true, margin)
                    line(cs, f, font, safe(font, fill(headRight, n, tt)), size, 2, true, margin)
                    line(cs, f, font, safe(font, fill(footLeft, n, tt)), size, 0, false, margin)
                    line(cs, f, font, safe(font, fill(footCentre, n, tt)), size, 1, false, margin)
                    line(cs, f, font, safe(font, fill(footRight, n, tt)), size, 2, false, margin)
                }
            }
            doc.save(out)
        }
    }

    /** Page numbers. position 0 to 5: top left, top centre, top right, bottom left, bottom centre, bottom right. */
    fun pageNumbers(src: File, out: File, position: Int, format: String, startNumber: Int, size: Float = 11f, margin: Float = 28f) {
        val pos = position.coerceIn(0, 5)
        val e = arrayOf("", "", "", "", "", "")
        e[pos] = format
        headerFooter(src, out, e[0], e[1], e[2], e[3], e[4], e[5], size, margin, startNumber)
    }

    /** A text stamp across the middle of every page, turned by [angle] degrees, with see through [opacity] 0 to 1. */
    fun watermark(src: File, out: File, text: String, size: Float, angle: Float, opacity: Float, grey: Float = 0.5f) {
        Loader.loadPDF(src).use { doc ->
            val font = font(doc)
            val t = safe(font, text)
            val gs = PDExtendedGraphicsState()
            gs.nonStrokingAlphaConstant = opacity.coerceIn(0.05f, 1f)
            for (i in 0 until doc.numberOfPages) {
                val page = doc.getPage(i)
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    val f = frame(cs, page)
                    cs.setGraphicsStateParameters(gs)
                    cs.setNonStrokingColor(grey, grey, grey)
                    val tw = width(font, t, size)
                    val rad = Math.toRadians(angle.toDouble())
                    val c = Math.cos(rad).toFloat()
                    val s = Math.sin(rad).toFloat()
                    // start point so that the text is centred on the page
                    val dx = -tw / 2f
                    val dy = -size / 3f
                    val x = f.w / 2f + dx * c - dy * s
                    val y = f.h / 2f + dx * s + dy * c
                    cs.beginText()
                    cs.setFont(font, size)
                    cs.setTextMatrix(Matrix(c, s, -s, c, x, y))
                    cs.showText(t)
                    cs.endText()
                }
            }
            doc.save(out)
        }
    }
}
