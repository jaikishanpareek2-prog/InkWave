package com.inkwave.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import com.inkwave.app.DavEntry
import com.inkwave.app.TranslateLogic
import java.io.File
import java.util.prefs.Preferences

private val prefs: Preferences by lazy { Preferences.userRoot().node("inkwave-windows") }
private fun pref(k: String): String = try { prefs.get(k, "") } catch (e: Exception) { "" }
private fun setPref(k: String, v: String) { try { prefs.put(k, v) } catch (e: Exception) { } }

@Composable
fun CodesScreen(back: () -> Unit) {
    var note by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Pair<Int, ScanOps.Code>>>(emptyList()) }
    Page(tr("Scan codes", "Сканер кодов"), back) {
        Text(tr("Reads QR codes and barcodes from a picture or a PDF.", "Читает QR коды и штрихкоды с картинки или из PDF."))
        Button({
            Files.pickAny(tr("Choose a picture or PDF", "Выберите картинку или PDF")).firstOrNull()?.let { f ->
                note = tr("Looking for codes…", "Ищу коды…")
                bg {
                    note = try {
                        results = ScanOps.scanFile(f)
                        if (results.isEmpty()) tr("No code was found. Try a sharper or bigger picture.", "Код не найден. Попробуйте более чёткую или крупную картинку.") else ""
                    } catch (e: Throwable) { results = emptyList(); tr("That file could not be read.", "Не удалось прочитать файл.") }
                }
            }
        }) { Text(tr("Choose file", "Выбрать файл")) }
        for ((page, c) in results) {
            Text((if (page > 0) tr("Page $page: ", "Страница $page: ") else "") + c.format, color = MaterialTheme.colorScheme.primary)
            for ((k, v) in c.info.fields) Text("$k: $v")
            for (w in c.warnings) Text("⚠ $w")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection(c.info.raw), null) }) { Text(tr("Copy", "Копировать")) }
                if (c.info.kind == com.inkwave.app.CodeKind.URL) OutlinedButton({ try { java.awt.Desktop.getDesktop().browse(java.net.URI(c.info.main)) } catch (e: Exception) { note = tr("The link could not be opened.", "Не удалось открыть ссылку.") } }) { Text(tr("Open link", "Открыть ссылку")) }
            }
        }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun CloudScreen(back: () -> Unit) {
    var addr by remember { mutableStateOf(pref("dav_addr")) }
    var user by remember { mutableStateOf(pref("dav_user")) }
    var pass by remember { mutableStateOf("") }
    var cloud by remember { mutableStateOf<CloudOps?>(null) }
    var here by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<DavEntry>>(emptyList()) }
    var note by remember { mutableStateOf("") }
    fun err(e: Throwable): String = when {
        e is CloudOps.DavError && (e.code == 401 || e.code == 403) -> tr("The server refused the name or password. Nextcloud needs an app password.", "Сервер отклонил имя или пароль. Для Nextcloud нужен пароль приложения.")
        e is CloudOps.DavError && e.code == 404 -> tr("That folder was not found.", "Папка не найдена.")
        e is IllegalArgumentException -> tr("Use an https address (plain http only inside your home network).", "Используйте адрес https (простой http только в домашней сети).")
        else -> tr("The server could not be reached.", "Сервер недоступен.")
    }
    fun open(c: CloudOps, url: String) {
        note = tr("Working…", "Работаю…")
        bg { try { val l = c.list(url); entries = l; here = url; note = "" } catch (e: Throwable) { note = err(e) } }
    }
    Page(tr("Nextcloud and WebDAV", "Nextcloud и WebDAV"), back) {
        if (cloud == null) {
            Text(tr("Your own cloud. The password stays only in memory until you close the app.", "Ваше облако. Пароль хранится только в памяти, пока приложение открыто."))
            OutlinedTextField(addr, { addr = it.take(300) }, Modifier.width(480.dp), label = { Text(tr("Server address", "Адрес сервера")) }, singleLine = true)
            OutlinedTextField(user, { user = it.take(100) }, Modifier.width(300.dp), label = { Text(tr("User name", "Имя пользователя")) }, singleLine = true)
            OutlinedTextField(pass, { pass = it.take(200) }, Modifier.width(300.dp), label = { Text(tr("Password or app password", "Пароль или пароль приложения")) }, singleLine = true, visualTransformation = PasswordVisualTransformation())
            Button({
                if (addr.isBlank() || user.isBlank() || pass.isEmpty()) note = tr("Fill in all three fields.", "Заполните все три поля.")
                else {
                    val c = CloudOps(CloudOps.start(addr, user), user, pass)
                    note = tr("Connecting…", "Подключаюсь…")
                    val a = addr; val u = user
                    bg { try { val l = c.list(c.rootUrl); entries = l; here = c.rootUrl; cloud = c; setPref("dav_addr", a); setPref("dav_user", u); note = "" } catch (e: Throwable) { note = err(e) } }
                }
            }) { Text(tr("Connect", "Подключиться")) }
        } else cloud?.let { c ->
            Text(here, color = MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ com.inkwave.app.DavParse.parent(here, c.rootUrl)?.let { open(c, it) } }) { Text(tr("Up", "Вверх")) }
                OutlinedButton({
                    Files.pick(tr("Choose a PDF to upload", "Выберите PDF для загрузки"), false).firstOrNull()?.let { f ->
                        val target = com.inkwave.app.DavParse.join(here, f.name); val dir = here
                        note = tr("Uploading…", "Загружаю…")
                        bg { try { c.upload(target, f); note = tr("Uploaded ${f.name}", "Загружено: ${f.name}"); entries = c.list(dir) } catch (e: Throwable) { note = err(e) } }
                    }
                }) { Text(tr("Upload a PDF here", "Загрузить PDF сюда")) }
                OutlinedButton({ cloud = null; pass = ""; entries = emptyList() }) { Text(tr("Disconnect", "Отключиться")) }
            }
            for (e in entries) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (e.isDir) OutlinedButton({ open(c, com.inkwave.app.DavParse.join(here, e.name, true)) }) { Text("📁 " + e.name) }
                else if (e.name.lowercase().endsWith(".pdf")) OutlinedButton({
                    Files.saveAs(tr("Save PDF", "Сохранить PDF"), e.name)?.let { to ->
                        val src = com.inkwave.app.DavParse.join(here, e.name)
                        note = tr("Downloading…", "Скачиваю…")
                        bg { note = try { Files.writeSafely(to) { tmp -> c.download(src, tmp) }; tr("Saved ${to.name}", "Сохранено: ${to.name}") } catch (x: Throwable) { err(x) } }
                    }
                }) { Text("📄 " + e.name + "  (" + (e.size / 1024) + " KB)") }
            }
        }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun SpeechScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var text by remember { mutableStateOf("") }
    var rate by remember { mutableStateOf(0f) }
    var proc by remember { mutableStateOf<Process?>(null) }
    var note by remember { mutableStateOf("") }
    Page(tr("Read aloud", "Читать вслух"), back) {
        Text(tr("Uses the voices already in Windows. A Russian or English voice is chosen from the text. If Windows has no voice for the language, its default voice reads it.", "Используются голоса, которые уже есть в Windows. Русский или английский голос выбирается по тексту. Если для языка нет голоса, читает голос по умолчанию."))
        Button({ Files.pick(tr("Choose a PDF", "Выберите PDF"), false).firstOrNull()?.let { f -> file = f; note = try { text = VoiceOps.pdfText(f).take(200000); if (text.isBlank()) tr("This PDF has no text (a scan).", "В этом PDF нет текста (скан).") else "" } catch (e: Throwable) { tr("This PDF could not be read.", "Не удалось прочитать PDF.") } } }) { Text(tr("Choose PDF", "Выбрать PDF")) }
        OutlinedTextField(text, { text = it.take(200000) }, Modifier.width(560.dp), label = { Text(tr("Text (or type your own)", "Текст (или введите свой)")) }, minLines = 4, maxLines = 8)
        Text(tr("Speed: ${rate.toInt()}", "Скорость: ${rate.toInt()}"))
        Slider(rate, { rate = it }, Modifier.width(300.dp), valueRange = -5f..5f, steps = 9)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({
                if (text.isBlank()) note = tr("There is no text to read.", "Нет текста для чтения.")
                else { proc?.destroyForcibly(); proc = try { VoiceOps.start(text, rate.toInt(), null) } catch (e: Exception) { null }; note = if (proc == null) tr("Speech could not start.", "Не удалось начать чтение.") else tr("Reading…", "Читаю…") }
            }) { Text(tr("Read", "Читать")) }
            OutlinedButton({ proc?.destroyForcibly(); proc = null; note = "" }) { Text(tr("Stop", "Стоп")) }
            OutlinedButton({
                if (text.isBlank()) note = tr("There is no text to read.", "Нет текста для чтения.")
                else Files.saveAs(tr("Save audio", "Сохранить звук"), (file?.nameWithoutExtension ?: "reading") + ".wav")?.let { out ->
                    note = tr("Saving audio…", "Сохраняю звук…")
                    kotlin.concurrent.thread { note = try { val p = VoiceOps.start(text, rate.toInt(), out); p.waitFor(); if (out.isFile && out.length() > 100) tr("Saved ${out.name}", "Сохранено: ${out.name}") else tr("Audio could not be saved.", "Не удалось сохранить звук.") } catch (e: Throwable) { tr("Audio could not be saved.", "Не удалось сохранить звук.") } }
                }
            }) { Text(tr("Save as audio file", "Сохранить как аудио")) }
        }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun TranslateScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var server by remember { mutableStateOf(pref("tr_server")) }
    var key by remember { mutableStateOf("") }
    var from by remember { mutableStateOf("auto") }
    var to by remember { mutableStateOf("en") }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Page(tr("Translate document", "Перевод документа"), back) {
        Text(tr("Needs internet and a LibreTranslate server (your own, or one you have access to). The text of the PDF is sent to that server and nowhere else. Scans have no text, so they cannot be translated here.", "Нужен интернет и сервер LibreTranslate (ваш или тот, к которому у вас есть доступ). Текст PDF отправляется только на этот сервер. В сканах нет текста, поэтому здесь их перевести нельзя."))
        OutlinedTextField(server, { server = it.take(300) }, Modifier.width(480.dp), label = { Text(tr("Server address", "Адрес сервера")) }, singleLine = true)
        OutlinedTextField(key, { key = it.take(200) }, Modifier.width(300.dp), label = { Text(tr("API key (if the server needs one)", "Ключ API (если нужен серверу)")) }, singleLine = true, visualTransformation = PasswordVisualTransformation())
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("To:", "На:"))
            for (l in TranslateLogic.LANGS) FilterChip(to == l.code, { to = l.code }, { Text(if (Lang.ru) l.ru else l.en) })
        }
        Button({ Files.pick(tr("Choose a PDF", "Выберите PDF"), false).firstOrNull()?.let { file = it; note = "" } }) { Text(tr("Choose PDF", "Выбрать PDF")) }
        file?.let { Text(it.name) }
        Button({
            val f = file
            if (f == null) note = tr("Choose a PDF first.", "Сначала выберите PDF.")
            else if (server.isBlank()) note = tr("Type the server address.", "Введите адрес сервера.")
            else if (!busy) Files.saveAs(tr("Save translated PDF", "Сохранить переведённый PDF"), f.nameWithoutExtension + "-$to.pdf")?.let { out ->
                busy = true; setPref("tr_server", server); note = tr("Translating…", "Перевожу…")
                kotlin.concurrent.thread {
                    note = try {
                        val text = VoiceOps.pdfText(f)
                        if (text.isBlank()) tr("This PDF has no text (a scan).", "В этом PDF нет текста (скан).")
                        else {
                            val (res, e) = VoiceOps.translateAll(server, text, from, to, key) { i, n -> note = tr("Translating $i of $n…", "Перевожу $i из $n…") }
                            if (res == null) when (e) {
                                TranslateLogic.Reply.LIMIT -> tr("The server says too many requests. Try again later.", "Сервер сообщает о слишком большом числе запросов. Попробуйте позже.")
                                TranslateLogic.Reply.REFUSED -> tr("The server refused. Check the address, key and languages.", "Сервер отказал. Проверьте адрес, ключ и языки.")
                                else -> tr("The server could not be reached.", "Сервер недоступен.")
                            } else { VoiceOps.textToPdf(res, out); tr("Saved ${out.name}. The new PDF has text only, without pictures or layout.", "Сохранено: ${out.name}. В новом PDF только текст, без картинок и вёрстки.") }
                        }
                    } catch (e: Throwable) { tr("The document could not be translated.", "Не удалось перевести документ.") }
                    busy = false
                }
            }
        }) { Text(tr("Translate", "Перевести")) }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun EnhanceScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var look by remember { mutableStateOf(ImageFilters.MAGIC) }
    var straight by remember { mutableStateOf(true) }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var pre by remember { mutableStateOf<Pair<androidx.compose.ui.graphics.ImageBitmap, androidx.compose.ui.graphics.ImageBitmap>?>(null) }
    fun preview() {
        val f = file ?: return
        pre = try { ScanOps.enhancePreview(f, 0, look, straight).let { it.first.toComposeImageBitmap() to it.second.toComposeImageBitmap() } } catch (e: Exception) { null }
    }
    Page(tr("Enhance scan", "Улучшить скан"), back) {
        Text(tr("Cleans and straightens pages. The pages become pictures, so text in the PDF will not be selectable.", "Очищает и выравнивает страницы. Страницы становятся картинками, поэтому текст в PDF нельзя будет выделить."))
        Button({ Files.pick(tr("Choose a PDF", "Выберите PDF"), false).firstOrNull()?.let { file = it; note = ""; preview() } }) { Text(tr("Choose PDF", "Выбрать PDF")) }
        file?.let { Text(it.name) }
        val names = listOf(ImageFilters.MAGIC to tr("Magic colour", "Волшебные цвета"), ImageFilters.SHADOWS to tr("Shadows out", "Без теней"), ImageFilters.SHARP to tr("Sharp text", "Чёткий текст"), ImageFilters.DOCUMENT to tr("Document", "Документ"), ImageFilters.BW to tr("Black and white", "Чёрно-белый"))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for ((k, n) in names) FilterChip(look == k, { look = k; preview() }, { Text(n) }) }
        Row(verticalAlignment = Alignment.CenterVertically) { Switch(straight, { straight = it; preview() }); Text(tr("  Straighten tilted pages", "  Выровнять наклонные страницы")) }
        pre?.let { (a, b) ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Image(a, null, Modifier.width(300.dp)); Image(b, null, Modifier.width(300.dp))
            }
            Text(tr("Before                                              After (first page)", "До                                              После (первая страница)"))
        }
        Button({
            val f = file
            if (f == null) note = tr("Choose a PDF first.", "Сначала выберите PDF.")
            else if (!busy) Files.saveAs(tr("Save PDF", "Сохранить PDF"), f.nameWithoutExtension + "-enhanced.pdf")?.let { out ->
                busy = true; note = tr("Working…", "Работаю…")
                kotlin.concurrent.thread {
                    note = try { val n = ScanOps.enhance(f, out, look, straight); tr("Saved ${out.name}. $n pages straightened.", "Сохранено: ${out.name}. Выровнено страниц: $n.") } catch (e: Throwable) { tr("The PDF could not be made.", "Не удалось создать PDF.") }
                    busy = false
                }
            }
        }) { Text(tr("Save enhanced PDF", "Сохранить улучшенный PDF")) }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun LanguagesScreen(back: () -> Unit) {
    var note by remember { mutableStateOf("") }
    var tick by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf("") }
    Page(tr("Scan languages", "Языки сканера"), back) {
        Text(tr("English and Russian come with the app. More languages are downloaded once from the official Tesseract files and checked before they are used. Needs internet for the download only.", "Английский и русский уже есть в приложении. Остальные языки скачиваются один раз из официальных файлов Tesseract и проверяются перед использованием. Интернет нужен только для скачивания."))
        OcrOps.ensureBase()
        key(tick) {
            for (p in com.inkwave.app.ModelPacks.ALL) {
                val has = com.inkwave.app.ModelPacks.installed(OcrOps.home, p) || (!p.quality && OcrOps.installedCodes().contains(p.lang))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text((if (Lang.ru) p.ru else p.en) + "  (" + (p.size / 1024 / 1024).coerceAtLeast(1) + " MB)", Modifier.width(380.dp))
                    if (busy == p.id) Text(tr("Downloading…", "Скачиваю…"))
                    else if (has) OutlinedButton({ note = if (com.inkwave.app.ModelPacks.remove(OcrOps.home, p)) "" else tr("Could not remove it.", "Не удалось удалить."); OcrOps.ensureBase(); tick++ }) { Text(tr("Remove", "Удалить")) }
                    else OutlinedButton({
                        if (busy.isEmpty()) { busy = p.id; note = ""; kotlin.concurrent.thread {
                            note = try { if (OcrOps.download(p) { }) "" else tr("The download did not match the official file, so it was not installed.", "Загрузка не совпала с официальным файлом, поэтому не установлена.") } catch (e: Throwable) { tr("The download failed. Check your internet.", "Не удалось скачать. Проверьте интернет.") }
                            busy = ""; tick++ } }
                    }) { Text(tr("Install", "Установить")) }
                }
            }
        }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun ReceiptsScreen(back: () -> Unit) {
    var card by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var langs by remember { mutableStateOf("eng+rus") }
    Page(tr("Receipts and cards", "Чеки и карточки"), back) {
        Text(tr("Reads a photo or PDF of a receipt or business card. Check the text, fix it if needed, then read the fields.", "Читает фото или PDF чека или визитки. Проверьте текст, при необходимости исправьте, затем прочитайте поля."))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!card, { card = false }, { Text(tr("Receipt", "Чек")) })
            FilterChip(card, { card = true }, { Text(tr("Business card", "Визитка")) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(langs == "eng+rus", { langs = "eng+rus" }, { Text(tr("English + Russian", "Английский + русский")) })
            FilterChip(langs == "eng", { langs = "eng" }, { Text(tr("English", "Английский")) })
            FilterChip(langs == "rus", { langs = "rus" }, { Text(tr("Russian", "Русский")) })
        }
        Button({
            Files.pickAny(tr("Choose a photo or PDF", "Выберите фото или PDF")).firstOrNull()?.let { f ->
                if (!busy) { busy = true; note = tr("Reading…", "Читаю…")
                    kotlin.concurrent.thread {
                        note = try { text = OcrOps.readFile(f, langs); if (text.isBlank()) tr("No text was found.", "Текст не найден.") else "" }
                        catch (e: UnsatisfiedLinkError) { tr("The reading engine could not start. Install the Microsoft Visual C++ Redistributable and try again.", "Не удалось запустить модуль чтения. Установите Microsoft Visual C++ Redistributable и повторите.") }
                        catch (e: Throwable) { tr("That file could not be read.", "Не удалось прочитать файл.") }
                        busy = false } }
            }
        }) { Text(tr("Choose photo or PDF", "Выбрать фото или PDF")) }
        OutlinedTextField(text, { text = it.take(20000) }, Modifier.width(560.dp), label = { Text(tr("Text", "Текст")) }, minLines = 5, maxLines = 10)
        if (text.isNotBlank()) {
            if (!card) {
                val r = com.inkwave.app.DocFields.parseReceipt(text)
                Text(tr("Shop: ", "Магазин: ") + r.merchant); Text(tr("Date: ", "Дата: ") + r.date)
                Text(tr("Total: ", "Итого: ") + (r.total?.let { "%.2f".format(java.util.Locale.US, it) } ?: "-") + " " + r.currency)
                Text(tr("Tax: ", "Налог: ") + (r.tax?.let { "%.2f".format(java.util.Locale.US, it) } ?: "-"))
                for ((n, a) in r.items) Text("• $n  ${"%.2f".format(java.util.Locale.US, a)}")
                OutlinedButton({ Files.saveAs(tr("Save table", "Сохранить таблицу"), "receipt.csv")?.writeText("\uFEFF" + com.inkwave.app.DocFields.receiptCsv(r), Charsets.UTF_8) }) { Text(tr("Save as table (.csv)", "Сохранить как таблицу (.csv)")) }
            } else {
                val c = com.inkwave.app.DocFields.parseCard(text)
                Text(tr("Name: ", "Имя: ") + c.name); Text(tr("Company: ", "Компания: ") + c.company); Text(tr("Title: ", "Должность: ") + c.title)
                Text(tr("Phones: ", "Телефоны: ") + c.phones.joinToString(", ")); Text("Email: " + c.emails.joinToString(", ")); Text(tr("Sites: ", "Сайты: ") + c.sites.joinToString(", ")); Text(tr("Address: ", "Адрес: ") + c.address)
                OutlinedButton({ Files.saveAs(tr("Save contact", "Сохранить контакт"), (c.name.ifBlank { "contact" }) + ".vcf")?.writeText(OcrOps.vcard(c), Charsets.UTF_8) }) { Text(tr("Save as contact (.vcf)", "Сохранить как контакт (.vcf)")) }
            }
        }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun EraseScreen(back: () -> Unit) {
    var img by remember { mutableStateOf<java.awt.image.BufferedImage?>(null) }
    val history = remember { mutableListOf<java.awt.image.BufferedImage>() }
    var tick by remember { mutableStateOf(0) }
    val strokes = remember { androidx.compose.runtime.mutableStateListOf<List<Pair<Float, Float>>>() }
    var brush by remember { mutableStateOf(0.04f) }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var cur by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    var boxSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize(1, 1)) }
    Page(tr("Smart Erase", "Умный ластик"), back) {
        Text(tr("Paint over what should go. It is filled from what is around it. Works best on small things on a calm background.", "Закрасьте то, что нужно убрать. Место заполнится по окружающему фону. Лучше всего работает для небольших предметов на спокойном фоне."))
        Button({
            Files.pickAny(tr("Choose a photo", "Выберите фото")).firstOrNull { it.extension.lowercase() in PicOps.IMAGE_EXT }?.let { f ->
                val i = try { javax.imageio.ImageIO.read(f) } catch (e: Exception) { null }
                if (i == null) note = tr("That file is not a picture.", "Этот файл не является картинкой.") else { img = i; history.clear(); strokes.clear(); note = ""; tick++ }
            }
        }) { Text(tr("Choose photo", "Выбрать фото")) }
        img?.let { im ->
            val bmp = remember(tick) { im.toComposeImageBitmap() }
            val ratio = im.height.toFloat() / im.width
            androidx.compose.foundation.layout.Box(Modifier.width(640.dp).height((640 * ratio).dp)
                .onSizeChanged { boxSize = it }
                .pointerInput(tick) {
                    detectDragGestures(
                        onDragStart = { cur = listOf(it.x / boxSize.width to it.y / boxSize.height) },
                        onDrag = { c, _ -> cur = cur + (c.position.x / boxSize.width to c.position.y / boxSize.height) },
                        onDragEnd = { if (cur.isNotEmpty()) strokes.add(cur); cur = emptyList() },
                    )
                }) {
                Image(bmp, null, Modifier.matchParentSize(), contentScale = androidx.compose.ui.layout.ContentScale.FillBounds)
                androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                    val bw = brush * size.width
                    for (s in strokes + listOf(cur)) {
                        val pts = s.map { androidx.compose.ui.geometry.Offset(it.first * size.width, it.second * size.height) }
                        if (pts.size == 1) drawCircle(androidx.compose.ui.graphics.Color.Red.copy(alpha = 0.45f), bw / 2, pts[0])
                        for (i in 1 until pts.size) drawLine(androidx.compose.ui.graphics.Color.Red.copy(alpha = 0.45f), pts[i - 1], pts[i], strokeWidth = bw, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    }
                }
            }
            Text(tr("Brush size", "Размер кисти"))
            Slider(brush, { brush = it }, Modifier.width(300.dp), valueRange = 0.01f..0.12f)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({
                    if (strokes.isEmpty()) note = tr("Paint over something first.", "Сначала что-нибудь закрасьте.")
                    else if (!busy) { busy = true; note = tr("Working…", "Работаю…")
                        val s = strokes.toList(); val b = brush; val cur0 = im
                        kotlin.concurrent.thread {
                            note = try { val m = PhotoOps.maskFrom(cur0.width, cur0.height, s, b); val r = PhotoOps.erase(cur0, m); history.add(cur0); img = r; strokes.clear(); tick++; "" }
                            catch (e: Throwable) { tr("The erase failed.", "Не удалось стереть.") }
                            busy = false }
                    }
                }) { Text(tr("Erase", "Стереть")) }
                OutlinedButton({ if (strokes.isNotEmpty()) strokes.removeAt(strokes.size - 1) else if (history.isNotEmpty()) { img = history.removeAt(history.size - 1); tick++ } }) { Text(tr("Undo", "Отменить")) }
                OutlinedButton({
                    Files.saveAs(tr("Save photo", "Сохранить фото"), "erased.png")?.let { out ->
                        note = try { val png = out.extension.lowercase() != "jpg" && out.extension.lowercase() != "jpeg"; javax.imageio.ImageIO.write(im, if (png) "png" else "jpg", if (png && out.extension.lowercase() != "png") File(out.path + ".png") else out); tr("Saved ${out.name}", "Сохранено: ${out.name}") } catch (e: Throwable) { tr("The photo could not be saved.", "Не удалось сохранить фото.") }
                    }
                }) { Text(tr("Save", "Сохранить")) }
            }
        }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun IdPhotoScreen(back: () -> Unit) {
    var src by remember { mutableStateOf<java.awt.image.BufferedImage?>(null) }
    var size by remember { mutableStateOf(0) }
    var bg by remember { mutableStateOf(0) }
    var zoom by remember { mutableStateOf(1f) }
    var panX by remember { mutableStateOf(0f) }
    var panY by remember { mutableStateOf(0f) }
    var result by remember { mutableStateOf<java.awt.image.BufferedImage?>(null) }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun make() {
        val s = src ?: return
        if (busy) return
        busy = true; note = tr("Working…", "Работаю…")
        val sz = com.inkwave.app.IdPhoto.SIZES[size]; val c = com.inkwave.app.IdPhoto.BGS[bg].rgb
        kotlin.concurrent.thread {
            note = try { result = PhotoOps.idPhoto(s, sz.wMm, sz.hMm, c, zoom, panX, panY); "" } catch (e: Throwable) { tr("The photo could not be made.", "Не удалось сделать фото.") }
            busy = false
        }
    }
    Page(tr("ID photo", "Фото на документы"), back) {
        Text(tr("Cuts you out and puts a flat background, at the exact size, 300 dpi. Works best with a plain light wall behind you and the face in the middle. The phone version uses a trained model and can cut hair more finely.", "Вырезает вас и ставит ровный фон точного размера, 300 dpi. Лучше всего работает на простой светлой стене и с лицом посередине. В телефоне используется обученная модель, она точнее вырезает волосы."))
        Button({
            Files.pickAny(tr("Choose a photo", "Выберите фото")).firstOrNull { it.extension.lowercase() in PicOps.IMAGE_EXT }?.let { f ->
                val i = try { javax.imageio.ImageIO.read(f) } catch (e: Exception) { null }
                if (i == null) note = tr("That file is not a picture.", "Этот файл не является картинкой.") else { src = i; result = null; zoom = 1f; panX = 0f; panY = 0f; make() }
            }
        }) { Text(tr("Choose photo", "Выбрать фото")) }
        Text(tr("Size", "Размер"))
        for ((i, s) in com.inkwave.app.IdPhoto.SIZES.withIndex()) FilterChip(size == i, { size = i; make() }, { Text(s.label + "  " + (if (Lang.ru) s.ru else s.en)) })
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((i, b) in com.inkwave.app.IdPhoto.BGS.withIndex()) FilterChip(bg == i, { bg = i; make() }, { Text(if (Lang.ru) b.ru else b.en) })
        }
        if (src != null) {
            Text(tr("Zoom", "Масштаб")); Slider(zoom, { zoom = it }, Modifier.width(300.dp), valueRange = 1f..2.5f, onValueChangeFinished = { make() })
            Text(tr("Move left or right", "Сдвиг влево или вправо")); Slider(panX, { panX = it }, Modifier.width(300.dp), valueRange = -0.5f..0.5f, onValueChangeFinished = { make() })
            Text(tr("Move up or down", "Сдвиг вверх или вниз")); Slider(panY, { panY = it }, Modifier.width(300.dp), valueRange = -0.5f..0.5f, onValueChangeFinished = { make() })
        }
        result?.let { r ->
            Image(r.toComposeImageBitmap(), null, Modifier.width(260.dp))
            val sz = com.inkwave.app.IdPhoto.SIZES[size]
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ Files.saveAs(tr("Save photo", "Сохранить фото"), "id-photo.jpg")?.let { note = try { it.writeBytes(PhotoOps.jpegBytes(r)); tr("Saved ${it.name}", "Сохранено: ${it.name}") } catch (e: Throwable) { tr("The photo could not be saved.", "Не удалось сохранить фото.") } } }) { Text(tr("Save photo", "Сохранить фото")) }
                OutlinedButton({ Files.saveAs(tr("Save sheet", "Сохранить лист"), "id-sheet-10x15.jpg")?.let { note = try { it.writeBytes(PhotoOps.jpegBytes(PhotoOps.sheet(r, sz.wMm, sz.hMm, 152.4f, 101.6f))); tr("Saved ${it.name}", "Сохранено: ${it.name}") } catch (e: Throwable) { tr("The sheet could not be saved.", "Не удалось сохранить лист.") } } }) { Text(tr("Print sheet 10 × 15 cm", "Лист для печати 10 × 15 см")) }
                OutlinedButton({ Files.saveAs(tr("Save sheet", "Сохранить лист"), "id-sheet-A4.jpg")?.let { note = try { it.writeBytes(PhotoOps.jpegBytes(PhotoOps.sheet(r, sz.wMm, sz.hMm, 210f, 297f))); tr("Saved ${it.name}", "Сохранено: ${it.name}") } catch (e: Throwable) { tr("The sheet could not be saved.", "Не удалось сохранить лист.") } } }) { Text(tr("Print sheet A4", "Лист для печати A4")) }
            }
        }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}
