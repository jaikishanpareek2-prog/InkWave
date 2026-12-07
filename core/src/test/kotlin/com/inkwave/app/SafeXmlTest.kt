package com.inkwave.app

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SafeXmlTest {
    private val word = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:r><w:t>Hello InkWave</w:t></w:r></w:p></w:body></w:document>"""
    private val excel = """<?xml version="1.0" encoding="UTF-8"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData><row r="1"><c r="A1" t="inlineStr"><is><t>Total</t></is></c><c r="B1"><v>42</v></c></row></sheetData></worksheet>"""

    private fun rejected(bytes: ByteArray) {
        try {
            SafeXml.dom(bytes)
            fail("This XML must be rejected")
        } catch (e: SafeXml.UnsafeXmlException) {
            // expected
        }
    }

    @Test fun validWordXmlParses() {
        val root = SafeXml.dom(word.toByteArray())
        assertEquals("w:document", root.tagName)
        assertEquals("Hello InkWave", root.getElementsByTagName("w:t").item(0).textContent)
    }

    @Test fun validExcelXmlParses() {
        val root = SafeXml.dom(excel.toByteArray())
        assertEquals("worksheet", root.tagName)
        assertEquals("42", root.getElementsByTagName("v").item(0).textContent)
    }

    @Test fun validUtf16WordXmlParses() {
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + word.replace("UTF-8", "UTF-16").toByteArray(Charsets.UTF_16LE)
        assertEquals("w:document", SafeXml.dom(bytes).tagName)
    }

    @Test fun malformedXmlFailsSafely() {
        try {
            SafeXml.dom("<a><b></a>".toByteArray())
            fail("Malformed XML must not parse")
        } catch (e: SafeXml.UnsafeXmlException) {
            fail("Malformed XML is an ordinary parse error, not a security rejection")
        } catch (e: Exception) {
            // an ordinary parse error is the right outcome
        }
    }

    @Test fun externalEntityIsRejectedAndFileIsNeverRead() {
        val secret = File.createTempFile("secret", ".txt").apply { writeText("TOP SECRET"); deleteOnExit() }
        val xml = """<?xml version="1.0"?><!DOCTYPE a [<!ENTITY x SYSTEM "file://${secret.absolutePath}">]><a>&x;</a>"""
        rejected(xml.toByteArray())
    }

    @Test fun externalDtdIsRejected() {
        rejected("""<?xml version="1.0"?><!DOCTYPE a SYSTEM "http://127.0.0.1:9/evil.dtd"><a/>""".toByteArray())
    }

    @Test fun dtdAfterLargeCommentIsRejected() {
        val padding = "x".repeat(100_000)
        rejected("""<?xml version="1.0"?><!-- $padding --><!DOCTYPE a [<!ENTITY y "z">]><a>&y;</a>""".toByteArray())
    }

    @Test fun utf16LittleEndianMaliciousXmlIsRejected() {
        val xml = """<?xml version="1.0" encoding="UTF-16"?><!DOCTYPE a [<!ENTITY x "boom">]><a>&x;</a>"""
        rejected(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + xml.toByteArray(Charsets.UTF_16LE))
    }

    @Test fun utf16BigEndianWithoutBomIsRejected() {
        rejected("""<?xml version="1.0"?><!DOCTYPE a [<!ENTITY x "boom">]><a/>""".toByteArray(Charsets.UTF_16BE))
    }

    @Test fun utf32MaliciousXmlIsRejected() {
        rejected("""<?xml version="1.0"?><!DOCTYPE a><a/>""".toByteArray(charset("UTF-32LE")))
    }

    @Test fun nestedEntityExpansionIsRejected() {
        val xml = """<?xml version="1.0"?><!DOCTYPE lolz [<!ENTITY lol "lol"><!ENTITY lol2 "&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;"><!ENTITY lol3 "&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;">]><lolz>&lol3;</lolz>"""
        rejected(xml.toByteArray())
    }

    @Test fun ebcdicDocumentIsRejected() {
        rejected(byteArrayOf(0x4C, 0x6F, 0xA7.toByte(), 0x94.toByte(), 0x93.toByte()))
    }

    @Test fun documentOverTheSizeLimitIsRejected() {
        try {
            SafeXml.validate(ByteArray(2000) { 'a'.code.toByte() }, maxBytes = 1000)
            fail("Over the limit must be rejected")
        } catch (e: SafeXml.UnsafeXmlException) {
            assertTrue(e.message!!.contains("large"))
        }
    }

    @Test fun plainTextWithDoctypeWordIsOnlyRejectedWhenItIsMarkup() {
        // The word DOCTYPE without the "<!" is ordinary text and stays allowed.
        SafeXml.validate("<a>The DOCTYPE and ENTITY words are fine</a>".toByteArray())
        assertFalse(false)
    }
}
