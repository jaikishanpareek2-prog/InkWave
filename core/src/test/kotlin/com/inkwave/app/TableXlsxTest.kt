package com.inkwave.app

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TableXlsxTest {
    private fun w(t: String, x: Float, y: Float) = TableDetect.Word(t, x, x + t.length * 6f, y, y + 10f)

    @Test fun findsTable() {
        val words = ArrayList<TableDetect.Word>()
        val data = listOf(listOf("Item", "Qty", "Price"), listOf("Apple", "3", "1.50"), listOf("Pear", "10", "2,25"), listOf("Plum", "7", "0.99"))
        for ((r, row) in data.withIndex()) {
            val y = 100f + r * 14f
            words.add(w(row[0], 50f, y)); words.add(w(row[1], 200f, y)); words.add(w(row[2], 320f, y))
        }
        val t = TableDetect.tables(words)
        assertEquals(1, t.size)
        assertEquals(3, t[0].columns)
        assertEquals(listOf("Apple", "3", "1.50"), t[0].rows[1])
    }

    @Test fun proseIsNotATable() {
        val words = ArrayList<TableDetect.Word>()
        for (r in 0 until 4) {
            var x = 50f
            for (t in listOf("this", "is", "just", "a", "line", "of", "text")) { words.add(w(t, x, 100f + r * 14f)); x += t.length * 6f + 4f }
        }
        assertEquals(0, TableDetect.tables(words).size)
    }

    @Test fun numbers() {
        assertEquals(1234.5, TableDetect.number("1,234.50")!!, 0.0001)
        assertEquals(1234.5, TableDetect.number("1.234,50")!!, 0.0001)
        assertEquals(12.5, TableDetect.number("12,5")!!, 0.0001)
        assertEquals(1234.0, TableDetect.number("1,234")!!, 0.0001)
        assertEquals(-12.0, TableDetect.number("(12)")!!, 0.0001)
        assertEquals(9.99, TableDetect.number("$9.99")!!, 0.0001)
        assertNull(TableDetect.number("007"))
        assertNull(TableDetect.number("12 apples"))
        assertNull(TableDetect.number("+7 999 123"))
    }

    @Test fun xlsxParts() {
        val o = ByteArrayOutputStream()
        XlsxWriter.write(listOf(XlsxWriter.Sheet("Page 1", listOf(listOf("Name", "Qty"), listOf("A & B", "3")), setOf(0))), o)
        val names = ArrayList<String>()
        var sheet = ""
        ZipInputStream(ByteArrayInputStream(o.toByteArray())).use { z ->
            while (true) { val e = z.nextEntry ?: break; names.add(e.name); if (e.name.endsWith("sheet1.xml")) sheet = z.readBytes().toString(Charsets.UTF_8) }
        }
        assertTrue(names.containsAll(listOf("[Content_Types].xml", "xl/workbook.xml", "xl/styles.xml", "xl/worksheets/sheet1.xml")))
        assertTrue(sheet.contains("A &amp; B"))
        assertTrue(sheet.contains("<c r=\"B2\"><v>3</v></c>"))
        assertEquals("Page 1 2", XlsxWriter.sheetName("Page 1", hashSetOf("page 1")))
    }
}
