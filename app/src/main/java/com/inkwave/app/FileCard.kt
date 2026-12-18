package com.inkwave.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What every single file tool shows on top: the first page, the page count and the file size. */
private class FileInfo(val bmp: Bitmap?, val pages: Int, val bytes: Long, val locked: Boolean)

private fun readInfo(c: Context, u: Uri): FileInfo {
    var bytes = -1L
    try {
        c.contentResolver.query(u, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst() && !it.isNull(0)) bytes = it.getLong(0) }
    } catch (e: Throwable) { Diag.handle(e) }
    val mime = try { c.contentResolver.getType(u) ?: "" } catch (e: Throwable) { "" }
    if (mime.startsWith("image/")) {
        return try {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            c.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, o) }
            var s = 1
            while (o.outWidth / s > 800 || o.outHeight / s > 800) s *= 2
            val d = BitmapFactory.Options().apply { inSampleSize = s }
            val bm = c.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, d) }
            FileInfo(bm, 1, bytes, false)
        } catch (e: Throwable) { FileInfo(null, 1, bytes, false) }
    }
    var pfd: android.os.ParcelFileDescriptor? = null
    return try {
        pfd = c.contentResolver.openFileDescriptor(u, "r") ?: return FileInfo(null, 0, bytes, false)
        val r = PdfRenderer(pfd)
        try {
            val n = r.pageCount
            var bm: Bitmap? = null
            if (n > 0) {
                val pg = r.openPage(0)
                try {
                    val sz = PdfImport.pixelSize(pg.width, pg.height, 520)
                    bm = Bitmap.createBitmap(sz[0], sz[1], Bitmap.Config.ARGB_8888)
                    bm.eraseColor(android.graphics.Color.WHITE)
                    pg.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                } finally { pg.close() }
            }
            FileInfo(bm, n, bytes, false)
        } finally { r.close() }
    } catch (e: SecurityException) {
        FileInfo(null, 0, bytes, true)
    } catch (e: Throwable) {
        FileInfo(null, 0, bytes, false)
    } finally {
        try { pfd?.close() } catch (e: Throwable) { }
    }
}

fun fileSizeText(b: Long): String =
    if (b < 0) "" else if (b >= 1048576) String.format(java.util.Locale.US, "%.1f MB", b / 1048576.0) else String.format(java.util.Locale.US, "%d KB", maxOf(1L, b / 1024))

@Composable
fun FileCard(uri: Uri?, name: String) {
    val c = Ink.colors
    val ctx = LocalContext.current
    var info by remember(uri) { mutableStateOf<FileInfo?>(null) }
    LaunchedEffect(uri) {
        if (uri != null) info = withContext(Dispatchers.IO) { readInfo(ctx, uri) }
    }
    val i = info
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.surface3).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(76.dp).height(104.dp).clip(RoundedCornerShape(10.dp)).background(c.bg), contentAlignment = Alignment.Center) {
            val b = i?.bmp
            if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxWidth().height(104.dp), contentScale = ContentScale.Fit)
            else if (i?.locked == true) InkIcon(IconKind.LOCK, c.subtle, Modifier.size(28.dp))
            else if (i == null) InkText("…", size = 16, color = c.subtle)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            InkText(name, size = 16, weight = FontWeight.Bold, color = c.text, maxLines = 2)
            val parts = ArrayList<String>()
            if (i != null && i.pages > 0) parts.add(tr("${i.pages} pages", "страниц: ${i.pages}"))
            if (i != null && i.bytes >= 0) parts.add(fileSizeText(i.bytes))
            val line = if (i?.locked == true) tr("Has a password", "Закрыт паролем") else parts.joinToString(" · ")
            if (line.isNotEmpty()) InkText(line, size = 14, color = c.subtle, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
