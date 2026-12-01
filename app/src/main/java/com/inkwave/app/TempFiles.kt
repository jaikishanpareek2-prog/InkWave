package com.inkwave.app

import java.io.File

/**
 * Temporary files for tools. Every run gets its own file in cache/work, so two runs can never write
 * into the same file, and the files are removed when the work is done and again when the app starts.
 */
object TempFiles {
    private const val WORK = "work"

    /** Names older versions used directly in the cache folder. They are removed at start. */
    val LEGACY = listOf(
        "inkwave_tmp.pdf", "inkwave_out.pdf", "inkwave_search.pdf",
        "inkwave_edit_src.pdf", "inkwave_edit_out.pdf", "inkwave_edit_pages.pdf",
        "office_save.pdf", "office_view.pdf", "viewer_copy.pdf",
        "markup_page.jpg", "sign_page.jpg"
    )

    fun dir(cacheDir: File): File {
        val d = File(cacheDir, WORK)
        d.mkdirs()
        return d
    }

    /** A new, empty file with a name nobody else has. */
    fun fresh(cacheDir: File, prefix: String, suffix: String): File =
        // createTempFile needs a prefix of at least three characters.
        File.createTempFile((prefix + "_").padEnd(3, '_'), suffix, dir(cacheDir))

    fun delete(f: File?) {
        if (f == null) return
        try {
            f.delete()
        } catch (e: Exception) {
        }
    }

    /**
     * Removes everything left over from earlier runs. Call it once when the process starts, before any
     * screen can make a new temp file. Returns how many files were removed.
     */
    fun sweepAll(cacheDir: File): Int {
        var n = 0
        try {
            File(cacheDir, WORK).listFiles()?.forEach { if (it.deleteRecursively()) n++ }
            for (name in LEGACY) if (File(cacheDir, name).delete()) n++
            if (ScanDraft.keep(cacheDir)) {
                // an unfinished scan from before Android closed the app: keep it so it can come back
            } else {
                ScanDraft.file(cacheDir).delete()
                File(cacheDir, "scan_raw").listFiles()?.forEach { if (it.deleteRecursively()) n++ }
            }
            cacheDir.listFiles()?.forEach {
                val nm = it.name
                if (nm.startsWith("inkwave-") && (nm.endsWith(".zip") || nm.startsWith("inkwave-restore-")) && it.deleteRecursively()) n++
            }
        } catch (e: Exception) {
        }
        return n
    }
}
