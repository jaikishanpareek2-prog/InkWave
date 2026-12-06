package com.inkwave.app

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CodeDecodeTest {
    private fun qr(text: String, size: Int, invert: Boolean): IntArray {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val px = IntArray(size * size)
        for (y in 0 until size) for (x in 0 until size) {
            val dark = m.get(x, y) != invert
            px[y * size + x] = if (dark) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        return px
    }

    @Test fun readsAQrCode() {
        val h = CodeDecode.decode(qr("https://example.com/inkwave", 300, false), 300, 300)
        assertNotNull(h)
        assertEquals("https://example.com/inkwave", h!!.text)
        assertEquals("QR_CODE", h.format)
    }

    @Test fun readsLightOnDark() {
        val h = CodeDecode.decode(qr("WIFI:T:WPA;S:a;P:b;;", 300, true), 300, 300)
        assertNotNull(h)
        assertEquals("WIFI:T:WPA;S:a;P:b;;", h!!.text)
    }

    @Test fun blankGivesNothing() {
        assertNull(CodeDecode.decode(IntArray(200 * 200) { 0xFFFFFFFF.toInt() }, 200, 200))
    }
}
