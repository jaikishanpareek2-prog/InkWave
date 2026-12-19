package com.inkwave.app

import android.app.Activity
import androidx.activity.ComponentActivity
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.text.Editable
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import android.text.TextPaint
import android.text.TextUtils
import android.text.TextWatcher
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import android.widget.Toast
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

val INDIGO = Color.rgb(20, 18, 58)
val CORAL = Color.rgb(255, 107, 87)
val SAFFRON = Color.rgb(255, 182, 39)
val AQUA = Color.rgb(46, 230, 197)
val ORCHID = Color.rgb(199, 125, 255)
val SKY = Color.rgb(92, 168, 255)

fun tr(en: String, ru: String): String = if (Locale.getDefault().language == "ru") ru else en

class Tool(
    val id: Int,
    val en: String,
    val ru: String,
    val dEn: String,
    val dRu: String,
    val c1: Int,
    val c2: Int,
    val ready: Boolean
)

val TOOLS = listOf(
    Tool(0, "Merge", "Объединить", "Join PDFs into one", "Склей PDF в один", CORAL, SAFFRON, true),
    Tool(1, "Split", "Разделить", "Keep chosen pages", "Оставь нужные страницы", AQUA, SKY, true),
    Tool(2, "Rotate", "Повернуть", "Turn pages around", "Поверни страницы", ORCHID, SKY, true),
    Tool(3, "Reorder", "Порядок", "Move or delete pages", "Двигай и удаляй", SAFFRON, CORAL, true),
    Tool(4, "Photos to PDF", "Фото в PDF", "Photos to pages", "Фото в страницы", SKY, AQUA, true),
    Tool(5, "PDF to images", "PDF в фото", "Pages to pictures", "Страницы в картинки", CORAL, ORCHID, true),
    Tool(6, "Compress", "Сжать", "Make files smaller", "Уменьши размер файла", AQUA, SAFFRON, true),
    Tool(7, "Watermark", "Водяной знак", "Stamp your mark", "Поставь свой знак", ORCHID, CORAL, true),
    Tool(8, "Page numbers", "Номера страниц", "Number every page", "Пронумеруй страницы", SKY, ORCHID, true),
    Tool(9, "Protect", "Защитить", "Add a password", "Закрой паролем", SAFFRON, ORCHID, true),
    Tool(10, "Unlock", "Разблокировать", "Remove a password", "Сними пароль", AQUA, CORAL, true),
    Tool(11, "Sign", "Подписать", "Add your signature", "Добавь подпись", CORAL, SKY, true),
    Tool(12, "Markup", "Пометки", "Draw, type, highlight", "Рисуй и пиши", AQUA, ORCHID, true),
    Tool(13, "Print PDF", "Печать PDF", "Print a PDF document", "Распечатать PDF документ", SKY, AQUA, true),
    Tool(14, "Word & Excel", "Word и Excel", "Open files, save as PDF", "Открой файлы, сохрани в PDF", AQUA, SAFFRON, true),
    Tool(15, "Delete pages", "Удалить страницы", "Remove pages you choose yourself", "Удали страницы, которые выберешь сам", CORAL, ORCHID, true),
    Tool(16, "Edit PDF", "Править PDF", "Change text, add text and photos", "Меняй текст, добавляй текст и фото", AQUA, CORAL, true),
    Tool(17, "Crop pages", "Обрезать страницы", "Cut the edges of pages", "Обрежь края страниц", SKY, SAFFRON, true),
    Tool(18, "Multi page layout", "Несколько на листе", "Many pages on one sheet", "Много страниц на одном листе", ORCHID, AQUA, true),
    Tool(19, "Smart Erase", "Умное стирание", "Remove things from a photo", "Убери лишнее с фото", CORAL, SAFFRON, true),
    Tool(20, "ID photo", "Фото на документы", "Passport size, plain background", "Размер паспорта, ровный фон", SKY, CORAL, true),
    Tool(21, "Scan codes", "Сканер кодов", "QR codes and barcodes", "QR коды и штрихкоды", AQUA, ORCHID, true),
    Tool(22, "Fill form", "Заполнить форму", "Type into PDF forms", "Заполни форму в PDF", SAFFRON, SKY, true),
    Tool(23, "PDF details", "Свойства PDF", "Title, author, hidden info", "Название, автор, скрытые данные", ORCHID, AQUA, true),
    Tool(24, "Nextcloud and WebDAV", "Nextcloud и WebDAV", "Open and save PDFs in your own cloud", "Открывай и сохраняй PDF в своём облаке", SKY, AQUA, true),
    Tool(25, "Receipts and cards", "Чеки и визитки", "Read a photo into fields", "Фото в поля", SKY, ORCHID, true),
    Tool(26, "Batch queue", "Очередь файлов", "One action on many PDFs", "Одно действие для многих PDF", AQUA, SKY, true),
    Tool(27, "Recovery center", "Центр восстановления", "Bring back drafts and trash", "Вернуть черновики и корзину", ORCHID, AQUA, true),
    Tool(28, "Scan languages", "Языки сканирования", "More languages and best reading quality", "Больше языков и лучшее качество чтения", SKY, ORCHID, true),
    Tool(29, "Safe redaction", "Безопасное закрашивание", "Black out private details for good", "Закрась личные данные навсегда", CORAL, ORCHID, true),
    Tool(30, "Translate document", "Перевод документа", "PDF, scan or photo into another language", "PDF, скан или фото на другой язык", AQUA, SAFFRON, true),
    Tool(31, "Compare PDFs", "Сравнение PDF", "See what changed between two versions", "Что изменилось между двумя версиями", SKY, CORAL, true),
    Tool(32, "Header and footer", "Колонтитулы", "Text at the top and bottom of pages", "Текст сверху и снизу страниц", ORCHID, SAFFRON, true),
    Tool(33, "Bookmarks", "Закладки", "Make a clickable table of contents", "Сделай оглавление с переходами", SKY, SAFFRON, true),
    Tool(34, "Read aloud", "Чтение вслух", "Listen to a PDF, scan or text", "Слушай PDF, скан или текст", AQUA, CORAL, true),
    Tool(35, "Extract text and pictures", "Текст и картинки", "Save the words and pictures of a PDF", "Сохрани слова и картинки из PDF", SKY, ORCHID, true),
    Tool(36, "Flatten and fix", "Склеить и починить", "Lock forms in place, repair broken PDFs", "Зафиксируй формы, почини сломанный PDF", CORAL, AQUA, true),
    Tool(37, "Web page to PDF", "Веб страница в PDF", "Save a web page or .html file as PDF", "Сохрани веб страницу или .html как PDF", AQUA, ORCHID, true),
    Tool(38, "Page size", "Размер страниц", "Make all pages A4, Letter or your size", "Все страницы в A4, Letter или свой размер", SKY, SAFFRON, true),
    Tool(39, "Clean up pages", "Очистка страниц", "Find blank and repeated pages, remove them", "Найди пустые и повторные страницы и убери их", CORAL, SAFFRON, true),
    Tool(40, "Attachments", "Вложения", "See, save and add files inside a PDF", "Смотри, сохраняй и добавляй файлы внутри PDF", ORCHID, AQUA, true),
    Tool(41, "PDF to Word", "PDF в Word", "Make an editable Word file", "Сделай редактируемый файл Word", SKY, CORAL, true),
    Tool(42, "Smart Split", "Умное разделение", "Cut by pages, size, bookmarks or blanks", "Режь по страницам, размеру, закладкам или пустым", AQUA, ORCHID, true),
    Tool(43, "PDF to Excel", "PDF в Excel", "Turn tables into a spreadsheet", "Таблицы из PDF в Excel", SKY, AQUA, true),
    Tool(44, "Enhance scan", "Улучшить скан", "Clean and straighten scanned pages", "Очисти и выровняй сканы", ORCHID, SKY, true),
    Tool(45, "PDF to PowerPoint", "PDF в PowerPoint", "Turn pages into editable slides", "Страницы PDF в слайды", CORAL, ORCHID, true)
)

