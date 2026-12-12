package com.inkwave.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentNameDictionary
import com.tom_roush.pdfbox.pdmodel.PDEmbeddedFilesNameTreeNode
import com.tom_roush.pdfbox.pdmodel.common.PDNameTreeNode
import com.tom_roush.pdfbox.pdmodel.common.filespecification.PDComplexFileSpecification
import com.tom_roush.pdfbox.pdmodel.common.filespecification.PDEmbeddedFile
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationFileAttachment
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Attachments: shows the files hidden inside a PDF (many invoices carry one), saves them, and puts files into a PDF.
 * The files are never opened by the app. The original PDF is not changed.
 */
class AttachmentsActivity : ComponentActivity() {
    class Item(val id: Int, val name: String, val size: Long, val page: Int)
    class Add(val uri: Uri, val name: String, val size: Long)

    private var state by mutableStateOf(0) // 0 loading, 1 ready, 3 locked, 4 failed, 5 too big
    private var busy by mutableStateOf<String?>(null)
    private var items by mutableStateOf<List<Item>>(emptyList())
    private var removeIds by mutableStateOf<Set<Int>>(emptySet())
    private var adds by mutableStateOf<List<Add>>(emptyList())
    private var note by mutableStateOf("")
    private var savedUri by mutableStateOf<Uri?>(null)
    private var baseName = "document"
    private var job: JobCancel? = null
    private var temp: File? = null
    private var pendingSave: Item? = null

    private val oneSaver = registerForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { u -> if (u != null) saveOne(u) }
    private val zipSaver = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { u -> if (u != null) saveZip(u) }
    private val pdfSaver = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { u -> if (u != null) savePdf(u) }
    private val addPicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { list -> if (list.isNotEmpty()) addFiles(list) }

