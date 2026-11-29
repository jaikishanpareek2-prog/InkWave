package com.inkwave.app

import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.xml.sax.InputSource
import org.xml.sax.SAXException

/**
 * The only way Office files are allowed to reach an XML parser.
 *
 * Word and Excel files (OOXML) never need a DTD, entities or external resources, so any document that
 * contains one is rejected before a parser sees it. The check works on the raw bytes in every encoding a
 * parser could read (UTF-8, UTF-16 and UTF-32, with or without a byte order mark), so it does not depend on
 * how the file starts or how large it is. Parser features are also switched on where the parser supports
 * them (Android's built in parser has no DTD support to switch off).
 */
object SafeXml {
    const val MAX_XML_BYTES = 40 * 1024 * 1024

    class UnsafeXmlException(message: String) : SecurityException(message)

    private val markers = listOf("<!DOCTYPE", "<!ENTITY")

    private fun variants(text: String): List<ByteArray> {
        val ascii = text.toByteArray(Charsets.US_ASCII)
        val utf16le = ByteArray(ascii.size * 2) { if (it % 2 == 0) ascii[it / 2] else 0 }
        val utf16be = ByteArray(ascii.size * 2) { if (it % 2 == 1) ascii[it / 2] else 0 }
        val utf32le = ByteArray(ascii.size * 4) { if (it % 4 == 0) ascii[it / 4] else 0 }
        val utf32be = ByteArray(ascii.size * 4) { if (it % 4 == 3) ascii[it / 4] else 0 }
        return listOf(ascii, utf16le, utf16be, utf32le, utf32be)
    }

    private val patterns: List<ByteArray> = markers.flatMap { variants(it) }

    private fun contains(hay: ByteArray, needle: ByteArray): Boolean {
        if (needle.isEmpty() || hay.size < needle.size) return false
        val first = needle[0]
        val last = hay.size - needle.size
        var i = 0
        while (i <= last) {
            if (hay[i] == first) {
                var j = 1
                while (j < needle.size && hay[i + j] == needle[j]) j++
                if (j == needle.size) return true
            }
            i++
        }
        return false
    }

    /** Throws if the bytes are not a plain XML document that is safe to parse. */
    fun validate(bytes: ByteArray, maxBytes: Int = MAX_XML_BYTES) {
        if (bytes.size > maxBytes) throw UnsafeXmlException("xml too large")
        // EBCDIC encoded XML starts with 4C 6F A7 94 and hides ASCII markers: not used by Office files.
        if (bytes.size >= 4 && bytes[0] == 0x4C.toByte() && bytes[1] == 0x6F.toByte() &&
            bytes[2] == 0xA7.toByte() && bytes[3] == 0x94.toByte()) throw UnsafeXmlException("unsupported encoding")
        for (p in patterns) if (contains(bytes, p)) throw UnsafeXmlException("DTD or entity not allowed")
    }

    /** Parses a document with a locked down parser. */
    fun dom(bytes: ByteArray): Element {
        validate(bytes)
        val f = DocumentBuilderFactory.newInstance()
        f.isNamespaceAware = false
        f.isXIncludeAware = false
        f.isExpandEntityReferences = false
        // Switched on where the parser knows them. Android's parser has no DTD support, and validate() above
        // has already removed every document that contains one.
        for ((name, value) in listOf(
            "http://apache.org/xml/features/disallow-doctype-decl" to true,
            "http://xml.org/sax/features/external-general-entities" to false,
            "http://xml.org/sax/features/external-parameter-entities" to false,
            "http://apache.org/xml/features/nonvalidating/load-external-dtd" to false,
            "http://javax.xml.XMLConstants/feature/secure-processing" to true
        )) {
            try { f.setFeature(name, value) } catch (_: Exception) { }
        }
        val builder = f.newDocumentBuilder()
        builder.setEntityResolver { _, _ -> throw SAXException("external resources are not allowed") }
        return builder.parse(InputSource(ByteArrayInputStream(bytes))).documentElement
    }
}
