package com.inkwave.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.io.File

@Composable
fun PhotosScreen(back: () -> Unit) {
    var list by remember { mutableStateOf<List<File>>(emptyList()) }
    var note by remember { mutableStateOf("") }
    var shape by remember { mutableStateOf(0) }
    var margin by remember { mutableStateOf(0) }
    Page(tr("Photos to PDF", "Фото в PDF"), back) {
        Button({
            val p = Files.pickAny(tr("Choose pictures", "Выберите картинки")).filter { it.extension.lowercase() in PicOps.IMAGE_EXT }
            if (p.isNotEmpty()) { list = list + p; note = "" }
        }) { Text(tr("Add pictures", "Добавить картинки")) }
        for ((i, f) in list.withIndex()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${i + 1}. ${f.name}", Modifier.width(380.dp))
            OutlinedButton({ if (i > 0) list = list.toMutableList().also { it.add(i - 1, it.removeAt(i)) } }) { Text("↑") }
            OutlinedButton({ if (i < list.size - 1) list = list.toMutableList().also { it.add(i + 1, it.removeAt(i)) } }) { Text("↓") }
            OutlinedButton({ list = list.filterIndexed { j, _ -> j != i } }) { Text("✕") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(shape == 0, { shape = 0 }, { Text(tr("Picture size", "Размер картинки")) })
            FilterChip(shape == 1, { shape = 1 }, { Text("A4") })
            FilterChip(shape == 2, { shape = 2 }, { Text("Letter") })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(margin == 0, { margin = 0 }, { Text(tr("No margin", "Без полей")) })
            FilterChip(margin == 1, { margin = 1 }, { Text(tr("Small margin", "Малые поля")) })
        }
        Button({
            if (list.isEmpty()) note = tr("Add pictures first.", "Сначала добавьте картинки.")
            else Files.saveAs(tr("Save PDF", "Сохранить PDF"), "photos.pdf")?.let { out ->
                note = try { PicOps.photosToPdf(list, out, shape, if (margin == 1) 24f else 0f); tr("Saved ${out.name}", "Сохранено: ${out.name}") }
                catch (e: IllegalArgumentException) { tr("A file is not a picture: ${e.message}", "Файл не является картинкой: ${e.message}") }
                catch (e: Exception) { tr("The PDF could not be saved.", "Не удалось сохранить PDF.") }
            }
        }) { Text(tr("Make PDF", "Создать PDF")) }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun ToImagesScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var note by remember { mutableStateOf("") }
    var dpi by remember { mutableStateOf("150") }
    var fmt by remember { mutableStateOf("png") }
    var range by remember { mutableStateOf("") }
    Page(tr("PDF to pictures", "PDF в картинки"), back) {
        Button({ Files.pick(tr("Choose a PDF", "Выберите PDF"), false).firstOrNull()?.let { file = it; note = "" } }) { Text(tr("Choose PDF", "Выбрать PDF")) }
        file?.let { Text(it.name) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(fmt == "png", { fmt = "png" }, { Text("PNG") })
            FilterChip(fmt == "jpg", { fmt = "jpg" }, { Text("JPG") })
        }
        OutlinedTextField(dpi, { dpi = it.filter(Char::isDigit).take(3) }, Modifier.width(160.dp), label = { Text("DPI") }, singleLine = true)
        OutlinedTextField(range, { range = it.take(60) }, Modifier.width(300.dp), label = { Text(tr("Pages, like 1-3,5 (empty is all)", "Страницы, например 1-3,5 (пусто = все)")) }, singleLine = true)
        Button({
            val f = file
            if (f == null) note = tr("Choose a PDF first.", "Сначала выберите PDF.")
            else {
                val dir = Files.saveAs(tr("Choose a folder: type any name, pictures go next to it", "Выберите папку: введите любое имя, картинки сохранятся рядом"), f.nameWithoutExtension + "-pictures")?.parentFile
                if (dir != null) note = try {
                    val n = PdfOps.pageCount(f)
                    val pages = if (range.isBlank()) (0 until n).toList() else PdfOps.parseRange(range, n)
                    require(pages.isNotEmpty()) { "no pages" }
                    val r = PicOps.pdfToImages(f, dir, pages, dpi.toIntOrNull() ?: 150, fmt)
                    tr("Saved ${r.size} pictures in ${dir.name}", "Сохранено картинок: ${r.size}, папка ${dir.name}")
                } catch (e: IllegalArgumentException) { tr("These settings cannot be used: ${e.message}", "Эти настройки не подходят: ${e.message}") }
                catch (e: Exception) { tr("The pictures could not be saved.", "Не удалось сохранить картинки.") }
            }
        }) { Text(tr("Save pictures", "Сохранить картинки")) }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun PrintScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var note by remember { mutableStateOf("") }
    Page(tr("Print", "Печать"), back) {
        Button({ Files.pick(tr("Choose a PDF", "Выберите PDF"), false).firstOrNull()?.let { file = it; note = "" } }) { Text(tr("Choose PDF", "Выбрать PDF")) }
        file?.let { Text(it.name) }
        Button({
            val f = file
            if (f == null) note = tr("Choose a PDF first.", "Сначала выберите PDF.")
            else note = try { if (PicOps.print(f)) tr("Sent to the printer.", "Отправлено на печать.") else "" }
            catch (e: Exception) { tr("Printing failed. Check the printer.", "Не удалось напечатать. Проверьте принтер.") }
        }) { Text(tr("Print…", "Печать…")) }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun FillFormScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var fields by remember { mutableStateOf<List<PicOps.Field>>(emptyList()) }
    val vals = remember { mutableStateMapOf<String, String>() }
    var flat by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    Page(tr("Fill a form", "Заполнить форму"), back) {
        Button({
            Files.pick(tr("Choose a PDF form", "Выберите PDF с формой"), false).firstOrNull()?.let { f ->
                note = try {
                    fields = PicOps.fields(f); vals.clear(); fields.forEach { vals[it.name] = it.value }; file = f
                    if (fields.isEmpty()) tr("This PDF has no form fields.", "В этом PDF нет полей формы.") else ""
                } catch (e: Exception) { tr("This PDF could not be opened.", "Не удалось открыть PDF.") }
            }
        }) { Text(tr("Choose PDF", "Выбрать PDF")) }
        for (f in fields) {
            when (f.kind) {
                1 -> Row(verticalAlignment = Alignment.CenterVertically) { Switch(vals[f.name] == "1", { vals[f.name] = if (it) "1" else "0" }); Text("  " + f.name) }
                2 -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(f.name + ":")
                    for (o in f.options) FilterChip(vals[f.name] == o, { vals[f.name] = o }, { Text(o) })
                }
                else -> OutlinedTextField(vals[f.name] ?: "", { vals[f.name] = it }, Modifier.width(420.dp), label = { Text(f.name) }, singleLine = true)
            }
        }
        if (fields.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) { Switch(flat, { flat = it }); Text(tr("  Flatten (lock the answers)", "  Склеить (закрепить ответы)")) }
            Button({
                val f = file
                if (f != null) Files.saveAs(tr("Save PDF", "Сохранить PDF"), f.nameWithoutExtension + "-filled.pdf")?.let { out ->
                    note = try { PicOps.fill(f, out, vals.toMap(), flat); tr("Saved ${out.name}", "Сохранено: ${out.name}") } catch (e: Exception) { tr("The PDF could not be saved.", "Не удалось сохранить PDF.") }
                }
            }) { Text(tr("Save PDF", "Сохранить PDF")) }
        }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}
