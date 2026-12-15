package com.inkwave.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.widget.Toast

/** Settings, Trash: scans that were deleted wait here for 30 days, and can be brought back or removed for good. */
@Composable
internal fun TrashPage() {
    val ctx = LocalContext.current
    val c = Ink.colors
    val files = ctx.filesDir
    var rev by remember { mutableStateOf(0) }
    var pick by remember { mutableStateOf<TrashedScan?>(null) }
    var forever by remember { mutableStateOf<TrashedScan?>(null) }
    var emptyAsk by remember { mutableStateOf(false) }
    val items = remember(rev) {
        try {
            ScanTrash.purgeExpired(files, System.currentTimeMillis())
            ScanTrash.list(files, System.currentTimeMillis())
        } catch (e: Throwable) { Diag.handle(e); emptyList() }
    }

    fun restore(t: TrashedScan) {
        if (ScanTrash.restore(files, t.id)) {
            // give the scan its folder and favourite mark back
            try {
                synchronized(LibraryStore) {
                    val f = java.io.File(files, "library.txt")
                    val st = LibraryStore.read(f)
                    val fo = t.folder
                    if (fo != null) {
                        if (!st.folders.contains(fo)) st.folders.add(fo)
                        st.folderOf[t.id] = fo
                    }
                    if (t.favorite) st.favs.add(t.id)
                    LibraryStore.write(f, st)
                }
            } catch (e: Throwable) { Diag.handle(e) }
            Toast.makeText(ctx, tr("Restored. Find it in My scans.", "Восстановлено. Скан в разделе «Мои сканы»."), Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(ctx, tr("Could not restore this scan", "Не получилось восстановить скан"), Toast.LENGTH_LONG).show()
        }
        rev++
    }

    if (items.isEmpty()) {
        InkStatePanel(
            StateKind.EMPTY,
            tr("The Trash is empty", "Корзина пуста"),
            tr("Deleted scans wait here for " + ScanTrash.KEEP_DAYS + " days, then they are removed for good.", "Удалённые сканы лежат здесь " + ScanTrash.KEEP_DAYS + " дней, потом удаляются навсегда."),
            IconKind.TRASH,
            modifier = Modifier.padding(top = 32.dp)
        )
    } else {
        InkText(
            tr("Scans are removed for good after " + ScanTrash.KEEP_DAYS + " days. Tap a scan to bring it back.", "Сканы удаляются навсегда через " + ScanTrash.KEEP_DAYS + " дней. Нажмите на скан, чтобы вернуть его."),
            size = 13, color = c.subtle
        )
        Spacer(Modifier.height(10.dp))
        InkGroup {
            items.forEachIndexed { i, t ->
                val pos = if (items.size == 1) RowPos.ONLY else if (i == 0) RowPos.FIRST else if (i == items.size - 1) RowPos.LAST else RowPos.MIDDLE
                val left = ScanTrash.daysLeft(t.deletedAt, System.currentTimeMillis())
                InkRow(
                    pos, t.name,
                    t.pages.toString() + tr(" pages", " стр.") + "  ·  " + tr("" + left + " days left", "осталось дней: " + left),
                    Modifier.inkClick { pick = t },
                    icon = { InkIcon(IconKind.TRASH, c.onPrimaryContainer, Modifier.size(24.dp)) },
                    action = true, chevron = true
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        InkButton(tr("Empty Trash", "Очистить корзину"), { emptyAsk = true })
    }

    val p = pick
    if (p != null) {
        ScDialog(title = p.name, onDismiss = { pick = null }, dismiss = { ScTextBtn(tr("Close", "Закрыть"), { pick = null }) }) {
            Column {
                ScRow(tr("Restore", "Восстановить")) { pick = null; restore(p) }
                ScRow(tr("Delete for good", "Удалить навсегда"), danger = true) { pick = null; forever = p }
            }
        }
    }
    val fv = forever
    if (fv != null) {
        ScDialog(
            onDismiss = { forever = null },
            confirm = { ScTextBtn(tr("Delete for good", "Удалить навсегда"), { ScanTrash.deleteForever(files, fv.id); forever = null; rev++ }) },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { forever = null }) }
        ) {
            InkText(tr("Delete this scan for good? This cannot be undone.", "Удалить этот скан навсегда? Это нельзя отменить."), size = 15, color = c.text)
        }
    }
    if (emptyAsk) {
        ScDialog(
            onDismiss = { emptyAsk = false },
            confirm = { ScTextBtn(tr("Empty Trash", "Очистить корзину"), { ScanTrash.empty(files); emptyAsk = false; rev++ }) },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { emptyAsk = false }) }
        ) {
            InkText(tr("Delete everything in the Trash for good? This cannot be undone.", "Удалить всё из корзины навсегда? Это нельзя отменить."), size = 15, color = c.text)
        }
    }
}
