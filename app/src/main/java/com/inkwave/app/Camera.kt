package com.inkwave.app

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.graphics.Color as ComposeColor
import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.provider.MediaStore
import android.util.Size
import android.util.TypedValue
import android.view.Gravity
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.compose.ui.graphics.toArgb
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

class CameraActivity : ComponentActivity() {
    private lateinit var tv: TextureView
    private lateinit var holder: FrameLayout
    private var cam: CameraDevice? = null
    private var sess: CameraCaptureSession? = null
    private var reader: ImageReader? = null
    private var thread: HandlerThread? = null
    private var bg: Handler? = null
    private var sensorOri = 90
    private var hasFlash by mutableStateOf(false)
    private var prevSize: Size? = null
    private var flashOn by mutableStateOf(false)
    private var mode by mutableIntStateOf(0)
    private var pageCount by mutableIntStateOf(0)
    private var helpDlg by mutableStateOf(false)
    private var replaceIndex = -1
    private var fromEdit = false
    private var opening = false
    private var shooting = false
    private var problemShown = false
    private var fileSeq = 0
    private var accent = SAFFRON
    private var onAccent = INDIGO
    private var surf = Color.rgb(30, 30, 40)
    private var tcol = Color.WHITE
    private var bgc = Color.BLACK
    private var face: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val dens get() = resources.displayMetrics.density

    private fun d(v: Int): Int = (v * dens).toInt()

