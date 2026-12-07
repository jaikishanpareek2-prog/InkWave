package com.inkwave.app

import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** Downloads one pinned pack to [tmp]. The caller checks the SHA-256 before using it. */
object PackFetch {
    const val available = true

    fun download(p: ModelPacks.Pack, tmp: File, progress: (Long) -> Unit, cancelled: () -> Boolean): Boolean {
        var c: HttpURLConnection? = null
        return try {
            c = URL(p.url).openConnection() as HttpURLConnection
            c.connectTimeout = 15000
            c.readTimeout = 20000
            c.setRequestProperty("User-Agent", "InkWave/1.0 (Android; https://github.com/jaikishanpareek2-prog/InkWave)")
            if (c.responseCode != 200) return false
            var total = 0L
            c.inputStream.use { s ->
                FileOutputStream(tmp).use { o ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        if (cancelled()) return false
                        val n = s.read(buf)
                        if (n < 0) break
                        o.write(buf, 0, n)
                        total += n
                        progress(total)
                        if (total > p.size + 1024) return false
                    }
                }
            }
            true
        } catch (e: Exception) {
            false
        } finally {
            try { c?.disconnect() } catch (e: Exception) { }
        }
    }
}
