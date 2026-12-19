package com.inkwave.desktop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.pdfbox.Loader
import org.apache.pdfbox.rendering.PDFRenderer
import java.io.File

private class PageItem(val src: Int, val rot: Int)

/**
 * One page editor for Split (keep chosen pages), Rotate, Reorder and Delete pages.
 * mode: 1 keep chosen pages, 2 rotate, 3 reorder, 15 delete.
 */
@Composable
fun PageEditorScreen(mode: Int, title: String, back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    val items = remember { mutableStateListOf<PageItem>() }
    val picked = remember { mutableStateListOf<Int>() }
    val thumbs = remember { mutableStateMapOf<Int, ImageBitmap>() }
    var note by remember { mutableStateOf("") }

    LaunchedEffect(file) {
        val f = file ?: return@LaunchedEffect
        thumbs.clear()
        withContext(Dispatchers.IO) {
            try {
                Loader.loadPDF(f).use { d ->
                    val r = PDFRenderer(d)
                    for (i in 0 until d.numberOfPages) {
                        val img = r.renderImage(i, 0.35f)
                        withContext(Dispatchers.Main) { thumbs[i] = img.toComposeImageBitmap() }
                    }
                }
            } catch (e: Exception) {
                // pages that cannot be drawn simply stay grey
            }
        }
    }

    fun load(f: File) {
        try {
            val n = PdfOps.pageCount(f)
            items.clear(); picked.clear()
            for (i in 0 until n) items.add(PageItem(i, 0))
            file = f
            note = ""
        } catch (e: Exception) {
            note = tr("This PDF could not be opened. It may have a password.", "Не удалось открыть PDF. Возможно, он закрыт паролем.")
        }
    }

    fun targets(): List<Int> = if (picked.isEmpty()) items.indices.toList() else picked.sorted()

    Page(title, back) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button({ Files.pick(tr("Choose a PDF", "Выберите PDF"), false).firstOrNull()?.let { load(it) } }) { Text(tr("Choose PDF", "Выбрать PDF")) }
            if (file != null) {
                Text(tr("${items.size} pages, ${picked.size} chosen", "Страниц: ${items.size}, выбрано: ${picked.size}"))
                OutlinedButton({ picked.clear(); picked.addAll(items.indices) }) { Text(tr("Choose all", "Выбрать все")) }
                OutlinedButton({ picked.clear() }) { Text(tr("Clear", "Снять выбор")) }
            }
        }
        if (file != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (mode == 2 || mode == 3) {
                    OutlinedButton({ for (i in targets()) items[i] = PageItem(items[i].src, (items[i].rot + 270) % 360) }) { Text(tr("Turn left", "Влево")) }
                    OutlinedButton({ for (i in targets()) items[i] = PageItem(items[i].src, (items[i].rot + 90) % 360) }) { Text(tr("Turn right", "Вправо")) }
                }
                if (mode == 3) {
                    OutlinedButton({
                        val s = picked.sorted()
                        if (s.isNotEmpty() && s.first() > 0) {
                            for (i in s) { val x = items.removeAt(i); items.add(i - 1, x) }
                            val m = s.map { it - 1 }; picked.clear(); picked.addAll(m)
                        }
                    }) { Text(tr("Move earlier", "Раньше")) }
                    OutlinedButton({
                        val s = picked.sorted().reversed()
                        if (s.isNotEmpty() && s.first() < items.size - 1) {
                            for (i in s) { val x = items.removeAt(i); items.add(i + 1, x) }
                            val m = s.map { it + 1 }; picked.clear(); picked.addAll(m)
                        }
                    }) { Text(tr("Move later", "Позже")) }
                }
                if (mode == 3 || mode == 15) {
                    OutlinedButton({
                        if (picked.size >= items.size) note = tr("At least one page must stay.", "Должна остаться хотя бы одна страница.")
                        else { for (i in picked.sorted().reversed()) items.removeAt(i); picked.clear(); note = "" }
                    }) { Text(tr("Delete chosen", "Удалить выбранные")) }
                }
                if (mode == 1) {
                    OutlinedButton({
                        if (picked.isEmpty()) note = tr("Choose the pages to keep first.", "Сначала выберите страницы, которые оставить.")
                        else { val keep = picked.sorted().map { items[it] }; items.clear(); items.addAll(keep); picked.clear(); note = "" }
                    }) { Text(tr("Keep only chosen", "Оставить только выбранные")) }
                }
                Button({
                    val f = file
                    if (f != null) {
                        val out = Files.saveAs(tr("Save PDF", "Сохранить PDF"), f.nameWithoutExtension + "-edited.pdf")
                        if (out != null) note = try {
                            PageOps.edit(f, out, items.map { PageOps.Item(it.src, it.rot) })
                            tr("Saved ${items.size} pages to ${out.name}", "Сохранено страниц: ${items.size} в ${out.name}")
                        } catch (e: Exception) {
                            tr("The PDF could not be saved.", "Не удалось сохранить PDF.")
                        }
                    }
                }) { Text(tr("Save PDF", "Сохранить PDF")) }
            }
        }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
        if (file != null) {
            LazyVerticalGrid(GridCells.Adaptive(130.dp), Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(items) { pos, it ->
                    val on = pos in picked
                    val c = MaterialTheme.colorScheme
                    Column(
                        Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) c.primaryContainer else c.surfaceVariant)
                            .border(BorderStroke(if (on) 2.dp else 0.dp, c.primary), RoundedCornerShape(14.dp))
                            .clickable { if (on) picked.remove(pos) else picked.add(pos) }.padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(Modifier.fillMaxWidth().aspectRatio(0.75f).clip(RoundedCornerShape(8.dp)).background(c.background), contentAlignment = Alignment.Center) {
                            val b = thumbs[it.src]
                            if (b != null) Image(b, null, Modifier.fillMaxSize().rotate(it.rot.toFloat()), contentScale = ContentScale.Fit)
                        }
                        Text("${pos + 1}", Modifier.padding(top = 4.dp), color = c.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
