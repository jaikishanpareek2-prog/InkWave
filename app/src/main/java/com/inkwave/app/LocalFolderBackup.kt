package com.inkwave.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Backups into a folder the user picked, with dates in the names and only the newest few kept. Needs no Google account. */
object LocalFolderBackup {
    class Version(val uri: Uri, val name: String, val size: Long)

    private const val FILE = "inkwave_local_backup"
    private const val WORK = "inkwave-daily-folder-backup"
    private fun prefs(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun folder(c: Context): Uri? = prefs(c).getString("tree", null)?.let { Uri.parse(it) }
    fun keep(c: Context): Int = prefs(c).getInt("keep", 5).let { if (BackupVersions.KEEP_CHOICES.contains(it)) it else 5 }
    fun setKeep(c: Context, n: Int) { prefs(c).edit().putInt("keep", n).apply() }
    fun auto(c: Context): Boolean = prefs(c).getBoolean("auto", false)

    fun setFolder(c: Context, tree: Uri) {
        try {
            c.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        } catch (e: Exception) {
        }
        prefs(c).edit().putString("tree", tree.toString()).apply()
    }

    fun folderName(c: Context): String? {
        val t = folder(c) ?: return null
        return try {
            val id = DocumentsContract.getTreeDocumentId(t)
            val doc = DocumentsContract.buildDocumentUriUsingTree(t, id)
            c.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            } ?: id.substringAfterLast(':').ifEmpty { id }
        } catch (e: Exception) { null }
    }

    /** All backups in the folder made by InkWave, newest first. Throws if the folder can no longer be read. */
    fun versions(c: Context): List<Version> {
        val t = folder(c) ?: return emptyList()
        val parent = DocumentsContract.buildChildDocumentsUriUsingTree(t, DocumentsContract.getTreeDocumentId(t))
        val out = ArrayList<Version>()
        val cols = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_SIZE)
        val q = c.contentResolver.query(parent, cols, null, null, null) ?: error("Cannot read the backup folder.")
        q.use {
            while (it.moveToNext()) {
                val name = it.getString(1) ?: continue
                if (!BackupVersions.isOurs(name)) continue
                out.add(Version(DocumentsContract.buildDocumentUriUsingTree(t, it.getString(0)), name, if (it.isNull(2)) 0L else it.getLong(2)))
            }
        }
        val order = BackupVersions.sortNewestFirst(out.map { it.name })
        return out.sortedBy { order.indexOf(it.name) }
    }

    /** Makes a dated backup and removes the oldest ones beyond the number to keep. Returns the file name. */
    fun backupNow(c: Context, password: String?): String {
        val t = folder(c) ?: error("No backup folder chosen.")
        val locked = !password.isNullOrEmpty()
        val name = BackupVersions.nameFor(System.currentTimeMillis(), locked)
        val parent = DocumentsContract.buildDocumentUriUsingTree(t, DocumentsContract.getTreeDocumentId(t))
        val doc = DocumentsContract.createDocument(c.contentResolver, parent, if (locked) "application/octet-stream" else "application/zip", name)
            ?: error("Cannot create a file in the backup folder.")
        try {
            BackupArchive.export(c, doc, password)
        } catch (e: Exception) {
            try { DocumentsContract.deleteDocument(c.contentResolver, doc) } catch (x: Exception) {}
            throw e
        }
        prune(c)
        return name
    }

    /** Old backups are removed after a new one is saved. The result is kept so a failure is shown, not hidden. */
    fun prune(c: Context) {
        var removed = 0
        var failed = 0
        try {
            val list = versions(c)
            val drop = BackupVersions.toPrune(list.map { it.name }, keep(c)).toSet()
            for (v in list) if (v.name in drop) {
                val ok = try { DocumentsContract.deleteDocument(c.contentResolver, v.uri) } catch (e: Exception) { false }
                if (ok) removed++ else failed++
            }
        } catch (e: Exception) {
            failed = -1
        }
        prefs(c).edit().putInt("prune_removed", removed).putInt("prune_failed", failed).apply()
    }

    /** A short note about the last cleanup of old backups, or empty when all went well and nothing was removed. */
    fun pruneNote(c: Context): String {
        val r = prefs(c).getInt("prune_removed", 0)
        val f = prefs(c).getInt("prune_failed", 0)
        return when {
            f < 0 -> tr("Warning: could not check old backups, so none were removed.", "Внимание: не удалось проверить старые копии, поэтому они не удалены.")
            f > 0 -> tr("Warning: $f old backup(s) could not be removed. Check the folder.", "Внимание: старые копии не удалены: $f. Проверьте папку.")
            r > 0 -> tr("Removed $r old backup(s).", "Удалено старых копий: $r.")
            else -> ""
        }
    }

    fun setAuto(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean("auto", on).apply()
        val wm = WorkManager.getInstance(c)
        if (on) {
            val req = PeriodicWorkRequestBuilder<FolderBackupWorker>(24, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).setRequiresStorageNotLow(true).build())
                .build()
            wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, req)
        } else {
            wm.cancelUniqueWork(WORK)
        }
    }
}

/** The daily copy into the backup folder. It has no password, because nobody is there to type one. */
class FolderBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        if (LocalFolderBackup.folder(c) == null) return Result.failure()
        return try {
            LocalFolderBackup.backupNow(c, null)
            InkNotify.event(c, "backup", tr("Backup finished", "Копия готова"), tr("Your daily backup was saved to your backup folder.", "Ежедневная копия сохранена в папку."))
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount == 0) InkNotify.event(c, "errors", tr("Backup problem", "Проблема с копией"),
                tr("The backup folder could not be used. Open Backup and choose the folder again.", "Папку для копий не удалось использовать. Откройте раздел копий и выберите папку снова."))
            if (runAttemptCount >= 2) Result.failure() else Result.retry()
        }
    }
}
