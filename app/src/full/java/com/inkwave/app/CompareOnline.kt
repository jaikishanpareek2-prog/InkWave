package com.inkwave.app

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Optional short written summary of the changes between two files, from a chat service the person sets up
 * (any OpenAI compatible server and key). Only the list of changed lines is sent, never the pages.
 */
object CompareOnline {
    const val available = true

    fun summarize(changes: String, ru: Boolean, server: String, key: String, model: String): TranslateLogic.Reply {
        var base = server.trim().trimEnd('/')
        if (base.isEmpty() || model.isBlank()) return TranslateLogic.Reply(null, TranslateLogic.Reply.REFUSED)
        if (!base.startsWith("https://") && !base.startsWith("http://")) base = "https://$base"
        var c: HttpURLConnection? = null
        return try {
            c = URL("$base/chat/completions").openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 10000
            c.readTimeout = 60000
            c.setRequestProperty("Content-Type", "application/json")
            if (key.isNotBlank()) c.setRequestProperty("Authorization", "Bearer " + key.trim())
            val sys = "You compare two versions of a document. You get the list of changed passages. Write a short plain summary of what changed " +
                "(at most 8 short lines). Use only what the list says and do not invent anything. Answer in " + (if (ru) "Russian." else "English.")
            val msgs = JSONArray()
                .put(JSONObject().put("role", "system").put("content", sys))
                .put(JSONObject().put("role", "user").put("content", changes.take(8000)))
            val body = JSONObject().put("model", model.trim()).put("messages", msgs).put("temperature", 0.2)
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            if (code == 429) return TranslateLogic.Reply(null, TranslateLogic.Reply.LIMIT)
            if (code == 400 || code == 401 || code == 403 || code == 404) return TranslateLogic.Reply(null, TranslateLogic.Reply.REFUSED)
            if (code != 200) return TranslateLogic.Reply(null, TranslateLogic.Reply.NETWORK)
            val j = JSONObject(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
            val out = j.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content").orEmpty().trim()
            if (out.isEmpty()) TranslateLogic.Reply(null, TranslateLogic.Reply.REFUSED) else TranslateLogic.Reply(out, TranslateLogic.Reply.OK)
        } catch (e: Exception) {
            TranslateLogic.Reply(null, TranslateLogic.Reply.NETWORK)
        } finally {
            try { c?.disconnect() } catch (e: Exception) { }
        }
    }
}
