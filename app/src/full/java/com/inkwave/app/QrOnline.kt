package com.inkwave.app

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Optional online helpers for scanned codes. They run only when the person taps them.
 * Product lookup sends the barcode number to Open Food Facts (open data). Link check only follows redirects.
 */
object QrOnline {
    const val available = true
    private const val UA = "InkWave/1.0 (Android; https://github.com/jaikishanpareek2-prog/InkWave)"

    class Product(val name: String, val brand: String, val quantity: String, val grade: String, val ingredients: String)
    class Link(val finalUrl: String, val hops: Int, val status: Int)

    fun product(code: String): Product? {
        if (!code.all { it.isDigit() } || code.length !in 6..14) return null
        var c: HttpURLConnection? = null
        try {
            val u = URL("https://world.openfoodfacts.org/api/v2/product/$code.json?fields=product_name,brands,quantity,nutriscore_grade,ingredients_text")
            c = u.openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 8000
            c.setRequestProperty("User-Agent", UA)
            if (c.responseCode != 200) return null
            val text = c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            val j = JSONObject(text)
            if (j.optInt("status", 0) != 1) return null
            val p = j.optJSONObject("product") ?: return null
            val name = p.optString("product_name").trim()
            if (name.isEmpty()) return null
            return Product(
                name, p.optString("brands").trim(), p.optString("quantity").trim(),
                p.optString("nutriscore_grade").trim().uppercase(), p.optString("ingredients_text").trim()
            )
        } catch (e: Exception) {
            return null
        } finally {
            try { c?.disconnect() } catch (e: Exception) { }
        }
    }

    /** Follows redirects by hand (up to 6) and reports where the link really ends. */
    fun follow(url: String): Link? {
        var cur = url
        var hops = 0
        while (hops <= 6) {
            var c: HttpURLConnection? = null
            try {
                c = URL(cur).openConnection() as HttpURLConnection
                c.instanceFollowRedirects = false
                c.connectTimeout = 7000
                c.readTimeout = 7000
                c.requestMethod = "HEAD"
                c.setRequestProperty("User-Agent", UA)
                val code = c.responseCode
                if (code in 300..399) {
                    val loc = c.getHeaderField("Location") ?: return Link(cur, hops, code)
                    cur = URL(URL(cur), loc).toString()
                    hops++
                    continue
                }
                return Link(cur, hops, code)
            } catch (e: Exception) {
                return null
            } finally {
                try { c?.disconnect() } catch (e: Exception) { }
            }
        }
        return Link(cur, hops, 310)
    }
}
