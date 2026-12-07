package com.inkwave.app

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.provider.ContactsContract
import android.util.Size
import android.view.Surface
import android.view.TextureView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.Executors

/** Reads QR codes and barcodes with the camera or from a photo. Decoding happens on the phone. */
class QrActivity : ComponentActivity() {
    private var tv: TextureView? = null
    private var bg: Handler? = null
    private var thread: HandlerThread? = null
    private var cam: CameraDevice? = null
    private var sess: CameraCaptureSession? = null
    private var req: CaptureRequest.Builder? = null
    private var opening = false
    private var prevSize by mutableStateOf<Size?>(null)
    private var hasFlash = false
    private var torch by mutableStateOf(false)
    private var permDenied by mutableStateOf(false)

    private var info by mutableStateOf<CodeInfo?>(null)
    private var infoFormat = ""
    private var showHistory by mutableStateOf(false)
    private var clearDlg by mutableStateOf(false)
    private var history by mutableStateOf<List<Triple<String, String, Long>>>(emptyList())
    private var online by mutableStateOf<List<String>>(emptyList())
    private var onlineBusy by mutableStateOf(false)

    private val ui = Handler(Looper.getMainLooper())
    private val exec = Executors.newSingleThreadExecutor()
    private var detBmp: Bitmap? = null
    private var decoding = false
    private val tick = object : Runnable {
        override fun run() {
            scanOnce()
            ui.postDelayed(this, 220)
        }
    }

    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) fromPhoto(u) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        history = loadHistory()
        setContent {
            InkWaveTheme(ThemeStore.load(LocalContext.current)) {
                InkSystemBars()
                BackHandler {
                    if (info != null) {
                        closeResult()
                    } else if (showHistory) {
                        showHistory = false
                    } else {
                        finish()
                    }
                }
                Screen()
                if (clearDlg) {
                    ScDialog(
                        title = tr("Clear history?", "Очистить историю?"),
                        onDismiss = { clearDlg = false },
                        confirm = { ScTextBtn(tr("Clear", "Очистить"), { clearDlg = false; history = emptyList(); saveHistory() }) },
                        dismiss = { ScTextBtn(tr("Cancel", "Отмена"), { clearDlg = false }) }
                    ) {
                        InkText(tr("The list of scanned codes will be removed from this phone.", "Список прочитанных кодов будет удалён с этого телефона."), size = 15, color = Ink.colors.text)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val t = HandlerThread("inkwave-qr")
        t.start()
        thread = t
        bg = Handler(t.looper)
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            if (!permDenied) requestPermissions(arrayOf(Manifest.permission.CAMERA), 41)
        } else {
            permDenied = false
            val v = tv
            if (v != null && v.isAvailable) openCamera()
        }
        ui.postDelayed(tick, 400)
    }

    override fun onPause() {
        ui.removeCallbacks(tick)
        closeCamera()
        thread?.quitSafely()
        thread = null
        bg = null
        super.onPause()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (code == 41) {
            if (res.isNotEmpty() && res[0] == PackageManager.PERMISSION_GRANTED) {
                permDenied = false
                val v = tv
                if (v != null && v.isAvailable) openCamera()
            } else permDenied = true
        }
    }

    // Camera

    private fun openCamera() {
        if (cam != null || opening) return
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return
        val v = tv ?: return
        val b = bg ?: return
        if (!v.isAvailable) return
        opening = true
        try {
            val mgr = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            var id: String? = null
            for (i in mgr.cameraIdList) {
                if (mgr.getCameraCharacteristics(i).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK) { id = i; break }
            }
            if (id == null) { opening = false; permDenied = true; return }
            val ch = mgr.getCameraCharacteristics(id)
            hasFlash = ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) ?: false
            val map = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            if (map == null) { opening = false; permDenied = true; return }
            var best: Size? = null
            for (s in map.getOutputSizes(SurfaceTexture::class.java)) {
                val r = s.width.toFloat() / s.height
                if (s.width <= 1920 && r in 1.3f..1.8f) {
                    val cur = best
                    if (cur == null || s.width * s.height > cur.width * cur.height) best = s
                }
            }
            val ps = best ?: map.getOutputSizes(SurfaceTexture::class.java)[0]
            ui.post { prevSize = ps }
            mgr.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(c: CameraDevice) {
                    cam = c
                    opening = false
                    startPreview(ps)
                }

                override fun onDisconnected(c: CameraDevice) { c.close(); cam = null; opening = false }
                override fun onError(c: CameraDevice, e: Int) { c.close(); cam = null; opening = false; ui.post { permDenied = true } }
            }, b)
        } catch (e: Exception) {
            opening = false
            permDenied = true
        }
    }

    private fun startPreview(ps: Size) {
        val c = cam ?: return
        val st = tv?.surfaceTexture ?: return
        try {
            st.setDefaultBufferSize(ps.width, ps.height)
            val surf = Surface(st)
            val r = c.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
            r.addTarget(surf)
            r.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
            req = r
            c.createCaptureSession(listOf(surf), object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(s: CameraCaptureSession) {
                    if (cam == null) return
                    sess = s
                    try {
                        applyTorch()
                    } catch (e: Exception) {
                    }
                }

                override fun onConfigureFailed(s: CameraCaptureSession) { ui.post { permDenied = true } }
            }, bg)
        } catch (e: Exception) {
            permDenied = true
        }
    }

    private fun applyTorch() {
        val r = req ?: return
        val s = sess ?: return
        r.set(CaptureRequest.FLASH_MODE, if (torch) CaptureRequest.FLASH_MODE_TORCH else CaptureRequest.FLASH_MODE_OFF)
        s.setRepeatingRequest(r.build(), null, bg)
    }

    private fun closeCamera() {
        try { sess?.close() } catch (e: Exception) { }
        try { cam?.close() } catch (e: Exception) { }
        sess = null
        cam = null
        req = null
        opening = false
    }

    // Reading

    private fun scanOnce() {
        val v = tv ?: return
        if (cam == null || info != null || showHistory || decoding || !v.isAvailable || v.width < 8 || v.height < 8) return
        val w = 720
        val h = (w.toFloat() * v.height / v.width).toInt().coerceIn(64, 1600)
        var bmp = detBmp
        if (bmp == null || bmp.width != w || bmp.height != h) {
            bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            detBmp = bmp
        }
        try { v.getBitmap(bmp) } catch (e: Throwable) { Diag.handle(e); return }
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        decoding = true
        exec.execute {
            val hit = try { CodeDecode.decode(px, w, h) } catch (e: Throwable) { Diag.handle(e); null }
            runOnUiThread {
                decoding = false
                if (hit != null && info == null && !showHistory) found(hit)
            }
        }
    }

    private fun fromPhoto(u: Uri) {
        Thread {
            var hit: CodeDecode.Hit? = null
            try {
                val bm = PhotoLoad.decode(this, u, 1800, 0)
                if (bm != null) {
                    val px = IntArray(bm.width * bm.height)
                    bm.getPixels(px, 0, bm.width, 0, 0, bm.width, bm.height)
                    hit = CodeDecode.decode(px, bm.width, bm.height)
                    if (hit == null) {
                        // Small codes in a big picture: try a smaller copy too.
                        val sm = Bitmap.createScaledBitmap(bm, bm.width / 2, bm.height / 2, true)
                        val p2 = IntArray(sm.width * sm.height)
                        sm.getPixels(p2, 0, sm.width, 0, 0, sm.width, sm.height)
                        hit = CodeDecode.decode(p2, sm.width, sm.height)
                    }
                }
            } catch (e: Throwable) { Diag.handle(e);
            }
            runOnUiThread {
                val h = hit
                if (h != null) found(h) else Toast.makeText(this, tr("No code found in this photo", "В этом фото нет кода"), Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    private fun found(h: CodeDecode.Hit) {
        tv?.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
        infoFormat = h.format
        online = emptyList()
        onlineBusy = false
        info = CodeParse.parse(h.text, h.format)
        remember(h.text, h.format)
    }

    private fun closeResult() {
        info = null
        online = emptyList()
        onlineBusy = false
    }

    // History

    private fun prefs() = getSharedPreferences("inkwave_qr", MODE_PRIVATE)

    private fun loadHistory(): List<Triple<String, String, Long>> {
        val out = ArrayList<Triple<String, String, Long>>()
        try {
            val a = JSONArray(prefs().getString("history", "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                out.add(Triple(o.getString("t"), o.optString("f"), o.optLong("ts")))
            }
        } catch (e: Exception) {
        }
        return out
    }

    private fun saveHistory() {
        val a = JSONArray()
        for (h in history) a.put(JSONObject().put("t", h.first).put("f", h.second).put("ts", h.third))
        prefs().edit().putString("history", a.toString()).apply()
    }

    private fun remember(text: String, format: String) {
        val l = ArrayList<Triple<String, String, Long>>()
        l.add(Triple(text, format, System.currentTimeMillis()))
        for (h in history) if (h.first != text && l.size < 50) l.add(h)
        history = l
        saveHistory()
    }

    // Actions

    private fun copy(s: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("InkWave", s))
        Toast.makeText(this, tr("Copied", "Скопировано"), Toast.LENGTH_SHORT).show()
    }

    private fun share(s: String) {
        try {
            val i = Intent(Intent.ACTION_SEND)
            i.type = "text/plain"
            i.putExtra(Intent.EXTRA_TEXT, s)
            startActivity(Intent.createChooser(i, tr("Share", "Поделиться")))
        } catch (e: Exception) {
        }
    }

    private fun launch(i: Intent) {
        try {
            startActivity(i)
        } catch (e: Exception) {
            Toast.makeText(this, tr("No app can open this", "Нет приложения, чтобы открыть это"), Toast.LENGTH_LONG).show()
        }
    }

    private fun field(c: CodeInfo, key: String): String = c.fields.firstOrNull { it.first == key }?.second ?: ""

    private fun addContact(c: CodeInfo) {
        val i = Intent(ContactsContract.Intents.Insert.ACTION)
        i.type = ContactsContract.RawContacts.CONTENT_TYPE
        i.putExtra(ContactsContract.Intents.Insert.NAME, field(c, "Name"))
        i.putExtra(ContactsContract.Intents.Insert.PHONE, field(c, "Phone"))
        i.putExtra(ContactsContract.Intents.Insert.EMAIL, field(c, "Email"))
        i.putExtra(ContactsContract.Intents.Insert.COMPANY, field(c, "Company"))
        i.putExtra(ContactsContract.Intents.Insert.JOB_TITLE, field(c, "Title"))
        i.putExtra(ContactsContract.Intents.Insert.POSTAL, field(c, "Address"))
        i.putExtra(ContactsContract.Intents.Insert.NOTES, field(c, "Note"))
        launch(i)
    }

    private fun lookupProduct(code: String) {
        onlineBusy = true
        online = emptyList()
        Thread {
            val p = QrOnline.product(code)
            runOnUiThread {
                onlineBusy = false
                online = if (p == null) listOf(tr("Not found, or no connection.", "Не найдено или нет связи."))
                else buildList {
                    add(p.name)
                    if (p.brand.isNotEmpty()) add(tr("Brand: ", "Бренд: ") + p.brand)
                    if (p.quantity.isNotEmpty()) add(tr("Amount: ", "Количество: ") + p.quantity)
                    if (p.grade.isNotEmpty()) add("Nutri-Score: " + p.grade)
                    if (p.ingredients.isNotEmpty()) add(tr("Ingredients: ", "Состав: ") + p.ingredients.take(300))
                    add(tr("Data from Open Food Facts.", "Данные Open Food Facts."))
                }
            }
        }.start()
    }

    private fun checkLink(url: String) {
        onlineBusy = true
        online = emptyList()
        Thread {
            val l = QrOnline.follow(url)
            runOnUiThread {
                onlineBusy = false
                online = if (l == null) listOf(tr("Could not reach the link, or no connection.", "Не удалось открыть ссылку или нет связи."))
                else buildList {
                    add(tr("It leads to:", "Ведёт сюда:"))
                    add(l.finalUrl)
                    add(if (l.hops == 0) tr("No redirects.", "Без перенаправлений.") else tr("Redirects: ", "Перенаправлений: ") + l.hops)
                    add(tr("Answer code: ", "Код ответа: ") + l.status)
                    add(tr("This only shows where the link goes. It cannot tell whether the site is safe.", "Это показывает только, куда ведёт ссылка. Безопасность сайта оно не проверяет."))
                }
            }
        }.start()
    }

    // Screen

    private fun kindName(k: CodeKind): String = when (k) {
        CodeKind.URL -> tr("Link", "Ссылка")
        CodeKind.WIFI -> tr("WiFi network", "Сеть WiFi")
        CodeKind.EMAIL -> tr("Email", "Письмо")
        CodeKind.PHONE -> tr("Phone number", "Номер телефона")
        CodeKind.SMS -> tr("Text message", "SMS")
        CodeKind.GEO -> tr("Place", "Место")
        CodeKind.CONTACT -> tr("Contact", "Контакт")
        CodeKind.PRODUCT -> tr("Product barcode", "Штрихкод товара")
        CodeKind.TEXT -> tr("Text", "Текст")
    }

    private fun fieldName(k: String): String = when (k) {
        "Link" -> tr("Link", "Ссылка")
        "Network" -> tr("Network", "Сеть")
        "Security" -> tr("Security", "Защита")
        "Password" -> tr("Password", "Пароль")
        "Hidden" -> tr("Hidden", "Скрытая")
        "Phone" -> tr("Phone", "Телефон")
        "Email" -> tr("Email", "Почта")
        "Subject" -> tr("Subject", "Тема")
        "Message" -> tr("Message", "Сообщение")
        "Latitude" -> tr("Latitude", "Широта")
        "Longitude" -> tr("Longitude", "Долгота")
        "Name" -> tr("Name", "Имя")
        "Company" -> tr("Company", "Компания")
        "Title" -> tr("Title", "Должность")
        "Website" -> tr("Website", "Сайт")
        "Address" -> tr("Address", "Адрес")
        "Note" -> tr("Note", "Заметка")
        "Number" -> tr("Number", "Номер")
        else -> tr("Text", "Текст")
    }

    private fun warnText(k: String): String = when (k) {
        "http" -> tr("Not encrypted (http).", "Без шифрования (http).")
        "userinfo" -> tr("Has a name before the address, a common trick.", "Перед адресом есть имя, это частая уловка.")
        "ip" -> tr("Goes to a number address, not a website name.", "Ведёт на адрес из цифр, а не на имя сайта.")
        "punycode" -> tr("Uses look alike letters in the name.", "В имени есть похожие на другие буквы.")
        "subdomains" -> tr("Very long address. Check the main name.", "Очень длинный адрес. Проверь основное имя.")
        "short" -> tr("Shortened link. It hides the real address.", "Короткая ссылка. Она скрывает настоящий адрес.")
        else -> tr("The address looks odd.", "Адрес выглядит странно.")
    }

    @androidx.compose.runtime.Composable
    private fun Screen() {
        val c = Ink.colors
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Camera()
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ScRound(Modifier.semantics { contentDescription = tr("Back", "Назад") }, tone = c.surface.copy(alpha = 0.8f), onClick = { if (info != null) { closeResult() } else if (showHistory) { showHistory = false } else { finish() } }) {
                        InkIcon(IconKind.BACK, c.text, Modifier.size(26.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    if (!showHistory) {
                        ScRound(Modifier.semantics { contentDescription = tr("Photo", "Фото") }, tone = c.surface.copy(alpha = 0.8f), onClick = { picker.launch(arrayOf("image/*")) }) {
                            InkIcon(IconKind.IMAGE, c.text, Modifier.size(24.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        ScRound(Modifier.semantics { contentDescription = tr("History", "История") }, tone = c.surface.copy(alpha = 0.8f), onClick = { showHistory = true }) {
                            InkIcon(IconKind.LIBRARY, c.text, Modifier.size(24.dp))
                        }
                        if (hasFlash) {
                            Spacer(Modifier.width(8.dp))
                            ScRound(
                                Modifier.semantics { contentDescription = tr("Flash", "Вспышка") },
                                tone = if (torch) c.primary else c.surface.copy(alpha = 0.8f),
                                onClick = { torch = !torch; try { applyTorch() } catch (e: Exception) { } }
                            ) { InkIcon(IconKind.FLASH, if (torch) c.onPrimary else c.text, Modifier.size(24.dp)) }
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                if (info == null && !showHistory) {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.clip(RoundedCornerShape(24.dp)).background(c.surface.copy(alpha = 0.8f)).padding(horizontal = 16.dp, vertical = 10.dp)) {
                            InkText(tr("Point at a QR code or a barcode", "Наведи на QR код или штрихкод"), size = 15, color = c.text)
                        }
                    }
                }
            }
            if (permDenied && info == null && !showHistory) {
                Column(Modifier.fillMaxSize().systemBarsPadding().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    InkText(tr("The camera is not available. You can still read a code from a photo.", "Камера недоступна. Код всё равно можно прочитать из фото."), size = 16, color = Color.White, align = androidx.compose.ui.text.style.TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    InkButton(tr("Choose a photo", "Выбрать фото"), { picker.launch(arrayOf("image/*")) })
                    Spacer(Modifier.height(10.dp))
                    InkButton(tr("Allow the camera", "Разрешить камеру"), {
                        permDenied = false
                        requestPermissions(arrayOf(Manifest.permission.CAMERA), 41)
                    }, filled = false)
                }
            }
            val r = info
            if (r != null) {
                Box(Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = Alignment.BottomCenter) { Result(r) }
            }
            if (showHistory) History()
        }
    }

    @androidx.compose.runtime.Composable
    private fun Camera() {
        val ps = prevSize
        val ratio = if (ps != null) ps.height.toFloat() / ps.width else 0.75f
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxWidth().aspectRatio(ratio)) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        TextureView(ctx).also { v ->
                            tv = v
                            v.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) { openCamera() }
                                override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) {}
                                override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean = true
                                override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}
                            }
                        }
                    }
                )
                Canvas(Modifier.fillMaxSize()) {
                    val side = size.minDimension * 0.62f
                    val l = (size.width - side) / 2f
                    val t = (size.height - side) / 2f
                    val k = side * 0.16f
                    val st = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                    val col = Color.White.copy(alpha = 0.9f)
                    fun corner(x: Float, y: Float, dx: Float, dy: Float) {
                        drawLine(col, Offset(x, y), Offset(x + dx * k, y), st.width, StrokeCap.Round)
                        drawLine(col, Offset(x, y), Offset(x, y + dy * k), st.width, StrokeCap.Round)
                    }
                    corner(l, t, 1f, 1f)
                    corner(l + side, t, -1f, 1f)
                    corner(l, t + side, 1f, -1f)
                    corner(l + side, t + side, -1f, -1f)
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Result(r: CodeInfo) {
        val c = Ink.colors
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(c.surface2)
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            InkText(kindName(r.kind), size = 22, weight = FontWeight.Bold, color = c.text)
            Column(Modifier.fillMaxWidth().heightIn(max = 260.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (f in r.fields) {
                    InkText(fieldName(f.first), size = 12, color = c.subtle)
                    InkText(f.second, size = 16, color = c.text, maxLines = 8)
                }
                if (r.kind == CodeKind.URL) {
                    for (w in CodeParse.linkWarnings(r.main)) InkText("• " + warnText(w), size = 14, color = c.error)
                }
                if (onlineBusy) InkText(tr("Looking…", "Смотрю…"), size = 14, color = c.subtle)
                for (o in online) InkText(o, size = 14, color = c.text, maxLines = 12)
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (r.kind) {
                    CodeKind.URL -> {
                        ScChip(tr("Open", "Открыть"), selected = true) { launch(Intent(Intent.ACTION_VIEW, Uri.parse(r.main))) }
                        if (QrOnline.available) ScChip(tr("Where does it lead?", "Куда ведёт?")) { checkLink(r.main) }
                    }
                    CodeKind.WIFI -> {
                        if (r.main.isNotEmpty()) ScChip(tr("Copy password", "Копировать пароль"), selected = true) { copy(r.main) }
                        ScChip(tr("WiFi settings", "Настройки WiFi")) { launch(Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)) }
                    }
                    CodeKind.EMAIL -> ScChip(tr("Write", "Написать"), selected = true) { launch(Intent(Intent.ACTION_SENDTO, Uri.parse(r.raw.trim()))) }
                    CodeKind.PHONE -> ScChip(tr("Call", "Позвонить"), selected = true) { launch(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + r.main))) }
                    CodeKind.SMS -> ScChip(tr("Write", "Написать"), selected = true) {
                        val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + r.main))
                        i.putExtra("sms_body", field(r, "Message"))
                        launch(i)
                    }
                    CodeKind.GEO -> ScChip(tr("Open map", "Открыть карту"), selected = true) { launch(Intent(Intent.ACTION_VIEW, Uri.parse("geo:" + r.main))) }
                    CodeKind.CONTACT -> ScChip(tr("Add contact", "Добавить контакт"), selected = true) { addContact(r) }
                    CodeKind.PRODUCT -> if (QrOnline.available) ScChip(tr("Look up online", "Найти в интернете"), selected = true) { lookupProduct(r.main) }
                    CodeKind.TEXT -> {}
                }
                ScChip(tr("Copy", "Копировать")) { copy(r.raw) }
                ScChip(tr("Share", "Поделиться")) { share(r.raw) }
            }
            InkButton(tr("Scan again", "Сканировать ещё"), { closeResult() }, Modifier.fillMaxWidth())
        }
    }

    @androidx.compose.runtime.Composable
    private fun History() {
        val c = Ink.colors
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding()) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                ScRound(Modifier.semantics { contentDescription = tr("Back", "Назад") }, onClick = { showHistory = false }) { InkIcon(IconKind.BACK, c.text, Modifier.size(26.dp)) }
                Spacer(Modifier.width(12.dp))
                InkText(tr("History", "История"), size = 26, weight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (history.isNotEmpty()) ScChip(tr("Clear", "Очистить")) { clearDlg = true }
            }
            if (history.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    InkText(tr("No scanned codes yet.", "Прочитанных кодов пока нет."), size = 15, color = c.subtle)
                }
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (h in history) {
                        val p = CodeParse.parse(h.first, h.second)
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface2)
                                .scTap(onLong = null, onClick = { showHistory = false; infoFormat = h.second; online = emptyList(); info = p })
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            InkText(h.first, size = 15, weight = FontWeight.Bold, maxLines = 2)
                            InkText(kindName(p.kind) + "  " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(h.third)), size = 12, color = c.subtle)
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }

    companion object {
        fun open(a: Activity) {
            a.startActivity(Intent(a, QrActivity::class.java))
        }
    }
}
