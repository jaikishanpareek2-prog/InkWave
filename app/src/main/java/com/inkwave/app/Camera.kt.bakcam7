package com.inkwave.app

import android.Manifest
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

class CameraActivity : Activity() {
    private lateinit var tv: TextureView
    private lateinit var holder: FrameLayout
    private var cam: CameraDevice? = null
    private var sess: CameraCaptureSession? = null
    private var reader: ImageReader? = null
    private var liveReader: ImageReader? = null
    private var live: LiveDetector? = null
    private var overlay: DocOverlay? = null
    private var thread: HandlerThread? = null
    private var bg: Handler? = null
    private var sensorOri = 90
    private var hasFlash = false
    private var prevSize: Size? = null
    private var flashOn = false
    private var mode = 0
    private var replaceIndex = -1
    private var fromEdit = false
    private var opening = false
    private var shooting = false
    private var problemShown = false
    private var fileSeq = 0
    private var hint: TextView? = null
    private var doneBtn: TextView? = null
    private var flashBtn: TextView? = null
    private var autoBtn: TextView? = null
    private var autoOn = true
    private var accent = SAFFRON
    private var onAccent = INDIGO
    private val chips = ArrayList<TextView>()
    private val dens get() = resources.displayMetrics.density

    private fun d(v: Int): Int = (v * dens).toInt()

