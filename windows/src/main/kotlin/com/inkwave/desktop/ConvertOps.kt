package com.inkwave.desktop

import com.inkwave.app.DocxWriter
import com.inkwave.app.PptxLayout
import com.inkwave.app.PptxWriter
import com.inkwave.app.TableDetect
import com.inkwave.app.WordLayout
import com.inkwave.app.XlsxWriter
import org.apache.pdfbox.Loader
import org.apache.pdfbox.contentstream.PDFStreamEngine
import org.apache.pdfbox.contentstream.operator.DrawObject
import org.apache.pdfbox.contentstream.operator.Operator
import org.apache.pdfbox.contentstream.operator.state.Concatenate
import org.apache.pdfbox.contentstream.operator.state.Restore
import org.apache.pdfbox.contentstream.operator.state.Save
import org.apache.pdfbox.contentstream.operator.state.SetGraphicsStateParameters
import org.apache.pdfbox.contentstream.operator.state.SetMatrix
import org.apache.pdfbox.cos.COSBase
import org.apache.pdfbox.cos.COSName
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import org.apache.pdfbox.text.PDFTextStripper
import org.apache.pdfbox.text.TextPosition
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import javax.imageio.ImageIO

/** PDF to Word, Excel and PowerPoint. Pages that are scans have no text; on Windows they are kept as pictures. */
object ConvertOps {
    const val MAX_PAGES = 500
    class Result(val pages: Int, val scanned: Int, val pictures: Int, val tables: Int = 0)

    // ---------- reading ----------
    private class Seg(val text: String, val size: Float, val bold: Boolean, val top: Float, val bottom: Float, val left: Float)

    private class SegCollector : PDFTextStripper() {
        val segs = ArrayList<Seg>()
        override fun writeString(text: String?, tps: MutableList<TextPosition>?) {
            val list = tps ?: return
            val t = (text ?: "").trim()
            if (t.isEmpty() || list.isEmpty()) return
            var size = 0f; var boldN = 0
            for (tp in list) {
                size += tp.fontSizeInPt
                val n = (tp.font?.name ?: "").lowercase()
                if (n.contains("bold") || n.contains("black") || n.contains("heavy")) boldN++
            }
            val s = size / list.size
            segs.add(Seg(t, s, boldN * 2 > list.size, list[0].yDirAdj - s, list[0].yDirAdj, list[0].xDirAdj))
        }
    }

    private fun lines(segs: List<Seg>): List<WordLayout.Line> {
        val out = ArrayList<WordLayout.Line>()
        var i = 0
        while (i < segs.size) {
            var t = segs[i].text; var size = segs[i].size; var bold = segs[i].bold
            val bottom = segs[i].bottom
            var j = i + 1
            while (j < segs.size && Math.abs(segs[j].bottom - bottom) < maxOf(2f, size * 0.35f)) {
                t += " " + segs[j].text; size = maxOf(size, segs[j].size); bold = bold && segs[j].bold; j++
            }
            out.add(WordLayout.Line(t, size, bold, segs[i].top, bottom, segs[i].left))
            i = j
        }
        return out
    }

