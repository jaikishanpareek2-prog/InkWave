package com.inkwave.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import java.io.File
import java.io.FileOutputStream

// Opens Google's ML Kit document scanner (on the phone, no account, no cost):
// automatic capture, edge detection, crop, rotation, shadow and stain cleaning.
// Its finished pages go into the InkWave editor. If it is not available,
// the InkWave camera opens instead.
class MlScanActivity : ComponentActivity() {

    private val launcher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        if (r.resultCode == RESULT_OK) {
            val res = GmsDocumentScanningResult.fromActivityResultIntent(r.data)
            val pages = res?.pages
            if (pages == null || pages.isEmpty()) {
                finish()
            } else {
                val uris = ArrayList<Uri>()
                for (p in pages) uris.add(p.imageUri)
                importPages(uris)
            }
        } else {
            finish()
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (ScannerPrefs.engine(this) == "inkwave") {
            startActivity(Intent(this, CameraActivity::class.java))
            finish()
            return
        }
        try {
            val opts = GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(true)
                .setPageLimit(30)
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .build()
            GmsDocumentScanning.getClient(opts).getStartScanIntent(this)
                .addOnSuccessListener { sender ->
                    launcher.launch(IntentSenderRequest.Builder(sender).build())
                }
                .addOnFailureListener {
                    fallback()
                }
        } catch (e: Exception) {
            fallback()
        }
    }

    private fun fallback() {
        Toast.makeText(
            this,
            tr("The smart scanner is not available, opening the camera", "Умный сканер недоступен, открываю камеру"),
            Toast.LENGTH_LONG
        ).show()
        startActivity(Intent(this, CameraActivity::class.java))
        finish()
    }

    private fun importPages(uris: List<Uri>) {
        Thread {
            val files = ArrayList<File>()
            try {
                var i = 0
                for (u in uris) {
                    i++
                    val f = File(ScanImg.rawDir(this), "ml" + System.currentTimeMillis() + "_" + i + ".jpg")
                    val ins = contentResolver.openInputStream(u)
                    if (ins != null) {
                        ins.use { src ->
                            FileOutputStream(f).use { out -> src.copyTo(out) }
                        }
                        files.add(f)
                    }
                }
            } catch (e: Exception) {
            }
            runOnUiThread {
                if (files.isEmpty()) {
                    Toast.makeText(
                        this,
                        tr("Could not read the scanned pages", "Не удалось прочитать страницы"),
                        Toast.LENGTH_LONG
                    ).show()
                    finish()
                } else {
                    for (f in files) {
                        // already cropped and cleaned by the scanner, so no second auto crop
                        val p = ScanPage(f, null, 0, 0)
                        p.auto = true
                        ScanSession.pages.add(p)
                    }
                    startActivity(Intent(this, ScanEditActivity::class.java))
                    finish()
                }
            }
        }.start()
    }
}
