package com.inkwave.app

import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.LruCache
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


sealed class LibDlg {
    class Actions(val si: ScanItem) : LibDlg()
    class Move(val si: ScanItem) : LibDlg()
    class FolderName(val old: String?, val move: ScanItem?) : LibDlg()
    class FolderMenu(val fo: String) : LibDlg()
    class FolderDel(val fo: String) : LibDlg()
    class SearchLang(val si: ScanItem) : LibDlg()
    class Rename(val si: ScanItem) : LibDlg()
    class Delete(val si: ScanItem) : LibDlg()
    object MoveMany : LibDlg()
    object Sort : LibDlg()
    object TagFilter : LibDlg()
    object TagDelete : LibDlg()
    class TagDelConfirm(val tag: String) : LibDlg()
    class Tags(val ids: List<String>) : LibDlg()
    object DeleteMany : LibDlg()
    class TrashItem(val t: TrashedScan) : LibDlg()
    class Tools(val si: ScanItem) : LibDlg()
    class DeleteForever(val t: TrashedScan) : LibDlg()
    object EmptyTrash : LibDlg()
}

class LibraryActivity : ComponentActivity() {
    internal val all = ArrayList<ScanItem>()
    internal val thumbs = LruCache<String, Bitmap>(40)
    internal var saveItem: ScanItem? = null
    internal val favs = HashSet<String>()
    internal val folderOf = HashMap<String, String>()
    internal val folders = ArrayList<String>()
    internal val tagsOf = LinkedHashMap<String, LinkedHashSet<String>>()
    internal var searchOut: File? = null
    internal val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    internal var rev by mutableIntStateOf(0)
    internal var loading by mutableStateOf(true)
    internal var loadGen = 0
    internal var queryRaw by mutableStateOf("")
    internal var showFav by mutableStateOf(false)
    internal var showTrash by mutableStateOf(false)
    internal val trashed = ArrayList<TrashedScan>()
    internal var curFolder by mutableStateOf<String?>(null)
    internal var curTag by mutableStateOf<String?>(null)
    internal var sortMode by mutableIntStateOf(0)
    internal var gridMode by mutableStateOf(false)
    internal var dlg by mutableStateOf<LibDlg?>(null)
    internal var busyMsg by mutableStateOf<String?>(null)
    internal val sel = mutableStateListOf<String>()

