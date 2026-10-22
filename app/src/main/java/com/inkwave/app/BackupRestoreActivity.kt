package com.inkwave.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

/** Local backup entry point. Local and Drive backups share BackupArchive's verified format. */
class BackupRestoreActivity : Activity() {
    private val createRequest = 7101
    private val restoreRequest = 7102
    private val palette by lazy { nativeInkPalette(this) }
    private val bg get() = palette.bg
    private val accent get() = palette.primary

    private fun toast2(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(28), dp(24), dp(24))
            setBackgroundColor(bg)
        }
        root.addView(TextView(this).apply {
            text = tr("Backup and Restore", "Резервное копирование и восстановление")
            setTextColor(palette.text)
            textSize = 25f
            setPadding(0, 0, 0, dp(18))
        })
        root.addView(TextView(this).apply {
            text = tr(
                "Keep a safe copy of your scans, PDFs, document library and saved signatures. Local backups are verified before restore. Restoring adds missing documents without replacing documents already on this phone.",
                "Сохраните копию сканов, PDF, библиотеки документов и подписей. Перед восстановлением локальная копия проверяется. Новые документы добавляются без замены уже сохранённых на телефоне."
            )
            setTextColor(palette.subtle)
            textSize = 15f
            setPadding(0, 0, 0, dp(24))
        })
        root.addView(actionButton(tr("Create backup", "Создать резервную копию")) {
            val i = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/zip"
                putExtra(Intent.EXTRA_TITLE, "InkWave-backup.zip")
            }
            startActivityForResult(i, createRequest)
        }, buttonParams())
        root.addView(actionButton(tr("Google Drive backup and restore", "Резервная копия и восстановление Google Диска")) {
            startActivity(Intent(this, DriveBackupActivity::class.java))
        }, buttonParams())
        root.addView(actionButton(tr("Restore from backup", "Восстановить из копии")) {
            AlertDialog.Builder(this)
                .setTitle(tr("Restore backup?", "Восстановить копию?"))
                .setMessage(tr(
                    "Choose an InkWave ZIP backup. The archive is checked before anything is imported. Existing document IDs are kept; missing documents are added and library entries are merged.",
                    "Выберите ZIP-копию InkWave. Архив будет проверен до импорта. Существующие документы сохраняются, недостающие добавляются, а записи библиотеки объединяются."
                ))
                .setNegativeButton(tr("Cancel", "Отмена"), null)
                .setPositiveButton(tr("Choose backup", "Выбрать копию")) { _, _ ->
                    val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                        putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/zip", "application/octet-stream"))
                    }
                    startActivityForResult(i, restoreRequest)
                }.show()
        }, buttonParams())
        root.addView(actionButton(tr("Back", "Назад")) { finish() }, buttonParams())
        setContentView(root)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun buttonParams(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(14)
        }

    private fun actionButton(label: String, click: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 17f
            gravity = Gravity.CENTER
            setTextColor(palette.text)
            setPadding(dp(16), dp(18), dp(16), dp(18))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(palette.surface2)
                cornerRadius = dp(22).toFloat()
                setStroke(dp(2), accent)
            }
            setOnClickListener { click() }
        }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        when (requestCode) {
            createRequest -> runWork(tr("Creating backup…", "Создаю копию…")) {
                BackupArchive.export(this, uri)
                tr("Backup saved and verified.", "Резервная копия сохранена.")
            }
            restoreRequest -> runWork(tr("Checking and restoring backup…", "Проверяю и восстанавливаю копию…")) {
                val result = try {
                    BackupArchive.restore(this, uri)
                } catch (newFormatError: Exception) {
                    // Backward compatibility for ZIPs created by older InkWave versions.
                    // Only the old scans/ and library.txt layout is accepted by this importer.
                    restoreLegacyBackup(uri)
                }
                tr("Restore complete. Added ", "Восстановление завершено. Добавлено ") +
                    result.importedDocuments + tr(" documents; skipped ", " документов; пропущено ") +
                    result.skippedDocuments + tr(" existing documents. Reopen My scans to refresh.", " существующих документов. Откройте «Мои сканы» заново.")
            }
        }
    }

    private fun restoreLegacyBackup(uri: Uri): BackupArchive.RestoreResult {
        val temp = File(cacheDir, "inkwave_legacy_restore")
        temp.deleteRecursively()
        check(temp.mkdirs()) { "Cannot prepare restore." }
        try {
            var sawScanFile = false
            contentResolver.openInputStream(uri)?.use { input ->
                ZipInputStream(input).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        val name = entry.name.replace('\\', '/')
                        val allowed = name == "library.txt" || name.startsWith("scans/")
                        require(allowed && !name.startsWith("/") &&
                            name.split('/').filter { it.isNotEmpty() }.none { it == "." || it == ".." }) {
                            "This backup is not a supported InkWave archive."
                        }
                        val out = File(temp, name)
                        require(out.canonicalPath == temp.canonicalPath ||
                            out.canonicalPath.startsWith(temp.canonicalPath + File.separator)) {
                            "Unsafe backup path."
                        }
                        if (entry.isDirectory) {
                            out.mkdirs()
                        } else {
                            out.parentFile?.mkdirs()
                            FileOutputStream(out).use { target -> zip.copyTo(target) }
                            if (name.startsWith("scans/")) sawScanFile = true
                        }
                        zip.closeEntry()
                    }
                }
            } ?: error("Cannot read selected backup.")
            check(sawScanFile) { "Not a supported InkWave backup." }

            val sourceScans = File(temp, "scans")
            val destinationScans = ScanImg.scansDir(this)
            var imported = 0
            var skipped = 0
            sourceScans.listFiles()?.filter { it.isDirectory }?.forEach { source ->
                val destination = File(destinationScans, source.name)
                if (destination.exists()) skipped++ else {
                    copyTree(source, destination)
                    imported++
                }
            }
            val sourceLibrary = File(temp, "library.txt")
            if (sourceLibrary.isFile) {
                val destinationLibrary = File(filesDir, "library.txt")
                val merged = ((if (destinationLibrary.isFile) destinationLibrary.readLines() else emptyList()) +
                    sourceLibrary.readLines()).filter { it.isNotBlank() }.distinct()
                destinationLibrary.writeText(if (merged.isEmpty()) "" else merged.joinToString("\\n", postfix = "\\n"))
            }
            return BackupArchive.RestoreResult(imported, skipped, 0)
        } finally {
            temp.deleteRecursively()
        }
    }

    private fun copyTree(source: File, destination: File) {
        if (source.isDirectory) {
            check(destination.mkdirs()) { "Cannot create restored document." }
            for (child in source.listFiles() ?: emptyArray()) copyTree(child, File(destination, child.name))
        } else {
            destination.parentFile?.mkdirs()
            FileInputStream(source).use { input ->
                FileOutputStream(destination).use { output -> input.copyTo(output) }
            }
        }
    }

    private fun runWork(message: String, task: () -> String) {
        val dialog = AlertDialog.Builder(this).setMessage(message).setCancelable(false).create()
        dialog.show()
        Thread {
            val result = try { task() } catch (e: Throwable) {
                "ERROR: " + (e.message ?: e.javaClass.simpleName)
            }
            runOnUiThread { dialog.dismiss(); toast2(result) }
        }.start()
    }

    private fun tr(en: String, ru: String): String =
        if (resources.configuration.locales[0]?.language == "ru") ru else en
}
