package com.inkwave.app

/** Pure helpers for the batch queue: names, states and the summary. */
object BatchLogic {
    enum class Action(val suffix: String) {
        SHRINK_SMALL(" (small)"), SHRINK_BALANCED(" (compressed)"), SHRINK_GENTLE(" (light)"),
        ROTATE_90(" (rotated)"), ROTATE_180(" (rotated)"), ROTATE_270(" (rotated)"),
        CLEAN(" (clean)"), LOCK(" (locked)")
    }

    enum class State { WAITING, RUNNING, DONE, FAILED, SKIPPED }

    class Item(val uri: String, val name: String, var state: State = State.WAITING, var note: String = "", var before: Long = 0, var after: Long = 0)

    fun baseName(display: String): String {
        var n = display.trim().replace('/', '_').replace('\\', '_')
        if (n.lowercase().endsWith(".pdf")) n = n.dropLast(4)
        return n.ifBlank { "document" }
    }

    /** "Report (compressed).pdf", and "Report (compressed) 2.pdf" when that name is already used. [used] is updated. */
    fun outName(display: String, action: Action, used: MutableSet<String>): String {
        val root = baseName(display) + action.suffix
        var cand = "$root.pdf"
        var k = 2
        while (!used.add(cand.lowercase())) {
            cand = "$root $k.pdf"
            k++
        }
        return cand
    }

    class Summary(val done: Int, val failed: Int, val skipped: Int, val saved: Long)

    fun summary(items: List<Item>): Summary {
        var d = 0; var f = 0; var s = 0; var saved = 0L
        for (i in items) when (i.state) {
            State.DONE -> { d++; if (i.before > i.after) saved += i.before - i.after }
            State.FAILED -> f++
            State.SKIPPED -> s++
            else -> {}
        }
        return Summary(d, f, s, saved)
    }

    fun nextWaiting(items: List<Item>): Int = items.indexOfFirst { it.state == State.WAITING }

    /** Puts failed items back in line so Try again runs only those. */
    fun requeueFailed(items: List<Item>): Int {
        var n = 0
        for (i in items) if (i.state == State.FAILED) { i.state = State.WAITING; i.note = ""; n++ }
        return n
    }

    fun size(b: Long): String = when {
        b >= 1024 * 1024 -> "%.1f MB".format(java.util.Locale.US, b / 1048576.0)
        b >= 1024 -> "%d KB".format(java.util.Locale.US, b / 1024)
        else -> "$b B"
    }
}
