package com.inkwave.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** The "which pages" part shared by the watermark, page number and header and footer dialogs. */
@Composable
internal fun ColumnScope.PageSpecRows(range: String, onRange: (String) -> Unit, parity: Int, onParity: (Int) -> Unit) {
    val c = Ink.colors
    InkText(tr("Which pages", "Какие страницы"), size = 13, weight = FontWeight.Bold, color = c.subtle)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ScChoice(tr("All", "Все"), parity == PageRange.ALL, height = 38, hpad = 14) { onParity(PageRange.ALL) }
        ScChoice(tr("Odd", "Нечётные"), parity == PageRange.ODD, height = 38, hpad = 14) { onParity(PageRange.ODD) }
        ScChoice(tr("Even", "Чётные"), parity == PageRange.EVEN, height = 38, hpad = 14) { onParity(PageRange.EVEN) }
    }
    ToolField(range, onRange, tr("Pages, like 1-3, 5, 8- (empty means all)", "Страницы, например 1-3, 5, 8- (пусто значит все)"))
    if (!PageRange.valid(range)) InkText(tr("This is not a page range.", "Это не диапазон страниц."), size = 12, color = c.error)
}

/** Header and footer text on the pages. */
@Composable
internal fun ToolActivity.HeaderDialog() {
    val c = Ink.colors
    var header by remember { mutableStateOf("") }
    var footer by remember { mutableStateOf("") }
    var hPos by remember { mutableIntStateOf(1) }
    var fPos by remember { mutableIntStateOf(1) }
    var size by remember { mutableIntStateOf(1) }
    var rng by remember { mutableStateOf("") }
    var par by remember { mutableIntStateOf(0) }
    val date = remember { java.time.LocalDate.now().toString() }
    val st = HfStyle(header, footer, hPos, fPos, size)
    ScDialog(
        title = tr("Header and footer", "Колонтитулы"),
        onDismiss = { },
        cancelable = false,
        confirm = {
            ScTextBtn(tr("Apply", "Применить"), {
                if (header.isBlank() && footer.isBlank()) {
                    toast(tr("Type a header or a footer", "Введите верхний или нижний текст"))
                } else if (!PageRange.valid(rng)) {
                    toast(tr("Check the page range", "Проверьте диапазон страниц"))
                } else {
                    dlg = null
                    runExport(pages.toList(), Stamp.limit(Stamp.headerFooter(st, date), rng, par))
                }
            })
        },
        dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null; finish() }) }
    ) {
        Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val ov = remember(header, footer, hPos, fPos, size, rng, par) { Stamp.limit(Stamp.headerFooter(st, date), rng, par) }
            Box(Modifier.fillMaxWidth(0.55f).align(Alignment.CenterHorizontally)) { StampPreview(ov, pageIndex = 0, pages = 12) }
            InkText(tr("Header (top of the page)", "Верхний текст"), size = 13, weight = FontWeight.Bold, color = c.subtle)
            ToolField(header, { header = it }, tr("For example: Contract 2026", "Например: Договор 2026"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScChoice(tr("Left", "Слева"), hPos == 0, height = 38, hpad = 14) { hPos = 0 }
                ScChoice(tr("Centre", "Центр"), hPos == 1, height = 38, hpad = 14) { hPos = 1 }
                ScChoice(tr("Right", "Справа"), hPos == 2, height = 38, hpad = 14) { hPos = 2 }
            }
            InkText(tr("Footer (bottom of the page)", "Нижний текст"), size = 13, weight = FontWeight.Bold, color = c.subtle)
            ToolField(footer, { footer = it }, tr("For example: Page {page} of {total}", "Например: Стр. {page} из {total}"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScChoice(tr("Left", "Слева"), fPos == 0, height = 38, hpad = 14) { fPos = 0 }
                ScChoice(tr("Centre", "Центр"), fPos == 1, height = 38, hpad = 14) { fPos = 1 }
                ScChoice(tr("Right", "Справа"), fPos == 2, height = 38, hpad = 14) { fPos = 2 }
            }
            InkText(tr("You can use {page}, {total} and {date}.", "Можно использовать {page}, {total} и {date}."), size = 12, color = c.subtle)
            InkText(tr("Size", "Размер"), size = 13, weight = FontWeight.Bold, color = c.subtle)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScChoice(tr("Small", "Малый"), size == 0, height = 38, hpad = 14) { size = 0 }
                ScChoice(tr("Medium", "Средний"), size == 1, height = 38, hpad = 14) { size = 1 }
                ScChoice(tr("Large", "Большой"), size == 2, height = 38, hpad = 14) { size = 2 }
            }
            PageSpecRows(rng, { rng = it }, par, { par = it })
        }
    }
}
