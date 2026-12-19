package com.inkwave.desktop

import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.common.PDRectangle
import java.io.File

/** Page level work: keep, order, rotate, delete, crop. The source file is never changed. */
object PageOps {
    class Item(val src: Int, val rot: Int = 0)

    /** The new file has exactly the given pages in the given order, each turned by its own extra rotation (multiples of 90). */
    fun edit(src: File, out: File, items: List<Item>) {
        require(items.isNotEmpty()) { "No pages left" }
        Loader.loadPDF(src).use { doc ->
            val total = doc.numberOfPages
            PDDocument().use { nd ->
                for (it in items) {
                    require(it.src in 0 until total) { "Page out of range" }
                    val p = nd.importPage(doc.getPage(it.src))
                    p.rotation = (((p.rotation + it.rot) % 360) + 360) % 360
                }
                nd.save(out)
            }
        }
    }

    /** Trims the page edges. Values are in points (1/72 inch) and are cut from the visible page. Only the view changes, nothing is deleted from the file. */
    fun crop(src: File, out: File, left: Float, top: Float, right: Float, bottom: Float, pages: Set<Int>? = null) {
        Loader.loadPDF(src).use { doc ->
            for (i in 0 until doc.numberOfPages) {
                if (pages != null && i !in pages) continue
                val p = doc.getPage(i)
                val b = p.cropBox
                // the edges as the person sees them, whatever the page rotation is
                var l = left; var t = top; var r = right; var bo = bottom
                when (((p.rotation % 360) + 360) % 360) {
                    90 -> { l = bottom; bo = right; r = top; t = left }
                    180 -> { l = right; r = left; t = bottom; bo = top }
                    270 -> { l = top; t = right; r = bottom; bo = left }
                }
                val nl = b.lowerLeftX + l
                val nb = b.lowerLeftY + bo
                val nr = b.upperRightX - r
                val nt = b.upperRightY - t
                require(nr - nl >= 10f && nt - nb >= 10f) { "Too much is cut" }
                p.cropBox = PDRectangle(nl, nb, nr - nl, nt - nb)
            }
            doc.save(out)
        }
    }
}
