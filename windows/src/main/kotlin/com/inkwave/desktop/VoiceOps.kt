package com.inkwave.desktop

import com.inkwave.app.TranslateLogic
import org.apache.pdfbox.Loader
import org.apache.pdfbox.text.PDFTextStripper
import java.io.File

/** Read aloud with the voices Windows already has, and online translation through the person's own LibreTranslate server. */
object VoiceOps {
    fun pdfText(src: File, from: Int = 0, to: Int = Int.MAX_VALUE): String = Loader.loadPDF(src).use { d ->
        val s = PDFTextStripper(); s.sortByPosition = true
        s.startPage = from + 1; s.endPage = minOf(to + 1, d.numberOfPages)
        s.getText(d)
    }

    /** The PowerShell lines. Everything the person typed goes through files, never into the command. */
    fun script(textFile: File, rate: Int, lang: String, wav: File?): String = buildString {
        appendLine("Add-Type -AssemblyName System.Speech")
        appendLine("\$s = New-Object System.Speech.Synthesis.SpeechSynthesizer")
        appendLine("\$s.Rate = ${rate.coerceIn(-5, 5)}")
        appendLine("\$v = \$s.GetInstalledVoices() | Where-Object { \$_.Enabled -and \$_.VoiceInfo.Culture.TwoLetterISOLanguageName -eq '${if (lang == "ru") "ru" else "en"}' } | Select-Object -First 1")
        appendLine("if (\$v) { \$s.SelectVoice(\$v.VoiceInfo.Name) }")
        if (wav != null) appendLine("\$s.SetOutputToWaveFile(\$env:INKWAVE_WAV)")
        appendLine("\$t = [System.IO.File]::ReadAllText(\$env:INKWAVE_TEXT, [System.Text.Encoding]::UTF8)")
        appendLine("\$s.Speak(\$t)")
        appendLine("\$s.Dispose()")
    }

    fun start(text: String, rate: Int, wav: File?): Process {
        val lang = if (TranslateLogic.cyrillicShare(text) > 0.3f) "ru" else "en"
        val dir = java.nio.file.Files.createTempDirectory("ink_say").toFile()
        val t = File(dir, "t.txt").also { it.writeText(text, Charsets.UTF_8) }
        val ps = File(dir, "s.ps1").also { it.writeText("\uFEFF" + script(t, rate, lang, wav), Charsets.UTF_8) }
        val p = ProcessBuilder("powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", ps.absolutePath).redirectErrorStream(true).also { pb ->
            pb.environment()["INKWAVE_TEXT"] = t.absolutePath
            if (wav != null) pb.environment()["INKWAVE_WAV"] = wav.absolutePath
        }.start()
        Thread { try { p.inputStream.readAllBytes(); p.waitFor() } catch (e: Exception) { } finally { dir.deleteRecursively() } }.also { it.isDaemon = true }.start()
        return p
    }

    // ---------- translate ----------
    private fun jsonEsc(s: String): String = buildString {
        for (c in s) when {
            c == '"' -> append("\\\""); c == '\\' -> append("\\\\"); c == '\n' -> append("\\n"); c == '\r' -> {}; c == '\t' -> append("\\t")
            c < ' ' -> append(String.format("\\u%04x", c.code)); else -> append(c)
        }
    }

    /** Reads "translatedText" from a LibreTranslate answer. */
    fun readTranslated(json: String): String? {
        val i = json.indexOf("\"translatedText\"")
        if (i < 0) return null
        var k = json.indexOf('"', json.indexOf(':', i) + 1)
        if (k < 0) return null
        k++
        val sb = StringBuilder()
        while (k < json.length) {
            val c = json[k]
            if (c == '"') return sb.toString()
            if (c == '\\' && k + 1 < json.length) {
                when (val n = json[k + 1]) {
                    'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'r' -> {}
                    'u' -> { sb.append(json.substring(k + 2, minOf(k + 6, json.length)).toIntOrNull(16)?.toChar() ?: '?'); k += 4 }
                    else -> sb.append(n)
                }
                k += 2
            } else { sb.append(c); k++ }
        }
        return null
    }

