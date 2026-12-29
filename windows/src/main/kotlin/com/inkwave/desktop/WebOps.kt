package com.inkwave.desktop

import java.io.File

/** Web page to PDF with the browser that Windows already has (Edge or Chrome), run without a window. */
object WebOps {
    fun browsers(): List<File> {
        val roots = listOfNotNull(System.getenv("ProgramFiles(x86)"), System.getenv("ProgramFiles"), System.getenv("LOCALAPPDATA"))
        val rel = listOf("Microsoft/Edge/Application/msedge.exe", "Google/Chrome/Application/chrome.exe")
        val unix = listOf("/usr/bin/google-chrome", "/usr/bin/chromium", "/usr/bin/microsoft-edge")
        return (roots.flatMap { r -> rel.map { File(r, it) } } + unix.map { File(it) }).filter { it.isFile }
    }

    /** Only web addresses are allowed. Returns the cleaned address, or null. */
    fun cleanUrl(raw: String): String? {
        var u = raw.trim()
        if (u.isEmpty() || u.any { it.isWhitespace() }) return null
        if (!u.contains("://")) u = "https://$u"
        val low = u.lowercase()
        if (!(low.startsWith("http://") || low.startsWith("https://"))) return null
        val host = low.substringAfter("://").substringBefore('/').substringBefore('?')
        return if (host.contains('.') || host.startsWith("localhost")) u else null
    }

    fun command(browser: File, url: String, out: File, profile: File): List<String> = listOf(
        browser.absolutePath, "--headless=new", "--disable-gpu", "--no-pdf-header-footer", "--hide-scrollbars",
        "--user-data-dir=${profile.absolutePath}", "--virtual-time-budget=15000", "--print-to-pdf=${out.absolutePath}", url,
    )

    /** Saves the page as a PDF. Throws IllegalStateException with a short reason. */
    fun save(url: String, out: File) {
        val b = browsers().firstOrNull() ?: throw IllegalStateException("no browser")
        val prof = java.nio.file.Files.createTempDirectory("ink_web").toFile()
        try {
            val tmpOut = File(prof, "page.pdf")
            val p = ProcessBuilder(command(b, url, tmpOut, prof)).redirectErrorStream(true).start()
            val t = Thread { try { p.inputStream.readAllBytes() } catch (e: Exception) { } }.also { it.isDaemon = true; it.start() }
            if (!p.waitFor(60, java.util.concurrent.TimeUnit.SECONDS)) { p.descendants().forEach { it.destroyForcibly() }; p.destroyForcibly(); throw IllegalStateException("timeout") }
            if (!tmpOut.isFile || tmpOut.length() < 100) throw IllegalStateException("empty")
            java.nio.file.Files.move(tmpOut.toPath(), out.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        } finally { prof.deleteRecursively() }
    }
}
