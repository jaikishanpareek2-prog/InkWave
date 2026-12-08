package com.inkwave.app

/** Pure logic for Translate document: languages, paragraphs, and splitting text into pieces a translation service accepts. */
object TranslateLogic {
    /** [code] is the service code, [tess] the on phone reading code or null. Only languages the saved PDF font can write are targets. */
    class Lang(val code: String, val en: String, val ru: String, val tess: String?)

    val LANGS = listOf(
        Lang("en", "English", "Английский", "eng"),
        Lang("ru", "Russian", "Русский", "rus"),
        Lang("es", "Spanish", "Испанский", null),
        Lang("de", "German", "Немецкий", null),
        Lang("fr", "French", "Французский", null),
        Lang("it", "Italian", "Итальянский", null),
        Lang("pt", "Portuguese", "Португальский", null),
        Lang("tr", "Turkish", "Турецкий", null),
        Lang("pl", "Polish", "Польский", null),
        Lang("uk", "Ukrainian", "Украинский", null)
    )

    fun lang(code: String): Lang? = LANGS.firstOrNull { it.code == code }

    /** Share of letters that are Cyrillic. */
    fun cyrillicShare(text: String): Float {
        var letters = 0
        var cyr = 0
        for (ch in text) if (ch.isLetter()) { letters++; if (ch in 'Ѐ'..'ӿ') cyr++ }
        return if (letters == 0) 0f else cyr.toFloat() / letters
    }

    /** On phone reading language for a page picture when the person chose Auto. */
    fun guessReadCode(sample: String): String = if (cyrillicShare(sample) > 0.3f) "rus" else "eng"

    /**
     * Paragraphs from text with hard line breaks (PDF text or reading results). Blank lines split paragraphs; a single
     * line break inside a paragraph becomes a space unless a short line ends a sentence.
     */
    fun paragraphs(text: String): List<String> {
        val out = ArrayList<String>()
        for (block in text.replace("\r", "").split(Regex("\n\\s*\n"))) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) continue
            val longest = lines.maxOf { it.length }
            val sb = StringBuilder()
            for ((i, l) in lines.withIndex()) {
                sb.append(l)
                if (i < lines.size - 1) {
                    val endsSentence = l.last() in ".!?:;"
                    val short = l.length < longest * 0.6
                    if (endsSentence && short) { out.add(sb.toString()); sb.setLength(0) } else sb.append(' ')
                }
            }
            if (sb.isNotEmpty()) out.add(sb.toString().trim())
        }
        return out
    }

    /** Pieces of at most [max] characters, cut at sentence ends, then spaces. Joining them with a space gives the text back. */
    fun chunk(text: String, max: Int): List<String> {
        val t = text.trim()
        if (t.isEmpty()) return emptyList()
        if (t.length <= max) return listOf(t)
        val out = ArrayList<String>()
        var rest = t
        while (rest.length > max) {
            var cut = -1
            val window = rest.substring(0, max + 1)
            for (i in window.indices.reversed()) {
                if (window[i] in ".!?" && i + 1 < window.length && window[i + 1] == ' ') { cut = i + 1; break }
            }
            if (cut < max / 3) cut = window.lastIndexOf(' ').takeIf { it > 0 } ?: max
            out.add(rest.substring(0, cut).trim())
            rest = rest.substring(cut).trim()
        }
        if (rest.isNotEmpty()) out.add(rest)
        return out
    }

    /** Lines of at most [maxWidth] (as [measure] counts it) from one paragraph. Words wider than a line are cut by letters. */
    fun wrap(paragraph: String, maxWidth: Float, measure: (String) -> Float): List<String> {
        val out = ArrayList<String>()
        var line = ""
        for (word in paragraph.split(Regex("\\s+")).filter { it.isNotEmpty() }) {
            var w = word
            while (measure(w) > maxWidth && w.length > 1) {
                var n = w.length - 1
                while (n > 1 && measure(w.substring(0, n)) > maxWidth) n--
                if (line.isNotEmpty()) { out.add(line); line = "" }
                out.add(w.substring(0, n))
                w = w.substring(n)
            }
            val trial = if (line.isEmpty()) w else "$line $w"
            if (line.isNotEmpty() && measure(trial) > maxWidth) { out.add(line); line = w } else line = trial
        }
        if (line.isNotEmpty()) out.add(line)
        return out
    }

    /** Longest piece each service takes in one request (characters, kept safe for two byte letters). */
    const val MYMEMORY_CHUNK = 240
    const val LIBRE_CHUNK = 3000

    /** The free public service stops after about this many characters a day. */
    const val MYMEMORY_DAILY = 5000

    /** Number of characters that would be sent. */
    fun sendSize(paras: List<String>): Int = paras.sumOf { it.length }

    /** Result of one request to a translation service. */
    class Reply(val text: String?, val error: Int) {
        companion object {
            const val OK = 0
            const val NETWORK = 1
            const val LIMIT = 2
            const val REFUSED = 3
        }
    }
}
