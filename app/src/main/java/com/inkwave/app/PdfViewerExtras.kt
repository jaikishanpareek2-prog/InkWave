package com.inkwave.app

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File

// Remembers the last page of each document. One line per document: key, tab, page. Newest first.
object ResumeStore {
    fun get(raw: String, key: String): Int? {
        for (line in raw.lines()) {
            val t = line.lastIndexOf('\t')
            if (t > 0 && line.substring(0, t) == key) return line.substring(t + 1).toIntOrNull()
        }
        return null
    }

    fun put(raw: String, key: String, page: Int, cap: Int = 100): String {
        if (key.isEmpty() || key.contains('\t') || key.contains('\n')) return raw
        val kept = raw.lines().filter { it.isNotEmpty() && it.lastIndexOf('\t') > 0 && it.substring(0, it.lastIndexOf('\t')) != key }
        return (listOf(key + "\t" + page) + kept).take(cap).joinToString("\n")
    }

    private fun prefs(c: Context) = c.getSharedPreferences("inkwave_resume", Context.MODE_PRIVATE)

    fun load(c: Context, key: String): Int? = try { get(prefs(c).getString("v", "") ?: "", key) } catch (e: Exception) { null }

    fun save(c: Context, key: String, page: Int) {
        try {
            val p = prefs(c)
            p.edit().putString("v", put(p.getString("v", "") ?: "", key, page)).apply()
        } catch (e: Exception) {
        }
    }
}

class PvOutline(val title: String, val level: Int, val page: Int)

class PvTextInfo(val pages: List<String>, val outline: List<PvOutline>) {
    val hasText: Boolean get() = pages.any { it.isNotBlank() }
}

object PvText {
    const val MAX_PAGES = 500

    // Pages that contain every typed word, with a short piece of text around the first word.
    fun hits(pages: List<String>, query: String, max: Int = 100): List<Pair<Int, String>> {
        val out = ArrayList<Pair<Int, String>>()
        if (query.isBlank()) return out
        for ((i, p) in pages.withIndex()) {
            if (ScanText.matches(p, query)) {
                out.add(Pair(i, ScanText.snippet(p, query)))
                if (out.size >= max) break
            }
        }
        return out
    }

    // Reads the text and the contents list of a PDF in the background. Scans made in InkWave already have their text saved.
    fun load(c: Context, uri: Uri, onProgress: (Int, Int) -> Unit, stop: () -> Boolean): PvTextInfo? {
        try {
            var saved: List<String>? = null
            if (uri.authority == "com.inkwave.app.scans") {
                val id = uri.pathSegments.firstOrNull()
                if (id != null) saved = ScanText.read(File(ScanImg.scansDir(c), id))
            }
            PDFBoxResourceLoader.init(c.applicationContext)
            val doc = c.contentResolver.openInputStream(uri)?.use { PDDocument.load(it) } ?: return null
            try {
                val n = doc.numberOfPages
                val pages = ArrayList<String>()
                if (saved != null && saved.size == n) {
                    pages.addAll(saved)
                } else {
                    val st = PDFTextStripper()
                    for (i in 1..minOf(n, MAX_PAGES)) {
                        if (stop()) return null
                        onProgress(i, minOf(n, MAX_PAGES))
                        st.startPage = i
                        st.endPage = i
                        pages.add(try { st.getText(doc) } catch (e: Throwable) { Diag.handle(e); "" })
                    }
                }
                val outline = ArrayList<PvOutline>()
                try {
                    val root = doc.documentCatalog.documentOutline
                    if (root != null) walk(doc, root, 0, outline)
                } catch (e: Throwable) { Diag.handle(e);
                }
                return PvTextInfo(pages, outline)
            } finally {
                try { doc.close() } catch (e: Throwable) { Diag.handle(e); }
            }
        } catch (e: Throwable) { Diag.handle(e);
            return null
        }
    }

    private fun walk(doc: PDDocument, node: PDOutlineNode, level: Int, out: MutableList<PvOutline>) {
        var item: PDOutlineItem? = node.firstChild
        while (item != null && out.size < 300) {
            val page = try {
                val pg = item.findDestinationPage(doc)
                if (pg != null) doc.pages.indexOf(pg) else -1
            } catch (e: Throwable) { Diag.handle(e);
                -1
            }
            val title = (item.title ?: "").replace(Regex("\\s+"), " ").trim()
            if (title.isNotEmpty() && page >= 0) out.add(PvOutline(title, level, page))
            if (level < 4) walk(doc, item, level + 1, out)
            item = item.nextSibling
        }
    }
}

enum class PvUnlockResult { OK, WRONG, FAIL }

object PvUnlock {
    // Opens a password protected PDF with the password and writes an unprotected private copy for viewing only.
    fun unlock(c: Context, uri: Uri, password: String, out: File): PvUnlockResult {
        try {
            PDFBoxResourceLoader.init(c.applicationContext)
            val doc = c.contentResolver.openInputStream(uri)?.use { PDDocument.load(it, password) } ?: return PvUnlockResult.FAIL
            try {
                doc.isAllSecurityToBeRemoved = true
                out.outputStream().use { doc.save(it) }
            } finally {
                try { doc.close() } catch (e: Throwable) { Diag.handle(e); }
            }
            return PvUnlockResult.OK
        } catch (e: InvalidPasswordException) {
            return PvUnlockResult.WRONG
        } catch (e: Throwable) { Diag.handle(e);
            return PvUnlockResult.FAIL
        }
    }
}
