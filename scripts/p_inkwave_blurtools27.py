import os, sys, shutil, re
# Blur warning for scanned pages + Tools screens in the new InkWave style.
ROOT = os.environ.get("INKWAVE_DIR", os.path.expanduser("~/inkwave-branch"))
SRC = os.path.join(ROOT, "app/src/main/java/com/inkwave/app")
if len(sys.argv) > 1:
    SRC = sys.argv[1]
else:
    try:
        head = open(os.path.join(ROOT, ".git/HEAD")).read().strip()
    except Exception:
        head = ""
    if head != "ref: refs/heads/main":
        print("Not on main. Nothing changed."); sys.exit(1)

def rd(n):
    p = os.path.join(SRC, n)
    return open(p, encoding="utf-8", errors="replace").read() if os.path.exists(p) else None

tools = rd("Tools.kt"); scan = rd("Scan.kt"); se = rd("ScanEdit.kt")
if tools is None or scan is None or se is None:
    print("Tools.kt, Scan.kt or ScanEdit.kt not found. Nothing changed."); sys.exit(1)
orig = {"Tools.kt": tools, "Scan.kt": scan, "ScanEdit.kt": se}
done = []; skipped = []

class Miss(Exception):
    pass

def rep(s, old, new, name):
    if s.count(old) != 1:
        raise Miss(name)
    return s.replace(old, new)

# ---------------- A. Blur warning ----------------
if "BlurCheck" in se:
    skipped.append("blur warning (already done)")
else:
    try:
        sc2 = rep(scan, "    var smart = false\n", "    var smart = false\n    var blur = 0\n    var blurOff = false\n", "ScanPage fields")
        s2 = se
        s2 = rep(s2, "        val needSmart = SmartScan.enabled(this) && !pg.smart && pg.filter == 0\n",
                 "        val needSmart = SmartScan.enabled(this) && !pg.smart && pg.filter == 0\n        val needBlur = SmartScan.enabled(this) && pg.blur == 0\n", "needBlur")
        s2 = rep(s2, "            val bmp = ScanImg.process(snap, 1500, true)\n            ui.post {\n                if (my == token) {\n",
"""            var blurry = 0
            if (needBlur) {
                val rb = ScanImg.decode(snap.raw, 1000)
                if (rb != null) blurry = if (BlurCheck.isBlurry(rb)) 2 else 1
            }
            val bmp = ScanImg.process(snap, 1500, true)
            ui.post {
                if (blurry != 0 && pg.blur == 0) pg.blur = blurry
                if (my == token) {
""", "render")
        s2 = rep(s2, "                val um = undoMsg\n                if (um != null) {\n",
"""                if (pg != null && pg.blur == 2 && !pg.blurOff && SmartScan.enabled(this@ScanEditActivity)) {
                    Column(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 10.dp, end = 10.dp, start = 64.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Ink.colors.bg.copy(alpha = 0.94f))
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        InkText(tr("This page looks a bit blurry", "Эта страница немного размыта"), size = 14, color = Ink.colors.text, maxLines = 2)
                        Spacer(Modifier.height(8.dp))
                        Row {
                            ScChip(tr("Retake", "Переснять"), selected = true, hpad = 12, height = 34) { retake() }
                            Spacer(Modifier.width(8.dp))
                            ScChip(tr("Close", "Закрыть"), hpad = 12, height = 34) {
                                pg.blurOff = true
                                updateSelection()
                            }
                        }
                    }
                }
                val um = undoMsg
                if (um != null) {
""", "warning card")
        scan, se = sc2, s2
        done.append("blur warning")
    except Miss as e:
        skipped.append("blur warning (anchor: %s)" % e)

# ---------------- B. Tools in the new style ----------------
if "inkBuilder" in tools:
    skipped.append("tools style (already done)")
