package com.inkwave.app

import android.content.Context

/** Remembers how often each tool is opened, so Home can show the most used ones first. */
object RecentTools {
    private const val FILE = "inkwave_home"
    private const val KEY = "tool_counts"
    private val DEFAULTS = listOf(4, 6, 9, 0, 11, 1)

    fun top(c: Context, n: Int): List<Int> = try {
        val raw = c.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, "") ?: ""
        ToolUsageLogic.top(raw, n, DEFAULTS) { it in TOOLS.indices && (it != 24 || CloudDav.available) && (it != 28 || PackFetch.available) }
    } catch (e: Exception) { DEFAULTS.take(n) }

    fun record(c: Context, id: Int) {
        try {
            val p = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            p.edit().putString(KEY, ToolUsageLogic.record(p.getString(KEY, "") ?: "", id)).apply()
        } catch (e: Exception) {}
    }
}
