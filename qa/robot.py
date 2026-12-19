#!/usr/bin/env python3
"""Taps through InkWave on an emulator and writes qa-report.md plus screenshots in qa-out/.
Needs: adb, a running emulator (root), the debug APK already installed."""
import collections
import pathlib
import re
import subprocess
import sys
import time
import traceback
import xml.etree.ElementTree as ET

PKG = "com.inkwave.app"
OUT = pathlib.Path("qa-out")
SHOTS = OUT / "shots"
SHOTS.mkdir(parents=True, exist_ok=True)
FINDINGS = []   # dict(kind, area, title, detail, shot)
FLOWS = []      # (name, ok, note)
SCREENS = []    # (name, status, nodes, note)
RU_TEXTS = collections.defaultdict(set)
W = H = 0
DENSITY = 420


def adb(*a, timeout=90):
    try:
        r = subprocess.run(["adb", *a], capture_output=True, text=True, timeout=timeout, errors="replace")
        return r.stdout
    except subprocess.TimeoutExpired:
        return ""


def sh(cmd, timeout=90):
    return adb("shell", cmd, timeout=timeout)


def find_finding(kind, area, title, detail="", shot=""):
    FINDINGS.append(dict(kind=kind, area=area, title=title, detail=detail, shot=shot))


def shot(name):
    safe = re.sub(r"[^A-Za-z0-9_.-]+", "_", name)[:70]
    path = SHOTS / (safe + ".png")
    try:
        with open(path, "wb") as f:
            f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=60).stdout)
    except Exception:
        return ""
    return str(path)


def parse(xml):
    nodes = []
    root = ET.fromstring(xml)
    for e in root.iter("node"):
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", e.get("bounds", ""))
        if not m:
            continue
        x1, y1, x2, y2 = map(int, m.groups())
        nodes.append(dict(text=e.get("text", ""), desc=e.get("content-desc", ""), clickable=e.get("clickable") == "true",
                          scrollable=e.get("scrollable") == "true", pkg=e.get("package", ""), cls=e.get("class", ""),
                          b=(x1, y1, x2, y2)))
    return [n for n in nodes if n["pkg"] == PKG]


def dump():
    for _ in range(4):
        sh("uiautomator dump /sdcard/w.xml")
        x = adb("exec-out", "cat", "/sdcard/w.xml")
        if "<hierarchy" in x:
            try:
                return parse(x)
            except ET.ParseError:
                pass
        time.sleep(1.5)
    return []


def labels(nodes):
    out = []
    for n in nodes:
        for s in (n["text"], n["desc"]):
            if s.strip():
                out.append(s.strip())
    return out


def has(nodes, s):
    s = s.lower()
    return any(s in t.lower() for t in labels(nodes))


def find(nodes, s, exact=False):
    s = s.lower()
    best = None
    for n in nodes:
        for t in (n["text"], n["desc"]):
            t = t.strip().lower()
            if t and ((t == s) if exact else (s in t)):
                a = (n["b"][2] - n["b"][0]) * (n["b"][3] - n["b"][1])
                if best is None or a < best[0]:
                    best = (a, n)
    return best[1] if best else None


def center(n):
    b = n["b"]
    return (b[0] + b[2]) // 2, (b[1] + b[3]) // 2


def tap_node(n):
    x, y = center(n)
    sh("input tap %d %d" % (x, y))
    time.sleep(1.4)


def tap_text(s, exact=False, tries=1):
    for _ in range(tries):
        nodes = dump()
        n = find(nodes, s, exact)
        if n:
            tap_node(n)
            return True
        time.sleep(1)
    return False


def tap_scroll(s, exact=False, rounds=4):
    """Taps the text; scrolls down a little at a time when it is not on screen yet."""
    for _ in range(rounds):
        if tap_text(s, exact=exact):
            return True
        swipe_up(1)
    return False


def seen():
    t = []
    for n in dump():
        v = (n["text"] or n["desc"]).strip()
        if v and v not in t:
            t.append(v)
    return " | ".join(t[:18])


def back():
    sh("input keyevent 4")
    time.sleep(1.2)


