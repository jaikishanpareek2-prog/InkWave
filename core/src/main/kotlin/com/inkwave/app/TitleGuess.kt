package com.inkwave.app

/** Picks a short readable title from the first lines of recognised text. Pure. */
object TitleGuess {
    // Picks a short, readable title from the first lines of the recognized text. Returns null when nothing looks like a title.
    fun titleFrom(text: String): String? {
        val lines = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.take(12)
        for (raw in lines) {
            val s = raw.replace(Regex("\\s+"), " ").trim(' ', '.', ',', ':', ';', '-', '_', '|', '*', '#')
            if (s.length < 4) continue
            val letters = s.count { it.isLetter() }
            if (letters < 3) continue
            if (letters * 100 / s.length < 60) continue
            val words = s.split(' ').filter { it.isNotEmpty() }
            if (words.size > 12) continue
            val short = words.take(5).joinToString(" ")
            val cut = if (short.length > 36) short.substring(0, 36).trimEnd() else short
            return cut.replaceFirstChar { it.uppercase() }
        }
        return null
    }
}
