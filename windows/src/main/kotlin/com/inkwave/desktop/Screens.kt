package com.inkwave.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/** Plain Windows file dialogs. */
object Files {
    fun pick(title: String, multi: Boolean): List<File> {
        val d = FileDialog(null as Frame?, title, FileDialog.LOAD)
        d.isMultipleMode = multi
        d.setFilenameFilter { _, n -> n.lowercase().endsWith(".pdf") }
        d.isVisible = true
        return d.files?.toList() ?: emptyList()
    }

    fun pickAny(title: String): List<File> {
        val d = FileDialog(null as Frame?, title, FileDialog.LOAD)
        d.isMultipleMode = true
        d.isVisible = true
        return d.files?.toList() ?: emptyList()
    }

    fun saveAs(title: String, name: String): File? {
        val d = FileDialog(null as Frame?, title, FileDialog.SAVE)
        d.file = name
        d.isVisible = true
        val n = d.file ?: return null
        return File(d.directory, n)
    }
}

@Composable
internal fun Page(title: String, back: () -> Unit, body: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(back) { Text(tr("Back", "Назад")) }
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        body()
    }
}

@Composable
fun MergeScreen(back: () -> Unit) {
    val files = remember { mutableStateListOf<File>() }
    var note by remember { mutableStateOf("") }
    Page(tr("Merge", "Объединить"), back) {
        Button({ files.addAll(Files.pick(tr("Choose PDFs", "Выберите PDF"), true)); note = "" }) { Text(tr("Add PDFs", "Добавить PDF")) }
        for ((i, f) in files.withIndex()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}. ${f.name}", Modifier.weight(1f))
                TextButton({ if (i > 0) { val x = files.removeAt(i); files.add(i - 1, x) } }) { Text("↑") }
                TextButton({ if (i < files.size - 1) { val x = files.removeAt(i); files.add(i + 1, x) } }) { Text("↓") }
                TextButton({ files.removeAt(i) }) { Text("✕") }
            }
        }
        Button({
            if (files.size < 2) note = tr("Add at least two PDFs.", "Добавьте минимум два PDF.")
            else {
                val out = Files.saveAs(tr("Save merged PDF", "Сохранить объединённый PDF"), "merged.pdf")
                if (out != null) note = try {
                    PdfOps.merge(files.toList(), out)
                    tr("Saved ${PdfOps.pageCount(out)} pages to ${out.name}", "Сохранено страниц: ${PdfOps.pageCount(out)} в ${out.name}")
                } catch (e: Exception) {
                    tr("The PDFs could not be merged. A file may be damaged or locked.", "Не удалось объединить. Файл повреждён или закрыт паролем.")
                }
            }
        }) { Text(tr("Merge and save", "Объединить и сохранить")) }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun SplitScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var byBookmarks by remember { mutableStateOf(false) }
    var n by remember { mutableStateOf("10") }
    var note by remember { mutableStateOf("") }
    Page(tr("Smart Split", "Умное разделение"), back) {
        Button({ Files.pick(tr("Choose a PDF", "Выберите PDF"), false).firstOrNull()?.let { file = it; note = "" } }) { Text(tr("Choose PDF", "Выбрать PDF")) }
        file?.let { Text(it.name) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!byBookmarks, { byBookmarks = false }, { Text(tr("Every N pages", "Каждые N страниц")) })
            FilterChip(byBookmarks, { byBookmarks = true }, { Text(tr("By bookmarks", "По закладкам")) })
        }
        if (!byBookmarks) OutlinedTextField(n, { n = it.filter { c -> c.isDigit() }.take(5) }, label = { Text(tr("Pages per part", "Страниц в части")) })
        Button({
            val f = file
            if (f == null) note = tr("Choose a PDF first.", "Сначала выберите PDF.")
            else {
                val num = n.toIntOrNull() ?: 0
                if (!byBookmarks && num < 1) note = tr("Type a number bigger than zero.", "Введите число больше нуля.")
                else {
                    val base = f.nameWithoutExtension
                    val out = Files.saveAs(tr("Save zip", "Сохранить zip"), "$base-split.zip")
                    if (out != null) note = try {
                        val made = PdfOps.splitToZip(f, out, base, if (byBookmarks) null else num, byBookmarks)
                        if (made == 0) {
                            out.delete()
                            tr("Nothing to cut with these settings.", "С такими настройками резать нечего.")
                        } else tr("$made files saved in ${out.name}", "Файлов в ${out.name}: $made")
                    } catch (e: Exception) {
                        tr("The PDF could not be split.", "Не удалось разделить PDF.")
                    }
                }
            }
        }) { Text(tr("Split and save zip", "Разделить и сохранить zip")) }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(1.dp))
    }
}
