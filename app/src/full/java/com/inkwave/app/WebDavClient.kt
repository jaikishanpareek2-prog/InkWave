package com.inkwave.app

import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.source
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.util.concurrent.TimeUnit

/** Talks WebDAV with the saved login. Every call is made on a background thread by the caller. */
object WebDavClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    class Fail(val code: Int) : IOException("http $code")

    private const val BODY = """<?xml version="1.0"?><d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/><d:getcontentlength/><d:getlastmodified/></d:prop></d:propfind>"""

    private fun req(cfg: DavSecret.Config, url: String): Request.Builder =
        Request.Builder().url(url).header("Authorization", Credentials.basic(cfg.user, cfg.pass, Charsets.UTF_8)).header("User-Agent", "InkWave/1.0")

    /** Entries of the folder at [url] (one level). Throws [Fail] with the answer code or IOException with no connection. */
    fun list(cfg: DavSecret.Config, url: String): List<DavEntry> {
        val r = req(cfg, url).method("PROPFIND", BODY.toRequestBody("application/xml".toMediaType())).header("Depth", "1").build()
        http.newCall(r).execute().use { res ->
            if (res.code != 207) throw Fail(res.code)
            val bytes = res.body?.bytes() ?: throw Fail(500)
            return DavParse.parse(bytes, URI(url).path ?: "/")
        }
    }

    /** True when the folder answers. */
    fun check(cfg: DavSecret.Config, url: String): Int {
        val r = req(cfg, url).method("PROPFIND", BODY.toRequestBody("application/xml".toMediaType())).header("Depth", "0").build()
        http.newCall(r).execute().use { res -> return res.code }
    }

    fun download(cfg: DavSecret.Config, url: String, out: File, maxBytes: Long = 200L * 1024 * 1024) {
        http.newCall(req(cfg, url).get().build()).execute().use { res ->
            if (!res.isSuccessful) throw Fail(res.code)
            val body = res.body ?: throw Fail(500)
            if (body.contentLength() > maxBytes) throw Fail(413)
            FileOutputStream(out).use { o ->
                var total = 0L
                val buf = ByteArray(64 * 1024)
                body.byteStream().use { i ->
                    while (true) {
                        val n = i.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > maxBytes) throw Fail(413)
                        o.write(buf, 0, n)
                    }
                }
            }
        }
    }

    fun upload(cfg: DavSecret.Config, url: String, input: InputStream, size: Long) {
        val body = object : RequestBody() {
            override fun contentType() = "application/pdf".toMediaType()
            override fun contentLength() = size
            override fun writeTo(sink: BufferedSink) {
                input.source().use { sink.writeAll(it) }
            }
        }
        http.newCall(req(cfg, url).put(body).build()).execute().use { res ->
            if (res.code !in 200..204) throw Fail(res.code)
        }
    }

    fun mkcol(cfg: DavSecret.Config, url: String) {
        http.newCall(req(cfg, url).method("MKCOL", null).build()).execute().use { res ->
            if (res.code !in 200..204) throw Fail(res.code)
        }
    }
}
