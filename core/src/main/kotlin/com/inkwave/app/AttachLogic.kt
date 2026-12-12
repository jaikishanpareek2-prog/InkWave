package com.inkwave.app

/** Pure rules for Attachments: safe file names, names that do not clash, file types and sizes as text. */
object AttachLogic {
    const val MAX_ADD_BYTES = 100L * 1024 * 1024

    /** A file name that is safe to save: no folders, no strange signs, never empty, not too long. */
    fun safeName(name: String): String {
        var s = name.substringAfterLast('/').substringAfterLast('\\')
        s = s.replace(Regex("[\\u0000-\\u001f:*?\"<>|]"), "_").trim().trim('.')
        if (s.isEmpty()) return "file"
        if (s.length > 120) {
            val dot = s.lastIndexOf('.')
            val ext = if (dot > 0 && s.length - dot <= 10) s.substring(dot) else ""
            s = s.substring(0, 120 - ext.length) + ext
        }
        return s
    }

    /** [name], or "name (2).ext", "name (3).ext" when it is already used. Case is ignored. */
    fun uniqueName(name: String, used: Set<String>): String {
        val lower = used.map { it.lowercase() }.toSet()
        if (name.lowercase() !in lower) return name
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var n = 2
        while ("$base ($n)$ext".lowercase() in lower) n++
        return "$base ($n)$ext"
    }

    private val MIME = mapOf(
        "pdf" to "application/pdf", "txt" to "text/plain", "csv" to "text/csv", "xml" to "application/xml",
        "json" to "application/json", "html" to "text/html", "htm" to "text/html",
        "png" to "image/png", "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "gif" to "image/gif", "webp" to "image/webp",
        "doc" to "application/msword", "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xls" to "application/vnd.ms-excel", "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ppt" to "application/vnd.ms-powerpoint", "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "zip" to "application/zip", "mp3" to "audio/mpeg", "wav" to "audio/wav", "mp4" to "video/mp4"
    )

    fun mimeFor(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return MIME[ext] ?: "application/octet-stream"
    }

    /** Size like "512 B", "3.4 KB", "1.2 MB"; "unknown size" for a negative value is left to the caller. */
    fun sizeText(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(java.util.Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(java.util.Locale.US, "%.1f MB", mb)
        return String.format(java.util.Locale.US, "%.1f GB", mb / 1024.0)
    }
}
