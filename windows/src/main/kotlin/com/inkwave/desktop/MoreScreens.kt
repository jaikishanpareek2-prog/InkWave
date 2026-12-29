package com.inkwave.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException
import java.io.File

private fun sizeText(b: Long): String = if (b >= 1048576) "%.1f MB".format(b / 1048576.0) else "${maxOf(1L, b / 1024)} KB"

@Composable
fun ProtectScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var note by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var print by remember { mutableStateOf(true) }
    var copy by remember { mutableStateOf(true) }
    Page(tr("Protect", "Защитить"), back) {
        Text(tr("The file is locked with AES 256. Nobody can open it without the password, and I cannot get it back for you.", "Файл закрывается шифром AES 256. Без пароля его не открыть, и я не смогу его восстановить."))
        OutlinedTextField(pw, { pw = it.take(64) }, label = { Text(tr("Password", "Пароль")) }, singleLine = true)
        Row(verticalAlignment = Alignment.CenterVertically) { Switch(print, { print = it }); Text(tr("  Allow printing", "  Разрешить печать")) }
        Row(verticalAlignment = Alignment.CenterVertically) { Switch(copy, { copy = it }); Text(tr("  Allow copying text", "  Разрешить копирование текста")) }
        FileJob(tr("Lock and save", "Закрыть и сохранить"), "-protected", note, { note = it }, file, { file = it }) { s, o ->
            require(pw.isNotEmpty()) { tr("type a password", "введите пароль") }
            SafeOps.protect(s, o, pw, print, copy)
        }
    }
}

@Composable
fun UnlockScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var note by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    Page(tr("Unlock", "Разблокировать"), back) {
        Text(tr("Needs the right password. A copy without a password is saved.", "Нужен правильный пароль. Сохраняется копия без пароля."))
        OutlinedTextField(pw, { pw = it.take(64) }, label = { Text(tr("Password", "Пароль")) }, singleLine = true)
        Button({
            val f = file
            if (f == null) note = tr("Choose a PDF first.", "Сначала выберите PDF.")
            else {
                val out = Files.saveAs(tr("Save PDF", "Сохранить PDF"), f.nameWithoutExtension + "-unlocked.pdf")
                if (out != null) note = try { SafeOps.unlock(f, out, pw); tr("Saved ${out.name}", "Сохранено: ${out.name}") }
                catch (e: InvalidPasswordException) { out.delete(); tr("The password is wrong.", "Пароль неверный.") }
                catch (e: Exception) { out.delete(); tr("The PDF could not be saved.", "Не удалось сохранить PDF.") }
            }
        }) { Text(tr("Unlock and save", "Снять пароль и сохранить")) }
        Button({ Files.pick(tr("Choose a PDF", "Выберите PDF"), false).firstOrNull()?.let { file = it; note = "" } }) { Text(tr("Choose PDF", "Выбрать PDF")) }
        file?.let { Text(it.name) }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun CompressScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var note by remember { mutableStateOf("") }
    var level by remember { mutableStateOf(1) }
    Page(tr("Compress", "Сжать"), back) {
        Text(tr("Pictures are made lighter. Text stays sharp. The original is not changed.", "Картинки становятся легче. Текст остаётся чётким. Исходный файл не меняется."))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(level == 0, { level = 0 }, { Text(tr("Light", "Слабое")) })
            FilterChip(level == 1, { level = 1 }, { Text(tr("Medium", "Среднее")) })
            FilterChip(level == 2, { level = 2 }, { Text(tr("Strong", "Сильное")) })
        }
        FileJob(tr("Compress and save", "Сжать и сохранить"), "-small", note, { note = it }, file, { file = it }) { s, o ->
            val after = SizeOps.compress(s, o, listOf(SizeOps.LIGHT, SizeOps.MEDIUM, SizeOps.STRONG)[level])
            if (after >= s.length()) { o.delete(); throw IllegalArgumentException(tr("this file cannot get smaller, it was not saved", "этот файл меньше не станет, он не сохранён")) }
            note = tr("Before ${sizeText(s.length())}, after ${sizeText(after)}", "Было ${sizeText(s.length())}, стало ${sizeText(after)}")
        }
    }
}

