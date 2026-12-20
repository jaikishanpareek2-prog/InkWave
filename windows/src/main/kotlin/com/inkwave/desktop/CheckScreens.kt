package com.inkwave.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.inkwave.app.OutlineLogic
import com.inkwave.app.PageCompareLogic
import java.io.File

@Composable
fun CleanScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var note by remember { mutableStateOf("") }
    var level by remember { mutableStateOf(1) }
    var blanks by remember { mutableStateOf(true) }
    var repeats by remember { mutableStateOf(true) }
    var found by remember { mutableStateOf<List<PageCompareLogic.Finding>?>(null) }
    val off = remember { mutableStateListOf<Int>() }
    Page(tr("Clean up pages", "Очистка страниц"), back) {
        Button({ Files.pick(tr("Choose a PDF", "Выберите PDF"), false).firstOrNull()?.let { file = it; found = null; note = "" } }) { Text(tr("Choose PDF", "Выбрать PDF")) }
        file?.let { Text(it.name) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(level == 0, { level = 0 }, { Text(tr("Strict", "Строго")) })
            FilterChip(level == 1, { level = 1 }, { Text(tr("Normal", "Обычно")) })
            FilterChip(level == 2, { level = 2 }, { Text(tr("Loose", "Мягко")) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) { Switch(blanks, { blanks = it }); Text(tr("  Blank pages", "  Пустые страницы")) }
        Row(verticalAlignment = Alignment.CenterVertically) { Switch(repeats, { repeats = it }); Text(tr("  Repeated pages", "  Повторные страницы")) }
        Button({
            val f = file
            if (f == null) note = tr("Choose a PDF first.", "Сначала выберите PDF.")
            else note = try {
                found = CheckOps.findBlankAndRepeats(f, level, blanks, repeats); off.clear()
                if (found!!.isEmpty()) tr("Nothing found.", "Ничего не найдено.") else ""
            } catch (e: Exception) { tr("The PDF could not be checked. It may have a password.", "Не удалось проверить PDF. Возможно, он закрыт паролем.") }
        }) { Text(tr("Look for pages", "Искать страницы")) }
        found?.let { list ->
            for (x in list) Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(x.page !in off, { if (it) off.remove(x.page) else off.add(x.page) })
                Text(if (x.dupOf < 0) tr("Page ${x.page + 1} is blank", "Страница ${x.page + 1} пустая") else tr("Page ${x.page + 1} repeats page ${x.dupOf + 1}", "Страница ${x.page + 1} повторяет страницу ${x.dupOf + 1}"))
            }
            if (list.isNotEmpty()) Button({
                val f = file
                val rm = list.map { it.page }.filter { it !in off }.toSet()
                if (f != null && rm.isEmpty()) note = tr("No page is ticked.", "Ни одна страница не отмечена.")
                else if (f != null) Files.saveAs(tr("Save PDF", "Сохранить PDF"), f.nameWithoutExtension + "-clean.pdf")?.let { out ->
                    note = try { CheckOps.removePages(f, out, rm); tr("Removed ${rm.size} pages. Saved ${out.name}", "Убрано страниц: ${rm.size}. Сохранено: ${out.name}") }
                    catch (e: IllegalArgumentException) { tr("Every page would be removed, so nothing was saved.", "Были бы убраны все страницы, поэтому ничего не сохранено.") }
                    catch (e: Exception) { tr("The PDF could not be saved.", "Не удалось сохранить PDF.") }
                }
            }) { Text(tr("Remove ticked pages and save", "Убрать отмеченные и сохранить")) }
        }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun CompareScreen(back: () -> Unit) {
    var a by remember { mutableStateOf<File?>(null) }
    var b by remember { mutableStateOf<File?>(null) }
    var note by remember { mutableStateOf("") }
    var report by remember { mutableStateOf("") }
    Page(tr("Compare PDFs", "Сравнить PDF"), back) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button({ Files.pick(tr("Choose the OLD PDF", "Выберите СТАРЫЙ PDF"), false).firstOrNull()?.let { a = it; report = "" } }) { Text(tr("Old version", "Старая версия")) }
            Button({ Files.pick(tr("Choose the NEW PDF", "Выберите НОВЫЙ PDF"), false).firstOrNull()?.let { b = it; report = "" } }) { Text(tr("New version", "Новая версия")) }
        }
        Text("${a?.name ?: "-"}  →  ${b?.name ?: "-"}")
        Button({
            val x = a; val y = b
            if (x == null || y == null) note = tr("Choose both files first.", "Сначала выберите оба файла.")
            else {
                note = ""
                try { report = CheckOps.compare(x, y, Lang.ru).report }
                catch (e: IllegalArgumentException) { report = ""; note = tr("One of the files has no text, so it cannot be compared. A scan has to be read first.", "В одном из файлов нет текста, сравнить нельзя. Скан сначала нужно прочитать.") }
                catch (e: Exception) { report = ""; note = tr("The files could not be compared.", "Не удалось сравнить файлы.") }
            }
        }) { Text(tr("Compare", "Сравнить")) }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
        if (report.isNotEmpty()) {
            OutlinedButton({ Files.saveAs(tr("Save report", "Сохранить отчёт"), "comparison.txt")?.writeText(report, Charsets.UTF_8) }) { Text(tr("Save report", "Сохранить отчёт")) }
            Text(report, Modifier.verticalScroll(rememberScrollState()))
        }
    }
}

