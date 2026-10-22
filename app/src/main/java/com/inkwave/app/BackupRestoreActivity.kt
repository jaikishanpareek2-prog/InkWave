package com.inkwave.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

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
            setPadding(24, 28, 24, 24)
            setBackgroundColor(bg)
        }
        root.addView(TextView(this).apply {
            text = tr("Backup and Restore", "Резервное копирование и восстановление")
            setTextColor(palette.text); textSize = 25f
            setPadding(0, 0, 0, 18)
        })
        root.addView(TextView(this).apply {
            text = tr("Create a ZIP backup of saved scans, PDFs, thumbnails, folders and favorites. Choose where to save it. Restore imports a backup and keeps other scans.", "Создайте ZIP-копию сканов, PDF, миниатюр, папок и избранного. Выберите место сохранения. Восстановление добавляет документы из копии и сохраняет остальные сканы.")
            setTextColor(palette.subtle); textSize = 15f
            setPadding(0, 0, 0, 24)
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
                .setMessage(tr("Choose an InkWave ZIP backup. Its documents will be added to this phone. Files with the same document ID may be replaced.", "Выберите ZIP-копию InkWave. Документы будут добавлены на телефон. Файлы с совпадающим ID могут быть заменены."))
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

    private fun buttonParams(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 14 }

    private fun actionButton(label: String, click: () -> Unit): TextView {
        return TextView(this).apply {
            text = label; textSize = 17f; gravity = Gravity.CENTER
            setTextColor(palette.text); setPadding(16, 18, 16, 18)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(palette.surface2); cornerRadius = 22f; setStroke(2, accent)
            }
            setOnClickListener { click() }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        if (requestCode == createRequest) runWork(tr("Creating backup…", "Создаю копию…")) {
            contentResolver.openOutputStream(uri)?.use { raw ->
                ZipOutputStream(raw).use { zip ->
                    val scans = ScanImg.scansDir(this)
                    if (scans.exists()) addTree(zip, scans, "scans")
                    val library = File(filesDir, "library.txt")
                    if (library.isFile) addFile(zip, library, "library.txt")
                }
            } ?: throw IllegalStateException("Cannot open backup destination")
            tr("Backup saved successfully.", "Резервная копия сохранена.")
        }
        if (requestCode == restoreRequest) runWork(tr("Restoring backup…", "Восстанавливаю копию…")) {
            val temp = File(cacheDir, "inkwave_restore_" + System.currentTimeMillis())
            temp.mkdirs()
            try {
                var sawData = false
                contentResolver.openInputStream(uri)?.use { input ->
                    ZipInputStream(input).use { zip ->
                        var entry = zip.nextEntry
                        while (entry != null) {
                            val name = entry.name.replace('\\', '/')
                            val allowed = name == "library.txt" || name.startsWith("scans/")
                            if (allowed && !name.startsWith("/") && name.split('/').none { it == ".." }) {
                                val out = File(temp, name)
                                if (out.canonicalPath.startsWith(temp.canonicalPath + File.separator)) {
                                    if (entry.isDirectory) out.mkdirs() else {
                                        out.parentFile?.mkdirs()
                                        FileOutputStream(out).use { target -> zip.copyTo(target) }
                                        if (name.startsWith("scans/")) sawData = true
                                    }
                                }
                            }
                            zip.closeEntry()
                            entry = zip.nextEntry
                        }
                    }
                } ?: throw IllegalStateException("Cannot open selected backup")
                val restoredScans = File(temp, "scans")
                if (!sawData || !restoredScans.isDirectory) throw IllegalArgumentException("This is not a valid InkWave backup")
                copyTree(restoredScans, ScanImg.scansDir(this))
                val oldLib = File(filesDir, "library.txt")
                val newLib = File(temp, "library.txt")
                if (newLib.isFile) {
                    val existing = if (oldLib.isFile) oldLib.readLines() else emptyList()
                    val incoming = newLib.readLines()
                    val combined = (existing + incoming).distinct()
                    oldLib.writeText(if (combined.isEmpty()) "" else combined.joinToString("\n", postfix = "\n"))
                }
                tr("Restore completed. Reopen My scans to refresh the list.", "Восстановление завершено. Откройте «Мои сканы» заново, чтобы обновить список.")
            } finally { temp.deleteRecursively() }
        }
    }

    private fun runWork(message: String, task: () -> String) {
        val dialog = AlertDialog.Builder(this).setMessage(message).setCancelable(false).create()
        dialog.show()
        Thread {
            val result = try { task() } catch (e: Throwable) { "ERROR: " + (e.message ?: e.javaClass.simpleName) }
            runOnUiThread { dialog.dismiss(); toast2(result) }
        }.start()
    }

    private fun addTree(zip: ZipOutputStream, file: File, path: String) {
        if (file.isDirectory) {
            val children = file.listFiles() ?: emptyArray()
            if (children.isEmpty()) { zip.putNextEntry(ZipEntry("$path/")); zip.closeEntry() }
            for (child in children) addTree(zip, child, "$path/${child.name}")
        } else addFile(zip, file, path)
    }

    private fun addFile(zip: ZipOutputStream, file: File, path: String) {
        zip.putNextEntry(ZipEntry(path))
        FileInputStream(file).use { it.copyTo(zip) }
        zip.closeEntry()
    }

    private fun copyTree(source: File, destination: File) {
        if (source.isDirectory) {
            destination.mkdirs()
            for (child in source.listFiles() ?: emptyArray()) copyTree(child, File(destination, child.name))
        } else {
            destination.parentFile?.mkdirs()
            FileInputStream(source).use { input -> FileOutputStream(destination).use { output -> input.copyTo(output) } }
        }
    }
}
