package com.inkwave.app

import android.content.Context
import android.net.Uri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import org.json.JSONObject

/** Periodic backup; only runs on an unmetered network and only after the user has granted Drive access. */
class DriveAutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val archive = File(applicationContext.cacheDir, "inkwave-auto-backup.zip")
        return try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/drive.appdata")))
                .build()
            val auth = Tasks.await(Identity.getAuthorizationClient(applicationContext).authorize(request))
            // A background worker cannot show Google's consent UI. The user must grant access in the Drive screen first.
            if (auth.hasResolution() || auth.accessToken.isNullOrBlank()) {
                recordStatus("failed", "Google Drive permission needs to be granted again. Open InkWave's Drive backup screen.")
                InkNotify.event(applicationContext, "errors", tr("Backup needs permission", "Копии нужно разрешение"), tr("Open the Drive backup screen and allow access again.", "Откройте экран копии на Диске и снова разрешите доступ."))
                return Result.failure()
            }
            BackupArchive.export(applicationContext, Uri.fromFile(archive))
            upload(auth.accessToken!!, archive)
            recordStatus("success", "Automatic backup uploaded.")
            InkNotify.event(applicationContext, "backup", tr("Backup finished", "Копия готова"), tr("Your daily backup was uploaded to Google Drive.", "Ежедневная копия загружена на Google Диск."))
            Result.success()
        } catch (e: Exception) {
            val friendly = friendlyDriveError(e, false)
            recordStatus("failed", friendly)
            if (runAttemptCount == 0) InkNotify.event(applicationContext, "errors", tr("Backup problem", "Проблема с копией"), friendly)
            // Do not retry forever: after 5 attempts wait for the next daily run.
            if (runAttemptCount >= 4) Result.failure() else Result.retry()
        } finally {
            archive.delete()
        }
    }

    private fun recordStatus(status: String, message: String) {
        applicationContext.getSharedPreferences("inkwave_cloud_backup", Context.MODE_PRIVATE)
            .edit()
            .putString("last_status", status)
            .putString("last_message", message.take(500))
            .putLong("last_at", System.currentTimeMillis())
            .apply()
    }

    private fun upload(token: String, file: File) {
        val existingId = findExistingBackupId(token)
        val metadata = JSONObject().put("name", "InkWave_Backup.zip")
        if (existingId == null) metadata.put("parents", org.json.JSONArray().put("appDataFolder"))
        val endpoint = if (existingId == null)
            "https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&fields=id,name"
        else "https://www.googleapis.com/upload/drive/v3/files/$existingId?uploadType=resumable&fields=id,name"
        val init = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            if (existingId != null) setRequestProperty("X-HTTP-Method-Override", "PATCH")
            connectTimeout = 20000
            readTimeout = 30000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("X-Upload-Content-Type", "application/zip")
            setRequestProperty("X-Upload-Content-Length", file.length().toString())
        }
        init.outputStream.use { it.write(metadata.toString().toByteArray(Charsets.UTF_8)) }
        val initCode = init.responseCode
        if (initCode !in 200..299) {
            val detail = try { init.errorStream?.bufferedReader()?.use { it.readText() } ?: "" } catch (_: Exception) { "" }
            init.disconnect()
            error("Drive upload setup failed (HTTP $initCode): ${detail.take(200)}")
        }
        val uploadUrl = init.getHeaderField("Location")
        init.disconnect()
        check(!uploadUrl.isNullOrBlank()) { "Drive did not provide a resumable upload URL." }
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
        val code = media.responseCode
        if (code !in 200..299) {
            val detail = try { media.errorStream?.bufferedReader()?.use { it.readText() } ?: "" } catch (_: Exception) { "" }
            media.disconnect()
            error("Drive upload failed (HTTP $code): ${detail.take(200)}")
        }
        media.inputStream?.close()
        media.disconnect()
    }

    private fun findExistingBackupId(token: String): String? {
        val query = "name = 'InkWave_Backup.zip' and 'appDataFolder' in parents and trashed = false"
        val url = "https://www.googleapis.com/drive/v3/files?q=" +
            java.net.URLEncoder.encode(query, "UTF-8") +
            "&spaces=appDataFolder&orderBy=modifiedTime%20desc&pageSize=1&fields=files(id)"
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20000
            readTimeout = 30000
            setRequestProperty("Authorization", "Bearer $token")
        }
        val code = connection.responseCode
        if (code !in 200..299) {
            connection.disconnect()
            error("Drive backup lookup failed (HTTP $code).")
        }
        val response = connection.inputStream.bufferedReader().use { it.readText() }
        connection.disconnect()
        val files = JSONObject(response).optJSONArray("files")
        return if (files == null || files.length() == 0) null else files.getJSONObject(0).getString("id")
    }

    companion object {
        private const val WORK_NAME = "inkwave-daily-drive-backup"

        fun enable(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.UNMETERED)
                .build()
            val work = WorkManager.getInstance(context)
            val firstBackup = OneTimeWorkRequestBuilder<DriveAutoBackupWorker>()
                .setConstraints(constraints)
                .build()
            work.enqueueUniqueWork("inkwave-first-drive-backup", ExistingWorkPolicy.KEEP, firstBackup)
            val request = PeriodicWorkRequestBuilder<DriveAutoBackupWorker>(24, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            work.enqueueUniquePeriodicWork(
                WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request
            )
            context.getSharedPreferences("inkwave_cloud_backup", Context.MODE_PRIVATE)
                .edit().putBoolean("auto_enabled", true).apply()
        }

        fun disable(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            WorkManager.getInstance(context).cancelUniqueWork("inkwave-first-drive-backup")
            context.getSharedPreferences("inkwave_cloud_backup", Context.MODE_PRIVATE)
                .edit().putBoolean("auto_enabled", false).apply()
        }

        fun isEnabled(context: Context): Boolean =
            context.getSharedPreferences("inkwave_cloud_backup", Context.MODE_PRIVATE)
                .getBoolean("auto_enabled", false)
    }
}