@Composable
fun BookmarksScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var pages by remember { mutableStateOf(0) }
    var note by remember { mutableStateOf("") }
    var list by remember { mutableStateOf<List<OutlineLogic.Entry>>(emptyList()) }
    var sel by remember { mutableStateOf(-1) }
    var title by remember { mutableStateOf("") }
    var page by remember { mutableStateOf("1") }
    Page(tr("Bookmarks", "Закладки"), back) {
        Button({
            Files.pick(tr("Choose a PDF", "Выберите PDF"), false).firstOrNull()?.let { f ->
                try { list = CheckOps.readBookmarks(f); pages = PdfOps.pageCount(f); file = f; sel = -1; note = "" }
                catch (e: Exception) { note = tr("This PDF could not be opened. It may have a password.", "Не удалось открыть PDF. Возможно, он закрыт паролем.") }
            }
        }) { Text(tr("Choose PDF", "Выбрать PDF")) }
        if (file != null) {
            Text(tr("$pages pages, ${list.size} bookmarks. Tap one to change it.", "Страниц: $pages, закладок: ${list.size}. Нажмите на закладку, чтобы изменить."))
            for ((i, e) in list.withIndex()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton({ sel = i; title = e.title; page = (e.page + 1).toString() }, Modifier.width(520.dp)) {
                        Text("    ".repeat(e.level) + (if (i == sel) "▶ " else "") + e.title + "   (${e.page + 1})")
                    }
                }
            }
            OutlinedTextField(title, { title = it.take(120) }, Modifier.width(420.dp), label = { Text(tr("Title", "Название")) }, singleLine = true)
            OutlinedTextField(page, { page = it.filter { c -> c.isDigit() }.take(5) }, Modifier.width(160.dp), label = { Text(tr("Page", "Страница")) }, singleLine = true)
            val pg = ((page.toIntOrNull() ?: 1).coerceIn(1, maxOf(1, pages))) - 1
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({
                    if (title.isBlank()) note = tr("Type a title.", "Введите название.")
                    else { val r = OutlineLogic.insertAfter(list, if (sel >= 0) sel else list.size - 1, OutlineLogic.Entry(title.trim(), pg, if (sel >= 0) list[sel].level else 0)); list = r.first; sel = r.second; note = "" }
                }) { Text(tr("Add", "Добавить")) }
                OutlinedButton({ if (sel >= 0 && title.isNotBlank()) list = OutlineLogic.replace(list, sel, title.trim(), pg) }) { Text(tr("Change", "Изменить")) }
                OutlinedButton({ if (sel >= 0) { list = OutlineLogic.delete(list, sel); sel = -1 } }) { Text(tr("Delete", "Удалить")) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ if (sel >= 0) { val r = OutlineLogic.moveUp(list, sel); list = r.first; sel = r.second } }) { Text("↑") }
                OutlinedButton({ if (sel >= 0) { val r = OutlineLogic.moveDown(list, sel); list = r.first; sel = r.second } }) { Text("↓") }
                OutlinedButton({ if (sel >= 0) list = OutlineLogic.indent(list, sel) }) { Text("→") }
                OutlinedButton({ if (sel >= 0) list = OutlineLogic.outdent(list, sel) }) { Text("←") }
            }
            Button({
                val f = file
                if (f != null) Files.saveAs(tr("Save PDF", "Сохранить PDF"), f.nameWithoutExtension + "-bookmarks.pdf")?.let { out ->
                    note = try { CheckOps.writeBookmarks(f, out, list); tr("Saved ${out.name}", "Сохранено: ${out.name}") } catch (e: Exception) { tr("The PDF could not be saved.", "Не удалось сохранить PDF.") }
                }
            }) { Text(tr("Save PDF", "Сохранить PDF")) }
        }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun FlattenScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var note by remember { mutableStateOf("") }
    var flatten by remember { mutableStateOf(true) }
    Page(tr("Flatten and fix", "Склеить и починить"), back) {
        Text(tr("Fixes a damaged PDF by writing it again cleanly. Flattening turns form fields into fixed text so nobody can change them.", "Чинит повреждённый PDF, записывая его заново. Склейка превращает поля формы в обычный текст, чтобы их нельзя было изменить."))
        Row(verticalAlignment = Alignment.CenterVertically) { Switch(flatten, { flatten = it }); Text(tr("  Flatten form fields", "  Склеить поля формы")) }
        FileJob(tr("Fix and save", "Починить и сохранить"), "-fixed", note, { note = it }, file, { file = it }) { s, o ->
            val n = CheckOps.flattenAndFix(s, o, flatten)
            note = if (flatten) tr("$n form fields flattened.", "Полей формы склеено: $n.") else ""
        }
    }
}
