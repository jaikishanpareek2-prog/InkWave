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
    private val inputs = java.util.Collections.synchronizedSet(HashSet<String>())

    private fun key(f: File): String = try { f.canonicalPath.lowercase() } catch (e: Exception) { f.absolutePath.lowercase() }

    private fun remember(l: List<File>): List<File> { l.forEach { inputs.add(key(it)) }; return l }

    fun isInput(f: File): Boolean = key(f) in inputs

    fun pick(title: String, multi: Boolean): List<File> {
        val d = FileDialog(null as Frame?, title, FileDialog.LOAD)
        d.isMultipleMode = multi
        d.setFilenameFilter { _, n -> n.lowercase().endsWith(".pdf") }
        d.isVisible = true
        return remember(d.files?.toList() ?: emptyList())
    }

    fun pickAny(title: String): List<File> {
        val d = FileDialog(null as Frame?, title, FileDialog.LOAD)
        d.isMultipleMode = true
        d.isVisible = true
        return remember(d.files?.toList() ?: emptyList())
    }

    /** Asks for a save place. A file that was picked as input is never offered as output. */
    fun saveAs(title: String, name: String): File? {
        var suggestion = name
        while (true) {
            val d = FileDialog(null as Frame?, title, FileDialog.SAVE)
            d.file = suggestion
            d.isVisible = true
            val n = d.file ?: return null
            val out = File(d.directory, n)
            if (!isInput(out)) return out
            javax.swing.JOptionPane.showMessageDialog(
                null,
                tr("That is one of the files you are working on. Choose a new name so the original stays safe.", "Это один из ваших исходных файлов. Выберите новое имя, чтобы оригинал остался целым."),
            )
            suggestion = out.nameWithoutExtension + "-new." + out.extension
        }
    }

    /**
     * Writes into a temporary file next to [out] and moves it into place only when [work] succeeded
     * and [keep] accepts the result, so a failure never leaves a broken or half written file.
     */
    fun <T> writeSafely(out: File, keep: (T) -> Boolean = { true }, work: (File) -> T): T {
        val dir = out.absoluteFile.parentFile
        val tmp = java.nio.file.Files.createTempFile(dir.toPath(), "inkwave-", ".part").toFile()
        try {
            val r = work(tmp)
            if (!keep(r)) return r
            java.nio.file.Files.move(tmp.toPath(), out.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            return r
        } finally {
            tmp.delete()
        }
    }
}

/** Runs [block] on a daemon thread so the window never freezes. Errors must be handled inside. */
internal fun bg(block: () -> Unit) {
    Thread {
        try { block() } catch (t: Throwable) { }
    }.also { it.isDaemon = true }.start()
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
    var busy by remember { mutableStateOf(false) }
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
            if (busy) return@Button
            if (files.size < 2) note = tr("Add at least two PDFs.", "Добавьте минимум два PDF.")
            else {
                val out = Files.saveAs(tr("Save merged PDF", "Сохранить объединённый PDF"), "merged.pdf")
                if (out != null) {
                    val list = files.toList()
                    busy = true
                    note = tr("Working…", "Работаю…")
                    bg {
                        note = try {
                            val pages = Files.writeSafely(out) { tmp -> PdfOps.merge(list, tmp); PdfOps.pageCount(tmp) }
                            tr("Saved $pages pages to ${out.name}", "Сохранено страниц: $pages в ${out.name}")
                        } catch (e: Throwable) {
                            tr("The PDFs could not be merged. A file may be damaged or locked.", "Не удалось объединить. Файл повреждён или закрыт паролем.")
                        }
                        busy = false
                    }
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
    var busy by remember { mutableStateOf(false) }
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
            if (busy) return@Button
            if (f == null) note = tr("Choose a PDF first.", "Сначала выберите PDF.")
            else {
                val num = n.toIntOrNull() ?: 0
                if (!byBookmarks && num < 1) note = tr("Type a number bigger than zero.", "Введите число больше нуля.")
                else {
                    val base = f.nameWithoutExtension
                    val out = Files.saveAs(tr("Save zip", "Сохранить zip"), "$base-split.zip")
                    if (out != null) {
                        busy = true
                        note = tr("Working…", "Работаю…")
                        bg {
                            note = try {
                                val made = Files.writeSafely(out, keep = { it > 0 }) { tmp ->
                                    PdfOps.splitToZip(f, tmp, base, if (byBookmarks) null else num, byBookmarks)
                                }
                                if (made == 0) tr("Nothing to cut with these settings.", "С такими настройками резать нечего.")
                                else tr("$made files saved in ${out.name}", "Файлов в ${out.name}: $made")
                            } catch (e: Throwable) {
                                tr("The PDF could not be split.", "Не удалось разделить PDF.")
                            }
                            busy = false
                        }
                    }
                }
            }
        }) { Text(tr("Split and save zip", "Разделить и сохранить zip")) }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(1.dp))
    }
}
