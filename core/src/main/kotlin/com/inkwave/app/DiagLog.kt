package com.inkwave.app

/** A small problem log that never holds document content: only the time, the kind of error and where it happened. Pure. */
object DiagLog {
    const val MAX_LINES = 60

    /** The first frame that belongs to InkWave, as "File.kt:123", or "unknown". Frames look like "com.inkwave.app.Tools.run(Tools.kt:123)". */
    fun whereOf(frames: List<String>): String {
        for (f in frames) {
            if (!f.startsWith("com.inkwave.")) continue
            val open = f.lastIndexOf('(')
            val close = f.lastIndexOf(')')
            if (open >= 0 && close > open) return f.substring(open + 1, close)
        }
        return "unknown"
    }

    fun line(time: String, errorClass: String, where: String): String =
        time + "  " + errorClass.substringAfterLast('.') + "  " + where

    fun append(old: List<String>, line: String): List<String> {
        val all = old + line
        return if (all.size > MAX_LINES) all.drop(all.size - MAX_LINES) else all
    }

    /** Fatal virtual machine errors must not be swallowed. Running out of memory is allowed, because callers recover from it by skipping the picture. */
    fun mustRethrow(e: Throwable): Boolean = (e is VirtualMachineError && e !is OutOfMemoryError) || e is LinkageError
}
