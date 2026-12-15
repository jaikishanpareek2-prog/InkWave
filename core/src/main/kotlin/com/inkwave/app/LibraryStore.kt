package com.inkwave.app

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Folders, favourites, which scan sits in which folder, and the tags on each scan. */
class LibState {
    val folders = ArrayList<String>()
    val favs = LinkedHashSet<String>()
    val folderOf = LinkedHashMap<String, String>()
    val tags = LinkedHashMap<String, LinkedHashSet<String>>()
}

/**
 * Reads and writes the library list (library.txt). A save goes to a temporary file first, is forced to
 * disk, and only then replaces the old list in one step, so a crash or a full phone can never leave a
 * half written list. The list before the last save is kept as library.txt.bak and is used if the main
 * file cannot be read. The line format is unchanged, so backups and older versions still understand it.
 */
object LibraryStore {
    fun parse(lines: List<String>): LibState {
        val s = LibState()
        for (ln in lines) {
            val a = ln.split("\t")
            if (a.size >= 2 && a[0] == "F") {
                if (!s.folders.contains(a[1])) s.folders.add(a[1])
            } else if (a.size >= 2 && a[0] == "V") {
                s.favs.add(a[1])
            } else if (a.size >= 3 && a[0] == "S") {
                s.folderOf[a[1]] = a[2]
            } else if (a.size >= 3 && a[0] == "T") {
                val t = LibTags.clean(a[2])
                if (t.isNotEmpty()) s.tags.getOrPut(a[1]) { LinkedHashSet() }.add(t)
            }
        }
        return s
    }

    /** Tabs and line breaks would break the line format, so they become spaces. */
    private fun clean(t: String): String = t.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')

    fun serialize(s: LibState): String {
        val sb = StringBuilder()
        for (fo in s.folders) sb.append("F\t").append(clean(fo)).append("\n")
        for (id in s.favs) sb.append("V\t").append(clean(id)).append("\n")
        for ((id, fo) in s.folderOf) sb.append("S\t").append(clean(id)).append("\t").append(clean(fo)).append("\n")
        for ((id, set) in s.tags) for (t in set) sb.append("T\t").append(clean(id)).append("\t").append(clean(t)).append("\n")
        return sb.toString()
    }

    private fun bakOf(f: File) = File(f.parentFile, f.name + ".bak")
    private fun tmpOf(f: File) = File(f.parentFile, f.name + ".tmp")

    /** Returns true only when the new list is safely in place. On false the old list is untouched. */
    fun write(file: File, s: LibState): Boolean = synchronized(this) { writeLocked(file, s) }

    private fun writeLocked(file: File, s: LibState): Boolean {
        val tmp = tmpOf(file)
        try {
            FileOutputStream(tmp).use { o ->
                o.write(serialize(s).toByteArray(Charsets.UTF_8))
                o.flush()
                o.fd.sync()
            }
            if (file.exists()) {
                try {
                    Files.copy(file.toPath(), bakOf(file).toPath(), StandardCopyOption.REPLACE_EXISTING)
                } catch (e: Exception) {
                    // No spare copy this time. The save itself can still go on.
                }
            }
            try {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (e: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            return true
        } catch (e: Exception) {
            try { tmp.delete() } catch (x: Exception) {}
            return false
        }
    }

    /** Reads the list. If the main file is missing or cannot be read, the spare copy is used. */
    fun read(file: File): LibState {
        try {
            if (file.exists()) return parse(file.readLines())
        } catch (e: Exception) {
        }
        try {
            val b = bakOf(file)
            if (b.exists()) return parse(b.readLines())
        } catch (e: Exception) {
        }
        return LibState()
    }
}