    fun requestBody(text: String, from: String, to: String, key: String): String =
        "{\"q\":\"${jsonEsc(text)}\",\"source\":\"${jsonEsc(from)}\",\"target\":\"${jsonEsc(to)}\",\"format\":\"text\"" + (if (key.isNotBlank()) ",\"api_key\":\"${jsonEsc(key.trim())}\"" else "") + "}"

    fun translateChunk(server: String, text: String, from: String, to: String, key: String): TranslateLogic.Reply {
        var base = server.trim().trimEnd('/')
        if (base.isEmpty()) return TranslateLogic.Reply(null, TranslateLogic.Reply.REFUSED)
        if (!base.contains("://")) base = "https://$base"
        if (!com.inkwave.app.DavParse.allowed(base)) return TranslateLogic.Reply(null, TranslateLogic.Reply.REFUSED)
        return try {
            val req = java.net.http.HttpRequest.newBuilder(java.net.URI("$base/translate")).timeout(java.time.Duration.ofSeconds(60))
                .header("Content-Type", "application/json").header("User-Agent", "InkWave-Windows/1.0")
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString(requestBody(text, from, to, key), Charsets.UTF_8)).build()
            val r = java.net.http.HttpClient.newHttpClient().send(req, java.net.http.HttpResponse.BodyHandlers.ofString(Charsets.UTF_8))
            when (r.statusCode()) {
                200 -> readTranslated(r.body())?.let { TranslateLogic.Reply(it, TranslateLogic.Reply.OK) } ?: TranslateLogic.Reply(null, TranslateLogic.Reply.REFUSED)
                429 -> TranslateLogic.Reply(null, TranslateLogic.Reply.LIMIT)
                400, 401, 403 -> TranslateLogic.Reply(null, TranslateLogic.Reply.REFUSED)
                else -> TranslateLogic.Reply(null, TranslateLogic.Reply.NETWORK)
            }
        } catch (e: Exception) { TranslateLogic.Reply(null, TranslateLogic.Reply.NETWORK) }
    }

    /** Translates a whole text paragraph by paragraph. Returns the pieces or the first error. */
    fun translateAll(server: String, text: String, from: String, to: String, key: String, onProgress: (Int, Int) -> Unit): Pair<String?, Int> {
        val paras = TranslateLogic.paragraphs(text)
        val pieces = paras.flatMap { TranslateLogic.chunk(it, TranslateLogic.LIBRE_CHUNK) }
        val out = StringBuilder()
        for ((i, p) in pieces.withIndex()) {
            onProgress(i + 1, pieces.size)
            val r = translateChunk(server, p, from, to, key)
            if (r.text == null) return null to r.error
            out.append(r.text).append("\n\n")
        }
        return out.toString().trim() to TranslateLogic.Reply.OK
    }

    /** Translated text as a PDF with simple wrapped pages. */
    fun textToPdf(text: String, out: File) {
        org.apache.pdfbox.pdmodel.PDDocument().use { doc ->
            val font = StampOps.font(doc)
            val w = org.apache.pdfbox.pdmodel.common.PDRectangle.A4
            var cs: org.apache.pdfbox.pdmodel.PDPageContentStream? = null
            var y = 0f
            fun fresh() { cs?.close(); val p = org.apache.pdfbox.pdmodel.PDPage(w); doc.addPage(p); cs = org.apache.pdfbox.pdmodel.PDPageContentStream(doc, p); y = w.height - 56f }
            fresh()
            for (para in text.split("\n\n")) {
                val lines = TranslateLogic.wrap(StampOps.safe(font, para.replace('\n', ' ')), w.width - 112f) { font.getStringWidth(it) / 1000f * 11f }
                for (l in lines) {
                    if (y < 56f) fresh()
                    cs!!.beginText(); cs!!.setFont(font, 11f); cs!!.newLineAtOffset(56f, y); cs!!.showText(l); cs!!.endText(); y -= 14f
                }
                y -= 8f
            }
            cs?.close()
            doc.save(out)
        }
    }
}
