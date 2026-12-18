package com.inkwave.app

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocxWordTest {
    @Test fun docxHasAllParts() {
        val o = ByteArrayOutputStream()
        DocxWriter.write(listOf(
            DocxWriter.Block.Para(listOf(DocxWriter.Run("Title & <more>", bold = true)), 1),
            DocxWriter.Block.Para(listOf(DocxWriter.Run("Hello"))),
            DocxWriter.Block.PageBreak,
            DocxWriter.Block.Picture(ByteArray(8), "png", 100, 50)
        ), o)
        val names = ArrayList<String>()
        var doc = ""
        ZipInputStream(ByteArrayInputStream(o.toByteArray())).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                names.add(e.name)
                if (e.name == "word/document.xml") doc = z.readBytes().toString(Charsets.UTF_8)
            }
        }
        assertTrue(names.containsAll(listOf("[Content_Types].xml", "_rels/.rels", "word/document.xml", "word/styles.xml", "word/_rels/document.xml.rels", "word/media/image1.png")))
        assertTrue(doc.contains("Title &amp; &lt;more&gt;"))
        assertTrue(doc.contains("Heading1"))
    }

    @Test fun headingsAndParagraphs() {
        val ls = listOf(
            WordLayout.Line("Big title", 24f, true, 10f, 34f, 50f),
            WordLayout.Line("This is the first line of a para-", 11f, false, 60f, 71f, 50f),
            WordLayout.Line("graph that goes on.", 11f, false, 72f, 83f, 50f),
            WordLayout.Line("Second paragraph far below.", 11f, false, 120f, 131f, 50f),
            WordLayout.Line("• item one", 11f, false, 133f, 144f, 50f)
        )
        val body = WordLayout.bodySize(ls)
        assertEquals(11f, body, 0.01f)
        val p = WordLayout.paragraphs(ls, body)
        assertEquals(4, p.size)
        assertEquals(1, p[0].heading)
        assertEquals("This is the first line of a paragraph that goes on.", p[1].text)
        assertEquals("• item one", p[3].text)
    }
}
