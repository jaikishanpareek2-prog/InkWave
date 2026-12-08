package com.inkwave.app

import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Optional translation of text the person chose to translate. Two ways, both without any limit:
 * on the phone (ML Kit, each language pack is downloaded once, then it works offline), or the person's own LibreTranslate compatible server.
 */
object TranslateOnline {
    const val available = true
    const val ENGINE_OWN = 1
    const val ENGINE_OFFLINE = 2
    private const val AGENT = "InkWave/1.0 (Android; https://github.com/jaikishanpareek2-prog/InkWave)"

    fun translate(text: String, from: String, to: String, engine: Int, server: String, key: String): TranslateLogic.Reply {
        if (text.isBlank()) return TranslateLogic.Reply("", TranslateLogic.Reply.OK)
        if (engine == ENGINE_OFFLINE) return offline(text, from, to)
        return if (engine == ENGINE_OWN) own(text, from, to, server, key) else offline(text, from, to)
    }

    private fun own(text: String, from: String, to: String, server: String, key: String): TranslateLogic.Reply {
        var base = server.trim().trimEnd('/')
        if (base.isEmpty()) return TranslateLogic.Reply(null, TranslateLogic.Reply.REFUSED)
        if (!base.startsWith("https://") && !base.startsWith("http://")) base = "https://$base"
        var c: HttpURLConnection? = null
        return try {
            c = URL("$base/translate").openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 10000
            c.readTimeout = 30000
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("User-Agent", AGENT)
            val body = JSONObject().put("q", text).put("source", from).put("target", to).put("format", "text")
            if (key.isNotBlank()) body.put("api_key", key.trim())
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            if (code == 429) return TranslateLogic.Reply(null, TranslateLogic.Reply.LIMIT)
            if (code == 400 || code == 401 || code == 403) return TranslateLogic.Reply(null, TranslateLogic.Reply.REFUSED)
            if (code != 200) return TranslateLogic.Reply(null, TranslateLogic.Reply.NETWORK)
            val j = JSONObject(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
            val out = j.optString("translatedText")
            if (out.isEmpty()) TranslateLogic.Reply(null, TranslateLogic.Reply.REFUSED) else TranslateLogic.Reply(out, TranslateLogic.Reply.OK)
        } catch (e: Exception) {
            TranslateLogic.Reply(null, TranslateLogic.Reply.NETWORK)
        } finally {
            try { c?.disconnect() } catch (e: Exception) { }
        }
    }

    private val offlineTr = HashMap<String, Translator>()

    private fun offline(text: String, from: String, to: String): TranslateLogic.Reply {
        return try {
            val src = if (from == "auto") (if (TranslateLogic.cyrillicShare(text) > 0.3f) "ru" else "en") else from
            if (src == to) return TranslateLogic.Reply(text, TranslateLogic.Reply.OK)
            val t = synchronized(offlineTr) {
                offlineTr.getOrPut("$src>$to") {
                    Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(src).setTargetLanguage(to).build())
                }
            }
            Tasks.await(t.downloadModelIfNeeded(DownloadConditions.Builder().build()))
            TranslateLogic.Reply(Tasks.await(t.translate(text)), TranslateLogic.Reply.OK)
        } catch (e: Exception) {
            TranslateLogic.Reply(null, TranslateLogic.Reply.NETWORK)
        }
    }

    private fun unescape(s: String): String =
        s.replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
}
