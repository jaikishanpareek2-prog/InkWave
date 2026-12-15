package com.inkwave.app

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.systemBarsPadding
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

    // create dialog: 0 closed, 1 file, 2 folder
    private var createDlg by mutableStateOf(0)
    private var createPw = ""
    private var restoreDlg by mutableStateOf(false)
    private var restoreMode = BackupArchive.RestoreMode.KEEP_MINE
    private var restoreFrom: Uri? = null
    private var askPw by mutableStateOf(false)
    private var pwWrong by mutableStateOf(false)
    private var pendingUri: Uri? = null
    private var versionsDlg by mutableStateOf<List<LocalFolderBackup.Version>?>(null)
    private var keepDlg by mutableStateOf(false)
    private var folderTick by mutableStateOf(0)

    private val creator = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            val pw = createPw
            createPw = ""
            runWork(tr("Creating backup…", "Создаю копию…")) {
                BackupArchive.export(this, uri, pw)
                tr("Backup saved successfully.", "Резервная копия сохранена.")
            }
        }
    }

    private val creatorLocked = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) {
            val pw = createPw
            createPw = ""
            if (pw.isEmpty()) {
                // The screen was recreated while the file chooser was open, so the password is gone.
                // Never write a plain backup under a protected name.
                try { android.provider.DocumentsContract.deleteDocument(contentResolver, uri) } catch (e: Throwable) { Diag.handle(e) }
                android.widget.Toast.makeText(this, tr("The password was lost when the screen restarted. Nothing was saved. Please try again.", "Пароль потерялся при перезапуске экрана. Ничего не сохранено. Попробуйте ещё раз."), android.widget.Toast.LENGTH_LONG).show()
                return@registerForActivityResult
            }
            runWork(tr("Creating protected backup…", "Создаю защищённую копию…")) {
                BackupArchive.export(this, uri, pw)
                tr("Protected backup saved. Keep your password safe.", "Защищённая копия сохранена. Сохраните пароль.")
            }
        } else createPw = ""
    }

    private val restorer = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) startRestore(uri, null)
    }

    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            LocalFolderBackup.setFolder(this, uri)
            folderTick++
        }
    }

    private fun restoreText(r: BackupArchive.RestoreResult): String {
        val sb = StringBuilder(tr("Restore complete. Added ${r.importedDocuments} documents", "Восстановление завершено. Добавлено документов: ${r.importedDocuments}"))
        if (r.replacedDocuments > 0) sb.append(tr(", replaced ${r.replacedDocuments}", ", заменено: ${r.replacedDocuments}"))
        if (r.copiedDocuments > 0) sb.append(tr(", kept both for ${r.copiedDocuments}", ", сохранено обе версии: ${r.copiedDocuments}"))
        if (r.skippedDocuments > 0) sb.append(tr(", left ${r.skippedDocuments} as they were", ", оставлено без изменений: ${r.skippedDocuments}"))
        sb.append(tr(" and imported ${r.importedSignatures} signatures. Reopen My scans to refresh.", " и импортировано подписей: ${r.importedSignatures}. Откройте «Мои сканы» заново."))
        return sb.toString()
    }

    private fun startRestore(uri: Uri, pw: String?) {
        val mode = restoreMode
        runWork(tr("Checking and restoring backup…", "Проверяю и восстанавливаю копию…"), onPassword = { wrong ->
            pendingUri = uri
            pwWrong = wrong
            askPw = true
        }) {
            restoreText(BackupArchive.restore(this, uri, mode, pw))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            val ctx = LocalContext.current
            InkWaveTheme(ThemeStore.load(ctx)) {
                InkSystemBars()
                BackHandler(enabled = busy != null) { }
                val tick = folderTick
                val folderName = remember(tick) { LocalFolderBackup.folderName(ctx) }
                var autoOn by remember(tick) { mutableStateOf(LocalFolderBackup.auto(ctx)) }
                Column(
                    Modifier.fillMaxSize().background(Ink.colors.bg).systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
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
                                if (CloudBackup.available) tr("Backups go where you choose. You can lock a backup with a password. Optional Drive backups use InkWave's private app folder and need your permission.", "Копии сохраняются туда, куда вы выберете. Копию можно защитить паролем. Копии на Диске используют закрытую папку InkWave и требуют вашего разрешения.")
                                else tr("Backups go where you choose. You can lock a backup with a password. This version of InkWave has no internet access at all.", "Копии сохраняются туда, куда вы выберете. Копию можно защитить паролем. У этой версии InkWave вообще нет доступа в интернет."),
                                icon = { InkIcon(IconKind.LOCK, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) }
                            )
                        }
                    }
                    Entrance(1) {
                        InkGroup {
                            InkRow(
                                RowPos.FIRST,
                                tr("Create backup", "Создать резервную копию"),
                                tr("Save scans, your library with folders and tags, and signatures into one file. You can protect it with a password. Theme and settings are not included.", "Сохраните сканы, библиотеку с папками и тегами и подписи в один файл. Его можно защитить паролем. Тема и настройки не входят в копию."),
                                modifier = Modifier.inkClick { if (busy == null) createDlg = 1 },
                                icon = { InkIcon(IconKind.FOLDER, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) },
                                chevron = true, action = true
                            )
                            InkRow(
                                if (CloudBackup.available) RowPos.MIDDLE else RowPos.LAST,
                                tr("Restore backup", "Восстановить резервную копию"),
                                tr("Choose a backup file. You decide what happens to documents you already have: keep yours, replace them, or keep both.", "Выберите файл копии. Вы решаете, что делать с уже имеющимися документами: оставить, заменить или сохранить оба."),
                                modifier = Modifier.inkClick { if (busy == null) { restoreFrom = null; restoreDlg = true } },
                                icon = { InkIcon(IconKind.DROP, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) },
                                chevron = true, action = true
                            )
                            if (CloudBackup.available) {
                            InkRow(
                                RowPos.LAST,
                                tr("Google Drive", "Google Диск"),
                                tr("Upload or restore your latest cloud backup. Cloud copies are stored in InkWave's private Drive app folder, hidden from the normal Drive file list. You can also set up automatic backups.", "Загрузите копию в облако или восстановите последнюю. Облачные копии хранятся в закрытой папке InkWave на Диске, скрытой в обычном списке файлов. Также можно включить автоматическое копирование."),
                                modifier = Modifier.inkClick { if (busy == null) CloudBackup.open(this@BackupRestoreActivity) },
                                icon = { InkIcon(IconKind.SPARK, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) },
                                chevron = true, action = true
                            )
                            }
                        }
                    }
                    Entrance(2) {
                        InkGroup {
                            InkRow(
                                RowPos.FIRST,
                                tr("Backup folder", "Папка для копий"),
                                if (folderName == null) tr("Choose a folder on your phone or memory card. InkWave saves dated backups there.", "Выберите папку на телефоне или карте памяти. InkWave будет сохранять туда копии с датой.")
                                else folderName,
                                modifier = Modifier.inkClick { if (busy == null) folderPicker.launch(null) },
                                icon = { InkIcon(IconKind.FOLDER, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) },
                                chevron = true, action = true
                            )
                            if (folderName != null) {
                                InkRow(
                                    RowPos.MIDDLE,
                                    tr("Back up now", "Копировать сейчас"),
                                    tr("Save a new dated backup in the folder. Only the newest ${LocalFolderBackup.keep(ctx)} are kept.", "Сохранить новую копию с датой в папку. Хранятся только последние ${LocalFolderBackup.keep(ctx)}."),
                                    modifier = Modifier.inkClick { if (busy == null) createDlg = 2 },
                                    icon = { InkIcon(IconKind.DROP, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) },
                                    chevron = true, action = true
                                )
                                InkRow(
                                    RowPos.MIDDLE,
                                    tr("Backups in the folder", "Копии в папке"),
                                    tr("See every dated backup and restore one.", "Все копии с датами и восстановление любой."),
                                    modifier = Modifier.inkClick { if (busy == null) loadVersions() },
                                    icon = { InkIcon(IconKind.FOLDER, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) },
                                    chevron = true, action = true
                                )
                                InkToggleRow(
                                    RowPos.MIDDLE,
                                    tr("Back up every day", "Копировать каждый день"),
                                    tr("Saves a backup in the folder once a day. These automatic copies have no password.", "Раз в день сохраняет копию в папку. У автоматических копий нет пароля."),
                                    autoOn,
                                    { autoOn = it; LocalFolderBackup.setAuto(ctx, it) },
                                    { InkIcon(IconKind.SPARK, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) }
                                )
                                InkRow(
                                    RowPos.LAST,
                                    tr("How many to keep", "Сколько хранить"),
                                    tr("The newest ${LocalFolderBackup.keep(ctx)} backups", "Последних копий: ${LocalFolderBackup.keep(ctx)}"),
                                    modifier = Modifier.inkClick { keepDlg = true },
                                    icon = { InkIcon(IconKind.LOCK, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) },
                                    chevron = true, action = true
                                )
                            }
                        }
                    }
                }
                if (createDlg != 0) CreateDialog(createDlg == 2)
                if (restoreDlg) RestoreDialog()
                if (askPw) PasswordAskDialog()
                if (keepDlg) {
                    ScDialog(
                        title = tr("How many to keep", "Сколько хранить"),
                        onDismiss = { keepDlg = false },
                        dismiss = { ScTextBtn(tr("Close", "Закрыть"), { keepDlg = false }) }
                    ) {
                        Column {
                            for (n in BackupVersions.KEEP_CHOICES) {
                                ScChoice(tr("The newest $n", "Последних: $n"), LocalFolderBackup.keep(ctx) == n) {
                                    LocalFolderBackup.setKeep(ctx, n)
                                    keepDlg = false
                                    folderTick++
                                }
                            }
                        }
                    }
                }
                val vs = versionsDlg
                if (vs != null) {
                    ScDialog(
                        title = tr("Backups in the folder", "Копии в папке"),
                        onDismiss = { versionsDlg = null },
                        dismiss = { ScTextBtn(tr("Close", "Закрыть"), { versionsDlg = null }) }
                    ) {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            if (vs.isEmpty()) {
                                InkText(tr("No backups here yet. Tap Back up now.", "Копий пока нет. Нажмите «Копировать сейчас»."), size = 15, color = Ink.colors.subtle)
                            }
                            for (v in vs) {
                                val lockedTag = if (BackupVersions.isLocked(v.name)) tr("  ·  password", "  ·  пароль") else ""
                                ScRow((BackupVersions.display(v.name) ?: v.name) + lockedTag + "  ·  " + sizeText(v.size)) {
                                    versionsDlg = null
                                    restoreFrom = v.uri
                                    restoreDlg = true
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun sizeText(b: Long): String =
        if (b >= 1048576L) String.format(java.util.Locale.US, "%.1f MB", b / 1048576.0) else (b / 1024L).toString() + " KB"

    private fun loadVersions() {
        busy = tr("Reading the backup folder…", "Читаю папку с копиями…")
        Thread {
            val list = try { LocalFolderBackup.versions(this) } catch (e: Exception) { null }
            runOnUiThread {
                busy = null
                if (list == null) {
                    result = tr("The backup folder could not be read. Choose it again.", "Папку с копиями не удалось прочитать. Выберите её снова.")
                } else versionsDlg = list
            }
        }.start()
    }

    @Composable
    private fun CreateDialog(toFolder: Boolean) {
        var pw by remember { mutableStateOf("") }
        var pw2 by remember { mutableStateOf("") }
        var err by remember { mutableStateOf("") }
        ScDialog(
            title = if (toFolder) tr("Back up now", "Копировать сейчас") else tr("Create backup", "Создать резервную копию"),
            onDismiss = { createDlg = 0 },
            confirm = {
                ScTextBtn(if (toFolder) tr("Back up", "Копировать") else tr("Choose where", "Выбрать место"), {
                    if (pw.isNotEmpty() && pw.length < 6) {
                        err = tr("Use at least 6 characters.", "Нужно минимум 6 символов.")
                    } else if (pw != pw2) {
                        err = tr("The two passwords are different.", "Пароли не совпадают.")
                    } else {
                        createDlg = 0
                        if (toFolder) {
                            val p = pw
                            runWork(tr("Creating backup…", "Создаю копию…")) {
                                val n = LocalFolderBackup.backupNow(this, p)
                                tr("Saved $n", "Сохранено: $n") + LocalFolderBackup.pruneNote(this).let { if (it.isEmpty()) "" else "\n" + it }
                            }
                        } else if (pw.isEmpty()) {
                            creator.launch("InkWave-backup.zip")
                        } else {
                            createPw = pw
                            creatorLocked.launch("InkWave-backup" + BackupVersions.EXT_LOCKED)
                        }
                    }
                })
            },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { createDlg = 0 }) }
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InkText(
                    tr("Optional password. Leave empty for a normal backup. If you forget the password, nobody can open the backup, not even InkWave.",
                        "Пароль по желанию. Оставьте пустым для обычной копии. Если забудете пароль, копию не откроет никто, даже InkWave."),
                    size = 14, color = Ink.colors.subtle
                )
                ScField(pw, { pw = it; err = "" }, tr("Password (optional)", "Пароль (по желанию)"), Modifier.fillMaxWidth(), password = true)
                if (pw.isNotEmpty()) ScField(pw2, { pw2 = it; err = "" }, tr("Repeat password", "Повторите пароль"), Modifier.fillMaxWidth(), password = true)
                if (err.isNotEmpty()) InkText(err, size = 14, color = Ink.colors.error)
            }
        }
    }

    @Composable
    private fun RestoreDialog() {
        var mode by remember { mutableStateOf(BackupArchive.RestoreMode.KEEP_MINE) }
        ScDialog(
            title = tr("Restore backup", "Восстановить копию"),
            onDismiss = { restoreDlg = false },
            confirm = {
                ScTextBtn(if (restoreFrom == null) tr("Choose backup", "Выбрать копию") else tr("Restore", "Восстановить"), {
                    restoreDlg = false
                    restoreMode = mode
                    val src = restoreFrom
                    if (src == null) restorer.launch(arrayOf("application/zip", "application/octet-stream")) else startRestore(src, null)
                })
            },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { restoreDlg = false }) }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InkText(tr("If a document is already in InkWave:", "Если документ уже есть в InkWave:"), size = 14, color = Ink.colors.subtle)
                ScChoice(tr("Keep mine", "Оставить мой"), mode == BackupArchive.RestoreMode.KEEP_MINE) { mode = BackupArchive.RestoreMode.KEEP_MINE }
                ScChoice(tr("Replace with the backup", "Заменить копией"), mode == BackupArchive.RestoreMode.REPLACE) { mode = BackupArchive.RestoreMode.REPLACE }
                ScChoice(tr("Keep both", "Сохранить оба"), mode == BackupArchive.RestoreMode.KEEP_BOTH) { mode = BackupArchive.RestoreMode.KEEP_BOTH }
                InkText(
                    tr("Documents that are the same are never copied twice. Missing documents are always added.",
                        "Одинаковые документы дважды не копируются. Недостающие документы всегда добавляются."),
                    size = 13, color = Ink.colors.subtle
                )
            }
        }
    }

    @Composable
    private fun PasswordAskDialog() {
        var pw by remember { mutableStateOf("") }
        ScDialog(
            title = tr("Backup password", "Пароль копии"),
            onDismiss = { askPw = false },
            confirm = {
                ScTextBtn(tr("Open", "Открыть"), {
                    val u = pendingUri
                    askPw = false
                    if (u != null && pw.isNotEmpty()) startRestore(u, pw)
                })
            },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { askPw = false }) }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InkText(
                    if (pwWrong) tr("That password did not work. Try again.", "Этот пароль не подошёл. Попробуйте снова.")
                    else tr("This backup is protected. Enter its password.", "Эта копия защищена. Введите пароль."),
                    size = 14, color = if (pwWrong) Ink.colors.error else Ink.colors.subtle
                )
                ScField(pw, { pw = it }, tr("Password", "Пароль"), Modifier.fillMaxWidth(), autoFocus = true, password = true)
            }
        }
    }

    private fun runWork(message: String, onPassword: ((Boolean) -> Unit)? = null, task: () -> String) {
        busy = message
        result = null
        Thread {
            val text = try { task() } catch (e: BackupCrypto.PasswordNeeded) {
                "NEEDPW"
            } catch (e: BackupCrypto.WrongPassword) {
                "WRONGPW"
            } catch (e: Throwable) { Diag.handle(e);
                "ERROR: " + (e.message ?: e.javaClass.simpleName)
            }
            if ((text == "NEEDPW" || text == "WRONGPW") && onPassword != null) {
                runOnUiThread {
                    busy = null
                    onPassword(text == "WRONGPW")
                }
                return@Thread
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
