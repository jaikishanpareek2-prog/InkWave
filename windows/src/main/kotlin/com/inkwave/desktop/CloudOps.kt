package com.inkwave.desktop

import com.inkwave.app.DavEntry
import com.inkwave.app.DavParse
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.Base64

/** Nextcloud, ownCloud and any WebDAV server. The password is only kept while the app runs. */
class CloudOps(val rootUrl: String, val user: String, private val password: String) {
    private val client: HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NORMAL).build()
    private val auth = "Basic " + Base64.getEncoder().encodeToString("$user:$password".toByteArray(Charsets.UTF_8))

    class DavError(val code: Int) : Exception("HTTP $code")

    private fun req(url: String): HttpRequest.Builder {
        require(DavParse.allowed(url)) { "Use an https address" }
        return HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(60)).header("Authorization", auth).header("User-Agent", "InkWave-Windows/1.0")
    }

    fun list(url: String): List<DavEntry> {
        val body = "<?xml version=\"1.0\"?><d:propfind xmlns:d=\"DAV:\"><d:prop><d:getcontentlength/><d:getlastmodified/><d:resourcetype/></d:propfind>"
        val r = client.send(req(url).method("PROPFIND", HttpRequest.BodyPublishers.ofString(body)).header("Depth", "1").header("Content-Type", "application/xml").build(), HttpResponse.BodyHandlers.ofByteArray())
        if (r.statusCode() !in 200..299) throw DavError(r.statusCode())
        return DavParse.parse(r.body(), URI(url).path).sortedWith(compareByDescending<DavEntry> { it.isDir }.thenBy { it.name.lowercase() })
    }

    fun download(url: String, to: File) {
        val r = client.send(req(url).GET().build(), HttpResponse.BodyHandlers.ofFile(to.toPath()))
        if (r.statusCode() !in 200..299) { to.delete(); throw DavError(r.statusCode()) }
    }

    fun upload(url: String, from: File) {
        val r = client.send(req(url).PUT(HttpRequest.BodyPublishers.ofFile(from.toPath())).build(), HttpResponse.BodyHandlers.discarding())
        if (r.statusCode() !in 200..299) throw DavError(r.statusCode())
    }

    /** Where the files are: a Nextcloud server address gets its files path, a full WebDAV address is used as it is. */
    companion object {
        fun start(address: String, user: String): String {
            val a = address.trim()
            return if (DavParse.looksLikeServerRoot(a)) DavParse.nextcloudRoot(a, user) else if (a.endsWith("/")) a else "$a/"
        }
    }
}
