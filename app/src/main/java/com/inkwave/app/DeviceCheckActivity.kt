package com.inkwave.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.mutableStateListOf
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** A checklist of things to try on this phone. Ticks are kept on the phone only. */
class DeviceCheckActivity : ComponentActivity() {
    private var done by mutableStateOf<Set<String>>(emptySet())
    private val results = mutableStateListOf<CheckResult>()
    private var running by mutableStateOf(false)
    private var step by mutableStateOf(0)
    private var stepCount by mutableStateOf(0)
    private var reportText by mutableStateOf("")

    private val saveLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            try {
                (contentResolver.openOutputStream(uri) ?: throw java.io.IOException("no output")).use { it.write(reportText.toByteArray()) }
                Toast.makeText(this, tr("Report saved", "Отчёт сохранён"), Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, tr("Could not save the report", "Не удалось сохранить отчёт"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun runCheck() {
        if (running) return
        running = true
        results.clear()
        reportText = ""
        step = 0
        stepCount = SelfCheck.count(this)
        val app = applicationContext
        Thread {
            val all = SelfCheck.run(app) { r, i, n ->
                runOnUiThread { results.add(r); step = i; stepCount = n }
            }
            val text = SelfCheck.report(app, all)
            runOnUiThread { reportText = text; running = false }
        }.start()
    }

    private fun copyReport() {
        val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("InkWave", reportText))
        Toast.makeText(this, tr("Report copied", "Отчёт скопирован"), Toast.LENGTH_SHORT).show()
    }

    private fun shareReport() {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, reportText).putExtra(Intent.EXTRA_SUBJECT, "InkWave self check report")
        startActivity(Intent.createChooser(i, tr("Send the report", "Отправить отчёт")))
    }

    private fun prefs() = getSharedPreferences("inkwave_checks", Context.MODE_PRIVATE)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        inkWindow()
        done = prefs().getStringSet("done", emptySet())?.toSet() ?: emptySet()
        setContent {
            InkWaveTheme(ThemeStore.load(LocalContext.current)) {
                InkSystemBars()
                PageFrame { Screen() }
            }
        }
    }

    private fun toggle(id: String) {
        done = if (id in done) done - id else done + id
        prefs().edit().putStringSet("done", HashSet(done)).apply()
    }

    private fun copyOpen() {
        val ru = java.util.Locale.getDefault().language == "ru"
        val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("InkWave", DeviceChecks.notDone(done, ru)))
        Toast.makeText(this, tr("Copied the unchecked list", "Список непроверенного скопирован"), Toast.LENGTH_SHORT).show()
    }

    private fun copyLog() {
        val t = Diag.text(this)
        val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("InkWave", if (t.isBlank()) "No problems logged." else t))
        Toast.makeText(this, if (t.isBlank()) tr("Nothing logged yet. 💛", "Пока ничего не записано. 💛") else tr("Problem log copied", "Журнал проблем скопирован"), Toast.LENGTH_SHORT).show()
    }

    @Composable
    private fun Screen() {
        val c = Ink.colors
        val total = DeviceChecks.ALL.size
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding()) {
            ScTopBar(tr("Phone check", "Проверка на телефоне")) { finish() }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                InkText(tr("Full check", "Полная проверка"), size = 18, weight = androidx.compose.ui.text.font.FontWeight.Bold)
                InkText(tr("Tests the real parts on this phone: storage, filters, PDF work, reading text, backup lock, colours and screens. It uses small samples made on the spot, never your documents. It takes about a minute.", "Проверяет реальные части на этом телефоне: память, фильтры, работу с PDF, чтение текста, защиту копий, цвета и экраны. Использует маленькие образцы, а не ваши документы. Занимает около минуты."), size = 14, color = c.subtle)
                Spacer(Modifier.height(10.dp))
                InkButton(if (running) tr("Checking $step / $stepCount", "Проверка $step / $stepCount") else tr("Run full check", "Запустить полную проверку"), { runCheck() }, Modifier.fillMaxWidth())
                if (results.isNotEmpty()) {
                    val bad = results.count { it.status == SelfCheck.FAIL }
                    val warn = results.count { it.status == SelfCheck.WARN }
                    Spacer(Modifier.height(10.dp))
                    InkText(
                        if (running) tr("Working…", "Идёт проверка…") else if (bad == 0 && warn == 0) tr("Everything works 💛", "Всё работает 💛") else tr("$bad broken, $warn to look at", "Сломано: $bad, посмотреть: $warn"),
                        size = 16, weight = androidx.compose.ui.text.font.FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    for (r in results.sortedByDescending { it.status }) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
                            Box(Modifier.padding(top = 5.dp).size(12.dp).background(when (r.status) { SelfCheck.FAIL -> c.error; SelfCheck.WARN -> Color(0xFFE0A100); else -> c.success }, CircleShape))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                InkText(r.name, size = 15, weight = androidx.compose.ui.text.font.FontWeight.Medium)
                                InkText(r.detail, size = 13, color = c.subtle)
                            }
                        }
                    }
                    if (!running && reportText.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ScChip(tr("Copy report", "Копировать отчёт")) { copyReport() }
                            ScChip(tr("Send report", "Отправить отчёт")) { shareReport() }
                            ScChip(tr("Save file", "Сохранить файл")) { saveLauncher.launch("inkwave-check.txt") }
                        }
                        Spacer(Modifier.height(4.dp))
                        InkText(tr("The report has no document contents and no names. Send it to me and I will fix what is listed.", "В отчёте нет содержимого документов и имён. Пришлите его мне, и я исправлю то, что в списке."), size = 12, color = c.subtle)
                    }
                }
                Spacer(Modifier.height(22.dp))
                InkText(tr("Things to try by hand", "Проверьте вручную"), size = 18, weight = androidx.compose.ui.text.font.FontWeight.Bold)
                InkText(tr("Try each one on your phone and tick it. Send me the ones that did not work.", "Попробуйте каждый пункт на телефоне и отметьте. Пришлите мне те, что не сработали."), size = 14, color = c.subtle)
                Spacer(Modifier.height(6.dp))
                InkText("${done.size} / $total", size = 13, color = c.subtle)
                Spacer(Modifier.height(8.dp))
                for (area in DeviceChecks.areas()) {
                    InkText(area, size = 13, color = c.primary, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                    for (k in DeviceChecks.ALL.filter { it.area == area }) {
                        ScSwitchRow(tr(k.en, k.ru), k.id in done, { toggle(k.id) })
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScChip(tr("Copy the unchecked ones", "Копировать непроверенное")) { copyOpen() }
                    ScChip(tr("Clear ticks", "Сбросить отметки")) { done = emptySet(); prefs().edit().remove("done").apply() }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScChip(tr("Copy problem log", "Копировать журнал проблем")) { copyLog() }
                    ScChip(tr("Clear log", "Очистить журнал")) { Diag.clear(this@DeviceCheckActivity) }
                }
                Spacer(Modifier.height(6.dp))
                InkText(tr("The log has only the time, the kind of error and the place in the code. Never your documents.", "В журнале только время, тип ошибки и место в коде. Никогда не ваши документы."), size = 12, color = Ink.colors.subtle)
                Spacer(Modifier.height(30.dp))
            }
        }
    }

    companion object {
        fun open(a: Activity) {
            a.startActivity(Intent(a, DeviceCheckActivity::class.java))
        }
    }
}
