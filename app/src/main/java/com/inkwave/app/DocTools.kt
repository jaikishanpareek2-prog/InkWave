package com.inkwave.app

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Starts a tool with a PDF that is already chosen, so nobody has to pick the same file again. */
object DocTools {
    /** Tools that work on one PDF, in the order they are shown. */
    val IDS = listOf(16, 6, 9, 10, 11, 12, 1, 2, 3, 15, 7, 8, 5)

    /** Compress, Protect and Unlock live in the home screen's own flow. */
    fun usesHome(id: Int): Boolean = id == 6 || id == 9 || id == 10

    fun accepts(id: Int): Boolean = IDS.contains(id)

    fun launch(ctx: Context, id: Int, uri: Uri) {
        if (!accepts(id)) return
        val i = when {
            id == 16 -> Intent(ctx, EditPdfActivity::class.java)
            usesHome(id) -> Intent(ctx, MainActivity::class.java).putExtra("docTool", id)
            else -> Intent(ctx, ToolActivity::class.java).putExtra("tool", id)
        }
        i.data = uri
        i.clipData = ClipData.newRawUri("", uri)
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(i)
    }
}

@Composable
fun DocToolsDialog(onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    ScDialog(
        title = tr("Tools", "Инструменты"),
        onDismiss = onDismiss,
        dismiss = { ScTextBtn(tr("Close", "Закрыть"), onDismiss) }
    ) {
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            for (id in DocTools.IDS) {
                val t = TOOLS[id]
                ScRow(tr(t.en, t.ru)) { onPick(id) }
            }
        }
    }
}
