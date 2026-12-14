package com.inkwave.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
                val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) cfg = ThemeStore.load(ctx) }
                owner.lifecycle.addObserver(obs)
                onDispose { owner.lifecycle.removeObserver(obs) }
            }
            InkWaveTheme(cfg) { InkSystemBars(); SettingsScreen(onBack = { finish() }, cfg = cfg, onCfg = { cfg = it; ThemeStore.save(ctx, it) }) }
        }
    }
}

object ScannerPrefs {
    private const val F = "inkwave_scanner"
    fun engine(c: Context): String = c.getSharedPreferences(F, Context.MODE_PRIVATE).getString("engine", "google") ?: "google"
    fun set(c: Context, v: String) { c.getSharedPreferences(F, Context.MODE_PRIVATE).edit().putString("engine", v).apply() }
}
private fun dirSize(f: File): Long { if (f.isFile) return f.length(); var t = 0L; for (k in f.listFiles() ?: emptyArray()) t += dirSize(k); return t }
private fun sizeText(b: Long): String { val mb = b / 1048576.0; return if (mb >= 1.0) String.format(java.util.Locale.US, "%.1f MB", mb) else String.format(java.util.Locale.US, "%d KB", b / 1024) }

private class TabTint(val tile: Color, val blob: Color, val fg: Color, val badge: Color)
private fun tabTint(h: Float, dark: Boolean): TabTint {
    val t = inkTints(h, dark)
    return TabTint(t.tile, t.blob, t.fg, t.badge)
}

private val BLOBS = arrayOf(
    floatArrayOf(0.05f, 0.60f, 0.20f, 0.18f, 0.55f, 0.02f, 0.88f, 0.22f, 1.02f, 0.62f, 0.80f, 0.98f, 0.35f, 1.02f),
    floatArrayOf(0.00f, 0.45f, 0.30f, 0.08f, 0.70f, 0.05f, 1.00f, 0.35f, 0.92f, 0.80f, 0.55f, 1.00f, 0.15f, 0.85f),
    floatArrayOf(0.10f, 0.70f, 0.12f, 0.30f, 0.45f, 0.10f, 0.80f, 0.12f, 1.00f, 0.50f, 0.85f, 0.95f, 0.40f, 0.98f),
    floatArrayOf(0.00f, 0.65f, 0.25f, 0.25f, 0.50f, 0.20f, 0.75f, 0.00f, 1.00f, 0.30f, 0.95f, 0.85f, 0.45f, 1.00f)
)

// Own soft blob drawn in the lower right corner of a tile. Drawn once, no endless animation.
private fun DrawScope.drawBlob(v: Int, color: Color, k: Float) {
    val pts = BLOBS[v % BLOBS.size]
    val bx = size.width * 0.38f
    val by = size.height * 0.22f
    val bw = size.width * 0.80f
    val bh = size.height * 0.90f
    val n = pts.size / 2
    val p = Path()
    var first = true
    for (i in 0 until n) {
        val a = Offset(bx + pts[i * 2] * bw, by + pts[i * 2 + 1] * bh)
        val j = (i + 1) % n
        val b = Offset(bx + pts[j * 2] * bw, by + pts[j * 2 + 1] * bh)
        if (first) {
            val l = (i + n - 1) % n
            val z = Offset(bx + pts[l * 2] * bw, by + pts[l * 2 + 1] * bh)
            p.moveTo((z.x + a.x) / 2f, (z.y + a.y) / 2f)
            first = false
        }
        p.quadraticBezierTo(a.x, a.y, (a.x + b.x) / 2f, (a.y + b.y) / 2f)
    }
    p.close()
    scale(k, k, Offset(size.width, size.height)) { drawPath(p, color) }
}