else:
    try:
        t = tools
        # page cards follow the theme
        t = rep(t, "    var num = 0\n    private val p = Paint(Paint.ANTI_ALIAS_FLAG)\n",
                "    var num = 0\n    var cCard = Color.rgb(34, 30, 92)\n    var cRing = AQUA\n    var cOn = INDIGO\n    var cBadge = Color.argb(220, 20, 18, 58)\n    var cBadgeText = Color.WHITE\n    var cLift = SAFFRON\n    private val p = Paint(Paint.ANTI_ALIAS_FLAG)\n", "thumb fields")
        t = rep(t, "        val r = 14f * dp\n", "        val r = 18f * dp\n", "thumb radius")
        t = rep(t, "        p.color = Color.rgb(34, 30, 92)\n", "        p.color = cCard\n", "thumb card")
        t = rep(t, "        p.color = Color.argb(220, 20, 18, 58)\n", "        p.color = cBadge\n", "thumb badge")
        t = rep(t, "        p.color = Color.WHITE\n        p.textSize = 11.5f * dp\n", "        p.color = cBadgeText\n        p.textSize = 11.5f * dp\n", "thumb badge text")
        t = rep(t, "            p.color = SAFFRON\n", "            p.color = cLift\n", "thumb lift")
        t = rep(t, "        if (sel) {\n            p.style = Paint.Style.STROKE\n            p.strokeWidth = 3f * dp\n            p.color = AQUA\n",
                "        if (sel) {\n            p.style = Paint.Style.FILL\n            p.color = Color.argb(46, Color.red(cRing), Color.green(cRing), Color.blue(cRing))\n            c.drawRoundRect(RectF(0f, 0f, w, h), r, r, p)\n            p.style = Paint.Style.STROKE\n            p.strokeWidth = 3.5f * dp\n            p.color = cRing\n", "thumb ring")
        t = rep(t, "            p.color = INDIGO\n", "            p.color = cOn\n", "thumb tick")
        t = rep(t, "            v.lift = (i == dragIdx)\n",
                "            v.lift = (i == dragIdx)\n            v.cCard = palette.surface2\n            v.cRing = palette.primary\n            v.cOn = palette.onPrimary\n            v.cBadge = palette.surface\n            v.cBadgeText = palette.text\n            v.cLift = palette.text\n", "adapter colours")
        # top bar: rounded bottom, count pill
        t = rep(t, "        top.setPadding(d(14), d(12), d(14), d(10))\n        top.setBackgroundColor(palette.surface)\n",
                "        top.setPadding(d(14), d(12), d(14), d(12))\n        val topBg = GradientDrawable()\n        topBg.setColor(palette.surface)\n        val rad = d(26).toFloat()\n        topBg.cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, rad, rad, rad, rad)\n        top.background = topBg\n", "top bar")
        t = rep(t, "        ct.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)\n        countTv = ct\n",
                "        ct.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)\n        ct.setPadding(d(12), d(6), d(12), d(6))\n        val ctBg = GradientDrawable()\n        ctBg.setColor(palette.surface2)\n        ctBg.cornerRadius = d(16).toFloat()\n        ct.background = ctBg\n        ct.visibility = View.GONE\n        countTv = ct\n", "count pill")
        t = rep(t, "        countTv?.text = if (sel > 0) s + \" · \" + sel + \" ✓\" else s\n",
                "        countTv?.text = if (sel > 0) s + \" · \" + sel + \" ✓\" else s\n        countTv?.visibility = View.VISIBLE\n", "count visible")
        # chips and buttons
        t = rep(t, "        bg.setColor(palette.surface2)\n        bg.cornerRadius = d(14).toFloat()\n", "        bg.setColor(palette.surface2)\n        bg.cornerRadius = d(20).toFloat()\n", "chip")
        t = rep(t, "        bg.setColor(palette.primary)\n        bg.cornerRadius = d(16).toFloat()\n", "        bg.setColor(palette.primary)\n        bg.cornerRadius = d(26).toFloat()\n", "big button")
        # grid and bottom bar
        t = rep(t, "        g.horizontalSpacing = d(10)\n        g.verticalSpacing = d(10)\n        g.setPadding(d(14), d(8), d(14), d(8))\n",
                "        g.horizontalSpacing = d(12)\n        g.verticalSpacing = d(12)\n        g.setPadding(d(14), d(12), d(14), d(12))\n", "grid")
        t = rep(t, "        ub.setTextColor(INDIGO)\n", "        ub.setTextColor(palette.onPrimary)\n", "undo text")
        t = rep(t, "        ubg.setColor(SAFFRON)\n        ubg.cornerRadius = d(14).toFloat()\n", "        ubg.setColor(palette.primary)\n        ubg.cornerRadius = d(20).toFloat()\n", "undo banner")
        t = rep(t, "        bar.setPadding(d(12), d(8), d(12), d(12))\n        bar.setBackgroundColor(palette.surface)\n",
                "        bar.setPadding(d(14), d(14), d(14), d(14))\n        val barBg = GradientDrawable()\n        barBg.setColor(palette.surface)\n        val brad = d(26).toFloat()\n        barBg.cornerRadii = floatArrayOf(brad, brad, brad, brad, 0f, 0f, 0f, 0f)\n        bar.background = barBg\n", "bottom bar")
        # dialogs in the same style
        n1 = t.count("AlertDialog.Builder(this)")
        if n1 < 1:
            raise Miss("dialogs")
        t = t.replace("AlertDialog.Builder(this)", "inkBuilder()")
        t, n2 = re.subn(r"(?m)^(\s*)\.show\(\)$", r"\1.inkShow()", t)
        if n2 < 1:
            raise Miss("dialog show")
        helpers = """    private fun inkBuilder(): AlertDialog.Builder {
        val c = palette.surface2
        val lum = Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)
        val th = if (lum > 1275) android.R.style.Theme_Material_Light_Dialog_Alert else android.R.style.Theme_Material_Dialog_Alert
        return AlertDialog.Builder(this, th)
    }

    private fun AlertDialog.Builder.inkShow(): AlertDialog {
        val dlg = create()
        dlg.show()
        try {
            val bg = GradientDrawable()
            bg.setColor(palette.surface2)
            bg.cornerRadius = d(28).toFloat()
            dlg.window?.setBackgroundDrawable(bg)
            dlg.getButton(android.content.DialogInterface.BUTTON_POSITIVE)?.setTextColor(palette.primary)
            dlg.getButton(android.content.DialogInterface.BUTTON_NEGATIVE)?.setTextColor(palette.primary)
            dlg.getButton(android.content.DialogInterface.BUTTON_NEUTRAL)?.setTextColor(palette.primary)
        } catch (e: Throwable) {
        }
        return dlg
    }

"""
        t = rep(t, "    private fun chip(text: String, f: () -> Unit): TextView {\n", helpers + "    private fun chip(text: String, f: () -> Unit): TextView {\n", "helpers")
        tools = t
        done.append("Tools in the new style")
    except Miss as e:
        skipped.append("tools style (anchor: %s)" % e)

