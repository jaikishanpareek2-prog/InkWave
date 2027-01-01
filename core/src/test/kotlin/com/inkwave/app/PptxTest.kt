package com.inkwave.app

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PptxTest {
    private fun w(t: String, x: Float, y: Float, size: Float = 10f) = TableDetect.Word(t, x, x + t.length * 5f, y, y + size)

    @Test fun groupsLinesIntoBoxes() {
        val words = listOf(
            w("Title", 50f, 40f, 24f),
            w("first", 50f, 100f), w("line", 80f, 100f),
            w("second", 50f, 112f), w("line", 90f, 112f),
            w("far", 50f, 300f),
            w("right", 400f, 100f)
        )
        val b = PptxLayout.boxes(words)
        assertEquals(4, b.size)
        val para = b.first { it.lines.size == 2 }
        assertEquals("first line", para.lines[0].text)
        assertEquals("second line", para.lines[1].text)
    }

    @Test fun pptxParts() {
        val o = ByteArrayOutputStream()
        val box = PptxLayout.Box(10f, 10f, 100f, 14f, listOf(PptxLayout.Line("A & B", 12f, true, 14f)))
        PptxWriter.write(listOf(PptxWriter.Slide(595f, 842f, listOf(PptxWriter.Pic(ByteArray(4), "png", 0f, 0f, 50f, 50f)), listOf(box))), o)
        val names = ArrayList<String>()
        var slide = ""
        ZipInputStream(ByteArrayInputStream(o.toByteArray())).use { z ->
            while (true) { val e = z.nextEntry ?: break; names.add(e.name); if (e.name == "ppt/slides/slide1.xml") slide = z.readBytes().toString(Charsets.UTF_8) }
        }
        assertTrue(names.containsAll(listOf("[Content_Types].xml", "ppt/presentation.xml", "ppt/slideMasters/slideMaster1.xml", "ppt/slideLayouts/slideLayout1.xml", "ppt/theme/theme1.xml", "ppt/slides/slide1.xml", "ppt/slides/_rels/slide1.xml.rels", "ppt/media/image1.png")))
        assertTrue(slide.contains("A &amp; B"))
        assertTrue(slide.contains("b=\"1\""))
    }

    @Test fun otherSizedPageIsShrunkIntoTheDeck() {
        val o = ByteArrayOutputStream()
        val pic = { PptxWriter.Pic(ByteArray(4), "png", 0f, 0f, 400f, 200f) }
        // first page 400 x 200, second page 800 x 400: half size, same shape
        PptxWriter.write(listOf(PptxWriter.Slide(400f, 200f, listOf(pic()), emptyList()), PptxWriter.Slide(800f, 400f, listOf(pic().let { PptxWriter.Pic(it.bytes, it.ext, 0f, 0f, 800f, 400f) }), emptyList())), o)
        var slide2 = ""
        ZipInputStream(ByteArrayInputStream(o.toByteArray())).use { z ->
            while (true) { val e = z.nextEntry ?: break; if (e.name == "ppt/slides/slide2.xml") slide2 = z.readBytes().toString(Charsets.UTF_8) }
        }
        assertTrue(slide2.contains("cx=\"${400L * 12700}\""))
    }

    @Test fun pageBreakSentenceHelpers() {
        assertTrue(WordLayout.isOpenEnd("and then the"))
        assertTrue(!WordLayout.isOpenEnd("It ended."))
        assertTrue(WordLayout.continuesSentence("report was sent"))
        assertTrue(!WordLayout.continuesSentence("Next chapter"))
    }
}
