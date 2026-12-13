package com.inkwave.app

import android.content.Context

/** Remembers the last few tools the user opened, newest first, so Home can offer them again. */
object RecentTools {
    private const val FILE = "inkwave_home"
    private const val KEY = "recent_tools"
    private const val MAX = 6

    fun load(c: Context): List<Int> = try {
        val raw = c.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, "") ?: ""
        parse(raw).filter { it in TOOLS.indices && (it != 24 || CloudDav.available) && (it != 28 || PackFetch.available) }
    } catch (e: Exception) { emptyList() }

    fun record(c: Context, id: Int) {
        try {
            val p = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            val next = push(parse(p.getString(KEY, "") ?: ""), id, MAX)
            p.edit().putString(KEY, next.joinToString(",")).apply()
        } catch (e: Exception) {}
    }

    internal fun parse(raw: String): List<Int> = raw.split(",").mapNotNull { it.trim().toIntOrNull() }

    internal fun push(old: List<Int>, id: Int, max: Int): List<Int> = (listOf(id) + old.filter { it != id }).take(max)
}
