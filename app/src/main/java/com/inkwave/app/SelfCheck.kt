package com.inkwave.app

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.StatFs
import androidx.compose.ui.graphics.luminance
import androidx.core.app.NotificationManagerCompat
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One line of the self check. status: 0 fine, 1 worth a look, 2 broken. */
class CheckResult(val area: String, val name: String, val status: Int, val detail: String)

/**
 * Runs real tests on this phone: storage, engines, filters, PDF work, OCR, backup lock, themes, screens.
 * Nothing here reads or sends your documents. Every test works on a tiny sample made on the spot.
 */
object SelfCheck {
    const val OK = 0
    const val WARN = 1
    const val FAIL = 2

    private class WarnEx(msg: String) : Exception(msg)

    private class Step(val area: String, val name: String, val body: () -> String)

    private fun steps(ctx: Context): List<Step> {
        val app = ctx.applicationContext
        val list = ArrayList<Step>()
        fun add(area: String, name: String, body: () -> String) { list.add(Step(area, name, body)) }

        // Phone
        add("Phone", "Phone and app") {
            val v = try { app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "?" } catch (e: Exception) { "?" }
            val net = try {
                @Suppress("DEPRECATION")
                val p = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions
                if (p != null && "android.permission.INTERNET" in p) "full (internet allowed)" else "free (no internet)"
            } catch (e: Exception) { "?" }
            "InkWave $v, $net. ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Locale.getDefault().language}"
        }
        add("Phone", "Processor type") {
            val abis = Build.SUPPORTED_ABIS.joinToString(", ")
            if ("arm64-v8a" !in Build.SUPPORTED_ABIS) throw IllegalStateException("InkWave is built for arm64 only. This phone supports: $abis")
            abis
        }
        add("Phone", "Free storage") {
            val free = StatFs(app.filesDir.absolutePath).availableBytes / 1048576
            if (free < 50) throw IllegalStateException("Only $free MB free. Saving will fail.")
            if (free < 300) throw WarnEx("Only $free MB free. Large scans may not save.")
            "$free MB free"
        }
        add("Phone", "Memory") {
            val am = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            val s = "${mi.availMem / 1048576} MB free of ${mi.totalMem / 1048576} MB, app limit ${am.memoryClass} MB"
            if (mi.lowMemory) throw WarnEx("The phone is low on memory right now. $s")
            s
        }
        add("Phone", "Camera") {
            if (!app.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) throw IllegalStateException("No camera found")
            val g = app.checkSelfPermission(android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            if (!g) throw WarnEx("Camera permission is not given yet. It is asked when you first scan.")
            "Camera found, permission given"
        }
        add("Phone", "Notifications") {
            if (!NotificationManagerCompat.from(app).areNotificationsEnabled()) throw WarnEx("Notifications are off in Android settings")
            "On"
        }

        // Storage
        add("Storage", "Scans folder can be written") {
            val d = ScanImg.scansDir(app)
            val f = File(d, ".check_" + System.nanoTime())
            f.writeText("ok")
            val back = f.readText()
            f.delete()
            if (back != "ok") throw IllegalStateException("Read back a different value")
            d.name
        }
        add("Storage", "Temporary folder can be written") {
            val f = File.createTempFile("check", ".tmp", app.cacheDir)
            f.writeBytes(ByteArray(1024) { it.toByte() })
            val n = f.length()
            f.delete()
            if (n != 1024L) throw IllegalStateException("Wrote 1024 bytes, found $n")
            "ok"
        }

        // Engines
        add("Engines", "OpenCV starts") {
            if (!CvFilters.ready) throw IllegalStateException("OpenCV could not start. Scan filters will not work.")
            "ready"
        }
        add("Engines", "Offline reading (Tesseract) files") {
            val names = app.assets.list("tessdata")?.toList().orEmpty()
            val miss = listOf("eng.traineddata", "rus.traineddata").filter { it !in names }
            if (miss.isNotEmpty()) throw IllegalStateException("Missing: " + miss.joinToString())
            names.joinToString()
        }
        add("Engines", "Page and photo models") {
            val names = app.assets.list("models")?.toList().orEmpty()
            if (names.isEmpty()) throw WarnEx("No model files are bundled. Smart page finding may use the simple method.")
            names.joinToString()
        }
        add("Engines", "LiteRT is present") {
            Class.forName("org.tensorflow.lite.Interpreter")
            "ok"
        }

        // Scan filters
        add("Scan filters", "All ${CvFilters.COUNT - 1} filters run") {
            val src = Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888)
            val cv = Canvas(src)
            cv.drawColor(Color.rgb(235, 228, 210))
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = Color.rgb(30, 30, 40)
            p.textSize = 44f
            for (i in 0 until 12) cv.drawText("InkWave test line $i", 40f, 80f + i * 55f, p)
            val bad = ArrayList<String>()
            val slow = ArrayList<String>()
            for (f in 1 until CvFilters.COUNT) {
                val t0 = System.currentTimeMillis()
                try {
                    val out = CvFilters.apply(src, f)
                    val ms = System.currentTimeMillis() - t0
                    if (out === src) bad.add(FILTERS_EN[f] + " (did nothing)")
                    else if (out.width != src.width || out.height != src.height) bad.add(FILTERS_EN[f] + " (wrong size)")
                    if (ms > 4000) slow.add(FILTERS_EN[f] + " " + ms + " ms")
                    if (out !== src) out.recycle()
                } catch (e: Throwable) {
                    bad.add(FILTERS_EN[f] + " (" + e.javaClass.simpleName + ")")
                }
            }
            src.recycle()
            if (bad.isNotEmpty()) throw IllegalStateException("Broken: " + bad.joinToString())
            if (slow.isNotEmpty()) throw WarnEx("Slow: " + slow.joinToString())
            "all fine"
        }
        add("Scan filters", "Filter names in English and Russian") {
            if (FILTERS_EN.size != CvFilters.COUNT || FILTERS_RU.size != CvFilters.COUNT) throw IllegalStateException("Name lists have ${FILTERS_EN.size} and ${FILTERS_RU.size}, filters are ${CvFilters.COUNT}")
            if (FILTERS_EN.any { it.isBlank() } || FILTERS_RU.any { it.isBlank() }) throw IllegalStateException("A filter name is empty")
            "ok"
        }

        // PDF
        val dir = File(app.cacheDir, "selfcheck")
        fun sample(n: Int, name: String): File {
            dir.mkdirs()
            val f = File(dir, name)
            val doc = PdfDocument()
            for (i in 1..n) {
                val pg = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, i).create())
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                p.textSize = 32f
                pg.canvas.drawText("InkWave page $i", 60f, 120f, p)
                doc.finishPage(pg)
            }
            f.outputStream().use { doc.writeTo(it) }
            doc.close()
            return f
        }
        fun pages(f: File, pw: String = ""): Int {
            PDFBoxResourceLoader.init(app)
            val d = PDDocument.load(f, pw)
            try { return d.numberOfPages } finally { d.close() }
        }
        add("PDF", "Make and read a PDF") {
            val f = sample(3, "a.pdf")
            val n = pages(f)
            if (n != 3) throw IllegalStateException("Made 3 pages, read $n")
            "3 pages"
        }
        add("PDF", "Show a page on screen") {
            val f = sample(2, "r.pdf")
            val fd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
            val r = PdfRenderer(fd)
            try {
                val pg = r.openPage(0)
                val bmp = Bitmap.createBitmap(300, 424, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(Color.WHITE)
                pg.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                var dark = 0
                for (y in 0 until bmp.height step 4) for (x in 0 until bmp.width step 4) if (Color.red(bmp.getPixel(x, y)) < 128) dark++
                pg.close()
                bmp.recycle()
                if (dark == 0) throw IllegalStateException("The page came out blank")
                "ok"
            } finally { r.close(); fd.close() }
        }
        add("PDF", "Merge and split") {
            PDFBoxResourceLoader.init(app)
            val a = PDDocument.load(sample(3, "m1.pdf"))
            val b = PDDocument.load(sample(2, "m2.pdf"))
            try {
                for (i in 0 until b.numberOfPages) a.addPage(b.getPage(i))
                val out = File(dir, "merged.pdf")
                a.save(out)
                val n = pages(out)
                if (n != 5) throw IllegalStateException("Merged 3 + 2 pages, got $n")
                val d = PDDocument.load(out)
                try {
                    d.removePage(0)
                    val o2 = File(dir, "split.pdf")
                    d.save(o2)
                    val m = pages(o2)
                    if (m != 4) throw IllegalStateException("Removed 1 of 5 pages, got $m")
                } finally { d.close() }
                "5 pages merged, 4 after split"
            } finally { a.close(); b.close() }
        }
        for ((act, label) in listOf(
            BatchLogic.Action.SHRINK_BALANCED to "Make smaller",
            BatchLogic.Action.ROTATE_90 to "Rotate",
            BatchLogic.Action.CLEAN to "Clean hidden info"
        )) {
            add("PDF", label) {
                val src = sample(2, "b_" + act.name + ".pdf")
                val out = File(dir, "out_" + act.name + ".pdf")
                val code = BatchPdf.run(src, out, act, "", {})
                if (code != null && code != "nochange") throw IllegalStateException("Returned $code")
                if (code == null && pages(out) != 2) throw IllegalStateException("Page count changed")
                if (code == null) "ok" else "nothing to shrink in the sample"
            }
        }
        add("PDF", "Lock and unlock with a password") {
            val src = sample(2, "lock.pdf")
            val out = File(dir, "locked.pdf")
            val code = BatchPdf.run(src, out, BatchLogic.Action.LOCK, "1234", {})
            if (code != null) throw IllegalStateException("Returned $code")
            val n = pages(out, "1234")
            var blocked = false
            try { pages(out, "wrong") } catch (e: Exception) { blocked = true }
            if (!blocked) throw IllegalStateException("A wrong password still opened the file")
            "$n pages, wrong password refused"
        }

        // Reading
        add("Reading", "English text from a picture") {
            val bmp = textBitmap("InkWave 2026 test")
            val t = OcrKit.readText(app, bmp, "eng")
            bmp.recycle()
            if (t.isBlank()) throw IllegalStateException("Nothing was read")
            if (!t.contains("InkWave", ignoreCase = true)) throw IllegalStateException("Read something else: " + t.take(40))
            "ok"
        }
        add("Reading", "Russian text from a picture") {
            val bmp = textBitmap("Привет мир")
            val t = OcrKit.readText(app, bmp, "rus")
            bmp.recycle()
            if (t.isBlank()) throw IllegalStateException("Nothing was read")
            if (!t.contains("Привет", ignoreCase = true)) throw WarnEx("Read: " + t.take(40))
            "ok"
        }

        // Safety
        add("Safety", "Backup password lock") {
            val plain = ByteArray(5000) { (it * 7).toByte() }
            val enc = ByteArrayOutputStream()
            BackupCrypto.encrypt(ByteArrayInputStream(plain), enc, "check-pass")
            val dec = ByteArrayOutputStream()
            BackupCrypto.decrypt(ByteArrayInputStream(enc.toByteArray()), dec, "check-pass")
            if (!dec.toByteArray().contentEquals(plain)) throw IllegalStateException("Opened backup differs from the original")
            var refused = false
            try { BackupCrypto.decrypt(ByteArrayInputStream(enc.toByteArray()), ByteArrayOutputStream(), "wrong") } catch (e: Exception) { refused = true }
            if (!refused) throw IllegalStateException("A wrong password opened the backup")
            "round trip fine, wrong password refused"
        }
        add("Safety", "Secure key store") {
            val s = SecretBox.lock("inkwave")
            if (s == null) throw IllegalStateException("The phone's key store could not lock a value")
            if (SecretBox.unlock(s) != "inkwave") throw IllegalStateException("Locked value could not be opened again")
            "ok"
        }

        // Look and words
        add("Look", "Text is readable in every colour and mode") {
            val bad = ArrayList<String>()
            val soft = ArrayList<String>()
            val modes = listOf(ThemeMode.LIGHT to Pair(false, false), ThemeMode.DUSK to Pair(true, false), ThemeMode.DARK to Pair(true, false), ThemeMode.OLED to Pair(true, true))
            for (a in InkAccents.all) for ((m, f) in modes) {
                val cfg = ThemeConfig().copy(accent = a.id, mode = m)
                val c = buildInkColors(cfg, f.first, f.second, null)
                val tag = a.en + "/" + m.name
                if (ratio(c.text, c.bg) < 4.5) bad.add("$tag text")
                if (ratio(c.onPrimary, c.primary) < 3.0) bad.add("$tag button")
                if (ratio(c.subtle, c.bg) < 3.0) soft.add("$tag small text")
            }
            if (bad.isNotEmpty()) throw IllegalStateException("Hard to read: " + bad.take(12).joinToString())
            if (soft.isNotEmpty()) throw WarnEx("A little faint: " + soft.take(12).joinToString())
            "${InkAccents.all.size} colours x ${modes.size} modes"
        }
        add("Look", "Every tool has English and Russian text") {
            val bad = TOOLS.filter { it.en.isBlank() || it.ru.isBlank() || it.dEn.isBlank() || it.dRu.isBlank() }.map { it.en }
            if (bad.isNotEmpty()) throw IllegalStateException("Missing text: " + bad.joinToString())
            val ids = TOOLS.map { it.id }
            if (ids != ids.indices.toList()) throw IllegalStateException("Tool numbers are not 0, 1, 2 in order")
            "${TOOLS.size} tools"
        }
        add("Screens", "Every screen can be loaded") {
            @Suppress("DEPRECATION")
            val acts = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_ACTIVITIES).activities.orEmpty()
            val bad = ArrayList<String>()
            for (a in acts) try { Class.forName(a.name) } catch (e: Throwable) { bad.add(a.name.substringAfterLast('.')) }
            if (bad.isNotEmpty()) throw IllegalStateException("Cannot load: " + bad.joinToString())
            "${acts.size} screens"
        }
        add("Problems", "Problems logged while you used the app") {
            val lines = Diag.text(app).lines().filter { it.isNotBlank() }
            if (lines.isNotEmpty()) throw WarnEx("${lines.size} logged. Latest: " + lines.last().take(160))
            "none"
        }
        return list
    }

    private fun textBitmap(s: String): Bitmap {
        val bmp = Bitmap.createBitmap(900, 260, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.BLACK
        p.textSize = 110f
        Canvas(bmp).drawText(s, 40f, 160f, p)
        return bmp
    }

    private fun ratio(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Double {
        val l1 = a.luminance().toDouble()
        val l2 = b.luminance().toDouble()
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    fun count(ctx: Context): Int = steps(ctx).size

    /** Runs everything. [progress] is called after each test, from the calling thread. */
    fun run(ctx: Context, progress: (CheckResult, Int, Int) -> Unit): List<CheckResult> {
        val all = steps(ctx)
        val out = ArrayList<CheckResult>()
        for ((i, s) in all.withIndex()) {
            val r = try {
                CheckResult(s.area, s.name, OK, s.body())
            } catch (w: WarnEx) {
                CheckResult(s.area, s.name, WARN, w.message ?: "")
            } catch (e: OutOfMemoryError) {
                CheckResult(s.area, s.name, FAIL, "Out of memory")
            } catch (e: Throwable) {
                val where = e.stackTrace.firstOrNull { it.className.startsWith("com.inkwave") }?.let { " at " + it.fileName + ":" + it.lineNumber } ?: ""
                CheckResult(s.area, s.name, FAIL, (e.message ?: e.javaClass.simpleName) + " [" + e.javaClass.simpleName + where + "]")
            }
            out.add(r)
            progress(r, i + 1, all.size)
        }
        try { File(ctx.cacheDir, "selfcheck").deleteRecursively() } catch (e: Exception) { }
        return out
    }

    /** A plain text report that is safe to send: no document contents, no names. */
    fun report(ctx: Context, results: List<CheckResult>): String {
        val v = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?" } catch (e: Exception) { "?" }
        val sb = StringBuilder()
        val bad = results.filter { it.status == FAIL }
        val warn = results.filter { it.status == WARN }
        val ok = results.filter { it.status == OK }
        sb.append("InkWave self check report\n")
        sb.append("Version: ").append(v).append('\n')
        sb.append("Date: ").append(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())).append('\n')
        sb.append("Phone: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append(", Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
        sb.append("Result: ").append(bad.size).append(" broken, ").append(warn.size).append(" to look at, ").append(ok.size).append(" fine\n\n")
        fun section(title: String, l: List<CheckResult>) {
            if (l.isEmpty()) return
            sb.append(title).append('\n')
            for (r in l) sb.append(" - [").append(r.area).append("] ").append(r.name).append(": ").append(r.detail).append('\n')
            sb.append('\n')
        }
        section("BROKEN", bad)
        section("TO LOOK AT", warn)
        section("FINE", ok)
        val log = Diag.text(ctx).lines().filter { it.isNotBlank() }
        if (log.isNotEmpty()) {
            sb.append("PROBLEM LOG (time, kind of error, place in code)\n")
            for (l in log.takeLast(40)) sb.append(" - ").append(l).append('\n')
        }
        return sb.toString()
    }
}
