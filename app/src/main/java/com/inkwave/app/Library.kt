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
    private val all = ArrayList<ScanItem>()
    private val thumbs = LruCache<String, Bitmap>(40)
    private var saveItem: ScanItem? = null
    private val favs = HashSet<String>()
    private val folderOf = HashMap<String, String>()
    private val folders = ArrayList<String>()
    private val tagsOf = LinkedHashMap<String, LinkedHashSet<String>>()
    private var searchOut: File? = null
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    private var rev by mutableIntStateOf(0)
    private var loading by mutableStateOf(true)
    private var loadGen = 0
    private var queryRaw by mutableStateOf("")
    private var showFav by mutableStateOf(false)
    private var showTrash by mutableStateOf(false)
    private val trashed = ArrayList<TrashedScan>()
    private var curFolder by mutableStateOf<String?>(null)
    private var curTag by mutableStateOf<String?>(null)
    private var sortMode by mutableIntStateOf(0)
    private var dlg by mutableStateOf<LibDlg?>(null)
    private var busyMsg by mutableStateOf<String?>(null)
    private val sel = mutableStateListOf<String>()

    private fun toast(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val act = this
        try { sortMode = getSharedPreferences("inkwave_lib", MODE_PRIVATE).getInt("sort", 0) } catch (e: Exception) {}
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

    private fun computeShown(textHits: Map<String, String>): List<ScanItem> {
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

    private fun toggleSel(si: ScanItem) {
        if (sel.contains(si.id)) sel.remove(si.id) else sel.add(si.id)
    }

    private fun sortLabel(m: Int): String = when (LibSort.of(m)) {
        LibSort.NEWEST -> tr("Newest first", "Сначала новые")
        LibSort.OLDEST -> tr("Oldest first", "Сначала старые")
        LibSort.NAME -> tr("Name A to Z", "Название А–Я")
        LibSort.NAME_DESC -> tr("Name Z to A", "Название Я–А")
        LibSort.PAGES -> tr("Most pages", "Больше страниц")
    }

    private fun shareMany() {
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
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val textHits by androidx.compose.runtime.produceState<Map<String, String>>(emptyMap(), queryRaw, rv) {
            val qq = queryRaw.trim()
            if (qq.isEmpty()) { value = emptyMap() } else {
                kotlinx.coroutines.delay(200)
                value = withContext(Dispatchers.IO) { ScanSearch.search(ScanImg.scansDir(ctx), qq).associate { it.id to it.snippet } }
            }
        }
        val shown = remember(rv, queryRaw, showFav, curFolder, curTag, sortMode, textHits) { computeShown(textHits) }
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
                    tr("Search names and text in scans", "Поиск по названиям и тексту сканов"),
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
                    item(key = "chip_sort") {
                        ExToggle(tr("Sort: ", "Сортировка: ") + sortLabel(sortMode), selected = false) { dlg = LibDlg.Sort }
                    }
                    item(key = "chip_all") {
                        ExToggle(tr("All", "Все"), selected = !showFav && !showTrash && curFolder == null && curTag == null) {
                            showFav = false
                            showTrash = false
                            curFolder = null
                            curTag = null
                        }
                    }
                    item(key = "chip_fav") {
                        ExToggle(tr("Favorites", "Избранное"), selected = showFav && !showTrash, leading = IconKind.STAR) {
                            showFav = true
                            showTrash = false
                            curFolder = null
                        }
                    }
                    items(folders.toList(), key = { "f_" + it }) { fo ->
                        ExToggle(
                            fo,
                            selected = !showFav && !showTrash && curFolder == fo,
                            leading = IconKind.FOLDER,
                            onLong = { dlg = LibDlg.FolderMenu(fo) }
                        ) {
                            showFav = false
                            showTrash = false
                            curFolder = fo
                        }
                    }
                    item(key = "chip_new") {
                        ExToggle(tr("Folder", "Папка"), selected = false, leading = IconKind.PLUS) { dlg = LibDlg.FolderName(null, null) }
                    }
                    item(key = "chip_tags") {
                        val ct = curTag
                        ExToggle(if (ct != null) "#" + ct else tr("Tags", "Теги"), selected = ct != null && !showTrash) {
                            if (showTrash) { showTrash = false }
                            dlg = LibDlg.TagFilter
                        }
                    }
                    item(key = "chip_trash") {
                        ExToggle(tr("Trash", "Корзина") + (if (trashed.isNotEmpty()) " " + trashed.size else ""), selected = showTrash) {
                            sel.clear()
                            showTrash = true
                            showFav = false
                            curFolder = null
                        }
                    }
                }
                if (showTrash) {
                    TrashList()
                } else if (loading && all.isEmpty()) {
                    Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.TopCenter) {
                        androidx.compose.material3.CircularProgressIndicator(color = Ink.colors.primary, modifier = Modifier.size(36.dp))
                    }
                } else if (all.isEmpty() || shown.isEmpty()) {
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
                            ScanCard(si, si.name, favs.contains(si.id), folderOf[si.id], textHits[si.id] ?: "")
                        }
                    }
                }
            }
            if (sel.isNotEmpty()) {
                ExFloatingPill(
                    sel.size,
                    listOfNotNull(
                        if (sel.size < shown.size) (tr("Select all", "Выбрать все") to { sel.clear(); sel.addAll(shown.map { it.id }) }) else null,
                        tr("Favorite", "Избранное") to { favMany() },
                        tr("Folder", "Папка") to { dlg = LibDlg.MoveMany },
                        tr("Tags", "Теги") to { dlg = LibDlg.Tags(sel.toList()) },
                        tr("Share", "Поделиться") to { shareMany() },
                        tr("Trash", "Корзина") to { dlg = LibDlg.DeleteMany }
                    ),
                    { sel.clear() },
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 10.dp, end = 10.dp, bottom = 18.dp)
                )
            }
        }
        Dialogs()
    }

    @Composable
    private fun ScanCard(si: ScanItem, name: String, fav: Boolean, folder: String?, found: String) {
        val tb by produceState<Bitmap?>(thumbs.get(si.id), si.id) {
            value = withContext(Dispatchers.IO) { thumb(si) }
        }
        val isSel = sel.contains(si.id)
        val tg = tagsOf[si.id]
        val meta = dateFmt.format(Date(si.created)) + "  ·  " + si.pages + tr(" pages", " стр.") + (if (folder != null) "  ·  " + folder else "") +
            (if (tg != null && tg.isNotEmpty()) "\n" + tg.joinToString(" ") { "#" + it } else "")
        Row(
            Modifier
                .fillMaxWidth()
                .scTap(onLong = { toggleSel(si) }) {
                    if (sel.isNotEmpty()) toggleSel(si) else openPdf(si)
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
                    ) { Box(Modifier.size(10.dp).clip(CircleShape).background(Ink.colors.onPrimary)) }
                }
            }
            Column(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (fav) {
                        InkIcon(IconKind.STAR, Ink.colors.primary, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    InkText(name, Modifier.weight(1f, fill = false), size = 17, weight = FontWeight.Bold, color = Ink.colors.text, maxLines = 2)
                }
                Spacer(Modifier.height(4.dp))
                InkText(meta, size = 13, color = Ink.colors.subtle, maxLines = 2)
                if (found.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    InkText(found, size = 13, color = Ink.colors.text, maxLines = 2)
                }
            }
            if (sel.isEmpty()) {
                ScRound(size = 46, tone = Ink.colors.bg, description = tr("Print", "Печать"), onClick = { printPdf(si) }) {
                    InkIcon(IconKind.PRINTER, Ink.colors.text, Modifier.size(20.dp))
                }
                Spacer(Modifier.width(4.dp))
                Box(
                    Modifier
                        .size(40.dp)
                        .scTap { dlg = LibDlg.Actions(si) },
                    contentAlignment = Alignment.Center
                ) { InkIcon(IconKind.MORE, Ink.colors.text, Modifier.size(22.dp)) }
            }
        }
    }

    @Composable
    private fun SortDlg() {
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
    private fun TagFilterDlg() {
        val list = LibTags.counts(tagsOf)
        ScDialog(
            title = tr("Tags", "Теги"),
            onDismiss = { dlg = null },
            dismiss = { ScTextBtn(tr("Close", "Закрыть"), { dlg = null }) }
        ) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (list.isEmpty()) {
                    InkText(
                        tr("No tags yet. Open a scan menu and choose Tags, or select scans and tap Tags.",
                            "Тегов пока нет. Открой меню скана и выбери «Теги» или выдели сканы и нажми «Теги»."),
                        size = 15, color = Ink.colors.subtle
                    )
                } else {
                    ScRow(tr("Show all", "Показать все")) { curTag = null; dlg = null }
                    for ((t, n) in list) {
                        ScRow("#" + t + "  ·  " + n) {
                            curTag = t
                            showFav = false
                            showTrash = false
                            dlg = null
                        }
                    }
                    ScRow(tr("Delete a tag...", "Удалить тег..."), danger = true) { dlg = LibDlg.TagDelete }
                }
            }
        }
    }

    @Composable
    private fun TagDeleteDlg() {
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
    private fun TagDelConfirmDlg(tag: String) {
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
    private fun TagsDlg(ids: List<String>) {
        var tick by remember { mutableIntStateOf(0) }
        var text by remember { mutableStateOf("") }
        val t0 = tick
        val list = LibTags.counts(tagsOf)
        fun addTyped() {
            val t = LibTags.clean(text)
            if (t.isNotEmpty()) {
                LibTags.set(tagsOf, ids, t, true)
                saveLib()
                rev++
                tick++
            }
            text = ""
        }
        ScDialog(
            title = if (ids.size == 1) tr("Tags", "Теги") else tr("Tags for " + ids.size + " scans", "Теги для сканов: " + ids.size),
            onDismiss = { dlg = null },
            confirm = { ScTextBtn(tr("Add", "Добавить"), { addTyped() }) },
            dismiss = { ScTextBtn(tr("Done", "Готово"), { dlg = null }) }
        ) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ScField(text, { text = it }, tr("New tag", "Новый тег"), Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                if (t0 >= 0) {
                    for ((t, _) in list) {
                        ScSwitchRow("#" + t, LibTags.allHave(tagsOf, ids, t)) { on ->
                            LibTags.set(tagsOf, ids, t, on)
                            saveLib()
                            rev++
                            tick++
                        }
                    }
                }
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
                ScRow(tr("New folder...", "Новая папка...")) { dlg = LibDlg.FolderName(null, null) }
            }
        }
    }

    @Composable
    private fun DeleteManyDlg() {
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
            is LibDlg.Sort -> SortDlg()
            is LibDlg.TagFilter -> TagFilterDlg()
            is LibDlg.TagDelete -> TagDeleteDlg()
            is LibDlg.TagDelConfirm -> TagDelConfirmDlg(d.tag)
            is LibDlg.Tags -> TagsDlg(d.ids)
            is LibDlg.DeleteMany -> DeleteManyDlg()
            is LibDlg.TrashItem -> TrashItemDlg(d.t)
            is LibDlg.Tools -> DocToolsDialog(
                onDismiss = { dlg = null },
                onPick = { id ->
                    dlg = null
                    try { DocTools.launch(this, id, uriOf(d.si)) } catch (e: Exception) { toast(tr("Could not open the tool", "Не удалось открыть инструмент")) }
                }
            )
            is LibDlg.DeleteForever -> DeleteForeverDlg(d.t)
            is LibDlg.EmptyTrash -> EmptyTrashDlg()
            null -> {
            }
        }
        val bm = busyMsg
        if (bm != null) BusyDialog(bm, cancelAction)
    }

    @Composable
    private fun ActionsDlg(si: ScanItem) {
        val favLabel = if (favs.contains(si.id)) tr("Remove from favorites", "Убрать из избранного") else tr("Add to favorites", "В избранное")
        val delLabel = tr("Move to Trash", "В корзину")
        val groups: List<Pair<String, List<Pair<String, () -> Unit>>>> = listOf(
            tr("Open and edit", "Открыть и править") to listOf(
                tr("Open", "Открыть") to { openPdf(si) },
                tr("Tools", "Инструменты") to { dlg = LibDlg.Tools(si) },
                tr("Open in another app", "Открыть в другом приложении") to { openPdfElsewhere(si) }
            ),
            tr("Share and print", "Поделиться и печать") to listOf(
                tr("Share PDF", "Поделиться PDF") to { sharePdf(si) },
                tr("Share as pictures", "Поделиться картинками") to { shareImages(si) },
                tr("Print", "Печать") to { printPdf(si) },
                tr("Save a copy...", "Сохранить копию...") to { saveCopy(si) },
                tr("Searchable PDF...", "PDF с поиском...") to { dlg = LibDlg.SearchLang(si) }
            ),
            tr("Organise", "Порядок") to listOf(
                favLabel to { toggleFav(si) },
                tr("Move to folder...", "В папку...") to { dlg = LibDlg.Move(si) },
                tr("Tags...", "Теги...") to { dlg = LibDlg.Tags(listOf(si.id)) },
                tr("Rename", "Переименовать") to { dlg = LibDlg.Rename(si) },
                delLabel to { dlg = LibDlg.Delete(si) }
            )
        )
        ScDialog(
            title = si.name,
            onDismiss = { dlg = null },
            dismiss = { ScTextBtn(tr("Close", "Закрыть"), { dlg = null }) }
        ) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                for ((gi, g) in groups.withIndex()) {
                    Spacer(Modifier.height(if (gi == 0) 0.dp else 10.dp))
                    InkText(g.first, size = 13, weight = FontWeight.Bold, color = Ink.colors.primary, maxLines = 1)
                    for (r in g.second) {
                        ScRow(r.first, danger = r.first == delLabel) {
                            dlg = null
                            r.second()
                        }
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
                ScRow(tr("New folder...", "Новая папка...")) { dlg = LibDlg.FolderName(null, si) }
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
    private fun moveToTrash(id: String): Boolean {
        val ok = ScanTrash.trash(filesDir, id, folderOf[id], favs.contains(id), System.currentTimeMillis())
        if (ok) {
            thumbs.remove(id)
            favs.remove(id)
            folderOf.remove(id)
        }
        return ok
    }

    private fun restoreFromTrash(t: TrashedScan) {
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
    private fun ColumnScope.TrashList() {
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
            items(trashed.toList(), key = { "t_" + it.id }) { t -> TrashCard(t) }
        }
    }

    @Composable
    private fun TrashCard(t: TrashedScan) {
        val tb by produceState<Bitmap?>(null, t.id) {
            value = withContext(Dispatchers.IO) {
                try {
                    BitmapFactory.decodeFile(File(File(ScanTrash.dir(filesDir), t.id), "thumb.jpg").absolutePath)
                } catch (e: Throwable) {
                    null
                }
            }
        }
        val left = ScanTrash.daysLeft(t.deletedAt, System.currentTimeMillis())
        val meta = t.pages.toString() + tr(" pages", " стр.") + "  ·  " + tr("" + left + " days left", "осталось дней: " + left)
        Row(
            Modifier
                .fillMaxWidth()
                .scTap { dlg = LibDlg.TrashItem(t) }
                .clip(Ink.shapes.card)
                .background(Ink.colors.surface2)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(76.dp, 104.dp).clip(Ink.shapes.medium).background(Ink.colors.bg)) {
                val bmp = tb
                if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                InkText(t.name, size = 17, weight = FontWeight.Bold, color = Ink.colors.text, maxLines = 2)
                Spacer(Modifier.height(4.dp))
                InkText(meta, size = 13, color = Ink.colors.subtle, maxLines = 2)
            }
        }
    }

    @Composable
    private fun TrashItemDlg(t: TrashedScan) {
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
    private fun DeleteForeverDlg(t: TrashedScan) {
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
    private fun EmptyTrashDlg() {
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

    // Reads the library off the main thread; the screen shows a loading state until the first result.
    private fun load() {
        val gen = ++loadGen
        val dir = ScanImg.scansDir(this)
        val files = filesDir
        Thread {
            val st = try { LibraryStore.read(libFile()) } catch (e: Throwable) { null }
            val tr0 = ArrayList<TrashedScan>()
            try {
                ScanTrash.purgeExpired(files, System.currentTimeMillis())
                tr0.addAll(ScanTrash.list(files, System.currentTimeMillis()))
            } catch (e: Exception) {
            }
            val items = ArrayList<ScanItem>()
            val dirs = dir.listFiles()
            if (dirs != null) {
                for (dd in dirs) {
                    try {
                        val meta = File(dd, "meta.txt")
                        if (dd.isDirectory && meta.exists()) {
                            val ls = meta.readLines()
                            val name = if (ls.isNotEmpty() && ls[0].isNotBlank()) ls[0] else dd.name
                            val created = if (ls.size > 1) (ls[1].trim().toLongOrNull() ?: 0L) else 0L
                            val pages = if (ls.size > 2) (ls[2].trim().toIntOrNull() ?: 1) else 1
                            items.add(ScanItem(dd.name, name, created, pages))
                        }
                    } catch (e: Exception) {
                    }
                }
            }
            items.sortByDescending { it.created }
            runOnUiThread {
                if (gen != loadGen || isFinishing) return@runOnUiThread
                if (st != null) {
                    favs.clear(); folderOf.clear(); folders.clear()
                    folders.addAll(st.folders); favs.addAll(st.favs); folderOf.putAll(st.folderOf)
                }
                trashed.clear(); trashed.addAll(tr0)
                all.clear(); all.addAll(items)
                val cf0 = curFolder
                if (cf0 != null && !folders.contains(cf0)) curFolder = null
                loading = false
                rev++
            }
        }.start()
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
            PdfViewActivity.open(this, uriOf(si))
        } catch (e: Exception) {
            toast(tr("Could not open the PDF", "Не удалось открыть PDF"))
        }
    }

    private fun openPdfElsewhere(si: ScanItem) {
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
        val st = LibraryStore.read(libFile())
        favs.clear()
        tagsOf.clear()
        folderOf.clear()
        folders.clear()
        folders.addAll(st.folders)
        favs.addAll(st.favs)
        folderOf.putAll(st.folderOf)
        for ((k, v) in st.tags) tagsOf[k] = LinkedHashSet(v)
    }

    private fun saveLib() {
        val st = LibState()
        st.folders.addAll(folders)
        st.favs.addAll(favs)
        st.folderOf.putAll(folderOf)
        for ((k, v) in tagsOf) st.tags[k] = LinkedHashSet(v)
        if (!LibraryStore.write(libFile(), st)) {
            toast(tr("Could not save your folders, tags and favourites", "Не удалось сохранить папки, теги и избранное"))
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
    @Volatile private var job: JobCancel? = null
    private var cancelAction by mutableStateOf<(() -> Unit)?>(null)

    private fun cancelJob() {
        job?.cancel()
        job = null
        cancelAction = null
        busyMsg = null
        TempFiles.delete(searchOut)
        searchOut = null
        toast(tr("Cancelled", "Отменено"))
    }

    private fun startSearchable(si: ScanItem, lang: String) {
        TempFiles.delete(searchOut)
        val out = TempFiles.fresh(cacheDir, "search", ".pdf")
        searchOut = out
        busyMsg = tr("Reading the pages...", "Читаю страницы...")
        job?.cancel()
        val j = JobCancel()
        job = j
        cancelAction = { cancelJob() }
        Thread {
            val ok = try {
                SearchPdf.build(this, File(ScanImg.scansDir(this), si.id), lang, out) { n, total ->
                    j.check()
                    runOnUiThread { if (!j.cancelled) busyMsg = tr("Page ", "Страница ") + n + " / " + total }
                }
            } catch (e: Throwable) {
                false
            }
            runOnUiThread {
                if (j.cancelled) {
                    TempFiles.delete(out)
                    return@runOnUiThread
                }
                cancelAction = null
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
