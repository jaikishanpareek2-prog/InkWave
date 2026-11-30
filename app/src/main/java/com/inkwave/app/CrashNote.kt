package com.inkwave.app

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// If InkWave crashes, the error is saved as a small text file in your Downloads folder (inkwave-crash-....txt).
object CrashNote {
    fun install(c: Context) {
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                save(c, e)
            } catch (_: Throwable) {
            }
            if (old != null) old.uncaughtException(t, e)
        }
    }

    private fun save(c: Context, e: Throwable) {
        val sw = StringWriter()
        e.printStackTrace(PrintWriter(sw))
        var body = sw.toString()
        if (body.length > 14000) body = body.substring(0, 14000)
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val text = "InkWave crash " + stamp + "\nAndroid " + Build.VERSION.RELEASE + "  " + Build.MODEL + "\n\n" + body
        try {
            File(c.filesDir, "crash-last.txt").writeText(text)
        } catch (_: Throwable) {
        }
        if (Build.VERSION.SDK_INT >= 29) {
            val name = "inkwave-crash-" + SimpleDateFormat("MMdd-HHmmss", Locale.US).format(Date()) + ".txt"
            val v = ContentValues()
            v.put(MediaStore.Downloads.DISPLAY_NAME, name)
            v.put(MediaStore.Downloads.MIME_TYPE, "text/plain")
            v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            val u = c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)
            if (u != null) c.contentResolver.openOutputStream(u)?.use { it.write(text.toByteArray()) }
        }
    }
}