@Composable
fun DetailsScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var note by remember { mutableStateOf("") }
    var info by remember { mutableStateOf<SafeOps.Details?>(null) }
    var title by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var keywords by remember { mutableStateOf("") }
    var wipe by remember { mutableStateOf(false) }
    Page(tr("PDF details", "Сведения о PDF"), back) {
        Button({
            Files.pick(tr("Choose a PDF", "Выберите PDF"), false).firstOrNull()?.let { f ->
                try {
                    val d = SafeOps.details(f)
                    file = f; info = d; title = d.title; author = d.author; subject = d.subject; keywords = d.keywords; note = ""
                } catch (e: Exception) { note = tr("This PDF could not be opened. It may have a password.", "Не удалось открыть PDF. Возможно, он закрыт паролем.") }
            }
        }) { Text(tr("Choose PDF", "Выбрать PDF")) }
        info?.let { d ->
            Text(tr("${d.pages} pages, ${sizeText(d.bytes)}, PDF ${d.version}${if (d.encrypted) ", has a password" else ""}", "Страниц: ${d.pages}, ${sizeText(d.bytes)}, PDF ${d.version}${if (d.encrypted) ", с паролем" else ""}"))
            Text(tr("Made with: ${d.creator.ifBlank { "unknown" }} / ${d.producer.ifBlank { "unknown" }}${if (d.hasXmp) ". Has hidden XMP data." else ""}", "Создан в: ${d.creator.ifBlank { "неизвестно" }} / ${d.producer.ifBlank { "неизвестно" }}${if (d.hasXmp) ". Есть скрытые данные XMP." else ""}"))
            OutlinedTextField(title, { title = it }, Modifier.width(420.dp), label = { Text(tr("Title", "Название")) }, singleLine = true)
            OutlinedTextField(author, { author = it }, Modifier.width(420.dp), label = { Text(tr("Author", "Автор")) }, singleLine = true)
            OutlinedTextField(subject, { subject = it }, Modifier.width(420.dp), label = { Text(tr("Subject", "Тема")) }, singleLine = true)
            OutlinedTextField(keywords, { keywords = it }, Modifier.width(420.dp), label = { Text(tr("Keywords", "Ключевые слова")) }, singleLine = true)
            Row(verticalAlignment = Alignment.CenterVertically) { Switch(wipe, { wipe = it }); Text(tr("  Remove all hidden data instead", "  Вместо этого удалить все скрытые данные")) }
            Button({
                val f = file
                if (f != null) {
                    val out = Files.saveAs(tr("Save PDF", "Сохранить PDF"), f.nameWithoutExtension + "-details.pdf")
                    if (out != null) note = try { SafeOps.saveDetails(f, out, title, author, subject, keywords, wipe); tr("Saved ${out.name}", "Сохранено: ${out.name}") }
                    catch (e: Throwable) { tr("The PDF could not be saved.", "Не удалось сохранить PDF.") }
                }
            }) { Text(tr("Save", "Сохранить")) }
        }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun PageSizeScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var note by remember { mutableStateOf("") }
    var size by remember { mutableStateOf(0) }
    var margin by remember { mutableStateOf("0") }
    val sizes = listOf("A4" to (595f to 842f), "A3" to (842f to 1191f), "A5" to (420f to 595f), "Letter" to (612f to 792f), "Legal" to (612f to 1008f))
    Page(tr("Page size", "Размер страницы"), back) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for ((i, s) in sizes.withIndex()) FilterChip(size == i, { size = i }, { Text(s.first) }) }
        OutlinedTextField(margin, { margin = it.filter { c -> c.isDigit() || c == '.' }.take(4) }, Modifier.width(200.dp), label = { Text(tr("Margin, mm", "Поля, мм")) }, singleLine = true)
        FileJob(tr("Resize and save", "Изменить и сохранить"), "-resized", note, { note = it }, file, { file = it }) { s, o ->
            SizeOps.pageSize(s, o, sizes[size].second.first, sizes[size].second.second, num(margin) * 72f / 25.4f)
        }
    }
}

@Composable
fun LayoutScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var note by remember { mutableStateOf("") }
    var pick by remember { mutableStateOf(1) }
    var border by remember { mutableStateOf(true) }
    val opts = listOf(1 to 2, 2 to 2, 2 to 3, 3 to 3)
    Page(tr("Multi page layout", "Несколько страниц на листе"), back) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for ((i, o) in opts.withIndex()) FilterChip(pick == i, { pick = i }, { Text(tr("${o.first * o.second} per sheet", "${o.first * o.second} на листе")) }) }
        Row(verticalAlignment = Alignment.CenterVertically) { Switch(border, { border = it }); Text(tr("  Thin frame around pages", "  Тонкая рамка вокруг страниц")) }
        FileJob(tr("Make sheets and save", "Сделать листы и сохранить"), "-sheets", note, { note = it }, file, { file = it }) { s, o ->
            val (c, r) = listOf(2 to 1, 2 to 2, 3 to 2, 3 to 3)[pick]
            SizeOps.nUp(s, o, c, r, border = border)
        }
    }
}

