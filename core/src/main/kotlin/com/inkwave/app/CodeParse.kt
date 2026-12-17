package com.inkwave.app

import java.net.URI
import java.util.Locale

/** What a scanned code holds. Pure logic, so it can be tested without a phone. */
enum class CodeKind { URL, WIFI, EMAIL, PHONE, SMS, GEO, CONTACT, PRODUCT, TEXT }

class CodeInfo(
    val kind: CodeKind,
    val raw: String,
    /** Label and value pairs, in the order they should be shown. */
    val fields: List<Pair<String, String>>,
    /** The main value: link, number, address, password. */
    val main: String
)

object CodeParse {
    private val SHORTENERS = setOf(
        "bit.ly", "tinyurl.com", "t.co", "goo.gl", "ow.ly", "is.gd", "buff.ly", "cutt.ly", "rebrand.ly",
        "shorturl.at", "tiny.cc", "rb.gy", "t.ly", "s.id", "lnkd.in"
    )

    fun parse(text: String, format: String = ""): CodeInfo {
        val t = text.trim()
        val low = t.lowercase(Locale.ROOT)
        val product = format in setOf("EAN_13", "EAN_8", "UPC_A", "UPC_E") && t.all { it.isDigit() }
        return when {
            product -> CodeInfo(CodeKind.PRODUCT, t, listOf("Number" to t), t)
            low.startsWith("wifi:") -> wifi(t)
            low.startsWith("mailto:") -> email(t)
            low.startsWith("smsto:") || low.startsWith("sms:") -> sms(t)
            low.startsWith("tel:") -> CodeInfo(CodeKind.PHONE, t, listOf("Phone" to t.substring(4).trim()), t.substring(4).trim())
            low.startsWith("geo:") -> geo(t)
            low.startsWith("begin:vcard") -> vcard(t)
            low.startsWith("mecard:") -> mecard(t)
            isUrl(t) -> url(t)
            low.startsWith("www.") && !t.contains(' ') -> url("https://$t")
            else -> CodeInfo(CodeKind.TEXT, t, listOf("Text" to t), t)
        }
    }

    fun isUrl(t: String): Boolean {
        if (t.contains(' ') || t.contains('\n')) return false
        val l = t.lowercase(Locale.ROOT)
        return l.startsWith("http://") || l.startsWith("https://")
    }

    private fun url(t: String): CodeInfo = CodeInfo(CodeKind.URL, t, listOf("Link" to t), t)

