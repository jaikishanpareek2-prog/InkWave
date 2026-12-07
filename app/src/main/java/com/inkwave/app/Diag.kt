package com.inkwave.app

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Handles errors that were caught on purpose: fatal ones are rethrown, the rest are noted without any document content. */
object Diag {
    @Volatile private var file: File? = null

    fun init(c: Context) {
        file = File(c.filesDir, "problems.log")
    }

    /** Call first inside a catch (e: Throwable) block. */
    fun handle(e: Throwable) {
        if (e is JobCancelled) return
        if (DiagLog.mustRethrow(e)) throw e
        val f = file ?: return
        try {
            val frames = e.stackTrace.map { it.className + "." + it.methodName + "(" + it.fileName + ":" + it.lineNumber + ")" }
            val line = DiagLog.line(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date()), e.javaClass.name, DiagLog.whereOf(frames))
            synchronized(this) {
                val old = if (f.isFile) f.readLines() else emptyList()
                f.writeText(DiagLog.append(old, line).joinToString("\n"))
            }
        } catch (x: Exception) {
        }
    }

    fun text(c: Context): String = try {
        File(c.filesDir, "problems.log").takeIf { it.isFile }?.readText().orEmpty()
    } catch (x: Exception) {
        ""
    }

    fun clear(c: Context) {
        try { File(c.filesDir, "problems.log").delete() } catch (x: Exception) { }
    }
}