    private fun toast(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        sysUri = b?.getString("sysUri")?.let { Uri.parse(it) }
        replaceIndex = intent.getIntExtra("replace", -1)
        fromEdit = intent.getBooleanExtra("fromEdit", false)
        mode = intent.getIntExtra("mode", 0)
        try {
            val tcfg = ThemeStore.load(this)
            val tc = buildInkColors(tcfg.copy(mode = ThemeMode.DARK), true, false, this)
            accent = tc.primary.toArgb()
            onAccent = tc.onPrimary.toArgb()
            surf = tc.surface.toArgb()
            tcol = tc.text.toArgb()
            bgc = tc.bg.toArgb()
            val fres = when (tcfg.font) {
                "nunito" -> R.font.font_nunito
                "manrope" -> R.font.font_manrope
                "comfortaa" -> R.font.font_comfortaa
                else -> 0
            }
            if (fres != 0) face = resources.getFont(fres)
        } catch (e: Throwable) {
        }
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        val root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        holder = FrameLayout(this)
        tv = TextureView(this)
        holder.addView(tv, FrameLayout.LayoutParams(MATCH, MATCH, Gravity.CENTER))
        root.addView(holder, FrameLayout.LayoutParams(MATCH, MATCH))
        tv.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                openCamera()
            }

            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean = true
            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
        }

        val act = this
        setContent {
            InkWaveTheme(ThemeStore.load(act).copy(mode = ThemeMode.DARK)) {
                CameraScreen(root)
                if (helpDlg) CamHelp()
            }
        }
        updateUi()
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 21)
        }
    }

    @Composable
    private fun CameraScreen(root: View) {
        val c = Ink.colors
        val glass = c.surface.copy(alpha = 0.78f)
        val sideText = if (pageCount == 0) tr("Front side", "Лицевая сторона") else tr("Back side", "Обратная сторона")
        Column(Modifier.fillMaxSize().background(ComposeColor.Black)) {
          Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(factory = { root }, modifier = Modifier.fillMaxSize())
            Row(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScRound(Modifier.semantics { contentDescription = tr("Close", "Закрыть") }, tone = glass, onClick = { finish() }) {
                    InkIcon(IconKind.CLOSE, c.text, Modifier.size(22.dp))
                }
                Box(Modifier.weight(1f).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                    if (mode == 2) {
                        Box(Modifier.clip(RoundedCornerShape(24.dp)).background(glass).padding(horizontal = 16.dp, vertical = 10.dp)) {
                            InkText(sideText, size = 14, color = c.text, maxLines = 1)
                        }
                    }
                }
                ScRound(Modifier.semantics { contentDescription = tr("Help", "Помощь") }, tone = glass, onClick = { helpDlg = true }) {
                    InkText("?", size = 20, weight = FontWeight.Bold, color = c.text)
                }
                Spacer(Modifier.width(8.dp))
                if (hasFlash) {
                    ScRound(
                        Modifier.semantics { contentDescription = tr("Flash", "Вспышка") },
                        tone = if (flashOn) c.primary else glass,
                        onClick = { toggleFlash() }
                    ) {
                        InkIcon(IconKind.FLASH, if (flashOn) c.onPrimary else c.text, Modifier.size(22.dp))
                    }
                } else {
                    Spacer(Modifier.size(48.dp))
                }
            }
          }
            Column(
                Modifier.fillMaxWidth()
                    .background(c.bg, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .navigationBarsPadding().padding(top = 14.dp, bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (mode != 0 && pageCount > 0) {
                    InkButton(tr("Done ", "Готово ") + pageCount, { goEdit() })
                    Spacer(Modifier.height(12.dp))
                }
                val names = listOf(tr("Single", "Один"), tr("Batch", "Серия"), tr("ID card", "Документ ID"))
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    names.forEachIndexed { i, n ->
                        val sel = mode == i
                        val bar by animateDpAsState(if (sel) 22.dp else 0.dp, label = "modeBar")
                        Column(
                            Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(20.dp))
                                .scTap { mode = i; updateUi() }
                                .semantics { selected = sel }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            InkText(n, size = 15, weight = if (sel) FontWeight.Bold else FontWeight.Medium, color = if (sel) c.primary else c.text.copy(alpha = 0.8f), maxLines = 1)
                            Spacer(Modifier.height(4.dp))
                            Box(Modifier.height(3.dp).width(bar).clip(CircleShape).background(c.primary))
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    CamSide(IconKind.LIBRARY, tr("My scans", "Мои сканы"), glass) { startActivity(Intent(this@CameraActivity, LibraryActivity::class.java)) }
                    Box(
                        Modifier.size(84.dp)
                            .scTap { shoot() }
                            .semantics { contentDescription = tr("Take photo", "Сделать снимок") }
                            .border(5.dp, c.primary, CircleShape)
                            .padding(10.dp).clip(CircleShape).background(ComposeColor.White)
                    )
                    CamSide(IconKind.IMAGE, tr("Photos", "Фото"), glass) { importPhotos() }
                }
            }
        }
    }

    @Composable
    private fun CamHelp() {
        ScDialog(
            title = tr("How the camera works", "Как работает камера"),
            onDismiss = { helpDlg = false },
            confirm = { ScTextBtn(tr("Got it", "Понятно"), { helpDlg = false }) }
        ) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                InkText(tr("Single", "Один"), size = 15, weight = FontWeight.Bold, color = Ink.colors.text)
                InkText(tr("Take one photo and go straight to editing.", "Один снимок, сразу переход к правке."), size = 14, color = Ink.colors.subtle)
                Spacer(Modifier.height(10.dp))
                InkText(tr("Batch", "Серия"), size = 15, weight = FontWeight.Bold, color = Ink.colors.text)
                InkText(tr("Take as many pages as you like, then press Done.", "Снимай сколько нужно страниц, потом нажми «Готово»."), size = 14, color = Ink.colors.subtle)
                Spacer(Modifier.height(10.dp))
                InkText(tr("ID card", "Документ ID"), size = 15, weight = FontWeight.Bold, color = Ink.colors.text)
                InkText(tr("Take the front, then the back. Both go on one page.", "Сначала лицевая, потом обратная сторона. Обе на одной странице."), size = 14, color = Ink.colors.subtle)
                Spacer(Modifier.height(10.dp))
                InkText(tr("Flash", "Вспышка"), size = 15, weight = FontWeight.Bold, color = Ink.colors.text)
                InkText(tr("The bolt turns the flash on for your next photo.", "Молния включает вспышку для следующего снимка."), size = 14, color = Ink.colors.subtle)
            }
        }
    }

    @Composable
    private fun CamSide(icon: IconKind, label: String, tone: ComposeColor, onClick: () -> Unit) {
        Column(Modifier.width(72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            ScRound(size = 52, tone = tone, onClick = onClick) { InkIcon(icon, Ink.colors.text, Modifier.size(24.dp)) }
            Spacer(Modifier.height(4.dp))
            InkText(label, size = 12, color = Ink.colors.text, maxLines = 1)
        }
    }

    private fun updateUi() {
        pageCount = ScanSession.pages.size
    }

    private fun toggleFlash() {
        flashOn = !flashOn
        updateUi()
    }

    override fun onResume() {
        super.onResume()
        val t = HandlerThread("inkwave-cam")
        t.start()
        thread = t
        bg = Handler(t.looper)
        if (tv.isAvailable) openCamera()
    }

    override fun onPause() {
        closeCamera()
        thread?.quitSafely()
        thread = null
        bg = null
        super.onPause()
    }

    private fun closeCamera() {
        try {
            sess?.close()
        } catch (e: Exception) {
        }
        sess = null
        try {
            cam?.close()
        } catch (e: Exception) {
        }
        cam = null
        try {
            reader?.close()
        } catch (e: Exception) {
        }
        reader = null
        opening = false
        shooting = false
    }

    override fun onRequestPermissionsResult(req: Int, perms: Array<String>, res: IntArray) {
        super.onRequestPermissionsResult(req, perms, res)
        if (req == 21) {
            if (res.isNotEmpty() && res[0] == PackageManager.PERMISSION_GRANTED) openCamera() else showProblem()
        }
    }

    private fun showProblem() {
        if (problemShown || isFinishing) return
        problemShown = true
        val pb = InkDlg.builder(this)
            .setMessage(tr("The camera is not ready. You can use your phone camera app or import photos.", "Камера не готова. Можно использовать камеру телефона или выбрать фото."))
            .setPositiveButton(tr("Phone camera", "Камера телефона")) { _, _ ->
                problemShown = false
                phoneCamera()
            }
            .setNeutralButton(tr("Photos", "Фото")) { _, _ ->
                problemShown = false
                importPhotos()
            }
            .setNegativeButton(tr("Close", "Закрыть")) { _, _ -> finish() }
            .setCancelable(false)
        InkDlg.show(pb, this)
    }

    private fun openCamera() {
        if (cam != null || opening) return
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return
        if (!tv.isAvailable) return
        val b = bg ?: return
        opening = true
        try {
            val mgr = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            var id: String? = null
            for (i in mgr.cameraIdList) {
                val c0 = mgr.getCameraCharacteristics(i)
                if (c0.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK) {
                    id = i
                    break
                }
            }
            if (id == null) {
                opening = false
                runOnUiThread { showProblem() }
                return
            }
            val ch = mgr.getCameraCharacteristics(id)
            sensorOri = ch.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            hasFlash = ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) ?: false
            val map = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            if (map == null) {
                opening = false
                runOnUiThread { showProblem() }
                return
            }
            val jpgs = map.getOutputSizes(ImageFormat.JPEG)
            var jpgBest: Size? = null
            for (s in jpgs) {
                val area = s.width.toLong() * s.height
                val cur = jpgBest
                if (area <= 12600000L && (cur == null || area > cur.width.toLong() * cur.height)) jpgBest = s
            }
            val jpg: Size = jpgBest ?: jpgs[0]
            val ratio = jpg.width.toFloat() / jpg.height
            val prevs = map.getOutputSizes(SurfaceTexture::class.java)
            var pvBest: Size? = null
            for (s in prevs) {
                val cur = pvBest
                if (s.width <= 1920 && abs(s.width.toFloat() / s.height - ratio) < 0.03f) {
                    if (cur == null || s.width * s.height > cur.width * cur.height) pvBest = s
                }
            }
            val pv: Size = pvBest ?: prevs[0]
            prevSize = pv
            val rd = ImageReader.newInstance(jpg.width, jpg.height, ImageFormat.JPEG, 2)
            rd.setOnImageAvailableListener({ r -> onImage(r) }, b)
            reader = rd
            runOnUiThread {
                fitPreview()
                updateUi()
            }
            mgr.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(c: CameraDevice) {
                    cam = c
                    opening = false
                    startPreview()
                }

                override fun onDisconnected(c: CameraDevice) {
                    c.close()
                    cam = null
                    opening = false
                }

                override fun onError(c: CameraDevice, e: Int) {
                    c.close()
                    cam = null
                    opening = false
                    runOnUiThread { showProblem() }
                }
            }, b)
        } catch (e: Exception) {
            opening = false
            runOnUiThread { showProblem() }
        }
    }

    private fun fitPreview() {
        val ps = prevSize ?: return
        val cw = holder.width
        val ch = holder.height
        if (cw == 0 || ch == 0) {
            holder.post { fitPreview() }
            return
        }
        var tw = cw
        var th = (cw.toFloat() * ps.width / ps.height).toInt()
        if (th > ch) {
            th = ch
            tw = (ch.toFloat() * ps.height / ps.width).toInt()
        }
        tv.layoutParams = FrameLayout.LayoutParams(tw, th, Gravity.CENTER)
    }

    private fun startPreview() {
        val c = cam ?: return
        val rd = reader ?: return
        val ps = prevSize ?: return
        val st = tv.surfaceTexture ?: return
        try {
            st.setDefaultBufferSize(ps.width, ps.height)
            val surf = Surface(st)
            val req = c.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
            req.addTarget(surf)
            req.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
            val outs = ArrayList<Surface>()
            outs.add(surf)
            outs.add(rd.surface)
            c.createCaptureSession(outs, object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(s: CameraCaptureSession) {
                    if (cam == null) return
                    sess = s
                    try {
                        s.setRepeatingRequest(req.build(), null, bg)
                    } catch (e: Exception) {
                    }
                }

                override fun onConfigureFailed(s: CameraCaptureSession) {
                    runOnUiThread { showProblem() }
                }
            }, bg)
        } catch (e: Exception) {
            runOnUiThread { showProblem() }
        }
    }

    private fun shoot() {
        val c = cam
        val s = sess
        val rd = reader
        if (c == null || s == null || rd == null) {
            toast(tr("The camera is still starting...", "Камера ещё запускается..."))
            return
        }
        if (shooting) return
        shooting = true
        try {
            val rq = c.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE)
            rq.addTarget(rd.surface)
            rq.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
            if (flashOn && hasFlash) {
                rq.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH)
                rq.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_SINGLE)
            } else {
                rq.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            }
            rq.set(CaptureRequest.JPEG_ORIENTATION, sensorOri)
            s.capture(rq.build(), object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureFailed(session: CameraCaptureSession, request: CaptureRequest, failure: CaptureFailure) {
                    runOnUiThread {
                        shooting = false
                        toast(tr("Could not take the photo. Try again.", "Не получилось сделать снимок. Попробуйте ещё раз."))
                    }
                }
            }, bg)
        } catch (e: Exception) {
            shooting = false
            toast(tr("Could not take the photo", "Не получилось сделать снимок"))
        }
    }

    private fun onImage(r: ImageReader) {
        val img = try {
            r.acquireLatestImage()
        } catch (e: Exception) {
            null
        }
        if (img == null) {
            shooting = false
            return
        }
        try {
            val buf = img.planes[0].buffer
            val bytes = ByteArray(buf.remaining())
            buf.get(bytes)
            val f = newRawFile()
            FileOutputStream(f).use { it.write(bytes) }
            runOnUiThread {
                shooting = false
                onShot(f)
            }
        } catch (e: Exception) {
            // Usually a full phone: tell the person instead of doing nothing.
            runOnUiThread {
                shooting = false
                toast(tr("Could not save the photo. Check free storage.", "Не удалось сохранить фото. Проверьте свободное место."))
            }
        } finally {
            img.close()
        }
    }

    private fun newRawFile(): File {
        fileSeq++
        return File(ScanImg.rawDir(this), "r" + System.currentTimeMillis() + "_" + fileSeq + ".jpg")
    }

    private fun onShot(f: File) {
        if (replaceIndex >= 0 && replaceIndex < ScanSession.pages.size) {
            ScanSession.pages[replaceIndex] = ScanPage(f, null, 0, 0)
            setResult(RESULT_OK)
            finish()
            return
        }
        ScanSession.pages.add(ScanPage(f, null, 0, 0))
        updateUi()
        if (mode == 0) goEdit() else if (mode == 2 && ScanSession.pages.size >= 2) goEdit()
    }

    private fun goEdit() {
        if (ScanSession.pages.isEmpty()) return
        if (fromEdit) {
            setResult(RESULT_OK)
            finish()
        } else {
            ScanSession.idMode = mode == 2
            startActivity(Intent(this, ScanEditActivity::class.java))
            finish()
        }
    }

    private fun importPhotos() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "image/*"
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        startActivityForResult(i, 32)
    }

    private var sysUri: Uri? = null

    private fun phoneCamera() {
        try {
            val cv = ContentValues()
            cv.put(MediaStore.Images.Media.DISPLAY_NAME, "InkWave_" + System.currentTimeMillis() + ".jpg")
            cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            val u = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv)
            if (u == null) {
                toast(tr("Could not open the phone camera", "Не получилось открыть камеру телефона"))
                return
            }
            sysUri = u
            val i = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            i.putExtra(MediaStore.EXTRA_OUTPUT, u)
            // Lets the chosen camera app write the full size photo to this one entry (and nothing else).
            i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            i.clipData = android.content.ClipData.newRawUri("InkWave photo", u)
            try {
                startActivityForResult(i, 31)
            } catch (e: Exception) {
                dropPending(u)
                sysUri = null
                toast(tr("Could not open the phone camera", "Не получилось открыть камеру телефона"))
            }
        } catch (e: Exception) {
            sysUri?.let { dropPending(it) }
            sysUri = null
            toast(tr("Could not open the phone camera", "Не получилось открыть камеру телефона"))
        }
    }

    // Removes the empty gallery entry made for a photo that was never taken.
    private fun dropPending(u: Uri) {
        try {
            contentResolver.delete(u, null, null)
        } catch (e: Exception) {
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // The phone camera app can take long enough for this screen to be recreated.
        sysUri?.let { outState.putString("sysUri", it.toString()) }
    }

    private fun copyUri(u: Uri): File? {
        try {
            val f = newRawFile()
            contentResolver.openInputStream(u)?.use { i ->
                FileOutputStream(f).use { o -> i.copyTo(o) }
            }
            return f
        } catch (e: Exception) {
            return null
        }
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req == 31) {
            val u = sysUri
            if (res == RESULT_OK && u != null) {
                val f = copyUri(u)
                if (f != null) {
                    // The photo is safe in InkWave's own storage, so the gallery copy can go.
                    dropPending(u)
                    onShot(f)
                } else {
                    // Could not copy: keep the photo in the gallery rather than lose it.
                    toast(tr("Could not read the photo. It was kept in your gallery.", "Не удалось прочитать фото. Оно сохранено в галерее."))
                }
            } else if (u != null) {
                dropPending(u)
            }
            sysUri = null
        } else if (req == 32) {
            if (res != RESULT_OK || data == null) return
            val list = ArrayList<Uri>()
            val cd = data.clipData
            if (cd != null) {
                for (i in 0 until cd.itemCount) list.add(cd.getItemAt(i).uri)
            } else {
                val u = data.data
                if (u != null) list.add(u)
            }
            Thread {
                val files = ArrayList<File>()
                for (u in list) {
                    val f = copyUri(u)
                    if (f != null) files.add(f)
                }
                runOnUiThread {
                    if (replaceIndex >= 0 && files.isNotEmpty()) {
                        onShot(files[0])
                    } else {
                        for (f in files) ScanSession.pages.add(ScanPage(f, null, 0, 0))
                        updateUi()
                        if (files.isNotEmpty()) goEdit()
                    }
                }
            }.start()
        }
    }
}
