package com.inkwave.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.File

/** One place to bring things back: an unfinished scan, an unfinished PDF edit, the Trash, and the last copy of folders and tags. */
class RecoveryActivity : ComponentActivity() {
    private var tick by mutableStateOf(0)
    private var scanDraft by mutableStateOf(false)
    private var editDraft by mutableStateOf(false)
    private var trashed by mutableStateOf<List<TrashedScan>>(emptyList())
    private var libCopy by mutableStateOf(false)

    private fun libFile() = File(filesDir, "library.txt")
    private fun bak() = File(filesDir, "library.txt.bak")

    private fun refresh() {
        scanDraft = ScanDraft.keep(cacheDir)
        editDraft = EditDraft.keep(cacheDir)
        trashed = ScanTrash.list(filesDir, System.currentTimeMillis())
        libCopy = bak().isFile
        tick++
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        setContent {
            InkWaveTheme(ThemeStore.load(LocalContext.current)) {
                InkSystemBars()
                PageFrame { Screen() }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun restore(t: TrashedScan) {
        if (!ScanTrash.restore(filesDir, t.id)) {
            toast(tr("Could not restore this scan", "Не получилось восстановить скан"))
            return
        }
        val st = LibraryStore.read(libFile())
        val fo = t.folder
        if (fo != null) {
            if (!st.folders.contains(fo)) st.folders.add(fo)
            st.folderOf[t.id] = fo
        }
        if (t.favorite) st.favs.add(t.id)
        LibraryStore.write(libFile(), st)
        toast(tr("Restored", "Восстановлено"))
        refresh()
    }

    private fun restoreLibCopy() {
        try {
            val st = LibraryStore.parse(bak().readLines())
            if (LibraryStore.write(libFile(), st)) toast(tr("Folders, tags and favourites restored", "Папки, теги и избранное восстановлены"))
            else toast(tr("Could not restore", "Не удалось восстановить"))
        } catch (e: Exception) {
            toast(tr("Could not restore", "Не удалось восстановить"))
        }
    }

    @Composable
    private fun Block(title: String, body: String, content: @Composable () -> Unit) {
        val c = Ink.colors
        Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).background(c.surface2, Ink.shapes.sheet).padding(16.dp)) {
            InkText(title, size = 16, weight = androidx.compose.ui.text.font.FontWeight.Bold, color = c.text)
            Spacer(Modifier.height(4.dp))
            InkText(body, size = 13, color = c.subtle)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }

    @Composable
    private fun Screen() {
        val c = Ink.colors
        val t = tick
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding()) {
            ScTopBar(tr("Recovery center", "Центр восстановления")) { finish() }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                val nothing = !scanDraft && !editDraft && trashed.isEmpty() && !libCopy
                if (nothing) InkText(tr("Nothing to bring back right now. 💛", "Сейчас нечего восстанавливать. 💛"), size = 15, color = c.subtle)
                if (scanDraft) Block(tr("Unfinished scan", "Незаконченный скан"), tr("A scan you did not save. It is kept for 7 days.", "Скан, который вы не сохранили. Хранится 7 дней.")) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScChip(tr("Continue", "Продолжить")) { startActivity(Intent(this@RecoveryActivity, ScanEditActivity::class.java)) }
                        ScChip(tr("Discard", "Удалить")) { ScanDraft.clear(this@RecoveryActivity); refresh() }
                    }
                }
                if (editDraft) Block(tr("Unfinished PDF edit", "Незаконченная правка PDF"), tr("Changes you did not save. It is kept for 7 days.", "Правки, которые вы не сохранили. Хранятся 7 дней.")) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScChip(tr("Continue", "Продолжить")) { startActivity(Intent(this@RecoveryActivity, EditPdfActivity::class.java)) }
                        ScChip(tr("Discard", "Удалить")) { EditDraft.clear(cacheDir); refresh() }
                    }
                }
                if (trashed.isNotEmpty()) Block(tr("Trash", "Корзина"), tr("Deleted scans wait ${ScanTrash.KEEP_DAYS} days.", "Удалённые сканы лежат ${ScanTrash.KEEP_DAYS} дней.")) {
                    for (s in trashed) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                InkText(s.name, size = 15, color = c.text, maxLines = 1)
                                InkText(tr("${ScanTrash.daysLeft(s.deletedAt, System.currentTimeMillis())} days left, ${s.pages} pages", "Осталось дней: ${ScanTrash.daysLeft(s.deletedAt, System.currentTimeMillis())}, страниц: ${s.pages}"), size = 12, color = c.subtle)
                            }
                            ScTextBtn(tr("Restore", "Вернуть"), { restore(s) })
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    ScTextBtn(tr("Empty Trash", "Очистить корзину"), { ScanTrash.empty(filesDir); refresh() })
                }
                if (libCopy) Block(tr("Folders, tags and favourites", "Папки, теги и избранное"), tr("InkWave keeps the list from before the last change. Use it if folders or tags look wrong.", "InkWave хранит список до последнего изменения. Используйте, если папки или теги выглядят неверно.")) {
                    ScChip(tr("Restore the last copy", "Вернуть прошлую копию")) { restoreLibCopy() }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    companion object {
        fun open(a: Activity) {
            a.startActivity(Intent(a, RecoveryActivity::class.java))
        }
    }
}
