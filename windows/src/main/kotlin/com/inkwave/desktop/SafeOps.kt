package com.inkwave.desktop

import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.encryption.AccessPermission
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import java.io.File
import java.util.Calendar

/** Passwords and hidden data. */
object SafeOps {
    /** Locks the file. [userPassword] opens it, the owner password allows changes. AES 256. Printing and copying text can be switched off. */
    fun protect(src: File, out: File, userPassword: String, allowPrint: Boolean = true, allowCopy: Boolean = true) {
        require(userPassword.isNotEmpty()) { "Empty password" }
        Loader.loadPDF(src).use { doc ->
            val ap = AccessPermission()
            ap.setCanPrint(allowPrint)
            ap.setCanExtractContent(allowCopy)
            ap.setCanModify(false)
            ap.setCanModifyAnnotations(false)
            ap.setCanFillInForm(true)
            val owner = userPassword + "-" + java.util.UUID.randomUUID().toString().take(12)
            val pol = StandardProtectionPolicy(owner, userPassword, ap)
            pol.encryptionKeyLength = 256
            doc.protect(pol)
            doc.save(out)
        }
    }

    /** Saves a copy without any password. Needs the right password. Throws InvalidPasswordException when it is wrong. */
    fun unlock(src: File, out: File, password: String) {
        Loader.loadPDF(src, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            doc.save(out)
        }
    }

    fun isLocked(src: File): Boolean = try { Loader.loadPDF(src).use { false } } catch (e: org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException) { true }

    class Details(val title: String, val author: String, val subject: String, val keywords: String, val creator: String, val producer: String, val pages: Int, val version: String, val encrypted: Boolean, val bytes: Long, val hasXmp: Boolean)

    fun details(src: File): Details = Loader.loadPDF(src).use { d ->
        val i = d.documentInformation
        Details(i.title ?: "", i.author ?: "", i.subject ?: "", i.keywords ?: "", i.creator ?: "", i.producer ?: "", d.numberOfPages, d.version.toString(), d.isEncrypted, src.length(), d.documentCatalog.metadata != null)
    }

    /** Writes new details. With [wipe] everything hidden is removed: all details, the XMP block, the dates and the producer. */
    fun saveDetails(src: File, out: File, title: String, author: String, subject: String, keywords: String, wipe: Boolean) {
        Loader.loadPDF(src).use { doc ->
            val i = doc.documentInformation
            if (wipe) {
                for (k in i.metadataKeys.toList()) i.setCustomMetadataValue(k, null)
                i.title = null; i.author = null; i.subject = null; i.keywords = null; i.creator = null; i.producer = null
                i.creationDate = null; i.modificationDate = null; i.trapped = null
                doc.documentCatalog.metadata = null
            } else {
                i.title = title.ifBlank { null }
                i.author = author.ifBlank { null }
                i.subject = subject.ifBlank { null }
                i.keywords = keywords.ifBlank { null }
                i.modificationDate = Calendar.getInstance()
            }
            doc.save(out)
        }
    }
}