blur_new = '''package com.inkwave.app

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min

// Quiet blur check, runs on the phone only. It looks at the middle of the page and says "blurry"
// only when the page has real content (text or drawing) and its edges are soft.
object BlurCheck {
    fun isBlurry(src: Bitmap): Boolean {
        return try {
            val w0 = src.width
            val h0 = src.height
            if (w0 < 120 || h0 < 120) return false
            val cx = (w0 * 0.15f).toInt()
            val cy = (h0 * 0.15f).toInt()
            val crop = Bitmap.createBitmap(src, cx, cy, min(max(60, (w0 * 0.7f).toInt()), w0 - cx), min(max(60, (h0 * 0.7f).toInt()), h0 - cy))
            val sc = min(1f, 900f / max(crop.width, crop.height))
            val sm = if (sc < 1f) Bitmap.createScaledBitmap(crop, max(16, (crop.width * sc).toInt()), max(16, (crop.height * sc).toInt()), true) else crop
            val w = sm.width
            val h = sm.height
            val px = IntArray(w * h)
            sm.getPixels(px, 0, w, 0, 0, w, h)
            val g = FloatArray(w * h)
            var mean = 0.0
            for (i in px.indices) {
                val p = px[i]
                val v = 0.299f * ((p shr 16) and 255) + 0.587f * ((p shr 8) and 255) + 0.114f * (p and 255)
                g[i] = v
                mean += v
            }
            mean /= px.size
            var varSum = 0.0
            for (i in g.indices) {
                val d = g[i] - mean
                varSum += d * d
            }
            val std2 = varSum / px.size
            if (std2 < 400.0) return false
            var s1 = 0.0
            var s2 = 0.0
            var n = 0
            for (y in 1 until h - 1) {
                for (x in 1 until w - 1) {
                    val i = y * w + x
                    val l = 4f * g[i] - g[i - 1] - g[i + 1] - g[i - w] - g[i + w]
                    s1 += l
                    s2 += l * l
                    n++
                }
            }
            if (n == 0) return false
            val m = s1 / n
            val lapVar = s2 / n - m * m
            lapVar / std2 < 0.45
        } catch (e: Throwable) {
            false
        }
    }
}
'''
bp = os.path.join(SRC, "BlurCheck.kt")
need_blur_file = ("BlurCheck" in se) and not os.path.exists(bp)

if not done:
    print("Nothing to do. " + "; ".join(skipped)); sys.exit(1)

bk = os.path.expanduser("~/iw-backups/blurtools27")
os.makedirs(bk, exist_ok=True)
for n, s in orig.items():
    shutil.copy(os.path.join(SRC, n), os.path.join(bk, n))
open(os.path.join(SRC, "Tools.kt"), "w", encoding="utf-8").write(tools)
open(os.path.join(SRC, "Scan.kt"), "w", encoding="utf-8").write(scan)
open(os.path.join(SRC, "ScanEdit.kt"), "w", encoding="utf-8").write(se)
if need_blur_file:
    open(bp, "w", encoding="utf-8").write(blur_new)
print("Done: " + ", ".join(done) + ".")
if skipped:
    print("Skipped: " + "; ".join(skipped))
print("Undo: cp ~/iw-backups/blurtools27/*.kt " + SRC + "/ && rm -f " + bp)
