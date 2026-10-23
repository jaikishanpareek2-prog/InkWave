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

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setBackgroundColor(palette.bg)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(24))
            setBackgroundColor(palette.bg)
        }
        scroll.addView(root, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ))

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(18))
        }
        header.addView(TextView(this).apply {
            text = "‹"
            textSize = 36f
            gravity = Gravity.CENTER
            setTextColor(palette.text)
            setOnClickListener { finish() }
            contentDescription = tr("Back", "Назад")
        }, LinearLayout.LayoutParams(dp(44), dp(48)))
        header.addView(TextView(this).apply {
            text = tr("Backup & Restore", "Резервное копирование")
            setTextColor(palette.text)
            textSize = 28f
        }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(header)

        root.addView(infoCard(
            tr("Your backup stays under your control", "Ваши резервные копии под вашим контролем"),
            tr("Local ZIP backups remain available. Optional Drive backups use InkWave's private app folder and need your permission.", "Локальные ZIP-копии остаются доступными. Резервные копии на Диске используют закрытую папку InkWave и требуют вашего разрешения."),
            palette.surface2
        ), cardParams(8))
        root.addView(infoCard(
            tr("Google Drive", "Google Диск"),
            tr("Cloud backups are stored in InkWave's private Drive app folder, hidden from the normal Drive file list. InkWave manages them for you.", "Облачные копии хранятся в закрытой папке приложения InkWave на Диске и не отображаются в обычном списке файлов. InkWave управляет ими."),
            palette.surface2
        ), cardParams(20))

        root.addView(actionCard(
            tr("Create backup", "Создать резервную копию"),
            tr("Save scans, your document library and signatures into a ZIP file you choose where to store.", "Сохраните сканы, библиотеку документов и подписи в ZIP-файл и выберите место хранения."),
            "▱", palette.primary
        ) {
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/zip"
                putExtra(Intent.EXTRA_TITLE, "InkWave-backup.zip")
            }
            startActivityForResult(intent, createRequest)
        }, cardParams(12))
        root.addView(actionCard(
            tr("Restore backup", "Восстановить резервную копию"),
            tr("Choose an InkWave ZIP. Missing documents and library items are added; existing documents are kept.", "Выберите ZIP-копию InkWave. Недостающие документы и элементы библиотеки будут добавлены, существующие документы сохранятся."),
            "↻", palette.primary
        ) {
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
        }, cardParams(12))
        root.addView(actionCard(
            tr("Google Drive", "Google Диск"),
            tr("Upload or restore your latest cloud backup. You can also configure automatic backups.", "Загрузите резервную копию в облако или восстановите последнюю. Также доступны настройки автоматического копирования."),
            "✧", palette.primary
        ) {
            startActivity(Intent(this, DriveBackupActivity::class.java))
        }, cardParams(12))
        setContentView(scroll)
    }

    private fun cardParams(bottom: Int) = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = dp(bottom) }

    private fun infoCard(title: String, description: String, color: Int) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(16), dp(18), dp(16))
        background = GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(24).toFloat()
        }
        addView(TextView(this@BackupRestoreActivity).apply {
            text = title
            textSize = 17f
            setTextColor(palette.text)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        addView(TextView(this@BackupRestoreActivity).apply {
            text = description
            textSize = 14f
            setTextColor(palette.subtle)
            setPadding(0, dp(6), 0, 0)
        })
    }

    private fun actionCard(title: String, description: String, glyph: String, color: Int, click: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        isClickable = true
        isFocusable = true
        setPadding(dp(20), dp(20), dp(20), dp(20))
        background = GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(34).toFloat()
        }
        val icon = TextView(this@BackupRestoreActivity).apply {
            text = glyph
            textSize = 30f
            gravity = Gravity.CENTER
            setTextColor(palette.text)
            background = GradientDrawable().apply {
                setColor(android.graphics.Color.argb(55, 0, 0, 0))
                cornerRadius = dp(22).toFloat()
            }
        }
        addView(icon, LinearLayout.LayoutParams(dp(52), dp(52)).apply { bottomMargin = dp(20) })
        addView(TextView(this@BackupRestoreActivity).apply {
            text = title
            textSize = 22f
            setTextColor(palette.text)
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        })
        addView(TextView(this@BackupRestoreActivity).apply {
            text = description
            textSize = 14f
            setTextColor(palette.text)
            alpha = 0.86f
            setPadding(0, dp(4), 0, 0)
        })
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
            if (result.startsWith("ERROR: ")) InkNotify.event(this@BackupRestoreActivity, "errors", tr("Backup problem", "Проблема с копией"), result.take(160))
            else InkNotify.event(this@BackupRestoreActivity, "backup", tr("Backup finished", "Копия готова"), result.take(160))
        }.start()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun tr(en: String, ru: String): String =
        if (resources.configuration.locales[0]?.language == "ru") ru else en
}
