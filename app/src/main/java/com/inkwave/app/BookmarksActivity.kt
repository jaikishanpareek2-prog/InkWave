package com.inkwave.app

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode
import java.io.File

/**
 * Bookmarks: add, rename, move, nest and delete the bookmarks (table of contents) of a PDF, or let the app suggest them
 * from the big headings. The result is saved as a new file; the original is not changed.
 */
class BookmarksActivity : ComponentActivity() {
    private class Edit(val index: Int, val title: String, val page: Int)

    private var state by mutableStateOf(0) // 0 loading, 1 ready, 3 locked, 4 failed
    private var busy by mutableStateOf<String?>(null)
    private var entries by mutableStateOf<List<BookmarkLogic.Entry>>(emptyList())
    private var sel by mutableStateOf(-1)
    private var dirty by mutableStateOf(false)
    private var edit by mutableStateOf<Edit?>(null)
    private var editBmp by mutableStateOf<Bitmap?>(null)
    private var suggestions by mutableStateOf<List<BookmarkLogic.Entry>?>(null)
    private var picked by mutableStateOf<Set<Int>>(emptySet())
    private var leaveDlg by mutableStateOf(false)
    private var clearDlg by mutableStateOf(false)
    private var savedUri by mutableStateOf<Uri?>(null)
    private var note by mutableStateOf("")
    private var job: JobCancel? = null
    private var src: PageSource? = null
    private var baseName = "document"

