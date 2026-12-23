package com.inkwave.desktop

import com.inkwave.app.DocFields
import com.inkwave.app.ModelPacks
import net.sourceforge.tess4j.Tesseract
import org.apache.pdfbox.Loader
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import java.awt.image.BufferedImage
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import javax.imageio.ImageIO

/** Reading text from pictures (Tesseract through Tess4J) and the language packs for it. */
object OcrOps {
    val home: File = File(System.getProperty("user.home"), ".inkwave")
    val dir: File get() = ModelPacks.dir(home)

    /** Copies the English and Russian files that come with the app, once. */
    fun ensureBase() {
        dir.mkdirs()
        for (l in listOf("eng", "rus")) {
            val f = ModelPacks.fileOf(home, l)
            if (f.isFile && f.length() > 100_000) continue
            val ins = OcrOps::class.java.getResourceAsStream("/tessdata/$l.traineddata") ?: continue
            ins.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
        }
    }

    fun installedCodes(): List<String> = (dir.listFiles() ?: emptyArray()).filter { it.name.endsWith(".traineddata") && it.length() > 100_000 }.map { it.name.removeSuffix(".traineddata") }.sorted()

    /** Reads the text. [langs] like "eng+rus"; only installed languages are used. */
    fun read(img: BufferedImage, langs: String = "eng+rus"): String {
        ensureBase()
        val have = installedCodes().toSet()
        val use = langs.split('+').filter { it in have }.ifEmpty { listOf("eng") }.joinToString("+")
        val t = Tesseract()
        t.setDatapath(dir.absolutePath)
        t.setLanguage(use)
        t.setPageSegMode(3)
        return t.doOCR(img).trim()
    }

    fun readFile(f: File, langs: String = "eng+rus"): String {
        val img = if (f.extension.lowercase() == "pdf") Loader.loadPDF(f).use { PDFRenderer(it).renderImageWithDPI(0, 220f, ImageType.RGB) } else ImageIO.read(f) ?: throw IllegalArgumentException("not a picture")
        return read(img, langs)
    }

    // ---------- language packs ----------
    class Progress(val done: Long, val total: Long)

    /** Downloads, checks and installs a pack. Returns false when the file did not match, so nothing changes. */
    fun download(p: ModelPacks.Pack, onProgress: (Long) -> Unit): Boolean {
        dir.mkdirs()
        val tmp = File.createTempFile("ink_pack", ".part")
        try {
            val c = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(java.time.Duration.ofSeconds(20)).build()
            val r = c.send(HttpRequest.newBuilder(URI(p.url)).header("User-Agent", "InkWave-Windows/1.0").build(), HttpResponse.BodyHandlers.ofInputStream())
            if (r.statusCode() != 200) return false
            r.body().use { i -> tmp.outputStream().use { o ->
                val buf = ByteArray(65536); var n: Int; var tot = 0L
                while (i.read(buf).also { n = it } > 0) { o.write(buf, 0, n); tot += n; onProgress(tot); if (tot > p.size + 1024) return false }
            } }
            return ModelPacks.install(tmp, home, p)
        } finally { tmp.delete() }
    }

    // ---------- receipts and cards ----------
    fun vcard(c: DocFields.Card): String {
        fun e(s: String) = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\n", "\\n")
        val sb = StringBuilder("BEGIN:VCARD\r\nVERSION:3.0\r\n")
        sb.append("FN:").append(e(c.name.ifBlank { c.company })).append("\r\n")
        if (c.company.isNotBlank()) sb.append("ORG:").append(e(c.company)).append("\r\n")
        if (c.title.isNotBlank()) sb.append("TITLE:").append(e(c.title)).append("\r\n")
        for (p in c.phones) sb.append("TEL:").append(e(p)).append("\r\n")
        for (m in c.emails) sb.append("EMAIL:").append(e(m)).append("\r\n")
        for (s in c.sites) sb.append("URL:").append(e(s)).append("\r\n")
        if (c.address.isNotBlank()) sb.append("ADR:;;").append(e(c.address)).append(";;;;\r\n")
        return sb.append("END:VCARD\r\n").toString()
    }
}
