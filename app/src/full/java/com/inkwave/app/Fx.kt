package com.inkwave.app

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Optional currency rates from the European Central Bank via frankfurter.dev. Runs only when the person taps Convert. */
object Fx {
    const val available = true
    class Rate(val value: Double, val date: String)

    fun rate(from: String, to: String): Rate? {
        val f = from.trim().uppercase()
        val t = to.trim().uppercase()
        if (!Regex("[A-Z]{3}").matches(f) || !Regex("[A-Z]{3}").matches(t)) return null
        if (f == t) return Rate(1.0, "")
        var c: HttpURLConnection? = null
        return try {
            c = URL("https://api.frankfurter.dev/v1/latest?base=$f&symbols=$t").openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 8000
            c.setRequestProperty("User-Agent", "InkWave/1.0 (Android; https://github.com/jaikishanpareek2-prog/InkWave)")
            if (c.responseCode != 200) return null
            val j = JSONObject(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
            val v = j.optJSONObject("rates")?.optDouble(t, Double.NaN) ?: Double.NaN
            if (v.isNaN()) null else Rate(v, j.optString("date"))
        } catch (e: Exception) {
            null
        } finally {
            try { c?.disconnect() } catch (e: Exception) { }
        }
    }
}
