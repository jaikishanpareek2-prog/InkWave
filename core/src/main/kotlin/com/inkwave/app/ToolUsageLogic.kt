package com.inkwave.app

/**
 * Counts how often each tool is opened and picks the most used ones for Home.
 * The counts are kept as one text value: "id:count,id:count".
 */
object ToolUsageLogic {
    private const val CAP = 100_000

    fun parse(raw: String): Map<Int, Int> {
        val out = LinkedHashMap<Int, Int>()
        for (part in raw.split(",")) {
            val bits = part.split(":")
            if (bits.size != 2) continue
            val id = bits[0].trim().toIntOrNull() ?: continue
            val n = bits[1].trim().toIntOrNull() ?: continue
            if (id < 0 || n <= 0) continue
            out[id] = minOf(n, CAP)
        }
        return out
    }

    fun write(counts: Map<Int, Int>): String = counts.entries.joinToString(",") { it.key.toString() + ":" + it.value }

    fun record(raw: String, id: Int): String {
        val m = LinkedHashMap(parse(raw))
        m[id] = minOf((m[id] ?: 0) + 1, CAP)
        return write(m)
    }

    /**
     * The `n` tools to show: the most used first, then the defaults to fill the rest.
     * Ids that are not allowed (for example a tool missing in this version) are skipped.
     */
    fun top(raw: String, n: Int, defaults: List<Int>, allowed: (Int) -> Boolean): List<Int> {
        val used = parse(raw).entries
            .filter { allowed(it.key) }
            .sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key })
            .map { it.key }
        val out = ArrayList<Int>()
        for (id in used) if (out.size < n && id !in out) out.add(id)
        for (id in defaults) if (out.size < n && id !in out && allowed(id)) out.add(id)
        return out
    }
}
