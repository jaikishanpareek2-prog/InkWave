package com.inkwave.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.inkwave.app.RedactLogic
import org.apache.pdfbox.Loader
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import java.io.File

/** A page picture with page buttons. Dragging on it draws a box, given back in fractions of the page. */
@Composable
internal fun PagePreview(file: File, pages: Int, page: Int, onPage: (Int) -> Unit, overlays: List<RedactLogic.Box>, color: Color, onTap: ((Float, Float) -> Unit)? = null, onBox: (RedactLogic.Box) -> Unit) {
    val bmp = remember(file, page) {
        try { Loader.loadPDF(file).use { PDFRenderer(it).renderImageWithDPI(page, 80f, ImageType.RGB).toComposeImageBitmap() } } catch (e: Exception) { null }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({ if (page > 0) onPage(page - 1) }) { Text("◀") }
        Text(tr("Page ${page + 1} of $pages", "Страница ${page + 1} из $pages"))
        OutlinedButton({ if (page < pages - 1) onPage(page + 1) }) { Text("▶") }
    }
    if (bmp == null) { Text(tr("This page cannot be shown.", "Эту страницу не удалось показать.")); return }
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize(1, 1)) }
    var a by remember { mutableStateOf<Offset?>(null) }
    var b by remember { mutableStateOf<Offset?>(null) }
    val ratio = bmp.height.toFloat() / bmp.width
    Box(Modifier.width(560.dp).height((560 * ratio).dp).border(1.dp, Color.Gray)
        .onSizeChanged { size = it }
        .pointerInput(page, onTap != null) { if (onTap != null) detectTapGestures { if (size.width > 1) onTap(it.x / size.width, it.y / size.height) } }
        .pointerInput(page) {
            detectDragGestures(
                onDragStart = { a = it; b = it },
                onDrag = { c, _ -> b = c.position },
                onDragEnd = {
                    val s = a; val e = b
                    if (s != null && e != null && size.width > 1) RedactLogic.box(s.x / size.width, s.y / size.height, e.x / size.width, e.y / size.height)?.let(onBox)
                    a = null; b = null
                },
                onDragCancel = { a = null; b = null },
            )
        }) {
        Image(bmp, null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
        Canvas(Modifier.matchParentSize()) {
            for (o in overlays) {
                drawRect(color.copy(alpha = 0.25f), Offset(o.l * size.width, o.t * size.height), Size((o.r - o.l) * size.width, (o.b - o.t) * size.height))
                drawRect(color, Offset(o.l * size.width, o.t * size.height), Size((o.r - o.l) * size.width, (o.b - o.t) * size.height), style = Stroke(2f))
            }
            val s = a; val e = b
            if (s != null && e != null) drawRect(Color.Blue, Offset(minOf(s.x, e.x), minOf(s.y, e.y)), Size(kotlin.math.abs(e.x - s.x), kotlin.math.abs(e.y - s.y)), style = Stroke(2f))
        }
    }
}

@Composable
private fun SignaturePad(strokes: MutableList<List<Pair<Float, Float>>>) {
    var cur by remember { mutableStateOf<List<Offset>>(emptyList()) }
    Box(Modifier.width(420.dp).height(150.dp).background(Color.White).border(1.dp, Color.Gray).pointerInput(Unit) {
        detectDragGestures(
            onDragStart = { cur = listOf(it) },
            onDrag = { c, _ -> cur = cur + c.position },
            onDragEnd = { if (cur.isNotEmpty()) strokes.add(cur.map { it.x to it.y }); cur = emptyList() },
        )
    }) {
        Canvas(Modifier.matchParentSize()) {
            val all = strokes.map { s -> s.map { Offset(it.first, it.second) } } + listOf(cur)
            for (s in all) for (i in 1 until s.size) drawLine(Color(0xFF141E5A), s[i - 1], s[i], strokeWidth = 4f)
        }
    }
}

