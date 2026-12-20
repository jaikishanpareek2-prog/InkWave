package com.inkwave.desktop

import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory
import org.apache.pdfbox.pdmodel.interactive.form.PDCheckBox
import org.apache.pdfbox.pdmodel.interactive.form.PDChoice
import org.apache.pdfbox.pdmodel.interactive.form.PDTextField
import org.apache.pdfbox.printing.PDFPageable
import org.apache.pdfbox.rendering.PDFRenderer
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** Photos to PDF, PDF to pictures, printing and form filling. */
object PicOps {
    val IMAGE_EXT = setOf("jpg", "jpeg", "png", "bmp", "gif", "webp")

    /** Page shape: 0 same as the picture, 1 A4, 2 Letter. */
    fun photosToPdf(images: List<File>, out: File, shape: Int, marginPt: Float = 0f) {
        require(images.isNotEmpty()) { "No pictures" }
        PDDocument().use { d ->
            for (f in images) {
                val img: BufferedImage = ImageIO.read(f) ?: throw IllegalArgumentException("${f.name} is not a picture")
                val jpeg = f.extension.lowercase() in setOf("jpg", "jpeg")
                val x = if (jpeg) JPEGFactory.createFromImage(d, img, 0.92f) else LosslessFactory.createFromImage(d, img)
                var pw = img.width * 0.75f
                var ph = img.height * 0.75f
                val box = when (shape) { 1 -> PDRectangle.A4; 2 -> PDRectangle.LETTER; else -> null }
                val rect = if (box == null) PDRectangle(maxOf(72f, pw), maxOf(72f, ph))
                else if (img.width > img.height) PDRectangle(box.height, box.width) else box
                val page = PDPage(rect); d.addPage(page)
                val aw = rect.width - 2 * marginPt
                val ah = rect.height - 2 * marginPt
                val s = minOf(aw / img.width, ah / img.height)
                pw = img.width * s; ph = img.height * s
                PDPageContentStream(d, page).use { cs -> cs.drawImage(x, (rect.width - pw) / 2, (rect.height - ph) / 2, pw, ph) }
            }
            d.save(out)
        }
    }

    /** Saves chosen pages as pictures. format png or jpg. Returns the files written. */
    fun pdfToImages(src: File, dir: File, pages: List<Int>, dpi: Int, format: String): List<File> {
        require(dpi in 36..600) { "DPI must be 36 to 600" }
        val res = ArrayList<File>()
        Loader.loadPDF(src).use { d ->
            val r = PDFRenderer(d)
            val base = src.nameWithoutExtension
            for (p in pages) {
                val img = r.renderImageWithDPI(p, dpi.toFloat(), if (format == "jpg") org.apache.pdfbox.rendering.ImageType.RGB else org.apache.pdfbox.rendering.ImageType.RGB)
                val f = File(dir, "$base-${(p + 1).toString().padStart(3, '0')}.$format")
                require(ImageIO.write(img, if (format == "jpg") "jpg" else "png", f)) { "Cannot write $format" }
                res.add(f)
            }
        }
        return res
    }

    /** Opens the system print dialog. Returns false when the person cancels. */
    fun print(src: File): Boolean = Loader.loadPDF(src).use { d ->
        val job = java.awt.print.PrinterJob.getPrinterJob()
        job.setPageable(PDFPageable(d))
        job.jobName = src.name
        if (job.printDialog()) { job.print(); true } else false
    }

    // ---------- forms ----------
    class Field(val name: String, val kind: Int, val value: String, val options: List<String>)

    /** kind: 0 text, 1 tick box, 2 choice. Other field types are left out. */
    fun fields(src: File): List<Field> = Loader.loadPDF(src).use { d ->
        val form = d.documentCatalog.acroForm ?: return emptyList()
        form.fieldTree.mapNotNull { f ->
            when (f) {
                is PDTextField -> Field(f.fullyQualifiedName, 0, f.value ?: "", emptyList())
                is PDCheckBox -> Field(f.fullyQualifiedName, 1, if (f.isChecked) "1" else "0", emptyList())
                is PDChoice -> Field(f.fullyQualifiedName, 2, f.value.firstOrNull() ?: "", f.options)
                else -> null
            }
        }
    }

    fun fill(src: File, out: File, values: Map<String, String>, flatten: Boolean) {
        Loader.loadPDF(src).use { d ->
            val form = d.documentCatalog.acroForm ?: throw IllegalArgumentException("This PDF has no form")
            form.needAppearances = true
            for ((n, v) in values) {
                when (val f = form.getField(n)) {
                    is PDCheckBox -> if (v == "1") f.check() else f.unCheck()
                    is PDChoice -> f.setValue(v)
                    is PDTextField -> f.value = v
                    else -> {}
                }
            }
            if (flatten) { try { form.refreshAppearances() } catch (e: Exception) {}; form.flatten() }
            d.save(out)
        }
    }
}
