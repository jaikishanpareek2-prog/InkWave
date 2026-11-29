package com.inkwave.app

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Manual Google Drive backup in the InkWave style. Uses only InkWave's private appDataFolder. */
// Short, readable messages. Raw exception text can hold technical or account details, so it is not shown.
internal fun friendlyDriveError(e: Throwable, authorization: Boolean): String = when {
    e is java.net.UnknownHostException || e is java.net.SocketTimeoutException || e is java.io.IOException ->
        tr("Network problem. Check your connection and try again.", "Проблема с сетью. Проверьте соединение и попробуйте снова.")
    authorization ->
        tr("Google Drive access was not completed. Please try again.", "Доступ к Google Диску не завершён. Попробуйте снова.")
    else ->
        tr("Google Drive could not finish this. Please try again.", "Google Диск не смог завершить операцию. Попробуйте снова.")
}

class DriveBackupActivity : ComponentActivity() {
    private enum class Action { BACKUP, RESTORE, ENABLE_AUTO }
    private var pendingAction: Action? = null
    private var statusText by mutableStateOf("")
    private var working by mutableStateOf(false)

    private val authorizationLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK || result.data == null) {
            showStatus(tr("Google Drive permission was not granted.", "Разрешение Google Диска не предоставлено."))
            return@registerForActivityResult
        }
        try {
            val auth = Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(result.data!!)
            val token = auth.accessToken ?: error("Google did not return an access token.")
            val action = pendingAction ?: return@registerForActivityResult
            pendingAction = null
            perform(action, token)
        } catch (e: Exception) {
            showStatus(friendlyDriveError(e, true))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        statusText = buildStatus()
        setContent {
            val ctx = LocalContext.current
            val auto = remember { DriveAutoBackupWorker.isEnabled(ctx) }
            var confirm by remember { mutableStateOf<Action?>(null) }
            InkWaveTheme(ThemeStore.load(ctx)) {
                InkSystemBars()
                Column(
                    Modifier.fillMaxSize().background(Ink.colors.bg).verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BkHeader(tr("Google Drive backup", "Резервная копия Google Диска")) { finish() }
                    BkStatus(working, statusText)
                    Entrance(0) {
                        InkGroup {
                            InkRow(
                                RowPos.FIRST,
                                tr("Back up to Google Drive", "Сохранить на Google Диск"),
                                tr("Create and upload a ZIP backup to InkWave's private Drive folder.", "Создайте ZIP-копию и загрузите её в закрытую папку InkWave на Диске."),
                                modifier = Modifier.inkClick { if (!working) authorize(Action.BACKUP) },
                                icon = { InkIcon(IconKind.FOLDER, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) },
                                trailing = { InkIcon(IconKind.CHEVRON, Ink.colors.subtle, Modifier.size(20.dp)) }
                            )
                            InkRow(
                                RowPos.MIDDLE,
                                tr("Restore latest Drive backup", "Восстановить последнюю копию"),
                                tr("Restore the latest cloud copy. New items are added and existing documents are kept.", "Восстановите последнюю облачную копию. Новые элементы добавляются, существующие документы сохраняются."),
                                modifier = Modifier.inkClick { if (!working) confirm = Action.RESTORE },
                                icon = { InkIcon(IconKind.DROP, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) },
                                trailing = { InkIcon(IconKind.CHEVRON, Ink.colors.subtle, Modifier.size(20.dp)) }
                            )
                            InkRow(
                                RowPos.LAST,
                                if (auto) tr("Disable automatic backups", "Отключить автоматическое копирование")
                                else tr("Enable daily Wi-Fi / unmetered backups", "Включить ежедневное копирование по Wi-Fi / без тарификации"),
                                if (auto) tr("Stop the daily automatic backup. Manual backups stay available.", "Остановить ежедневное автоматическое копирование. Ручное копирование останется доступным.")
                                else tr("InkWave backs up about once a day when your phone is on an unmetered network.", "InkWave создаёт копию примерно раз в день, когда телефон в сети без тарификации."),
                                modifier = Modifier.inkClick {
                                    if (!working) {
                                        if (auto) {
                                            DriveAutoBackupWorker.disable(this@DriveBackupActivity)
                                            showStatus(tr("Automatic backups disabled.", "Автоматическое копирование отключено."))
                                            recreate()
                                        } else {
                                            confirm = Action.ENABLE_AUTO
                                        }
                                    }
                                },
                                icon = { InkIcon(IconKind.SPARK, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) },
                                trailing = { InkIcon(IconKind.CHEVRON, Ink.colors.subtle, Modifier.size(20.dp)) }
                            )
                        }
                    }
                }
                val ask = confirm
                if (ask == Action.RESTORE) {
                    BkConfirm(
                        tr("Restore cloud backup?", "Восстановить облачную копию?"),
                        tr("New documents will be added. Existing document IDs will be skipped and library items merged.", "Новые документы будут добавлены. Существующие документы будут пропущены, а библиотека объединена."),
                        tr("Continue", "Продолжить"),
                        onYes = { confirm = null; authorize(Action.RESTORE) },
                        onNo = { confirm = null }
                    )
                } else if (ask == Action.ENABLE_AUTO) {
                    BkConfirm(
                        tr("Enable automatic backups?", "Включить автоматическое копирование?"),
                        tr("InkWave will create a backup about once a day when Android reports an unmetered network. Google Drive permission must be granted first.", "InkWave будет создавать копию примерно раз в день, когда Android сообщает о сети без тарификации. Сначала нужно разрешить доступ к Google Диску."),
                        tr("Continue", "Продолжить"),
                        onYes = { confirm = null; authorize(Action.ENABLE_AUTO) },
                        onNo = { confirm = null }
                    )
                }
            }
        }
    }

    private fun buildStatus(): String {
        val prefs = getSharedPreferences("inkwave_cloud_backup", MODE_PRIVATE)
        val automatic = if (DriveAutoBackupWorker.isEnabled(this))
            tr("Daily automatic backup is enabled for unmetered networks.", "Ежедневное копирование включено для сетей без тарификации.")
        else tr("Automatic backup is off. Manual uploads and restores are available.", "Автоматическое копирование выключено. Доступны ручная отправка и восстановление.")
        val last = prefs.getString("last_status", null)
        val lastMessage = prefs.getString("last_message", null)
        val lastAt = prefs.getLong("last_at", 0L)
        val lastLine = if (last == null) "" else "\n" + tr("Last automatic backup: ", "Последняя автоматическая копия: ") +
            (if (last == "success") tr("success", "успешно") else tr("failed", "ошибка")) +
            (if (lastMessage.isNullOrBlank()) "" else " ($lastMessage)") +
            (if (lastAt > 0L) "\n" + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(lastAt)) else "")
        return automatic + lastLine + "\n\n" +
            tr("Backups are stored in InkWave's private Drive app folder, which is hidden from the normal Drive file list.", "Копии хранятся в закрытой папке InkWave на Диске, скрытой в обычном списке файлов Диска.")
    }

    private fun authorize(action: Action) {
        pendingAction = action
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/drive.appdata")))
            .build()
        Identity.getAuthorizationClient(this).authorize(request)
            .addOnSuccessListener { result ->
                if (result.hasResolution()) {
                    val pending = result.pendingIntent
                    if (pending == null) {
                        pendingAction = null
                        showStatus(tr("Google authorization could not start.", "Не удалось начать авторизацию Google."))
                    } else {
                        try {
                            authorizationLauncher.launch(
                                androidx.activity.result.IntentSenderRequest.Builder(pending.intentSender).build()
                            )
                        } catch (e: Exception) {
                            pendingAction = null
                            showStatus(tr("Could not open Google permission screen.", "Не удалось открыть окно разрешений Google."))
                        }
                    }
                } else {
                    val token = result.accessToken
                    if (token.isNullOrBlank()) {
                        pendingAction = null
                        showStatus(tr("Google did not return an access token.", "Google не вернул токен доступа."))
                    } else {
                        val selected = pendingAction ?: return@addOnSuccessListener
                        pendingAction = null
                        perform(selected, token)
                    }
                }
            }
            .addOnFailureListener { e ->
                pendingAction = null
                showStatus(friendlyDriveError(e, true))
            }
    }

    private fun perform(action: Action, token: String) {
        if (action == Action.ENABLE_AUTO) {
            DriveAutoBackupWorker.enable(this)
            showStatus(tr("Daily automatic backup enabled for unmetered networks.", "Ежедневное резервное копирование включено для сетей без тарификации."))
            recreate()
            return
        }
        showStatus(tr("Working with Google Drive…", "Работа с Google Диском…"))
        working = true
        Thread {
            try {
                when (action) {
                    Action.BACKUP -> {
                        val archive = File(cacheDir, "inkwave-drive-backup.zip")
                        try {
                            BackupArchive.export(this, Uri.fromFile(archive))
                            upload(token, archive)
                        } finally { archive.delete() }
                        InkNotify.event(this, "backup", tr("Backup finished", "Копия готова"), tr("Your backup was uploaded to Google Drive.", "Копия загружена на Google Диск."))
                        runOnUiThread { showStatus(tr("Backup uploaded to your Google Drive.", "Резервная копия сохранена на Google Диск.")) }
                    }
                    Action.RESTORE -> {
                        val remote = latestBackup(token)
                        val archive = File(cacheDir, "inkwave-drive-restore.zip")
                        try {
                            download(token, remote.first, archive)
                            val result = BackupArchive.restore(this, Uri.fromFile(archive))
                            InkNotify.event(this, "backup", tr("Restore finished", "Восстановление завершено"), tr("Your Drive backup was restored.", "Копия с Google Диска восстановлена."))
                            runOnUiThread {
                                showStatus(tr("Restore complete. Imported ", "Восстановление завершено. Добавлено ") +
                                    result.importedDocuments + tr(" documents; skipped ", " документов; пропущено ") +
                                    result.skippedDocuments + ".")
                            }
                        } finally { archive.delete() }
                    }
                    Action.ENABLE_AUTO -> Unit
                }
            } catch (e: Exception) {
                InkNotify.event(this, "errors", tr("Drive problem", "Проблема с Диском"), friendlyDriveError(e, false))
                runOnUiThread { showStatus(friendlyDriveError(e, false)) }
            }
        }.start()
    }

    private fun upload(token: String, file: File) {
        val existingId = findExistingBackupId(token)
        val metadata = JSONObject().put("name", "InkWave_Backup.zip")
        if (existingId == null) metadata.put("parents", org.json.JSONArray().put("appDataFolder"))
        val endpoint = if (existingId == null)
            "https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&fields=id,name,modifiedTime"
        else "https://www.googleapis.com/upload/drive/v3/files/$existingId?uploadType=resumable&fields=id,name,modifiedTime"
        val init = open(endpoint, token, "POST")
        if (existingId != null) init.setRequestProperty("X-HTTP-Method-Override", "PATCH")
        init.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        init.setRequestProperty("X-Upload-Content-Type", "application/zip")
        init.setRequestProperty("X-Upload-Content-Length", file.length().toString())
        init.doOutput = true
        init.outputStream.use { it.write(metadata.toString().toByteArray(Charsets.UTF_8)) }
        val code = init.responseCode
        if (code !in 200..299) {
            val body = try { init.errorStream?.bufferedReader()?.use { it.readText() } ?: "" } catch (_: Exception) { "" }
            init.disconnect()
            throw IllegalStateException("Google Drive upload setup failed (HTTP $code)" + if (body.isNotBlank()) ": " + body.take(300) else "")
        }
        val uploadUrl = init.getHeaderField("Location")
        init.disconnect()
        check(!uploadUrl.isNullOrBlank()) { "Google Drive did not provide a resumable upload URL." }
        val media = (URL(uploadUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            connectTimeout = 20000
            readTimeout = 120000
            doOutput = true
            setFixedLengthStreamingMode(file.length())
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "application/zip")
        }
        media.outputStream.use { out -> file.inputStream().use { it.copyTo(out) } }
        val mediaCode = media.responseCode
        if (mediaCode !in 200..299) {
            val body = try { media.errorStream?.bufferedReader()?.use { it.readText() } ?: "" } catch (_: Exception) { "" }
            media.disconnect()
            throw IllegalStateException("Google Drive upload failed (HTTP $mediaCode)" + if (body.isNotBlank()) ": " + body.take(300) else "")
        }
        media.inputStream?.close()
        media.disconnect()
    }

    private fun findExistingBackupId(token: String): String? {
        val query = "name = 'InkWave_Backup.zip' and 'appDataFolder' in parents and trashed = false"
        val url = "https://www.googleapis.com/drive/v3/files?q=" + enc(query) +
            "&spaces=appDataFolder&orderBy=modifiedTime%20desc&pageSize=1&fields=files(id)"
        val files = JSONObject(readResponse(open(url, token, "GET"))).optJSONArray("files")
        return if (files == null || files.length() == 0) null else files.getJSONObject(0).getString("id")
    }

    private fun latestBackup(token: String): Pair<String, String> {
        val query = "name = 'InkWave_Backup.zip' and 'appDataFolder' in parents and trashed = false"
        val url = "https://www.googleapis.com/drive/v3/files?q=" + enc(query) +
            "&spaces=appDataFolder&orderBy=modifiedTime%20desc&pageSize=1&fields=files(id,name,modifiedTime)"
        val connection = open(url, token, "GET")
        val response = readResponse(connection)
        val files = JSONObject(response).optJSONArray("files")
        check(files != null && files.length() > 0) { "No InkWave backup was found in this Google account." }
        val item = files!!.getJSONObject(0)
        return item.getString("id") to item.optString("name", "InkWave_Backup.zip")
    }

    private fun download(token: String, id: String, destination: File) {
        val connection = open("https://www.googleapis.com/drive/v3/files/$id?alt=media", token, "GET")
        check(connection.responseCode in 200..299) { "Google Drive download failed (HTTP ${connection.responseCode})." }
        connection.inputStream.use { input -> destination.outputStream().use { input.copyTo(it) } }
        check(destination.isFile && destination.length() > 0L) { "Downloaded backup is empty." }
    }

    private fun open(url: String, token: String, method: String): HttpURLConnection {
        return (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20000
            readTimeout = 60000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/json")
        }
    }

    private fun checkSuccess(connection: HttpURLConnection) {
        val code = connection.responseCode
        if (code !in 200..299) {
            val body = try { connection.errorStream?.bufferedReader()?.use { it.readText() } ?: "" } catch (_: Exception) { "" }
            throw IllegalStateException("Google Drive returned HTTP $code" + if (body.isNotBlank()) ": " + body.take(300) else "")
        }
        connection.inputStream?.close()
        connection.disconnect()
    }

    private fun readResponse(connection: HttpURLConnection): String {
        val code = connection.responseCode
        if (code !in 200..299) {
            val body = try { connection.errorStream?.bufferedReader()?.use { it.readText() } ?: "" } catch (_: Exception) { "" }
            throw IllegalStateException("Google Drive returned HTTP $code" + if (body.isNotBlank()) ": " + body.take(300) else "")
        }
        return connection.inputStream.bufferedReader().use { it.readText() }.also { connection.disconnect() }
    }

    private fun showStatus(message: String) {
        statusText = message
        working = false
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
}
