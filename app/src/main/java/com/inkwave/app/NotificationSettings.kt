package com.inkwave.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

object NotificationPrefs {
    private const val FILE = "inkwave_notifications"
    private fun p(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    fun master(c: Context) = p(c).getBoolean("master", true)
    fun setMaster(c: Context, v: Boolean) = p(c).edit().putBoolean("master", v).apply()
    fun scan(c: Context) = p(c).getBoolean("scan", true)
    fun pdf(c: Context) = p(c).getBoolean("pdf", true)
    fun ocr(c: Context) = p(c).getBoolean("ocr", true)
    fun backup(c: Context) = p(c).getBoolean("backup", true)
    fun errors(c: Context) = p(c).getBoolean("errors", true)
    fun set(c: Context, key: String, v: Boolean) = p(c).edit().putBoolean(key, v).apply()
}

object InkNotificationChannels {
    const val GENERAL = "inkwave_general"
    fun ensure(c: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = c.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(GENERAL, "InkWave", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "InkWave scan, PDF, OCR and backup notifications"
            })
        }
    }
}

class NotificationSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        InkNotificationChannels.ensure(this)
        setContent {
            val ctx = LocalContext.current
            var master by remember { mutableStateOf(NotificationPrefs.master(ctx)) }
            var scan by remember { mutableStateOf(NotificationPrefs.scan(ctx)) }
            var pdf by remember { mutableStateOf(NotificationPrefs.pdf(ctx)) }
            var ocr by remember { mutableStateOf(NotificationPrefs.ocr(ctx)) }
            var backup by remember { mutableStateOf(NotificationPrefs.backup(ctx)) }
            var errors by remember { mutableStateOf(NotificationPrefs.errors(ctx)) }
            InkWaveTheme(ThemeStore.load(ctx)) {
                InkSystemBars()
                BackHandler { finish() }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PageHeader(tr("Notifications", "Уведомления")) { finish() }
                    ToggleCard(tr("Allow notifications", "Разрешить уведомления"), tr("Master switch for all InkWave notifications", "Главный переключатель уведомлений InkWave"), master) {
                        master = !master; NotificationPrefs.setMaster(ctx, master)
                    }
                    ToggleCard(tr("Scan completed", "Сканирование завершено"), tr("Notify when a scan is ready", "Уведомлять, когда скан готов"), scan) {
                        scan = !scan; NotificationPrefs.set(ctx, "scan", scan)
                    }
                    ToggleCard(tr("PDF export", "Экспорт PDF"), tr("Notify when a PDF finishes exporting", "Уведомлять после завершения экспорта PDF"), pdf) {
                        pdf = !pdf; NotificationPrefs.set(ctx, "pdf", pdf)
                    }
                    ToggleCard(tr("OCR completed", "OCR завершён"), tr("Notify when text recognition finishes", "Уведомлять после завершения распознавания текста"), ocr) {
                        ocr = !ocr; NotificationPrefs.set(ctx, "ocr", ocr)
                    }
                    ToggleCard(tr("Backup completed", "Резервная копия завершена"), tr("Notify after local or cloud backup work", "Уведомлять после локального или облачного копирования"), backup) {
                        backup = !backup; NotificationPrefs.set(ctx, "backup", backup)
                    }
                    ToggleCard(tr("Errors", "Ошибки"), tr("Notify when a background operation fails", "Уведомлять о сбоях фоновых операций"), errors) {
                        errors = !errors; NotificationPrefs.set(ctx, "errors", errors)
                    }
                    ActionRow(RowPos.LAST, IconKind.INFO, tr("Android notification settings", "Настройки уведомлений Android"), tr("Control permission, sound and lock-screen behavior", "Управляйте разрешениями, звуком и экраном блокировки")) {
                        startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply { putExtra(Settings.EXTRA_APP_PACKAGE, packageName) })
                    }
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun ToggleCard(title: String, sub: String, checked: Boolean, onClick: () -> Unit) {
    val c = Ink.colors
    InkRow(RowPos.MIDDLE, title, sub, modifier = androidx.compose.ui.Modifier.inkClick(onClick), icon = { InkIcon(IconKind.INFO, c.onPrimaryContainer, androidx.compose.ui.Modifier.size(24.dp)) }, trailing = {
        androidx.compose.material3.Switch(checked = checked, onCheckedChange = { onClick() })
    })
}