    /** Splits "A:b;C:d;;" with backslash escapes. */
    private fun semi(body: String): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var i = 0
        while (i < body.length) {
            val ch = body[i]
            if (ch == '\\' && i + 1 < body.length) { cur.append(body[i + 1]); i += 2; continue }
            if (ch == ';') { out.add(cur.toString()); cur.setLength(0) } else cur.append(ch)
            i++
        }
        if (cur.isNotEmpty()) out.add(cur.toString())
        return out
    }

    private fun wifi(t: String): CodeInfo {
        var ssid = ""
        var pass = ""
        var type = ""
        var hidden = false
        for (p in semi(t.substring(5))) {
            when {
                p.startsWith("S:") -> ssid = p.substring(2)
                p.startsWith("P:") -> pass = p.substring(2)
                p.startsWith("T:") -> type = p.substring(2)
                p.startsWith("H:") -> hidden = p.substring(2).equals("true", true)
            }
        }
        val f = ArrayList<Pair<String, String>>()
        f.add("Network" to ssid)
        if (type.isNotEmpty() && !type.equals("nopass", true)) f.add("Security" to type)
        if (pass.isNotEmpty()) f.add("Password" to pass)
        if (hidden) f.add("Hidden" to "yes")
        return CodeInfo(CodeKind.WIFI, t, f, pass)
    }

    private fun email(t: String): CodeInfo {
        val body = t.substring(7)
        val addr = body.substringBefore('?')
        val f = ArrayList<Pair<String, String>>()
        f.add("Email" to addr)
        val q = body.substringAfter('?', "")
        for (kv in q.split('&')) {
            val k = kv.substringBefore('=').lowercase(Locale.ROOT)
            val raw = kv.substringAfter('=', "")
            // a broken escape (%zz, a lone %) must not crash the scanner: show the text as it is
            val v = try { java.net.URLDecoder.decode(raw, "UTF-8") } catch (e: IllegalArgumentException) { raw }
            if (v.isEmpty()) continue
            if (k == "subject") f.add("Subject" to v) else if (k == "body") f.add("Message" to v)
        }
        return CodeInfo(CodeKind.EMAIL, t, f, addr)
    }

    private fun sms(t: String): CodeInfo {
        val body = t.substringAfter(':')
        val num = body.substringBefore(':').substringBefore('?')
        val msg = if (body.contains(':')) body.substringAfter(':') else ""
        val f = ArrayList<Pair<String, String>>()
        f.add("Phone" to num)
        if (msg.isNotEmpty()) f.add("Message" to msg)
        return CodeInfo(CodeKind.SMS, t, f, num)
    }

    private fun geo(t: String): CodeInfo {
        val body = t.substring(4).substringBefore('?')
        val parts = body.split(',')
        val f = ArrayList<Pair<String, String>>()
        if (parts.size >= 2) {
            f.add("Latitude" to parts[0].trim())
            f.add("Longitude" to parts[1].trim())
        }
        return CodeInfo(CodeKind.GEO, t, f, body)
    }

    private fun vcard(t: String): CodeInfo {
        val f = ArrayList<Pair<String, String>>()
        var main = ""
        for (line in t.lines()) {
            val k = line.substringBefore(':').substringBefore(';').uppercase(Locale.ROOT)
            val v = line.substringAfter(':', "").trim()
            if (v.isEmpty()) continue
            when (k) {
                "FN" -> { f.add("Name" to v); if (main.isEmpty()) main = v }
                "N" -> if (f.none { it.first == "Name" }) { f.add("Name" to v.split(';').filter { it.isNotBlank() }.reversed().joinToString(" ")) }
                "ORG" -> f.add("Company" to v.replace(';', ' ').trim())
                "TITLE" -> f.add("Title" to v)
                "TEL" -> f.add("Phone" to v)
                "EMAIL" -> f.add("Email" to v)
                "URL" -> f.add("Website" to v)
                "ADR" -> f.add("Address" to v.split(';').filter { it.isNotBlank() }.joinToString(", "))
                "NOTE" -> f.add("Note" to v)
            }
        }
        return CodeInfo(CodeKind.CONTACT, t, f, main)
    }

    private fun mecard(t: String): CodeInfo {
        val f = ArrayList<Pair<String, String>>()
        var main = ""
        for (p in semi(t.substring(7))) {
            val k = p.substringBefore(':').uppercase(Locale.ROOT)
            val v = p.substringAfter(':', "")
            if (v.isEmpty()) continue
            when (k) {
                "N" -> { val n = v.split(',').reversed().joinToString(" ").trim(); f.add("Name" to n); main = n }
                "TEL" -> f.add("Phone" to v)
                "EMAIL" -> f.add("Email" to v)
                "URL" -> f.add("Website" to v)
                "ADR" -> f.add("Address" to v.trim(','))
                "ORG" -> f.add("Company" to v)
                "NOTE" -> f.add("Note" to v)
            }
        }
        return CodeInfo(CodeKind.CONTACT, t, f, main)
    }

    /** Things worth a second look in a link. Works offline. Keys are short ids the screen turns into words. */
    fun linkWarnings(url: String): List<String> {
        val out = ArrayList<String>()
        val u = try { URI(url.trim()) } catch (e: Exception) { return listOf("odd") }
        val host = (u.host ?: return listOf("odd")).lowercase(Locale.ROOT)
        if (u.scheme.equals("http", true)) out.add("http")
        if (u.rawUserInfo != null) out.add("userinfo")
        if (host.matches(Regex("""\d{1,3}(\.\d{1,3}){3}"""))) out.add("ip")
        if (host.split('.').any { it.startsWith("xn--") }) out.add("punycode")
        if (host.split('.').size >= 5) out.add("subdomains")
        if (SHORTENERS.contains(host.removePrefix("www."))) out.add("short")
        return out
    }
}
