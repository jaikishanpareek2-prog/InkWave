package com.inkwave.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

sealed class ScanDlg {
    object Rename : ScanDlg()
    object DelLast : ScanDlg()
    object SignMenu : ScanDlg()
    object SignPick : ScanDlg()
    object SignNew : ScanDlg()
    object Ocr : ScanDlg()
    object Saved : ScanDlg()
    object Leave : ScanDlg()
    class MarksLoss(val then: () -> Unit) : ScanDlg()
}

class ScanEditActivity : ComponentActivity() {
    private val exec = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())
    private var idx by mutableIntStateOf(0)
    private var rev by mutableIntStateOf(0)
    private var token = 0
    private var scanName by mutableStateOf("")
    private var delSig by mutableStateOf<File?>(null)
    private var scanNameAuto = ""
    private var savedId: String? = null

    // Cancel for reading text (OCR). Other busy steps here cannot be cancelled safely.
    @Volatile private var ocrJob: JobCancel? = null
    private var cancelAction by mutableStateOf<(() -> Unit)?>(null)

    private fun cancelOcr() {
        ocrJob?.cancel()
        ocrJob = null
        cancelAction = null
        busyMsg = null
        toast(tr("Cancelled", "Отменено"))
    }
    private var shownBmp by mutableStateOf<Bitmap?>(null)
    private var lastBmp: Bitmap? = null
    private var pressing = false
    private var undoMsg by mutableStateOf<String?>(null)
    private var hideUndo: Runnable? = null
    private var lastDeleted: ScanPage? = null
    private var lastDelIdx = 0
    private var showCrop by mutableStateOf(false)
    private var cropBmp by mutableStateOf<Bitmap?>(null)
    private var cropCorners by mutableStateOf(floatArrayOf(0.04f, 0.04f, 0.96f, 0.04f, 0.96f, 0.96f, 0.04f, 0.96f))
    private var cropView: CropView? = null
    private var dlg by mutableStateOf<ScanDlg?>(null)
    private var adjOpen by mutableStateOf(false)
    private var adjTick by mutableStateOf(0)
    private val adjRun = Runnable { render(false) }
    private var busyMsg by mutableStateOf<String?>(null)
    private var ocrText by mutableStateOf("")
    private var ocrLang by mutableStateOf("eng")
    private var ocrBlock by mutableStateOf(false)
    private var ocrSrc: Bitmap? = null
    private var pendingSig: File? = null

    private fun toast(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt("idx", idx)
        out.putString("name", scanName)
        out.putString("auto", scanNameAuto)
    }

    private fun page(): ScanPage {
        // the camera strip can delete pages while this screen is behind it
        val last = ScanSession.pages.size - 1
        if (idx > last) idx = last
        if (idx < 0) idx = 0
        return ScanSession.pages[idx]
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (!ScanDraft.restore(this)) {
            finish()
            return
        }
        scanName = tr("Scan ", "Скан ") + SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        scanNameAuto = scanName
        if (b == null) {
            // back after the app was closed by the system: the draft remembers the page and the name
            idx = ScanSession.draftIdx.coerceIn(0, (ScanSession.pages.size - 1).coerceAtLeast(0))
            if (ScanSession.draftName.isNotBlank()) scanName = ScanSession.draftName
        }
        if (b != null) {
            // the screen was recreated (dark mode, font size, memory): keep the page and the name the person chose
            idx = b.getInt("idx", 0).coerceIn(0, (ScanSession.pages.size - 1).coerceAtLeast(0))
            b.getString("name")?.let { scanName = it }
            b.getString("auto")?.let { scanNameAuto = it }
        }
        val act = this
        setContent {
            InkWaveTheme(ThemeStore.load(act)) {
                InkSystemBars()
                Screen()
            }
        }
        updateCounter()
        render(true)
    }

    // ---------- screens ----------

    @Composable
    private fun Screen() {
        val rv = rev
        BackHandler(enabled = showCrop) { closeCrop() }
        BackHandler(enabled = !showCrop && dlg == null && savedId == null && ScanSession.pages.isNotEmpty()) { dlg = ScanDlg.Leave }
        Box(
            Modifier
                .fillMaxSize()
                .background(Ink.colors.bg)
                .systemBarsPadding()
        ) {
            if (showCrop) CropLayer() else EditLayer(rv)
        }
        Dialogs()
    }

    @Composable
    private fun EditLayer(rv: Int) {
        val pages = ScanSession.pages
        val pg = pages.getOrNull(idx)
        val total = pages.size
        val fn = if (tr("a", "b") == "a") FILTERS_EN else FILTERS_RU
        val tools = listOf<Triple<String, IconKind, () -> Unit>?>(
            Triple(tr("Retake", "Переснять"), IconKind.SCAN) { retake() },
            Triple(tr("Left", "Влево"), IconKind.ROTATE_L) { rotate(-90) },
            Triple(tr("Right", "Вправо"), IconKind.ROTATE_R) { rotate(90) },
            Triple(tr("Crop", "Рамка"), IconKind.CROP) { openCrop() },
            null,
            Triple(tr("Add page", "Добавить"), IconKind.PLUS) { addPage() },
            Triple(tr("Copy", "Копия"), IconKind.COPY) { duplicatePage() },
            Triple(tr("Earlier", "Раньше"), IconKind.BACK) { movePage(-1) },
            Triple(tr("Later", "Позже"), IconKind.CHEVRON) { movePage(1) },
            null,
            Triple(tr("Adjust", "Настройка"), IconKind.SLIDERS) { adjOpen = !adjOpen },
            Triple(tr("Sign", "Подпись"), IconKind.PEN) { signMenu() },
            Triple(tr("Markup", "Пометки"), IconKind.MARKUP) { openMarkup() },
            Triple(tr("Read text", "Читать текст"), IconKind.TEXT) { readText() }
        )
        val header: @Composable () -> Unit = { 
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScRound(description = tr("Back", "Назад"), onClick = { if (ScanSession.pages.isNotEmpty() && savedId == null) dlg = ScanDlg.Leave else finish() }) { InkIcon(IconKind.BACK, Ink.colors.text, Modifier.size(22.dp)) }
                Row(
                    Modifier
                        .weight(1f)
                        .padding(start = 12.dp)
                        .scTap { dlg = ScanDlg.Rename },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InkText(scanName, Modifier.weight(1f, fill = false), size = 18, weight = FontWeight.Bold, color = Ink.colors.text, maxLines = 1)
                    Spacer(Modifier.width(8.dp))
                    InkIcon(IconKind.MARKUP, Ink.colors.subtle, Modifier.size(18.dp))
                }
            }
        }
        val preview: @Composable (Modifier) -> Unit = { mod ->
            Box(
                mod
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .clip(Ink.shapes.hero)
                    .background(Ink.colors.surface2)
            ) {
                val bmp = shownBmp
                if (bmp != null) {
                    Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize().padding(10.dp), contentScale = ContentScale.Fit)
                }
                ScRound(Modifier.align(Alignment.TopStart).padding(10.dp), tone = Ink.colors.bg, description = tr("Delete page", "Удалить страницу"), onClick = { deletePage() }) {
                    ScTrash(Ink.colors.text)
                }
                if (pg != null && pg.blur == 2 && !pg.blurOff && SmartScan.enabled(this@ScanEditActivity)) {
                    Column(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 10.dp, end = 10.dp, start = 64.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(Ink.colors.bg.copy(alpha = 0.94f))
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        InkText(tr("This page looks a bit blurry", "Эта страница немного размыта"), size = 14, color = Ink.colors.text, maxLines = 2)
                        Spacer(Modifier.height(8.dp))
                        Row {
                            ScChip(tr("Retake", "Переснять"), selected = true, hpad = 14, height = 40) { retake() }
                            Spacer(Modifier.width(8.dp))
                            ScChip(tr("Close", "Закрыть"), hpad = 14, height = 40) {
                                pg.blurOff = true
                                updateSelection()
                            }
                        }
                    }
                }
                val um = undoMsg
                if (um != null) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 14.dp)
                            .scTap { undoDelete() }
                            .clip(RoundedCornerShape(50))
                            .background(Ink.colors.bg)
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        InkText(um + "   ·   " + tr("Tap to undo", "Нажми, чтобы отменить"), size = 14, weight = FontWeight.Bold, color = Ink.colors.primary)
                    }
                }
            }
        }
        val pager: @Composable () -> Unit = { 
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Page switcher: one connected pill with previous, the page count and next.
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Ink.colors.surface3),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(48.dp).scTap { go(-1) },
                        contentAlignment = Alignment.Center
                    ) { InkIcon(IconKind.BACK, Ink.colors.text, Modifier.size(22.dp)) }
                    Box(Modifier.width(64.dp), contentAlignment = Alignment.Center) {
                        InkText((idx + 1).toString() + " / " + total, size = 14, weight = FontWeight.Bold, color = Ink.colors.text)
                    }
                    Box(
                        Modifier.size(48.dp).scTap { go(1) },
                        contentAlignment = Alignment.Center
                    ) { InkIcon(IconKind.CHEVRON, Ink.colors.text, Modifier.size(22.dp)) }
                }
                Spacer(Modifier.width(16.dp))
                ScPill(
                    tr("Compare", "Сравнить"),
                    Modifier.pointerInput(Unit) {
                        detectTapGestures(onPress = {
                            showOriginal(true)
                            tryAwaitRelease()
                            showOriginal(false)
                        })
                    },
                    tone = Ink.colors.secondaryContainer,
                    height = 48
                )
            }
        }
        val filters: @Composable () -> Unit = { 
          if (adjOpen && pg != null && adjTick >= 0) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp)) {
                val names = listOf(tr("Brightness", "Яркость"), tr("Contrast", "Контраст"), tr("Sharpness", "Резкость"), tr("Shadow removal", "Удаление теней"))
                val lows = floatArrayOf(-100f, -100f, 0f, 0f)
                for (k in 0..3) {
                    val v = pg.adj[k]
                    InkSlider(names[k] + (if (v != 0) "  $v" else ""), v.toFloat(), lows[k], 100f, null) { nv ->
                        val iv = Math.round(nv)
                        if (iv != pg.adj[k]) {
                            pg.adj[k] = iv
                            adjTick++
                            ui.removeCallbacks(adjRun)
                            ui.postDelayed(adjRun, 300)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScChoice(tr("Reset", "Сбросить"), false) {
                        for (k in 0..3) pg.adj[k] = 0
                        adjTick++
                        render(false)
                    }
                    ScChoice(tr("Same for all pages", "Для всех страниц"), false) {
                        for (o in pages) o.adj = pg.adj.copyOf()
                        adjTick++
                        toast(tr("Applied to all pages", "Применено ко всем страницам"))
                    }
                    ScChoice(tr("Done", "Готово"), false) { adjOpen = false }
                }
            }
          } else
            LazyRow(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(fn.size) { i ->
                    val on = pg != null && pg.filter == i && rv >= 0
                    ScChoice(fn[i], on) { pickFilter(i) }
                }
            }
        }
        val toolRow: @Composable () -> Unit = { 
            LazyRow(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tools.size) { i ->
                    val t = tools[i]
                    if (t == null) {
                        Box(Modifier.padding(vertical = 14.dp).width(2.dp).height(44.dp).clip(RoundedCornerShape(1.dp)).background(Ink.colors.outline.copy(alpha = 0.5f)))
                    } else {
                        ScAction(t.first, t.second) { t.third() }
                    }
                }
            }
        }
        val saveBtn: @Composable () -> Unit = { 
            Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)) {
                InkButton(tr("Save scan", "Сохранить скан"), { save() }, Modifier.fillMaxWidth().height(64.dp))
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val panelW = minOf(360.dp, this.maxWidth * 0.46f)
            if (this.maxWidth > this.maxHeight) {
                // Landscape: the page on the left, all controls in a scrolling panel on the right.
                Row(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        header()
                        preview(Modifier.weight(1f))
                        Spacer(Modifier.height(8.dp))
                    }
                    Column(
                        Modifier.width(panelW).fillMaxHeight().verticalScroll(rememberScrollState())
                    ) {
                        pager()
                        filters()
                        toolRow()
                        saveBtn()
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    header()
                    preview(Modifier.weight(1f))
                    pager()
                    filters()
                    toolRow()
                    saveBtn()
                }
            }
        }
    }

    @Composable
    private fun CropLayer() {
        val accent = Ink.colors.primary.toArgb()
        val scrim = Ink.colors.bg.copy(alpha = 0.62f).toArgb()
        Column(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp, bottom = 10.dp),
                contentAlignment = Alignment.Center
            ) { InkText(tr("Drag the corners", "Перетащи углы"), size = 22, weight = FontWeight.Bold, color = Ink.colors.text) }
            AndroidView(
                factory = { ctx -> CropView(ctx).also { cropView = it } },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                update = { v ->
                    v.accent = accent
                    v.scrim = scrim
                    val nb = cropBmp
                    if (v.bmp !== nb) v.bmp = nb
                    val cc = cropCorners
                    if (v.tag !== cc) {
                        v.tag = cc
                        v.corners = cc.copyOf()
                    }
                },
                onRelease = { cropView = null }
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, top = 10.dp, end = 12.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScChip(tr("Cancel", "Отмена"), Modifier.weight(1f), hpad = 6, height = 56) { closeCrop() }
                ScChip(tr("All", "Всё"), Modifier.weight(1f), hpad = 6, height = 56) { cropAll() }
                ScChip(tr("Auto", "Авто"), Modifier.weight(1f), hpad = 6, height = 56) { cropAuto() }
                InkButton(tr("Apply", "Готово"), { applyCrop() }, Modifier.weight(1.2f))
            }
        }
    }

    // ---------- dialogs ----------

    @Composable
    private fun Dialogs() {
        val shown = dlg
        when (shown) {
            is ScanDlg.MarksLoss -> MarksLossDlg(shown.then)
            ScanDlg.Rename -> RenameDlg()
            ScanDlg.DelLast -> DelLastDlg()
            ScanDlg.SignMenu -> SignMenuDlg()
            ScanDlg.SignPick -> SignPickDlg()
            ScanDlg.SignNew -> SignNewDlg()
            ScanDlg.Ocr -> OcrDlg()
            ScanDlg.Saved -> SavedDlg()
            ScanDlg.Leave -> LeaveDlg()
            null -> {
            }
        }
        val ds = delSig
        if (ds != null) {
            ScDialog(
                title = tr("Delete this signature?", "Удалить эту подпись?"),
                onDismiss = { delSig = null },
                confirm = {
                    ScTextBtn(tr("Delete", "Удалить"), {
                        SigKit.remove(ds)
                        delSig = null
                        if (SigKit.list(this@ScanEditActivity).isEmpty()) dlg = ScanDlg.SignNew
                        rev++
                    })
                },
                dismiss = { ScTextBtn(tr("Keep", "Оставить"), { delSig = null }) }
            ) {
                InkText(tr("It will be removed from your saved signatures. This cannot be undone.", "Она будет удалена из сохранённых подписей. Это нельзя отменить."), size = 15, color = Ink.colors.text)
            }
        }
        val bm = busyMsg
        if (bm != null) BusyDlg(bm)
    }

    @Composable
    private fun BusyDlg(msg: String) {
        val beamBg = Ink.colors.bg.toArgb()
        val beam = Ink.colors.primary.toArgb()
        val body: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                AndroidView(
                    factory = { ctx -> ScanBeamView(ctx) },
                    modifier = Modifier.size(150.dp, 190.dp),
                    update = { v ->
                        v.bgColor = beamBg
                        v.beamColor = beam
                    }
                )
                Spacer(Modifier.height(14.dp))
                InkText(msg, size = 15, color = Ink.colors.text)
            }
        }
        val cancel = cancelAction
        if (cancel != null) {
            ScDialog(
                onDismiss = {},
                cancelable = false,
                dismiss = { ScTextBtn(tr("Cancel", "Отмена"), cancel) },
                content = body
            )
        } else {
            ScDialog(onDismiss = {}, cancelable = false, content = body)
        }
    }

    @Composable
    private fun RenameDlg() {
        var text by remember { mutableStateOf(scanName) }
        ScDialog(
            title = tr("Name of the scan", "Название скана"),
            onDismiss = { dlg = null },
            confirm = {
                ScTextBtn("OK", {
                    val n = text.trim().replace("\n", " ")
                    if (n.isNotEmpty()) scanName = n
                    dlg = null
                })
            },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null }) }
        ) {
            ScField(text, { text = it }, tr("Name of the scan", "Название скана"), Modifier.fillMaxWidth(), autoFocus = true)
        }
    }

    @Composable
    private fun DelLastDlg() {
        ScDialog(
            onDismiss = { dlg = null },
            confirm = {
                ScTextBtn(tr("Delete", "Удалить"), {
                    dlg = null
                    ScanSession.pages.clear()
                    finish()
                })
            },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null }) }
        ) {
            InkText(tr("This is the last page. Delete it and close the scan?", "Это последняя страница. Удалить её и закрыть скан?"), size = 15, color = Ink.colors.text)
        }
    }

    @Composable
    private fun SignMenuDlg() {
        ScDialog(
            onDismiss = { dlg = null },
            dismiss = { ScTextBtn(tr("Close", "Закрыть"), { dlg = null }) }
        ) {
            Column {
                ScRow(tr("Add another signature", "Добавить ещё подпись")) { chooseSig() }
                ScRow(tr("Remove signatures", "Убрать подписи"), danger = true) {
                    page().sigs.clear()
                    dlg = null
                    render(false)
                }
            }
        }
    }

    @Composable
    private fun SignPickDlg() {
        val files = remember(rev) { SigKit.list(this@ScanEditActivity) }
        ScDialog(
            title = tr("Choose a signature", "Выбери подпись"),
            onDismiss = { dlg = null },
            dismiss = { ScTextBtn(tr("Close", "Закрыть"), { dlg = null }) }
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ScChip(tr("+ New signature", "+ Новая подпись"), Modifier.fillMaxWidth(), tone = Ink.colors.bg) { dlg = ScanDlg.SignNew }
                for (f in files) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .weight(1f)
                                .height(64.dp)
                                .scTap {
                                    dlg = null
                                    startPlace(f)
                                }
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFFAF8F0))
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val bm = SigKit.bitmap(f)
                            if (bm != null) Image(bm.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        }
                        Box(
                            Modifier
                                .size(44.dp)
                                .scTap { delSig = f },
                            contentAlignment = Alignment.Center
                        ) { InkIcon(IconKind.CLOSE, Ink.colors.subtle, Modifier.size(22.dp)) }
                    }
                }
            }
        }
    }

    @Composable
    private fun SignNewDlg() {
        val padRef = remember { arrayOfNulls<SignaturePad>(1) }
        ScDialog(
            title = tr("New signature", "Новая подпись"),
            onDismiss = { dlg = null },
            confirm = { ScTextBtn(tr("Save", "Сохранить"), { saveNewSig(padRef[0]) }) },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null }) }
        ) {
            Column {
                InkText(tr("Sign with your finger inside the box.", "Распишись пальцем внутри рамки."), size = 13, color = Ink.colors.subtle)
                Spacer(Modifier.height(8.dp))
                AndroidView(
                    factory = { ctx -> SignaturePad(ctx).also { padRef[0] = it } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                )
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScChip(tr("Blue", "Синий"), Modifier.weight(1f), tone = Ink.colors.bg) { padRef[0]?.ink = android.graphics.Color.rgb(20, 40, 130) }
                    ScChip(tr("Black", "Чёрный"), Modifier.weight(1f), tone = Ink.colors.bg) { padRef[0]?.ink = android.graphics.Color.rgb(20, 20, 24) }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScChip(tr("Undo", "Отмена"), Modifier.weight(1f), tone = Ink.colors.bg) { padRef[0]?.undo() }
                    ScChip(tr("Clear", "Стереть"), Modifier.weight(1f), tone = Ink.colors.bg) { padRef[0]?.clear() }
                }
            }
        }
    }

    @Composable
    private fun OcrDlg() {
        ScDialog(
            title = tr("Text from the page", "Текст со страницы"),
            onDismiss = { dlg = null },
            confirm = {
                Row {
                    ScTextBtn(tr("Share", "Поделиться"), { shareOcr() })
                    ScTextBtn(tr("Copy", "Копировать"), { copyOcr() })
                }
            },
            dismiss = { ScTextBtn(tr("Close", "Закрыть"), { dlg = null }) }
        ) {
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ScChip("English", Modifier.weight(1f), selected = ocrLang == "eng", tone = Ink.colors.bg, hpad = 6) { runOcr("eng") }
                    ScChip("Русский", Modifier.weight(1f), selected = ocrLang == "rus", tone = Ink.colors.bg, hpad = 6) { runOcr("rus") }
                    ScChip(tr("Table", "Таблица"), Modifier.weight(1f), selected = ocrBlock, tone = Ink.colors.bg, hpad = 6) {
                        ocrBlock = !ocrBlock
                        runOcr(ocrLang)
                    }
                }
                val extra = ModelPacks.extras(filesDir)
                if (extra.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (p in extra) ScChip(tr(p.en, p.ru), selected = ocrLang == p.lang, tone = Ink.colors.bg, hpad = 10) { runOcr(p.lang) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Column(
                    Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    SelectionContainer {
                        InkText(ocrNote() + ocrText, size = 14, color = Ink.colors.text)
                    }
                }
            }
        }
    }

    private fun savedUri(): Uri? {
        val id = savedId ?: return null
        return Uri.parse("content://com.inkwave.app.scans/" + id + "/scan.pdf")
    }

    private fun openSaved() {
        val u = savedUri() ?: return
        try {
            PdfViewActivity.open(this, u)
        } catch (e: Exception) {
            toast(tr("Could not open the PDF", "Не удалось открыть PDF"))
        }
    }

    private fun shareSaved() {
        val u = savedUri() ?: return
        try {
            val i = Intent(Intent.ACTION_SEND)
            i.type = "application/pdf"
            i.putExtra(Intent.EXTRA_STREAM, u)
            i.clipData = ClipData.newRawUri("", u)
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(i, tr("Share PDF", "Поделиться PDF")))
        } catch (e: Exception) {
            toast(tr("Could not share", "Не получилось поделиться"))
        }
    }

    private fun printSaved() {
        val u = savedUri() ?: return
        try {
            InkWavePrinter.printPdf(this, u, scanName)
        } catch (e: Exception) {
            toast(tr("Could not start printing", "Не удалось запустить печать"))
        }
    }

    @Composable
    private fun MarksLossDlg(then: () -> Unit) {
        ScDialog(
            title = tr("Remove signature and marks?", "Убрать подпись и пометки?"),
            onDismiss = { dlg = null },
            confirm = { ScTextBtn(tr("Remove and continue", "Убрать и продолжить"), { dlg = null; then() }) },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { dlg = null }) }
        ) {
            InkText(tr("Changing this page will remove " + marksText() + ". You can undo it right after. Sign and mark last to avoid doing it twice.", "Если изменить эту страницу, будут убраны " + marksText() + ". Сразу после этого можно отменить. Подписывай и рисуй в конце, чтобы не делать дважды."), size = 15, color = Ink.colors.text)
        }
    }

    @Composable
    private fun LeaveDlg() {
        ScDialog(
            title = tr("Leave without saving?", "Выйти без сохранения?"),
            onDismiss = { dlg = null },
            confirm = {
                ScTextBtn(tr("Leave", "Выйти"), {
                    dlg = null
                    ScanSession.reset()
                    finish()
                })
            },
            dismiss = { ScTextBtn(tr("Stay", "Остаться"), { dlg = null }) }
        ) {
            InkText(tr("This scan has not been saved yet. If you leave now, it will be lost.", "Этот скан ещё не сохранён. Если выйти сейчас, он будет потерян."), size = 15, color = Ink.colors.text)
        }
    }

    @Composable
    private fun SavedDlg() {
        ScDialog(
            title = tr("Your scan is saved", "Скан сохранён"),
            onDismiss = {},
            cancelable = false,
            dismiss = {
                ScTextBtn(tr("Done", "Готово"), {
                    dlg = null
                    ScanSession.reset()
                    finish()
                })
            }
        ) {
            Column {
                ScRow(tr("Open", "Открыть")) { openSaved() }
                ScRow(tr("Share", "Поделиться")) { shareSaved() }
                ScRow(tr("Print", "Печать")) { printSaved() }
                ScRow(tr("My scans", "Мои сканы")) {
                    dlg = null
                    ScanSession.reset()
                    startActivity(Intent(this@ScanEditActivity, LibraryActivity::class.java))
                    finish()
                }
            }
        }
    }

    // ---------- page logic (same as before) ----------

    private fun updateCounter() {
        rev++
    }

    private fun updateSelection() {
        rev++
    }

    private fun go(dir: Int) {
        val n = idx + dir
        if (n < 0 || n >= ScanSession.pages.size) return
        idx = n
        updateCounter()
        render(true)
    }

    private fun pickFilter(i: Int) {
        page().filter = i
        page().smart = true
        updateSelection()
        render(false)
    }

    private fun marksText(): String {
        val p = page()
        val sg = p.sigs.size
        val mk = p.marks.size
        return if (sg > 0 && mk > 0) tr("$sg signature(s) and $mk mark(s)", "подписи: $sg, пометки: $mk") else if (sg > 0) tr("$sg signature(s)", "подписи: $sg") else tr("$mk mark(s)", "пометки: $mk")
    }

    private fun hasMarks(): Boolean = page().sigs.isNotEmpty() || page().marks.isNotEmpty()

    private fun rotate(deg: Int) {
        if (hasMarks()) {
            dlg = ScanDlg.MarksLoss { doRotate(deg) }
            return
        }
        doRotate(deg)
    }

    private fun doRotate(deg: Int) {
        val p = page()
        val lost = hasMarks()
        if (lost) rememberEdit(tr("Page rotated, signature and marks removed", "Страница повёрнута, подпись и пометки убраны"))
        p.rot = ((p.rot + deg) % 360 + 360) % 360
        clearSigs()
        render(true)
    }

    private fun render(withThumbs: Boolean) {
        val my = ++token
        val pg = page()
        val snap = pg.snap()
        val needSmart = SmartScan.enabled(this) && !pg.smart && pg.filter == 0
        val needBlur = SmartScan.enabled(this) && pg.blur == 0
        exec.execute {
            var smartF = 0
            if (needSmart) {
                val sb = ScanImg.process(snap, 400, false)
                if (sb != null) smartF = SmartScan.pickFilter(sb, if (snap.corners == null) 0.15f else 0f)
                if (smartF > 0) snap.filter = smartF
            }
            var blurry = 0
            if (needBlur) {
                val rb = ScanImg.decode(snap.raw, 1000)
                if (rb != null) blurry = if (BlurCheck.isBlurry(rb)) 2 else 1
            }
            val bmp = ScanImg.process(snap, 1500, true)
            ui.post {
                if (blurry != 0 && pg.blur == 0) pg.blur = blurry
                if (my == token) {
                    if (needSmart) {
                        pg.smart = true
                        if (smartF > 0 && pg.filter == 0) pg.filter = smartF
                    }
                    if (bmp != null) {
                        lastBmp = bmp
                        if (!pressing) shownBmp = bmp
                    }
                    updateSelection()
                }
            }
        }
    }

    private fun showOriginal(on: Boolean) {
        pressing = on
        if (on) {
            val pg = page()
            val snap = ScanPage(pg.raw, null, 0, pg.rot)
            exec.execute {
                val b = ScanImg.process(snap, 1500, false)
                ui.post {
                    if (pressing && b != null) shownBmp = b
                }
            }
        } else {
            val b = lastBmp
            if (b != null) shownBmp = b
        }
    }

    private fun deletePage() {
        if (ScanSession.pages.size <= 1) {
            dlg = ScanDlg.DelLast
            return
        }
        editUndo = null
        lastDeleted = ScanSession.pages.removeAt(idx)
        lastDelIdx = idx
        if (idx >= ScanSession.pages.size) idx = ScanSession.pages.size - 1
        updateCounter()
        render(true)
        showUndo(tr("Page deleted", "Страница удалена"))
    }

    private fun showUndo(msg: String) {
        undoMsg = msg
        val old = hideUndo
        if (old != null) ui.removeCallbacks(old)
        val r = Runnable { undoMsg = null }
        hideUndo = r
        ui.postDelayed(r, 6000L)
    }

    private fun hideUndoBanner() {
        val old = hideUndo
        if (old != null) ui.removeCallbacks(old)
        undoMsg = null
    }

    // Undo for rotate and crop: the page keeps its picture, so putting back the old settings, signatures and marks is enough.
    private var editUndo: (() -> Unit)? = null

    private fun rememberEdit(msg: String) {
        val pg = page()
        val oldRot = pg.rot
        val oldCorners = pg.corners?.copyOf()
        val oldAuto = pg.auto
        val oldSigs = ArrayList(pg.sigs)
        val oldMarks = ArrayList(pg.marks)
        editUndo = {
            pg.rot = oldRot
            pg.corners = oldCorners
            pg.auto = oldAuto
            pg.sigs.clear(); pg.sigs.addAll(oldSigs)
            pg.marks.clear(); pg.marks.addAll(oldMarks)
            val at = ScanSession.pages.indexOf(pg)
            if (at >= 0) idx = at
            updateCounter()
            render(true)
        }
        lastDeleted = null
        showUndo(msg)
    }

    private fun undoDelete() {
        val eu = editUndo
        if (eu != null && lastDeleted == null) {
            editUndo = null
            hideUndoBanner()
            eu()
            return
        }
        editUndo = null
        val pg = lastDeleted ?: return
        lastDeleted = null
        hideUndoBanner()
        val at = if (lastDelIdx > ScanSession.pages.size) ScanSession.pages.size else lastDelIdx
        ScanSession.pages.add(at, pg)
        idx = at
        updateCounter()
        render(true)
    }

    private fun duplicatePage() {
        val cp = page().duplicate()
        ScanSession.pages.add(idx + 1, cp)
        idx += 1
        updateCounter()
        render(true)
        toast(tr("Page copied", "Страница скопирована"))
    }

    private fun movePage(dir: Int) {
        val to = idx + dir
        if (to < 0 || to >= ScanSession.pages.size) return
        java.util.Collections.swap(ScanSession.pages, idx, to)
        idx = to
        updateCounter()
        render(true)
    }

    private fun readText() {
        val sn = page().snap()
        sn.sigs.clear()
        sn.marks.clear()
        busyMsg = tr("Preparing the page...", "Готовлю страницу...")
        exec.execute {
            val bmp = ScanImg.ocrBitmap(sn)
            runOnUiThread {
                busyMsg = null
                if (bmp == null) {
                    toast(tr("Could not prepare the page", "Не получилось подготовить страницу"))
                } else {
                    ocrSrc = bmp
                    runOcr("eng")
                }
            }
        }
    }

    private fun ocrNote(): String = tr("Check the text before you use it. Sharp, flat, well lit photos read best.", "Проверь текст перед использованием. Лучше всего читаются чёткие, ровные и хорошо освещённые фото.") + "\n\n"

    private fun runOcr(lang: String) {
        val src = ocrSrc ?: return
        busyMsg = tr("Reading the text...", "Читаю текст...")
        ocrJob?.cancel() // two taps in a row: the first reading is dropped, so it cannot overwrite the second
        val j = JobCancel()
        ocrJob = j
        cancelAction = { cancelOcr() }
        val block = ocrBlock
        exec.execute {
            val txt = try {
                OcrKit.readText(this, src, lang, block)
            } catch (e: Throwable) { Diag.handle(e);
                ""
            }
            runOnUiThread {
                if (j.cancelled) return@runOnUiThread
                ocrJob = null
                cancelAction = null
                busyMsg = null
                if (txt.isBlank()) {
                    toast(tr("No text found. Try a sharper photo", "Текст не найден. Попробуй более чёткое фото"))
                } else {
                    ocrLang = lang
                    ocrText = txt
                    InkNotify.event(this, "ocr", tr("Text recognized", "Текст распознан"), tr("OCR finished. Check the text before you use it.", "Распознавание завершено. Проверьте текст перед использованием."))
                    dlg = ScanDlg.Ocr
                }
            }
        }
    }

    private fun copyOcr() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("InkWave", ocrText))
        toast(tr("Copied", "Скопировано"))
    }

    private fun shareOcr() {
        val i = Intent(Intent.ACTION_SEND)
        i.type = "text/plain"
        i.putExtra(Intent.EXTRA_TEXT, ocrText)
        startActivity(Intent.createChooser(i, tr("Share text", "Поделиться текстом")))
    }

    private fun openMarkup() {
        val pg = page()
        val sn = pg.snap()
        sn.marks.clear()
        busyMsg = tr("Preparing the page...", "Готовлю страницу...")
        exec.execute {
            var ok = false
            try {
                val bmp = ScanImg.process(sn, 1500, true)
                if (bmp != null) {
                    FileOutputStream(File(cacheDir, "markup_page.jpg")).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                    ok = true
                }
            } catch (e: Throwable) { Diag.handle(e);
                ok = false
            }
            runOnUiThread {
                busyMsg = null
                if (!ok) {
                    toast(tr("Could not prepare the page", "Не получилось подготовить страницу"))
                } else {
                    MarkKit.initial = ArrayList(pg.marks)
                    MarkKit.result = null
                    val mi = Intent(this, MarkupActivity::class.java)
                    mi.putExtra("page", File(cacheDir, "markup_page.jpg").absolutePath)
                    startActivityForResult(mi, 71)
                }
            }
        }
    }

    private fun retake() {
        val i = Intent(this, CameraActivity::class.java)
        i.putExtra("replace", idx)
        i.putExtra("fromEdit", true)
        i.putExtra("mode", 0)
        startActivityForResult(i, 41)
    }

    private fun addPage() {
        val i = Intent(this, CameraActivity::class.java)
        i.putExtra("fromEdit", true)
        i.putExtra("mode", 1)
        startActivityForResult(i, 42)
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (ScanSession.pages.isEmpty()) {
            toast(tr("No pages left", "Страниц не осталось"))
            finish()
            return
        }
        if (idx > ScanSession.pages.size - 1) { idx = ScanSession.pages.size - 1; updateCounter(); render(true) }
        if (res != RESULT_OK) return
        if (req == 61) {
            val sf = pendingSig
            if (sf != null && data != null) {
                page().sigs.add(SigPlace(sf, data.getFloatExtra("cx", 0.5f), data.getFloatExtra("cy", 0.75f), data.getFloatExtra("w", 0.35f), data.getFloatExtra("rot", 0f)))
                render(false)
            }
            return
        }
        if (req == 71) {
            val got = MarkKit.result
            if (got != null) {
                page().marks.clear()
                page().marks.addAll(got)
                MarkKit.result = null
                render(false)
            }
            return
        }
        if (req == 42) idx = ScanSession.pages.size - 1
        if (req == 41 || req == 42) {
            updateCounter()
            render(true)
        }
    }

    private var cropSession = 0

    private fun openCrop() {
        val pg = page()
        val session = ++cropSession
        cropBmp = null
        cropCorners = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)
        showCrop = true
        exec.execute {
            val b = ScanImg.decode(pg.raw, 1400)
            val c = pg.corners
            val cc = c?.copyOf() ?: floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)
            ui.post {
                // a decode that belongs to a closed crop, or to another page, is thrown away
                if (session != cropSession || !showCrop) { b?.recycle(); return@post }
                cropCorners = cc
                cropBmp = b
            }
        }
    }

    private fun closeCrop() {
        cropSession++
        showCrop = false
    }

    private fun cropAuto() {
        val b = cropBmp ?: return
        val r = try {
            val px = IntArray(b.width * b.height)
            b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
            PageFinder.find(this, px, b.width, b.height)
        } catch (e: Throwable) { Diag.handle(e);
            null
        }
        if (r == null) toast(tr("Could not find the page edges", "Не удалось найти края страницы")) else cropCorners = r.corners
    }

    private fun cropAll() {
        cropCorners = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)
    }

    private fun applyCrop() {
        val cv = cropView ?: return
        val corners = cv.corners.copyOf()
        if (hasMarks()) {
            dlg = ScanDlg.MarksLoss { doApplyCrop(corners) }
            return
        }
        doApplyCrop(corners)
    }

    private fun doApplyCrop(corners: FloatArray) {
        val p = page()
        val lost = hasMarks()
        if (lost) rememberEdit(tr("Page cropped, signature and marks removed", "Страница обрезана, подпись и пометки убраны"))
        p.corners = corners
        p.auto = true
        clearSigs()
        closeCrop()
        render(true)
    }

    private fun clearSigs() {
        val p = page()
        if (p.sigs.isNotEmpty() || p.marks.isNotEmpty()) {
            p.sigs.clear()
            p.marks.clear()
        }
    }

    private fun signMenu() {
        val p = page()
        if (p.sigs.isEmpty()) {
            chooseSig()
            return
        }
        dlg = ScanDlg.SignMenu
    }

    private fun chooseSig() {
        dlg = if (SigKit.list(this).isEmpty()) ScanDlg.SignNew else ScanDlg.SignPick
    }

    private fun saveNewSig(pad: SignaturePad?) {
        val b = pad?.toBitmap()
        if (b == null) {
            toast(tr("Please sign first", "Сначала распишись"))
            return
        }
        try {
            val f = File(SigKit.dir(this), "sig_" + System.currentTimeMillis() + ".png")
            FileOutputStream(f).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            dlg = null
            startPlace(f)
        } catch (e: Exception) {
            toast(tr("Could not save", "Не получилось сохранить"))
        }
    }

    private fun startPlace(f: File) {
        pendingSig = f
        busyMsg = tr("Preparing...", "Готовлю...")
        val pg = page()
        val snap = ScanPage(pg.raw, pg.corners?.copyOf(), pg.filter, pg.rot)
        exec.execute {
            var ok = false
            try {
                val b = ScanImg.process(snap, 1400, true)
                if (b != null) {
                    FileOutputStream(File(cacheDir, "sign_page.jpg")).use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                    ok = true
                }
            } catch (e: Throwable) { Diag.handle(e);
                ok = false
            }
            runOnUiThread {
                busyMsg = null
                if (!ok) {
                    toast(tr("Could not prepare the page", "Не получилось подготовить страницу"))
                } else {
                    val i = Intent(this, SignPlaceActivity::class.java)
                    i.putExtra("page", File(cacheDir, "sign_page.jpg").absolutePath)
                    i.putExtra("sig", f.absolutePath)
                    startActivityForResult(i, 61)
                }
            }
        }
    }

    private fun save() {
        if (ScanSession.idMode && ScanSession.pages.size > 2) {
            toast(tr("ID card mode keeps two sides only. Remove the extra pages, or switch to a normal scan.", "В режиме удостоверения бывает две стороны. Удалите лишние страницы или выберите обычный скан."))
            return
        }
        busyMsg = tr("Saving your scan...", "Сохраняю скан...")
        val snap = ScanSession.pages.map { it.snap() }
        val id = "s" + System.currentTimeMillis()
        val name = scanName
        val idm = ScanSession.idMode
        exec.execute {
            var ok = true
            var failedPage = 0
            try {
                val dir = File(ScanImg.scansDir(this), id)
                dir.mkdirs()
                val outs = ArrayList<Bitmap>()
                val side = if (snap.size <= 6) 3000 else if (snap.size <= 15) 2500 else 2000
                var written = 0
                var pageCountOut = 0
                for ((pi, p) in snap.withIndex()) {
                    var b: Bitmap? = try {
                        ScanImg.process(p, side, true)
                    } catch (e: Throwable) { Diag.handle(e);
                        null
                    }
                    if (b == null && side > 2000) b = try { ScanImg.process(p, 2000, true) } catch (e: Throwable) { Diag.handle(e); null }
                    if (b == null) {
                        failedPage = pi + 1
                        break
                    }
                    if (idm) {
                        outs.add(b)
                    } else {
                        // One page at a time: write it to disk and free the memory before the next page.
                        FileOutputStream(File(dir, "p" + written + ".jpg")).use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                        if (written == 0) {
                            val th = ScanImg.limit(b, 260)
                            FileOutputStream(File(dir, "thumb.jpg")).use { th.compress(Bitmap.CompressFormat.JPEG, 80, it) }
                        }
                        written++
                        b.recycle()
                    }
                }
                if (failedPage > 0) throw Exception("page " + failedPage)
                if (idm) {
                    if (outs.isEmpty()) throw Exception("no pages")
                    val idb = ScanImg.composeId(outs)
                    FileOutputStream(File(dir, "p0.jpg")).use { idb.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                    val th = ScanImg.limit(idb, 260)
                    FileOutputStream(File(dir, "thumb.jpg")).use { th.compress(Bitmap.CompressFormat.JPEG, 80, it) }
                    written = 1
                }
                if (written == 0) throw Exception("no pages")
                pageCountOut = written
                val jpgs = (0 until written).map { File(dir, "p" + it + ".jpg") }
                if (!PdfFromJpegs.make(this, jpgs, File(dir, "scan.pdf"))) {
                    // Fallback: the older way, one picture decoded at a time is not possible here, so decode all.
                    val bl = jpgs.mapNotNull { SafeBitmap.decode(it.absolutePath, 3000) }
                    if (bl.size != jpgs.size || !ScanImg.makePdf(bl, File(dir, "scan.pdf"))) throw Exception("pdf")
                }
                File(dir, "meta.txt").writeText(name + "\n" + System.currentTimeMillis() + "\n" + pageCountOut + "\n")
                if (name == scanNameAuto && SmartScan.enabled(this)) {
                    val first = snap[0].snap()
                    first.sigs.clear()
                    first.marks.clear()
                    val act = this
                    val tagOn = SmartScan.tagEnabled(this)
                    val libF = File(filesDir, "library.txt")
                    SmartScan.renameLater(dir, name, if (tagOn) { tg ->
                        synchronized(LibraryStore) {
                            val st = LibraryStore.read(libF)
                            val ct = LibTags.clean(tg)
                            if (ct.isNotEmpty()) {
                                st.tags.getOrPut(id) { LinkedHashSet() }.add(ct)
                                LibraryStore.write(libF, st)
                            }
                        }
                    } else null, SmartScan.onlineEnabled(this)) { SmartScan.readTitleText(act, first) }
                }
            } catch (e: Throwable) { Diag.handle(e);
                ok = false
                try { File(ScanImg.scansDir(this), id).deleteRecursively() } catch (x: Throwable) { Diag.handle(x); }
            }
            runOnUiThread {
                busyMsg = null
                if (!ok) {
                    if (failedPage > 0) {
                        toast(tr("Page " + failedPage + " could not be processed, so nothing was saved. Your pages are still here.", "Страницу " + failedPage + " не удалось обработать, поэтому ничего не сохранено. Ваши страницы на месте."))
                    } else {
                        toast(tr("Could not save the scan. Your pages are still here.", "Не получилось сохранить скан. Ваши страницы на месте."))
                    }
                } else {
                    InkNotify.event(this, "scan", tr("Scan saved", "Скан сохранён"), tr("Your scan is ready in My scans.", "Ваш скан готов в разделе «Мои сканы»."))
                    savedId = id
                    ScanDraft.clear(this)
                    dlg = ScanDlg.Saved
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Keep the unfinished scan in case Android closes the app. Leaving on purpose or saving clears it.
        if (isFinishing || savedId != null) ScanDraft.clear(this) else {
            ScanSession.draftIdx = idx
            ScanSession.draftName = if (scanName != scanNameAuto) scanName else ""
            ScanDraft.save(this)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        exec.shutdown()
    }
}
