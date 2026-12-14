package com.inkwave.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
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
    private val askNotifPermission = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { }

    private fun askPermission() {
        if (Build.VERSION.SDK_INT >= 33 && !InkNotify.hasPermission(this)) {
            askNotifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        inkWindow()
        InkNotificationChannels.ensure(this)
        if (NotificationPrefs.master(this)) askPermission()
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
                Box(Modifier.fillMaxSize().background(Ink.colors.bg).systemBarsPadding()) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    NotificationHeader { finish() }
                    InkGroup {
                        InkRow(RowPos.FIRST, tr("Your notification controls", "Управление уведомлениями"), tr("Choose which InkWave updates you receive. These switches control app categories; Android settings control permission, sound and lock-screen presentation.", "Выберите, какие уведомления InkWave получать. Переключатели управляют категориями приложения; настройки Android управляют разрешениями, звуком и экраном блокировки."), icon = { InkIcon(IconKind.INFO, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) })
                    }
                    ToggleCard(IconKind.BELL, tr("Allow notifications", "Разрешить уведомления"), tr("Master switch for all InkWave notifications. Turn this off to silence every category below.", "Главный переключатель всех уведомлений InkWave. Отключите его, чтобы выключить все категории ниже."), master) { master = !master; NotificationPrefs.setMaster(ctx, master); if (master) askPermission() }
                    ToggleCard(IconKind.SCAN, tr("Scan completed", "Сканирование завершено"), tr("Notify when a scan is ready", "Уведомлять, когда скан готов"), scan, master) { scan = !scan; NotificationPrefs.set(ctx, "scan", scan) }
                    ToggleCard(IconKind.LIBRARY, tr("PDF export", "Экспорт PDF"), tr("Notify when a PDF finishes exporting", "Уведомлять после завершения экспорта PDF"), pdf, master) { pdf = !pdf; NotificationPrefs.set(ctx, "pdf", pdf) }
                    ToggleCard(IconKind.TEXT, tr("OCR completed", "OCR завершён"), tr("Notify when text recognition finishes", "Уведомлять после завершения распознавания текста"), ocr, master) { ocr = !ocr; NotificationPrefs.set(ctx, "ocr", ocr) }
                    ToggleCard(IconKind.CLOUD, tr("Backup completed", "Резервная копия завершена"), tr("Notify after local or cloud backup work", "Уведомлять после локального или облачного копирования"), backup, master) { backup = !backup; NotificationPrefs.set(ctx, "backup", backup) }
                    ToggleCard(IconKind.FLASH, tr("Errors", "Ошибки"), tr("Notify when a background operation fails", "Уведомлять о сбоях фоновых операций"), errors, master) { errors = !errors; NotificationPrefs.set(ctx, "errors", errors) }
                    InkRow(RowPos.LAST, tr("Android notification settings", "Настройки уведомлений Android"), tr("Control permission, sound and lock-screen behavior", "Управляйте разрешениями, звуком и экраном блокировки"), modifier = Modifier.inkClick { startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply { putExtra(Settings.EXTRA_APP_PACKAGE, packageName) }) }, action = true, chevron = true, icon = { InkIcon(IconKind.GEAR, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) })
                }
                }
            }
        }
    }
}

@Composable private fun NotificationHeader(onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(Ink.colors.surface2).inkClick(onClick = onBack).semantics { contentDescription = tr("Back", "Назад") },
            contentAlignment = Alignment.Center
        ) { InkIcon(IconKind.BACK, Ink.colors.text, Modifier.size(26.dp)) }
        Spacer(Modifier.size(12.dp))
        InkText(tr("Notifications", "Уведомления"), size = 30, weight = androidx.compose.ui.text.font.FontWeight.Bold)
    }
}

@Composable private fun ToggleCard(icon: IconKind, title: String, sub: String, checked: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val c = Ink.colors
    InkRow(RowPos.MIDDLE, title, sub, modifier = Modifier.alpha(if (enabled) 1f else 0.4f).then(if (enabled) Modifier.inkClick(onClick = onClick) else Modifier), action = true, icon = { InkIcon(icon, c.onPrimaryContainer, Modifier.size(24.dp)) }, trailing = { InkSwitch(checked) })
}
