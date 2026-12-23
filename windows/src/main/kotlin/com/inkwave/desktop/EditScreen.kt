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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.inkwave.app.RedactLogic
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

@Composable
fun EditPdfScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var pages by remember { mutableStateOf(0) }
    var page by remember { mutableStateOf(0) }
    var note by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(EditOps.REPLACE) }
    var blocks by remember { mutableStateOf<List<EditOps.Block>>(emptyList()) }
    var sel by remember { mutableStateOf(-1) }
    var text by remember { mutableStateOf("") }
    var size by remember { mutableStateOf("12") }
    var bold by remember { mutableStateOf(false) }
    var photo by remember { mutableStateOf<BufferedImage?>(null) }
    val edits = remember { mutableStateListOf<EditOps.Edit>() }
    fun load(p: Int) { page = p; sel = -1; blocks = try { file?.let { EditOps.blocks(it, p) } ?: emptyList() } catch (e: Exception) { emptyList() } }
    Page(tr("Edit PDF", "Править PDF"), back) {
        Text(tr("Changed or removed text is covered with the page colour, not erased from the file. For secrets use Safe redaction.", "Изменённый или удалённый текст закрывается цветом страницы, но не стирается из файла. Для секретов используйте Безопасное скрытие."))
        Button({
            Files.pick(tr("Choose a PDF", "Выберите PDF"), false).firstOrNull()?.let { f ->
                note = try { pages = PdfOps.pageCount(f); file = f; edits.clear(); load(0); "" } catch (e: Exception) { tr("This PDF could not be opened. It may have a password.", "Не удалось открыть PDF. Возможно, он закрыт паролем.") }
            }
        }) { Text(tr("Choose PDF", "Выбрать PDF")) }
        file?.let { f ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(mode == EditOps.REPLACE, { mode = EditOps.REPLACE }, { Text(tr("Change text", "Изменить текст")) })
                FilterChip(mode == EditOps.ADD, { mode = EditOps.ADD }, { Text(tr("Add text", "Добавить текст")) })
                FilterChip(mode == EditOps.PHOTO, { mode = EditOps.PHOTO }, { Text(tr("Add photo", "Добавить фото")) })
                FilterChip(mode == EditOps.DELETE, { mode = EditOps.DELETE }, { Text(tr("Remove text", "Убрать текст")) })
            }
            when (mode) {
                EditOps.REPLACE -> {
                    Text(tr("Click a line of text on the page, change it below, press Apply.", "Нажмите на строку текста, измените её ниже и нажмите «Применить»."))
                    if (sel >= 0) {
                        OutlinedTextField(text, { text = it.take(300) }, Modifier.width(520.dp), label = { Text(tr("New text", "Новый текст")) }, singleLine = true)
                        Button({
                            val b = blocks.getOrNull(sel)
                            if (b != null) { edits.add(EditOps.Edit(EditOps.REPLACE, page, b.box, text, b.size, b.bold)); sel = -1; note = "" }
                        }) { Text(tr("Apply", "Применить")) }
                    }
                }
                EditOps.ADD -> {
                    Text(tr("Type the text, then drag a box on the page where it goes. The letters fit the box height.", "Введите текст и проведите на странице рамку, куда его поставить. Размер букв берётся по высоте рамки."))
                    OutlinedTextField(text, { text = it.take(300) }, Modifier.width(520.dp), label = { Text(tr("Text", "Текст")) }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically) { Switch(bold, { bold = it }); Text(tr("  Bold", "  Жирный")) }
                }
                EditOps.PHOTO -> {
                    Button({
                        Files.pickAny(tr("Choose a picture", "Выберите картинку")).firstOrNull { it.extension.lowercase() in PicOps.IMAGE_EXT }?.let {
                            photo = try { ImageIO.read(it) } catch (e: Exception) { null }
                            note = if (photo == null) tr("That file is not a picture.", "Этот файл не является картинкой.") else ""
                        }
                    }) { Text(if (photo == null) tr("Choose picture", "Выбрать картинку") else tr("Picture chosen. Change", "Картинка выбрана. Сменить")) }
                    Text(tr("Then drag a box on the page.", "Затем проведите рамку на странице."))
                }
                else -> Text(tr("Click a line of text to remove it.", "Нажмите на строку текста, чтобы убрать её."))
            }
            val tap: ((Float, Float) -> Unit)? = if (mode == EditOps.REPLACE || mode == EditOps.DELETE) { x, y ->
                val i = blocks.indexOfLast { it.box.contains(x, y) }
                if (i >= 0) {
                    if (mode == EditOps.DELETE) edits.add(EditOps.Edit(EditOps.DELETE, page, blocks[i].box))
                    else { sel = i; text = blocks[i].text }
                }
            } else null
            val shown = (if (mode == EditOps.REPLACE || mode == EditOps.DELETE) blocks.map { it.box } else emptyList()) + edits.filter { it.page == page }.map { it.box }
            PagePreview(f, pages, page, { load(it) }, shown, Color(0xFF1565C0), tap) { box ->
                when (mode) {
                    EditOps.ADD -> if (text.isBlank()) note = tr("Type the text first.", "Сначала введите текст.")
                        else { edits.add(EditOps.Edit(EditOps.ADD, page, box, text.trim(), ((box.b - box.t) * 800f).coerceIn(6f, 48f), bold)); note = "" }
                    EditOps.PHOTO -> photo?.let { edits.add(EditOps.Edit(EditOps.PHOTO, page, box, image = it)); note = "" } ?: run { note = tr("Choose a picture first.", "Сначала выберите картинку.") }
                    else -> {}
                }
            }
            if (mode == EditOps.REPLACE && blocks.isEmpty()) Text(tr("No text lines were found on this page (a scan or a turned page).", "Строк текста на этой странице нет (скан или повёрнутая страница)."))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("${edits.size} changes", "Изменений: ${edits.size}"))
                OutlinedButton({ if (edits.isNotEmpty()) edits.removeAt(edits.size - 1) }) { Text(tr("Undo last", "Отменить последнее")) }
                Button({
                    if (edits.isEmpty()) note = tr("Make a change first.", "Сначала сделайте изменение.")
                    else Files.saveAs(tr("Save PDF", "Сохранить PDF"), f.nameWithoutExtension + "-edited.pdf")?.let { out ->
                        note = try { EditOps.apply(f, out, edits.toList()); tr("Saved ${out.name}", "Сохранено: ${out.name}") } catch (e: Exception) { tr("The PDF could not be saved.", "Не удалось сохранить PDF.") }
                    }
                }) { Text(tr("Save PDF", "Сохранить PDF")) }
            }
        }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}