    /** One attachment found in the PDF: where it is kept and the file description. */
    private class Found(val name: String, val size: Long, val page: Int, val key: String?, val annotIndex: Int, val spec: PDComplexFileSpecification)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        inkWindow()
        PDFBoxResourceLoader.init(applicationContext)
        val u = intent.data
        if (u == null) state = 4 else {
            baseName = ExtractLogic.safeBase(DocText.displayName(this, u))
            load(u)
        }
        setContent {
            InkWaveTheme(ThemeStore.load(LocalContext.current)) {
                InkSystemBars()
                BackHandler { if (busy != null) job?.cancel() else finish() }
                PageFrame { Screen() }
                val m = busy
                if (m != null) BusyDialog(m) { job?.cancel(); busy = null }
                val su = savedUri
                if (su != null) SavedPdfDialog(this, su) { savedUri = null }
            }
        }
    }

    override fun onDestroy() {
        job?.cancel()
        TempFiles.delete(temp)
        super.onDestroy()
    }

    private fun nameOf(spec: PDComplexFileSpecification, fallback: String): String {
        val n = try { spec.filename } catch (e: Exception) { null }
        return AttachLogic.safeName(if (n.isNullOrBlank()) fallback else n)
    }

    private fun sizeOf(spec: PDComplexFileSpecification): Long = try { (spec.embeddedFile?.size ?: -1).toLong() } catch (e: Exception) { -1L }

    private fun walk(node: PDNameTreeNode<PDComplexFileSpecification>, out: MutableList<Found>) {
        val names = try { node.names } catch (e: Exception) { null }
        if (names != null) for ((k, v) in names) if (v != null) out.add(Found(nameOf(v, k), sizeOf(v), 0, k, -1, v))
        val kids = node.kids
        if (kids != null) for (kid in kids) walk(kid, out)
    }

    /** Every attachment of [doc], document level ones first, then those pinned to pages. Same order every time for the same file. */
    private fun scan(doc: PDDocument): List<Found> {
        val out = ArrayList<Found>()
        val tree = doc.documentCatalog.names?.embeddedFiles
        if (tree != null) walk(tree, out)
        for (p in 0 until doc.numberOfPages) {
            val annots = doc.getPage(p).annotations
            for ((i, a) in annots.withIndex()) {
                if (a is PDAnnotationFileAttachment) {
                    val fs = a.file
                    if (fs is PDComplexFileSpecification) out.add(Found(nameOf(fs, a.attachmentName ?: "attachment"), sizeOf(fs), p + 1, null, i, fs))
                }
            }
        }
        return out
    }

    private fun bytesOf(f: Found): java.io.InputStream? = f.spec.embeddedFile?.createInputStream()

    private fun load(u: Uri) {
        val cancel = JobCancel()
        job = cancel
        busy = tr("Looking inside…", "Смотрю внутри…")
        Thread {
            var st = 1
            var list: List<Item> = emptyList()
            val f = TempFiles.fresh(cacheDir, "att_src", ".pdf")
            try {
                contentResolver.openInputStream(u)?.use { i -> FileOutputStream(f).use { o -> i.copyTo(o) } } ?: throw java.io.IOException("no input")
                if (!MemGuard.pdfFits(f.length(), Runtime.getRuntime().maxMemory())) throw OutOfMemoryError("file too big")
                PDDocument.load(f).use { doc ->
                    list = scan(doc).mapIndexed { i, x -> Item(i, x.name, x.size, x.page) }
                }
            } catch (e: InvalidPasswordException) {
                st = 3
            } catch (e: OutOfMemoryError) {
                st = 5
            } catch (e: Throwable) { Diag.handle(e);
                st = 4
            }
            val stFinal = st
            val listFinal = list
            onUi {
                busy = null
                if (stFinal == 1) { temp = f; items = listFinal; state = 1 } else { TempFiles.delete(f); state = stFinal }
            }
        }.start()
    }

    private fun displayInfo(u: Uri): Pair<String, Long> {
        var name = "file"
        var size = -1L
        try {
            contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.let { name = it }
                    if (!c.isNull(1)) size = c.getLong(1)
                }
            }
        } catch (e: Exception) { Diag.handle(e) }
        return Pair(AttachLogic.safeName(name), size)
    }

    private fun addFiles(list: List<Uri>) {
        val have = adds.toMutableList()
        var total = have.sumOf { maxOf(it.size, 0L) }
        for (u in list) {
            val (n, s) = displayInfo(u)
            total += maxOf(s, 0L)
            have.add(Add(u, n, s))
        }
        val heap = Runtime.getRuntime().maxMemory()
        val base = temp?.length() ?: 0L
        if (total > AttachLogic.MAX_ADD_BYTES || !MemGuard.pdfFits(base + total, heap)) {
            note = tr("These files are too big to add on this phone. Add smaller files or fewer at a time.", "Эти файлы слишком большие, чтобы добавить их на этом телефоне. Добавьте меньше или по одному.")
            return
        }
        note = ""
        adds = have
    }

    private fun saveOne(u: Uri) {
        val item = pendingSave ?: return
        val t = temp ?: return
        run(tr("Saving…", "Сохраняю…")) { cancel ->
            PDDocument.load(t).use { doc ->
                val f = scan(doc).getOrNull(item.id) ?: throw java.io.IOException("gone")
                val input = bytesOf(f) ?: throw java.io.IOException("empty")
                input.use { i -> contentResolver.openOutputStream(u)?.use { o -> i.copyTo(o) } ?: throw java.io.IOException("no output") }
            }
            cancel.check()
            0
        }
    }

    private fun saveZip(u: Uri) {
        val t = temp ?: return
        run(tr("Saving…", "Сохраняю…")) { cancel ->
            PDDocument.load(t).use { doc ->
                val all = scan(doc)
                val used = HashSet<String>()
                val out = TempFiles.fresh(cacheDir, "att_zip", ".zip")
                try {
                    ZipOutputStream(FileOutputStream(out)).use { zip ->
                        for (f in all) {
                            cancel.check()
                            val input = bytesOf(f) ?: continue
                            val name = AttachLogic.uniqueName(f.name, used)
                            used.add(name)
                            zip.putNextEntry(ZipEntry(name))
                            input.use { it.copyTo(zip) }
                            zip.closeEntry()
                        }
                    }
                    contentResolver.openOutputStream(u)?.use { o -> out.inputStream().use { it.copyTo(o) } } ?: throw java.io.IOException("no output")
                } finally {
                    TempFiles.delete(out)
                }
            }
            0
        }
    }

    private fun savePdf(u: Uri) {
        val t = temp ?: return
        val drop = removeIds
        val toAdd = adds
        lastPdfUri = u
        run(tr("Saving…", "Сохраняю…")) { cancel ->
            val out = TempFiles.fresh(cacheDir, "att_out", ".pdf")
            try {
                PDDocument.load(t).use { doc ->
                    val all = scan(doc)
                    // attachments pinned to pages: remove from the page, last first so positions stay right
                    for (p in 0 until doc.numberOfPages) {
                        val gone = all.withIndex().filter { (i, f) -> f.page == p + 1 && i in drop }.map { it.value.annotIndex }.sortedDescending()
                        if (gone.isNotEmpty()) {
                            val page = doc.getPage(p)
                            val annots = page.annotations
                            for (ix in gone) if (ix in annots.indices) annots.removeAt(ix)
                            page.annotations = annots
                        }
                    }
                    // document level attachments: build one flat list of what stays, then what is added
                    val map = LinkedHashMap<String, PDComplexFileSpecification>()
                    for ((i, f) in all.withIndex()) {
                        if (f.page == 0 && i !in drop && f.key != null) map[AttachLogic.uniqueName(f.key, map.keys)] = f.spec
                    }
                    for (a in toAdd) {
                        cancel.check()
                        val name = AttachLogic.uniqueName(a.name, map.keys)
                        val ef = contentResolver.openInputStream(a.uri)?.use { PDEmbeddedFile(doc, it) } ?: throw java.io.IOException("cannot read " + a.name)
                        ef.subtype = AttachLogic.mimeFor(name)
                        val spec = PDComplexFileSpecification()
                        spec.file = name
                        spec.fileUnicode = name
                        spec.embeddedFile = ef
                        spec.embeddedFileUnicode = ef
                        map[name] = spec
                    }
                    val cat = doc.documentCatalog
                    val nd = cat.names ?: PDDocumentNameDictionary(cat).also { cat.names = it }
                    if (map.isEmpty()) {
                        nd.embeddedFiles = null
                    } else {
                        val node = PDEmbeddedFilesNameTreeNode()
                        node.names = map
                        nd.embeddedFiles = node
                    }
                    FileOutputStream(out).use { doc.save(it) }
                }
                contentResolver.openOutputStream(u)?.use { o -> out.inputStream().use { it.copyTo(o) } } ?: throw java.io.IOException("no output")
            } finally {
                TempFiles.delete(out)
            }
            1
        }
    }

    /** Runs [work] on a background thread with the busy window. [work] returns 1 when a new PDF was saved, else 0. */
    private fun run(label: String, work: (JobCancel) -> Int) {
        if (busy != null) return
        val cancel = JobCancel()
        job = cancel
        busy = label
        Thread {
            var result = 0 // 0 ok, 1 pdf saved, 3 failed, 4 memory, -1 cancelled
            try {
                result = work(cancel)
            } catch (e: JobCancelled) {
                result = -1
            } catch (e: OutOfMemoryError) {
                result = 4
            } catch (e: Throwable) { Diag.handle(e);
                result = 3
            }
            val res = result
            onUi {
                busy = null
                if (cancel.cancelled || res == -1) return@onUi
                when (res) {
                    0 -> { note = ""; Toast.makeText(this, tr("Saved", "Сохранено"), Toast.LENGTH_LONG).show() }
                    1 -> { note = ""; savedUriFrom() }
                    4 -> note = tr("This file is too big for the phone memory.", "Этот файл слишком большой для памяти телефона.")
                    else -> note = tr("It could not be saved.", "Не удалось сохранить.")
                }
            }
        }.start()
    }

    private var lastPdfUri: Uri? = null
    private fun savedUriFrom() { savedUri = lastPdfUri }

    private fun toggleRemove(id: Int) { removeIds = if (id in removeIds) removeIds - id else removeIds + id }

    @Composable
    private fun Screen() {
        val c = Ink.colors
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding()) {
            ScTopBar(tr("Attachments", "Вложения")) { if (busy == null) finish() }
            when (state) {
                1 -> Ready()
                3 -> Message(tr("This PDF has a password. Remove it with Unlock first.", "Этот PDF закрыт паролем. Сначала сними пароль через Разблокировать."))
                4 -> Message(tr("This file could not be read.", "Не удалось прочитать этот файл."))
                5 -> Message(tr("This file is too big for the phone memory. Try splitting it into smaller parts first.", "Этот файл слишком большой для памяти телефона. Сначала разделите его на части."))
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
    private fun androidx.compose.foundation.layout.ColumnScope.Ready() {
        val c = Ink.colors
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)) {
            InkText(baseName, size = 15, weight = FontWeight.Bold, color = c.text)
            InkText(
                if (items.isEmpty()) tr("No files are hidden inside this PDF.", "Внутри этого PDF нет вложенных файлов.")
                else tr("${items.size} files inside this PDF.", "Файлов внутри этого PDF: ${items.size}."),
                size = 13, color = c.subtle, modifier = Modifier.padding(top = 4.dp)
            )
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items, key = { it.id }) { it2 ->
                val removing = it2.id in removeIds
                Column(Modifier.fillMaxWidth().background(if (removing) c.primary.copy(alpha = 0.16f) else c.bg, Ink.shapes.chip).padding(12.dp)) {
                    InkText(it2.name, size = 15, weight = FontWeight.Bold, color = c.text)
                    InkText(
                        (if (it2.size >= 0) AttachLogic.sizeText(it2.size) else tr("unknown size", "размер неизвестен")) + " · " +
                            (if (it2.page == 0) tr("whole document", "весь документ") else tr("on page ${it2.page}", "на странице ${it2.page}")),
                        size = 12, color = c.subtle, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScChip(tr("Save", "Сохранить")) { if (busy == null) { pendingSave = it2; oneSaver.launch(it2.name) } }
                        ScChip(if (removing) tr("Will be removed", "Будет убрано") else tr("Remove", "Убрать"), selected = removing) { toggleRemove(it2.id) }
                    }
                }
            }
            if (adds.isNotEmpty()) {
                item { InkText(tr("To be added", "Будет добавлено"), size = 13, weight = FontWeight.Bold, color = c.subtle, modifier = Modifier.padding(top = 8.dp)) }
                items(adds.size) { k ->
                    val a = adds[k]
                    Row(Modifier.fillMaxWidth().background(c.primary.copy(alpha = 0.16f), Ink.shapes.chip).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            InkText(a.name, size = 15, weight = FontWeight.Bold, color = c.text)
                            if (a.size >= 0) InkText(AttachLogic.sizeText(a.size), size = 12, color = c.subtle)
                        }
                        ScChip(tr("Undo", "Отменить")) { adds = adds.filterIndexed { i, _ -> i != k } }
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)) {
            if (note.isNotEmpty()) InkText(note, size = 13, color = c.error, modifier = Modifier.padding(bottom = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScChip(tr("Add files", "Добавить файлы")) { if (busy == null) addPicker.launch(arrayOf("*/*")) }
                if (items.size > 1) ScChip(tr("Save all (zip)", "Сохранить всё (zip)")) { if (busy == null) zipSaver.launch("$baseName-attachments.zip") }
            }
            if (removeIds.isNotEmpty() || adds.isNotEmpty()) {
                InkButton(tr("Save new PDF with these changes", "Сохранить новый PDF с изменениями"), { if (busy == null) pdfSaver.launch("$baseName-files.pdf") }, Modifier.fillMaxWidth().padding(top = 8.dp))
            }
            InkText(tr("InkWave never opens these files. A file inside a PDF can be harmful, so open saved files only if you trust the sender. Your original PDF is not changed.", "InkWave никогда не открывает эти файлы. Файл внутри PDF может быть опасным, открывайте сохранённые файлы, только если доверяете отправителю. Исходный PDF не изменится."), size = 12, color = c.subtle, modifier = Modifier.padding(top = 8.dp))
        }
    }

    companion object {
        fun open(a: Activity, uri: Uri) {
            val i = Intent(a, AttachmentsActivity::class.java)
            i.data = uri
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.startActivity(i)
        }
    }
}