    /** Words with positions and a bold flag, one page. */
    class Words : PDFTextStripper() {
        val words = ArrayList<TableDetect.Word>()
        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
            val tps = textPositions ?: return
            var sb = StringBuilder(); var x0 = 0f; var x1 = 0f; var top = 0f; var bottom = 0f; var boldN = 0; var n = 0
            fun flush() {
                if (sb.isNotBlank()) words.add(TableDetect.Word(sb.toString().trim(), x0, x1, top, bottom, n > 0 && boldN * 2 > n))
                sb = StringBuilder(); boldN = 0; n = 0
            }
            for (tp in tps) {
                val u = tp.unicode ?: continue
                if (u.isBlank()) { flush(); continue }
                val size = tp.fontSizeInPt
                if (sb.isNotEmpty() && tp.xDirAdj - x1 > size * 0.3f) flush()
                if (sb.isEmpty()) { x0 = tp.xDirAdj; top = tp.yDirAdj - size; bottom = tp.yDirAdj }
                sb.append(u); n++
                val fn = (tp.font?.name ?: "").lowercase()
                if (fn.contains("bold") || fn.contains("black") || fn.contains("heavy")) boldN++
                x1 = tp.xDirAdj + tp.widthDirAdj
            }
            flush()
        }
    }

    private fun words(doc: PDDocument, p: Int): List<TableDetect.Word> {
        val w = Words(); w.sortByPosition = true; w.startPage = p + 1; w.endPage = p + 1; w.getText(doc); return w.words
    }

    /** A picture on a page and where it sits, in points from the top left of the page. */
    class Found(val img: PDImageXObject, val x: Float, val y: Float, val w: Float, val h: Float)

    private class Locator(val page: PDPage) : PDFStreamEngine() {
        val found = ArrayList<Found>()
        private var depth = 0
        init {
            addOperator(Concatenate(this)); addOperator(DrawObject(this)); addOperator(SetGraphicsStateParameters(this))
            addOperator(Save(this)); addOperator(Restore(this)); addOperator(SetMatrix(this))
        }
        override fun processOperator(operator: Operator, operands: MutableList<COSBase>) {
            if (operator.name == "Do" && operands.isNotEmpty() && operands[0] is COSName) {
                val x = resources.getXObject(operands[0] as COSName)
                if (x is PDImageXObject) {
                    val m = graphicsState.currentTransformationMatrix
                    val cb = page.cropBox
                    val w = Math.abs(m.scalingFactorX); val h = Math.abs(m.scalingFactorY)
                    found.add(Found(x, m.translateX - cb.lowerLeftX, cb.height - (m.translateY - cb.lowerLeftY) - h, w, h))
                } else if (x is PDFormXObject && depth < 4) { depth++; try { showForm(x) } finally { depth-- } }
            } else super.processOperator(operator, operands)
        }
    }

    private fun locate(page: PDPage): List<Found> = try { Locator(page).also { it.processPage(page) }.found } catch (e: Exception) { emptyList() }

    private fun worth(w: Int, h: Int) = w >= 48 && h >= 48

    private fun bytes(img: BufferedImage): Pair<ByteArray, String> {
        val png = img.colorModel.hasAlpha()
        val big = maxOf(img.width, img.height)
        val use = if (big > 1600) {
            val s = 1600.0 / big
            val b = BufferedImage(maxOf(1, (img.width * s).toInt()), maxOf(1, (img.height * s).toInt()), if (png) BufferedImage.TYPE_INT_ARGB else BufferedImage.TYPE_INT_RGB)
            val g = b.createGraphics(); g.drawImage(img.getScaledInstance(b.width, b.height, java.awt.Image.SCALE_SMOOTH), 0, 0, null); g.dispose(); b
        } else if (png) img else BufferedImage(img.width, img.height, BufferedImage.TYPE_INT_RGB).also { val g = it.createGraphics(); g.drawImage(img, 0, 0, null); g.dispose() }
        val bo = ByteArrayOutputStream()
        ImageIO.write(use, if (png) "png" else "jpg", bo)
        return bo.toByteArray() to (if (png) "png" else "jpg")
    }

    private fun pagePicture(r: PDFRenderer, p: Int, dpi: Float = 130f): Triple<ByteArray, String, BufferedImage> {
        val img = r.renderImageWithDPI(p, dpi, ImageType.RGB)
        val (b, e) = bytes(img)
        return Triple(b, e, img)
    }

    // ---------- Word ----------
    fun toWord(src: File, out: File, withPictures: Boolean = true): Result {
        val blocks = ArrayList<DocxWriter.Block>()
        var scanned = 0; var pics = 0; var total = 0
        Loader.loadPDF(src).use { doc ->
            total = minOf(doc.numberOfPages, MAX_PAGES)
            val texts = (0 until total).map { p ->
                val c = SegCollector(); c.sortByPosition = true; c.startPage = p + 1; c.endPage = p + 1; c.getText(doc); lines(c.segs)
            }
            val body = WordLayout.bodySize(texts.flatten())
            val r = PDFRenderer(doc)
            for (p in 0 until total) {
                if (p > 0) blocks.add(DocxWriter.Block.PageBreak)
                if (texts[p].sumOf { it.text.length } < 20) {
                    // no text: a scan, keep what the page looks like
                    scanned++
                    val (b, e, img) = pagePicture(r, p)
                    blocks.add(DocxWriter.Block.Picture(b, e, img.width, img.height)); pics++
                    continue
                }
                for (pp in WordLayout.paragraphs(texts[p], body))
                    blocks.add(DocxWriter.Block.Para(listOf(DocxWriter.Run(pp.text, bold = pp.bold && pp.heading == 0)), pp.heading))
                if (withPictures) for (f in locate(doc.getPage(p))) {
                    if (pics >= 300) break
                    if (!worth(f.img.width, f.img.height)) continue
                    try { val im = f.img.image; val (b, e) = bytes(im); blocks.add(DocxWriter.Block.Picture(b, e, minOf(im.width, 1600), minOf(im.height, 1600))); pics++ } catch (x: Exception) { }
                }
            }
        }
        FileOutputStream(out).use { DocxWriter.write(blocks, it) }
        return Result(total, scanned, pics)
    }

    // ---------- Excel ----------
    /** One sheet per page that has tables. Pages without text are counted in scanned and left out. */
    fun toExcel(src: File, out: File): Result {
        val sheets = ArrayList<XlsxWriter.Sheet>()
        var tables = 0; var scanned = 0; var total = 0
        Loader.loadPDF(src).use { doc ->
            total = minOf(doc.numberOfPages, MAX_PAGES)
            for (p in 0 until total) {
                val w = words(doc, p)
                if (w.sumOf { it.text.length } < 20) { scanned++; continue }
                val list = TableDetect.tables(w)
                if (list.isEmpty()) continue
                val rows = ArrayList<List<String>>(); val bold = HashSet<Int>()
                for (t in list) { if (rows.isNotEmpty()) rows.add(emptyList()); bold.add(rows.size); rows.addAll(t.rows); tables++ }
                sheets.add(XlsxWriter.Sheet("Page ${p + 1}", rows, bold))
            }
        }
        if (sheets.isEmpty()) return Result(total, scanned, 0, 0)
        FileOutputStream(out).use { XlsxWriter.write(sheets, it) }
        return Result(total, scanned, 0, tables)
    }

    // ---------- PowerPoint ----------
    fun toPowerPoint(src: File, out: File): Result {
        val slides = ArrayList<PptxWriter.Slide>()
        var scanned = 0; var pics = 0; var total = 0
        Loader.loadPDF(src).use { doc ->
            total = minOf(doc.numberOfPages, MAX_PAGES)
            val r = PDFRenderer(doc)
            for (p in 0 until total) {
                val page = doc.getPage(p)
                val (vw, vh) = MarkOps.visible(page)
                val w = words(doc, p)
                fun whole() { val (b, e) = pagePicture(r, p, 150f).let { it.first to it.second }; slides.add(PptxWriter.Slide(vw, vh, listOf(PptxWriter.Pic(b, e, 0f, 0f, vw, vh)), emptyList())); pics++ }
                if (page.rotation % 360 != 0) { whole(); continue }
                if (w.sumOf { it.text.length } < 20) { scanned++; whole(); continue }
                val pp = ArrayList<PptxWriter.Pic>()
                for (f in locate(page)) {
                    if (pp.size >= 30) break
                    if (!worth(f.img.width, f.img.height)) continue
                    try { val (b, e) = bytes(f.img.image); pp.add(PptxWriter.Pic(b, e, f.x, f.y, f.w, f.h)); pics++ } catch (x: Exception) { }
                }
                slides.add(PptxWriter.Slide(vw, vh, pp, PptxLayout.boxes(w)))
            }
        }
        FileOutputStream(out).use { PptxWriter.write(slides, it) }
        return Result(total, scanned, pics)
    }
}
