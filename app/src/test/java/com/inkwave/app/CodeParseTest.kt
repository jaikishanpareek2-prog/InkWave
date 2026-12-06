package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeParseTest {
    @Test fun wifiWithEscapes() {
        val c = CodeParse.parse("WIFI:T:WPA;S:Home\\;Net;P:pa\\:ss;;")
        assertEquals(CodeKind.WIFI, c.kind)
        assertEquals("pa:ss", c.main)
        assertEquals("Home;Net", c.fields.first { it.first == "Network" }.second)
    }

    @Test fun linkAndPlainText() {
        assertEquals(CodeKind.URL, CodeParse.parse("https://example.com/a").kind)
        assertEquals(CodeKind.URL, CodeParse.parse("www.example.com").kind)
        assertEquals(CodeKind.TEXT, CodeParse.parse("hello world").kind)
        assertEquals(CodeKind.TEXT, CodeParse.parse("https://a.com and more").kind)
    }

    @Test fun productNeedsProductFormat() {
        assertEquals(CodeKind.PRODUCT, CodeParse.parse("4006381333931", "EAN_13").kind)
        assertEquals(CodeKind.TEXT, CodeParse.parse("4006381333931", "QR_CODE").kind)
    }

    @Test fun emailSmsPhoneGeo() {
        val e = CodeParse.parse("mailto:a@b.com?subject=Hi%20there&body=Yo")
        assertEquals("a@b.com", e.main)
        assertEquals("Hi there", e.fields.first { it.first == "Subject" }.second)
        assertEquals("+123", CodeParse.parse("SMSTO:+123:hey").main)
        assertEquals("+123", CodeParse.parse("tel:+123").main)
        assertEquals("1.5", CodeParse.parse("geo:1.5,2.5").fields[0].second)
    }

    @Test fun contacts() {
        val v = CodeParse.parse("BEGIN:VCARD\nVERSION:3.0\nFN:Ann Lee\nTEL;TYPE=CELL:+1 555\nEND:VCARD")
        assertEquals(CodeKind.CONTACT, v.kind)
        assertEquals("Ann Lee", v.main)
        val m = CodeParse.parse("MECARD:N:Lee,Ann;TEL:+1555;;")
        assertEquals("Ann Lee", m.main)
    }

    @Test fun linkWarnings() {
        assertTrue(CodeParse.linkWarnings("http://example.com").contains("http"))
        assertTrue(CodeParse.linkWarnings("https://192.168.0.1/x").contains("ip"))
        assertTrue(CodeParse.linkWarnings("https://bit.ly/abc").contains("short"))
        assertTrue(CodeParse.linkWarnings("https://xn--pple-43d.com").contains("punycode"))
        assertTrue(CodeParse.linkWarnings("https://example.com/x").isEmpty())
    }
}
