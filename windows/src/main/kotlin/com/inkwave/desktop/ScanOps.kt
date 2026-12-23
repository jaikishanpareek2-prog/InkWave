package com.inkwave.desktop

import com.inkwave.app.CodeDecode
import com.inkwave.app.CodeInfo
import com.inkwave.app.CodeParse
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** Reading codes from pictures and cleaning up scanned pages. */
object ScanOps {
    class Code(val info: CodeInfo, val format: String, val warnings: List<String>)

    fun decodeImage(img: BufferedImage): Code? {
        val w = img.width; val h = img.height
        val px = img.getRGB(0, 0, w, h, null, 0, w)
        val hit = CodeDecode.decode(px, w, h) ?: return null
        val info = CodeParse.parse(hit.text, hit.format)
        return Code(info, hit.format, if (info.kind == com.inkwave.app.CodeKind.URL) CodeParse.linkWarnings(info.main) else emptyList())
    }

    /** A picture file or every page of a PDF. Returns what each source holds (page number or 0). */
    fun scanFile(f: File): List<Pair<Int, Code>> {
        if (f.extension.lowercase() == "pdf") {
            val out = ArrayList<Pair<Int, Code>>()
            Loader.loadPDF(f).use { d ->
                val r = PDFRenderer(d)
                for (i in 0 until minOf(d.numberOfPages, 100)) decodeImage(r.renderImageWithDPI(i, 170f, ImageType.RGB))?.let { out.add(i + 1 to it) }
            }
            return out
        }
        val img = ImageIO.read(f) ?: throw IllegalArgumentException("not a picture")
        return decodeImage(img)?.let { listOf(0 to it) } ?: emptyList()
    }

    fun enhancePreview(src: File, page: Int, look: Int, straighten: Boolean): Pair<BufferedImage, BufferedImage> = Loader.loadPDF(src).use { d ->
        val before = PDFRenderer(d).renderImageWithDPI(page, 110f, ImageType.RGB)
        var a = before
        if (straighten) a = ImageFilters.deskew(a)
        before to ImageFilters.apply(a, look)
    }

    /** New PDF whose pages are the cleaned pictures. Returns how many pages were turned straight. */
    fun enhance(src: File, out: File, look: Int, straighten: Boolean, dpi: Int = 200): Int {
        var turned = 0
        Loader.loadPDF(src).use { d ->
            val r = PDFRenderer(d)
            PDDocument().use { nd ->
                for (i in 0 until d.numberOfPages) {
                    val (vw, vh) = MarkOps.visible(d.getPage(i))
                    var img = r.renderImageWithDPI(i, dpi.toFloat(), ImageType.RGB)
                    if (straighten) { val a = ImageFilters.skewAngle(img); if (Math.abs(a) >= 0.05f) { img = ImageFilters.rotate(img, a); turned++ } }
                    img = ImageFilters.apply(img, look)
                    val page = PDPage(PDRectangle(vw, vh)); nd.addPage(page)
                    PDPageContentStream(nd, page).use { cs -> cs.drawImage(JPEGFactory.createFromImage(nd, img, 0.9f), 0f, 0f, vw, vh) }
                }
                nd.save(out)
            }
        }
        return turned
    }
}