@Composable private fun HubTile(icon: IconKind, title: String, sub: String, hue: Float, variant: Int, modifier: Modifier, minH: Dp = 124.dp, onClick: () -> Unit) {
    val c = Ink.colors
    val m = Ink.motion
    val t = tabTint(hue, c.dark)
    val phase = LocalShapeClock.current
    var shown by remember { mutableStateOf(!m.animated) }
    LaunchedEffect(Unit) { shown = true }
    val k by animateFloatAsState(if (shown) 1f else 0.55f, m.bouncy<Float>(), label = "blob")
    Column(modifier.heightIn(min = minH).inkClick(onClick = onClick).clip(RoundedCornerShape(36.dp)).background(t.tile).drawBehind { drawCrispTile(variant, t.blob, k, phase.value) }.padding(15.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Box(Modifier.size(46.dp).drawBehind { drawCrispBadge(variant, t.badge) }, contentAlignment = Alignment.Center) { InkIcon(icon, t.fg, Modifier.size(24.dp)) }
        Spacer(Modifier.height(14.dp))
        Column { InkText(title, size = 20, weight = FontWeight.Bold, color = t.fg); if (sub.isNotEmpty()) InkText(sub, size = 13, color = t.fg.copy(alpha = 0.92f)) }
    }
}
@Composable private fun HubRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp), content = content)
}
@Composable private fun PageHeader(title: String, onBack: () -> Unit) {
    val c = Ink.colors
    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 20.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(c.surface2).inkClick(onClick = onBack).semantics { contentDescription = tr("Back", "Назад") }, contentAlignment = Alignment.Center) { InkIcon(IconKind.BACK, c.text, Modifier.size(26.dp)) }
        Spacer(Modifier.width(12.dp)); InkText(title, Modifier.semantics { heading() }, size = 30, weight = FontWeight.Bold)
    }
}
@Composable private fun InfoRow(pos: RowPos, icon: IconKind, title: String, sub: String) { val c = Ink.colors; InkRow(pos, title, sub, icon = { InkIcon(icon, c.onPrimaryContainer, Modifier.size(24.dp)) }) }
@Composable private fun ChoiceRow(pos: RowPos, icon: IconKind, title: String, sub: String, selected: Boolean, onClick: () -> Unit) {
    val c = Ink.colors
    InkRow(pos, title, sub, modifier = Modifier.inkClick(onClick = onClick), action = true, icon = { InkIcon(icon, c.onPrimaryContainer, Modifier.size(24.dp)) }, trailing = { Box(Modifier.size(28.dp).background(if (selected) c.primary else c.surface3, CircleShape).border(2.dp, if (selected) c.primary else c.outline, CircleShape), contentAlignment = Alignment.Center) { if (selected) Box(Modifier.size(10.dp).clip(CircleShape).background(c.onPrimary)) } })
}
@Composable private fun SignaturesPage() {
    val ctx = LocalContext.current
    val c = Ink.colors
    var rev by remember { mutableStateOf(0) }
    var rename by remember { mutableStateOf<File?>(null) }
    var del by remember { mutableStateOf<File?>(null) }
    val files = remember(rev) { SigKit.list(ctx) }
    InkButton(tr("New signature", "Новая подпись"), { (ctx as? android.app.Activity)?.let { a -> SigKit.newDialog(a) { rev++ } } })
    Spacer(Modifier.height(8.dp))
    if (files.isEmpty()) InkStatePanel(StateKind.EMPTY, tr("No saved signatures yet", "Сохранённых подписей пока нет"), tr("Sign with your finger and it is kept here for your documents.", "Распишитесь пальцем, и подпись сохранится здесь для ваших документов."), IconKind.PEN)
    for ((i, f) in files.withIndex()) {
        val bmp = remember(f.path, f.lastModified()) { SigKit.bitmap(f) }
        InkCard(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
            Column(Modifier.padding(14.dp)) {
                InkText(SigKit.nameOf(f, files.size - i), size = 16, weight = FontWeight.Bold, maxLines = 1)
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(86.dp).clip(Ink.shapes.chip).background(androidx.compose.ui.graphics.Color(0xFFFAF8F0)), contentAlignment = Alignment.Center) {
                    if (bmp != null) androidx.compose.foundation.Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize().padding(8.dp), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScChip(tr("Rename", "Переименовать")) { rename = f }
                    ScChip(tr("Delete", "Удалить")) { del = f }
                }
            }
        }
    }
    val rn = rename
    if (rn != null) {
        var text by remember(rn) { mutableStateOf(SigKit.nameOf(rn, files.indexOf(rn).let { files.size - it })) }
        ScDialog(
            title = tr("Rename signature", "Название подписи"),
            onDismiss = { rename = null },
            confirm = { ScTextBtn("OK", { SigKit.rename(rn, text); rename = null; rev++ }) },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { rename = null }) }
        ) { ScField(text, { text = it }, tr("Name", "Название"), Modifier.fillMaxWidth(), autoFocus = true) }
    }
    val dl = del
    if (dl != null) {
        ScDialog(
            title = tr("Delete this signature?", "Удалить эту подпись?"),
            onDismiss = { del = null },
            confirm = { ScTextBtn(tr("Delete", "Удалить"), { SigKit.remove(dl); del = null; rev++ }) },
            dismiss = { ScTextBtn(tr("Keep", "Оставить"), { del = null }) }
        ) { InkText(tr("It will be removed from your saved signatures. This cannot be undone.", "Она будет удалена из сохранённых подписей. Это нельзя отменить."), size = 14, color = c.subtle) }
    }
}
@Composable private fun LanguagePage() {
    val ctx = LocalContext.current; val act = ctx as? androidx.activity.ComponentActivity
    var sel by remember { mutableStateOf(AppLang.choice(ctx)) }
    fun pick(v: String) { if (v == sel) return; sel = v; AppLang.set(ctx, v); act?.recreate() }
    InkGroup {
        ChoiceRow(RowPos.FIRST, IconKind.SPARK, tr("Same as the phone", "Как в телефоне"), tr("Uses your Android language when it is English or Russian", "Берёт язык Android, если это английский или русский"), sel == AppLang.SYSTEM) { pick(AppLang.SYSTEM) }
        ChoiceRow(RowPos.MIDDLE, IconKind.SPARK, "English", "", sel == "en") { pick("en") }
        ChoiceRow(RowPos.LAST, IconKind.SPARK, "Русский", "", sel == "ru") { pick("ru") }
    }
    InkText(tr("Scanned text for search is read in the chosen language.", "Текст сканов для поиска читается на выбранном языке."), size = 13, color = Ink.colors.subtle)
}
@Composable private fun AccessibilityPage(cfg: ThemeConfig, onCfg: (ThemeConfig) -> Unit, go: (Int) -> Unit) {
    val c = Ink.colors
    val actx = LocalContext.current
    A11y.load(actx)
    InkText(tr("Screen reader (TalkBack)", "Экранный диктор (TalkBack)"), size = 18, weight = FontWeight.Bold)
    InkText(
        if (A11y.screenReaderOn(actx)) tr("TalkBack is on. InkWave works with it.", "TalkBack включён. InkWave работает с ним.")
        else tr("TalkBack is off. You can turn it on in Android settings.", "TalkBack выключен. Его можно включить в настройках Android."),
        size = 14, color = c.subtle
    )
    InkGroup {
        InkRow(RowPos.ONLY, tr("Motion and feel", "Анимации и отклик"), tr("Animations, vibration and compact rows", "Анимации, вибро отклик и компактные списки"), Modifier.inkClick {
            actx.startActivity(Intent(actx, ThemeStudioActivity::class.java).putExtra("tab", "MOTION"))
        }, icon = { InkIcon(IconKind.WAVE, c.onPrimaryContainer, Modifier.size(24.dp)) }, action = true, chevron = true)
    }
    Spacer(Modifier.height(8.dp))
    InkGroup {
        InkRow(RowPos.ONLY, tr("Language", "Язык"), tr("English, Russian or follow the phone", "English, русский или как в телефоне"), Modifier.inkClick { go(6) }, icon = { InkIcon(IconKind.SPARK, c.onPrimaryContainer, Modifier.size(24.dp)) }, action = true, chevron = true)
    }
    Spacer(Modifier.height(12.dp))
    InkGroup {
        InkToggleRow(RowPos.FIRST, tr("Speak progress and results", "Озвучивать ход и результат"), tr("Says when a job is saved or fails", "Сообщает, когда работа сохранена или не удалась"), A11y.speakResults, { A11y.setSpeak(actx, it) }) { InkIcon(IconKind.SPARK, c.onPrimaryContainer, Modifier.size(24.dp)) }
        InkToggleRow(RowPos.LAST, tr("Larger buttons", "Крупные кнопки"), tr("Every button is at least 56 dp, easier to hit", "Каждая кнопка не меньше 56 dp, в неё легче попасть"), A11y.largeButtons, { A11y.setLarge(actx, it) }) { InkIcon(IconKind.SHAPES, c.onPrimaryContainer, Modifier.size(24.dp)) }
    }
    Row(Modifier.padding(top = 6.dp)) { ScChip(tr("Open Android accessibility settings", "Открыть настройки доступности Android")) { A11y.openSystemSettings(actx) } }
    InkText(tr("With TalkBack: swipe right or left to move, double tap to open. Every screen has a heading, buttons say what they do, and progress and errors are read out. Tools that draw boxes also let you type the numbers instead.", "С TalkBack: проведите вправо или влево, чтобы перейти, дважды коснитесь, чтобы открыть. У каждого экрана есть заголовок, кнопки говорят, что делают, ход работы и ошибки зачитываются. В инструментах с рамками можно вводить числа вместо рисования."), size = 13, color = c.subtle)
    Spacer(Modifier.height(10.dp))
    InkText(tr("Text size", "Размер текста"), size = 18, weight = FontWeight.Bold)
    InkGroup {
        ChoiceRow(RowPos.FIRST, IconKind.TEXT, tr("Normal", "Обычный"), "", cfg.textScale < 1.05f) { onCfg(cfg.copy(textScale = 1f)) }
        ChoiceRow(RowPos.MIDDLE, IconKind.TEXT, tr("Large", "Крупный"), "", cfg.textScale in 1.05f..1.2f) { onCfg(cfg.copy(textScale = 1.15f)) }
        ChoiceRow(RowPos.LAST, IconKind.TEXT, tr("Largest", "Самый крупный"), "", cfg.textScale > 1.2f) { onCfg(cfg.copy(textScale = 1.3f)) }
    }
    InkText(tr("This adds to your Android font size.", "Это добавляется к размеру шрифта Android."), size = 13, color = c.subtle)
    Spacer(Modifier.height(4.dp))
    InkGroup {
        InkToggleRow(RowPos.ONLY, tr("High contrast", "Высокая контрастность"), tr("Clearer text and borders", "Более чёткий текст и границы"), cfg.highContrast, { onCfg(cfg.copy(highContrast = it)) }) { InkIcon(IconKind.CONTRAST, c.onPrimaryContainer, Modifier.size(24.dp)) }
    }
    InkText(tr("Animations, haptics and compact rows are under Motion and feel, above.", "Анимации, вибро отклик и компактные списки: пункт «Анимации и отклик» выше."), size = 13, color = c.subtle)
}
@Composable private fun ScannerPage() {
    val ctx = LocalContext.current; val c = Ink.colors
    var smart by remember { mutableStateOf(SmartScan.enabled(ctx)) }
    var autoTag by remember { mutableStateOf(SmartScan.tagEnabled(ctx)) }
    var online by remember { mutableStateOf(SmartScan.onlineEnabled(ctx)) }
    InkGroup {
        InkToggleRow(
            RowPos.FIRST, tr("Smart helpers", "Умные помощники"),
            tr("Names a new scan from its first words and picks a good filter for each page. Works on this phone, nothing is sent out.", "Называет новый скан по первым словам и подбирает фильтр для каждой страницы. Работает на телефоне, ничего не отправляется."),
            smart, { smart = it; SmartScan.setEnabled(ctx, it) }
        ) { InkIcon(IconKind.SPARK, c.onPrimaryContainer, Modifier.size(24.dp)) }
        InkToggleRow(
            if (NameOnline.available) RowPos.MIDDLE else RowPos.LAST, tr("Smart tags", "Умные теги"),
            tr("Recognises receipts, invoices, contracts, IDs, tickets and more, names the scan after them and adds a tag.", "Узнаёт чеки, счета, договоры, документы, билеты и другое, называет скан по ним и добавляет тег."),
            autoTag, { autoTag = it; SmartScan.setTagEnabled(ctx, it) }
        ) { InkIcon(IconKind.SHAPES, c.onPrimaryContainer, Modifier.size(24.dp)) }
        if (NameOnline.available) InkToggleRow(
            RowPos.LAST, tr("Fix typos in names online", "Исправлять опечатки в названиях онлайн"),
            tr("Sends only the short new name, never the page, to the LanguageTool service to fix small reading mistakes. Off by default.", "Отправляет в сервис LanguageTool только короткое название, не страницу, чтобы исправить мелкие ошибки чтения. По умолчанию выключено."),
            online, { online = it; SmartScan.setOnlineEnabled(ctx, it) }
        ) { InkIcon(IconKind.CLOUD, c.onPrimaryContainer, Modifier.size(24.dp)) }
    }
    InkText(tr("The change applies the next time you press Scan.", "Изменение применится при следующем нажатии на «Сканировать»."), size = 13, color = c.subtle)
}
@Composable private fun DocumentsPage(usage: String, go: (Int) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var idx by remember { mutableStateOf(IndexPrefs.enabled(ctx)) }
    ScannerPage()
    Spacer(Modifier.height(12.dp))
    InkGroup {
        InkToggleRow(
            RowPos.FIRST, tr("Search inside scans", "Поиск внутри сканов"),
            tr("Reads the text of your scans in the background while Home is open, so search can find words. The text stays on this phone and is part of backups. Turn off to pause.", "Читает текст сканов в фоне, пока открыт главный экран, чтобы поиск находил слова. Текст остаётся на телефоне и входит в копии. Выключите, чтобы приостановить."),
            idx, { idx = it; IndexPrefs.set(ctx, it) }
        ) { InkIcon(IconKind.SEARCH, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) }
        InkRow(RowPos.LAST, tr("Delete the search text", "Удалить текст для поиска"), tr("Removes the saved text of all scans. It is read again when search is on.", "Удаляет сохранённый текст всех сканов. Он прочитается снова, когда поиск включён."), modifier = Modifier.inkClick {
            val n = IndexPrefs.clear(ScanImg.scansDir(ctx))
            android.widget.Toast.makeText(ctx, tr("Deleted for $n scans", "Удалено для сканов: $n"), android.widget.Toast.LENGTH_SHORT).show()
        }, action = true, chevron = false, icon = { InkIcon(IconKind.TRASH, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) })
    }
    Spacer(Modifier.height(12.dp))
    var cacheText by remember { mutableStateOf(sizeText(dirSize(ctx.cacheDir))) }
    InkGroup {
        InfoRow(RowPos.FIRST, IconKind.FOLDER, tr("Saved scans", "Сохранённые сканы"), usage)
        InfoRow(RowPos.MIDDLE, IconKind.HOME, tr("Stored on this phone", "Хранятся на телефоне"), tr("Scans live in InkWave's own private folder.", "Сканы лежат в закрытой папке InkWave."))
        InkRow(RowPos.MIDDLE, tr("Printer", "Печать"), tr("PDF printing and system print options", "Печать PDF и параметры Android"), Modifier.inkClick { go(5) }, icon = { InkIcon(IconKind.PRINTER, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) }, action = true, chevron = true)
        InkRow(RowPos.LAST, tr("Clear temporary files", "Очистить временные файлы"), tr("Frees $cacheText of working copies. Your scans and PDFs are not touched.", "Освободит $cacheText рабочих копий. Ваши сканы и PDF не затрагиваются."), modifier = Modifier.inkClick {
            try { for (k in ctx.cacheDir.listFiles() ?: emptyArray()) k.deleteRecursively() } catch (e: Exception) { Diag.handle(e) }
            cacheText = sizeText(dirSize(ctx.cacheDir))
            android.widget.Toast.makeText(ctx, tr("Temporary files cleared", "Временные файлы удалены"), android.widget.Toast.LENGTH_SHORT).show()
        }, action = true, chevron = false, icon = { InkIcon(IconKind.TRASH, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) })
    }
}
@Composable private fun PrivacyPage() {
    InkGroup {
        InfoRow(RowPos.FIRST, IconKind.LOCK, tr("No account, no tracking", "Без аккаунта и слежки"), tr("No sign in is needed. InkWave has no ads and collects nothing about you.", "Входить не нужно. В InkWave нет рекламы, и приложение ничего не собирает о вас."))
        InfoRow(RowPos.MIDDLE, IconKind.HOME, tr("Your documents stay on this phone", "Документы остаются на телефоне"), tr("Scans and PDFs are kept in InkWave's private folder. They leave the phone only when you share, save or back them up.", "Сканы и PDF лежат в закрытой папке InkWave. Они покидают телефон, только когда вы делитесь, сохраняете или делаете копию."))
        InfoRow(
            RowPos.MIDDLE, IconKind.CLOUD,
            if (WebOnline.available) tr("Internet only for features you start", "Интернет только для функций, которые вы запускаете") else tr("No internet in this version", "В этой версии нет интернета"),
            if (WebOnline.available) tr("Cloud backup, translation, currency, book and food lookups, name checks, the AI compare summary, language packs and the web page tool use the internet, and only when you use them. Each one is optional.", "Облачные копии, перевод, курсы валют, поиск книг и продуктов, проверка имён, ИИ-сводка сравнения, языковые пакеты и страница в PDF используют интернет, и только когда вы ими пользуетесь. Всё это необязательно.")
            else tr("This free version has no internet permission at all. Everything works offline.", "У этой бесплатной версии нет разрешения на интернет. Всё работает офлайн.")
        )
        InfoRow(RowPos.LAST, IconKind.SCAN, tr("Camera only when scanning", "Камера только при сканировании"), tr("It is used for scanning and is not kept active in the background.", "Она используется для сканирования и не работает в фоне."))
    }
}
@Composable private fun AboutPage(version: String) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    InkGroup {
        InfoRow(RowPos.FIRST, IconKind.INFO, "InkWave" + if (version.isNotEmpty()) "  $version" else "", tr("Scan, organize and edit PDFs", "Сканируйте, упорядочивайте и редактируйте PDF"))
        InfoRow(RowPos.MIDDLE, IconKind.SHIELD, tr("Free and open source", "Свободное ПО с открытым кодом"), tr("Licensed under the GNU GPL version 3. Anyone can read the code, use it and share it.", "Лицензия GNU GPL версии 3. Любой может читать код, пользоваться им и делиться."))
        InfoRow(RowPos.MIDDLE, IconKind.SPARK, tr("Open source parts", "Открытые компоненты"), "Tesseract OCR, PdfBox Android, OpenCV, LiteRT, ZXing, Bouncy Castle")
        InkRow(RowPos.MIDDLE, tr("Source code", "Исходный код"), "github.com/jaikishanpareek2-prog/InkWave", modifier = Modifier.inkClick {
            try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/jaikishanpareek2-prog/InkWave"))) } catch (e: Exception) { Diag.handle(e) }
        }, action = true, chevron = true, icon = { InkIcon(IconKind.INFO, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) })
        InkRow(RowPos.LAST, tr("Phone check", "Проверка на телефоне"), tr("A list of things to try and tick", "Список, что попробовать и отметить"), modifier = Modifier.inkClick { (ctx as? android.app.Activity)?.let { DeviceCheckActivity.open(it) } }, action = true, chevron = true, icon = { InkIcon(IconKind.INFO, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) })
    }
}

