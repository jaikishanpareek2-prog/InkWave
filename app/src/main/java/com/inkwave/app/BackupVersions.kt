package com.inkwave.app

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Names of dated backup files in the backup folder. Pure logic, so it can be tested on a computer. */
object BackupVersions {
    const val PREFIX = "InkWave-backup-"
    const val EXT_PLAIN = ".zip"
    const val EXT_LOCKED = ".iwbackup"
    val KEEP_CHOICES = intArrayOf(3, 5, 10)
    private val RX = Regex("^InkWave-backup-(\\d{4})-(\\d{2})-(\\d{2})-(\\d{2})(\\d{2})(\\d{2})?(?:-\\d+)?\\.(zip|iwbackup)$")

    fun nameFor(now: Long, locked: Boolean): String {
        val f = SimpleDateFormat("yyyy-MM-dd-HHmmss-SSS", Locale.US)
        return PREFIX + f.format(Date(now)) + (if (locked) EXT_LOCKED else EXT_PLAIN)
    }

    /** True for the files this feature made. Other files in the folder are never touched. */
    fun isOurs(name: String): Boolean = RX.matches(name)

    /** The time stamp in the name as sortable text, or null if the name is not ours. */
    fun stamp(name: String): String? {
        val m = RX.matchEntire(name) ?: return null
        val g = m.groupValues
        return g[1] + g[2] + g[3] + g[4] + g[5] + (if (g[6].isEmpty()) "00" else g[6])
    }

    /** The date and time of a backup for showing to the user, like 2026-12-05 07:30. */
    fun display(name: String): String? {
        val t = stamp(name) ?: return null
        return t.substring(0, 4) + "-" + t.substring(4, 6) + "-" + t.substring(6, 8) + " " + t.substring(8, 10) + ":" + t.substring(10, 12)
    }

    fun isLocked(name: String): Boolean = name.endsWith(EXT_LOCKED)

    /** Newest first. */
    fun sortNewestFirst(names: List<String>): List<String> =
        names.filter { isOurs(it) }.sortedWith(compareByDescending<String> { stamp(it) ?: "" }.thenByDescending { it })

    /** The files to delete so that only the newest [keep] stay. */
    fun toPrune(names: List<String>, keep: Int): List<String> {
        val k = keep.coerceAtLeast(1)
        return sortNewestFirst(names).drop(k)
    }
}
