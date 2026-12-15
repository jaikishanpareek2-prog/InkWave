package com.inkwave.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File
import java.io.IOException

/**
 * Browse a WebDAV cloud folder (Nextcloud, ownCloud and others), open PDFs from it and send files to it.
 * With a file in the intent it works as a folder chooser for that upload.
 */
class WebDavActivity : ComponentActivity() {
    private var cfg by mutableStateOf<DavSecret.Config?>(null)
    private var rootUrl = ""
    private var curUrl by mutableStateOf("")
    private var entries by mutableStateOf<List<DavEntry>>(emptyList())
    private var busy by mutableStateOf<String?>(null)
    private var error by mutableStateOf<String?>(null)
    private var pick by mutableStateOf<DavEntry?>(null)
    private var newFolder by mutableStateOf(false)
    private var folderName by mutableStateOf("")
    private var discDlg by mutableStateOf(false)
    private var fUrl by mutableStateOf("")
    private var fUser by mutableStateOf("")
    private var fPass by mutableStateOf("")
    private var uploadUri: Uri? = null
    private var saveWhat: DavEntry? = null
    private var curLabel by mutableStateOf("")

    private val uploader = registerForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) sendFile(u, curUrl)
    }
    private val saver = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { u ->
        if (u != null) saveCopy(u)
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        uploadUri = intent.data
        val saved = try { DavSecret.load(this) } catch (e: Exception) { null }
        if (saved != null) {
            cfg = saved
            rootUrl = saved.url
            curUrl = saved.url
            fUrl = saved.url
            fUser = saved.user
            refresh()
        }
        setContent {
            InkWaveTheme(ThemeStore.load(LocalContext.current)) {
                InkSystemBars()
                BackHandler { if (busy == null) up() }
                Screen()
                val m = busy
                if (m != null) BusyDialog(m, null)
                val p = pick
                if (p != null) {
                    ScDialog(
                        title = p.name,
                        onDismiss = { pick = null },
                        dismiss = { ScTextBtn(tr("Close", "Закрыть"), { pick = null }) }
                    ) {
                        Column {
                            ScRow(tr("Open", "Открыть")) { pick = null; openPdf(p) }
                            ScRow(tr("Save a copy on this phone", "Сохранить копию на телефон")) { saveWhat = p; pick = null; saver.launch(p.name) }
                        }
                    }
                }
                if (newFolder) {
                    ScDialog(
                        title = tr("New folder", "Новая папка"),
                        onDismiss = { newFolder = false },
                        confirm = { ScTextBtn(tr("Create", "Создать"), { newFolder = false; makeFolder(folderName.trim()) }) },
                        dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { newFolder = false }) }
                    ) { ScField(folderName, { folderName = it }, tr("Folder name", "Имя папки"), autoFocus = true) }
                }
                if (discDlg) {
                    ScDialog(
                        title = tr("Disconnect?", "Отключить?"),
                        onDismiss = { discDlg = false },
                        confirm = { ScTextBtn(tr("Disconnect", "Отключить"), { discDlg = false; disconnect() }) },
                        dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { discDlg = false }) }
                    ) { InkText(tr("The saved login is removed from this phone. Your files in the cloud stay as they are.", "Сохранённый вход удалится с телефона. Файлы в облаке останутся."), size = 15, color = Ink.colors.text) }
                }
            }
        }
    }

    private fun up() {
        val c = cfg
        if (c == null) { finish(); return }
        val p = DavParse.parent(curUrl, rootUrl)
        if (p == null) finish() else { curUrl = p; refresh() }
    }

    private fun message(e: Throwable): String = when {
        e is WebDavClient.Fail && (e.code == 401 || e.code == 403) -> tr("Wrong user name or password", "Неверное имя или пароль")
        e is WebDavClient.Fail && e.code == 404 -> tr("Folder not found", "Папка не найдена")
        e is WebDavClient.Fail && e.code == 413 -> tr("The file is too big", "Файл слишком большой")
        e is WebDavClient.Fail && e.code == 507 -> tr("The cloud storage is full", "В облаке нет места")
        e is WebDavClient.Fail -> tr("The server answered with an error (", "Сервер ответил ошибкой (") + e.code + ")"
        e is IOException -> tr("No connection to the server", "Нет связи с сервером")
        else -> tr("Something went wrong", "Что-то пошло не так")
    }

    private fun refresh() {
        val c = cfg ?: return
        val url = curUrl
        busy = tr("Opening the folder…", "Открываю папку…")
        error = null
        Thread {
            var list: List<DavEntry> = emptyList()
            var err: String? = null
            try {
                list = WebDavClient.list(c, url)
            } catch (e: Throwable) { Diag.handle(e);
                err = message(e)
            }
            runOnUiThread {
                if (url == curUrl) {
                    entries = list
                    error = err
                    curLabel = try { java.net.URLDecoder.decode(java.net.URI(url).path.removePrefix(java.net.URI(rootUrl).path).ifEmpty { "/" }, "UTF-8") } catch (e: Exception) { "/" }
                }
                busy = null
            }
        }.start()
    }

    private fun connect() {
        val raw = fUrl.trim()
        val user = fUser.trim()
        val pass = fPass
        if (raw.isEmpty() || user.isEmpty() || pass.isEmpty()) {
            Toast.makeText(this, tr("Fill in all three fields", "Заполни все три поля"), Toast.LENGTH_LONG).show()
            return
        }
        val url = if (raw.contains("://")) raw else "https://$raw"
        if (!DavParse.allowed(url)) {
            Toast.makeText(this, tr("Use an https address. Plain http works only on your home network.", "Нужен адрес https. Обычный http работает только в домашней сети."), Toast.LENGTH_LONG).show()
            return
        }
        busy = tr("Connecting…", "Подключаюсь…")
        Thread {
            val candidates = ArrayList<String>()
            if (DavParse.looksLikeServerRoot(url)) candidates.add(DavParse.nextcloudRoot(url, user))
            candidates.add(url.trimEnd('/') + "/")
            var ok: String? = null
            var err: String? = null
            for (cu in candidates) {
                try {
                    val code = WebDavClient.check(DavSecret.Config(cu, user, pass), cu)
                    if (code == 207) { ok = cu; break }
                    if (code == 401 || code == 403) { err = tr("Wrong user name or password", "Неверное имя или пароль"); break }
                } catch (e: Throwable) { Diag.handle(e);
                    err = message(e)
                }
            }
            runOnUiThread {
                busy = null
                val g = ok
                if (g == null) {
                    Toast.makeText(this, err ?: tr("This address does not look like a cloud folder", "Этот адрес не похож на облачную папку"), Toast.LENGTH_LONG).show()
                } else {
                    val conf = DavSecret.Config(g, user, pass)
                    try { DavSecret.save(this, conf) } catch (e: Exception) {
                        Toast.makeText(this, tr("Could not store the login safely", "Не удалось безопасно сохранить вход"), Toast.LENGTH_LONG).show()
                        return@runOnUiThread
                    }
                    cfg = conf
                    rootUrl = g
                    curUrl = g
                    fPass = ""
                    refresh()
                }
            }
        }.start()
    }

    private fun disconnect() {
        DavSecret.clear(this)
        cfg = null
        entries = emptyList()
        fPass = ""
    }

    private fun fileName(u: Uri): String {
        var n = "file.pdf"
        try {
            contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) n = it.getString(0) ?: n }
        } catch (e: Exception) {
        }
        return n
    }

    private fun sendFile(u: Uri, folder: String) {
        val c = cfg ?: return
        busy = tr("Sending to the cloud…", "Отправляю в облако…")
        Thread {
            var err: String? = null
            try {
                var name = fileName(u).replace('/', '_')
                if (!name.lowercase().endsWith(".pdf")) name += ".pdf"
                val size = try { contentResolver.openFileDescriptor(u, "r")?.use { it.statSize } ?: -1L } catch (e: Exception) { -1L }
                contentResolver.openInputStream(u)?.use { WebDavClient.upload(c, DavParse.join(folder, name), it, size) } ?: throw IOException("open")
            } catch (e: Throwable) { Diag.handle(e);
                err = message(e)
            }
            runOnUiThread {
                busy = null
                if (err != null) Toast.makeText(this, err, Toast.LENGTH_LONG).show()
                else {
                    Toast.makeText(this, tr("Sent to the cloud", "Отправлено в облако"), Toast.LENGTH_LONG).show()
                    if (uploadUri != null) finish() else refresh()
                }
            }
        }.start()
    }

    private fun makeFolder(name: String) {
        val c = cfg ?: return
        if (name.isEmpty()) return
        busy = tr("Creating the folder…", "Создаю папку…")
        val base = curUrl
        Thread {
            var err: String? = null
            try { WebDavClient.mkcol(c, DavParse.join(base, name, true)) } catch (e: Throwable) { Diag.handle(e); err = message(e) }
            runOnUiThread {
                busy = null
                folderName = ""
                if (err != null) Toast.makeText(this, err, Toast.LENGTH_LONG).show() else refresh()
            }
        }.start()
    }

    private fun download(e: DavEntry, out: File, then: () -> Unit) {
        val c = cfg ?: return
        busy = tr("Downloading…", "Скачиваю…")
        val url = DavParse.join(curUrl, e.name)
        Thread {
            var err: String? = null
            try { WebDavClient.download(c, url, out) } catch (x: Throwable) { Diag.handle(x); err = message(x); out.delete() }
            runOnUiThread {
                busy = null
                if (err != null) Toast.makeText(this, err, Toast.LENGTH_LONG).show() else then()
            }
        }.start()
    }

    private fun openPdf(e: DavEntry) {
        val dir = File(cacheDir, "dav")
        dir.mkdirs()
        val safe = e.name.replace(Regex("[^\\p{L}\\p{N} _.-]"), "_").ifBlank { "file.pdf" }
        val f = File(dir, safe)
        // only the file being replaced goes; another PDF that is still open keeps its copy
        f.delete()
        download(e, f) {
            val u = Uri.Builder().scheme("content").authority("com.inkwave.app.scans").appendPath("_dav").appendPath(safe).build()
            PdfViewActivity.open(this, u)
        }
    }

    private fun saveCopy(u: Uri) {
        val e = saveWhat ?: return
        val tmp = File(cacheDir, "dav_copy.pdf")
        download(e, tmp) {
            Thread {
                var ok = true
                try { contentResolver.openOutputStream(u)?.use { o -> tmp.inputStream().use { it.copyTo(o) } } ?: run { ok = false } } catch (x: Exception) { Diag.handle(x); ok = false }
                tmp.delete()
                runOnUiThread { Toast.makeText(this, if (ok) tr("Saved", "Сохранено") else tr("Could not save the file", "Не удалось сохранить файл"), Toast.LENGTH_LONG).show() }
            }.start()
        }
    }

    @androidx.compose.runtime.Composable
    private fun Screen() {
        val c = Ink.colors
        val conf = cfg
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding().imePadding()) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                ScRound(Modifier.semantics { contentDescription = tr("Back", "Назад") }, onClick = { if (busy == null) up() }) { InkIcon(IconKind.BACK, c.text, Modifier.size(26.dp)) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    InkText(tr("Nextcloud and WebDAV", "Nextcloud и WebDAV"), size = 26, weight = FontWeight.Bold, maxLines = 1)
                    if (conf != null) InkText(curLabel.ifEmpty { "/" }, size = 13, color = c.subtle, maxLines = 1)
                }
                if (conf != null) ScChip(tr("Disconnect", "Отключить")) { discDlg = true }
            }
            if (conf == null) Connect() else Browser()
        }
    }

    @androidx.compose.runtime.Composable
    private fun Connect() {
        val c = Ink.colors
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface2).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InkText(tr("Connect your cloud", "Подключи своё облако"), size = 18, weight = FontWeight.Bold, color = c.text)
                InkText(tr("Works with Nextcloud, ownCloud and any WebDAV server.", "Работает с Nextcloud, ownCloud и любым сервером WebDAV."), size = 14, color = c.subtle)
                ScField(fUrl, { fUrl = it }, tr("Server address, like cloud.example.com", "Адрес сервера, например cloud.example.com"))
                ScField(fUser, { fUser = it }, tr("User name", "Имя пользователя"))
                ScField(fPass, { fPass = it }, tr("Password", "Пароль"), password = true)
                InkText(tr("Tip: in Nextcloud make an app password in Settings, Security. The password is locked with a key in your phone's secure storage and goes only to your server.", "Совет: в Nextcloud создай пароль приложения в Настройки, Безопасность. Пароль хранится под защитой ключа в защищённом хранилище телефона и уходит только на твой сервер."), size = 12, color = c.subtle)
                InkButton(tr("Connect", "Подключить"), { connect() }, Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    @androidx.compose.runtime.Composable
    private fun Browser() {
        val c = Ink.colors
        val upload = uploadUri != null
        val atRoot = DavParse.parent(curUrl, rootUrl) == null
        Column(Modifier.fillMaxSize()) {
            if (upload) InkText(tr("Choose the folder for this file", "Выбери папку для этого файла"), size = 14, color = c.subtle, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
            val shown = entries.filter { it.isDir || (!upload && it.name.lowercase().endsWith(".pdf")) }
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                val e = error
                if (e != null) item { InkText(e, size = 15, color = c.error, modifier = Modifier.padding(8.dp)) }
                if (!atRoot) item {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface2).scTap { up() }.padding(16.dp)) {
                        InkText("..  " + tr("Up one folder", "Вверх на папку"), size = 16, color = c.text)
                    }
                }
                items(shown) { en ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface2)
                            .scTap { if (en.isDir) { curUrl = DavParse.join(curUrl, en.name, true); refresh() } else pick = en }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        InkText(if (en.isDir) "📁" else "📄", size = 20)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            InkText(en.name, size = 16, weight = FontWeight.Medium, color = c.text, maxLines = 2)
                            if (!en.isDir && en.size >= 0) InkText(String.format(java.util.Locale.US, "%.1f MB", en.size / 1048576.0), size = 12, color = c.subtle)
                        }
                    }
                }
                if (shown.isEmpty() && error == null && busy == null) item {
                    InkText(if (upload) tr("No folders here. You can send the file to this folder.", "Здесь нет папок. Файл можно отправить в эту папку.") else tr("No folders or PDFs here.", "Здесь нет папок и PDF."), size = 15, color = c.subtle, modifier = Modifier.padding(12.dp))
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (upload) {
                    InkButton(tr("Send here", "Отправить сюда"), { sendFile(uploadUri!!, curUrl) }, Modifier.fillMaxWidth())
                } else {
                    InkButton(tr("Send a PDF here", "Отправить сюда PDF"), { uploader.launch(arrayOf("application/pdf")) }, Modifier.fillMaxWidth())
                }
                InkButton(tr("New folder", "Новая папка"), { folderName = ""; newFolder = true }, Modifier.fillMaxWidth(), filled = false)
            }
        }
    }

    companion object
}
