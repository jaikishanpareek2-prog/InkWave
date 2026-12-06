package com.inkwave.app

import org.w3c.dom.Element
import java.net.URI
import java.net.URLEncoder

class DavEntry(val name: String, val path: String, val isDir: Boolean, val size: Long, val modified: String)

/** WebDAV answers and addresses. Pure logic, so it can be tested. */
object DavParse {
    private fun local(e: Element): String = e.tagName.substringAfter(':')

    private fun kids(e: Element, name: String): List<Element> {
        val out = ArrayList<Element>()
        val n = e.childNodes
        for (i in 0 until n.length) {
            val c = n.item(i)
            if (c is Element && local(c) == name) out.add(c)
        }
        return out
    }

    private fun deep(e: Element, name: String): Element? {
        val all = e.getElementsByTagName("*")
        for (i in 0 until all.length) {
            val c = all.item(i) as Element
            if (local(c) == name) return c
        }
        return null
    }

    /** Entries of a folder. The folder itself (the first answer or the same path) is left out. */
    fun parse(xml: ByteArray, requestPath: String): List<DavEntry> {
        val root = SafeXml.dom(xml)
        val reqNorm = requestPath.trimEnd('/')
        val out = ArrayList<DavEntry>()
        for (r in kids(root, "response")) {
            val href = kids(r, "href").firstOrNull()?.textContent?.trim() ?: continue
            val path = try { URI(href).path ?: href } catch (e: Exception) { href }
            if (path.trimEnd('/') == reqNorm) continue
            val isDir = deep(r, "collection") != null
            val size = deep(r, "getcontentlength")?.textContent?.trim()?.toLongOrNull() ?: -1L
            val mod = deep(r, "getlastmodified")?.textContent?.trim() ?: ""
            val name = path.trimEnd('/').substringAfterLast('/')
            if (name.isEmpty()) continue
            out.add(DavEntry(name, path, isDir, size, mod))
        }
        return out.sortedWith(compareByDescending<DavEntry> { it.isDir }.thenBy { it.name.lowercase() })
    }

    /** One path segment, safely encoded for an address. */
    fun seg(name: String): String = URLEncoder.encode(name, "UTF-8").replace("+", "%20")

    fun join(base: String, name: String, dir: Boolean = false): String =
        base.trimEnd('/') + "/" + seg(name) + (if (dir) "/" else "")

    /** The address of the folder above. Null at the top. */
    fun parent(url: String, rootUrl: String): String? {
        val u = url.trimEnd('/')
        val r = rootUrl.trimEnd('/')
        if (u.length <= r.length) return null
        return u.substringBeforeLast('/') + "/"
    }

    /** https always. Plain http only for devices at home or on a local network. */
    fun allowed(url: String): Boolean {
        val t = url.trim()
        if (t.startsWith("https://", true)) return t.length > 8
        if (!t.startsWith("http://", true)) return false
        val h0: String? = try { URI(t).host } catch (e: Exception) { null }
        val host = (h0 ?: return false).lowercase()
        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".lan") || host.endsWith(".home")) return true
        val m = Regex("""(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})""").matchEntire(host) ?: return false
        val a = m.groupValues[1].toInt()
        val b = m.groupValues[2].toInt()
        return a == 10 || (a == 192 && b == 168) || (a == 172 && b in 16..31) || a == 127
    }

    /** Where a Nextcloud or ownCloud server keeps a person's files. */
    fun nextcloudRoot(base: String, user: String): String = base.trimEnd('/') + "/remote.php/dav/files/" + seg(user) + "/"

    fun looksLikeServerRoot(url: String): Boolean {
        val p = try { URI(url.trim()).path ?: "" } catch (e: Exception) { return false }
        return p.isEmpty() || p == "/"
    }
}
