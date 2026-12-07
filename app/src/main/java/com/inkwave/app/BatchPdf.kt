package com.inkwave.app

import android.graphics.Bitmap
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.math.max

/** The work done for one PDF in the batch queue. Writes [out]. Returns null on success or a short code: locked, nochange. */
object BatchPdf {
    fun run(src: File, out: File, action: BatchLogic.Action, password: String, check: () -> Unit): String? {
        val doc = FileInputStream(src).use { PDDocument.load(it) }
        try {
            if (doc.isEncrypted) return "locked"
            when (action) {
                BatchLogic.Action.SHRINK_SMALL -> shrink(doc, 1000, 0.5f, check)
                BatchLogic.Action.SHRINK_BALANCED -> shrink(doc, 1600, 0.7f, check)
                BatchLogic.Action.SHRINK_GENTLE -> shrink(doc, 2400, 0.85f, check)
                BatchLogic.Action.ROTATE_90 -> rotate(doc, 90)
                BatchLogic.Action.ROTATE_180 -> rotate(doc, 180)
                BatchLogic.Action.ROTATE_270 -> rotate(doc, 270)
                BatchLogic.Action.CLEAN -> {
                    val info = doc.documentInformation
                    info.title = null; info.author = null; info.subject = null; info.keywords = null
                    info.creator = null; info.producer = null; info.creationDate = null; info.modificationDate = null
                    doc.documentCatalog.metadata = null
                }
                BatchLogic.Action.LOCK -> {
                    val pol = StandardProtectionPolicy(password, password, AccessPermission())
                    pol.setEncryptionKeyLength(128)
                    pol.setPreferAES(true)
                    doc.protect(pol)
                }
            }
            check()
            FileOutputStream(out).use { doc.save(it) }
            return null
        } finally {
            try { doc.close() } catch (e: Exception) { }
        }
    }

    private fun rotate(doc: PDDocument, by: Int) {
        for (p in doc.pages) p.rotation = (p.rotation + by) % 360
    }

    private fun shrink(doc: PDDocument, maxSide: Int, q: Float, check: () -> Unit) {
        val done = HashMap<Any, PDImageXObject>()
        for (pi in 0 until doc.numberOfPages) {
            check()
            val res = doc.getPage(pi).resources ?: continue
            for (nm in res.xObjectNames.toList()) {
                try {
                    val xo = res.getXObject(nm)
                    if (xo is PDImageXObject) {
                        val key: Any = xo.cosObject
                        var ni = done[key]
                        if (ni == null) {
                            ni = shrinkImage(doc, xo, maxSide, q)
                            if (ni != null) done[key] = ni
                        }
                        if (ni != null) res.put(nm, ni)
                    }
                } catch (e: JobCancelled) {
                    throw e
                } catch (e: Exception) {
                }
            }
        }
    }

    private fun shrinkImage(doc: PDDocument, xo: PDImageXObject, maxSide: Int, q: Float): PDImageXObject? {
        if (xo.isStencil || xo.bitsPerComponent == 1) return null
        if (xo.width * xo.height < 150000 || xo.mask != null) return null
        val sm = xo.softMask
        if (sm != null) {
            val smd = xo.cosObject.getDictionaryObject(COSName.SMASK)
            if (smd is COSDictionary && smd.containsKey(COSName.getPDFName("Matte"))) return null
        }
        val bmp = (if (sm != null) xo.opaqueImage else xo.image) ?: return null
        var use = bmp
        val side = max(bmp.width, bmp.height)
        if (side > maxSide) {
            val sc = maxSide.toFloat() / side
            use = Bitmap.createScaledBitmap(bmp, max(1, (bmp.width * sc).toInt()), max(1, (bmp.height * sc).toInt()), true)
        }
        val ni = JPEGFactory.createFromImage(doc, use, q)
        if (use !== bmp) use.recycle()
        bmp.recycle()
        if (sm != null) ni.cosObject.setItem(COSName.SMASK, xo.cosObject.getDictionaryObject(COSName.SMASK))
        if (ni.cosObject.length >= xo.cosObject.length) return null
        return ni
    }
}
