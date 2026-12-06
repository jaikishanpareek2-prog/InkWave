package com.inkwave.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import java.io.File

/** A button on the home screen that opens the scanner. */
class ScanWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            val v = RemoteViews(ctx.packageName, R.layout.widget_scan)
            v.setTextViewText(R.id.w_text, tr("Scan", "Скан"))
            val pi = PendingIntent.getActivity(ctx, 1, Intent(ctx, CameraActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            v.setOnClickPendingIntent(R.id.w_root, pi)
            mgr.updateAppWidget(id, v)
        }
    }
}

/** The latest scans on the home screen. With App Lock on, names stay hidden. */
class RecentWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val rows = try { recent(ctx) } catch (e: Exception) { emptyList() }
        val locked = AppLockPrefs.enabled(ctx)
        val rowIds = intArrayOf(R.id.w_r1, R.id.w_r2, R.id.w_r3, R.id.w_r4)
        for (id in ids) {
            val v = RemoteViews(ctx.packageName, R.layout.widget_recent)
            v.setTextViewText(R.id.w_title, tr("Recent PDFs", "Недавние PDF"))
            v.setOnClickPendingIntent(R.id.w_title, PendingIntent.getActivity(ctx, 2, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            for (k in rowIds.indices) {
                val r = rows.getOrNull(k)
                if (r == null) {
                    v.setViewVisibility(rowIds[k], if (k == 0) android.view.View.VISIBLE else android.view.View.INVISIBLE)
                    if (k == 0) {
                        v.setTextViewText(rowIds[k], tr("No scans yet", "Сканов пока нет"))
                        v.setOnClickPendingIntent(rowIds[k], PendingIntent.getActivity(ctx, 3, Intent(ctx, CameraActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                    }
                    continue
                }
                v.setViewVisibility(rowIds[k], android.view.View.VISIBLE)
                v.setTextViewText(rowIds[k], if (locked) tr("Document ", "Документ ") + (k + 1) else r.second)
                val open = Intent(ctx, PdfViewActivity::class.java)
                open.data = Uri.parse("content://com.inkwave.app.scans/" + r.first + "/scan.pdf")
                open.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                v.setOnClickPendingIntent(rowIds[k], PendingIntent.getActivity(ctx, 10 + k, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            }
            mgr.updateAppWidget(id, v)
        }
    }

    companion object {
        /** Id and name of the four newest scans. */
        fun recent(ctx: Context): List<Pair<String, String>> {
            val dirs = ScanImg.scansDir(ctx).listFiles() ?: return emptyList()
            val out = ArrayList<Triple<String, String, Long>>()
            for (dd in dirs) {
                try {
                    val meta = File(dd, "meta.txt")
                    if (dd.isDirectory && meta.exists() && File(dd, "scan.pdf").exists()) {
                        val ls = meta.readLines()
                        val name = if (ls.isNotEmpty() && ls[0].isNotBlank()) ls[0] else dd.name
                        val created = if (ls.size > 1) (ls[1].trim().toLongOrNull() ?: 0L) else 0L
                        out.add(Triple(dd.name, name, created))
                    }
                } catch (e: Exception) {
                }
            }
            return out.sortedByDescending { it.third }.take(4).map { it.first to it.second }
        }

        /** Called when the app closes a screen, so the list stays fresh. */
        fun refresh(ctx: Context) {
            try {
                val mgr = AppWidgetManager.getInstance(ctx)
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, RecentWidget::class.java))
                if (ids.isNotEmpty()) RecentWidget().onUpdate(ctx, mgr, ids)
            } catch (e: Exception) {
            }
        }
    }
}
