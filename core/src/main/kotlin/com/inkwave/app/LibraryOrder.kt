package com.inkwave.app

class ScanItem(val id: String, var name: String, val created: Long, val pages: Int)

/** How the scan list is ordered. The number is what is saved in the settings. */
enum class LibSort(val code: Int) {
    NEWEST(0), OLDEST(1), NAME(2), NAME_DESC(3), PAGES(4);

    companion object {
        fun of(code: Int): LibSort = values().firstOrNull { it.code == code } ?: NEWEST
    }

    fun comparator(): Comparator<ScanItem> = when (this) {
        NEWEST -> compareByDescending<ScanItem> { it.created }
        OLDEST -> compareBy<ScanItem> { it.created }
        NAME -> Comparator { a, b -> String.CASE_INSENSITIVE_ORDER.compare(a.name, b.name) }
        NAME_DESC -> Comparator { a, b -> String.CASE_INSENSITIVE_ORDER.compare(b.name, a.name) }
        PAGES -> compareByDescending<ScanItem> { it.pages }.thenByDescending { it.created }
    }
}

/** Small labels you put on scans. Pure logic, so it can be tested without a phone. */
object LibTags {
    const val MAX_LEN = 24

    /** One tag from what the user typed: no hash sign, no odd spaces, lower case, not too long. Empty means not valid. */
    fun clean(raw: String): String {
        val t = raw.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim().trimStart('#').trim()
        val one = t.split(' ').filter { it.isNotEmpty() }.joinToString(" ").lowercase()
        return if (one.length > MAX_LEN) one.substring(0, MAX_LEN).trim() else one
    }

    /** Every tag in use with how many scans carry it, most used first, then A to Z. */
    fun counts(tags: Map<String, Set<String>>): List<Pair<String, Int>> {
        val m = LinkedHashMap<String, Int>()
        for (set in tags.values) for (t in set) m[t] = (m[t] ?: 0) + 1
        return m.entries.map { it.key to it.value }
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
    }

    /** True when every scan in [ids] has the tag. */
    fun allHave(tags: Map<String, Set<String>>, ids: List<String>, tag: String): Boolean =
        ids.isNotEmpty() && ids.all { tags[it]?.contains(tag) == true }

    /** Adds the tag to every scan in [ids], or takes it off all of them. Scans left with no tags are dropped from the map. */
    fun set(tags: MutableMap<String, LinkedHashSet<String>>, ids: List<String>, tag: String, on: Boolean) {
        if (tag.isEmpty()) return
        for (id in ids) {
            if (on) {
                tags.getOrPut(id) { LinkedHashSet() }.add(tag)
            } else {
                val s = tags[id] ?: continue
                s.remove(tag)
                if (s.isEmpty()) tags.remove(id)
            }
        }
    }

    /** Removes a tag from every scan. */
    fun removeEverywhere(tags: MutableMap<String, LinkedHashSet<String>>, tag: String) {
        for (id in tags.keys.toList()) set(tags, listOf(id), tag, false)
    }
}
