package com.inkwave.desktop

import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDFont
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
import org.apache.pdfbox.pdmodel.graphics.state.RenderingMode
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory

/** Word and Excel files to PDF. LibreOffice is used when it is installed, otherwise a built in reader draws the file. */
object OfficeOps {
    // ---------- model ----------
    class Run(val text: String, val bold: Boolean, val italic: Boolean, val size: Float)
    sealed class Block {
        class Para(val runs: List<Run>, val heading: Int, val bullet: Boolean) : Block()
        class Table(val rows: List<List<String>>, val widths: List<Float>) : Block()
        class Pic(val bytes: ByteArray, val w: Float, val h: Float) : Block()
    }
    class Sheet(val name: String, val rows: List<List<String>>, val colChars: Map<Int, Float>)

    private const val MAX_ENTRY = 40L * 1024 * 1024

    private fun xml(b: ByteArray): Element {
        val f = DocumentBuilderFactory.newInstance()
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        f.isNamespaceAware = false
        f.isXIncludeAware = false
        f.isExpandEntityReferences = false
        return f.newDocumentBuilder().parse(ByteArrayInputStream(b)).documentElement
    }

    private const val MAX_TOTAL = 200L * 1024 * 1024
    private const val MAX_PIXELS = 50_000_000L
    private val spent = ThreadLocal.withInitial { 0L }

    /** Reads one entry. The real number of bytes is counted, not the size the file claims. */
    private fun entry(z: ZipFile, name: String): ByteArray? {
        val e = z.getEntry(name) ?: return null
        if (e.size > MAX_ENTRY) throw IllegalArgumentException("too big")
        val out = java.io.ByteArrayOutputStream()
        z.getInputStream(e).use { ins ->
            val buf = ByteArray(16 * 1024)
            var n: Int
            var total = 0L
            while (ins.read(buf).also { n = it } > 0) {
                total += n
                if (total > MAX_ENTRY) throw IllegalArgumentException("too big")
                out.write(buf, 0, n)
            }
            spent.set(spent.get() + total)
            if (spent.get() > MAX_TOTAL) throw IllegalArgumentException("too big")
        }
        return out.toByteArray()
    }

    /** Decodes a picture only when its size is sane, so a tiny file cannot unpack into gigabytes. */
    private fun decodeImage(bytes: ByteArray): java.awt.image.BufferedImage? = try {
        javax.imageio.ImageIO.createImageInputStream(ByteArrayInputStream(bytes)).use { iis ->
            val readers = javax.imageio.ImageIO.getImageReaders(iis)
            if (!readers.hasNext()) null
            else {
                val r = readers.next()
                try {
                    r.setInput(iis)
                    if (r.getWidth(0).toLong() * r.getHeight(0) > MAX_PIXELS) null else r.read(0)
                } finally { r.dispose() }
            }
        }
    } catch (e: Exception) { null }

    private fun kids(e: Element, tag: String): List<Element> {
        val out = ArrayList<Element>(); var n: Node? = e.firstChild
        while (n != null) { if (n is Element && n.tagName == tag) out.add(n); n = n.nextSibling }
        return out
    }
    private fun kid(e: Element, tag: String): Element? = kids(e, tag).firstOrNull()
    private fun on(e: Element?): Boolean = e != null && e.getAttribute("w:val") != "0" && e.getAttribute("w:val") != "false"

