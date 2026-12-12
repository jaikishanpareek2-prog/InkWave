package com.inkwave.app

/** Pure rules for Web page to PDF: which addresses are allowed, and how a long page is cut into sheets. */
object WebPageLogic {
    /** The address to open, or null when the text is not a web address. Only http and https are ever opened. */
    fun normalizeUrl(input: String): String? {
        var s = input.trim()
        if (s.isEmpty() || s.any { it.isWhitespace() }) return null
        val scheme = Regex("^([A-Za-z][A-Za-z0-9+.-]*):").find(s)?.groupValues?.get(1)?.lowercase()
        if (scheme != null && !s.startsWith("$scheme://")) {
            // "example.com:8080" is a host with a port, anything else like "javascript:" is refused
            if (scheme != "localhost" && !Regex("^[A-Za-z0-9.-]+:[0-9]+(/.*)?$").matches(s)) return null
        }
        if (scheme == "http" || scheme == "https") {
            if (!s.startsWith("$scheme://")) return null
        } else if (scheme != null && s.startsWith("$scheme://")) {
            return null
        } else {
            s = "https://$s"
        }
        val host = s.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#').substringAfterLast('@').substringBefore(':')
        if (host.isEmpty() || host.startsWith(".") || host.endsWith(".")) return null
        if (!host.contains('.') && host != "localhost") return null
        return s
    }

    /** A short file name from a page title or its host. */
    fun fileBase(title: String?, url: String?): String {
        val t = title?.trim().orEmpty()
        if (t.isNotEmpty()) return ExtractLogic.safeBase(t.take(60))
        val host = url?.substringAfter("://", "")?.substringBefore('/')?.removePrefix("www.").orEmpty()
        return ExtractLogic.safeBase(host.ifEmpty { "web-page" })
    }

    /** Number of sheets for a page of [docHeightPx] pixels laid out [widthPx] wide on sheets of [sheetW] by [sheetH] points. */
    fun sheetCount(docHeightPx: Int, widthPx: Int, sheetW: Float, sheetH: Float): Int {
        if (docHeightPx <= 0 || widthPx <= 0) return 0
        val sliceH = sheetH * widthPx / sheetW
        return maxOf(1, Math.ceil((docHeightPx / sliceH).toDouble() - 1e-6).toInt())
    }
}
