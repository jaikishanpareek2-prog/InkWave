package com.inkwave.app

import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import java.security.SecureRandom

// What people may do with a protected PDF once it is open. The password itself decides who can open it.
class ProtectOpts(val print: Boolean = true, val copy: Boolean = true, val edit: Boolean = true) {
    val restricted: Boolean get() = !(print && copy && edit)
}

object ProtectRules {
    // With limits the owner password must differ from the one you share, otherwise the limits do nothing.
    fun ownerFor(userPw: String, o: ProtectOpts, random: () -> String = { randomPassword() }): String =
        if (o.restricted) random() else userPw

    fun apply(ap: AccessPermission, o: ProtectOpts): AccessPermission {
        ap.setCanPrint(o.print)
        ap.setCanPrintDegraded(o.print)
        ap.setCanExtractContent(o.copy)
        ap.setCanModify(o.edit)
        ap.setCanModifyAnnotations(o.edit)
        ap.setCanFillInForm(o.edit)
        ap.setCanAssembleDocument(o.edit)
        // reading aloud for people who need it always stays allowed
        ap.setCanExtractForAccessibility(true)
        return ap
    }

    fun randomPassword(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789"
        val r = SecureRandom()
        return (1..20).map { chars[r.nextInt(chars.length)] }.joinToString("")
    }
}
