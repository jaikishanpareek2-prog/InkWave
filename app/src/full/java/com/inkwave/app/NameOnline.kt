package com.inkwave.app

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Optional spelling check of a scan name with the public LanguageTool service. Only the short name is sent, never the page. */
object NameOnline {
    const val available = true

    fun check(text: String, ru: Boolean): List<NamePolish.Edit>? {
        if (text.isBlank() || text.length > 120) return null
        var c: HttpURLConnection? = null
        return try {
            c = URL("https://api.languagetool.org/v2/check").openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 8000
            c.readTimeout = 8000
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            c.setRequestProperty("User-Agent", "InkWave/1.0 (Android; https://github.com/jaikishanpareek2-prog/InkWave)")
            val body = "language=" + (if (ru) "ru-RU" else "en-US") + "&text=" + URLEncoder.encode(text, "UTF-8")
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (c.responseCode != 200) return null
            val j = JSONObject(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
            val ms = j.optJSONArray("matches") ?: return emptyList()
            val out = ArrayList<NamePolish.Edit>()
            for (i in 0 until ms.length()) {
                val m = ms.getJSONObject(i)
                val rep = m.optJSONArray("replacements")?.optJSONObject(0)?.optString("value").orEmpty()
                val type = m.optJSONObject("rule")?.optString("issueType").orEmpty()
                out.add(NamePolish.Edit(m.optInt("offset"), m.optInt("length"), rep, type == "misspelling"))
            }
            out
        } catch (e: Exception) {
            null
        } finally {
            try { c?.disconnect() } catch (e: Exception) { }
        }
    }
}
