package com.inkwave.desktop

import com.inkwave.app.DiffLogic
import com.inkwave.app.OutlineLogic
import com.inkwave.app.PageCompareLogic
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode
import org.apache.pdfbox.rendering.PDFRenderer
import org.apache.pdfbox.text.PDFTextStripper
import org.apache.pdfbox.text.TextPosition
import java.awt.image.BufferedImage
import java.io.File

/** Bookmarks, comparing, finding blank and repeated pages, and fixing forms. */
object CheckOps {
    // ---------- clean up pages ----------

    /** Blank pages and pages that repeat an earlier one. level 0 strict, 1 normal, 2 loose. */
    fun findBlankAndRepeats(src: File, level: Int, blanks: Boolean, repeats: Boolean): List<PageCompareLogic.Finding> {
        Loader.loadPDF(src).use { doc ->
            val n = minOf(doc.numberOfPages, PageCompareLogic.MAX_PAGES)
            val r = PDFRenderer(doc)
            val inks = ArrayList<PageCompareLogic.PageInk>()
            for (i in 0 until n) {
                val big = r.renderImage(i, 0.4f)
                val small = BufferedImage(PageCompareLogic.W, PageCompareLogic.H, BufferedImage.TYPE_BYTE_GRAY)
                val g = small.createGraphics()
                g.drawImage(big.getScaledInstance(PageCompareLogic.W, PageCompareLogic.H, java.awt.Image.SCALE_AREA_AVERAGING), 0, 0, null)
                g.dispose()
                val px = ByteArray(PageCompareLogic.W * PageCompareLogic.H)
                small.raster.getDataElements(0, 0, PageCompareLogic.W, PageCompareLogic.H, px)
                inks.add(PageCompareLogic.from(px))
            }
            return PageCompareLogic.find(inks, level, blanks, repeats)
        }
    }

    /** Saves the file without the given pages. */
    fun removePages(src: File, out: File, remove: Set<Int>) {
        val n = PdfOps.pageCount(src)
        val keep = (0 until n).filter { it !in remove }
        require(keep.isNotEmpty()) { "Every page would be removed" }
        PageOps.edit(src, out, keep.map { PageOps.Item(it) })
    }

    // ---------- compare ----------

    private class Words : PDFTextStripper() {
        val list = ArrayList<DiffLogic.Tok>()
        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
            val t = text ?: return
            for (w in t.split(Regex("\\s+"))) if (w.isNotEmpty()) list.add(DiffLogic.Tok(w, currentPageNo - 1, 0f, 0f, 0f, 0f))
        }
    }

    fun words(src: File): List<DiffLogic.Tok> = Loader.loadPDF(src).use { d ->
        val w = Words()
        w.sortByPosition = true
        w.getText(d)
        w.list
    }

    class Compared(val report: String, val changes: Int, val added: Int, val removed: Int)

    /** Compares the words of two PDFs. A scan has no words, so it says so. */
    fun compare(oldF: File, newF: File, ru: Boolean): Compared {
        val a = words(oldF)
        val b = words(newF)
        require(a.isNotEmpty() && b.isNotEmpty()) { "no text" }
        val res = DiffLogic.diff(a.map { it.text }, b.map { it.text })
        val rep = DiffLogic.report(oldF.name, newF.name, a, b, res.hunks, res.tooMany, ru)
        return Compared(rep, res.hunks.size, DiffLogic.addedWords(res.hunks), DiffLogic.removedWords(res.hunks))
    }

    // ---------- bookmarks ----------

    fun readBookmarks(src: File): List<OutlineLogic.Entry> = Loader.loadPDF(src).use { doc ->
        val out = ArrayList<OutlineLogic.Entry>()
        fun walk(node: PDOutlineNode?, level: Int) {
            var item: PDOutlineItem? = node?.firstChild
            var guard = 0
            while (item != null && guard++ < 5000) {
                val idx = try { item.findDestinationPage(doc)?.let { doc.pages.indexOf(it) } ?: -1 } catch (e: Exception) { -1 }
                out.add(OutlineLogic.Entry(item.title ?: "", maxOf(0, idx), level))
                if (level < OutlineLogic.MAX_LEVEL) walk(item, level + 1)
                item = item.nextSibling
            }
        }
        walk(doc.documentCatalog.documentOutline, 0)
        out
    }

    /** Writes the list as the bookmark tree. Levels must not jump more than one step; the list is tidied first. */
    fun writeBookmarks(src: File, out: File, entries: List<OutlineLogic.Entry>) {
        Loader.loadPDF(src).use { doc ->
            val list = OutlineLogic.normalize(entries)
            if (list.isEmpty()) {
                doc.documentCatalog.documentOutline = null
            } else {
                val root = PDDocumentOutline()
                val stack = ArrayList<PDOutlineNode>()
                stack.add(root)
                for (e in list) {
                    val item = PDOutlineItem()
                    item.title = e.title
                    val d = PDPageFitDestination()
                    d.page = doc.getPage(e.page.coerceIn(0, doc.numberOfPages - 1))
                    item.destination = d
                    while (stack.size > e.level + 1) stack.removeAt(stack.size - 1)
                    stack.last().addLast(item)
                    stack.add(item)
                }
                root.openNode()
                doc.documentCatalog.documentOutline = root
            }
            doc.save(out)
        }
    }

    // ---------- flatten and fix ----------

    /** Opens the file with the forgiving reader and writes it again, which rebuilds a damaged file. With [flatten] the form fields become fixed text. Returns how many fields were flattened. */
    fun flattenAndFix(src: File, out: File, flatten: Boolean): Int {
        Loader.loadPDF(src).use { doc ->
            var n = 0
            val form = doc.documentCatalog.acroForm
            if (flatten && form != null) {
                n = form.fields.size
                try { form.refreshAppearances() } catch (e: Exception) { /* fields without a look keep what they have */ }
                form.flatten()
            }
            doc.save(out)
            return n
        }
    }
}
