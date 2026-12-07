package com.inkwave.app

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem

class Bookmark(val page: Int, val name: String)

/** Bookmark list rules. Pure, so they can be tested. At most one bookmark per page. */
object BookmarkLogic {
    const val MAX = 200

    fun clean(name: String): String = name.replace(Regex("[\\t\\r\\n]+"), " ").trim().take(80)

    fun parse(raw: String): List<Bookmark> {
        val out = ArrayList<Bookmark>()
        for (line in raw.lines()) {
            val t = line.indexOf('\t')
            if (t <= 0) continue
            val p = line.substring(0, t).toIntOrNull() ?: continue
            if (p < 0) continue
            out.add(Bookmark(p, clean(line.substring(t + 1))))
        }
        return sorted(out)
    }

    fun serialize(list: List<Bookmark>): String = list.joinToString("\n") { it.page.toString() + "\t" + clean(it.name) }

    fun sorted(list: List<Bookmark>): List<Bookmark> = list.distinctBy { it.page }.sortedBy { it.page }

    fun has(list: List<Bookmark>, page: Int): Boolean = list.any { it.page == page }

    fun toggle(list: List<Bookmark>, page: Int, defaultName: String): List<Bookmark> =
        if (has(list, page)) remove(list, page)
        else if (list.size >= MAX) list
        else sorted(list + Bookmark(page, clean(defaultName)))

    fun remove(list: List<Bookmark>, page: Int): List<Bookmark> = list.filter { it.page != page }

    fun rename(list: List<Bookmark>, page: Int, name: String): List<Bookmark> {
        val n = clean(name)
        if (n.isEmpty()) return list
        return list.map { if (it.page == page) Bookmark(page, n) else it }
    }
}

/** Bookmarks live on the phone, per document, so they also work for files that cannot be changed. */
object BookmarkStore {
    private fun prefs(c: Context) = c.getSharedPreferences("inkwave_bookmarks", Context.MODE_PRIVATE)

    fun load(c: Context, key: String): List<Bookmark> =
        if (key.isEmpty()) emptyList() else try { BookmarkLogic.parse(prefs(c).getString("b:$key", "") ?: "") } catch (e: Exception) { emptyList() }

    fun save(c: Context, key: String, list: List<Bookmark>) {
        if (key.isEmpty()) return
        try {
            val e = prefs(c).edit()
            if (list.isEmpty()) e.remove("b:$key") else e.putString("b:$key", BookmarkLogic.serialize(list))
            e.apply()
        } catch (e: Exception) {
        }
    }
}

object BookmarkExport {
    /** 0 saved, 1 password protected, 2 failed. Writes a copy of [src] with the bookmarks in its contents list. */
    fun write(c: Context, src: Uri, marks: List<Bookmark>, dst: Uri): Int {
        try {
            PDFBoxResourceLoader.init(c.applicationContext)
            val doc = c.contentResolver.openInputStream(src)?.use { PDDocument.load(it) } ?: return 2
            try {
                val cat = doc.documentCatalog
                val root = cat.documentOutline ?: PDDocumentOutline().also { cat.documentOutline = it }
                for (m in BookmarkLogic.sorted(marks)) {
                    if (m.page >= doc.numberOfPages) continue
                    val item = PDOutlineItem()
                    item.title = m.name
                    val d = PDPageFitDestination()
                    d.page = doc.getPage(m.page)
                    item.destination = d
                    root.addLast(item)
                }
                root.openNode()
                val o = c.contentResolver.openOutputStream(dst) ?: return 2
                o.use { doc.save(it) }
                return 0
            } finally {
                try { doc.close() } catch (e: Throwable) { Diag.handle(e); }
            }
        } catch (e: InvalidPasswordException) {
            return 1
        } catch (e: Throwable) { Diag.handle(e);
            return 2
        }
    }
}
