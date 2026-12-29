package com.inkwave.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.io.File

/** Picks a file, runs [work] on it and shows the honest result. Shared by the form tools. */
@Composable
internal fun FileJob(label: String, suffix: String, note: String, onNote: (String) -> Unit, file: File?, onFile: (File) -> Unit, work: (File, File) -> Unit) {
    var busy by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button({ Files.pick(tr("Choose a PDF", "Выберите PDF"), false).firstOrNull()?.let { onFile(it); onNote("") } }) { Text(tr("Choose PDF", "Выбрать PDF")) }
        Button({
            val f = file
            if (busy) return@Button
            if (f == null) onNote(tr("Choose a PDF first.", "Сначала выберите PDF."))
            else {
                val out = Files.saveAs(tr("Save PDF", "Сохранить PDF"), f.nameWithoutExtension + suffix + ".pdf")
                if (out != null) {
                    busy = true
                    onNote(tr("Working…", "Работаю…"))
                    bg {
                        onNote(
                            try { Files.writeSafely(out) { tmp -> work(f, tmp) }; tr("Saved ${out.name}", "Сохранено: ${out.name}") }
                            catch (e: IllegalArgumentException) { tr("These settings cannot be used: ${e.message}", "Эти настройки не подходят: ${e.message}") }
                            catch (e: Throwable) { tr("The PDF could not be saved. It may have a password.", "Не удалось сохранить PDF. Возможно, он закрыт паролем.") }
                        )
                        busy = false
                    }
                }
            }
        }) { Text(label) }
    }
    file?.let { Text(it.name) }
    if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
}

internal fun num(s: String, d: Float = 0f): Float = s.replace(',', '.').toFloatOrNull() ?: d

@Composable
fun CropScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var note by remember { mutableStateOf("") }
    var l by remember { mutableStateOf("10") }
    var t by remember { mutableStateOf("10") }
    var r by remember { mutableStateOf("10") }
    var b by remember { mutableStateOf("10") }
    Page(tr("Crop pages", "Обрезать страницы"), back) {
        Text(tr("How much to cut from each edge, in millimetres. Every page is cut the same.", "Сколько срезать с каждого края, в миллиметрах. Все страницы режутся одинаково."))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((label, v, set) in listOf(Triple(tr("Left", "Слева"), l, { s: String -> l = s }), Triple(tr("Top", "Сверху"), t, { s: String -> t = s }), Triple(tr("Right", "Справа"), r, { s: String -> r = s }), Triple(tr("Bottom", "Снизу"), b, { s: String -> b = s })))
                OutlinedTextField(v, { set(it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5)) }, Modifier.width(110.dp), label = { Text(label) }, singleLine = true)
        }
        val mm = 72f / 25.4f
        FileJob(tr("Crop and save", "Обрезать и сохранить"), "-cropped", note, { note = it }, file, { file = it }) { s, o ->
            PageOps.crop(s, o, num(l) * mm, num(t) * mm, num(r) * mm, num(b) * mm)
        }
    }
}

@Composable
fun NumbersScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var note by remember { mutableStateOf("") }
    var pos by remember { mutableStateOf(4) }
    var start by remember { mutableStateOf("1") }
    var format by remember { mutableStateOf("{n}") }
    Page(tr("Page numbers", "Номера страниц"), back) {
        val names = listOf(tr("Top left", "Сверху слева"), tr("Top centre", "Сверху по центру"), tr("Top right", "Сверху справа"), tr("Bottom left", "Снизу слева"), tr("Bottom centre", "Снизу по центру"), tr("Bottom right", "Снизу справа"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (i in 0..2) FilterChip(pos == i, { pos = i }, { Text(names[i]) }) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (i in 3..5) FilterChip(pos == i, { pos = i }, { Text(names[i]) }) }
        OutlinedTextField(format, { format = it.take(60) }, label = { Text(tr("Text ({n} number, {total} page count)", "Текст ({n} номер, {total} всего страниц)")) }, singleLine = true)
        OutlinedTextField(start, { start = it.filter { c -> c.isDigit() }.take(5) }, Modifier.width(160.dp), label = { Text(tr("Start at", "Начать с")) }, singleLine = true)
        FileJob(tr("Number and save", "Пронумеровать и сохранить"), "-numbered", note, { note = it }, file, { file = it }) { s, o ->
            StampOps.pageNumbers(s, o, pos, format.ifBlank { "{n}" }, start.toIntOrNull() ?: 1)
        }
    }
}

@Composable
fun HeaderFooterScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var note by remember { mutableStateOf("") }
    val v = remember { List(6) { mutableStateOf("") } }
    Page(tr("Header and footer", "Колонтитулы"), back) {
        Text(tr("Use {n} for the page number and {total} for the page count.", "{n} это номер страницы, {total} это число страниц."))
        val labels = listOf(tr("Header left", "Верх слева"), tr("Header centre", "Верх по центру"), tr("Header right", "Верх справа"), tr("Footer left", "Низ слева"), tr("Footer centre", "Низ по центру"), tr("Footer right", "Низ справа"))
        for (row in 0..1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in 0..2) { val k = row * 3 + c; OutlinedTextField(v[k].value, { v[k].value = it.take(80) }, Modifier.width(220.dp), label = { Text(labels[k]) }, singleLine = true) }
        }
        FileJob(tr("Add and save", "Добавить и сохранить"), "-headfoot", note, { note = it }, file, { file = it }) { s, o ->
            require(v.any { it.value.isNotBlank() }) { tr("type some text", "введите текст") }
            StampOps.headerFooter(s, o, v[0].value, v[1].value, v[2].value, v[3].value, v[4].value, v[5].value)
        }
    }
}

@Composable
fun WatermarkScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var note by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("CONFIDENTIAL") }
    var size by remember { mutableStateOf(64f) }
    var angle by remember { mutableStateOf(45f) }
    var opacity by remember { mutableStateOf(0.25f) }
    Page(tr("Watermark", "Водяной знак"), back) {
        OutlinedTextField(text, { text = it.take(60) }, label = { Text(tr("Text", "Текст")) }, singleLine = true)
        Text(tr("Size ${size.toInt()}", "Размер ${size.toInt()}")); Slider(size, { size = it }, valueRange = 16f..160f, modifier = Modifier.width(320.dp))
        Text(tr("Angle ${angle.toInt()}", "Угол ${angle.toInt()}")); Slider(angle, { angle = it }, valueRange = 0f..90f, modifier = Modifier.width(320.dp))
        Text(tr("Strength ${(opacity * 100).toInt()}%", "Яркость ${(opacity * 100).toInt()}%")); Slider(opacity, { opacity = it }, valueRange = 0.05f..1f, modifier = Modifier.width(320.dp))
        FileJob(tr("Stamp and save", "Поставить знак и сохранить"), "-watermark", note, { note = it }, file, { file = it }) { s, o ->
            require(text.isNotBlank()) { tr("type some text", "введите текст") }
            StampOps.watermark(s, o, text, size, angle, opacity)
        }
    }
}
