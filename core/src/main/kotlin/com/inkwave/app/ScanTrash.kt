package com.inkwave.app

import java.io.File

/** A scan waiting in the Trash. [folder] and [favorite] are what it had before it was deleted. */
class TrashedScan(
    val id: String,
    val name: String,
    val created: Long,
    val pages: Int,
    val deletedAt: Long,
    val folder: String?,
    val favorite: Boolean
)

/**
 * Trash for deleted scans. A deleted scan folder is moved from files/scans/<id> to files/trash/<id>
 * (a rename, so nothing is copied and nothing can be half done) and kept for [KEEP_DAYS] days.
 * The Trash is not part of backups.
 */
object ScanTrash {
    const val KEEP_DAYS = 30
    private const val INFO = "trash.txt"
    private const val DAY_MS = 24L * 60L * 60L * 1000L

    fun dir(filesDir: File): File = File(filesDir, "trash")

    fun daysLeft(deletedAt: Long, now: Long): Int {
        val left = KEEP_DAYS - ((now - deletedAt) / DAY_MS).toInt()
        return left.coerceIn(0, KEEP_DAYS)
    }

    fun isExpired(deletedAt: Long, now: Long): Boolean = now - deletedAt >= KEEP_DAYS * DAY_MS

    /** Moves a scan to the Trash. Returns false (and changes nothing) if it could not be moved. */
    fun trash(filesDir: File, id: String, folder: String?, favorite: Boolean, now: Long): Boolean {
        if (!safeId(id)) return false
        val src = File(File(filesDir, "scans"), id)
        if (!src.isDirectory) return false
        val dstRoot = dir(filesDir)
        dstRoot.mkdirs()
        val dst = File(dstRoot, id)
        if (dst.exists()) dst.deleteRecursively()
        if (!src.renameTo(dst)) return false
        try {
            File(dst, INFO).writeText(now.toString() + "\n" + (folder ?: "") + "\n" + (if (favorite) "1" else "0") + "\n")
        } catch (e: Exception) {
            // The scan is safe in the Trash. Without the note it keeps the old rules: no folder, not a favourite.
        }
        return true
    }

    fun list(filesDir: File, now: Long): List<TrashedScan> {
        val out = ArrayList<TrashedScan>()
        val dirs = dir(filesDir).listFiles() ?: return out
        for (d in dirs) {
            if (!d.isDirectory) continue
            try {
                val meta = File(d, "meta.txt")
                val ml = if (meta.exists()) meta.readLines() else emptyList()
                val name = if (ml.isNotEmpty() && ml[0].isNotBlank()) ml[0] else d.name
                val created = if (ml.size > 1) (ml[1].trim().toLongOrNull() ?: 0L) else 0L
                val pages = if (ml.size > 2) (ml[2].trim().toIntOrNull() ?: 1) else 1
                val info = File(d, INFO)
                val il = if (info.exists()) info.readLines() else emptyList()
                // A scan with no note is dated from its own folder so it still leaves the Trash one day.
                val deletedAt = if (il.isNotEmpty()) (il[0].trim().toLongOrNull() ?: d.lastModified()) else d.lastModified()
                val folder = if (il.size > 1 && il[1].isNotBlank()) il[1] else null
                val fav = il.size > 2 && il[2].trim() == "1"
                out.add(TrashedScan(d.name, name, created, pages, deletedAt, folder, fav))
            } catch (e: Exception) {
            }
        }
        out.sortByDescending { it.deletedAt }
        return out
    }

    /** Puts a scan back. Returns false if it could not (for example a scan with the same id already exists). */
    fun restore(filesDir: File, id: String): Boolean {
        if (!safeId(id)) return false
        val src = File(dir(filesDir), id)
        if (!src.isDirectory) return false
        val scans = File(filesDir, "scans")
        scans.mkdirs()
        val dst = File(scans, id)
        if (dst.exists()) return false
        if (!src.renameTo(dst)) return false
        File(dst, INFO).delete()
        return true
    }

    fun deleteForever(filesDir: File, id: String): Boolean {
        if (!safeId(id)) return false
        val d = File(dir(filesDir), id)
        return !d.exists() || d.deleteRecursively()
    }

    fun empty(filesDir: File) {
        dir(filesDir).listFiles()?.forEach { it.deleteRecursively() }
    }

    /** Removes scans that have been in the Trash for [KEEP_DAYS] days. Returns how many were removed. */
    fun purgeExpired(filesDir: File, now: Long): Int {
        var n = 0
        for (t in list(filesDir, now)) {
            if (isExpired(t.deletedAt, now) && deleteForever(filesDir, t.id)) n++
        }
        return n
    }

    private fun safeId(id: String): Boolean = id.isNotEmpty() && !id.contains('/') && !id.contains('\\') && id != "." && id != ".."
}
