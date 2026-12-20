package com.inkwave.desktop

import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDDocumentNameDictionary
import org.apache.pdfbox.pdmodel.PDEmbeddedFilesNameTreeNode
import org.apache.pdfbox.pdmodel.PDResources
import org.apache.pdfbox.pdmodel.common.filespecification.PDComplexFileSpecification
import org.apache.pdfbox.pdmodel.common.filespecification.PDEmbeddedFile
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
import org.apache.pdfbox.text.PDFTextStripper
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO

/** Text, pictures and files inside a PDF. */
object ContentOps {
    /** All the text, in reading order, page by page. */
    fun extractText(src: File, out: File): Int {
        Loader.loadPDF(src).use { doc ->
            val s = PDFTextStripper()
            s.sortByPosition = true
            val t = s.getText(doc)
            out.writeText(t, Charsets.UTF_8)
            return t.count { !it.isWhitespace() }
        }
    }

    /** Every picture of the PDF to one zip (png). Small icons are skipped. Returns how many were saved. */
    fun extractPictures(src: File, zip: File): Int {
        var n = 0
        Loader.loadPDF(src).use { doc ->
            ZipOutputStream(FileOutputStream(zip)).use { z ->
                val seen = HashSet<Any>()
                fun walk(res: PDResources?, depth: Int) {
                    if (res == null || depth > 3) return
                    for (name in res.xObjectNames) {
                        val x = try { res.getXObject(name) } catch (e: Exception) { continue }
                        if (x is PDFormXObject) { if (seen.add(x.cosObject)) walk(x.resources, depth + 1) }
                        else if (x is PDImageXObject && seen.add(x.cosObject) && x.width >= 32 && x.height >= 32) {
                            try {
                                val bi = x.image
                                n++
                                z.putNextEntry(ZipEntry("picture-%03d.png".format(n)))
                                ImageIO.write(bi, "png", z)
                                z.closeEntry()
                            } catch (e: Exception) { n-- }
                        }
                    }
                }
                for (p in doc.pages) walk(p.resources, 0)
            }
        }
        return n
    }

    class Attached(val name: String, val size: Long)

    private fun collect(node: PDEmbeddedFilesNameTreeNode?, into: MutableMap<String, PDComplexFileSpecification>) {
        if (node == null) return
        node.names?.let { into.putAll(it) }
        node.kids?.forEach { collect(it as PDEmbeddedFilesNameTreeNode?, into) }
    }

    private fun all(doc: PDDocument): Map<String, PDComplexFileSpecification> {
        val m = LinkedHashMap<String, PDComplexFileSpecification>()
        collect(doc.documentCatalog.names?.embeddedFiles, m)
        return m
    }

    fun listAttachments(src: File): List<Attached> = Loader.loadPDF(src).use { d ->
        all(d).map { (k, v) -> Attached(v.filename ?: k, v.embeddedFile?.size?.toLong() ?: 0L) }
    }

    /** Saves every attached file into one zip. Returns how many. */
    fun saveAttachments(src: File, zip: File): Int {
        var n = 0
        Loader.loadPDF(src).use { d ->
            ZipOutputStream(FileOutputStream(zip)).use { z ->
                val used = HashSet<String>()
                for ((k, v) in all(d)) {
                    val ef: PDEmbeddedFile = v.embeddedFileUnicode ?: v.embeddedFile ?: continue
                    var name = (v.fileUnicode ?: v.filename ?: k).replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "file" }
                    var c = 2
                    val base = name
                    while (!used.add(name)) name = "$c-$base".also { c++ }
                    z.putNextEntry(ZipEntry(name))
                    z.write(ef.toByteArray())
                    z.closeEntry()
                    n++
                }
            }
        }
        return n
    }

    /** Adds files inside the PDF. The PDF only grows by the size of the files. */
    fun addAttachments(src: File, out: File, files: List<File>) {
        require(files.isNotEmpty()) { "No files" }
        Loader.loadPDF(src).use { d ->
            val existing = all(d).toMutableMap()
            for (f in files) {
                val spec = PDComplexFileSpecification()
                spec.file = f.name
                spec.fileUnicode = f.name
                val ef = f.inputStream().use { PDEmbeddedFile(d, it) }
                ef.size = f.length().toInt()
                spec.embeddedFile = ef
                spec.embeddedFileUnicode = ef
                var key = f.name
                var c = 2
                while (existing.containsKey(key)) key = "${c++}-${f.name}"
                existing[key] = spec
            }
            val names = d.documentCatalog.names ?: PDDocumentNameDictionary(d.documentCatalog).also { d.documentCatalog.names = it }
            val tree = PDEmbeddedFilesNameTreeNode()
            tree.names = existing
            names.embeddedFiles = tree
            d.save(out)
        }
    }
}
