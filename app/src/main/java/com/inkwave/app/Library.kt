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
import androidx.compose.material3.CircularProgressIndicator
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

class ScanItem(val id: String, var name: String, val created: Long, val pages: Int)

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
    object DeleteMany : LibDlg()
}

class LibraryActivity : ComponentActivity() {
    private val all = ArrayList<ScanItem>()
    private val thumbs = LruCache<String, Bitmap>(40)
    private var saveItem: ScanItem? = null
    private val favs = HashSet<String>()
    private val folderOf = HashMap<String, String>()
    private val folders = ArrayList<String>()
    private var searchOut: File? = null
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    private var rev by mutableIntStateOf(0)
    private var queryRaw by mutableStateOf("")
    private var showFav by mutableStateOf(false)
    private var curFolder by mutableStateOf<String?>(null)
    private var dlg by mutableStateOf<LibDlg?>(null)
    private var busyMsg by mutableStateOf<String?>(null)
    private val sel = mutableStateListOf<String>()

    private fun toast(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val act = this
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

    private fun computeShown(): List<ScanItem> {
        val q = queryRaw.trim().lowercase()
        val out = ArrayList<ScanItem>()
        for (si in all) {
            if (q.isNotEmpty() && !si.name.lowercase().contains(q)) continue
            if (showFav && !favs.contains(si.id)) continue
            val cf = curFolder
            if (cf != null && folderOf[si.id] != cf) continue
            out.add(si)
        }
        if (!showFav && curFolder == null) {
            out.sortWith(compareByDescending<ScanItem> { favs.contains(it.id) }.thenByDescending { it.created })
        }
        return out
    }

    private fun toggleSel(si: ScanItem) {
        if (sel.contains(si.id)) sel.remove(si.id) else sel.add(si.id)
    }

    private fun favMany() {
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
    private fun Screen() {
        val rv = rev
        val shown = remember(rv, queryRaw, showFav, curFolder) { computeShown() }
        BackHandler(enabled = sel.isNotEmpty()) { sel.clear() }
        Box(
            Modifier
                .fillMaxSize()
                .background(Ink.colors.bg)
                .systemBarsPadding()
        ) {
            Column(Modifier.fillMaxSize()) {
                ExTitle(tr("My scans", "Мои сканы"), all.size.toString()) { finish() }
                ExSearch(
                    queryRaw,
                    { queryRaw = it },
                    tr("Search scans", "Поиск по сканам"),
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 8.dp)
                )
                LazyRow(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "chip_all") {
                        ExToggle(tr("All", "Все"), selected = !showFav && curFolder == null) {
                            showFav = false
                            curFolder = null
                        }
                    }
                    item(key = "chip_fav") {
                        ExToggle("★ " + tr("Favorites", "Избранное"), selected = showFav) {
                            showFav = true
                            curFolder = null
                        }
                    }
                    items(folders.toList(), key = { "f_" + it }) { fo ->
                        ExToggle(
                            fo,
                            selected = !showFav && curFolder == fo,
                            leading = IconKind.FOLDER,
                            onLong = { dlg = LibDlg.FolderMenu(fo) }
                        ) {
                            showFav = false
                            curFolder = fo
                        }
                    }
                    item(key = "chip_new") {
                        ExToggle("+ " + tr("Folder", "Папка"), selected = false) { dlg = LibDlg.FolderName(null, null) }
                    }
                }
                if (all.isEmpty() || shown.isEmpty()) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 30.dp, end = 30.dp, top = 40.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        InkText(
                            if (all.isEmpty()) tr("No scans yet. Tap Scan documents on the home screen", "Сканов пока нет. Нажми «Сканировать» на главном экране")
                            else tr("Nothing here yet. Move scans here from the row menu", "Здесь пока пусто. Перенеси сюда сканы через меню строки"),
                            size = 16,
                            color = Ink.colors.subtle
                        )
                    }
                } else {
                    LazyColumn(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(start = 14.dp, top = 6.dp, end = 14.dp, bottom = if (sel.isEmpty()) 28.dp else 112.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(shown, key = { it.id }) { si ->
                            ScanCard(si, si.name, favs.contains(si.id), folderOf[si.id])
                        }
                    }
                }
            }
            if (sel.isNotEmpty()) {
                ExFloatingPill(
                    sel.size,
                    listOf(
                        "★" to { favMany() },
                        tr("Folder", "Папка") to { dlg = LibDlg.MoveMany },
                        tr("Delete", "Удалить") to { dlg = LibDlg.DeleteMany }
                    ),
                    { sel.clear() },
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 18.dp)
                )
            }
        }
        Dialogs()
    }

    @Composable
    private fun ScanCard(si: ScanItem, name: String, fav: Boolean, folder: String?) {
        val tb by produceState<Bitmap?>(thumbs.get(si.id), si.id) {
            value = withContext(Dispatchers.IO) { thumb(si) }
        }
        val isSel = sel.contains(si.id)
        val meta = dateFmt.format(Date(si.created)) + "  ·  " + si.pages + tr(" pages", " стр.") + (if (folder != null) "  ·  " + folder else "")
        Row(
            Modifier
                .fillMaxWidth()
                .scTap(onLong = { toggleSel(si) }) {
                    if (sel.isNotEmpty()) toggleSel(si) else dlg = LibDlg.Actions(si)
                }
                .clip(Ink.shapes.card)
                .background(if (isSel) Ink.colors.primaryContainer else Ink.colors.surface2)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(76.dp, 104.dp)
                    .clip(Ink.shapes.medium)
                    .background(Ink.colors.bg)
            ) {
                val bmp = tb
                if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                if (isSel) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Ink.colors.primary),
                        contentAlignment = Alignment.Center
                    ) { InkText("✓", size = 15, weight = FontWeight.Bold, color = Ink.colors.onPrimary) }
                }
            }
            Column(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp)
            ) {
                InkText((if (fav) "★ " else "") + name, size = 17, weight = FontWeight.Bold, color = Ink.colors.text, maxLines = 2)
                Spacer(Modifier.height(4.dp))
                InkText(meta, size = 13, color = Ink.colors.subtle, maxLines = 2)
            }
            if (sel.isEmpty()) {
                ScRound(size = 46, tone = Ink.colors.bg, onClick = { printPdf(si) }) {
                    InkIcon(IconKind.PRINTER, Ink.colors.text, Modifier.size(20.dp))
                }
                Spacer(Modifier.width(4.dp))
                Box(
                    Modifier
                        .size(40.dp)
                        .scTap { dlg = LibDlg.Actions(si) },
                    contentAlignment = Alignment.Center
                ) { InkText("⋮", size = 22, color = Ink.colors.text) }
            }
        }
    }

    @Composable
    private fun MoveManyDlg() {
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
                ScRow(tr("+ New folder...", "+ Новая папка...")) { dlg = LibDlg.FolderName(null, null) }
            }
        }
    }

    @Composable
    private fun DeleteManyDlg() {
        val n = sel.size
        ScDialog(
            onDismiss = { dlg = null },
            confirm = {
                ScTextBtn(tr("Delete", "Удалить"), {
                    for (id in sel.toList()) {
                        File(ScanImg.scansDir(this@LibraryActivity), id).deleteRecursively()
                        thumbs.remove(id)
                        favs.remove(id)
                        folderOf.remove(id)
                    }
                    sel.clear()
                    saveLib()
                    dlg = null
                    load()
                })
            },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null }) }
        ) {
            InkText(tr("Delete ", "Удалить ") + n + tr(" scans?", " сканов?"), size = 15, color = Ink.colors.text)
        }
    }

    @Composable
    private fun Dialogs() {
        when (val d = dlg) {
            is LibDlg.Actions -> ActionsDlg(d.si)
            is LibDlg.Move -> MoveDlg(d.si)
            is LibDlg.FolderName -> FolderNameDlg(d.old, d.move)
            is LibDlg.FolderMenu -> FolderMenuDlg(d.fo)
            is LibDlg.FolderDel -> FolderDelDlg(d.fo)
            is LibDlg.SearchLang -> SearchLangDlg(d.si)
            is LibDlg.Rename -> RenameDlg(d.si)
            is LibDlg.Delete -> DeleteDlg(d.si)
            is LibDlg.MoveMany -> MoveManyDlg()
            is LibDlg.DeleteMany -> DeleteManyDlg()
            null -> {
            }
        }
        val bm = busyMsg
        if (bm != null) {
            ScDialog(onDismiss = {}, cancelable = false) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ExWaveBar(Modifier.size(width = 72.dp, height = 20.dp))
                    InkText(bm, Modifier.padding(start = 16.dp), size = 15, color = Ink.colors.text)
                }
            }
        }
    }

    @Composable
    private fun ActionsDlg(si: ScanItem) {
        val favLabel = if (favs.contains(si.id)) tr("Remove from favorites", "Убрать из избранного") else tr("Add to favorites ★", "В избранное ★")
        val delLabel = tr("Delete", "Удалить")
        val rows: List<Pair<String, () -> Unit>> = listOf(
            tr("Open", "Открыть") to { openPdf(si) },
            tr("Print", "Печать") to { printPdf(si) },
            tr("Share PDF", "Поделиться PDF") to { sharePdf(si) },
            tr("Share as pictures", "Поделиться картинками") to { shareImages(si) },
            favLabel to { toggleFav(si) },
            tr("Move to folder...", "В папку...") to { dlg = LibDlg.Move(si) },
            tr("Save a copy...", "Сохранить копию...") to { saveCopy(si) },
            tr("Searchable PDF...", "PDF с поиском...") to { dlg = LibDlg.SearchLang(si) },
            tr("Rename", "Переименовать") to { dlg = LibDlg.Rename(si) },
            delLabel to { dlg = LibDlg.Delete(si) }
        )
        ScDialog(
            title = si.name,
            onDismiss = { dlg = null },
            dismiss = { ScTextBtn(tr("Close", "Закрыть"), { dlg = null }) }
        ) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                for (r in rows) {
                    ScRow(r.first, danger = r.first == delLabel) {
                        dlg = null
                        r.second()
                    }
                }
            }
        }
    }

    @Composable
    private fun MoveDlg(si: ScanItem) {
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
                ScRow(tr("+ New folder...", "+ Новая папка...")) { dlg = LibDlg.FolderName(null, si) }
            }
        }
    }

    private fun commitFolder(old: String?, move: ScanItem?, raw: String) {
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
    private fun FolderNameDlg(old: String?, move: ScanItem?) {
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
    private fun FolderMenuDlg(fo: String) {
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
    private fun FolderDelDlg(fo: String) {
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
    private fun SearchLangDlg(si: ScanItem) {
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
    private fun RenameDlg(si: ScanItem) {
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
    private fun DeleteDlg(si: ScanItem) {
        ScDialog(
            onDismiss = { dlg = null },
            confirm = {
                ScTextBtn(tr("Delete", "Удалить"), {
                    File(ScanImg.scansDir(this@LibraryActivity), si.id).deleteRecursively()
                    thumbs.remove(si.id)
                    favs.remove(si.id)
                    folderOf.remove(si.id)
                    saveLib()
                    dlg = null
                    load()
                })
            },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null }) }
        ) {
            InkText(tr("Delete this scan?", "Удалить этот скан?"), size = 15, color = Ink.colors.text)
        }
    }

    private fun thumb(si: ScanItem): Bitmap? {
        val c = thumbs.get(si.id)
        if (c != null) return c
        return try {
            val b = BitmapFactory.decodeFile(File(File(ScanImg.scansDir(this), si.id), "thumb.jpg").absolutePath)
            if (b != null) thumbs.put(si.id, b)
            b
        } catch (e: Throwable) {
            null
        }
    }

    private fun load() {
        loadLib()
        all.clear()
        val dirs = ScanImg.scansDir(this).listFiles()
        if (dirs != null) {
            for (dd in dirs) {
                try {
                    val meta = File(dd, "meta.txt")
                    if (dd.isDirectory && meta.exists()) {
                        val ls = meta.readLines()
                        val name = if (ls.isNotEmpty() && ls[0].isNotBlank()) ls[0] else dd.name
                        val created = if (ls.size > 1) (ls[1].trim().toLongOrNull() ?: 0L) else 0L
                        val pages = if (ls.size > 2) (ls[2].trim().toIntOrNull() ?: 1) else 1
                        all.add(ScanItem(dd.name, name, created, pages))
                    }
                } catch (e: Exception) {
                }
            }
        }
        all.sortByDescending { it.created }
        val cf0 = curFolder
        if (cf0 != null && !folders.contains(cf0)) curFolder = null
        rev++
    }

    private fun uriOf(si: ScanItem): Uri = Uri.parse("content://com.inkwave.app.scans/" + si.id + "/scan.pdf")

    private fun printPdf(si: ScanItem) {
        try {
            InkWavePrinter.printPdf(this, uriOf(si), si.name)
        } catch (e: Exception) {
            toast(tr("Could not start printing", "Не удалось запустить печать"))
        }
    }

    private fun openPdf(si: ScanItem) {
        try {
            val i = Intent(Intent.ACTION_VIEW)
            i.setDataAndType(uriOf(si), "application/pdf")
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(i)
        } catch (e: Exception) {
            toast(tr("No PDF viewer found", "Нет приложения для PDF"))
        }
    }

    private fun sharePdf(si: ScanItem) {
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

    private fun shareImages(si: ScanItem) {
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

    private fun libFile(): File = File(filesDir, "library.txt")

    private fun loadLib() {
        favs.clear()
        folderOf.clear()
        folders.clear()
        try {
            val f = libFile()
            if (f.exists()) {
                for (ln in f.readLines()) {
                    val a = ln.split("\t")
                    if (a.size >= 2 && a[0] == "F") {
                        if (!folders.contains(a[1])) folders.add(a[1])
                    } else if (a.size >= 2 && a[0] == "V") {
                        favs.add(a[1])
                    } else if (a.size >= 3 && a[0] == "S") {
                        folderOf[a[1]] = a[2]
                    }
                }
            }
        } catch (e: Exception) {
        }
    }

    private fun saveLib() {
        try {
            val sb = StringBuilder()
            for (fo in folders) sb.append("F\t").append(fo).append("\n")
            for (id in favs) sb.append("V\t").append(id).append("\n")
            for ((id, fo) in folderOf) sb.append("S\t").append(id).append("\t").append(fo).append("\n")
            libFile().writeText(sb.toString())
        } catch (e: Exception) {
        }
    }

    private fun toggleFav(si: ScanItem) {
        if (favs.contains(si.id)) {
            favs.remove(si.id)
        } else {
            favs.add(si.id)
        }
        saveLib()
        rev++
    }

    private fun saveCopy(si: ScanItem) {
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
                        contentResolver.openOutputStream(u)?.use { o -> FileInputStream(src).use { i -> i.copyTo(o) } }
                    } catch (e: Exception) {
                        ok = false
                    }
                    runOnUiThread {
                        toast(if (ok) tr("Saved ✓", "Сохранено ✓") else tr("Could not save", "Не получилось сохранить"))
                    }
                }.start()
            }
        }
    }

    private fun startSearchable(si: ScanItem, lang: String) {
        val out = File(cacheDir, "inkwave_search.pdf")
        searchOut = out
        busyMsg = tr("Reading the pages...", "Читаю страницы...")
        Thread {
            val ok = try {
                SearchPdf.build(this, File(ScanImg.scansDir(this), si.id), lang, out) { n, total ->
                    runOnUiThread { busyMsg = tr("Page ", "Страница ") + n + " / " + total }
                }
            } catch (e: Throwable) {
                false
            }
            runOnUiThread {
                busyMsg = null
                if (!ok) {
                    toast(tr("Could not make the searchable PDF", "Не получилось создать PDF с поиском"))
                } else {
                    val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
                    i.addCategory(Intent.CATEGORY_OPENABLE)
                    i.type = "application/pdf"
                    i.putExtra(Intent.EXTRA_TITLE, si.name.replace(Regex("[^\\p{L}\\p{N} _.-]"), "_") + "_search.pdf")
                    startActivityForResult(i, 52)
                }
            }
        }.start()
    }

    private fun saveSearchTo(u: Uri, src: File) {
        Thread {
            var ok = true
            try {
                contentResolver.openOutputStream(u)?.use { o -> FileInputStream(src).use { i -> i.copyTo(o) } }
            } catch (e: Exception) {
                ok = false
            }
            runOnUiThread {
                toast(if (ok) tr("Saved ✓", "Сохранено ✓") else tr("Could not save", "Не получилось сохранить"))
            }
        }.start()
    }

    private fun doRename(si: ScanItem, raw: String) {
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
