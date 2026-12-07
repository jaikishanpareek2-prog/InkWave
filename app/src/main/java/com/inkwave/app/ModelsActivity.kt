package com.inkwave.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Optional downloads: more text reading languages and a higher quality English and Russian reader. */
class ModelsActivity : ComponentActivity() {
    private var tick by mutableStateOf(0)
    private var busyId by mutableStateOf<String?>(null)
    private var done by mutableStateOf(0L)
    private var job: JobCancel? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        setContent {
            InkWaveTheme(ThemeStore.load(LocalContext.current)) {
                InkSystemBars()
                PageFrame { Screen() }
            }
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun get(p: ModelPacks.Pack) {
        if (busyId != null) return
        val j = JobCancel()
        job = j
        busyId = p.id
        done = 0
        Thread {
            val tmp = TempFiles.fresh(cacheDir, "pack", ".tmp")
            var ok = false
            var tooBad = false
            try {
                if (PackFetch.download(p, tmp, { n -> runOnUiThread { done = n } }, { j.cancelled })) {
                    if (ModelPacks.install(tmp, filesDir, p)) ok = true else tooBad = true
                }
            } catch (e: Throwable) { Diag.handle(e);
            } finally {
                TempFiles.delete(tmp)
            }
            runOnUiThread {
                busyId = null
                tick++
                if (ok) toast(tr("Downloaded and checked", "Скачано и проверено"))
                else if (tooBad) toast(tr("The file did not match its checksum, so it was not used", "Файл не совпал с контрольной суммой, поэтому не использован"))
                else if (!j.cancelled) toast(tr("Could not download. Check the internet and try again.", "Не удалось скачать. Проверьте интернет и повторите."))
            }
        }.start()
    }

    @Composable
    private fun Screen() {
        val c = Ink.colors
        val t = tick
        val total = ModelPacks.totalBytes(filesDir)
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding()) {
            ScTopBar(tr("Extra reading", "Дополнительное чтение")) { if (busyId != null) job?.cancel() else finish() }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                InkText(
                    tr("Download more languages for reading text, or the best quality English and Russian. Files are checked before use. Everything works on the phone afterwards.", "Скачайте больше языков для чтения текста или лучшее качество английского и русского. Файлы проверяются перед использованием. Потом всё работает на телефоне."),
                    size = 14, color = c.subtle
                )
                Spacer(Modifier.height(6.dp))
                InkText(tr("Downloaded: ", "Скачано: ") + BatchLogic.size(total), size = 13, color = c.subtle)
                Spacer(Modifier.height(10.dp))
                for (p in ModelPacks.ALL) {
                    val on = ModelPacks.installed(filesDir, p)
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            InkText(tr(p.en, p.ru), size = 15, color = c.text, maxLines = 2)
                            val sub = if (busyId == p.id) BatchLogic.size(done) + " / " + BatchLogic.size(p.size)
                            else BatchLogic.size(p.size) + (if (on) "  ·  " + tr("Ready", "Готово") else "")
                            InkText(sub, size = 12, color = c.subtle)
                        }
                        if (busyId == p.id) ScTextBtn(tr("Stop", "Стоп"), { job?.cancel() })
                        else if (on) ScTextBtn(tr("Delete", "Удалить"), { ModelPacks.remove(filesDir, p); tick++ })
                        else ScTextBtn(tr("Download", "Скачать"), { get(p) })
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    companion object {
        fun open(a: Activity) {
            a.startActivity(Intent(a, ModelsActivity::class.java))
        }
    }
}
