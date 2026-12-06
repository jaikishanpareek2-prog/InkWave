package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DavParseTest {
    private val xml = """<?xml version="1.0"?>
<d:multistatus xmlns:d="DAV:">
 <d:response><d:href>/remote.php/dav/files/ann/Docs/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat></d:response>
 <d:response><d:href>/remote.php/dav/files/ann/Docs/My%20File.pdf</d:href><d:propstat><d:prop><d:resourcetype/><d:getcontentlength>1234</d:getcontentlength><d:getlastmodified>Mon, 01 Jan 2024 10:00:00 GMT</d:getlastmodified></d:prop></d:propstat></d:response>
 <d:response><d:href>/remote.php/dav/files/ann/Docs/Sub/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat></d:response>
</d:multistatus>"""

    @Test fun listsFoldersFirstAndSkipsItself() {
        val l = DavParse.parse(xml.toByteArray(), "/remote.php/dav/files/ann/Docs/")
        assertEquals(2, l.size)
        assertEquals("Sub", l[0].name)
        assertTrue(l[0].isDir)
        assertEquals("My File.pdf", l[1].name)
        assertEquals(1234L, l[1].size)
    }

    @Test fun rejectsEntities() {
        val bad = "<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY a \"b\">]><d:multistatus xmlns:d=\"DAV:\"/>"
        try {
            DavParse.parse(bad.toByteArray(), "/")
            org.junit.Assert.fail()
        } catch (e: SecurityException) {
        }
    }

    @Test fun addresses() {
        assertEquals("https://h/a/My%20File.pdf", DavParse.join("https://h/a/", "My File.pdf"))
        assertEquals("https://h/a/b/", DavParse.parent("https://h/a/b/c/", "https://h/a/b/"))
        assertNull(DavParse.parent("https://h/a/", "https://h/a/"))
        assertEquals("https://h/remote.php/dav/files/an%20n/", DavParse.nextcloudRoot("https://h/", "an n"))
    }

    @Test fun onlySafeAddresses() {
        assertTrue(DavParse.allowed("https://cloud.example.com/dav"))
        assertTrue(DavParse.allowed("http://192.168.1.5:8080/dav"))
        assertTrue(DavParse.allowed("http://nas.local/dav"))
        assertFalse(DavParse.allowed("http://example.com/dav"))
        assertFalse(DavParse.allowed("ftp://x"))
        assertFalse(DavParse.allowed("http://172.40.0.1/"))
    }
}