    // ---------- docx ----------
    fun readDocx(f: File): List<Block> = ZipFile(f).use { z ->
        spent.set(0L)
        val doc = xml(entry(z, "word/document.xml") ?: throw IllegalArgumentException("not a Word file"))
        val body = kid(doc, "w:body") ?: throw IllegalArgumentException("empty")
        val rels = HashMap<String, String>()
        entry(z, "word/_rels/document.xml.rels")?.let { b ->
            val r = xml(b); val all = r.getElementsByTagName("Relationship")
            for (i in 0 until all.length) (all.item(i) as Element).let { rels[it.getAttribute("Id")] = it.getAttribute("Target") }
        }
        val out = ArrayList<Block>()
        fun para(p: Element) {
            val ppr = kid(p, "w:pPr")
            val style = kid(ppr ?: p, "w:pStyle")?.getAttribute("w:val") ?: ""
            val heading = Regex("(?i)heading(\\d)").find(style)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 3) ?: if (style.equals("Title", true)) 1 else 0
            val bullet = ppr?.let { kid(it, "w:numPr") } != null
            val runs = ArrayList<Run>()
            fun walk(e: Element) {
                var n: Node? = e.firstChild
                while (n != null) {
                    if (n is Element) when (n.tagName) {
                        "w:r" -> {
                            val rpr = kid(n, "w:rPr")
                            val sz = rpr?.let { kid(it, "w:sz") }?.getAttribute("w:val")?.toFloatOrNull()?.div(2f) ?: 0f
                            val sb = StringBuilder()
                            var c: Node? = n.firstChild
                            while (c != null) {
                                if (c is Element) when (c.tagName) { "w:t" -> sb.append(c.textContent); "w:tab" -> sb.append("    "); "w:br" -> sb.append('\n') }
                                c = c.nextSibling
                            }
                            if (sb.isNotEmpty()) runs.add(Run(sb.toString(), on(rpr?.let { kid(it, "w:b") }), on(rpr?.let { kid(it, "w:i") }), sz))
                            val pics = n.getElementsByTagName("a:blip")
                            for (i in 0 until pics.length) {
                                val id = (pics.item(i) as Element).getAttribute("r:embed")
                                val t = rels[id] ?: continue
                                val bytes = try { entry(z, "word/" + t.removePrefix("/word/").removePrefix("word/")) } catch (e: Exception) { null } ?: continue
                                val img = decodeImage(bytes) ?: continue
                                if (runs.isNotEmpty() || out.isNotEmpty()) {
                                    out.add(Block.Para(runs.toList(), heading, bullet)); runs.clear()
                                }
                                out.add(Block.Pic(bytes, img.width * 0.75f, img.height * 0.75f))
                            }
                        }
                        "w:hyperlink", "w:smartTag", "w:ins" -> walk(n)
                    }
                    n = n.nextSibling
                }
            }
            walk(p)
            if (runs.isNotEmpty() || heading == 0) out.add(Block.Para(runs, heading, bullet))
        }
        fun table(t: Element) {
            val rows = kids(t, "w:tr").map { tr -> kids(tr, "w:tc").map { tc -> kids(tc, "w:p").joinToString("\n") { p -> p.getElementsByTagName("w:t").let { l -> (0 until l.length).joinToString("") { l.item(it).textContent } } } } }
            val grid = kid(t, "w:tblGrid")?.let { g -> kids(g, "w:gridCol").map { it.getAttribute("w:w").toFloatOrNull() ?: 1f } } ?: emptyList()
            if (rows.isNotEmpty()) out.add(Block.Table(rows, grid))
        }
        var n: Node? = body.firstChild
        while (n != null) {
            if (n is Element) when (n.tagName) { "w:p" -> para(n); "w:tbl" -> table(n) }
            n = n.nextSibling
        }
        out
    }

    // ---------- xlsx ----------
    fun readXlsx(f: File): List<Sheet> = ZipFile(f).use { z ->
        spent.set(0L)
        val wb = xml(entry(z, "xl/workbook.xml") ?: throw IllegalArgumentException("not an Excel file"))
        val shared = ArrayList<String>()
        entry(z, "xl/sharedStrings.xml")?.let { b ->
            val si = xml(b).getElementsByTagName("si")
            for (i in 0 until si.length) { val t = (si.item(i) as Element).getElementsByTagName("t"); shared.add((0 until t.length).joinToString("") { t.item(it).textContent }) }
        }
        val rels = HashMap<String, String>()
        entry(z, "xl/_rels/workbook.xml.rels")?.let { b ->
            val all = xml(b).getElementsByTagName("Relationship")
            for (i in 0 until all.length) (all.item(i) as Element).let { rels[it.getAttribute("Id")] = it.getAttribute("Target") }
        }
        val out = ArrayList<Sheet>()
        val sheets = wb.getElementsByTagName("sheet")
        for (i in 0 until sheets.length) {
            val s = sheets.item(i) as Element
            val target = rels[s.getAttribute("r:id")] ?: "worksheets/sheet${i + 1}.xml"
            val data = entry(z, "xl/" + target.removePrefix("/xl/")) ?: continue
            val root = xml(data)
            val cells = root.getElementsByTagName("c")
            val grid = java.util.TreeMap<Int, java.util.TreeMap<Int, String>>()
            var maxCol = 0
            for (k in 0 until cells.length) {
                val c = cells.item(k) as Element
                val ref = c.getAttribute("r")
                val m = Regex("([A-Z]+)(\\d+)").matchEntire(ref) ?: continue
                val col = m.groupValues[1].fold(0) { a, ch -> a * 26 + (ch - 'A' + 1) } - 1
                val row = m.groupValues[2].toInt() - 1
                if (col > 200 || row > 100000) continue
                val v = c.getElementsByTagName("v").let { if (it.length > 0) it.item(0).textContent else "" }
                val text = when (c.getAttribute("t")) {
                    "s" -> shared.getOrNull(v.toIntOrNull() ?: -1) ?: ""
                    "inlineStr" -> c.getElementsByTagName("t").let { t -> (0 until t.length).joinToString("") { t.item(it).textContent } }
                    "b" -> if (v == "1") "TRUE" else "FALSE"
                    else -> v.toDoubleOrNull()?.let { d -> if (d == Math.rint(d) && Math.abs(d) < 1e15) d.toLong().toString() else try { java.math.BigDecimal(v.trim()).stripTrailingZeros().toPlainString() } catch (e: Exception) { d.toString() } } ?: v
                }
                if (text.isNotEmpty()) { grid.getOrPut(row) { java.util.TreeMap() }[col] = text; maxCol = maxOf(maxCol, col) }
            }
            val rows = ArrayList<List<String>>()
            var last = -1
            for ((r, cs) in grid) { while (last + 1 < r && rows.size < 20000) { rows.add(emptyList()); last++ }; rows.add((0..maxCol).map { cs[it] ?: "" }); last = r }
            val cw = HashMap<Int, Float>()
            val cols = root.getElementsByTagName("col")
            for (k in 0 until cols.length) { val c = cols.item(k) as Element; val w = c.getAttribute("width").toFloatOrNull() ?: continue; for (x in (c.getAttribute("min").toIntOrNull() ?: continue)..minOf(c.getAttribute("max").toIntOrNull() ?: 0, 200)) cw[x - 1] = w }
            if (rows.isNotEmpty()) out.add(Sheet(s.getAttribute("name"), rows, cw))
        }
        out
    }

    // ---------- drawing ----------
    private class Pager(val doc: PDDocument, val size: PDRectangle, val margin: Float) {
        var page: PDPage? = null; var cs: PDPageContentStream? = null; var y = 0f
        fun fresh() { cs?.close(); page = PDPage(size).also { doc.addPage(it) }; cs = PDPageContentStream(doc, page!!); y = size.height - margin }
        fun need(h: Float) { if (page == null || y - h < margin) fresh() }
        fun close() { cs?.close() }
    }

    private fun wrap(font: PDFont, text0: String, size: Float, width: Float): List<String> {
        val out = ArrayList<String>()
        val text = StampOps.safe(font, text0)
        for (para in text.split('\n')) {
            var line = ""
            for (w in para.split(' ')) {
                val t = if (line.isEmpty()) w else "$line $w"
                if (line.isNotEmpty() && font.getStringWidth(t) / 1000f * size > width) { out.add(line); line = w } else line = t
                while (font.getStringWidth(line) / 1000f * size > width && line.length > 1) {
                    var k = line.length - 1
                    while (k > 1 && font.getStringWidth(line.substring(0, k)) / 1000f * size > width) k--
                    out.add(line.substring(0, k)); line = line.substring(k)
                }
            }
            out.add(line)
        }
        return out
    }

    private fun text(cs: PDPageContentStream, font: PDFont, s: String, size: Float, x: Float, y: Float, bold: Boolean) {
        val t = StampOps.safe(font, s)
        if (t.isEmpty()) return
        cs.beginText(); cs.setFont(font, size); cs.setNonStrokingColor(0.05f, 0.05f, 0.05f)
        if (bold) { cs.setRenderingMode(RenderingMode.FILL_STROKE); cs.setStrokingColor(0.05f, 0.05f, 0.05f); cs.setLineWidth(size * 0.03f) }
        cs.newLineAtOffset(x, y); cs.showText(t); cs.endText()
    }

    fun docxToPdf(src: File, out: File) {
        val blocks = readDocx(src)
        require(blocks.isNotEmpty()) { "empty" }
        PDDocument().use { doc ->
            val font = StampOps.font(doc)
            val pg = Pager(doc, PDRectangle.A4, 56f)
            val width = PDRectangle.A4.width - 112f
            for (b in blocks) when (b) {
                is Block.Para -> {
                    val base = when (b.heading) { 1 -> 20f; 2 -> 16f; 3 -> 13.5f; else -> 11f }
                    val indent = if (b.bullet) 16f else 0f
                    val plain = b.runs.joinToString("") { it.text }
                    if (plain.isBlank()) { pg.need(base); pg.y -= base; continue }
                    val size = (b.runs.firstOrNull { it.size > 0 }?.size ?: base).let { if (b.heading > 0) base else it.coerceIn(6f, 40f) }
                    val bold = b.heading > 0 || b.runs.all { it.bold }
                    val lines = wrap(font, (if (b.bullet) "• " else "") + plain, size, width - indent)
                    pg.need(size * 1.3f * minOf(lines.size, 2))
                    for ((i, l) in lines.withIndex()) {
                        pg.need(size * 1.3f)
                        pg.y -= size * 1.2f
                        text(pg.cs!!, font, l, size, 56f + indent + (if (b.bullet && i > 0) 10f else 0f), pg.y, bold)
                    }
                    pg.y -= size * (if (b.heading > 0) 0.6f else 0.45f)
                }
                is Block.Pic -> {
                    val s = minOf(1f, width / b.w, 600f / b.h)
                    val w = b.w * s; val h = b.h * s
                    pg.need(h)
                    val img = PDImageXObject.createFromByteArray(doc, b.bytes, "img")
                    pg.y -= h
                    pg.cs!!.drawImage(img, 56f, pg.y, w, h)
                    pg.y -= 8f
                }
                is Block.Table -> {
                    val cols = b.rows.maxOf { it.size }.coerceAtLeast(1)
                    val gw = if (b.widths.size == cols) b.widths else List(cols) { 1f }
                    val tot = gw.sum()
                    val cw = gw.map { it / tot * width }
                    val size = 9.5f
                    for (row in b.rows) {
                        val cells = (0 until cols).map { c -> wrap(font, row.getOrElse(c) { "" }, size, cw[c] - 8f) }
                        val h = cells.maxOf { it.size } * size * 1.25f + 6f
                        pg.need(h)
                        var x = 56f
                        pg.cs!!.setStrokingColor(0.55f, 0.55f, 0.55f); pg.cs!!.setLineWidth(0.5f)
                        for (c in 0 until cols) {
                            pg.cs!!.addRect(x, pg.y - h, cw[c], h); pg.cs!!.stroke()
                            for ((i, l) in cells[c].withIndex()) text(pg.cs!!, font, l, size, x + 4f, pg.y - 4f - size * (i + 1) * 1.15f, false)
                            x += cw[c]
                        }
                        pg.y -= h
                    }
                    pg.y -= 8f
                }
            }
            pg.close()
            doc.save(out)
        }
    }

    fun xlsxToPdf(src: File, out: File) {
        val sheets = readXlsx(src)
        require(sheets.isNotEmpty()) { "empty" }
        PDDocument().use { doc ->
            val font = StampOps.font(doc)
            val size = PDRectangle(PDRectangle.A4.height, PDRectangle.A4.width)
            val pg = Pager(doc, size, 36f)
            val avail = size.width - 72f
            val fs = 9f
            for (sh in sheets) {
                pg.fresh()
                text(pg.cs!!, font, sh.name, 13f, 36f, pg.y - 13f, true); pg.y -= 26f
                val cols = sh.rows.maxOf { it.size }
                val widths = (0 until cols).map { c ->
                    val chars = sh.colChars[c] ?: (sh.rows.take(300).maxOf { (it.getOrNull(c) ?: "").length }.coerceIn(3, 40) + 1f)
                    chars.coerceIn(3f, 60f) * fs * 0.52f
                }
                // columns go on to the next group of pages when they are wider than the paper
                val groups = ArrayList<IntRange>(); var s = 0; var acc = 0f
                for (c in 0 until cols) { if (acc + widths[c] > avail && c > s) { groups.add(s until c); s = c; acc = 0f }; acc += widths[c] }
                groups.add(s until cols)
                for ((gi, g) in groups.withIndex()) {
                    if (gi > 0) { pg.fresh() }
                    for (row in sh.rows) {
                        val cells = g.map { c -> wrap(font, row.getOrElse(c) { "" }, fs, widths[c] - 6f).take(3) }
                        val h = cells.maxOf { it.size } * fs * 1.2f + 5f
                        pg.need(h)
                        var x = 36f
                        pg.cs!!.setStrokingColor(0.75f, 0.75f, 0.75f); pg.cs!!.setLineWidth(0.4f)
                        for ((k, c) in g.withIndex()) {
                            pg.cs!!.addRect(x, pg.y - h, widths[c], h); pg.cs!!.stroke()
                            for ((i, l) in cells[k].withIndex()) text(pg.cs!!, font, l, fs, x + 3f, pg.y - 3f - fs * (i + 1) * 1.1f, false)
                            x += widths[c]
                        }
                        pg.y -= h
                    }
                }
            }
            pg.close()
            doc.save(out)
        }
    }

    // ---------- LibreOffice ----------
    fun libreOffice(): File? {
        val roots = listOfNotNull(System.getenv("ProgramFiles"), System.getenv("ProgramFiles(x86)"))
        return (roots.map { File(it, "LibreOffice/program/soffice.exe") } + listOf(File("/usr/bin/soffice"))).firstOrNull { it.isFile }
    }

    fun viaLibreOffice(src: File, out: File): Boolean {
        val lo = libreOffice() ?: return false
        val dir = java.nio.file.Files.createTempDirectory("ink_lo").toFile()
        val prof = java.nio.file.Files.createTempDirectory("ink_lop").toFile()
        return try {
            val p = ProcessBuilder(lo.absolutePath, "-env:UserInstallation=file:///" + prof.absolutePath.replace('\\', '/'), "--headless", "--convert-to", "pdf", "--outdir", dir.absolutePath, src.absolutePath).redirectErrorStream(true).start()
            Thread { try { p.inputStream.readAllBytes() } catch (e: Exception) { } }.also { it.isDaemon = true }.start()
            if (!p.waitFor(120, java.util.concurrent.TimeUnit.SECONDS)) { p.descendants().forEach { it.destroyForcibly() }; p.destroyForcibly(); false }
            else File(dir, src.nameWithoutExtension + ".pdf").takeIf { it.isFile && it.length() > 100 }?.let { it.copyTo(out, true); true } ?: false
        } finally { dir.deleteRecursively(); prof.deleteRecursively() }
    }

    /** docx or xlsx to PDF. Returns true when LibreOffice made it, false when the built in reader did. */
    fun toPdf(src: File, out: File): Boolean {
        val ext = src.extension.lowercase()
        require(ext == "docx" || ext == "xlsx") { "Only .docx and .xlsx files" }
        if (viaLibreOffice(src, out)) return true
        if (ext == "docx") docxToPdf(src, out) else xlsxToPdf(src, out)
        return false
    }
}
