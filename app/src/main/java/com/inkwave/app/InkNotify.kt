package com.inkwave.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Sends InkWave notifications. Respects the master switch and the five category switches. */
object InkNotify {
    private fun allowed(c: Context, category: String): Boolean {
        if (!NotificationPrefs.master(c)) return false
        return when (category) {
            "scan" -> NotificationPrefs.scan(c)
            "pdf" -> NotificationPrefs.pdf(c)
            "ocr" -> NotificationPrefs.ocr(c)
            "backup" -> NotificationPrefs.backup(c)
            "errors" -> NotificationPrefs.errors(c)
            else -> false
        }
    }

    fun hasPermission(c: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    // Only sends when the category is on and InkWave is not on screen. The permission is checked by hasPermission().
    @SuppressLint("MissingPermission")
    fun event(context: Context, category: String, title: String, text: String) {
        try {
            val app = context.applicationContext
            if (InkWaveApplication.inForeground) return
            if (!allowed(app, category) || !hasPermission(app)) return
            InkNotificationChannels.ensure(app)
            val open = PendingIntent.getActivity(
                app, 0,
                Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val n = NotificationCompat.Builder(app, InkNotificationChannels.GENERAL)
                .setSmallIcon(R.drawable.ic_notify_inkwave)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            NotificationManagerCompat.from(app).notify((System.currentTimeMillis() % 1000000000L).toInt(), n)
        } catch (_: Exception) {
        }
    }
}
