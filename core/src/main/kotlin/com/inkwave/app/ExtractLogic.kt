package com.inkwave.app

/** Pure rules for Extract: names of saved pictures and which pictures are worth saving. */
object ExtractLogic {
    const val MIN_SIDE = 24
    const val MAX_IMAGES = 3000

    /** Name of the [n]th picture (1 based) found on [page] (1 based), like page003_02.jpg. */
    fun imageName(page: Int, n: Int, ext: String): String =
        "page" + page.toString().padStart(3, '0') + "_" + n.toString().padStart(2, '0') + "." + ext

    /** Tiny pictures (lines, dots, spacers) are not saved. */
    fun worthSaving(w: Int, h: Int): Boolean = w >= MIN_SIDE && h >= MIN_SIDE

    /** A file name safe for a zip or a file: letters, digits and a few signs; never empty. */
    fun safeBase(name: String): String {
        val s = name.replace(Regex("[^A-Za-z0-9А-Яа-яЁё._-]+"), "_").trim('_', '.')
        return s.ifEmpty { "document" }
    }
}