@Composable
fun ExtractScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var note by remember { mutableStateOf("") }
    Page(tr("Extract text and pictures", "Текст и картинки"), back) {
        Button({ Files.pick(tr("Choose a PDF", "Выберите PDF"), false).firstOrNull()?.let { file = it; note = "" } }) { Text(tr("Choose PDF", "Выбрать PDF")) }
        file?.let { Text(it.name) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button({
                val f = file
                if (f == null) note = tr("Choose a PDF first.", "Сначала выберите PDF.")
                else Files.saveAs(tr("Save text", "Сохранить текст"), f.nameWithoutExtension + ".txt")?.let { out ->
                    note = try {
                        val n = ContentOps.extractText(f, out)
                        if (n == 0) tr("Saved, but there is no text in this PDF. It may be a scan.", "Сохранено, но в этом PDF нет текста. Возможно, это скан.") else tr("Saved ${out.name}", "Сохранено: ${out.name}")
                    } catch (e: Throwable) { tr("The text could not be read.", "Не удалось прочитать текст.") }
                }
            }) { Text(tr("Save text", "Сохранить текст")) }
            Button({
                val f = file
                if (f == null) note = tr("Choose a PDF first.", "Сначала выберите PDF.")
                else Files.saveAs(tr("Save pictures", "Сохранить картинки"), f.nameWithoutExtension + "-pictures.zip")?.let { out ->
                    note = try {
                        val n = ContentOps.extractPictures(f, out)
                        if (n == 0) { out.delete(); tr("No pictures were found.", "Картинки не найдены.") } else tr("$n pictures saved in ${out.name}", "Картинок в ${out.name}: $n")
                    } catch (e: Throwable) { tr("The pictures could not be read.", "Не удалось прочитать картинки.") }
                }
            }) { Text(tr("Save pictures", "Сохранить картинки")) }
        }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun AttachmentsScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var note by remember { mutableStateOf("") }
    var list by remember { mutableStateOf<List<ContentOps.Attached>>(emptyList()) }
    Page(tr("Attachments", "Вложения"), back) {
        Button({
            Files.pick(tr("Choose a PDF", "Выберите PDF"), false).firstOrNull()?.let {
                try { list = ContentOps.listAttachments(it); file = it; note = "" } catch (e: Exception) { note = tr("This PDF could not be opened.", "Не удалось открыть PDF.") }
            }
        }) { Text(tr("Choose PDF", "Выбрать PDF")) }
        file?.let { f ->
            Text(f.name)
            if (list.isEmpty()) Text(tr("No files inside.", "Внутри нет файлов.")) else for (a in list) Text("• ${a.name} (${sizeText(a.size)})")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (list.isNotEmpty()) Button({
                    Files.saveAs(tr("Save files", "Сохранить файлы"), f.nameWithoutExtension + "-files.zip")?.let { out ->
                        note = try {
                            val n = Files.writeSafely(out, keep = { it > 0 }) { tmp -> ContentOps.saveAttachments(f, tmp) }
                            if (n == 0) tr("This PDF has no attached files.", "В этом PDF нет вложенных файлов.") else tr("$n files saved in ${out.name}", "Файлов в ${out.name}: $n")
                        } catch (e: Throwable) { tr("The files could not be saved.", "Не удалось сохранить файлы.") }
                    }
                }) { Text(tr("Save all files", "Сохранить все файлы")) }
                Button({
                    val pick = Files.pickAny(tr("Choose files to add", "Выберите файлы для добавления"))
                    if (pick.isNotEmpty()) Files.saveAs(tr("Save PDF", "Сохранить PDF"), f.nameWithoutExtension + "-with-files.pdf")?.let { out ->
                        note = try { ContentOps.addAttachments(f, out, pick); tr("Saved ${out.name}", "Сохранено: ${out.name}") } catch (e: Throwable) { tr("The PDF could not be saved.", "Не удалось сохранить PDF.") }
                    }
                }) { Text(tr("Add files", "Добавить файлы")) }
            }
        }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}