/** sign = true is the Sign tool, false is Markup. */
@Composable
fun MarkScreen(sign: Boolean, back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var pages by remember { mutableStateOf(0) }
    var page by remember { mutableStateOf(0) }
    var note by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(if (sign) MarkOps.SIGN else MarkOps.HIGHLIGHT) }
    var text by remember { mutableStateOf("") }
    val marks = remember { mutableStateListOf<MarkOps.Mark>() }
    val strokes = remember { mutableStateListOf<List<Pair<Float, Float>>>() }
    var sigVersion by remember { mutableStateOf(0) }
    Page(if (sign) tr("Sign", "Подпись") else tr("Markup", "Разметка"), back) {
        Button({
            Files.pick(tr("Choose a PDF", "Выберите PDF"), false).firstOrNull()?.let { f ->
                note = try { pages = PdfOps.pageCount(f); file = f; page = 0; marks.clear(); "" } catch (e: Exception) { tr("This PDF could not be opened. It may have a password.", "Не удалось открыть PDF. Возможно, он закрыт паролем.") }
            }
        }) { Text(tr("Choose PDF", "Выбрать PDF")) }
        if (sign) {
            Text(tr("1. Draw your signature with the mouse or a finger.", "1. Нарисуйте подпись мышью или пальцем."))
            key(sigVersion) { SignaturePad(strokes) }
            OutlinedButton({ strokes.clear(); sigVersion++ }) { Text(tr("Clear signature", "Стереть подпись")) }
            Text(tr("2. Drag a box on the page where it should go.", "2. Проведите рамку на странице, куда её поставить."))
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(kind == MarkOps.HIGHLIGHT, { kind = MarkOps.HIGHLIGHT }, { Text(tr("Highlight", "Выделить")) })
                FilterChip(kind == MarkOps.BOX, { kind = MarkOps.BOX }, { Text(tr("Frame", "Рамка")) })
                FilterChip(kind == MarkOps.TEXT, { kind = MarkOps.TEXT }, { Text(tr("Text", "Текст")) })
            }
            if (kind == MarkOps.TEXT) OutlinedTextField(text, { text = it.take(100) }, Modifier.width(420.dp), label = { Text(tr("Text to place", "Текст")) }, singleLine = true)
            Text(tr("Drag a box on the page.", "Проведите рамку на странице."))
        }
        file?.let { f ->
            PagePreview(f, pages, page, { page = it }, marks.filter { it.page == page }.map { it.box }, Color(0xFF1565C0)) { box ->
                if (sign) {
                    val img = MarkOps.signatureImage(strokes.toList())
                    if (img == null) note = tr("Draw your signature first.", "Сначала нарисуйте подпись.")
                    else { marks.add(MarkOps.Mark(page, MarkOps.SIGN, box, image = img)); note = "" }
                } else if (kind == MarkOps.TEXT && text.isBlank()) note = tr("Type the text first.", "Сначала введите текст.")
                else { marks.add(MarkOps.Mark(page, kind, box, text.trim())); note = "" }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("${marks.size} placed", "Поставлено: ${marks.size}"))
                OutlinedButton({ if (marks.isNotEmpty()) marks.removeAt(marks.size - 1) }) { Text(tr("Undo last", "Отменить последнее")) }
                Button({
                    if (marks.isEmpty()) note = tr("Place something first.", "Сначала что-нибудь поставьте.")
                    else Files.saveAs(tr("Save PDF", "Сохранить PDF"), f.nameWithoutExtension + (if (sign) "-signed" else "-marked") + ".pdf")?.let { out ->
                        note = try { MarkOps.apply(f, out, marks.toList()); tr("Saved ${out.name}", "Сохранено: ${out.name}") } catch (e: Exception) { tr("The PDF could not be saved.", "Не удалось сохранить PDF.") }
                    }
                }) { Text(tr("Save PDF", "Сохранить PDF")) }
            }
        }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun RedactScreen(back: () -> Unit) {
    var file by remember { mutableStateOf<File?>(null) }
    var pages by remember { mutableStateOf(0) }
    var page by remember { mutableStateOf(0) }
    var note by remember { mutableStateOf("") }
    val kinds = remember { mutableStateListOf(RedactLogic.Kind.EMAIL, RedactLogic.Kind.PHONE, RedactLogic.Kind.CARD, RedactLogic.Kind.IBAN) }
    var custom by remember { mutableStateOf("") }
    val auto = remember { mutableStateOf<Map<Int, List<RedactLogic.Box>>>(emptyMap()) }
    val manual = remember { mutableStateListOf<Pair<Int, RedactLogic.Box>>() }
    val names = mapOf(RedactLogic.Kind.EMAIL to tr("Emails", "Почта"), RedactLogic.Kind.PHONE to tr("Phones", "Телефоны"), RedactLogic.Kind.CARD to tr("Card numbers", "Номера карт"), RedactLogic.Kind.IBAN to "IBAN", RedactLogic.Kind.LINK to tr("Links", "Ссылки"))
    fun all(): Map<Int, List<RedactLogic.Box>> {
        val m = LinkedHashMap<Int, MutableList<RedactLogic.Box>>()
        for ((p, l) in auto.value) m.getOrPut(p) { ArrayList() }.addAll(l)
        for ((p, b) in manual) m.getOrPut(p) { ArrayList() }.add(b)
        return m
    }
    Page(tr("Safe redaction", "Безопасное скрытие"), back) {
        Text(tr("Hidden parts are covered with solid black and those pages become pictures, so the hidden text cannot be copied or found.", "Скрытые места закрываются чёрным, а такие страницы становятся картинками, поэтому скрытый текст нельзя скопировать или найти."))
        Button({
            Files.pick(tr("Choose a PDF", "Выберите PDF"), false).firstOrNull()?.let { f ->
                note = try { pages = PdfOps.pageCount(f); file = f; page = 0; auto.value = emptyMap(); manual.clear(); "" } catch (e: Exception) { tr("This PDF could not be opened. It may have a password.", "Не удалось открыть PDF. Возможно, он закрыт паролем.") }
            }
        }) { Text(tr("Choose PDF", "Выбрать PDF")) }
        file?.let { f ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (k in RedactLogic.Kind.values()) FilterChip(k in kinds, { if (k in kinds) kinds.remove(k) else kinds.add(k) }, { Text(names[k] ?: k.name) })
            }
            OutlinedTextField(custom, { custom = it.take(200) }, Modifier.width(420.dp), label = { Text(tr("Own words, separated by commas", "Свои слова через запятую")) }, singleLine = true)
            Button({
                note = try {
                    auto.value = MarkOps.findPrivate(f, kinds.toSet(), custom.split(',').map { it.trim() }.filter { it.isNotEmpty() })
                    val n = auto.value.values.sumOf { it.size }
                    if (n == 0) tr("Nothing found. A scan has no text, so draw boxes by hand.", "Ничего не найдено. В скане нет текста, проведите рамки вручную.") else tr("Found $n places.", "Найдено мест: $n.")
                } catch (e: Exception) { tr("The text could not be read.", "Не удалось прочитать текст.") }
            }) { Text(tr("Find private details", "Найти личные данные")) }
            Text(tr("You can also drag boxes on the page by hand.", "Рамки можно проводить и вручную на странице."))
            PagePreview(f, pages, page, { page = it }, all()[page].orEmpty(), Color(0xFFC62828)) { manual.add(page to it) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("${all().values.sumOf { it.size }} boxes", "Рамок: ${all().values.sumOf { it.size }}"))
                OutlinedButton({ if (manual.isNotEmpty()) manual.removeAt(manual.size - 1) }) { Text(tr("Undo last hand box", "Отменить последнюю рамку")) }
                Button({
                    val m = all()
                    if (m.isEmpty()) note = tr("There is nothing to hide yet.", "Пока нечего скрывать.")
                    else Files.saveAs(tr("Save PDF", "Сохранить PDF"), f.nameWithoutExtension + "-redacted.pdf")?.let { out ->
                        note = try { MarkOps.redact(f, out, m); tr("Saved ${out.name}", "Сохранено: ${out.name}") } catch (e: Exception) { tr("The PDF could not be saved.", "Не удалось сохранить PDF.") }
                    }
                }) { Text(tr("Hide and save", "Скрыть и сохранить")) }
            }
        }
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun BatchScreen(back: () -> Unit) {
    var files by remember { mutableStateOf<List<File>>(emptyList()) }
    var fix by remember { mutableStateOf(false) }
    var comp by remember { mutableStateOf(-1) }
    var nums by remember { mutableStateOf(false) }
    var wm by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    val log = remember { mutableStateListOf<String>() }
    Page(tr("Batch queue", "Пакетная обработка"), back) {
        Button({ val p = Files.pick(tr("Choose PDFs", "Выберите PDF"), true); if (p.isNotEmpty()) files = (files + p).distinct() }) { Text(tr("Add PDFs", "Добавить PDF")) }
        Text(tr("${files.size} files", "Файлов: ${files.size}"))
        OutlinedButton({ files = emptyList() }) { Text(tr("Clear list", "Очистить список")) }
        Text(tr("Steps, done in this order:", "Шаги, выполняются в таком порядке:"))
        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(fix, { fix = it }); Text(tr("Flatten and fix", "Склеить и починить")) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("Compress:", "Сжатие:"))
            FilterChip(comp == -1, { comp = -1 }, { Text(tr("Off", "Выкл")) })
            FilterChip(comp == 0, { comp = 0 }, { Text(tr("Light", "Лёгкое")) })
            FilterChip(comp == 1, { comp = 1 }, { Text(tr("Medium", "Среднее")) })
            FilterChip(comp == 2, { comp = 2 }, { Text(tr("Strong", "Сильное")) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(nums, { nums = it }); Text(tr("Page numbers (bottom centre)", "Номера страниц (внизу по центру)")) }
        OutlinedTextField(wm, { wm = it.take(40) }, Modifier.width(320.dp), label = { Text(tr("Watermark text (empty is off)", "Водяной знак (пусто = выкл)")) }, singleLine = true)
        OutlinedTextField(pw, { pw = it.take(60) }, Modifier.width(320.dp), label = { Text(tr("Password (empty is off)", "Пароль (пусто = выкл)")) }, singleLine = true)
        Button({
            val s = BatchOps.Steps(fix, comp, nums, wm, pw)
            if (files.isEmpty()) note = tr("Add PDFs first.", "Сначала добавьте PDF.")
            else if (!s.any()) note = tr("Choose at least one step.", "Выберите хотя бы один шаг.")
            else if (!running) Files.saveAs(tr("Choose a folder: type any name, results go next to it", "Выберите папку: введите любое имя, результаты сохранятся рядом"), "results")?.parentFile?.let { dir ->
                running = true; log.clear(); note = ""
                val list = files
                kotlin.concurrent.thread {
                    var ok = 0
                    BatchOps.run(list, dir, s) { f, err ->
                        if (err == null) { ok++; log.add("✓ ${f.name}") } else log.add("✗ ${f.name} (${if (err == "password") tr("has a password", "закрыт паролем") else tr("could not be processed", "не удалось обработать")})")
                    }
                    note = tr("Done: $ok of ${list.size} saved in ${dir.name}", "Готово: $ok из ${list.size}, папка ${dir.name}")
                    running = false
                }
            }
        }) { Text(if (running) tr("Working…", "Работаю…") else tr("Start", "Начать")) }
        for (l in log) Text(l)
        if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
    }
}