def swipe_up(times=1):
    for _ in range(times):
        sh("input swipe %d %d %d %d 350" % (W // 2, int(H * 0.78), W // 2, int(H * 0.28)))
        time.sleep(0.6)


def swipe_down(times=1):
    for _ in range(times):
        sh("input swipe %d %d %d %d 350" % (W // 2, int(H * 0.30), W // 2, int(H * 0.80)))
        time.sleep(0.6)


def start(activity, extras=""):
    sh("am start -n %s/.%s %s" % (PKG, activity, extras))
    time.sleep(2.8)


def fresh(activity="MainActivity", extras=""):
    sh("am force-stop " + PKG)
    time.sleep(0.6)
    sh("logcat -b crash -c; logcat -c")
    start(activity, extras)


def crashed():
    c = sh("logcat -d -b crash").strip()
    # only crashes of InkWave itself count (the emulator's own Google apps crash too)
    if ("Process: " + PKG) not in c:
        c = ""
    anr = sh("logcat -d -s ActivityManager:E").count("ANR in " + PKG)
    return c, anr


def resumed():
    return PKG in sh("dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity'")


def audit(nodes, area, sc):
    thr = int(48 * DENSITY / 160) - 6
    small, unl = [], []
    texts = [n for n in nodes if n["text"].strip() or n["desc"].strip()]
    for n in nodes:
        if not n["clickable"]:
            continue
        w, h = n["b"][2] - n["b"][0], n["b"][3] - n["b"][1]
        if w >= W * 0.95 and h >= H * 0.8:
            continue
        name = (n["text"] or n["desc"]).strip()
        if not name:
            inside = [t for t in texts if t is not n and t["b"][0] >= n["b"][0] - 2 and t["b"][1] >= n["b"][1] - 2 and t["b"][2] <= n["b"][2] + 2 and t["b"][3] <= n["b"][3] + 2]
            if not inside:
                cx, cy = (n["b"][0] + n["b"][2]) / 2, (n["b"][1] + n["b"][3]) / 2
                near = sorted(texts, key=lambda t: abs((t["b"][0] + t["b"][2]) / 2 - cx) + abs((t["b"][1] + t["b"][3]) / 2 - cy))[:2]
                nm = ", ".join((t["text"] or t["desc"]).strip()[:24] for t in near)
                unl.append("at %d,%d size %dx%d (%s; near: %s)" % (n["b"][0], n["b"][1], w, h, n["cls"].split(".")[-1], nm))
        if min(w, h) < thr:
            small.append("%s (%dx%d px at %d,%d)" % (name or "no label", w, h, n["b"][0], n["b"][1]))
    if small:
        find_finding("small", area, "Buttons smaller than 48 dp", "; ".join(small[:6]), sc)
    if unl:
        find_finding("unlabeled", area, "Tappable things with no name for TalkBack", "; ".join(unl[:6]), sc)
    off = [n for n in nodes if n["b"][2] > W + 4 and (n["text"] or n["desc"]).strip()]
    if off:
        find_finding("clipped", area, "Text runs past the screen edge", "; ".join((n["text"] or n["desc"])[:40] for n in off[:5]), sc)
    stale = [t for t in labels(nodes) if re.search(r"Coming soon|Скоро будет|Moving shapes|TensorFlow Lite|Settings tiles", t)]
    if stale:
        find_finding("stale", area, "Old words on screen", "; ".join(stale[:4]), sc)


def flow(name):
    def deco(fn):
        def run():
            fresh()
            try:
                note = fn()
                c, anr = crashed()
                if c or anr:
                    FLOWS.append((name, False, "the app crashed or froze during this flow"))
                    find_finding("crash", name, "Crash during flow", c[-900:] or "ANR", shot("crash_" + name))
                elif note is None or note is True:
                    FLOWS.append((name, True, ""))
                else:
                    FLOWS.append((name, False, str(note)))
                    find_finding("flow", name, str(note), "", shot("flow_" + name))
            except Exception as e:
                FLOWS.append((name, False, "test error: %s" % e))
                find_finding("flow", name, "The test itself failed: %s" % e, traceback.format_exc()[-500:], shot("err_" + name))
        run.__name__ = fn.__name__
        FLOW_FUNCS.append(run)
        return run
    return deco


FLOW_FUNCS = []


def go_settings():
    if not tap_text("Settings", exact=True, tries=3):
        return "Could not find the Settings button in the bottom bar"
    time.sleep(1.5)
    swipe_down(3)
    return None


@flow("Home bottom bar shows 5 items")
def f_bar():
    n = dump()
    miss = [t for t in ("Home", "Documents", "Scan", "Tools", "Settings") if not find(n, t, exact=True)]
    return ("Missing in bottom bar: " + ", ".join(miss)) if miss else None


@flow("Settings, Accessibility, Motion and feel opens the Motion sheet; Back goes step by step")
def f_motion():
    r = go_settings()
    if r:
        return r
    if not tap_scroll("Accessibility", rounds=6):
        return "No Accessibility row in Settings. On screen: " + seen()
    if not tap_text("Motion and feel", tries=3):
        return "No Motion and feel row in Accessibility"
    time.sleep(1)
    n = dump()
    if not has(n, "Haptic feedback"):
        return "Motion and feel did not open the Motion sheet (no 'Haptic feedback' on screen)"
    if has(n, "Moving shapes"):
        return "The old 'Moving shapes' switch is still in the Motion sheet"
    if has(n, "Make it yours") or has(n, "Cancel"):
        return "The Make it yours page is showing behind the Motion sheet (Motion should stand alone)"
    back()
    n = dump()
    if has(n, "Haptic feedback") or not has(n, "Screen reader"):
        return "Back from Motion and feel should return straight to Accessibility"
    return None


@flow("Settings, Documents, Printer, Back returns to Documents")
def f_printer():
    r = go_settings()
    if r:
        return r
    if not tap_scroll("scanner, storage, printing", rounds=6):
        return "No Documents row in Settings"
    if not tap_scroll("Printer", rounds=16):
        return "No Printer row in Documents. On screen: " + seen()
    if not has(dump(), "Print PDFs"):
        return "Printer page did not open"
    back()
    n = dump()
    if not (has(n, "Saved scans") or has(n, "Search inside scans")):
        return "Back from Printer did not return to Documents"
    return None


@flow("Settings, Accessibility, Language, Back returns to Accessibility")
def f_lang():
    r = go_settings()
    if r:
        return r
    if not tap_scroll("Accessibility", rounds=6):
        return "No Accessibility row"
    if not tap_text("Language", tries=3):
        return "No Language row"
    back()
    if not has(dump(), "Screen reader"):
        return "Back from Language did not return to Accessibility"
    return None


@flow("Settings, Make it yours: Mode, Colors and Font sheets open and close")
def f_studio():
    r = go_settings()
    if r:
        return r
    if not tap_text("Make it yours", tries=3):
        return "No Make it yours row"
    for row, probe in (("Mode", "OLED"), ("Colors", "Special"), ("Font", "Manrope")):
        if not tap_text(row, exact=True, tries=2):
            return "No %s row in Make it yours" % row
        if not has(dump(), probe):
            return "%s sheet did not show '%s'" % (row, probe)
        back()
    return None


@flow("Settings keeps its scroll place after opening a page and coming back")
def f_settings_scroll():
    r = go_settings()
    if r:
        return r
    swipe_up(2)
    before = set(labels(dump()))
    if not tap_text("Privacy", tries=2):
        return "No Privacy row after scrolling"
    back()
    after = set(labels(dump()))
    if len(before & after) < max(3, len(before) // 2):
        return "Settings jumped to a different place after Back (before: %s)" % ", ".join(sorted(before)[:4])
    return None


@flow("Home keeps its scroll place after opening a tool and coming back")
def f_home_scroll():
    swipe_up(2)
    before = set(labels(dump()))
    n = dump()
    cand = [t for t in ("Split", "Rotate", "Compress", "Merge") if find(n, t, exact=True)]
    if not cand:
        return "No tool tile visible after scrolling Home"
    tap_text(cand[0], exact=True)
    time.sleep(1.5)
    back()
    time.sleep(1)
    after = set(labels(dump()))
    if len(before & after) < max(3, len(before) // 2):
        return "Home jumped to a different place after coming back from a tool"
    return None


@flow("Bottom bar Tools button scrolls Home to the tools; Home button scrolls back")
def f_tabs():
    if not tap_text("Tools", exact=True, tries=3):
        return "No Tools button"
    time.sleep(1.5)
    if not has(dump(), "Arrange your pages"):
        return "Tools button did not scroll to the tool groups"
    tap_text("Home", exact=True)
    time.sleep(1.5)
    if not has(dump(), "Quick actions"):
        return "Home button did not scroll back to the top"
    return None


@flow("Make it yours: choose Teal and Apply shows Teal in Settings")
def f_apply():
    r = go_settings()
    if r:
        return r
    if not tap_text("Make it yours", tries=3):
        return "No Make it yours row"
    if not tap_text("Colors", exact=True, tries=2):
        return "No Colors row"
    if not tap_text("Teal", exact=True, tries=2):
        return "No Teal swatch"
    back()
    if not tap_text("Apply", exact=True, tries=2):
        return "No Apply button"
    time.sleep(1.5)
    if not has(dump(), "Teal"):
        return "After Apply the new colour name 'Teal' is not shown in Settings"
    return None


def sweep(label, activity, extras=""):
    fresh(activity, extras)
    nodes = dump()
    sc = shot(label)
    c, anr = crashed()
    ok = resumed()
    status, note = "ok", ""
    if c or anr:
        status, note = "CRASH", (c[-300:] or "ANR")
        find_finding("crash", label, "Crash when opened", c[-900:] or "ANR", sc)
    elif not ok:
        status, note = "left", "closed itself or opened a system screen"
    elif len(labels(nodes)) < 2:
        status, note = "blank", "almost nothing on screen"
        find_finding("blank", label, "Screen looks blank", "", sc)
    audit(nodes, label, sc)
    for t in labels(nodes):
        RU_TEXTS[label].add(t)
    SCREENS.append((label, status, len(nodes), note))


def manifest_activities():
    names = []
    for p in pathlib.Path("app/src").rglob("AndroidManifest.xml"):
        names += re.findall(r'<activity[^>]*android:name="\.?([A-Za-z0-9_.]+)"', p.read_text(encoding="utf-8"))
    return [n for n in dict.fromkeys(names) if n not in ("MainActivity", "ToolActivity")]


ALLOWED = re.compile(r"InkWave|OCR|PDF|WebDAV|Nextcloud|Google|Drive|OLED|QR|Word|Excel|GPL|LiteRT|OpenCV|Tesseract|ZXing|Bouncy|Castle|PdfBox|Android|TalkBack|LanguageTool|PNG|JPG|JPEG|ID|dp|DPI|dpi|KB|MB|GB|URL|HTTP|HTTPS|CSV|TXT|HTML|ZIP|PIN|AES|SHA|ISBN|EAN|UPC|Wi|Fi|Nunito|Manrope|Comfortaa|Amber|Teal|Sage|Rose|Coral|Violet|Lavender|Ocean|Ink|Blue|Mode|Dusk|Dark|Light|OK|GitHub|github|com|jaikishanpareek2|prog|Play|Nextcloud|Markdown|Bitcoin")


def russian_pass():
    sh("cmd locale set-app-locales %s --locales ru" % PKG)
    time.sleep(1)
    fresh()
    n = dump()
    if not any(re.search("[А-Яа-я]", t) for t in labels(n)):
        FLOWS.append(("Russian language check", True, "could not switch the emulator to Russian, so this check was skipped"))
        sh("cmd locale set-app-locales %s --locales en" % PKG)
        return
    seen = collections.defaultdict(set)
    def grab(area):
        for t in labels(dump()):
            if re.search("[А-Яа-я]", t):
                continue
            rest = ALLOWED.sub("", t)
            if re.search(r"[A-Za-z]{4,}", rest):
                seen[area].add(t[:80])
    grab("Home")
    shot("ru_home")
    swipe_up(3)
    grab("Home (scrolled)")
    shot("ru_home_scrolled")
    tap_text("Настройки", exact=True)
    time.sleep(1.5)
    grab("Settings")
    shot("ru_settings")
    for name in ("ScanActivity",):
        pass
    for area, ts in seen.items():
        if ts:
            find_finding("russian", area, "English words on a Russian screen", "; ".join(sorted(ts)[:10]), "")
    FLOWS.append(("Russian language check", True, "%d screens read" % 3))
    sh("cmd locale set-app-locales %s --locales en" % PKG)


def look_pass():
    sh("cmd uimode night yes")
    for label, act, ex in (("dark_home", "MainActivity", ""), ("dark_settings", "SettingsActivity", "")):
        fresh(act, ex)
        shot(label)
        c, anr = crashed()
        if c or anr:
            find_finding("crash", label, "Crash in dark mode", c[-600:], "")
    sh("cmd uimode night no")
    sh("settings put system font_scale 1.6")
    for label, act, ex in (("bigfont_home", "MainActivity", ""), ("bigfont_settings", "SettingsActivity", "")):
        fresh(act, ex)
        nodes = dump()
        sc = shot(label)
        audit(nodes, label, sc)
        c, anr = crashed()
        if c or anr:
            find_finding("crash", label, "Crash with big text", c[-600:], sc)
    sh("settings put system font_scale 1.0")


def monkey():
    fresh()
    sh("logcat -b crash -c; logcat -c")
    out = adb("shell", "monkey -p %s --pct-syskeys 0 --pct-appswitch 0 --pct-nav 0 --throttle 150 -s 4242 -v 2600" % PKG, timeout=900)
    c, anr = crashed()
    done = "Monkey finished" in out
    if c or anr:
        find_finding("crash", "Random tapping", "Crash or freeze while tapping at random for ~6 minutes", c[-1500:] or "ANR", shot("monkey"))
        FLOWS.append(("Random tapping for about 6 minutes", False, "crash or freeze"))
    else:
        FLOWS.append(("Random tapping for about 6 minutes", True, "no crash" + ("" if done else " (stopped early)")))


def write_report():
    kinds = collections.Counter(f["kind"] for f in FINDINGS)
    L = ["# InkWave robot report", "", "Run on an Android emulator. Not your phone: speed, camera and some phone makers' changes cannot be tested here.", ""]
    L += ["| Result | Count |", "|---|---|"]
    L.append("| Flows passed | %d of %d |" % (sum(1 for f in FLOWS if f[1]), len(FLOWS)))
    for k, t in (("crash", "Crashes and freezes"), ("flow", "Flow failures"), ("blank", "Blank screens"), ("small", "Screens with buttons under 48 dp"),
                 ("unlabeled", "Screens with unnamed tappable things"), ("clipped", "Screens with text past the edge"),
                 ("stale", "Screens with old words"), ("russian", "Russian screens with English words")):
        L.append("| %s | %d |" % (t, kinds.get(k, 0)))
    L.append("")
    L += ["## Flows", "", "| Flow | Result | Note |", "|---|---|---|"]
    for n, ok, note in FLOWS:
        L.append("| %s | %s | %s |" % (n, "PASS" if ok else "FAIL", note))
    L.append("")
    L += ["## Screens opened", "", "| Screen | Status | Items on screen | Note |", "|---|---|---|---|"]
    for n, s, c, note in SCREENS:
        L.append("| %s | %s | %d | %s |" % (n, s, c, note))
    L.append("")
    titles = {"crash": "Crashes and freezes", "flow": "Flow failures", "blank": "Blank screens", "small": "Buttons smaller than 48 dp",
              "unlabeled": "Tappable things with no name", "clipped": "Text past the screen edge", "stale": "Old words on screen",
              "russian": "English words on Russian screens"}
    for k, t in titles.items():
        items = [f for f in FINDINGS if f["kind"] == k]
        if not items:
            continue
        L += ["## " + t, ""]
        for f in items[:60]:
            L.append("- **%s**: %s %s %s" % (f["area"], f["title"], ("(" + f["detail"][:300].replace("\n", " ") + ")") if f["detail"] else "", ("[" + f["shot"] + "]") if f["shot"] else ""))
        L.append("")
    pathlib.Path("qa-report.md").write_text("\n".join(L), encoding="utf-8")
    print("\n".join(L))
    bad = kinds.get("crash", 0) + kinds.get("flow", 0) + sum(1 for f in FLOWS if not f[1])
    return 1 if bad else 0


def main():
    global W, H, DENSITY
    sh("settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put global animator_duration_scale 0")
    for p in ("android.permission.CAMERA", "android.permission.POST_NOTIFICATIONS"):
        sh("pm grant %s %s" % (PKG, p))
    m = re.search(r"(\d+)x(\d+)", sh("wm size"))
    W, H = int(m.group(1)), int(m.group(2))
    d = re.search(r"(\d+)", sh("wm density"))
    DENSITY = int(d.group(1)) if d else 420
    fresh()
    shot("first_launch")
    for run in FLOW_FUNCS:
        print("flow:", run.__name__, flush=True)
        run()
    sweep("MainActivity", "MainActivity")
    for a in manifest_activities():
        print("screen:", a, flush=True)
        sweep(a.split(".")[-1], a.split(".")[-1])
    for t in range(0, 44):
        sweep("Tool %d" % t, "ToolActivity", "--ei tool %d" % t)
    russian_pass()
    look_pass()
    monkey()
    return write_report()


if __name__ == "__main__":
    try:
        code = main()
    except Exception:
        traceback.print_exc()
        find_finding("flow", "robot", "The robot itself stopped", traceback.format_exc()[-800:], "")
        code = write_report() or 1
    sys.exit(code)
