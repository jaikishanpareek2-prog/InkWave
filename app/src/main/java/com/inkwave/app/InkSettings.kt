package com.inkwave.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// InkWave Settings (Compose). Real settings only: nothing here is a placeholder.

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        setContent {
            val ctx = LocalContext.current
            var cfg by remember { mutableStateOf(ThemeStore.load(ctx)) }
            val owner = LocalLifecycleOwner.current
            DisposableEffect(owner) {
                val obs = LifecycleEventObserver { _, e ->
                    if (e == Lifecycle.Event.ON_RESUME) cfg = ThemeStore.load(ctx)
                }
                owner.lifecycle.addObserver(obs)
                onDispose { owner.lifecycle.removeObserver(obs) }
            }
            InkWaveTheme(cfg) {
                InkSystemBars()
                SettingsScreen(onBack = { finish() })
            }
        }
    }
}

private fun dirSize(f: File): Long {
    if (f.isFile) return f.length()
    var t = 0L
    val kids = f.listFiles() ?: return 0L
    for (k in kids) t += dirSize(k)
    return t
}

private fun sizeText(b: Long): String {
    val mb = b / 1048576.0
    return if (mb >= 1.0) String.format(java.util.Locale.US, "%.1f MB", mb) else String.format(java.util.Locale.US, "%d KB", b / 1024)
}

@Composable
private fun SettingRow(icon: IconKind, index: Int, title: String, sub: String, onClick: (() -> Unit)? = null) {
    val c = Ink.colors
    val base = if (onClick != null) Modifier.inkClick(onClick = onClick) else Modifier
    Row(
        base
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(Ink.shapes.medium)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val bg = when (index % 3) {
            0 -> c.primaryContainer
            1 -> c.secondaryContainer
            else -> c.tertiaryContainer
        }
        val fg = when (index % 3) {
            0 -> c.onPrimaryContainer
            1 -> c.secondary
            else -> c.tertiary
        }
        CookieBadge(46.dp, bg) { InkIcon(icon, fg, Modifier.size(24.dp)) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            InkText(title, size = 16, weight = FontWeight.Medium)
            if (sub.isNotEmpty()) InkText(sub, size = 13, color = c.subtle)
        }
        if (onClick != null) {
            Spacer(Modifier.width(8.dp))
            InkIcon(IconKind.CHEVRON, c.subtle, Modifier.size(20.dp))
        }
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val c = Ink.colors
    val ctx = LocalContext.current
    var classic by remember { mutableStateOf(HomePrefs.classic(ctx)) }
    val usage by produceState("...") {
        value = withContext(Dispatchers.IO) {
            try {
                val dir = ScanImg.scansDir(ctx)
                val n = (dir.listFiles() ?: emptyArray()).count { it.isDirectory }
                n.toString() + (if (n == 1) tr(" document  ·  ", " документ  ·  ") else tr(" documents  ·  ", " документов  ·  ")) + sizeText(dirSize(dir))
            } catch (e: Exception) {
                "-"
            }
        }
    }
    val version = remember {
        try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }
    }
    Box(Modifier.fillMaxSize().background(c.bg)) {
        InkWaveBackdrop(Modifier.fillMaxWidth().height(220.dp))
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(48.dp)
                        .inkClick(onClick = onBack)
                        .semantics { contentDescription = tr("Back", "Назад") },
                    contentAlignment = Alignment.Center
                ) {
                    InkIcon(IconKind.BACK, c.text, Modifier.size(26.dp))
                }
                Spacer(Modifier.width(6.dp))
                InkText(tr("Settings", "Настройки"), size = 30, weight = FontWeight.Medium)
            }
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                InkSection(tr("Appearance", "Оформление")) {
                    InkCard {
                        SettingRow(
                            IconKind.DROP, 0,
                            tr("Theme Studio", "Студия тем"),
                            tr("Colors, mode, shapes, motion", "Цвета, режим, формы, анимации")
                        ) { ctx.startActivity(Intent(ctx, ThemeStudioActivity::class.java)) }
                        InkSwitchRow(
                            tr("Classic home screen", "Классический главный экран"),
                            tr("Use the older home. Takes effect next time you open InkWave.", "Старый главный экран. Вступит в силу при следующем запуске."),
                            classic
                        ) {
                            classic = it
                            HomePrefs.setClassic(ctx, it)
                        }
                    }
                }
                InkSection(tr("Documents", "Документы")) {
                    InkCard {
                        SettingRow(IconKind.FOLDER, 1, tr("Saved scans", "Сохранённые сканы"), usage)
                    }
                }
                InkSection(tr("Privacy", "Конфиденциальность")) {
                    InkCard {
                        SettingRow(
                            IconKind.LOCK, 2,
                            tr("Private by design", "Приватность по умолчанию"),
                            tr(
                                "No account, no tracking. InkWave has no internet permission, so your documents never leave this phone.",
                                "Без аккаунта и слежки. У InkWave нет доступа к интернету, поэтому документы не покидают телефон."
                            )
                        )
                    }
                }
                InkSection(tr("About", "О приложении")) {
                    InkCard {
                        SettingRow(
                            IconKind.INFO, 0,
                            "InkWave" + (if (version.isNotEmpty()) "  " + version else ""),
                            tr("Scan, organize and edit PDFs", "Сканируйте, упорядочивайте и редактируйте PDF")
                        )
                        SettingRow(
                            IconKind.INFO, 1,
                            tr("Open source parts", "Открытые компоненты"),
                            "Tesseract OCR, PdfBox Android, Bouncy Castle"
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
