package com.inkwave.app

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer

/** Reads QR codes and barcodes from pixels (ZXing, Apache 2.0). Pure Java, so it runs in tests too. */
object CodeDecode {
    class Hit(val text: String, val format: String)

    private val hints = mapOf(
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.POSSIBLE_FORMATS to listOf(
            BarcodeFormat.QR_CODE, BarcodeFormat.DATA_MATRIX, BarcodeFormat.AZTEC, BarcodeFormat.PDF_417,
            BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E,
            BarcodeFormat.CODE_128, BarcodeFormat.CODE_39, BarcodeFormat.CODE_93, BarcodeFormat.ITF, BarcodeFormat.CODABAR
        )
    )

    fun decode(px: IntArray, w: Int, h: Int): Hit? {
        val src = RGBLuminanceSource(w, h, px)
        val reader = MultiFormatReader()
        reader.setHints(hints)
        try {
            val r = reader.decodeWithState(BinaryBitmap(HybridBinarizer(src)))
            return Hit(r.text, r.barcodeFormat.name)
        } catch (e: Exception) {
        } finally {
            reader.reset()
        }
        // Light code on a dark background.
        try {
            val r = reader.decodeWithState(BinaryBitmap(HybridBinarizer(src.invert())))
            return Hit(r.text, r.barcodeFormat.name)
        } catch (e: Exception) {
        } finally {
            reader.reset()
        }
        return null
    }
}
