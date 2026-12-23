package com.inkwave.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.io.File

/** kind 0 Word, 1 Excel, 2 PowerPoint. */
@Composable
fun ConvertScreen(kind: Int, back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var note by remember { mutableStateOf("") }
    var pics by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    val ext = arrayOf("docx", "xlsx", "pptx")[kind]
    val title = arrayOf(tr("PDF to Word", "PDF в Word"), tr("PDF to Excel", "PDF в Excel"), tr("PDF to PowerPoint", "PDF в PowerPoint"))[kind]
    Page(title, back) {
        Text(arrayOf(
            tr("Text, headings and pictures. Pages without text (scans) are kept as pictures.", "Текст, заголовки и картинки. Страницы без текста (сканы) сохраняются как картинки."),
            tr("Finds tables and puts each page's tables on its own sheet. Scans have no text, so they are left out.", "Находит таблицы и кладёт таблицы каждой страницы на отдельный лист. В сканах нет текста, поэтому они пропускаются."),
            tr("One slide per page with text boxes and pictures. Scans and turned pages become picture slides.", "Один слайд на страницу: текстовые блоки и картинки. Сканы и повёрнутые страницы становятся слайдами-картинками."),
        )[kind])
        Button({ Files.pick(tr("Choose a PDF", "Выберите PDF"), false).firstOrNull()?.let { file = it; note = "" } }) { Text(tr("Choose PDF", "Выбрать PDF")) }
        file?.let { Text(it.name) }
        if (kind == 0) Row(verticalAlignment = Alignment.CenterVertically) { Switch(pics, { pics = it }); Text(tr("  Keep pictures", "  Сохранить картинки")) }
        Button({
            val f = file
            if (f == null) note = tr("Choose a PDF first.", "Сначала выберите PDF.")
            else if (!busy) Files.saveAs(tr("Save file", "Сохранить файл"), f.nameWithoutExtension + "." + ext)?.let { out ->
                busy = true; note = tr("Working…", "Работаю…")
                kotlin.concurrent.thread {
                    note = try {
                        val r = when (kind) { 0 -> ConvertOps.toWord(f, out, pics); 1 -> ConvertOps.toExcel(f, out); else -> ConvertOps.toPowerPoint(f, out) }
                        if (kind == 1 && r.tables == 0) tr("No tables were found, so nothing was saved.", "Таблицы не найдены, файл не сохранён.")
                        else tr("Saved ${out.name}. ${r.pages} pages", "Сохранено: ${out.name}. Страниц: ${r.pages}") +
                            (if (kind == 1) tr(", ${r.tables} tables", ", таблиц: ${r.tables}") else "") +
                            (if (r.scanned > 0) tr(". ${r.scanned} pages had no text.", ". Страниц без текста: ${r.scanned}.") else ".")
                    } catch (e: org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException) { tr("This PDF has a password. Unlock it first.", "PDF закрыт паролем. Сначала снимите пароль.") }
                    catch (e: Exception) { tr("The file could not be made.", "Не удалось создать файл.") }
                    busy = false
                }
            }
        }) { Text(tr("Convert", "Преобразовать")) }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun WebScreen(back: () -> Unit) {
    var url by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Page(tr("Web page to PDF", "Веб-страница в PDF"), back) {
        Text(tr("Needs internet. Uses Microsoft Edge or Google Chrome already on your computer.", "Нужен интернет. Используется Microsoft Edge или Google Chrome, уже установленные на компьютере."))
        OutlinedTextField(url, { url = it.take(500) }, Modifier.width(520.dp), label = { Text(tr("Web address", "Адрес страницы")) }, singleLine = true)
        Button({
            val u = WebOps.cleanUrl(url)
            if (u == null) note = tr("Type a web address like example.com.", "Введите адрес, например example.com.")
            else if (WebOps.browsers().isEmpty()) note = tr("Edge or Chrome was not found on this computer.", "Edge или Chrome не найден на этом компьютере.")
            else if (!busy) Files.saveAs(tr("Save PDF", "Сохранить PDF"), "page.pdf")?.let { out ->
                busy = true; note = tr("Loading the page…", "Загружаю страницу…")
                kotlin.concurrent.thread {
                    note = try { WebOps.save(u, out); tr("Saved ${out.name}", "Сохранено: ${out.name}") }
                    catch (e: IllegalStateException) { if (e.message == "timeout") tr("The page took too long.", "Страница загружалась слишком долго.") else tr("The page could not be saved. Check the address and internet.", "Не удалось сохранить страницу. Проверьте адрес и интернет.") }
                    catch (e: Exception) { tr("The page could not be saved.", "Не удалось сохранить страницу.") }
                    busy = false
                }
            }
        }) { Text(tr("Save as PDF", "Сохранить как PDF")) }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun OfficeScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Page(tr("Word & Excel", "Word и Excel"), back) {
        Text(tr("Turns a Word (.docx) or Excel (.xlsx) file into a PDF. If LibreOffice is installed it is used for the best look; otherwise InkWave draws text, headings, tables and pictures itself.", "Превращает файл Word (.docx) или Excel (.xlsx) в PDF. Если установлен LibreOffice, он даёт лучший вид; иначе InkWave рисует текст, заголовки, таблицы и картинки сам."))
        Button({
            Files.pickAny(tr("Choose a Word or Excel file", "Выберите файл Word или Excel")).firstOrNull { it.extension.lowercase() in setOf("docx", "xlsx") }?.let { file = it; note = "" }
                ?: run { note = tr("Choose a .docx or .xlsx file.", "Выберите файл .docx или .xlsx.") }
        }) { Text(tr("Choose file", "Выбрать файл")) }
        file?.let { Text(it.name) }
        Button({
            val f = file
            if (f == null) note = tr("Choose a file first.", "Сначала выберите файл.")
            else if (!busy) Files.saveAs(tr("Save PDF", "Сохранить PDF"), f.nameWithoutExtension + ".pdf")?.let { out ->
                busy = true; note = tr("Working…", "Работаю…")
                kotlin.concurrent.thread {
                    note = try { val lo = OfficeOps.toPdf(f, out); tr("Saved ${out.name}", "Сохранено: ${out.name}") + (if (lo) "" else tr(". Drawn by InkWave, fonts and layout may differ from Office.", ". Нарисовано InkWave, шрифты и вёрстка могут отличаться от Office.")) }
                    catch (e: IllegalArgumentException) { tr("This file could not be read. Is it a real .docx or .xlsx?", "Не удалось прочитать файл. Это точно .docx или .xlsx?") }
                    catch (e: Exception) { tr("The PDF could not be made.", "Не удалось создать PDF.") }
                    busy = false
                }
            }
        }) { Text(tr("Save as PDF", "Сохранить как PDF")) }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}
