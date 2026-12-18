package com.inkwave.app

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Writes a real .docx (Word) file with headings, bold text, pictures and page breaks. No library needed. */
object DocxWriter {
    class Run(val text: String, val bold: Boolean = false, val italic: Boolean = false)

    sealed class Block {
        /** [heading] 0 = normal text, 1 to 3 = Heading 1 to 3. */
        class Para(val runs: List<Run>, val heading: Int = 0) : Block()
        class Picture(val bytes: ByteArray, val ext: String, val widthPx: Int, val heightPx: Int) : Block()
        object PageBreak : Block()
    }

    private const val NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" " +
        "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" " +
        "xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\" " +
        "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" " +
        "xmlns:pic=\"http://schemas.openxmlformats.org/drawingml/2006/picture\""

    // Usable page width in EMU (A4 with 2.5 cm margins is about 16 cm).
    private const val MAX_W = 5_760_000L
    private const val MAX_H = 7_900_000L

    fun esc(s: String): String {
        val sb = StringBuilder(s.length + 8)
        for (ch in s) {
            when {
                ch == '&' -> sb.append("&amp;")
                ch == '<' -> sb.append("&lt;")
                ch == '>' -> sb.append("&gt;")
                ch == '"' -> sb.append("&quot;")
                ch == '\t' || ch == '\n' || ch == '\r' || ch.code >= 0x20 && ch.code != 0xFFFE && ch.code != 0xFFFF && ch !in '\uD800'..'\uDFFF' -> sb.append(ch)
                ch in '\uD800'..'\uDFFF' -> sb.append(ch)
                else -> {}
            }
        }
        return sb.toString()
    }

    fun write(blocks: List<Block>, out: OutputStream) {
        val body = StringBuilder()
        val media = ArrayList<Pair<String, ByteArray>>()
        for (b in blocks) {
            when (b) {
                is Block.Para -> {
                    body.append("<w:p>")
                    if (b.heading in 1..3) body.append("<w:pPr><w:pStyle w:val=\"Heading${b.heading}\"/></w:pPr>")
                    for (r in b.runs) {
                        if (r.text.isEmpty()) continue
                        body.append("<w:r>")
                        if (r.bold || r.italic) {
                            body.append("<w:rPr>")
                            if (r.bold) body.append("<w:b/>")
                            if (r.italic) body.append("<w:i/>")
                            body.append("</w:rPr>")
                        }
                        body.append("<w:t xml:space=\"preserve\">").append(esc(r.text)).append("</w:t></w:r>")
                    }
                    body.append("</w:p>")
                }
                is Block.PageBreak -> body.append("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>")
                is Block.Picture -> {
                    val n = media.size + 1
                    val ext = if (b.ext == "png") "png" else "jpeg"
                    media.add("image$n.$ext" to b.bytes)
                    var w = maxOf(1, b.widthPx) * 9525L
                    var h = maxOf(1, b.heightPx) * 9525L
                    if (w > MAX_W) { h = h * MAX_W / w; w = MAX_W }
                    if (h > MAX_H) { w = w * MAX_H / h; h = MAX_H }
                    body.append("<w:p><w:r><w:drawing><wp:inline distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\">")
                    body.append("<wp:extent cx=\"$w\" cy=\"$h\"/><wp:docPr id=\"$n\" name=\"Picture $n\"/>")
                    body.append("<a:graphic><a:graphicData uri=\"http://schemas.openxmlformats.org/drawingml/2006/picture\">")
                    body.append("<pic:pic><pic:nvPicPr><pic:cNvPr id=\"$n\" name=\"image$n.$ext\"/><pic:cNvPicPr/></pic:nvPicPr>")
                    body.append("<pic:blipFill><a:blip r:embed=\"rIdImg$n\"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>")
                    body.append("<pic:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"$w\" cy=\"$h\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></pic:spPr>")
                    body.append("</pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>")
                }
            }
        }
        if (body.isEmpty()) body.append("<w:p/>")
        val doc = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><w:document $NS><w:body>$body" +
            "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/><w:pgMar w:top=\"1418\" w:right=\"1418\" w:bottom=\"1418\" w:left=\"1418\" w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/></w:sectPr></w:body></w:document>"
        val rels = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
        rels.append("<Relationship Id=\"rIdSt\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>")
        for ((i, m) in media.withIndex()) {
            rels.append("<Relationship Id=\"rIdImg${i + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"media/${m.first}\"/>")
        }
        rels.append("</Relationships>")
        val types = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
            "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
            "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
            "<Default Extension=\"png\" ContentType=\"image/png\"/><Default Extension=\"jpeg\" ContentType=\"image/jpeg\"/>" +
            "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>" +
            "<Override PartName=\"/word/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/></Types>"
        val root = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>"
        ZipOutputStream(out).use { z ->
            fun put(name: String, data: ByteArray) { z.putNextEntry(ZipEntry(name)); z.write(data); z.closeEntry() }
            put("[Content_Types].xml", types.toByteArray(Charsets.UTF_8))
            put("_rels/.rels", root.toByteArray(Charsets.UTF_8))
            put("word/document.xml", doc.toByteArray(Charsets.UTF_8))
            put("word/_rels/document.xml.rels", rels.toString().toByteArray(Charsets.UTF_8))
            put("word/styles.xml", STYLES.toByteArray(Charsets.UTF_8))
            for (m in media) put("word/media/${m.first}", m.second)
        }
    }

    private fun style(id: String, name: String, sizeHalfPt: Int, bold: Boolean, before: Int, after: Int, outline: Int): String =
        "<w:style w:type=\"paragraph\" w:styleId=\"$id\"><w:name w:val=\"$name\"/><w:basedOn w:val=\"Normal\"/><w:next w:val=\"Normal\"/><w:qFormat/>" +
            "<w:pPr><w:keepNext/><w:spacing w:before=\"$before\" w:after=\"$after\"/><w:outlineLvl w:val=\"$outline\"/></w:pPr>" +
            "<w:rPr>${if (bold) "<w:b/>" else ""}<w:sz w:val=\"$sizeHalfPt\"/></w:rPr></w:style>"

    private val STYLES = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><w:styles xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">" +
        "<w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\" w:cs=\"Calibri\" w:eastAsia=\"Calibri\"/><w:sz w:val=\"22\"/></w:rPr></w:rPrDefault>" +
        "<w:pPrDefault><w:pPr><w:spacing w:after=\"120\" w:line=\"264\" w:lineRule=\"auto\"/></w:pPr></w:pPrDefault></w:docDefaults>" +
        "<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/><w:qFormat/></w:style>" +
        style("Heading1", "heading 1", 36, true, 360, 140, 0) +
        style("Heading2", "heading 2", 30, true, 280, 120, 1) +
        style("Heading3", "heading 3", 26, true, 200, 100, 2) +
        "</w:styles>"
}
