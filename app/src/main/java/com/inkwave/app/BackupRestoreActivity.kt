package com.inkwave.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Backup hub in the InkWave style. Local and Drive backups share the same verified archive format. */
class BackupRestoreActivity : ComponentActivity() {
    private var busy by mutableStateOf<String?>(null)
    private var result by mutableStateOf<String?>(null)

    private val creator = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            runWork(tr("Creating backup…", "Создаю копию…")) {
                BackupArchive.export(this, uri)
                tr("Backup saved successfully.", "Резервная копия сохранена.")
            }
        }
    }

    private val restorer = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runWork(tr("Checking and restoring backup…", "Проверяю и восстанавливаю копию…")) {
                val r = BackupArchive.restore(this, uri)
                tr("Restore complete. Added ${r.importedDocuments} documents, kept ${r.skippedDocuments} existing documents and imported ${r.importedSignatures} signatures. Reopen My scans to refresh.",
                    "Восстановление завершено. Добавлено документов: ${r.importedDocuments}, сохранено существующих: ${r.skippedDocuments}, импортировано подписей: ${r.importedSignatures}. Откройте «Мои сканы» заново.")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val ctx = LocalContext.current
            var confirmRestore by remember { mutableStateOf(false) }
            InkWaveTheme(ThemeStore.load(ctx)) {
                InkSystemBars()
                BackHandler(enabled = busy != null) { }
                Column(
                    Modifier.fillMaxSize().background(Ink.colors.bg).verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BkHeader(tr("Backup and Restore", "Резервное копирование")) { if (busy == null) finish() }
                    val working = busy
                    val done = result
                    if (working != null) BkStatus(true, working)
                    else if (done != null) BkStatus(false, done)
                    Entrance(0) {
                        InkGroup {
                            InkRow(
                                RowPos.FIRST,
                                tr("Your backup stays under your control", "Ваши резервные копии под вашим контролем"),
                                tr("Local ZIP backups remain available. Optional Drive backups use InkWave's private app folder and need your permission.", "Локальные ZIP-копии остаются доступными. Резервные копии на Диске используют закрытую папку InkWave и требуют вашего разрешения."),
                                icon = { InkIcon(IconKind.LOCK, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) }
                            )
                        }
                    }
                    Entrance(1) {
                        InkGroup {
                            InkRow(
                                RowPos.FIRST,
                                tr("Create backup", "Создать резервную копию"),
                                tr("Save scans, your document library and signatures into a ZIP file you choose where to store. The ZIP is not encrypted, so keep it somewhere private. Theme and settings are not included.", "Сохраните сканы, библиотеку документов и подписи в ZIP-файл и выберите место хранения. ZIP не зашифрован, храните его в безопасном месте. Тема и настройки не входят в копию."),
                                modifier = Modifier.inkClick { if (busy == null) creator.launch("InkWave-backup.zip") },
                                icon = { InkIcon(IconKind.FOLDER, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) },
                                trailing = { InkIcon(IconKind.CHEVRON, Ink.colors.subtle, Modifier.size(20.dp)) }
                            )
                            InkRow(
                                RowPos.MIDDLE,
                                tr("Restore backup", "Восстановить резервную копию"),
                                tr("Choose an InkWave ZIP. Missing documents and library items are added; existing documents are kept.", "Выберите ZIP-копию InkWave. Недостающие документы и элементы библиотеки будут добавлены, существующие документы сохранятся."),
                                modifier = Modifier.inkClick { if (busy == null) confirmRestore = true },
                                icon = { InkIcon(IconKind.DROP, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) },
                                trailing = { InkIcon(IconKind.CHEVRON, Ink.colors.subtle, Modifier.size(20.dp)) }
                            )
                            InkRow(
                                RowPos.LAST,
                                tr("Google Drive", "Google Диск"),
                                tr("Upload or restore your latest cloud backup. Cloud copies are stored in InkWave's private Drive app folder, hidden from the normal Drive file list. You can also set up automatic backups.", "Загрузите копию в облако или восстановите последнюю. Облачные копии хранятся в закрытой папке InkWave на Диске, скрытой в обычном списке файлов. Также можно включить автоматическое копирование."),
                                modifier = Modifier.inkClick { if (busy == null) startActivity(android.content.Intent(this@BackupRestoreActivity, DriveBackupActivity::class.java)) },
                                icon = { InkIcon(IconKind.SPARK, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) },
                                trailing = { InkIcon(IconKind.CHEVRON, Ink.colors.subtle, Modifier.size(20.dp)) }
                            )
                        }
                    }
                }
                if (confirmRestore) {
                    BkConfirm(
                        tr("Restore backup?", "Восстановить копию?"),
                        tr("Choose an InkWave backup ZIP. Existing document IDs will be kept; missing documents and library items will be added.", "Выберите ZIP-копию InkWave. Существующие документы останутся без изменений, отсутствующие документы и элементы библиотеки будут добавлены."),
                        tr("Choose backup", "Выбрать копию"),
                        onYes = {
                            confirmRestore = false
                            restorer.launch(arrayOf("application/zip", "application/octet-stream"))
                        },
                        onNo = { confirmRestore = false }
                    )
                }
            }
        }
    }

    private fun runWork(message: String, task: () -> String) {
        busy = message
        result = null
        Thread {
            val text = try { task() } catch (e: Throwable) {
                "ERROR: " + (e.message ?: e.javaClass.simpleName)
            }
            val failed = text.startsWith("ERROR: ")
            val shown = if (failed) tr("Backup problem: ", "Проблема с копией: ") + text.removePrefix("ERROR: ") else text
            runOnUiThread {
                busy = null
                result = shown
                Toast.makeText(this, shown, Toast.LENGTH_LONG).show()
            }
            if (failed) InkNotify.event(this@BackupRestoreActivity, "errors", tr("Backup problem", "Проблема с копией"), text.take(160))
            else InkNotify.event(this@BackupRestoreActivity, "backup", tr("Backup finished", "Копия готова"), text.take(160))
        }.start()
    }
}