    internal fun toast(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val act = this
        try { sortMode = getSharedPreferences("inkwave_lib", MODE_PRIVATE).getInt("sort", 0) } catch (e: Exception) {}
        try { gridMode = getSharedPreferences("inkwave_lib", MODE_PRIVATE).getBoolean("grid", false) } catch (e: Exception) {}
        setContent {
            InkWaveTheme(ThemeStore.load(act)) {
                InkSystemBars()
                Screen()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    internal fun computeShown(textHits: Map<String, String>): List<ScanItem> {
        val q = queryRaw.trim().lowercase()
        val out = ArrayList<ScanItem>()
        for (si in all) {
            if (q.isNotEmpty() && !si.name.lowercase().contains(q) && !textHits.containsKey(si.id)) continue
            if (showFav && !favs.contains(si.id)) continue
            val cf = curFolder
            if (cf != null && folderOf[si.id] != cf) continue
            val ct = curTag
            if (ct != null && tagsOf[si.id]?.contains(ct) != true) continue
            out.add(si)
        }
        val cmp = LibSort.of(sortMode).comparator()
        if (!showFav && curFolder == null) {
            out.sortWith(compareByDescending<ScanItem> { favs.contains(it.id) }.then(cmp))
        } else {
            out.sortWith(cmp)
        }
        return out
    }

    internal fun toggleSel(si: ScanItem) {
        if (sel.contains(si.id)) sel.remove(si.id) else sel.add(si.id)
    }

    internal fun sortLabel(m: Int): String = when (LibSort.of(m)) {
        LibSort.NEWEST -> tr("Newest first", "Сначала новые")
        LibSort.OLDEST -> tr("Oldest first", "Сначала старые")
        LibSort.NAME -> tr("Name A to Z", "Название А–Я")
        LibSort.NAME_DESC -> tr("Name Z to A", "Название Я–А")
        LibSort.PAGES -> tr("Most pages", "Больше страниц")
    }

    internal fun shareMany() {
        try {
            val items = all.filter { sel.contains(it.id) }
            if (items.isEmpty()) return
            val uris = ArrayList<Uri>()
            for (si in items) uris.add(uriOf(si))
            val i = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE)
            i.type = "application/pdf"
            val cd = ClipData.newRawUri("", uris[0])
            for (k in 1 until uris.size) cd.addItem(ClipData.Item(uris[k]))
            i.clipData = cd
            if (uris.size == 1) i.putExtra(Intent.EXTRA_STREAM, uris[0]) else i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(i, tr("Share PDF", "Поделиться PDF")))
        } catch (e: Exception) {
            toast(tr("Could not share", "Не получилось поделиться"))
        }
    }

    internal fun favMany() {
        val ids = sel.toList()
        val allFav = ids.isNotEmpty() && ids.all { favs.contains(it) }
        for (id in ids) {
            if (allFav) favs.remove(id) else favs.add(id)
        }
        sel.clear()
        saveLib()
        rev++
    }



    @Composable
    internal fun SortDlg() {
        ScDialog(
            title = tr("Sort scans", "Сортировка сканов"),
            onDismiss = { dlg = null },
            dismiss = { ScTextBtn(tr("Close", "Закрыть"), { dlg = null }) }
        ) {
            Column {
                for (m in LibSort.values()) {
                    ScChoice(sortLabel(m.code), sortMode == m.code) {
                        sortMode = m.code
                        try { getSharedPreferences("inkwave_lib", MODE_PRIVATE).edit().putInt("sort", m.code).apply() } catch (e: Exception) {}
                        dlg = null
                    }
                }
            }
        }
    }


    @Composable
    internal fun TagDeleteDlg() {
        val list = LibTags.counts(tagsOf)
        ScDialog(
            title = tr("Delete a tag", "Удалить тег"),
            onDismiss = { dlg = null },
            dismiss = { ScTextBtn(tr("Back", "Назад"), { dlg = LibDlg.TagFilter }) }
        ) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                for ((t, n) in list) ScRow("#" + t + "  ·  " + n, danger = true) { dlg = LibDlg.TagDelConfirm(t) }
            }
        }
    }

    @Composable
    internal fun TagDelConfirmDlg(tag: String) {
        ScDialog(
            onDismiss = { dlg = null },
            confirm = {
                ScTextBtn(tr("Delete", "Удалить"), {
                    LibTags.removeEverywhere(tagsOf, tag)
                    if (curTag == tag) curTag = null
                    saveLib()
                    dlg = null
                    rev++
                })
            },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null }) }
        ) {
            InkText(
                tr("Remove #" + tag + " from all scans? The scans stay.", "Убрать #" + tag + " со всех сканов? Сами сканы останутся."),
                size = 15, color = Ink.colors.text
            )
        }
    }


    @Composable
    internal fun MoveManyDlg() {
        ScDialog(
            title = tr("Move to folder", "Переместить в папку"),
            onDismiss = { dlg = null },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null }) }
        ) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ScRow(tr("No folder", "Без папки")) {
                    for (id in sel.toList()) folderOf.remove(id)
                    sel.clear()
                    saveLib()
                    dlg = null
                    rev++
                }
                for (fo in folders.toList()) {
                    ScRow(fo) {
                        for (id in sel.toList()) folderOf[id] = fo
                        sel.clear()
                        saveLib()
                        dlg = null
                        rev++
                    }
                }
                ScRow(tr("New folder...", "Новая папка...")) { dlg = LibDlg.FolderName(null, null) }
            }
        }
    }

    @Composable
    internal fun DeleteManyDlg() {
        val n = sel.size
        ScDialog(
            onDismiss = { dlg = null },
            confirm = {
                ScTextBtn(tr("To Trash", "В корзину"), {
                    var moved = 0
                    for (id in sel.toList()) if (moveToTrash(id)) { moved++; all.removeAll { it.id == id } }
                    sel.clear()
                    saveLib()
                    dlg = null
                    load()
                    toast(tr("Moved to Trash: ", "Перемещено в корзину: ") + moved)
                })
            },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null }) }
        ) {
            InkText(
                tr("Move " + n + " selected to Trash? You can bring them back for " + ScanTrash.KEEP_DAYS + " days.",
                    "Переместить выбранные (" + n + ") в корзину? Их можно вернуть в течение " + ScanTrash.KEEP_DAYS + " дней."),
                size = 15, color = Ink.colors.text
            )
        }
    }



    @Composable
    internal fun MoveDlg(si: ScanItem) {
        ScDialog(
            title = tr("Move to folder", "Переместить в папку"),
            onDismiss = { dlg = null },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null }) }
        ) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ScRow(tr("No folder", "Без папки")) {
                    folderOf.remove(si.id)
                    saveLib()
                    dlg = null
                    rev++
                }
                for (fo in folders.toList()) {
                    ScRow(fo) {
                        folderOf[si.id] = fo
                        saveLib()
                        dlg = null
                        rev++
                    }
                }
                ScRow(tr("New folder...", "Новая папка...")) { dlg = LibDlg.FolderName(null, si) }
            }
        }
    }

    internal fun commitFolder(old: String?, move: ScanItem?, raw: String) {
        val nm = raw.replace("\t", " ").replace("\n", " ").trim()
        if (nm.isNotEmpty()) {
            if (old == null) {
                if (!folders.contains(nm)) folders.add(nm)
                if (move != null) folderOf[move.id] = nm
            } else if (nm != old && !folders.contains(nm)) {
                val k = folders.indexOf(old)
                if (k >= 0) {
                    folders[k] = nm
                    for (e in folderOf.keys.toList()) {
                        if (folderOf[e] == old) folderOf[e] = nm
                    }
                    if (curFolder == old) curFolder = nm
                }
            }
            saveLib()
            rev++
        }
        dlg = null
    }

    @Composable
    internal fun FolderNameDlg(old: String?, move: ScanItem?) {
        var text by remember { mutableStateOf(old ?: "") }
        ScDialog(
            title = if (old == null) tr("New folder", "Новая папка") else tr("Rename folder", "Переименовать папку"),
            onDismiss = { dlg = null },
            confirm = { ScTextBtn("OK", { commitFolder(old, move, text) }) },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null }) }
        ) {
            ScField(text, { text = it }, tr("Folder name", "Название папки"), Modifier.fillMaxWidth(), autoFocus = true)
        }
    }

    @Composable
    internal fun FolderMenuDlg(fo: String) {
        ScDialog(
            title = fo,
            onDismiss = { dlg = null },
            dismiss = { ScTextBtn(tr("Close", "Закрыть"), { dlg = null }) }
        ) {
            Column {
                ScRow(tr("Rename folder", "Переименовать папку")) { dlg = LibDlg.FolderName(fo, null) }
                ScRow(tr("Delete folder", "Удалить папку"), danger = true) { dlg = LibDlg.FolderDel(fo) }
            }
        }
    }

    @Composable
    internal fun FolderDelDlg(fo: String) {
        ScDialog(
            onDismiss = { dlg = null },
            confirm = {
                ScTextBtn(tr("Delete", "Удалить"), {
                    folders.remove(fo)
                    for (e in folderOf.keys.toList()) {
                        if (folderOf[e] == fo) folderOf.remove(e)
                    }
                    if (curFolder == fo) curFolder = null
                    saveLib()
                    dlg = null
                    rev++
                })
            },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null }) }
        ) {
            InkText(tr("Delete this folder? Your scans stay in My scans.", "Удалить папку? Сканы останутся в «Мои сканы»."), size = 15, color = Ink.colors.text)
        }
    }

    @Composable
    internal fun SearchLangDlg(si: ScanItem) {
        ScDialog(
            title = tr("Searchable PDF", "PDF с поиском"),
            onDismiss = { dlg = null },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null }) }
        ) {
            Column {
                ScRow("English") {
                    dlg = null
                    startSearchable(si, "eng")
                }
                ScRow("Русский") {
                    dlg = null
                    startSearchable(si, "rus")
                }
            }
        }
    }

    @Composable
    internal fun RenameDlg(si: ScanItem) {
        var text by remember { mutableStateOf(si.name) }
        ScDialog(
            title = tr("Rename", "Переименовать"),
            onDismiss = { dlg = null },
            confirm = {
                ScTextBtn("OK", {
                    doRename(si, text)
                    dlg = null
                })
            },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null }) }
        ) {
            ScField(text, { text = it }, tr("Rename", "Переименовать"), Modifier.fillMaxWidth(), autoFocus = true)
        }
    }

    @Composable
    internal fun DeleteDlg(si: ScanItem) {
        ScDialog(
            onDismiss = { dlg = null },
            confirm = {
                ScTextBtn(tr("To Trash", "В корзину"), {
                    val ok = moveToTrash(si.id)
                    if (ok) all.removeAll { it.id == si.id }
                    saveLib()
                    dlg = null
                    load()
                    toast(if (ok) tr("Moved to Trash. You can restore it from the Trash tab.", "Перемещено в корзину. Вернуть можно на вкладке «Корзина».") else tr("Could not move to Trash", "Не получилось переместить в корзину"))
                })
            },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null }) }
        ) {
            InkText(
                tr("Move this scan to Trash? You can bring it back for " + ScanTrash.KEEP_DAYS + " days.",
                    "Переместить этот скан в корзину? Его можно вернуть в течение " + ScanTrash.KEEP_DAYS + " дней."),
                size = 15, color = Ink.colors.text
            )
        }
    }

    // Moves a scan to the Trash and forgets its folder and favourite mark here (the Trash remembers them).
    internal fun moveToTrash(id: String): Boolean {
        val ok = ScanTrash.trash(filesDir, id, folderOf[id], favs.contains(id), System.currentTimeMillis())
        if (ok) {
            thumbs.remove(id)
            favs.remove(id)
            folderOf.remove(id)
        }
        return ok
    }

    internal fun restoreFromTrash(t: TrashedScan) {
        if (ScanTrash.restore(filesDir, t.id)) {
            val fo = t.folder
            if (fo != null) {
                if (!folders.contains(fo)) folders.add(fo)
                folderOf[t.id] = fo
            }
            if (t.favorite) favs.add(t.id)
            saveLib()
            toast(tr("Restored", "Восстановлено"))
        } else {
            toast(tr("Could not restore this scan", "Не получилось восстановить скан"))
        }
        load()
    }

    @Composable
    internal fun ColumnScope.TrashList() {
        if (trashed.isEmpty()) {
            Box(
                Modifier.fillMaxWidth().padding(start = 30.dp, end = 30.dp, top = 40.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                InkText(
                    tr("The Trash is empty. Deleted scans wait here for " + ScanTrash.KEEP_DAYS + " days.", "Корзина пуста. Удалённые сканы лежат здесь " + ScanTrash.KEEP_DAYS + " дней."),
                    size = 16,
                    color = Ink.colors.subtle
                )
            }
            return
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 14.dp, top = 6.dp, end = 14.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "trash_head") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    InkText(
                        tr("Scans are removed for good after " + ScanTrash.KEEP_DAYS + " days.", "Сканы удаляются навсегда через " + ScanTrash.KEEP_DAYS + " дней."),
                        Modifier.weight(1f),
                        size = 13,
                        color = Ink.colors.subtle,
                        maxLines = 2
                    )
                    ScTextBtn(tr("Empty Trash", "Очистить"), { dlg = LibDlg.EmptyTrash })
                }
            }
            items(trashed.toList(), key = { "t_" + it.id }) { t -> androidx.compose.foundation.layout.Box(Modifier.expEnter()) { TrashCard(t) } }
        }
    }


    @Composable
    internal fun TrashItemDlg(t: TrashedScan) {
        ScDialog(
            title = t.name,
            onDismiss = { dlg = null },
            dismiss = { ScTextBtn(tr("Close", "Закрыть"), { dlg = null }) }
        ) {
            Column {
                ScRow(tr("Restore", "Восстановить")) {
                    dlg = null
                    restoreFromTrash(t)
                }
                ScRow(tr("Delete for good", "Удалить навсегда"), danger = true) { dlg = LibDlg.DeleteForever(t) }
            }
        }
    }

    @Composable
    internal fun DeleteForeverDlg(t: TrashedScan) {
        ScDialog(
            onDismiss = { dlg = null },
            confirm = {
                ScTextBtn(tr("Delete for good", "Удалить навсегда"), {
                    ScanTrash.deleteForever(filesDir, t.id)
                    dlg = null
                    load()
                })
            },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null }) }
        ) {
            InkText(
                tr("Delete this scan for good? This cannot be undone.", "Удалить этот скан навсегда? Это нельзя отменить."),
                size = 15, color = Ink.colors.text
            )
        }
    }

    @Composable
    internal fun EmptyTrashDlg() {
        ScDialog(
            onDismiss = { dlg = null },
            confirm = {
                ScTextBtn(tr("Empty Trash", "Очистить корзину"), {
                    ScanTrash.empty(filesDir)
                    dlg = null
                    load()
                })
            },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null }) }
        ) {
            InkText(
                tr("Delete everything in the Trash for good? This cannot be undone.", "Удалить всё из корзины навсегда? Это нельзя отменить."),
                size = 15, color = Ink.colors.text
            )
        }
    }

    internal fun thumb(si: ScanItem): Bitmap? {
        val c = thumbs.get(si.id)
        if (c != null) return c
        return try {
            val b = BitmapFactory.decodeFile(File(File(ScanImg.scansDir(this), si.id), "thumb.jpg").absolutePath)
            if (b != null) thumbs.put(si.id, b)
            b
        } catch (e: Throwable) { Diag.handle(e);
            null
        }
    }

    // Reads the library off the main thread; the screen shows a loading state until the first result.

    internal fun uriOf(si: ScanItem): Uri = Uri.parse("content://com.inkwave.app.scans/" + si.id + "/scan.pdf")

    internal fun printPdf(si: ScanItem) {
        try {
            InkWavePrinter.printPdf(this, uriOf(si), si.name)
        } catch (e: Exception) {
            toast(tr("Could not start printing", "Не удалось запустить печать"))
        }
    }

    internal fun openPdf(si: ScanItem) {
        try {
            PdfViewActivity.open(this, uriOf(si))
        } catch (e: Exception) {
            toast(tr("Could not open the PDF", "Не удалось открыть PDF"))
        }
    }

    internal fun openPdfElsewhere(si: ScanItem) {
        try {
            val i = Intent(Intent.ACTION_VIEW)
            i.setDataAndType(uriOf(si), "application/pdf")
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(i)
        } catch (e: Exception) {
            toast(tr("No PDF viewer found", "Нет приложения для PDF"))
        }
    }

    internal fun sharePdf(si: ScanItem) {
        try {
            val u = uriOf(si)
            val i = Intent(Intent.ACTION_SEND)
            i.type = "application/pdf"
            i.putExtra(Intent.EXTRA_STREAM, u)
            i.clipData = ClipData.newRawUri("", u)
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(i, tr("Share PDF", "Поделиться PDF")))
        } catch (e: Exception) {
            toast(tr("Could not share", "Не получилось поделиться"))
        }
    }

    internal fun shareImages(si: ScanItem) {
        try {
            val dir = File(ScanImg.scansDir(this), si.id)
            val uris = ArrayList<Uri>()
            var n = 0
            while (File(dir, "p" + n + ".jpg").exists()) {
                uris.add(Uri.parse("content://com.inkwave.app.scans/" + si.id + "/p" + n + ".jpg"))
                n++
            }
            if (uris.isEmpty()) {
                toast(tr("No pictures found for this scan", "Для этого скана нет картинок"))
                return
            }
            val i = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE)
            i.type = "image/jpeg"
            val cd = ClipData.newRawUri("", uris[0])
            for (k in 1 until uris.size) cd.addItem(ClipData.Item(uris[k]))
            i.clipData = cd
            if (uris.size == 1) {
                i.putExtra(Intent.EXTRA_STREAM, uris[0])
            } else {
                i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            }
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(i, tr("Share pictures", "Поделиться картинками")))
        } catch (e: Exception) {
            toast(tr("Could not share", "Не получилось поделиться"))
        }
    }

    internal fun libFile(): File = File(filesDir, "library.txt")

    internal val loadedIds = HashSet<String>()

    internal fun loadLib() {
        val st = LibraryStore.read(libFile())
        loadedIds.clear(); loadedIds.addAll(st.tags.keys)
        favs.clear()
        tagsOf.clear()
        folderOf.clear()
        folders.clear()
        folders.addAll(st.folders)
        favs.addAll(st.favs)
        folderOf.putAll(st.folderOf)
        for ((k, v) in st.tags) tagsOf[k] = LinkedHashSet(v)
    }

    internal fun saveLib() {
        val st = LibState()
        st.folders.addAll(folders)
        st.favs.addAll(favs)
        st.folderOf.putAll(folderOf)
        for ((k, v) in tagsOf) st.tags[k] = LinkedHashSet(v)
        // one writer at a time, and fold in tags another writer (Smart scan) added since this screen loaded
        val ok = synchronized(LibraryStore) {
            val disk = try { LibraryStore.read(libFile()) } catch (e: Throwable) { null }
            if (disk != null) for ((k, v) in disk.tags) if (!tagsOf.containsKey(k) && !loadedIds.contains(k) && !st.tags.containsKey(k)) st.tags[k] = LinkedHashSet(v)
            LibraryStore.write(libFile(), st)
        }
        if (!ok) {
            toast(tr("Could not save your folders, tags and favourites", "Не удалось сохранить папки, теги и избранное"))
        }
    }

    internal fun toggleFav(si: ScanItem) {
        if (favs.contains(si.id)) {
            favs.remove(si.id)
        } else {
            favs.add(si.id)
        }
        saveLib()
        rev++
    }

    internal fun saveCopy(si: ScanItem) {
        saveItem = si
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "application/pdf"
        i.putExtra(Intent.EXTRA_TITLE, si.name.replace(Regex("[^\\p{L}\\p{N} _.-]"), "_") + ".pdf")
        startActivityForResult(i, 51)
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req == 52 && res == RESULT_OK && data != null) {
            val su = data.data
            val sf = searchOut
            if (su != null && sf != null) saveSearchTo(su, sf)
            return
        }
        if (req == 51 && res == RESULT_OK && data != null) {
            val u = data.data
            val si = saveItem
            if (u != null && si != null) {
                Thread {
                    var ok = true
                    try {
                        val src = File(File(ScanImg.scansDir(this), si.id), "scan.pdf")
                        val o = contentResolver.openOutputStream(u)
                        if (o == null) ok = false else o.use { out -> FileInputStream(src).use { i -> i.copyTo(out) } }
                    } catch (e: Exception) {
                        ok = false
                    }
                    runOnUiThread {
                        toast(if (ok) tr("Saved", "Сохранено") else tr("Could not save", "Не получилось сохранить"))
                    }
                }.start()
            }
        }
    }

    // Cancel for the searchable PDF run.
    @Volatile internal var job: JobCancel? = null
    internal var cancelAction by mutableStateOf<(() -> Unit)?>(null)

    internal fun cancelJob() {
        job?.cancel()
        job = null
        cancelAction = null
        busyMsg = null
        TempFiles.delete(searchOut)
        searchOut = null
        toast(tr("Cancelled", "Отменено"))
    }


    internal fun saveSearchTo(u: Uri, src: File) {
        Thread {
            var ok = true
            try {
                val o = contentResolver.openOutputStream(u)
                if (o == null) ok = false else o.use { out -> FileInputStream(src).use { i -> i.copyTo(out) } }
            } catch (e: Exception) {
                ok = false
            }
            runOnUiThread {
                TempFiles.delete(src)
                if (searchOut == src) searchOut = null
                toast(if (ok) tr("Saved", "Сохранено") else tr("Could not save", "Не получилось сохранить"))
            }
        }.start()
    }

    internal fun doRename(si: ScanItem, raw: String) {
        val n = raw.trim().replace("\n", " ")
        if (n.isNotEmpty()) {
            try {
                val meta = File(File(ScanImg.scansDir(this), si.id), "meta.txt")
                meta.writeText(n + "\n" + si.created + "\n" + si.pages + "\n")
                si.name = n
                rev++
            } catch (e: Exception) {
                toast(tr("Could not rename", "Не получилось переименовать"))
            }
        }
    }
}