// Headers say what you can do here; the short chip names are only for filtering.
val SECTIONS = listOf(
    Triple("Arrange your pages", "Наведите порядок в страницах", listOf(0, 1, 42, 2, 3, 15, 17, 18)),
    Triple("Change the file type", "Смените формат файла", listOf(4, 5, 41, 43, 45, 14, 37)),
    Triple("Change and mark up", "Правка и пометки", listOf(16, 44, 6, 7, 8, 32, 33, 36, 38, 39, 12, 19, 20, 23, 26, 31)),
    Triple("Keep it private", "Защитите документ", listOf(9, 10, 11, 29, 40, 27)),
    Triple("Put it on paper", "Вывод на бумагу", listOf(13)),
    Triple("Read and fill in", "Читай и заполняй", listOf(21, 22, 25, 30, 34, 35) + (if (CloudDav.available) listOf(24) else emptyList()) + (if (PackFetch.available) listOf(28) else emptyList()))
)
val SECTION_CHIPS = listOf(
    "Pages" to "Страницы",
    "Convert" to "Формат",
    "Edit" to "Правка",
    "Privacy" to "Защита",
    "Print" to "Печать",
    "Read" to "Чтение"
)



class MainActivity : ComponentActivity() {
    internal var tmpPdf: File? = null
    internal var busyMsg by mutableStateOf<String?>(null)
    internal var levelDlg by mutableStateOf<Uri?>(null)
    internal var compressRes by mutableStateOf<Triple<Uri, Long, Long>?>(null)
    internal var compressNote by mutableStateOf<String?>(null)
    internal var pwDlg by mutableStateOf<Uri?>(null)
    internal var savedDlg by mutableStateOf<Uri?>(null)
    internal val dens get() = resources.displayMetrics.density