    private val saver = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { u ->
        if (u != null) save(u)
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        PDFBoxResourceLoader.init(applicationContext)
        val u = intent.data
        if (u == null) state = 4 else load(u)
        setContent {
            InkWaveTheme(ThemeStore.load(LocalContext.current)) {
                InkSystemBars()
                BackHandler { if (busy != null) job?.cancel() else if (edit != null) edit = null else tryLeave() }
                PageFrame { Screen() }
                val m = busy
                if (m != null) BusyDialog(m) { job?.cancel(); busy = null }
                EditDialog()
                SuggestDialog()
                if (leaveDlg) {
                    ScDialog(
                        title = tr("Leave without saving?", "Выйти без сохранения?"),
                        onDismiss = { leaveDlg = false },
                        confirm = { ScTextBtn(tr("Leave", "Выйти"), { leaveDlg = false; finish() }) },
                        dismiss = { ScTextBtn(tr("Stay", "Остаться"), { leaveDlg = false }) }
                    ) { InkText(tr("Your bookmark changes have not been saved yet.", "Изменения закладок ещё не сохранены."), size = 15, color = Ink.colors.text) }
                }
                if (clearDlg) {
                    ScDialog(
                        title = tr("Remove all bookmarks?", "Убрать все закладки?"),
                        onDismiss = { clearDlg = false },
                        confirm = { ScTextBtn(tr("Remove", "Убрать"), { clearDlg = false; entries = emptyList(); sel = -1; dirty = true }) },
                        dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { clearDlg = false }) }
                    ) { InkText(tr("The list will be empty. Your original file is not changed.", "Список станет пустым. Исходный файл не изменится."), size = 15, color = Ink.colors.text) }
                }
                val su = savedUri
                if (su != null) SavedPdfDialog(this, su) { savedUri = null }
            }
        }
    }

    override fun onDestroy() {
        job?.cancel()
        src?.close()
        super.onDestroy()
    }

    private fun tryLeave() {
        if (dirty) leaveDlg = true else finish()
    }

    private fun load(u: Uri) {
        busy = tr("Opening the PDF…", "Открываю PDF…")
        Thread {
            var st = 1
            var list: List<BookmarkLogic.Entry> = emptyList()
            var ps: PageSource? = null
            try {
                try {
                    contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) baseName = it.getString(0).orEmpty().substringBeforeLast('.').ifBlank { "document" }
                    }
                } catch (e: Exception) {
                }
                val s = PageSource.open(this, u, "bm_src")
                ps = s
                PDDocument.load(s.file).use { doc ->
                    val out = ArrayList<BookmarkLogic.Entry>()
                    val root = doc.documentCatalog.documentOutline
                    if (root != null) walk(doc, root, 0, out)
                    list = BookmarkLogic.normalize(out)
                }
            } catch (e: PageSource.Locked) {
                st = 3
            } catch (e: InvalidPasswordException) {
                st = 3
            } catch (e: Throwable) { Diag.handle(e);
                st = 4
            }
            val fs = ps
            val fl = list
            val fst = st
            runOnUiThread {
                busy = null
                if (fst != 1) fs?.close() else src = fs
                entries = fl
                state = fst
            }
        }.start()
    }

    private fun walk(doc: PDDocument, node: PDOutlineNode, level: Int, out: MutableList<BookmarkLogic.Entry>) {
        var item: PDOutlineItem? = node.firstChild
        while (item != null && out.size < MAX_ENTRIES) {
            val page = try {
                val pg = item.findDestinationPage(doc)
                if (pg != null) doc.pages.indexOf(pg) else -1
            } catch (e: Throwable) { Diag.handle(e);
                -1
            }
            val title = (item.title ?: "").replace(Regex("\\s+"), " ").trim()
            if (title.isNotEmpty()) out.add(BookmarkLogic.Entry(title, maxOf(page, 0), minOf(level, BookmarkLogic.MAX_LEVEL)))
            if (level < BookmarkLogic.MAX_LEVEL) walk(doc, item, level + 1, out)
            item = item.nextSibling
        }
    }

    private fun pageCount(): Int = src?.pageCount ?: 1

    private fun openEdit(e: Edit) {
        edit = e
        loadPreview(e.page)
    }

    private var previewToken = 0

    private fun loadPreview(page: Int) {
        editBmp = null
        val t = ++previewToken
        Thread {
            val bm = src?.render(page.coerceIn(0, pageCount() - 1), 600)
            runOnUiThread { if (t == previewToken) editBmp = bm }
        }.start()
    }

    private fun applyEdit(title: String, page: Int) {
        val e = edit ?: return
        val t = title.trim()
        if (t.isEmpty()) {
            Toast.makeText(this, tr("Type a title", "Введите название"), Toast.LENGTH_SHORT).show()
            return
        }
        if (e.index >= 0) {
            entries = BookmarkLogic.replace(entries, e.index, t, page)
        } else {
            val (l, at) = BookmarkLogic.insertAfter(entries, sel, BookmarkLogic.Entry(t, page, 0))
            entries = l
            sel = at
        }
        dirty = true
        edit = null
    }

    private fun suggest() {
        val s = src ?: return
        if (busy != null) return
        val cancel = JobCancel()
        job = cancel
        busy = tr("Looking for headings…", "Ищу заголовки…")
        Thread {
            var found: List<BookmarkLogic.Entry> = emptyList()
            var failed = false
            try {
                PDDocument.load(s.file).use { doc ->
                    val lines = HeadingScan.lines(doc, cancel) { p, n -> runOnUiThread { if (busy != null) busy = tr("Looking for headings… $p / $n", "Ищу заголовки… $p / $n") } }
                    found = BookmarkLogic.suggest(lines)
                }
            } catch (e: JobCancelled) {
                failed = true
            } catch (e: Throwable) { Diag.handle(e);
                failed = true
            }
            val f = found
            runOnUiThread {
                if (cancel.cancelled) return@runOnUiThread
                busy = null
                if (failed) note = tr("Could not read the headings.", "Не удалось прочитать заголовки.")
                else if (f.isEmpty()) note = tr("No headings found. Scans have no text to read, so add bookmarks by hand.", "Заголовков не найдено. В сканах нет текста, добавьте закладки вручную.")
                else { note = ""; suggestions = f; picked = f.indices.toSet() }
            }
        }.start()
    }

    private fun addSuggestions() {
        val s = suggestions ?: return
        val chosen = s.filterIndexed { i, _ -> i in picked }
        suggestions = null
        if (chosen.isEmpty()) return
        val merged = (entries.mapIndexed { i, e -> Triple(e.page, i, e) } + chosen.mapIndexed { i, e -> Triple(e.page, 100000 + i, e) })
            .sortedWith(compareBy({ it.first }, { it.second })).map { it.third }
        entries = BookmarkLogic.normalize(merged).take(MAX_ENTRIES)
        sel = -1
        dirty = true
    }

    private fun save(u: Uri) {
        val s = src ?: return
        val cancel = JobCancel()
        job = cancel
        busy = tr("Saving…", "Сохраняю…")
        val list = entries
        Thread {
            var ok = false
            val outFile = TempFiles.fresh(cacheDir, "bm_out", ".pdf")
            try {
                PDDocument.load(s.file).use { doc ->
                    val cat = doc.documentCatalog
                    if (list.isEmpty()) {
                        cat.documentOutline = null
                    } else {
                        val outline = PDDocumentOutline()
                        val stack = ArrayList<PDOutlineNode>()
                        stack.add(outline)
                        val n = doc.numberOfPages
                        for (e in list) {
                            val item = PDOutlineItem()
                            item.title = e.title
                            val d = PDPageFitDestination()
                            d.page = doc.getPage(e.page.coerceIn(0, n - 1))
                            item.destination = d
                            while (stack.size > e.level + 1) stack.removeAt(stack.size - 1)
                            stack[stack.size - 1].addLast(item)
                            stack.add(item)
                        }
                        outline.openNode()
                        cat.documentOutline = outline
                        try { cat.pageMode = com.tom_roush.pdfbox.pdmodel.PageMode.USE_OUTLINES } catch (e: Throwable) { Diag.handle(e) }
                    }
                    outFile.outputStream().use { doc.save(it) }
                }
                contentResolver.openOutputStream(u)?.use { o -> outFile.inputStream().use { it.copyTo(o) } } ?: throw java.io.IOException("no output")
                ok = true
            } catch (e: Throwable) { Diag.handle(e);
                ok = false
            } finally {
                TempFiles.delete(outFile)
            }
            runOnUiThread {
                if (cancel.cancelled) return@runOnUiThread
                busy = null
                if (ok) { savedUri = u; dirty = false } else Toast.makeText(this, tr("Could not save the PDF", "Не удалось сохранить PDF"), Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    @Composable
    private fun Screen() {
        val c = Ink.colors
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding().imePadding()) {
            ScTopBar(tr("Bookmarks", "Закладки")) { if (busy == null) tryLeave() }
            when (state) {
                1 -> Editor()
                3 -> Message(tr("This PDF has a password. Remove it with Unlock first.", "Этот PDF закрыт паролем. Сначала сними пароль через Разблокировать."))
                4 -> Message(tr("This file could not be opened.", "Не удалось открыть этот файл."))
                else -> Box(Modifier.weight(1f))
            }
        }
    }

    @Composable
    private fun Message(t: String) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            InkText(t, size = 16, color = Ink.colors.subtle, align = TextAlign.Center)
        }
    }

    @Composable
    private fun androidx.compose.foundation.layout.ColumnScope.Editor() {
        val c = Ink.colors
        if (entries.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                InkText(tr("This PDF has no bookmarks yet. Add one, or let me suggest them from the headings.", "В этом PDF пока нет закладок. Добавьте или предложите их по заголовкам."), size = 15, color = c.subtle, align = TextAlign.Center)
            }
        } else {
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(entries) { i, e ->
                    Row(
                        Modifier.fillMaxWidth().background(if (i == sel) c.primary.copy(alpha = 0.18f) else c.surface2, Ink.shapes.chip)
                            .scTap { sel = if (sel == i) -1 else i }.padding(start = (12 + e.level * 18).dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        InkText(e.title, size = 15, weight = if (e.level == 0) FontWeight.Bold else FontWeight.Normal, color = c.text, maxLines = 2, modifier = Modifier.weight(1f))
                        InkText(tr("p. ${e.page + 1}", "стр. ${e.page + 1}"), size = 12, color = c.subtle)
                    }
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }
        Column(Modifier.fillMaxWidth().heightIn(max = 230.dp).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp)) {
            if (note.isNotEmpty()) InkText(note, size = 13, color = c.text, modifier = Modifier.padding(bottom = 6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScChip(tr("Add", "Добавить")) { openEdit(Edit(-1, "", if (sel in entries.indices) entries[sel].page else 0)) }
                ScChip(tr("Edit", "Изменить")) { if (sel in entries.indices) openEdit(Edit(sel, entries[sel].title, entries[sel].page)) else pickFirst() }
                ScChip(tr("Delete", "Удалить")) { if (sel in entries.indices) { entries = BookmarkLogic.delete(entries, sel); sel = -1; dirty = true } else pickFirst() }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScChip(tr("Up", "Вверх")) { if (sel in entries.indices) { val (l, i) = BookmarkLogic.moveUp(entries, sel); entries = l; sel = i; dirty = true } else pickFirst() }
                ScChip(tr("Down", "Вниз")) { if (sel in entries.indices) { val (l, i) = BookmarkLogic.moveDown(entries, sel); entries = l; sel = i; dirty = true } else pickFirst() }
                ScChip(tr("Indent", "Вложить")) { if (sel in entries.indices) { entries = BookmarkLogic.indent(entries, sel); dirty = true } else pickFirst() }
                ScChip(tr("Outdent", "Вынести")) { if (sel in entries.indices) { entries = BookmarkLogic.outdent(entries, sel); dirty = true } else pickFirst() }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScChip(tr("Suggest from headings", "Предложить по заголовкам")) { suggest() }
                ScChip(tr("Remove all", "Убрать все")) { if (entries.isNotEmpty()) clearDlg = true }
            }
            Spacer(Modifier.height(10.dp))
            InkButton(tr("Save PDF", "Сохранить PDF"), {
                if (busy == null) saver.launch(baseName.replace(Regex("[^A-Za-z0-9А-Яа-яЁё]+"), "_").trim('_').ifBlank { "document" } + "_bookmarks.pdf")
            }, Modifier.fillMaxWidth())
            InkText(tr("Your original file is not changed. The new file opens with the bookmarks panel in viewers that support it.", "Исходный файл не меняется. Новый файл открывается с панелью закладок в программах, которые это умеют."), size = 12, color = c.subtle, modifier = Modifier.padding(top = 6.dp))
        }
    }

    private fun pickFirst() {
        Toast.makeText(this, tr("Tap a bookmark in the list first", "Сначала нажмите на закладку в списке"), Toast.LENGTH_SHORT).show()
    }

    @Composable
    private fun EditDialog() {
        val e = edit ?: return
        val c = Ink.colors
        var title by androidx.compose.runtime.remember(e) { mutableStateOf(e.title) }
        var page by androidx.compose.runtime.remember(e) { androidx.compose.runtime.mutableIntStateOf(e.page.coerceIn(0, pageCount() - 1)) }
        ScDialog(
            title = if (e.index >= 0) tr("Edit bookmark", "Изменить закладку") else tr("New bookmark", "Новая закладка"),
            onDismiss = { edit = null },
            confirm = { ScTextBtn(tr("Save", "Сохранить"), { applyEdit(title, page) }) },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { edit = null }) }
        ) {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ScField(title, { title = it }, tr("Title", "Название"), Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScChip(tr("Back", "Назад")) { if (page > 0) { page--; loadPreview(page) } }
                    InkText(tr("Page ${page + 1} of ${pageCount()}", "Страница ${page + 1} из ${pageCount()}"), size = 14, weight = FontWeight.Bold)
                    ScChip(tr("Next", "Дальше")) { if (page < pageCount() - 1) { page++; loadPreview(page) } }
                }
                val bm = editBmp
                Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                    if (bm == null) InkText(tr("Loading the page…", "Загружаю страницу…"), size = 13, color = c.subtle)
                    else Image(bm.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                }
            }
        }
    }

    @Composable
    private fun SuggestDialog() {
        val s = suggestions ?: return
        val c = Ink.colors
        ScDialog(
            title = tr("Headings found: ${s.size}", "Найдено заголовков: ${s.size}"),
            onDismiss = { suggestions = null },
            confirm = { ScTextBtn(tr("Add selected", "Добавить выбранные"), { addSuggestions() }) },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { suggestions = null }) }
        ) {
            Column {
                InkText(tr("Tap to switch a heading off. Check them, headings can be wrong.", "Нажмите, чтобы убрать заголовок. Проверьте их, заголовки могут быть неверными."), size = 12, color = c.subtle, modifier = Modifier.padding(bottom = 6.dp))
                LazyColumn(Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(s) { i, e ->
                        val on = i in picked
                        Row(
                            Modifier.fillMaxWidth().background(if (on) c.primary.copy(alpha = 0.18f) else c.surface2, Ink.shapes.chip)
                                .scTap { picked = if (on) picked - i else picked + i }.padding(start = (10 + e.level * 16).dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            InkText(e.title, size = 14, color = if (on) c.text else c.subtle, maxLines = 2, modifier = Modifier.weight(1f))
                            InkText(tr("p. ${e.page + 1}", "стр. ${e.page + 1}"), size = 12, color = c.subtle)
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val MAX_ENTRIES = 1000
        fun open(a: Activity, uri: Uri) {
            val i = Intent(a, BookmarksActivity::class.java)
            i.data = uri
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.startActivity(i)
        }
    }
}
