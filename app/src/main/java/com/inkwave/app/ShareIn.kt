package com.inkwave.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.core.view.WindowCompat
import java.io.File
import java.io.FileOutputStream

/** What InkWave does with something another app sends to it. */
object ShareInRules {
    const val MAX_PICTURES = 40
    const val MAX_PICTURE_BYTES = 64L * 1024L * 1024L

    enum class Kind { PDF, PICTURES, NONE }

    /** Chooses by the type of the thing sent. Only a PDF or pictures are accepted. */
    fun kindOf(mime: String?): Kind {
        val m = (mime ?: "").lowercase()
        return when {
            m == "application/pdf" -> Kind.PDF
            m.startsWith("image/") -> Kind.PICTURES
            else -> Kind.NONE
        }
    }

    /** Only content:// links can be read safely. Files by path and other schemes are refused. */
    fun usable(u: Uri?): Boolean = u != null && u.scheme == "content"

    fun limit(uris: List<Uri>): List<Uri> = uris.filter { usable(it) }.take(MAX_PICTURES)
}

/** Receives a PDF or pictures sent from Files, Gallery, WhatsApp and other apps. */
class ShareInActivity : ComponentActivity() {
    private var seq = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val uris = collect(intent)
        val kind = ShareInRules.kindOf(intent.type ?: uris.firstOrNull()?.let { contentResolver.getType(it) })
        if (uris.isEmpty() || kind == ShareInRules.Kind.NONE) {
            Toast.makeText(this, tr("InkWave can take a PDF or pictures", "InkWave принимает PDF или картинки"), Toast.LENGTH_LONG).show()
            finish()
            return
        }
        if (kind == ShareInRules.Kind.PDF) {
            PdfViewActivity.open(this, uris[0])
            finish()
            return
        }
        setContent {
            val ctx = LocalContext.current
            val cfg = remember { ThemeStore.load(ctx) }
            InkWaveTheme(cfg) {
                InkSystemBars()
                Column(
                    Modifier.fillMaxSize().background(Ink.colors.bg).systemBarsPadding(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ExWaveBar(Modifier.width(120.dp).height(28.dp))
                    Spacer(Modifier.height(16.dp))
                    InkText(tr("Preparing your pictures...", "Готовлю картинки..."), size = 16, weight = FontWeight.Medium, color = Ink.colors.subtle)
                }
            }
        }
        Thread {
            val files = ArrayList<File>()
            for (u in uris) {
                val f = copy(u)
                if (f != null) files.add(f)
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (files.isEmpty()) {
                    Toast.makeText(this, tr("Could not read the pictures", "Не удалось прочитать картинки"), Toast.LENGTH_LONG).show()
                } else {
                    ScanSession.reset()
                    for (f in files) ScanSession.pages.add(ScanPage(f, null, 0, 0))
                    startActivity(Intent(this, ScanEditActivity::class.java))
                }
                finish()
            }
        }.start()
    }

    private fun collect(i: Intent): List<Uri> {
        val out = ArrayList<Uri>()
        // read the extra the sender really put there: one item for SEND, a list for SEND_MULTIPLE
        try {
            if (i.action == Intent.ACTION_SEND_MULTIPLE) {
                val many = IntentCompat.getParcelableArrayListExtra(i, Intent.EXTRA_STREAM, Uri::class.java)
                if (many != null) out.addAll(many)
            } else {
                val one = IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java)
                if (one != null) out.add(one)
            }
        } catch (e: Throwable) { Diag.handle(e) }
        val cd = i.clipData
        if (out.isEmpty() && cd != null) for (k in 0 until cd.itemCount) cd.getItemAt(k).uri?.let { out.add(it) }
        return ShareInRules.limit(out)
    }

    private fun copy(u: Uri): File? {
        return try {
            val type = contentResolver.getType(u)
            if (type != null && !type.startsWith("image/")) return null
            seq++
            val f = File(ScanImg.rawDir(this), "r" + System.currentTimeMillis() + "_s" + seq + ".jpg")
            var total = 0L
            val input = contentResolver.openInputStream(u) ?: return null
            input.use { ins ->
                FileOutputStream(f).use { o ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = ins.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > ShareInRules.MAX_PICTURE_BYTES) {
                            f.delete()
                            return null
                        }
                        o.write(buf, 0, n)
                    }
                }
            }
            f
        } catch (e: Exception) {
            null
        }
    }
}
