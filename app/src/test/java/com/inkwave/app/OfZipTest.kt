package com.inkwave.app

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class OfZipTest {
    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val bo = ByteArrayOutputStream()
        ZipOutputStream(bo).use { z ->
            for ((name, data) in entries) {
                z.putNextEntry(ZipEntry(name))
                z.write(data)
                z.closeEntry()
            }
        }
        return bo.toByteArray()
    }

    private fun read(bytes: ByteArray, limits: OfZip.Limits = OfZip.Limits()) =
        OfZip.readAll(ByteArrayInputStream(bytes), limits) { it.startsWith("word/") || it.startsWith("xl/") }

    private fun expectFail(code: String, block: () -> Unit) {
        try {
            block()
            fail("Expected failure: $code")
        } catch (e: IllegalStateException) {
            assertEquals(code, e.message)
        }
    }

    @Test fun normalDocxAndXlsxAreRead() {
        val docx = zip("[Content_Types].xml" to "<Types/>".toByteArray(), "word/document.xml" to "<w:document/>".toByteArray())
        val xlsx = zip("[Content_Types].xml" to "<Types/>".toByteArray(), "xl/workbook.xml" to "<workbook/>".toByteArray(), "xl/worksheets/sheet1.xml" to "<worksheet/>".toByteArray())
        assertEquals(setOf("word/document.xml"), read(docx).keys)
        assertEquals(setOf("xl/workbook.xml", "xl/worksheets/sheet1.xml"), read(xlsx).keys)
        assertEquals("<workbook/>", String(read(xlsx)["xl/workbook.xml"]!!))
    }

    @Test fun oversizedIgnoredEntryCountsTowardTheTotal() {
        val big = ByteArray(5_000_000)
        val z = zip("word/document.xml" to "<a/>".toByteArray(), "docProps/huge.bin" to big)
        expectFail("toobig") { read(z, OfZip.Limits(maxAll = 1_000_000)) }
    }

    @Test fun zipBombIsStopped() {
        val z = zip("word/document.xml" to "<a/>".toByteArray(), "media/bomb.bin" to ByteArray(30_000_000))
        expectFail("bomb") { read(z, OfZip.Limits(ratioAfter = 5_000_000, maxRatio = 100)) }
    }

    @Test fun tooManyEntriesAreRejectedEvenWhenIgnored() {
        val entries = (1..60).map { "ignored/f$it.txt" to "x".toByteArray() }.toTypedArray()
        expectFail("toomany") { read(zip(*entries), OfZip.Limits(maxEntries = 50)) }
    }

    @Test fun oversizedWantedEntryIsRejected() {
        val z = zip("word/document.xml" to ByteArray(2_000_000))
        expectFail("toobig") { read(z, OfZip.Limits(maxEntry = 1_000_000)) }
    }

    @Test fun duplicateEntryNamesAreRejected() {
        // ZipOutputStream refuses duplicates, so write two names of equal length and patch the second one.
        val z = zip("word/a.xml" to "<a/>".toByteArray(), "word/b.xml" to "<b/>".toByteArray())
        val text = String(z, Charsets.ISO_8859_1).replace("word/b.xml", "word/a.xml")
        expectFail("duplicate") { read(text.toByteArray(Charsets.ISO_8859_1)) }
    }

    @Test fun parentTraversalIsRejected() {
        expectFail("badname") { read(zip("word/../../evil.xml" to "<a/>".toByteArray())) }
    }

    @Test fun absolutePathsAreRejected() {
        expectFail("badname") { read(zip("/etc/passwd" to "x".toByteArray())) }
        expectFail("badname") { read(zip("C:/Windows/x" to "x".toByteArray())) }
        expectFail("badname") { read(zip("word\\evil.xml" to "x".toByteArray())) }
    }

    @Test fun malformedZipDoesNotCrashTheApp() {
        val good = zip("word/document.xml" to "<w:document>hello</w:document>".toByteArray())
        val truncated = good.copyOf(good.size / 2)
        val garbage = ByteArray(500) { (it * 31).toByte() }
        for (bad in listOf(truncated, garbage)) {
            try {
                read(bad)
            } catch (e: Exception) {
                // any ordinary exception is fine; the caller turns it into "could not open"
            }
        }
    }

    @Test fun badNameHelperAcceptsRealOfficeNames() {
        for (n in listOf("[Content_Types].xml", "word/document.xml", "xl/worksheets/sheet1.xml", "word/_rels/document.xml.rels", "xl/sharedStrings.xml")) {
            assertFalse(n, OfZip.badName(n))
        }
        assertTrue(OfZip.badName(""))
    }
}
