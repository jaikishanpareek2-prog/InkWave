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
 * Optional translation of text the person chose to translate. Two services: the free public MyMemory service,
 * or the person's own LibreTranslate compatible server (with an optional key). Only the text of the pieces is sent.
 */
object TranslateOnline {
    const val available = true
    const val ENGINE_PUBLIC = 0
    const val ENGINE_OWN = 1
    const val ENGINE_OFFLINE = 2
    const val ENGINE_GOOGLE = 3
    private const val AGENT = "InkWave/1.0 (Android; https://github.com/jaikishanpareek2-prog/InkWave)"

    fun translate(text: String, from: String, to: String, engine: Int, server: String, key: String): TranslateLogic.Reply {
        if (text.isBlank()) return TranslateLogic.Reply("", TranslateLogic.Reply.OK)
        if (engine == ENGINE_GOOGLE) return google(text, from, to)
        if (engine == ENGINE_OFFLINE) return offline(text, from, to)
        return if (engine == ENGINE_OWN) own(text, from, to, server, key) else publicService(text, from, to)
    }

    private fun publicService(text: String, from: String, to: String): TranslateLogic.Reply {
        var c: HttpURLConnection? = null
        return try {
            val pair = (if (from == "auto") "Autodetect" else from) + "|" + to
            val url = "https://api.mymemory.translated.net/get?q=" + URLEncoder.encode(text, "UTF-8") + "&langpair=" + URLEncoder.encode(pair, "UTF-8")
            c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 10000
            c.readTimeout = 15000
            c.setRequestProperty("User-Agent", AGENT)
            val code = c.responseCode
            if (code == 429) return TranslateLogic.Reply(null, TranslateLogic.Reply.LIMIT)
            if (code != 200) return TranslateLogic.Reply(null, TranslateLogic.Reply.NETWORK)
            val j = JSONObject(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
            val out = j.optJSONObject("responseData")?.optString("translatedText").orEmpty()
            if (j.optBoolean("quotaFinished", false) || out.contains("MYMEMORY WARNING", ignoreCase = true) || j.optInt("responseStatus", 200) == 429)
                return TranslateLogic.Reply(null, TranslateLogic.Reply.LIMIT)
            if (j.optInt("responseStatus", 200) != 200 || out.isEmpty()) return TranslateLogic.Reply(null, TranslateLogic.Reply.REFUSED)
            TranslateLogic.Reply(unescape(out), TranslateLogic.Reply.OK)
        } catch (e: Exception) {
            TranslateLogic.Reply(null, TranslateLogic.Reply.NETWORK)
        } finally {
            try { c?.disconnect() } catch (e: Exception) { }
        }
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

    private fun google(text: String, from: String, to: String): TranslateLogic.Reply {
        var c: HttpURLConnection? = null
        return try {
            c = URL("https://translate.googleapis.com/translate_a/single").openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 10000
            c.readTimeout = 20000
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            c.setRequestProperty("User-Agent", AGENT)
            val body = "client=gtx&dt=t&sl=" + URLEncoder.encode(from, "UTF-8") + "&tl=" + URLEncoder.encode(to, "UTF-8") + "&q=" + URLEncoder.encode(text, "UTF-8")
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            if (code == 429) return TranslateLogic.Reply(null, TranslateLogic.Reply.LIMIT)
            if (code != 200) return TranslateLogic.Reply(null, TranslateLogic.Reply.NETWORK)
            val arr = JSONArray(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
            val segs = arr.optJSONArray(0) ?: return TranslateLogic.Reply(null, TranslateLogic.Reply.REFUSED)
            val sb = StringBuilder()
            for (i in 0 until segs.length()) sb.append(segs.optJSONArray(i)?.optString(0) ?: "")
            if (sb.isEmpty()) TranslateLogic.Reply(null, TranslateLogic.Reply.REFUSED) else TranslateLogic.Reply(sb.toString(), TranslateLogic.Reply.OK)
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
