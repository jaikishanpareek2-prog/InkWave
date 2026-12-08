package com.inkwave.app

/** Pure logic for Read aloud: splitting text into sentences a voice can say one by one, and joining WAV audio parts. */
object ReadAloudLogic {
    const val MAX_SENTENCE = 350

    private val abbreviations = setOf(
        "dr", "mr", "mrs", "ms", "prof", "etc", "vs", "fig", "no", "st", "jr", "sr", "inc", "ltd",
        "г", "гг", "т.е", "т.д", "т.п", "др", "см", "рис", "ул", "им", "руб", "тыс", "млн", "проф", "стр", "напр"
    )

    private fun isAbbreviation(before: String): Boolean {
        val word = before.trimEnd('.', '!', '?', '…').split(Regex("\\s+")).lastOrNull().orEmpty().trimStart('(', '"', '«', '“')
        if (word.length == 1 && word[0].isLetter()) return true
        return word.lowercase() in abbreviations
    }

    /** Sentences in reading order, none longer than [max] characters. */
    fun sentences(text: String, max: Int = MAX_SENTENCE): List<String> {
        val out = ArrayList<String>()
        for (para in TranslateLogic.paragraphs(text)) {
            val p = para.replace(Regex("\\s+"), " ").trim()
            var start = 0
            var i = 0
            while (i < p.length) {
                val ch = p[i]
                if (ch == '.' || ch == '!' || ch == '?' || ch == '…') {
                    var j = i + 1
                    while (j < p.length && (p[j] == '.' || p[j] == '!' || p[j] == '?' || p[j] in ")\"'»”")) j++
                    val atEnd = j >= p.length
                    val next = if (!atEnd && p[j] == ' ' && j + 1 < p.length) p[j + 1] else ' '
                    val startsNew = atEnd || (p[j] == ' ' && (next.isUpperCase() || next.isDigit() || next in "\"'«“(—-"))
                    if (startsNew && !(ch == '.' && isAbbreviation(p.substring(start, i + 1)))) {
                        add(out, p.substring(start, j), max)
                        start = j
                    }
                    i = j
                } else i++
            }
            if (start < p.length) add(out, p.substring(start), max)
        }
        return out
    }

    private fun add(out: MutableList<String>, s: String, max: Int) {
        var rest = s.trim()
        while (rest.length > max) {
            var cut = -1
            for (sep in listOf("; ", ", ", ": ", " — ", " ")) {
                val k = rest.lastIndexOf(sep, max)
                if (k > max / 3) { cut = k + sep.length; break }
            }
            if (cut < 0) cut = max
            out.add(rest.substring(0, cut).trim())
            rest = rest.substring(cut).trim()
        }
        if (rest.isNotEmpty()) out.add(rest)
    }

    /** Speech rates for the speed chips. */
    val RATES = floatArrayOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

    // ---- WAV ----

    class WavFmt(val audioFormat: Int, val channels: Int, val sampleRate: Int, val bits: Int)

    class WavInfo(val fmt: WavFmt, val dataOffset: Int, val dataLen: Int)

    private fun le32(b: ByteArray, o: Int): Long =
        (b[o].toLong() and 0xFF) or ((b[o + 1].toLong() and 0xFF) shl 8) or ((b[o + 2].toLong() and 0xFF) shl 16) or ((b[o + 3].toLong() and 0xFF) shl 24)

    private fun le16(b: ByteArray, o: Int): Int = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)

    /** Where the sound data of a WAV file is, or null when it is not a usable WAV. A data length that is too large is cut to the file. */
    fun parseWav(b: ByteArray): WavInfo? {
        if (b.size < 44 || String(b, 0, 4, Charsets.ISO_8859_1) != "RIFF" || String(b, 8, 4, Charsets.ISO_8859_1) != "WAVE") return null
        var pos = 12
        var fmt: WavFmt? = null
        while (pos + 8 <= b.size) {
            val id = String(b, pos, 4, Charsets.ISO_8859_1)
            val len = le32(b, pos + 4)
            val body = pos + 8
            if (id == "fmt " && body + 16 <= b.size) {
                fmt = WavFmt(le16(b, body), le16(b, body + 2), le32(b, body + 4).toInt(), le16(b, body + 14))
            } else if (id == "data") {
                val f = fmt ?: return null
                val avail = (b.size - body).toLong()
                val n = if (len > avail || len == 0xFFFFFFFFL) avail else len
                return WavInfo(f, body, n.toInt())
            }
            pos = body + len.toInt() + (len.toInt() and 1)
            if (len < 0 || pos < 0) return null
        }
        return null
    }

    /** The 44 byte header of a WAV file holding [dataLen] bytes of sound. */
    fun wavHeader(f: WavFmt, dataLen: Long): ByteArray {
        val h = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray(Charsets.ISO_8859_1)); h.putInt((36 + dataLen).toInt())
        h.put("WAVE".toByteArray(Charsets.ISO_8859_1))
        h.put("fmt ".toByteArray(Charsets.ISO_8859_1)); h.putInt(16)
        h.putShort(f.audioFormat.toShort()); h.putShort(f.channels.toShort())
        h.putInt(f.sampleRate); h.putInt(f.sampleRate * f.channels * f.bits / 8)
        h.putShort((f.channels * f.bits / 8).toShort()); h.putShort(f.bits.toShort())
        h.put("data".toByteArray(Charsets.ISO_8859_1)); h.putInt(dataLen.toInt())
        return h.array()
    }
}
