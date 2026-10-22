package com.inkwave.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Themed local backup hub. Local and Drive backups share the same verified archive format. */
class BackupRestoreActivity : Activity() {
    private val createRequest = 7101
    private val restoreRequest = 7102
    private val palette by lazy { nativeInkPalette(this) }

    private fun toast2(message: String) =
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = palette.bg
        window.navigationBarColor = palette.bg

        // Keep the whole hub reachable on short screens and with large font settings.
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setBackgroundColor(palette.bg)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(28), dp(24), dp(24))
            setBackgroundColor(palette.bg)
        }
        scroll.addView(root, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ))
        root.addView(TextView(this).apply {
            text = tr("Backup and Restore", "Резервное копирование и восстановление")
            setTextColor(palette.text)
            textSize = 25f
            setPadding(0, 0, 0, dp(18))
        })
        root.addView(TextView(this).apply {
            text = tr(
                "Save your scans, document library and signatures to a ZIP file, or restore them later. Restoring adds missing documents and keeps documents already on this phone.",
                "Сохраните сканы, библиотеку документов и подписи в ZIP-файл или восстановите их позже. При восстановлении добавляются отсутствующие документы, а уже сохранённые остаются на телефоне."
            )
            setTextColor(palette.subtle)
            textSize = 15f
            setPadding(0, 0, 0, dp(24))
        })
        root.addView(actionButton(tr("Create backup", "Создать резервную копию")) {
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/zip"
                putExtra(Intent.EXTRA_TITLE, "InkWave-backup.zip")
            }
            startActivityForResult(intent, createRequest)
        }, buttonParams())
        root.addView(actionButton(tr("Restore from backup", "Восстановить из копии")) {
            AlertDialog.Builder(this)
                .setTitle(tr("Restore backup?", "Восстановить копию?"))
                .setMessage(tr(
                    "Choose an InkWave backup ZIP. Existing document IDs will be kept; missing documents and library items will be added.",
                    "Выберите ZIP-копию InkWave. Существующие документы останутся без изменений, отсутствующие документы и элементы библиотеки будут добавлены."
                ))
                .setNegativeButton(tr("Cancel", "Отмена"), null)
                .setPositiveButton(tr("Choose backup", "Выбрать копию")) { _, _ ->
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                        putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/zip", "application/octet-stream"))
                    }
                    startActivityForResult(intent, restoreRequest)
                }.show()
        }, buttonParams())
        root.addView(actionButton(tr("Google Drive backup and restore", "Резервная копия и восстановление Google Диска")) {
            startActivity(Intent(this, DriveBackupActivity::class.java))
        }, buttonParams())
        root.addView(actionButton(tr("Back", "Назад")) { finish() }, buttonParams())
        setContentView(scroll)
    }

    private fun buttonParams() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = dp(14) }

    private fun actionButton(label: String, click: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 17f
        gravity = Gravity.CENTER
        textAlignment = TextView.TEXT_ALIGNMENT_CENTER
        minHeight = dp(56)
        maxLines = 4
        setTextColor(palette.text)
        setPadding(dp(16), dp(16), dp(16), dp(16))
        background = GradientDrawable().apply {
            setColor(palette.surface2)
            cornerRadius = dp(22).toFloat()
            setStroke(dp(2), palette.primary)
        }
        isClickable = true
        isFocusable = true
        setOnClickListener { click() }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        when (requestCode) {
            createRequest -> runWork(tr("Creating backup…", "Создаю копию…")) {
                BackupArchive.export(this, uri)
                tr("Backup saved successfully.", "Резервная копия сохранена.")
            }
            restoreRequest -> runWork(tr("Checking and restoring backup…", "Проверяю и восстанавливаю копию…")) {
                val result = BackupArchive.restore(this, uri)
                tr("Restore complete. Added ${result.importedDocuments} documents, kept ${result.skippedDocuments} existing documents and imported ${result.importedSignatures} signatures. Reopen My scans to refresh.",
                    "Восстановление завершено. Добавлено документов: ${result.importedDocuments}, сохранено существующих: ${result.skippedDocuments}, импортировано подписей: ${result.importedSignatures}. Откройте «Мои сканы» заново.")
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

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun tr(en: String, ru: String): String =
        if (resources.configuration.locales[0]?.language == "ru") ru else en
}
