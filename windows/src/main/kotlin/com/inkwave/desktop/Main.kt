package com.inkwave.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.inkwave.app.ToolCatalog

/** Tools that already work in the Windows app. Every other tool in the catalog shows as "coming". */
val READY = setOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 15, 17, 18, 11, 12, 13, 14, 19, 20, 21, 24, 25, 28, 30, 34, 44, 16, 22, 37, 41, 43, 45, 23, 26, 29, 31, 32, 33, 35, 36, 38, 39, 40, 42)

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "InkWave", state = rememberWindowState(width = 1100.dp, height = 720.dp)) {
        var dark by remember { mutableStateOf(false) }
        MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                App(dark) { dark = it }
            }
        }
    }
}

private fun groupName(g: ToolCatalog.Group): String = when (g) {
    ToolCatalog.Group.PDF -> tr("PDF pages", "Страницы PDF")
    ToolCatalog.Group.CONVERT -> tr("Convert", "Конвертация")
    ToolCatalog.Group.EDIT -> tr("Edit and sign", "Правка и подпись")
    ToolCatalog.Group.SAFE -> tr("Private and safe", "Защита")
    ToolCatalog.Group.SCAN -> tr("Scan and photos", "Сканы и фото")
    ToolCatalog.Group.CLOUD -> tr("Cloud and recovery", "Облако и восстановление")
}

@Composable
fun App(dark: Boolean, setDark: (Boolean) -> Unit) {
    var open by remember { mutableStateOf<Int?>(null) }
    var filter by remember { mutableStateOf<ToolCatalog.Group?>(null) }
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(240.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceVariant).padding(16.dp)) {
            Text("InkWave", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
            SideItem(tr("All tools", "Все инструменты"), filter == null && open == null) { filter = null; open = null }
            for (g in ToolCatalog.Group.values()) SideItem(groupName(g), filter == g && open == null) { filter = g; open = null }
            Spacer(Modifier.weight(1f))
            TextButton({ Lang.ru = !Lang.ru }) { Text(if (Lang.ru) "English" else "Русский") }
            TextButton({ setDark(!dark) }) { Text(if (dark) tr("Light theme", "Светлая тема") else tr("Dark theme", "Тёмная тема")) }
        }
        Box(Modifier.weight(1f).fillMaxHeight().padding(24.dp)) {
            val o = open
            if (o == null) ToolList(filter) { open = it }
            else when (o) {
                0 -> MergeScreen { open = null }
                42 -> SplitScreen { open = null }
                1, 2, 3, 15 -> PageEditorScreen(o, ToolCatalog.byId(o)?.let { tr(it.en, it.ru) } ?: "") { open = null }
                17 -> CropScreen { open = null }
                8 -> NumbersScreen { open = null }
                32 -> HeaderFooterScreen { open = null }
                7 -> WatermarkScreen { open = null }
                9 -> ProtectScreen { open = null }
                10 -> UnlockScreen { open = null }
                6 -> CompressScreen { open = null }
                23 -> DetailsScreen { open = null }
                38 -> PageSizeScreen { open = null }
                18 -> LayoutScreen { open = null }
                35 -> ExtractScreen { open = null }
                40 -> AttachmentsScreen { open = null }
                39 -> CleanScreen { open = null }
                4 -> PhotosScreen { open = null }
                21 -> CodesScreen { open = null }
                19 -> EraseScreen { open = null }
                20 -> IdPhotoScreen { open = null }
                25 -> ReceiptsScreen { open = null }
                28 -> LanguagesScreen { open = null }
                24 -> CloudScreen { open = null }
                30 -> TranslateScreen { open = null }
                34 -> SpeechScreen { open = null }
                44 -> EnhanceScreen { open = null }
                14 -> OfficeScreen { open = null }
                16 -> EditPdfScreen { open = null }
                41 -> ConvertScreen(0) { open = null }
                43 -> ConvertScreen(1) { open = null }
                45 -> ConvertScreen(2) { open = null }
                37 -> WebScreen { open = null }
                11 -> MarkScreen(true) { open = null }
                12 -> MarkScreen(false) { open = null }
                26 -> BatchScreen { open = null }
                29 -> RedactScreen { open = null }
                5 -> ToImagesScreen { open = null }
                13 -> PrintScreen { open = null }
                22 -> FillFormScreen { open = null }
                31 -> CompareScreen { open = null }
                33 -> BookmarksScreen { open = null }
                36 -> FlattenScreen { open = null }
                else -> Unit
            }
        }
    }
}

@Composable
private fun SideItem(text: String, selected: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(14.dp))
            .background(if (selected) c.primaryContainer else c.surfaceVariant).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp)
    ) { Text(text, color = if (selected) c.onPrimaryContainer else c.onSurfaceVariant) }
}

@Composable
private fun ToolList(filter: ToolCatalog.Group?, onOpen: (Int) -> Unit) {
    val list = ToolCatalog.all.filter { filter == null || it.group == filter }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text(tr("Tools", "Инструменты"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(tr("Your files stay on your computer. Internet is used only for features you start yourself, and there are no limits.", "Ваши файлы остаются на компьютере. Интернет нужен только функциям, которые вы запускаете сами. Ограничений нет."), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
        }
        items(list) { t ->
            val ready = t.id in READY
            val c = MaterialTheme.colorScheme
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surfaceVariant)
                    .then(if (ready) Modifier.clickable { onOpen(t.id) } else Modifier).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(tr(t.en, t.ru), fontWeight = FontWeight.Bold, color = if (ready) c.onSurface else c.onSurfaceVariant)
                    Text(tr(t.descEn, t.descRu), color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
                if (!ready) Text(tr("Coming", "Скоро"), color = c.onSurfaceVariant) else Button({ onOpen(t.id) }) { Text(tr("Open", "Открыть")) }
            }
        }
    }
}
