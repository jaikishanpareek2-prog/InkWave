package com.inkwave.app

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.ByteArrayOutputStream

/**
 * Web page to PDF: opens a page in the phone's own browser engine (an address in the full version, an .html file from
 * the phone in both versions) and saves it as a PDF. No outside service is used, so nothing can run out.
 */
class WebPageActivity : ComponentActivity() {
    private var web: WebView? = null
    private var address by mutableStateOf("")
    private var title by mutableStateOf("")
    private var loadedUrl by mutableStateOf<String?>(null)
    private var loadPct by mutableStateOf(0)
    private var hasPage by mutableStateOf(false)
    private var deskMode by mutableStateOf(false)
    private var busy by mutableStateOf<String?>(null)
    private var note by mutableStateOf("")
    private var savedUri by mutableStateOf<Uri?>(null)
    private var job: JobCancel? = null
    private val sheetW = 595f
    private val sheetH = 842f
    private val defaultAgent by lazy { try { WebSettings.getDefaultUserAgent(this) } catch (e: Exception) { "" } }

    private val saver = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { u -> if (u != null) save(u) }
    private val htmlPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) {
            note = ""
            title = ""
            hasPage = false
            loadedUrl = u.toString()
            address = ""
            web?.loadUrl(u.toString())
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        inkWindow()
        // lets the page be drawn in full, not only the part on the screen; must be called before the first web view
        try { WebView.enableSlowWholeDocumentDraw() } catch (e: Exception) { Diag.handle(e) }
        val wv = WebView(this)
        wv.settings.javaScriptEnabled = true
        wv.settings.domStorageEnabled = true
        wv.settings.allowFileAccess = false
        wv.settings.allowContentAccess = true
        wv.settings.setSupportMultipleWindows(false)
        wv.settings.safeBrowsingEnabled = true
        try { CookieManager.getInstance().setAcceptThirdPartyCookies(wv, false) } catch (e: Exception) { Diag.handle(e) }
        wv.settings.builtInZoomControls = false
        wv.settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                val s = r.url.scheme?.lowercase()
                return !(s == "http" || s == "https" || s == "content" || s == "about" || s == "data" || s == "blob")
            }
            override fun onPageFinished(v: WebView, url: String?) {
                title = v.title.orEmpty()
                hasPage = true
                if (url != null && !url.startsWith("about:")) loadedUrl = url
            }
            override fun onReceivedError(v: WebView, r: WebResourceRequest, e: android.webkit.WebResourceError) {
                if (r.isForMainFrame) {
                    hasPage = false
                    note = tr("The page could not be opened. Check the address and your connection.", "Не удалось открыть страницу. Проверьте адрес и соединение.")
                }
            }
        }
        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(v: WebView, p: Int) { loadPct = p }
        }
        web = wv
        setContent {
            InkWaveTheme(ThemeStore.load(LocalContext.current)) {
                InkSystemBars()
                BackHandler {
                    val w = web
                    if (busy != null) job?.cancel() else if (w != null && w.canGoBack()) w.goBack() else finish()
                }
                PageFrame { Screen() }
                val m = busy
                if (m != null) BusyDialog(m) { job?.cancel(); busy = null }
                val su = savedUri
                if (su != null) SavedPdfDialog(this, su) { savedUri = null }
            }
        }
    }

    override fun onDestroy() {
        job?.cancel()
        try {
            web?.stopLoading()
            web?.destroy()
            // pages you open here do not stay signed in
            CookieManager.getInstance().removeAllCookies(null)
        } catch (e: Throwable) { Diag.handle(e) }
        web = null
        super.onDestroy()
    }

    private fun go() {
        val u = WebPageLogic.normalizeUrl(address)
        if (u == null) { note = tr("This is not a web address. Example: example.com", "Это не веб адрес. Пример: example.com"); return }
        note = ""
        hasPage = false
        title = ""
        // every new address starts clean: no cookies or history from the page before
        try { CookieManager.getInstance().removeAllCookies(null); web?.clearHistory(); web?.clearCache(true) } catch (e: Exception) { Diag.handle(e) }
        web?.loadUrl(u)
    }

    private fun switchDesktop(on: Boolean) {
        deskMode = on
        val s = web?.settings ?: return
        if (on) {
            s.userAgentString = defaultAgent.replace(Regex("\\(Linux; Android[^)]*\\)"), "(X11; Linux x86_64)").replace(" Mobile", "")
            s.useWideViewPort = true
            s.loadWithOverviewMode = true
        } else {
            s.userAgentString = null
            s.useWideViewPort = false
            s.loadWithOverviewMode = false
        }
        web?.reload()
    }

    private fun baseName(): String = WebPageLogic.fileBase(title, loadedUrl)

    private fun save(u: Uri) {
        val w = web ?: return
        val cancel = JobCancel()
        job = cancel
        busy = tr("Saving the page…", "Сохраняю страницу…")
        // The page is laid out at a fixed width and drawn in slices, one slice per sheet.
        val widthPx = if (deskMode) 1280 else maxOf(w.width, 360)
        val pdf = PdfDocument()
        var ok = false
        var sheets = 0
        try {
            val oldW = w.width
            val oldH = w.height
            w.measure(View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            val docH = minOf(w.measuredHeight, 90_000)
            w.layout(0, 0, widthPx, docH)
            val n = WebPageLogic.sheetCount(docH, widthPx, sheetW, sheetH)
            if (n == 0) throw java.io.IOException("empty page")
            val scale = sheetW / widthPx
            val slice = sheetH / scale
            for (i in 0 until n) {
                cancel.check()
                val info = PdfDocument.PageInfo.Builder(sheetW.toInt(), sheetH.toInt(), i + 1).create()
                val page = pdf.startPage(info)
                val c = page.canvas
                c.save()
                c.scale(scale, scale)
                c.translate(0f, -i * slice)
                c.clipRect(0f, i * slice, widthPx.toFloat(), i * slice + slice)
                w.draw(c)
                c.restore()
                pdf.finishPage(page)
                sheets++
            }
            w.layout(0, 0, oldW, oldH)
            w.requestLayout()
            val bos = ByteArrayOutputStream()
            pdf.writeTo(bos)
            contentResolver.openOutputStream(u)?.use { it.write(bos.toByteArray()) } ?: throw java.io.IOException("no output")
            ok = true
        } catch (e: JobCancelled) {
            w.requestLayout()
            busy = null
            pdf.close()
            return
        } catch (e: Throwable) { Diag.handle(e);
            w.requestLayout()
        } finally {
            try { pdf.close() } catch (e: Throwable) { Diag.handle(e) }
        }
        busy = null
        if (ok) { note = ""; savedUri = u } else note = tr("The page could not be saved. It may be too long or too heavy.", "Не удалось сохранить страницу. Она может быть слишком длинной или тяжёлой.")
    }

    private fun printDialog() {
        val w = web ?: return
        try {
            val pm = getSystemService(PRINT_SERVICE) as PrintManager
            val name = baseName()
            pm.print(name, w.createPrintDocumentAdapter(name), PrintAttributes.Builder().build())
        } catch (e: Throwable) { Diag.handle(e);
            Toast.makeText(this, tr("Could not start printing", "Не удалось запустить печать"), Toast.LENGTH_LONG).show()
        }
    }

    @Composable
    private fun Screen() {
        val c = Ink.colors
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding().imePadding()) {
            ScTopBar(tr("Web page to PDF", "Веб страница в PDF")) { if (busy == null) finish() }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                if (WebOnline.available) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { ScField(address, { address = it }, tr("Web address, like example.com", "Веб адрес, например example.com"), Modifier.fillMaxWidth()) }
                        ScChip(tr("Open", "Открыть")) { go() }
                    }
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScChip(tr("Open .html file", "Открыть .html файл")) { htmlPicker.launch(arrayOf("text/html", "application/xhtml+xml")) }
                    if (WebOnline.available) ScChip(tr("Desktop layout", "Версия для ПК"), selected = deskMode) { switchDesktop(!deskMode) }
                }
                if (note.isNotEmpty()) InkText(note, size = 13, color = c.error, modifier = Modifier.padding(top = 6.dp))
                if (loadPct in 1..99 && !hasPage) InkText(tr("Loading… $loadPct%", "Загрузка… $loadPct%"), size = 12, color = c.subtle, modifier = Modifier.padding(top = 4.dp))
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val w = web
                if (w != null) AndroidView(factory = { w }, modifier = Modifier.fillMaxSize())
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                if (hasPage) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { InkButton(tr("Save as PDF", "Сохранить в PDF"), { if (busy == null) saver.launch(baseName() + ".pdf") }, Modifier.fillMaxWidth()) }
                        ScChip(tr("Print dialog", "Окно печати")) { printDialog() }
                    }
                    InkText(tr("Pages are cut at a fixed height, so a line can be split between sheets. The print dialog breaks pages more neatly: choose Save as PDF there.", "Страницы режутся по фиксированной высоте, строка может разделиться между листами. Окно печати разбивает аккуратнее: выберите там Сохранить как PDF."), size = 12, color = c.subtle, modifier = Modifier.padding(top = 4.dp))
                } else {
                    InkText(
                        if (WebOnline.available) tr("Open a page first. It is saved just as it looks here.", "Сначала откройте страницу. Она сохранится так, как выглядит здесь.")
                        else tr("Open an .html file from your phone. Pictures and styles stored in other files are not loaded.", "Откройте .html файл с телефона. Картинки и стили из других файлов не загружаются."),
                        size = 13, color = c.subtle
                    )
                }
            }
        }
    }

    companion object {
        fun open(a: Activity) {
            a.startActivity(Intent(a, WebPageActivity::class.java))
        }
    }
}
