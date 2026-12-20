package com.inkwave.desktop

import com.inkwave.app.SplitPlan
import org.apache.pdfbox.Loader
import org.apache.pdfbox.io.IOUtils
import org.apache.pdfbox.multipdf.PDFMergerUtility
import org.apache.pdfbox.pdmodel.PDDocument
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** The PDF work of the Windows app. Plain JVM with Apache PDFBox, no Android parts, so it can be tested anywhere. */
object PdfOps {
    fun pageCount(f: File): Int = Loader.loadPDF(f).use { it.numberOfPages }

    /** "1-3,5" gives zero based pages 0,1,2,4. Pages outside the file are an error. */
    fun parseRange(text: String, count: Int): List<Int> {
        val out = LinkedHashSet<Int>()
        for (part in text.split(',', ';', ' ').map { it.trim() }.filter { it.isNotEmpty() }) {
            val ab = part.split('-')
            val a = ab[0].toIntOrNull()
            val b = if (ab.size == 1) a else ab.getOrNull(1)?.toIntOrNull()
            require(ab.size <= 2 && a != null && b != null && a >= 1 && b >= a && b <= count) { part }
            for (i in a..b) out.add(i - 1)
        }
        return out.toList()
    }

    /** Joins the files in the given order. The sources are never changed. */
    fun merge(files: List<File>, out: File) {
        require(files.size >= 2) { "Need two or more PDFs" }
        val m = PDFMergerUtility()
        for (f in files) m.addSource(f)
        m.destinationFileName = out.absolutePath
        m.mergeDocuments(IOUtils.createTempFileOnlyStreamCache())
    }

    private fun savePart(doc: PDDocument, from: Int, to: Int, out: File) {
        PDDocument().use { nd ->
            for (i in from..to) nd.importPage(doc.getPage(i))
            nd.save(out)
        }
    }

    /** First page of every top level bookmark, with its title. */
    fun bookmarkStarts(doc: PDDocument): List<Pair<Int, String>> {
        val ol = doc.documentCatalog.documentOutline ?: return emptyList()
        val res = ArrayList<Pair<Int, String>>()
        var item = ol.firstChild
        var guard = 0
        while (item != null && guard++ < 5000) {
            try {
                val pg = item.findDestinationPage(doc)
                val idx = if (pg != null) doc.pages.indexOf(pg) else -1
                if (idx >= 0) res.add(idx to (item.title ?: ""))
            } catch (e: Exception) {
                // a broken bookmark is skipped
            }
            item = item.nextSibling
        }
        return res.distinctBy { it.first }.sortedBy { it.first }
    }

    /** Cuts the PDF into parts and writes them to one zip. Returns the number of parts (0 when nothing was cut). */
    fun splitToZip(src: File, zip: File, base: String, everyN: Int?, byBookmarks: Boolean): Int {
        Loader.loadPDF(src).use { doc ->
            val total = doc.numberOfPages
            val titles = HashMap<Int, String>()
            val parts = if (byBookmarks) {
                val st = bookmarkStarts(doc)
                st.forEach { titles[it.first] = it.second }
                if (st.isEmpty()) emptyList() else SplitPlan.byStarts(total, st.map { it.first })
            } else SplitPlan.everyN(total, everyN ?: 1)
            if (parts.size < 2) return 0
            val tmp = File.createTempFile("inkwave_part", ".pdf")
            try {
                ZipOutputStream(FileOutputStream(zip)).use { z ->
                    for ((i, p) in parts.withIndex()) {
                        savePart(doc, p.from, p.to, tmp)
                        z.putNextEntry(ZipEntry(SplitPlan.partName(base, i, parts.size, titles[p.from])))
                        tmp.inputStream().use { it.copyTo(z) }
                        z.closeEntry()
                    }
                }
            } finally {
                tmp.delete()
            }
            return parts.size
        }
    }
}
