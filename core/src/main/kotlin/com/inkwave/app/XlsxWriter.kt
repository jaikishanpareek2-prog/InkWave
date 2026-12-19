package com.inkwave.app

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Writes a real .xlsx (Excel) file: several sheets, numbers as numbers, bold first rows. No library needed. */
object XlsxWriter {
    class Sheet(val name: String, val rows: List<List<String>>, val boldRows: Set<Int> = emptySet())

    fun sheetName(raw: String, used: MutableSet<String>): String {
        var n = raw.map { if (it in "[]:*?/\\") ' ' else it }.joinToString("").trim().trim('\'').take(31).ifEmpty { "Sheet" }
        var k = 2
        val base = n
        while (!used.add(n.lowercase())) { val suf = " $k"; n = base.take(31 - suf.length) + suf; k++ }
        return n
    }

    private fun col(i: Int): String {
        var n = i
        val sb = StringBuilder()
        do { sb.insert(0, ('A' + n % 26)); n = n / 26 - 1 } while (n >= 0)
        return sb.toString()
    }

    private fun fmt(d: Double): String = if (d == Math.rint(d) && Math.abs(d) < 1e15) d.toLong().toString() else d.toString()

    fun write(sheets: List<Sheet>, out: OutputStream) {
        require(sheets.isNotEmpty())
        val used = HashSet<String>()
        val names = sheets.map { sheetName(it.name, used) }
        ZipOutputStream(out).use { z ->
            fun put(name: String, text: String) { z.putNextEntry(ZipEntry(name)); z.write(text.toByteArray(Charsets.UTF_8)); z.closeEntry() }
            val head = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            val types = StringBuilder("$head<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>")
            for (i in sheets.indices) types.append("<Override PartName=\"/xl/worksheets/sheet${i + 1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>")
            types.append("</Types>")
            put("[Content_Types].xml", types.toString())
            put("_rels/.rels", "$head<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")
            val wb = StringBuilder("$head<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>")
            val rel = StringBuilder("$head<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
            for (i in sheets.indices) {
                wb.append("<sheet name=\"").append(DocxWriter.esc(names[i])).append("\" sheetId=\"${i + 1}\" r:id=\"rId${i + 1}\"/>")
                rel.append("<Relationship Id=\"rId${i + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet${i + 1}.xml\"/>")
            }
            wb.append("</sheets></workbook>")
            rel.append("<Relationship Id=\"rIdSt\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/></Relationships>")
            put("xl/workbook.xml", wb.toString())
            put("xl/_rels/workbook.xml.rels", rel.toString())
            put("xl/styles.xml", "$head<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts><fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill></fills><borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs><cellXfs count=\"2\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/><xf numFmtId=\"0\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/></cellXfs></styleSheet>")
            for ((si, sh) in sheets.withIndex()) {
                val width = sh.rows.maxOfOrNull { it.size } ?: 0
                val sb = StringBuilder("$head<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
                if (width > 0) {
                    sb.append("<cols>")
                    for (c in 0 until width) {
                        val m = sh.rows.maxOf { it.getOrNull(c)?.length ?: 0 }
                        sb.append("<col min=\"${c + 1}\" max=\"${c + 1}\" width=\"${(m + 2).coerceIn(8, 60)}\" customWidth=\"1\"/>")
                    }
                    sb.append("</cols>")
                }
                sb.append("<sheetData>")
                for ((ri, r) in sh.rows.withIndex()) {
                    sb.append("<row r=\"${ri + 1}\">")
                    val style = if (ri in sh.boldRows) " s=\"1\"" else ""
                    for ((ci, cell) in r.withIndex()) {
                        if (cell.isEmpty()) continue
                        val ref = col(ci) + (ri + 1)
                        val num = TableDetect.number(cell)
                        if (num != null) sb.append("<c r=\"$ref\"$style><v>${fmt(num)}</v></c>")
                        else sb.append("<c r=\"$ref\" t=\"inlineStr\"$style><is><t xml:space=\"preserve\">${DocxWriter.esc(cell)}</t></is></c>")
                    }
                    sb.append("</row>")
                }
                sb.append("</sheetData></worksheet>")
                put("xl/worksheets/sheet${si + 1}.xml", sb.toString())
            }
        }
    }
}
