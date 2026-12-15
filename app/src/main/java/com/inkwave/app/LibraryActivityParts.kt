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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.ui.semantics.semantics as sem
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected as semSelected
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

// Parts of LibraryActivity moved out of Library.kt so each file has one job. They behave exactly as before.

@Composable
internal fun LibraryActivity.Screen() {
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
                item(key = "chip_view") {
                    ExToggle(if (gridMode) tr("View: grid", "Вид: плитки") else tr("View: list", "Вид: список"), selected = false) {
                        gridMode = !gridMode
                        try { getSharedPreferences("inkwave_lib", android.content.Context.MODE_PRIVATE).edit().putBoolean("grid", gridMode).apply() } catch (e: Exception) {}
                    }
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
                InkStatePanel(StateKind.LOADING, tr("Loading your scans", "Загружаю ваши сканы"), modifier = Modifier.padding(top = 40.dp))
            } else if (all.isEmpty() || shown.isEmpty()) {
                if (all.isEmpty()) {
                    InkStatePanel(
                        StateKind.EMPTY,
                        tr("No scans yet", "Сканов пока нет"),
                        tr("Tap Scan on the home screen. Your documents will appear here.", "Нажмите «Скан» на главном экране. Здесь появятся ваши документы."),
                        IconKind.LIBRARY,
                        modifier = Modifier.padding(top = 40.dp)
                    )
                } else {
                    InkStatePanel(
                        StateKind.EMPTY,
                        tr("Nothing here", "Здесь ничего нет"),
                        if (queryRaw.isNotBlank()) tr("No scan matches your search.", "Нет сканов по вашему запросу.")
                        else tr("Move scans here from the menu of a document.", "Перенесите сюда сканы через меню документа."),
                        IconKind.SEARCH,
                        modifier = Modifier.padding(top = 40.dp)
                    )
                }
            } else if (gridMode) {
                LazyVerticalGrid(
                    GridCells.Adaptive(150.dp),
                    Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = 14.dp, top = 6.dp, end = 14.dp, bottom = if (sel.isEmpty()) 28.dp else 112.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    gridItems(shown, key = { it.id }) { si -> GridCard(si, favs.contains(si.id)) }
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
                        androidx.compose.foundation.layout.Box(Modifier.expEnter()) { ScanCard(si, si.name, favs.contains(si.id), folderOf[si.id], textHits[si.id] ?: "") }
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
internal fun LibraryActivity.ScanCard(si: ScanItem, name: String, fav: Boolean, folder: String?, found: String) {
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
            .sem(mergeDescendants = true) { semSelected = isSel }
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
            Box(
                Modifier
                    .size(48.dp)
                    .scTap { dlg = LibDlg.Actions(si) }
                    .sem { contentDescription = tr("More actions", "Ещё действия") },
                contentAlignment = Alignment.Center
            ) { InkIcon(IconKind.MORE, Ink.colors.text, Modifier.size(22.dp)) }
        }
    }
}

@Composable
internal fun LibraryActivity.GridCard(si: ScanItem, fav: Boolean) {
    val tb by produceState<Bitmap?>(thumbs.get(si.id), si.id) {
        value = withContext(Dispatchers.IO) { thumb(si) }
    }
    val isSel = sel.contains(si.id)
    Column(
        Modifier
            .fillMaxWidth()
            .scTap(onLong = { toggleSel(si) }) {
                if (sel.isNotEmpty()) toggleSel(si) else openPdf(si)
            }
            .sem(mergeDescendants = true) { semSelected = isSel }
            .clip(Ink.shapes.card)
            .background(if (isSel) Ink.colors.primaryContainer else Ink.colors.surface2)
            .padding(10.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.75f)
                .clip(Ink.shapes.medium)
                .background(Ink.colors.bg)
        ) {
            val bmp = tb
            if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (fav) {
                InkIcon(IconKind.STAR, Ink.colors.primary, Modifier.align(Alignment.TopStart).padding(6.dp).size(20.dp))
            }
            if (isSel) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).clip(CircleShape).background(Ink.colors.primary),
                    contentAlignment = Alignment.Center
                ) { Box(Modifier.size(10.dp).clip(CircleShape).background(Ink.colors.onPrimary)) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                InkText(si.name, size = 14, weight = FontWeight.Bold, color = Ink.colors.text, maxLines = 2)
                InkText(si.pages.toString() + tr(" pages", " стр."), size = 12, color = Ink.colors.subtle, maxLines = 1)
            }
            if (sel.isEmpty()) {
                Box(Modifier.size(48.dp).scTap { dlg = LibDlg.Actions(si) }.sem { contentDescription = tr("More actions", "Ещё действия") }, contentAlignment = Alignment.Center) {
                    InkIcon(IconKind.MORE, Ink.colors.text, Modifier.size(22.dp))
                }
            }
        }
    }
}

@Composable
internal fun LibraryActivity.TagFilterDlg() {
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
internal fun LibraryActivity.TagsDlg(ids: List<String>) {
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
internal fun LibraryActivity.Dialogs() {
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
internal fun LibraryActivity.ActionsDlg(si: ScanItem) {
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
internal fun LibraryActivity.TrashCard(t: TrashedScan) {
    val tb by produceState<Bitmap?>(null, t.id) {
        value = withContext(Dispatchers.IO) {
            try {
                BitmapFactory.decodeFile(File(File(ScanTrash.dir(filesDir), t.id), "thumb.jpg").absolutePath)
            } catch (e: Throwable) { Diag.handle(e);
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

internal fun LibraryActivity.load() {
    val gen = ++loadGen
    val dir = ScanImg.scansDir(this)
    val files = filesDir
    Thread {
        val st = try { LibraryStore.read(libFile()) } catch (e: Throwable) { Diag.handle(e); null }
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
                favs.clear(); folderOf.clear(); folders.clear(); tagsOf.clear()
                folders.addAll(st.folders); favs.addAll(st.favs); folderOf.putAll(st.folderOf)
                for ((k, v) in st.tags) tagsOf[k] = LinkedHashSet(v)
                loadedIds.clear(); loadedIds.addAll(st.tags.keys)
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

internal fun LibraryActivity.startSearchable(si: ScanItem, lang: String) {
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
        } catch (e: Throwable) { Diag.handle(e);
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
