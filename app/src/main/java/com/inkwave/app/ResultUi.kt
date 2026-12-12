package com.inkwave.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight

// One result screen for every tool that saves a PDF: what was saved, then Open, Share, Print or Done.
fun savedFileName(c: Context, u: Uri): String {
    try {
        c.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { q ->
            if (q.moveToFirst()) {
                val n = q.getString(0)
                if (!n.isNullOrBlank()) return n
            }
        }
    } catch (e: Exception) {
    }
    return u.lastPathSegment ?: "PDF"
}

@Composable
fun SavedPdfDialog(act: Activity, uri: Uri, onClose: () -> Unit) {
    val c = Ink.colors
    val name = savedFileName(act, uri)
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.LaunchedEffect(uri) {
        if (A11y.speakResults) view.announceForAccessibility(tr("Your PDF is saved", "PDF сохранён") + ". " + name)
    }
    ScDialog(
        title = tr("Your PDF is saved", "PDF сохранён"),
        onDismiss = onClose,
        dismiss = { ScTextBtn(tr("Done", "Готово"), onClose) }
    ) {
        Column {
            InkText(name, size = 14, weight = FontWeight.Medium, color = c.subtle, maxLines = 2)
            Spacer(Modifier.height(6.dp))
            ScRow(tr("Open", "Открыть")) {
                onClose()
                try {
                    PdfViewActivity.open(act, uri)
                } catch (e: Exception) {
                    android.widget.Toast.makeText(act, tr("Could not open the PDF", "Не удалось открыть PDF"), android.widget.Toast.LENGTH_LONG).show()
                }
            }
            ScRow(tr("Share", "Поделиться")) {
                onClose()
                try {
                    val i = Intent(Intent.ACTION_SEND)
                    i.type = "application/pdf"
                    i.putExtra(Intent.EXTRA_STREAM, uri)
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    act.startActivity(Intent.createChooser(i, tr("Share PDF", "Поделиться PDF")))
                } catch (e: Exception) {
                    android.widget.Toast.makeText(act, tr("Could not share the PDF", "Не удалось поделиться PDF"), android.widget.Toast.LENGTH_LONG).show()
                }
            }
            if (CloudDav.available) ScRow(tr("Save to a cloud folder", "Сохранить в облачную папку")) {
                onClose()
                CloudDav.open(act, uri)
            }
            ScRow(tr("Print", "Печать")) {
                onClose()
                try {
                    InkWavePrinter.printPdf(act, uri, "InkWave")
                } catch (e: Exception) {
                    android.widget.Toast.makeText(act, tr("Could not start printing", "Не удалось запустить печать"), android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}