    internal fun d(v: Int): Int = (v * dens).toInt()

    internal var shownSig = 0
    internal var docMode = false

    // Cancel for long runs (Compress, Protect, Unlock, make a PDF).
    @Volatile internal var job: JobCancel? = null
    internal var cancelAction by mutableStateOf<(() -> Unit)?>(null)

    internal fun startJob(): JobCancel {
        job?.cancel()
        val j = JobCancel()
        job = j
        return j
    }

    internal fun cancelJob() {
        job?.cancel()
        job = null
        cancelAction = null
        busyMsg = null
        TempFiles.delete(tmpPdf)
        tmpPdf = null
        Toast.makeText(this, tr("Cancelled", "Отменено"), Toast.LENGTH_SHORT).show()
        finishIfDoc()
    }

    // When this screen was opened from a document, it closes itself at the end of the tool's steps.
    internal fun finishIfDoc() {
        if (docMode) finish()
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Mx.attach(applicationContext)
        shownSig = Mx.signature()
        window.statusBarColor = Mx.BG
        window.navigationBarColor = Mx.BG
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Mx.BG))
        try {
            val ic = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
            ic.isAppearanceLightStatusBars = !Mx.isDark
            ic.isAppearanceLightNavigationBars = !Mx.isDark
        } catch (_: Exception) {
        }
        PDFBoxResourceLoader.init(applicationContext)
        val docId = intent.getIntExtra("docTool", -1)
        val docUri = intent.data
        if (docId >= 0 && docUri != null && DocTools.usesHome(docId)) {
            // Started from a document: no home screen, just this tool's own steps, then back to the document.
            docMode = true
            window.decorView.post {
                pwTool = docId
                if (docId == 6) askLevel(docUri) else askPassword(docUri)
            }
            return
        }
        setInkHome(
            HomeActions(
                scan = { startScan() },
                tool = { id -> openTool(TOOLS[id]) },
                library = { startActivity(Intent(this, LibraryActivity::class.java)) },
                settings = { startActivity(Intent(this, SettingsActivity::class.java)) }
            )
        )
    }

    internal fun startScan() {
        ScanSession.reset()
        startActivity(Intent(this, CameraActivity::class.java))
    }

    internal val officePicker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) OfficeKit.open(this, u)
    }


    internal var langStamp = AppLang.stamp

    override fun onResume() {
        super.onResume()
        if (langStamp != AppLang.stamp) { langStamp = AppLang.stamp; recreate() }
        Mx.invalidate()
        if (Mx.signature() != shownSig) recreate()
    }

    override fun onStop() {
        super.onStop()
        RecentWidget.refresh(applicationContext)
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (res != RESULT_OK || data == null) {
            if (req == 2) {
                // The save place was not chosen, so the finished file is not needed any more.
                TempFiles.delete(tmpPdf)
                tmpPdf = null
                finishIfDoc()
            }
            return
        }
        if (req == 1) {
            val list = ArrayList<Uri>()
            val cd = data.clipData
            if (cd != null) {
                for (i in 0 until cd.itemCount) list.add(cd.getItemAt(i).uri)
            } else {
                val u = data.data
                if (u != null) list.add(u)
            }
            if (list.isNotEmpty()) { PhotosToPdfActivity.open(this, list); finish() }
        } else if (req == 2) {
            val u = data.data
            if (u != null) saveTo(u)
        } else if (req == 3) {
            val u = data.data
            if (u != null) {
                if (pwTool == 6) askLevel(u) else askPassword(u)
            }
        } else if (req == 5) {
            val u = data.data
            if (u != null) EraseActivity.open(this, u)
        } else if (req == 6) {
            val u = data.data
            if (u != null) IdPhotoActivity.open(this, u)
        } else if (req == 7) {
            val u = data.data
            if (u != null) FormFillActivity.open(this, u)
        } else if (req == 9) {
            val u = data.data
            if (u != null) DocReadActivity.open(this, u, false)
        } else if (req == 10) {
            val u = data.data
            if (u != null) RedactActivity.open(this, u)
        } else if (req == 11) {
            val u = data.data
            if (u != null) TranslateActivity.open(this, u)
        } else if (req == 12) {
            val u = data.data
            if (u != null) BookmarksActivity.open(this, u)
        } else if (req == 23) {
            val u = data.data
            if (u != null) PptxActivity.open(this, u)
        } else if (req == 22) {
            val u = data.data
            if (u != null) EnhanceActivity.open(this, u)
        } else if (req == 21) {
            val u = data.data
            if (u != null) ExcelActivity.open(this, u)
        } else if (req == 20) {
            val u = data.data
            if (u != null) SmartSplitActivity.open(this, u)
        } else if (req == 19) {
            val u = data.data
            if (u != null) WordActivity.open(this, u)
        } else if (req == 14) {
            val u = data.data
            if (u != null) ExtractActivity.open(this, u)
        } else if (req == 15) {
            val u = data.data
            if (u != null) FlattenActivity.open(this, u)
        } else if (req == 16) {
            val u = data.data
            if (u != null) PageSizeActivity.open(this, u)
        } else if (req == 17) {
            val u = data.data
            if (u != null) CleanActivity.open(this, u)
        } else if (req == 18) {
            val u = data.data
            if (u != null) AttachmentsActivity.open(this, u)
        } else if (req == 13) {
            val u = data.data
            if (u != null) ReadAloudActivity.open(this, u)
        } else if (req == 8) {
            val u = data.data
            if (u != null) MetaActivity.open(this, u)
        } else if (req == 4) {
            val u = data.data
            if (u != null) {
                try {
                    InkWavePrinter.printPdf(this, u, "InkWave")
                } catch (_: Exception) {
                    Toast.makeText(this, tr("Could not start printing", "Не удалось запустить печать"), Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    internal fun askLevel(src: Uri) {
        levelDlg = src
    }

    // Dialogs for this screen (compress level, password, busy, saved) in InkWave style.
    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        val act = this
        val cv = ComposeView(this)
        cv.setContent { InkWaveTheme(ThemeStore.load(act)) { MainDialogs() } }
        addContentView(cv, ViewGroup.LayoutParams(1, 1))
    }



    internal fun shrinkImage(doc: PDDocument, xo: PDImageXObject, maxSide: Int, q: Float): PDImageXObject? {
        if (xo.isStencil) return null
        if (xo.bitsPerComponent == 1) return null
        if (xo.width * xo.height < 150000) return null
        if (xo.mask != null) return null
        val sm = xo.softMask
        if (sm != null) {
            val smd = xo.cosObject.getDictionaryObject(COSName.SMASK)
            if (smd is COSDictionary && smd.containsKey(COSName.getPDFName("Matte"))) return null
        }
        val bmp = (if (sm != null) xo.opaqueImage else xo.image) ?: return null
        var use = bmp
        val side = max(bmp.width, bmp.height)
        if (side > maxSide) {
            val sc = maxSide.toFloat() / side
            use = Bitmap.createScaledBitmap(bmp, max(1, (bmp.width * sc).toInt()), max(1, (bmp.height * sc).toInt()), true)
        }
        val ni = JPEGFactory.createFromImage(doc, use, q)
        if (use !== bmp) use.recycle()
        bmp.recycle()
        if (sm != null) {
            ni.cosObject.setItem(COSName.SMASK, xo.cosObject.getDictionaryObject(COSName.SMASK))
        }
        if (ni.cosObject.length >= xo.cosObject.length) return null
        return ni
    }

    internal fun savePicked() {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "application/pdf"
        i.putExtra(Intent.EXTRA_TITLE, "InkWave_compressed_" + stamp + ".pdf")
        startActivityForResult(i, 2)
    }

    /** One pass: shrink the pictures of [src] into [out]. Returns 0 when done, 3 for a locked PDF. */

    /** From best quality to smallest. A chosen size is matched with the best rung that fits. */
    internal val ladder = listOf(2400 to 0.88f, 2000 to 0.8f, 1600 to 0.7f, 1300 to 0.6f, 1000 to 0.5f, 800 to 0.4f, 640 to 0.3f)


    internal var pwTool = 0

    internal fun askPassword(src: Uri) {
        pwDlg = src
    }


    internal fun showBusy(msg: String, cancelable: Boolean = true) {
        cancelAction = if (cancelable) ({ cancelJob() }) else null
        busyMsg = msg
    }

    internal fun decode(u: Uri, maxSide: Int): Bitmap? {
        val opt = BitmapFactory.Options()
        opt.inJustDecodeBounds = true
        contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, opt) }
        var ss = 1
        while (max(opt.outWidth, opt.outHeight) / ss > maxSide) ss *= 2
        val o2 = BitmapFactory.Options()
        o2.inSampleSize = ss
        var bmp: Bitmap = contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, o2) } ?: return null
        var rot = 0
        try {
            contentResolver.openInputStream(u)?.use { s ->
                val ex = ExifInterface(s)
                val o = ex.getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
                if (o == 6) rot = 90
                if (o == 3) rot = 180
                if (o == 8) rot = 270
            }
        } catch (e: Exception) {
        }
        if (rot != 0) {
            val m = Matrix()
            m.postRotate(rot.toFloat())
            val b2 = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            if (b2 !== bmp) bmp.recycle()
            bmp = b2
        }
        return bmp
    }


    internal fun saveTo(u: Uri) {
        val src = tmpPdf ?: return
        showBusy(tr("Saving...", "Сохраняю..."), false)
        Thread {
            var ok = true
            try {
                (contentResolver.openOutputStream(u) ?: throw java.io.IOException("no output")).use { o ->
                    FileInputStream(src).use { it.copyTo(o) }
                }
            } catch (e: Exception) {
                ok = false
            }
            runOnUiThread {
                busyMsg = null
                TempFiles.delete(src)
                if (tmpPdf == src) tmpPdf = null
                if (!ok) {
                    Toast.makeText(this, tr("Could not save", "Не получилось сохранить"), Toast.LENGTH_LONG).show()
                    finishIfDoc()
                } else {
                    InkNotify.event(this, "pdf", tr("PDF saved", "PDF сохранён"), tr("Your PDF file was saved.", "Ваш PDF файл сохранён."))
                    savedDlg = u
                }
            }
        }.start()
    }
}

// Password field for the Main dialogs (InkWave style).
@Composable
internal fun MnField(value: String, onChange: (String) -> Unit, hint: String) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        textStyle = TextStyle(color = Ink.colors.text, fontSize = 16.sp),
        cursorBrush = SolidColor(Ink.colors.primary),
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { inner ->
            androidx.compose.foundation.layout.Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Ink.colors.bg)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                if (value.isEmpty()) InkText(hint, size = 16, color = Ink.colors.subtle)
                inner()
            }
        }
    )
}
