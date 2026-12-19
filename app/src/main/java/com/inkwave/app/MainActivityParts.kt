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

// Parts of MainActivity moved out of Main.kt so each file has one job. They behave exactly as before.

internal fun MainActivity.openTool(t: Tool) {
    if (t.id == 16) {
        startActivity(Intent(this, EditPdfActivity::class.java))
        return
    }
    if (t.id == 14) {
        officePicker.launch(OfficeKit.MIMES)
        return
    }
    if (t.id == 19) {
        val ei = Intent(Intent.ACTION_OPEN_DOCUMENT)
        ei.addCategory(Intent.CATEGORY_OPENABLE)
        ei.type = "image/*"
        startActivityForResult(ei, 5)
        return
    }
    if (t.id == 31) {
        CompareActivity.open(this)
        return
    }
    if (t.id == 29) {
        val xi = Intent(Intent.ACTION_OPEN_DOCUMENT)
        xi.addCategory(Intent.CATEGORY_OPENABLE)
        xi.type = "application/pdf"
        startActivityForResult(xi, 10)
        return
    }
    if (t.id == 30) {
        val ti = Intent(Intent.ACTION_OPEN_DOCUMENT)
        ti.addCategory(Intent.CATEGORY_OPENABLE)
        ti.type = "*/*"
        ti.putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf", "image/*"))
        startActivityForResult(ti, 11)
        return
    }
    if (t.id == 33) {
        val bi = Intent(Intent.ACTION_OPEN_DOCUMENT)
        bi.addCategory(Intent.CATEGORY_OPENABLE)
        bi.type = "application/pdf"
        startActivityForResult(bi, 12)
        return
    }
    if (t.id == 39 || t.id == 40) {
        val ci = Intent(Intent.ACTION_OPEN_DOCUMENT)
        ci.addCategory(Intent.CATEGORY_OPENABLE)
        ci.type = "application/pdf"
        startActivityForResult(ci, if (t.id == 39) 17 else 18)
        return
    }
    if (t.id == 45) {
        val pi = Intent(Intent.ACTION_OPEN_DOCUMENT)
        pi.addCategory(Intent.CATEGORY_OPENABLE)
        pi.type = "application/pdf"
        startActivityForResult(pi, 23)
        return
    }
    if (t.id == 44) {
        val ni = Intent(Intent.ACTION_OPEN_DOCUMENT)
        ni.addCategory(Intent.CATEGORY_OPENABLE)
        ni.type = "application/pdf"
        startActivityForResult(ni, 22)
        return
    }
    if (t.id == 43) {
        val ei = Intent(Intent.ACTION_OPEN_DOCUMENT)
        ei.addCategory(Intent.CATEGORY_OPENABLE)
        ei.type = "application/pdf"
        startActivityForResult(ei, 21)
        return
    }
    if (t.id == 42) {
        val xi = Intent(Intent.ACTION_OPEN_DOCUMENT)
        xi.addCategory(Intent.CATEGORY_OPENABLE)
        xi.type = "application/pdf"
        startActivityForResult(xi, 20)
        return
    }
    if (t.id == 41) {
        val wi = Intent(Intent.ACTION_OPEN_DOCUMENT)
        wi.addCategory(Intent.CATEGORY_OPENABLE)
        wi.type = "application/pdf"
        startActivityForResult(wi, 19)
        return
    }
    if (t.id == 37) {
        WebPageActivity.open(this)
        return
    }
    if (t.id == 38) {
        val si = Intent(Intent.ACTION_OPEN_DOCUMENT)
        si.addCategory(Intent.CATEGORY_OPENABLE)
        si.type = "application/pdf"
        startActivityForResult(si, 16)
        return
    }
    if (t.id == 35) {
        val ei = Intent(Intent.ACTION_OPEN_DOCUMENT)
        ei.addCategory(Intent.CATEGORY_OPENABLE)
        ei.type = "*/*"
        ei.putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf", "image/*"))
        startActivityForResult(ei, 14)
        return
    }
    if (t.id == 36) {
        val fi = Intent(Intent.ACTION_OPEN_DOCUMENT)
        fi.addCategory(Intent.CATEGORY_OPENABLE)
        fi.type = "application/pdf"
        startActivityForResult(fi, 15)
        return
    }
    if (t.id == 34) {
        val ri = Intent(Intent.ACTION_OPEN_DOCUMENT)
        ri.addCategory(Intent.CATEGORY_OPENABLE)
        ri.type = "*/*"
        ri.putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf", "image/*", "text/plain"))
        startActivityForResult(ri, 13)
        return
    }
    if (t.id == 28) {
        ModelsActivity.open(this)
        return
    }
    if (t.id == 26) {
        BatchActivity.open(this)
        return
    }
    if (t.id == 27) {
        RecoveryActivity.open(this)
        return
    }
    if (t.id == 25) {
        val ri = Intent(Intent.ACTION_OPEN_DOCUMENT)
        ri.addCategory(Intent.CATEGORY_OPENABLE)
        ri.type = "image/*"
        startActivityForResult(ri, 9)
        return
    }
    if (t.id == 24) {
        CloudDav.open(this, null)
        return
    }
    if (t.id == 23) {
        val mi = Intent(Intent.ACTION_OPEN_DOCUMENT)
        mi.addCategory(Intent.CATEGORY_OPENABLE)
        mi.type = "application/pdf"
        startActivityForResult(mi, 8)
        return
    }
    if (t.id == 21) {
        QrActivity.open(this)
        return
    }
    if (t.id == 22) {
        val fi = Intent(Intent.ACTION_OPEN_DOCUMENT)
        fi.addCategory(Intent.CATEGORY_OPENABLE)
        fi.type = "application/pdf"
        startActivityForResult(fi, 7)
        return
    }
    if (t.id == 20) {
        val ei = Intent(Intent.ACTION_OPEN_DOCUMENT)
        ei.addCategory(Intent.CATEGORY_OPENABLE)
        ei.type = "image/*"
        startActivityForResult(ei, 6)
        return
    }
    if (t.id == 13) {
        val pi = Intent(Intent.ACTION_OPEN_DOCUMENT)
        pi.addCategory(Intent.CATEGORY_OPENABLE)
        pi.type = "application/pdf"
        startActivityForResult(pi, 4)
        return
    }
    if (t.id == 6 || t.id == 9 || t.id == 10) {
        pwTool = t.id
        val pi = Intent(Intent.ACTION_OPEN_DOCUMENT)
        pi.addCategory(Intent.CATEGORY_OPENABLE)
        pi.type = "application/pdf"
        startActivityForResult(pi, 3)
        return
    }
    if (t.id == 4) {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "image/*"
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        startActivityForResult(i, 1)
    } else {
        val ti = Intent(this, ToolActivity::class.java)
        ti.putExtra("tool", t.id)
        startActivity(ti)
    }
}

@Composable
internal fun MainActivity.MainDialogs() {
    val c = Ink.colors
    val bm = busyMsg
    if (bm != null) BusyDialog(bm, cancelAction)
    val lv = levelDlg
    if (lv != null) {
        val names = listOf(tr("Small file", "Маленький файл"), tr("Balanced", "Баланс"), tr("Best quality", "Лучшее качество"))
        val subs = listOf(
            tr("Smallest size, pictures a little softer", "Самый маленький размер, картинки чуть мягче"),
            tr("Good for sharing and email", "Хорошо для отправки и почты"),
            tr("Almost like the original", "Почти как оригинал")
        )
        val curBytes = remember(lv) { try { contentResolver.openFileDescriptor(lv, "r")?.use { it.statSize } ?: -1L } catch (e: Exception) { -1L } }
        val curMb = if (curBytes > 0) (curBytes / 1048576.0).toFloat() else 0f
        var targetMb by remember(lv) { mutableStateOf(if (curMb > 0.7f) (curMb * 0.4f).coerceAtLeast(0.3f) else 0.3f) }
        ScDialog(
            title = tr("Compress the PDF", "Сжать PDF"),
            onDismiss = { levelDlg = null; finishIfDoc() },
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { levelDlg = null; finishIfDoc() }) }
        ) {
            Column {
                if (curBytes > 0) {
                    InkText(tr("Now ", "Сейчас ") + String.format(Locale.US, "%.1f", curMb) + " MB", size = 14, color = c.subtle)
                    Spacer(Modifier.height(4.dp))
                }
                for (i in names.indices) {
                    Column(Modifier.fillMaxWidth().scTap(onClick = { levelDlg = null; runCompress(lv, i) }).padding(vertical = 10.dp)) {
                        InkText(names[i], size = 16, weight = FontWeight.Medium, color = c.text, maxLines = 1)
                        InkText(subs[i], size = 13, color = c.subtle, maxLines = 2)
                    }
                }
                if (curMb > 0.5f) {
                    Spacer(Modifier.height(6.dp))
                    InkText(tr("Or pick a size you need", "Или выбери нужный размер"), size = 14, weight = FontWeight.Medium, color = c.text)
                    InkSlider(
                        tr("About ", "Около ") + String.format(Locale.US, "%.1f", targetMb) + " MB",
                        targetMb, 0.3f, curMb.coerceAtLeast(0.5f), null
                    ) { targetMb = it }
                    InkText(tr("InkWave tries the best quality that fits. Text only PDFs cannot get much smaller.", "InkWave подбирает лучшее качество, которое подходит. Если в PDF только текст, он почти не уменьшится."), size = 12, color = c.subtle)
                    Spacer(Modifier.height(8.dp))
                    InkButton(tr("Compress to about ", "Сжать до ") + String.format(Locale.US, "%.1f", targetMb) + " MB", {
                        levelDlg = null
                        runCompress(lv, -1, (targetMb * 1048576f).toLong())
                    }, Modifier.fillMaxWidth())
                }
            }
        }
    }
    val cr = compressRes
    if (cr != null) {
        val pct = if (cr.second > 0) ((1.0 - cr.third.toDouble() / cr.second) * 100).toInt() else 0
        ScDialog(
            title = tr("Smaller file is ready", "Файл стал меньше"),
            onDismiss = {},
            confirm = { ScTextBtn(tr("Save", "Сохранить"), { compressRes = null; savePicked() }) },
            dismiss = { ScTextBtn(tr("Try another", "Другой вариант"), { compressRes = null; levelDlg = cr.first }) }
        ) {
            Column {
                InkText(
                    String.format(Locale.US, "%.1f", cr.second / 1048576.0) + " MB  →  " + String.format(Locale.US, "%.1f", cr.third / 1048576.0) + " MB",
                    size = 20, weight = FontWeight.Bold, color = c.text
                )
                if (pct > 0) InkText(tr("$pct% smaller", "На $pct% меньше"), size = 14, color = c.subtle)
                if (compressNote != null) InkText(compressNote!!, size = 13, color = c.error)
                Spacer(Modifier.height(4.dp))
                ScRow(tr("Discard", "Отменить"), danger = true) {
                    compressRes = null
                    TempFiles.delete(tmpPdf)
                    tmpPdf = null
                    finishIfDoc()
                }
            }
        }
    }
    val pw = pwDlg
    if (pw != null) PasswordDialog(pw)
    val sv = savedDlg
    if (sv != null) SavedPdfDialog(this, sv) { savedDlg = null; finishIfDoc() }
}

@Composable
internal fun MainActivity.PasswordDialog(src: Uri) {
    val c = Ink.colors
    val protect = pwTool == 9
    var p1 by remember(src) { mutableStateOf("") }
    var p2 by remember(src) { mutableStateOf("") }
    var okPrint by remember(src) { mutableStateOf(true) }
    var okCopy by remember(src) { mutableStateOf(true) }
    var okEdit by remember(src) { mutableStateOf(true) }
    var err by remember(src) { mutableStateOf<String?>(null) }
    ScDialog(
        title = if (protect) tr("Protect with a password", "Защитить паролем") else tr("Unlock the PDF", "Разблокировать PDF"),
        onDismiss = { pwDlg = null; finishIfDoc() },
        confirm = {
            ScTextBtn(tr("Continue", "Продолжить"), {
                if (p1.isEmpty()) {
                    err = tr("Please type a password", "Введи пароль")
                } else if (protect && p1 != p2) {
                    err = tr("The two passwords are different", "Пароли не совпадают")
                } else {
                    pwDlg = null
                    runPassword(src, p1, protect, ProtectOpts(okPrint, okCopy, okEdit))
                }
            })
        },
        dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { pwDlg = null; finishIfDoc() }) }
    ) {
        Column {
            MnField(p1, { p1 = it; err = null }, tr("Password", "Пароль"))
            if (protect) {
                Spacer(Modifier.height(10.dp))
                MnField(p2, { p2 = it; err = null }, tr("Type it again", "Повтори пароль"))
                Spacer(Modifier.height(12.dp))
                InkText(tr("People who open it may", "Тот, кто откроет файл, сможет"), size = 13, weight = androidx.compose.ui.text.font.FontWeight.Bold, color = c.subtle)
                ScSwitchRow(tr("Print", "Печатать"), okPrint) { okPrint = it }
                ScSwitchRow(tr("Copy text", "Копировать текст"), okCopy) { okCopy = it }
                ScSwitchRow(tr("Edit and annotate", "Менять и делать пометки"), okEdit) { okEdit = it }
                if (!(okPrint && okCopy && okEdit)) {
                    InkText(tr("These limits work in most PDF apps, but the password is what really keeps the file safe.", "Эти ограничения работают в большинстве PDF приложений, но по-настоящему файл защищает пароль."), size = 12, color = c.subtle)
                }
            }
            val e = err
            if (e != null) {
                Spacer(Modifier.height(8.dp))
                InkText(e, size = 13, color = c.error)
            }
        }
    }
}

internal fun MainActivity.compressOnce(src: Uri, maxSide: Int, q: Float, out: File, j: JobCancel, tag: String): Int {
    val st = contentResolver.openInputStream(src) ?: throw Exception("open")
    val doc = st.use { s -> PDDocument.load(s) }
    try {
        if (doc.isEncrypted) return 3
        val done = HashMap<Any, PDImageXObject>()
        val pageTotal = doc.numberOfPages
        for (pi in 0 until pageTotal) {
            j.check()
            runOnUiThread { if (!j.cancelled) busyMsg = tr("Making the file smaller... ", "Уменьшаю файл... ") + tag + (pi + 1) + " / " + pageTotal }
            val res = doc.getPage(pi).resources ?: continue
            for (nm in res.xObjectNames.toList()) {
                j.check()
                try {
                    val xo = res.getXObject(nm)
                    if (xo is PDImageXObject) {
                        val key: Any = xo.cosObject
                        var ni = done[key]
                        if (ni == null) {
                            ni = shrinkImage(doc, xo, maxSide, q)
                            if (ni != null) done[key] = ni
                        }
                        if (ni != null) res.put(nm, ni)
                    }
                } catch (e: Exception) {
                }
            }
        }
        FileOutputStream(out).use { o -> doc.save(o) }
        return 0
    } finally {
        doc.close()
    }
}

internal fun MainActivity.runCompress(src: Uri, level: Int, target: Long = 0L) {
    showBusy(tr("Making the file smaller...", "Уменьшаю файл..."))
    TempFiles.delete(tmpPdf)
    val out = TempFiles.fresh(cacheDir, "tool", ".pdf")
    tmpPdf = out
    val j = startJob()
    Thread {
        var err = 0
        var osz = -1L
        var nsz = -1L
        var note: String? = null
        try {
            osz = contentResolver.openFileDescriptor(src, "r")?.use { it.statSize } ?: -1L
            if (target <= 0L) {
                val maxSide = if (level == 0) 1000 else if (level == 1) 1600 else 2400
                val q = if (level == 0) 0.5f else if (level == 1) 0.7f else 0.85f
                err = compressOnce(src, maxSide, q, out, j, "")
                if (err == 0) {
                    nsz = out.length()
                    if (osz > 0 && nsz >= osz * 0.97) err = 5
                }
            } else if (osz in 1..target) {
                err = 6
            } else {
                // Binary search for the best rung whose file fits the wanted size.
                var lo = 0
                var hi = ladder.size - 1
                var fit = -1
                var last = -1
                var lastSize = -1L
                var tries = 0
                // The smallest rung first: if even that is too big, say so.
                err = compressOnce(src, ladder[hi].first, ladder[hi].second, out, j, "1/4  ")
                last = hi
                lastSize = out.length()
                tries++
                if (err == 0) {
                    if (lastSize > target) {
                        fit = hi
                        note = tr("This is the smallest InkWave can make it without losing the text.", "Это самый маленький размер, при котором текст сохраняется.")
                    } else {
                        fit = hi
                        hi -= 1
                        while (lo <= hi && tries < 4) {
                            val mid = (lo + hi) / 2
                            err = compressOnce(src, ladder[mid].first, ladder[mid].second, out, j, (tries + 1).toString() + "/4  ")
                            last = mid
                            lastSize = out.length()
                            tries++
                            if (err != 0) break
                            if (lastSize <= target) { fit = mid; hi = mid - 1 } else lo = mid + 1
                        }
                        if (err == 0 && last != fit) {
                            err = compressOnce(src, ladder[fit].first, ladder[fit].second, out, j, "")
                            lastSize = out.length()
                        }
                    }
                    nsz = lastSize
                    if (err == 0 && osz > 0 && nsz >= osz * 0.97) err = 5
                }
            }
        } catch (e: Throwable) { Diag.handle(e);
            err = 1
        }
        val o1 = osz
        val n1 = nsz
        val nt = note
        runOnUiThread {
            if (j.cancelled) {
                TempFiles.delete(out)
                return@runOnUiThread
            }
            busyMsg = null
            if (err == 0) {
                compressNote = nt
                compressRes = Triple(src, o1, n1)
            } else {
                val msg = when (err) {
                    3 -> tr("This PDF has a password. Use Unlock first", "У этого PDF есть пароль. Сначала сними его через «Разблокировать»")
                    5 -> tr("This PDF is already small, so nothing was changed", "Этот PDF уже небольшой, ничего не изменено")
                    6 -> tr("This PDF is already under that size", "Этот PDF уже меньше этого размера")
                    else -> tr("Could not compress the PDF", "Не получилось сжать PDF")
                }
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                finishIfDoc()
            }
        }
    }.start()
}

internal fun MainActivity.runPassword(src: Uri, pw: String, protect: Boolean, opts: ProtectOpts = ProtectOpts()) {
    showBusy(tr("Working on your PDF...", "Обрабатываю PDF..."))
    TempFiles.delete(tmpPdf)
    val out = TempFiles.fresh(cacheDir, "tool", ".pdf")
    tmpPdf = out
    val j = startJob()
    Thread {
        var err = 0
        try {
            val st = contentResolver.openInputStream(src) ?: throw Exception("open")
            val doc = st.use { s -> if (protect) PDDocument.load(s) else PDDocument.load(s, pw) }
            try {
                if (protect) {
                    if (doc.isEncrypted) {
                        err = 3
                    } else {
                        val pol = StandardProtectionPolicy(ProtectRules.ownerFor(pw, opts), pw, ProtectRules.apply(AccessPermission(), opts))
                        pol.setEncryptionKeyLength(128)
                        pol.setPreferAES(true)
                        doc.protect(pol)
                        FileOutputStream(out).use { o -> doc.save(o) }
                    }
                } else {
                    if (!doc.isEncrypted) {
                        err = 4
                    } else {
                        doc.setAllSecurityToBeRemoved(true)
                        FileOutputStream(out).use { o -> doc.save(o) }
                    }
                }
            } finally {
                doc.close()
            }
        } catch (e: InvalidPasswordException) {
            err = if (protect) 3 else 2
        } catch (e: Throwable) { Diag.handle(e);
            err = 1
        }
        runOnUiThread {
            if (j.cancelled) {
                TempFiles.delete(out)
                return@runOnUiThread
            }
            busyMsg = null
            if (err == 0) {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
                i.addCategory(Intent.CATEGORY_OPENABLE)
                i.type = "application/pdf"
                i.putExtra(Intent.EXTRA_TITLE, (if (protect) "InkWave_protected_" else "InkWave_unlocked_") + stamp + ".pdf")
                startActivityForResult(i, 2)
            } else {
                val msg = when (err) {
                    2 -> tr("Wrong password", "Неверный пароль")
                    3 -> tr("This PDF already has a password. Use Unlock first", "У этого PDF уже есть пароль. Сначала сними его через «Разблокировать»")
                    4 -> tr("This PDF has no password", "У этого PDF нет пароля")
                    else -> tr("Could not process the PDF", "Не получилось обработать PDF")
                }
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                finishIfDoc()
            }
        }
    }.start()
}

internal fun MainActivity.buildPdf(uris: List<Uri>, out: File): Boolean {
    val doc = PdfDocument()
    try {
        var n = 0
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        for ((ui, u) in uris.withIndex()) {
            job?.check()
            val cj = job
            runOnUiThread { if (cj != null && !cj.cancelled) busyMsg = tr("Making your PDF... ", "Создаю PDF... ") + (ui + 1) + " / " + uris.size }
            val bmp = decode(u, 2200) ?: continue
            val land = bmp.width > bmp.height
            val pw = if (land) 842 else 595
            val ph = if (land) 595 else 842
            val info = PdfDocument.PageInfo.Builder(pw, ph, n + 1).create()
            val page = doc.startPage(info)
            val cv = page.canvas
            cv.drawColor(Color.WHITE)
            val m = 24f
            val sc = min((pw - 2 * m) / bmp.width, (ph - 2 * m) / bmp.height)
            val dw = bmp.width * sc
            val dh = bmp.height * sc
            val l = (pw - dw) / 2f
            val tp = (ph - dh) / 2f
            cv.drawBitmap(bmp, null, RectF(l, tp, l + dw, tp + dh), paint)
            doc.finishPage(page)
            bmp.recycle()
            n++
        }
        if (n == 0) return false
        FileOutputStream(out).use { doc.writeTo(it) }
        return true
    } catch (e: Exception) {
        return false
    } finally {
        doc.close()
    }
}
