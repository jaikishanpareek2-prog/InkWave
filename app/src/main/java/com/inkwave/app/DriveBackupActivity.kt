package com.inkwave.app

import android.app.Activity
import android.app.AlertDialog
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Manual Google Drive backup. Uses only InkWave's private appDataFolder. */
class DriveBackupActivity : ComponentActivity() {
    private enum class Action { BACKUP, RESTORE, ENABLE_AUTO }
    private var pendingAction: Action? = null
    private lateinit var status: TextView
    private val palette by lazy { nativeInkPalette(this) }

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
            showStatus(tr("Drive authorization failed: ", "Ошибка доступа к Диску: ") + (e.message ?: ""))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = palette.bg
        window.navigationBarColor = palette.bg
        val scroll = android.widget.ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(palette.bg)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(palette.bg)
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(18), dp(20), dp(28))
        }
        scroll.addView(root)
        val title = TextView(this).apply {
            text = tr("Google Drive backup", "Резервная копия Google Диска")
            textSize = 28f
            setTextColor(palette.text)
            setPadding(0, dp(8), 0, dp(4))
        }
        status = TextView(this).apply {
            val prefs = getSharedPreferences("inkwave_cloud_backup", MODE_PRIVATE)
            val automatic = if (DriveAutoBackupWorker.isEnabled(this@DriveBackupActivity))
                tr("Daily automatic backup is enabled for unmetered networks.", "Ежедневное копирование включено для сетей без тарификации.")
            else tr("Automatic backup is off. Manual uploads and restores are available.", "Автоматическое копирование выключено. Доступны ручная отправка и восстановление.")
            val last = prefs.getString("last_status", null)
            val lastMessage = prefs.getString("last_message", null)
            val lastAt = prefs.getLong("last_at", 0L)
            val lastLine = if (last == null) "" else "\n" + tr("Last automatic backup: ", "Последняя автоматическая копия: ") +
                (if (last == "success") tr("success", "успешно") else tr("failed", "ошибка")) +
                (if (lastMessage.isNullOrBlank()) "" else " ($lastMessage)") +
                (if (lastAt > 0L) "\n" + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(lastAt)) else "")
            text = automatic + lastLine + "\n\n" +
                tr("Backups are stored in InkWave's private Drive app folder, which is hidden from the normal Drive file list.", "Копии хранятся в закрытой папке InkWave на Диске, скрытой в обычном списке файлов Диска.")
            textSize = 15f
            setTextColor(palette.subtle)
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(palette.surface2)
                cornerRadius = dp(26).toFloat()
            }
        }
        root.addView(title, LinearLayout.LayoutParams(-1, -2))
        root.addView(status, LinearLayout.LayoutParams(-1, -2))
        root.addView(actionButton(tr("Back up to Google Drive", "Сохранить на Google Диск")) { authorize(Action.BACKUP) })
        root.addView(actionButton(tr("Restore latest Drive backup", "Восстановить последнюю копию")) {
            AlertDialog.Builder(this)
                .setTitle(tr("Restore cloud backup?", "Восстановить облачную копию?"))
                .setMessage(tr("New documents will be added. Existing document IDs will be skipped and library items merged.", "Новые документы будут добавлены. Существующие документы будут пропущены, а библиотека объединена."))
                .setNegativeButton(tr("Cancel", "Отмена"), null)
                .setPositiveButton(tr("Continue", "Продолжить")) { _, _ -> authorize(Action.RESTORE) }
                .show()
        })
        root.addView(actionButton(
            if (DriveAutoBackupWorker.isEnabled(this)) tr("Disable automatic backups", "Отключить автоматическое копирование")
            else tr("Enable daily Wi-Fi / unmetered backups", "Включить ежедневное копирование по Wi-Fi / без тарификации")
        ) {
            if (DriveAutoBackupWorker.isEnabled(this)) {
                DriveAutoBackupWorker.disable(this)
                status.text = tr("Automatic backups disabled.", "Автоматическое копирование отключено.")
                recreate()
            } else {
                AlertDialog.Builder(this)
                    .setTitle(tr("Enable automatic backups?", "Включить автоматическое копирование?"))
                    .setMessage(tr("InkWave will create a backup about once a day when Android reports an unmetered network. Google Drive permission must be granted first.", "InkWave будет создавать копию примерно раз в день, когда Android сообщает о сети без тарификации. Сначала нужно разрешить доступ к Google Диску."))
                    .setNegativeButton(tr("Cancel", "Отмена"), null)
                    .setPositiveButton(tr("Continue", "Продолжить")) { _, _ -> authorize(Action.ENABLE_AUTO) }
                    .show()
            }
        })
        root.addView(actionButton(tr("Back", "Назад")) { finish() })
        setContentView(scroll)
    }

    private fun actionButton(label: String, click: () -> Unit): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(18))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(palette.primary)
                cornerRadius = dp(30).toFloat()
            }
            isClickable = true
            isFocusable = true
            val detail = when {
                label.contains("Back up", true) || label.contains("Сохранить", true) ->
                    tr("Create and upload a ZIP backup to InkWave's private Drive folder.", "Создайте ZIP-копию и загрузите её в закрытую папку InkWave на Диске.")
                label.contains("Restore", true) || label.contains("Восстановить", true) ->
                    tr("Restore the latest cloud copy. New items are added and existing documents are kept.", "Восстановите последнюю облачную копию. Новые элементы добавляются, существующие документы сохраняются.")
                label.contains("automatic", true) || label.contains("Автомат", true) || label.contains("Disable", true) || label.contains("Отключить", true) ->
                    tr("Choose whether InkWave should back up about once a day on an unmetered network.", "Выберите, нужно ли InkWave создавать копию примерно раз в день в сети без тарификации.")
                else -> tr("Return to Backup & Restore.", "Вернуться к резервному копированию.")
            }
            addView(TextView(this@DriveBackupActivity).apply {
                text = label
                textSize = 19f
                setTextColor(palette.text)
                typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            })
            addView(TextView(this@DriveBackupActivity).apply {
                text = detail
                textSize = 14f
                setTextColor(palette.text)
                alpha = 0.88f
                setPadding(0, dp(5), 0, 0)
            })
            setOnClickListener { click() }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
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
                showStatus(tr("Drive authorization failed: ", "Ошибка доступа к Диску: ") + (e.message ?: ""))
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
                InkNotify.event(this, "errors", tr("Drive problem", "Проблема с Диском"), e.message ?: e.javaClass.simpleName)
                runOnUiThread { showStatus(tr("Drive operation failed: ", "Ошибка Google Диска: ") + (e.message ?: e.javaClass.simpleName)) }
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
        if (!::status.isInitialized) {
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            return
        }
        status.text = message
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
    private fun tr(en: String, ru: String): String =
        if (resources.configuration.locales[0]?.language == "ru") ru else en
}
