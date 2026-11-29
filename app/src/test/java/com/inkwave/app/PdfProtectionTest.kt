package com.inkwave.app

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Guards the PDF protect and unlock tools, which rely on PdfBox and Bouncy Castle together. */
class PdfProtectionTest {
    private fun protectedPdf(password: String, keyLength: Int): ByteArray {
        PDDocument().use { doc ->
            doc.addPage(PDPage())
            doc.addPage(PDPage())
            val policy = StandardProtectionPolicy(password, password, AccessPermission())
            policy.encryptionKeyLength = keyLength
            doc.protect(policy)
            val out = ByteArrayOutputStream()
            doc.save(out)
            return out.toByteArray()
        }
    }

    @Test fun aes256RoundTripWithRightPassword() {
        val bytes = protectedPdf("correct horse", 256)
        PDDocument.load(ByteArrayInputStream(bytes), "correct horse").use { doc ->
            assertEquals(2, doc.numberOfPages)
            assertTrue(doc.isEncrypted)
        }
    }

    @Test fun aes128RoundTripWithRightPassword() {
        val bytes = protectedPdf("secret", 128)
        PDDocument.load(ByteArrayInputStream(bytes), "secret").use { doc ->
            assertEquals(2, doc.numberOfPages)
        }
    }

    @Test fun wrongPasswordIsRejected() {
        val bytes = protectedPdf("right", 256)
        try {
            PDDocument.load(ByteArrayInputStream(bytes), "wrong").close()
            fail("A wrong password must not open the PDF")
        } catch (e: InvalidPasswordException) {
            // expected
        }
    }
}