@Composable
internal fun BkHeader(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
        ScRound(Modifier.semantics { contentDescription = tr("Back", "Назад") }, onClick = onBack) {
            InkIcon(IconKind.BACK, Ink.colors.text, Modifier.size(24.dp))
        }
        Spacer(Modifier.size(12.dp))
        InkText(title, Modifier.weight(1f), size = 28, weight = FontWeight.Bold, maxLines = 2)
    }
}

// Status card: a wavy progress line while working, then the result.
@Composable
internal fun BkStatus(working: Boolean, text: String) {
    InkCard(shape = Ink.shapes.hero, color = Ink.colors.secondaryContainer) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (working) {
                BkWave(Modifier.size(width = 56.dp, height = 20.dp))
                Spacer(Modifier.size(14.dp))
            }
            InkText(text, size = 16, weight = FontWeight.Medium, color = Ink.colors.text)
        }
    }
}

@Composable
internal fun BkConfirm(title: String, message: String, yes: String, onYes: () -> Unit, onNo: () -> Unit) {
    ScDialog(
        title = title,
        onDismiss = onNo,
        confirm = { ScTextBtn(yes, onYes) },
        dismiss = { ScTextBtn(tr("Cancel", "Отмена"), onNo) }
    ) {
        InkText(message, size = 15, color = Ink.colors.subtle)
    }
}

// A wavy progress line (the same one is used in the Tools screens).
@Composable
internal fun BkWave(modifier: Modifier = Modifier) {
    val ph by androidx.compose.runtime.produceState(0f) {
        while (true) {
            androidx.compose.runtime.withFrameNanos { t -> value = ((t / 1_000_000L) % 1400L) / 1400f * 6.2831855f }
        }
    }
    val col = Ink.colors.primary
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width
        val h = size.height
        val p = androidx.compose.ui.graphics.Path()
        val amp = h * 0.28f
        val mid = h / 2f
        p.moveTo(0f, mid + amp * kotlin.math.sin(ph))
        var x = 0f
        while (x <= w) {
            p.lineTo(x, mid + amp * kotlin.math.sin(x / w * 12.566371f + ph))
            x += 3f
        }
        drawPath(p, col, style = androidx.compose.ui.graphics.drawscope.Stroke(width = h * 0.22f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
    }
}
