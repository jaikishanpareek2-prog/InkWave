package com.inkwave.app

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Optional web lookup for a book (Open Library) or an article (Crossref). Runs only when the person taps it. */
object MetaOnline {
    const val available = true
    private const val UA = "InkWave/1.0 (Android; https://github.com/jaikishanpareek2-prog/InkWave)"

    class Found(val title: String, val author: String, val subject: String, val keywords: String)

    private fun get(url: String): String? {
        var c: HttpURLConnection? = null
        return try {
            c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 8000
            c.setRequestProperty("User-Agent", UA)
            if (c.responseCode != 200) null else c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } catch (e: Exception) {
            null
        } finally {
            try { c?.disconnect() } catch (e: Exception) { }
        }
    }

    fun lookup(id: MetaId.Id): Found? = try {
        if (id.kind == MetaId.Kind.DOI) crossref(id.value) else openLibrary(id.value)
    } catch (e: Exception) {
        null
    }

    private fun crossref(doi: String): Found? {
        val t = get("https://api.crossref.org/works/" + URLEncoder.encode(doi, "UTF-8").replace("%2F", "/")) ?: return null
        val m = JSONObject(t).optJSONObject("message") ?: return null
        val title = m.optJSONArray("title")?.optString(0).orEmpty().trim()
        if (title.isEmpty()) return null
        val au = m.optJSONArray("author")
        val names = ArrayList<String>()
        if (au != null) for (i in 0 until au.length()) {
            val a = au.getJSONObject(i)
            val n = (a.optString("given") + " " + a.optString("family")).trim()
            if (n.isNotEmpty()) names.add(n)
        }
        val container = m.optJSONArray("container-title")?.optString(0).orEmpty().trim()
        val subs = m.optJSONArray("subject")
        val kw = ArrayList<String>()
        if (subs != null) for (i in 0 until subs.length()) kw.add(subs.optString(i))
        return Found(title, names.joinToString(", "), container, kw.joinToString(", "))
    }

    private fun openLibrary(isbn: String): Found? {
        val t = get("https://openlibrary.org/api/books?bibkeys=ISBN:$isbn&format=json&jscmd=data") ?: return null
        val b = JSONObject(t).optJSONObject("ISBN:$isbn") ?: return null
        var title = b.optString("title").trim()
        val sub = b.optString("subtitle").trim()
        if (title.isEmpty()) return null
        if (sub.isNotEmpty()) title = "$title: $sub"
        val names = ArrayList<String>()
        val au = b.optJSONArray("authors")
        if (au != null) for (i in 0 until au.length()) names.add(au.getJSONObject(i).optString("name"))
        val pub = b.optJSONArray("publishers")?.optJSONObject(0)?.optString("name").orEmpty()
        val subs = b.optJSONArray("subjects")
        val kw = ArrayList<String>()
        if (subs != null) for (i in 0 until minOf(subs.length(), 8)) kw.add(subs.getJSONObject(i).optString("name"))
        return Found(title, names.filter { it.isNotEmpty() }.joinToString(", "), pub, kw.joinToString(", "))
    }
}