    private fun toast(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        replaceIndex = intent.getIntExtra("replace", -1)
        fromEdit = intent.getBooleanExtra("fromEdit", false)
        mode = intent.getIntExtra("mode", 0)
        try {
            val tcfg = ThemeStore.load(this)
            val tc = buildInkColors(tcfg.copy(mode = ThemeMode.DARK), true, false, this)
            accent = tc.primary.toArgb()
            onAccent = tc.onPrimary.toArgb()
        } catch (e: Throwable) {
        }
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        val root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        holder = FrameLayout(this)
        tv = TextureView(this)
        holder.addView(tv, FrameLayout.LayoutParams(MATCH, MATCH, Gravity.CENTER))
        val ov = DocOverlay(this)
        ov.labels = arrayOf(tr("Searching...", "Поиск..."), tr("Document found", "Документ найден"), tr("Ready", "Готово"))
        overlay = ov
        ov.issueLabels = arrayOf("", tr("Hold steady", "Держите ровно"), tr("Too dark, add light", "Слишком темно, добавьте свет"), tr("Glare, tilt a little", "Блик, слегка наклоните"))
        holder.addView(ov, FrameLayout.LayoutParams(MATCH, MATCH, Gravity.CENTER))
        root.addView(holder, FrameLayout.LayoutParams(MATCH, MATCH))
        tv.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                openCamera()
            }

            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean = true
            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
        }

        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        top.setPadding(d(14), d(30), d(14), d(8))
        val close = pill("✕") { finish() }
        top.addView(close, LinearLayout.LayoutParams(d(44), d(44)))
        val hv = TextView(this)
        hv.setTextColor(Color.WHITE)
        hv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        hv.gravity = Gravity.CENTER
        hint = hv
        top.addView(hv, LinearLayout.LayoutParams(0, WRAP, 1f))
        autoOn = getSharedPreferences("inkwave_cam", Context.MODE_PRIVATE).getBoolean("auto", true)
        val ab = pill(autoLabel()) { toggleAuto() }
        autoBtn = ab
        ab.setPadding(d(12), 0, d(12), 0)
        val alp = LinearLayout.LayoutParams(WRAP, d(44))
        alp.setMargins(d(6), 0, d(6), 0)
        top.addView(ab, alp)
        val fl = pill("⚡") { toggleFlash() }
        flashBtn = fl
        top.addView(fl, LinearLayout.LayoutParams(d(44), d(44)))
        root.addView(top, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP))

        val bottom = LinearLayout(this)
        bottom.orientation = LinearLayout.VERTICAL
        bottom.setPadding(d(14), d(10), d(14), d(22))
        bottom.setBackgroundColor(Color.argb(140, 0, 0, 0))
        val modeRow = LinearLayout(this)
        modeRow.orientation = LinearLayout.HORIZONTAL
        modeRow.gravity = Gravity.CENTER
        val names = arrayOf(tr("Single", "Один"), tr("Batch", "Серия"), tr("ID card", "Документ ID"))
        for (i in 0 until 3) {
            val c = TextView(this)
            c.text = names[i]
            c.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            c.gravity = Gravity.CENTER
            c.setPadding(d(14), d(6), d(14), d(6))
            c.setOnClickListener {
                mode = i
                updateUi()
            }
            chips.add(c)
            val lp = LinearLayout.LayoutParams(WRAP, WRAP)
            lp.setMargins(d(4), 0, d(4), 0)
            modeRow.addView(c, lp)
        }
        bottom.addView(modeRow, LinearLayout.LayoutParams(MATCH, WRAP))

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        val imp = pill(tr("Photos", "Фото")) { importPhotos() }
        row.addView(imp, LinearLayout.LayoutParams(0, d(48), 1f))
        val shutter = View(this)
        val sg = GradientDrawable()
        sg.shape = GradientDrawable.OVAL
        sg.setColor(Color.WHITE)
        sg.setStroke(d(5), accent)
        shutter.background = sg
        shutter.setOnClickListener { shoot() }
        row.addView(shutter, LinearLayout.LayoutParams(d(76), d(76)))
        val dn = pill("✓") { goEdit() }
        doneBtn = dn
        row.addView(dn, LinearLayout.LayoutParams(0, d(48), 1f))
        val rp = LinearLayout.LayoutParams(MATCH, WRAP)
        rp.topMargin = d(14)
        bottom.addView(row, rp)
        root.addView(bottom, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM))
        setContentView(root)
        updateUi()
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 21)
        }
    }

    private fun pill(text: String, f: () -> Unit): TextView {
        val t = TextView(this)
        t.text = text
        t.setTextColor(Color.WHITE)
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        t.gravity = Gravity.CENTER
        t.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        val g = GradientDrawable()
        g.setColor(Color.argb(90, 255, 255, 255))
        g.cornerRadius = d(24).toFloat()
        t.background = g
        t.setOnClickListener { f() }
        return t
    }

    private fun updateUi() {
        for (i in 0 until chips.size) {
            val g = GradientDrawable()
            g.cornerRadius = d(16).toFloat()
            if (i == mode) {
                g.setColor(accent)
                chips[i].setTextColor(onAccent)
            } else {
                g.setColor(Color.argb(70, 255, 255, 255))
                chips[i].setTextColor(Color.WHITE)
            }
            chips[i].background = g
        }
        val n = ScanSession.pages.size
        hint?.text = when (mode) {
            0 -> tr("Single scan", "Один документ")
            1 -> tr("Batch: take as many as you like", "Серия: снимай сколько нужно")
            else -> if (n == 0) tr("ID card: front side", "Документ: лицевая сторона") else tr("ID card: back side", "Документ: обратная сторона")
        }
        doneBtn?.text = if (mode != 0 && n > 0) "✓ " + n else ""
        doneBtn?.visibility = if (mode != 0 && n > 0) View.VISIBLE else View.INVISIBLE
        flashBtn?.visibility = if (hasFlash) View.VISIBLE else View.INVISIBLE
        flashBtn?.text = if (flashOn) "⚡ ON" else "⚡"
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
        val lv = LiveDetector { c, st, iss -> overlay?.setTarget(c, st, iss) }
        lv.autoEnabled = autoOn
        lv.onAuto = { runOnUiThread { autoShoot() } }
        lv.start()
        live = lv
        if (tv.isAvailable) openCamera()
    }

    override fun onPause() {
        closeCamera()
        live?.stop()
        live = null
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
        try {
            liveReader?.close()
        } catch (e: Exception) {
        }
        liveReader = null
        overlay?.setTarget(null, 0)
        opening = false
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
        AlertDialog.Builder(this)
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
            .show()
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
            val lv = live
            if (lv != null) {
                try {
                    val ys = map.getOutputSizes(ImageFormat.YUV_420_888)
                    var lb: Size? = null
                    if (ys != null) {
                        for (s in ys) {
                            val cur = lb
                            if (s.width >= 240 && s.width <= 800 && abs(s.width.toFloat() / s.height - ratio) < 0.03f) {
                                if (cur == null || s.width * s.height > cur.width * cur.height) lb = s
                            }
                        }
                    }
                    if (lb != null) {
                        lv.orient = sensorOri
                        val lr = ImageReader.newInstance(lb.width, lb.height, ImageFormat.YUV_420_888, 2)
                        lv.attach(lr)
                        liveReader = lr
                    }
                } catch (e: Exception) {
                    liveReader = null
                }
            }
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
        overlay?.layoutParams = FrameLayout.LayoutParams(tw, th, Gravity.CENTER)
    }

    private fun startPreview(withLive: Boolean = true) {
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
            val lr = if (withLive) liveReader else null
            if (lr != null) req.addTarget(lr.surface)
            val outs = ArrayList<Surface>()
            outs.add(surf)
            outs.add(rd.surface)
            if (lr != null) outs.add(lr.surface)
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
                    if (lr != null && cam != null) {
                        dropLive()
                        startPreview(false)
                    } else {
                        runOnUiThread { showProblem() }
                    }
                }
            }, bg)
        } catch (e: Exception) {
            runOnUiThread { showProblem() }
        }
    }

    private fun dropLive() {
        try {
            liveReader?.close()
        } catch (e: Exception) {
        }
        liveReader = null
        runOnUiThread { overlay?.visibility = View.GONE }
    }

    private fun autoLabel(): String {
        return if (autoOn) tr("Auto: ON", "Авто: ВКЛ") else tr("Auto: OFF", "Авто: ВЫКЛ")
    }

    private fun toggleAuto() {
        autoOn = !autoOn
        getSharedPreferences("inkwave_cam", Context.MODE_PRIVATE).edit().putBoolean("auto", autoOn).apply()
        autoBtn?.text = autoLabel()
        live?.autoEnabled = autoOn
    }

    private fun autoShoot() {
        if (!autoOn || shooting || cam == null) return
        overlay?.pulse()
        shoot()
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
            s.capture(rq.build(), null, bg)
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
            shooting = false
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
            sysUri = u
            val i = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            i.putExtra(MediaStore.EXTRA_OUTPUT, u)
            startActivityForResult(i, 31)
        } catch (e: Exception) {
            toast(tr("Could not open the phone camera", "Не получилось открыть камеру телефона"))
        }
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
                try {
                    contentResolver.delete(u, null, null)
                } catch (e: Exception) {
                }
                if (f != null) onShot(f)
            } else if (u != null) {
                try {
                    contentResolver.delete(u, null, null)
                } catch (e: Exception) {
                }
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
