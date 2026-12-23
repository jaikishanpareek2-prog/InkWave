package com.inkwave.desktop

import com.inkwave.app.RedactLogic
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import org.apache.pdfbox.text.PDFTextStripper
import org.apache.pdfbox.text.TextPosition
import java.awt.image.BufferedImage
import java.io.File

/** Edit PDF: change a line of text, add text, add a photo, remove a line. Old text is covered, not erased. */
object EditOps {
    /** A line of text on a page, box in fractions of the page. */
    class Block(val page: Int, val box: RedactLogic.Box, val text: String, val size: Float, val bold: Boolean)

    const val REPLACE = 0
    const val ADD = 1
    const val DELETE = 2
    const val PHOTO = 3

    class Edit(val kind: Int, val page: Int, val box: RedactLogic.Box, val text: String = "", val size: Float = 12f, val bold: Boolean = false, val image: BufferedImage? = null)

    private class Lines : PDFTextStripper() {
        val raw = ArrayList<Array<Any>>()
        override fun writeString(text: String?, ps: MutableList<TextPosition>?) {
            val l = ps ?: return
            val t = (text ?: "").trim()
            if (t.isEmpty() || l.isEmpty()) return
            val x0 = l.minOf { it.xDirAdj }
            val x1 = l.maxOf { it.xDirAdj + it.widthDirAdj }
            val size = l.map { it.fontSizeInPt }.average().toFloat()
            val base = l.maxOf { it.yDirAdj }
            val boldN = l.count { val n = (it.font?.name ?: "").lowercase(); n.contains("bold") || n.contains("black") }
            raw.add(arrayOf(t, x0, x1, base, size, boldN * 2 > l.size))
        }
    }

    /** Lines of text of one page. Turned pages give none, because their boxes would not match. */
    fun blocks(src: File, page: Int): List<Block> = Loader.loadPDF(src).use { doc ->
        val p = doc.getPage(page)
        if (p.rotation % 360 != 0) return emptyList()
        val (vw, vh) = MarkOps.visible(p)
        val s = Lines(); s.sortByPosition = true; s.startPage = page + 1; s.endPage = page + 1; s.getText(doc)
        s.raw.mapNotNull { r ->
            val size = r[4] as Float; val base = r[3] as Float
            val b = RedactLogic.box((r[1] as Float) / vw, (base - size * 0.95f) / vh, (r[2] as Float) / vw, (base + size * 0.28f) / vh) ?: return@mapNotNull null
            Block(page, b, r[0] as String, size, r[5] as Boolean)
        }
    }

    /** Colour around a box (middle of the page picture just outside its left and right sides). */
    private fun background(img: BufferedImage, b: RedactLogic.Box): java.awt.Color {
        val ys = listOf(0.3f, 0.5f, 0.7f).map { ((b.t + (b.b - b.t) * it) * img.height).toInt().coerceIn(0, img.height - 1) }
        val xs = listOf(((b.l * img.width) - 3).toInt().coerceIn(0, img.width - 1), ((b.r * img.width) + 3).toInt().coerceIn(0, img.width - 1))
        val c = ArrayList<Int>()
        for (y in ys) for (x in xs) c.add(img.getRGB(x, y))
        fun med(sel: (Int) -> Int) = c.map(sel).sorted()[c.size / 2]
        return java.awt.Color(med { (it shr 16) and 255 }, med { (it shr 8) and 255 }, med { it and 255 })
    }

    fun apply(src: File, out: File, edits: List<Edit>) {
        require(edits.isNotEmpty()) { "Nothing to save" }
        Loader.loadPDF(src).use { doc ->
            val font = StampOps.font(doc)
            val r = PDFRenderer(doc)
            for ((pi, list) in edits.groupBy { it.page }) {
                val page = doc.getPage(pi)
                require(page.rotation % 360 == 0) { "turned page" }
                val (vw, vh) = MarkOps.visible(page)
                val cb = page.cropBox
                val shot = r.renderImageWithDPI(pi, 72f, ImageType.RGB)
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    for (e in list) {
                        val x = cb.lowerLeftX + e.box.l * vw
                        val w = (e.box.r - e.box.l) * vw
                        val h = (e.box.b - e.box.t) * vh
                        val y = cb.upperRightY - e.box.b * vh
                        if (e.kind == REPLACE || e.kind == DELETE) {
                            val bg = background(shot, e.box)
                            cs.setNonStrokingColor(bg.red / 255f, bg.green / 255f, bg.blue / 255f)
                            cs.addRect(x - 1f, y - 1f, w + 2f, h + 2f); cs.fill()
                        }
                        if (e.kind == PHOTO) e.image?.let { img ->
                            val s = minOf(w / img.width, h / img.height)
                            cs.drawImage(LosslessFactory.createFromImage(doc, img), x + (w - img.width * s) / 2, y + (h - img.height * s) / 2, img.width * s, img.height * s)
                        }
                        if (e.kind == REPLACE || e.kind == ADD) {
                            val t = StampOps.safe(font, e.text)
                            if (t.isNotEmpty()) {
                                cs.beginText(); cs.setFont(font, e.size); cs.setNonStrokingColor(0.05f, 0.05f, 0.05f)
                                if (e.bold) { cs.setRenderingMode(org.apache.pdfbox.pdmodel.graphics.state.RenderingMode.FILL_STROKE); cs.setStrokingColor(0.05f, 0.05f, 0.05f); cs.setLineWidth(e.size * 0.025f) }
                                cs.newLineAtOffset(x, y + h * 0.28f); cs.showText(t); cs.endText()
                            }
                        }
                    }
                }
            }
            doc.save(out)
        }
    }
}