@Composable private fun PrinterPage() {
    val ctx = LocalContext.current
    val c = Ink.colors
    InkGroup {
        InfoRow(RowPos.FIRST, IconKind.INFO, tr("Print PDFs", "Печать PDF"), tr("Send a saved PDF to a compatible printer or save it through an installed print service.", "Отправляйте сохранённые PDF на совместимый принтер или сохраняйте их через установленную службу печати."))
        InfoRow(RowPos.MIDDLE, IconKind.FOLDER, tr("Printer and paper options", "Принтер и параметры бумаги"), tr("Available paper sizes, color, orientation, copies and duplex options depend on Android and your selected print service.", "Доступные размеры бумаги, цвет, ориентация, копии и двусторонняя печать зависят от Android и выбранной службы печати."))
        InfoRow(RowPos.LAST, IconKind.LOCK, tr("Your document stays yours", "Ваш документ остаётся под вашим контролем"), tr("InkWave opens Android's system print preview when you choose Print. The selected printer or service handles the print job.", "При выборе «Печать» InkWave открывает системный просмотр Android. Выбранный принтер или служба обрабатывает задание печати."))
    }
    Spacer(Modifier.height(8.dp))
    InkGroup {
        InkRow(RowPos.FIRST, tr("Open system print settings", "Открыть настройки печати Android"), tr("Manage installed print services and printer preferences", "Управление службами печати и параметрами принтера"), modifier = Modifier.inkClick {
            try { ctx.startActivity(Intent(android.provider.Settings.ACTION_PRINT_SETTINGS)) }
            catch (_: Exception) { android.widget.Toast.makeText(ctx, tr("Print settings are not available on this device.", "Настройки печати недоступны на этом устройстве."), android.widget.Toast.LENGTH_LONG).show() }
        }, action = true, chevron = true, icon = { InkIcon(IconKind.INFO, c.onPrimaryContainer, Modifier.size(24.dp)) })
        InkRow(RowPos.LAST, tr("Get printer plugins", "Найти плагины принтера"), tr("Find your printer brand's print service in Google Play", "Найдите службу печати вашего бренда в Google Play"), modifier = Modifier.inkClick {
            val q = android.net.Uri.encode("print service plugin")
            try { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://search?q=" + q + "&c=apps")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            catch (_: Exception) {
                try { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://play.google.com/store/search?q=" + q + "&c=apps")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                catch (_: Exception) { android.widget.Toast.makeText(ctx, tr("Google Play is not available on this device.", "Google Play недоступен на этом устройстве."), android.widget.Toast.LENGTH_LONG).show() }
            }
        }, action = true, chevron = true, icon = { InkIcon(IconKind.PRINTER, c.onPrimaryContainer, Modifier.size(24.dp)) })
    }
}

@Composable private fun HubGroupTitle(text: String) {
    InkText(text, Modifier.padding(start = 6.dp, top = 10.dp).semantics { heading() }, size = 14, weight = FontWeight.Bold, color = Ink.colors.primary)
}

@Composable private fun HubItem(pos: RowPos, icon: IconKind, title: String, sub: String, onClick: () -> Unit) {
    InkRow(pos, title, sub, Modifier.inkClick(onClick = onClick), icon = { InkIcon(icon, Ink.colors.onPrimaryContainer, Modifier.size(24.dp)) }, action = true, chevron = true)
}

@Composable fun SettingsScreen(onBack: () -> Unit, cfg: ThemeConfig, onCfg: (ThemeConfig) -> Unit) {
    val c = Ink.colors; val ctx = LocalContext.current; var page by rememberSaveable { mutableStateOf(0) }
    val usage by produceState("...") { value = withContext(Dispatchers.IO) { try { val dir = ScanImg.scansDir(ctx); val n = (dir.listFiles() ?: emptyArray()).count { it.isDirectory }; n.toString() + (if (n == 1) tr(" document  ·  ", " документ  ·  ") else tr(" documents  ·  ", " документов  ·  ")) + sizeText(dirSize(dir)) } catch (_: Exception) { "-" } } }
    val version = remember { try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "" } catch (_: Exception) { "" } }
    fun parentOf(p: Int) = when (p) { 5 -> 1; 6 -> 7; else -> 0 }
    BackHandler(enabled = page != 0) { page = parentOf(page) }
    Box(Modifier.fillMaxSize().background(c.bg)) {
        val hubScroll = rememberScrollState()
        Crossfade(targetState = page, label = "settingsPage") { p ->
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                val title = when (p) { 1 -> tr("Documents", "Документы"); 2 -> tr("Privacy", "Конфиденциальность"); 3 -> tr("About", "О приложении"); 4 -> tr("Scanner", "Сканер"); 5 -> tr("Printer", "Печать"); 6 -> tr("Language", "Язык"); 7 -> tr("Accessibility", "Доступность"); 8 -> tr("Signatures", "Подписи"); else -> tr("Settings", "Настройки") }
                PageHeader(title) { if (p == 0) onBack() else page = parentOf(p) }
                Column(Modifier.weight(1f).verticalScroll(if (p == 0) hubScroll else rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (p) {
                        1 -> DocumentsPage(usage) { page = it }
                        2 -> PrivacyPage()
                        3 -> AboutPage(version)
                        4 -> ScannerPage()
                        5 -> PrinterPage()
                        6 -> LanguagePage()
                        7 -> AccessibilityPage(cfg, onCfg) { page = it }
                        8 -> SignaturesPage()
                        else -> {
                            val modeName = when (cfg.mode) { ThemeMode.LIGHT -> tr("Light", "Светлая"); ThemeMode.DARK -> tr("Dark", "Тёмная"); ThemeMode.DUSK -> tr("Dusk", "Сумерки"); ThemeMode.OLED -> "OLED"; ThemeMode.SYSTEM -> tr("Auto", "Авто") }
                            val accName = InkAccents.find(cfg.accent)?.label ?: tr("My color", "Мой цвет")
                            HubGroupTitle(tr("Appearance", "Оформление"))
                            InkGroup {
                                HubItem(RowPos.ONLY, IconKind.PALETTE, tr("Make it yours", "Сделайте своим"), modeName + ", " + accName) { ctx.startActivity(Intent(ctx, ThemeStudioActivity::class.java)) }
                            }
                            HubGroupTitle(tr("Documents", "Документы"))
                            InkGroup {
                                HubItem(RowPos.FIRST, IconKind.FOLDER, tr("Documents", "Документы"), usage.substringBefore("  ·  ") + ", " + tr("scanner, storage, printing", "сканер, память, печать")) { page = 1 }
                                HubItem(RowPos.LAST, IconKind.PEN, tr("Signatures", "Подписи"), tr("Name, add or remove your saved signatures", "Названия, новые и удаление сохранённых подписей")) { page = 8 }
                            }
                            HubGroupTitle(tr("Protection", "Защита"))
                            InkGroup {
                                HubItem(RowPos.FIRST, IconKind.LOCK, tr("App Lock", "Блокировка приложения"), tr("PIN and fingerprint security", "Защита PIN-кодом и отпечатком")) { ctx.startActivity(Intent(ctx, AppLockSettingsActivity::class.java)) }
                                HubItem(RowPos.MIDDLE, IconKind.CLOUD, tr("Backup and Restore", "Резервное копирование"), tr("Save or recover scans", "Сохранить или восстановить сканы")) { ctx.startActivity(Intent(ctx, BackupRestoreActivity::class.java)) }
                                HubItem(RowPos.LAST, IconKind.SHIELD, tr("Privacy", "Конфиденциальность"), tr("Your data stays yours", "Ваши данные остаются вашими")) { page = 2 }
                            }
                            HubGroupTitle(tr("Phone and access", "Телефон и доступ"))
                            InkGroup {
                                HubItem(RowPos.FIRST, IconKind.CONTRAST, tr("Accessibility", "Доступность"), tr("Screen reader, language, text size, contrast, motion", "Экранный диктор, язык, размер текста, контраст, анимации")) { page = 7 }
                                HubItem(RowPos.LAST, IconKind.BELL, tr("Notifications", "Уведомления"), tr("Scan, PDF, OCR and error alerts", "Уведомления о сканировании, PDF, OCR и ошибках")) { ctx.startActivity(Intent(ctx, NotificationSettingsActivity::class.java)) }
                            }
                            HubGroupTitle(tr("About", "О приложении"))
                            InkGroup {
                                HubItem(RowPos.ONLY, IconKind.INFO, "InkWave" + if (version.isNotEmpty()) "  $version" else "", tr("Licence, source code and open source parts", "Лицензия, исходный код и открытые компоненты")) { page = 3 }
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}
