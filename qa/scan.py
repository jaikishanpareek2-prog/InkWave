#!/usr/bin/env python3
"""Reads the source files and lists things that look wrong. Writes qa-static.md. Never fails the build."""
import collections
import hashlib
import pathlib
import re
import sys

ROOT = pathlib.Path(".")
SRC = [p for d in ("app/src", "core/src") for p in (ROOT / d).rglob("*.kt")]
MAIN = [p for p in SRC if "/test" not in str(p) and "androidTest" not in str(p)]
TXT = {p: p.read_text(encoding="utf-8", errors="replace") for p in SRC}
F = collections.defaultdict(list)  # section -> list of "file:line  text"

def add(section, p, line, text):
    F[section].append("%s:%d  %s" % (p, line, text.strip()[:200]))

def lines(p):
    return TXT[p].splitlines()

# 1. words for features that no longer exist
STALE = ["Coming soon", "Скоро будет", "Moving shapes", "Settings tiles", "TensorFlow Lite", "Scan card shape", "Hero card"]
for p in MAIN:
    for i, l in enumerate(lines(p), 1):
        for s in STALE:
            if re.search(r'"[^"]*' + re.escape(s) + r'[^"]*"', l):
                add("Old words still shown to the user", p, i, l)

# 2. English and Russian text
TR = re.compile(r'\btr\(\s*"((?:[^"\\]|\\.)*)"\s*,\s*"((?:[^"\\]|\\.)*)"\s*\)')
CYR = re.compile("[А-Яа-яЁё]")
LAT = re.compile("[A-Za-z]{3,}")
BRAND = re.compile(r"InkWave|OCR|PDF|WebDAV|Nextcloud|Google|Drive|OLED|QR|Word|Excel|GPL|LiteRT|OpenCV|Tesseract|ZXing|PNG|JPG|JPEG|A4|ID|URL|Wi-Fi|CSV|TXT|HTML|ZIP|PIN")
n_tr = 0
for p in MAIN:
    for i, l in enumerate(lines(p), 1):
        for m in TR.finditer(l):
            n_tr += 1
            en, ru = m.group(1), m.group(2)
            if not ru.strip():
                add("English or Russian text is empty", p, i, l)
            elif en == ru and LAT.search(re.sub(r"\bdpi\b|\bPDF\b", "", BRAND.sub("", en))):
                add("Russian text is the same as English", p, i, en)
            elif CYR.search(en):
                add("English text contains Russian letters", p, i, en)
            elif not CYR.search(ru) and LAT.search(BRAND.sub("", ru)) and len(ru) > 3:
                add("Russian text has no Russian letters", p, i, ru)
for p in MAIN:
    for i, l in enumerate(lines(p), 1):
        if "tr(" in l or "Log." in l or "//" in l.split('"')[0]:
            continue
        m = re.search(r'(?:Toast\.makeText\([^"]*|InkText\(\s*)"([^"$]*[A-Za-z]{3,}[ ][A-Za-z]{2,}[^"$]*)"', l)
        if m:
            add("Visible text that is not translated (not inside tr)", p, i, l)

# 3. screens
man = "\n".join(m.read_text(encoding="utf-8") for m in (ROOT / "app/src").rglob("AndroidManifest.xml"))
in_man = set(re.findall(r'android:name="\.?([A-Za-z0-9_.]+)"', man))
declared = {}
for p in MAIN:
    for m in re.finditer(r"class\s+(\w+)\s*(?:\([^)]*\))?\s*:\s*(?:\w+\.)*(ComponentActivity|Activity|AppCompatActivity|FragmentActivity)\b", TXT[p]):
        declared[m.group(1)] = p
for n, p in declared.items():
    if n not in in_man:
        add("Screens missing from the manifest (would crash when opened)", p, 1, n)
for n in re.findall(r'<activity[^>]*android:name="\.([A-Za-z0-9_]+)"', man):
    if n not in declared:
        add("Manifest lists a screen that has no class", pathlib.Path("app/src/main/AndroidManifest.xml"), 1, n)

# 4. icons drawn the same way
g = TXT.get(ROOT / "app/src/main/java/com/inkwave/app/Theme.kt", "")
bodies = {}
for m in re.finditer(r"\n\s{12}(\d+) -> \{(.*?)\n\s{12}\}", g, re.S):
    body = re.sub(r"\s+", " ", re.sub(r"//[^\n]*", "", m.group(2))).strip()
    if len(body) > 40:
        bodies.setdefault(hashlib.md5(body.encode()).hexdigest(), []).append(m.group(1))
for ids in bodies.values():
    if len(ids) > 1:
        add("Tool icons that are drawn exactly the same", ROOT / "Theme.kt", 1, "tool numbers " + ", ".join(ids))

# 5. code nobody uses
everything = "\n".join(TXT.values()) + man
for p in MAIN:
    for m in re.finditer(r"^(?:@Composable\s+)?(?:internal\s+|private\s+)?(?:data\s+|enum\s+|sealed\s+)?(?:class|object|interface|fun)\s+(?:<[^>]*>\s*)?(?:[A-Za-z0-9_.]+\.)?(\w+)", TXT[p], re.M):
        n = m.group(1)
        if n in in_man or re.search(r"(Activity|Service|Receiver|Provider|Widget|Test)$", n) or len(n) < 5 or n in ("main", "toString", "equals", "hashCode"):
            continue
        if len(re.findall(r"\b" + re.escape(n) + r"\b", everything)) <= 1:
            line = TXT[p][: m.start()].count("\n") + 1
            add("Code that nothing seems to use", p, line, n)

# 6. size and leftovers
for p in MAIN:
    n = len(lines(p))
    if n > 900:
        add("Very large files (hard to check and fix)", p, 1, "%d lines" % n)
    for i, l in enumerate(lines(p), 1):
        if re.search(r"\b(TODO|FIXME|HACK|XXX)\b", l):
            add("Notes left in the code (TODO, FIXME)", p, i, l)
        if re.search(r"printStackTrace\(\)|catch \(e: Exception\) \{\s*\}", l):
            add("Errors swallowed without a note", p, i, l)

# 7. unused resource strings
for sx in (ROOT / "app/src").rglob("values*/strings.xml"):
    for name in re.findall(r'<string name="([^"]+)"', sx.read_text(encoding="utf-8")):
        xml_use = "".join(x.read_text(encoding="utf-8", errors="ignore") for x in (ROOT / "app/src").rglob("*.xml") if "values" not in str(x))
        if len(re.findall(r"\b" + re.escape(name) + r"\b", everything + xml_use)) == 0:
            add("Strings in strings.xml that nothing uses", sx, 1, name)

order = ["Screens missing from the manifest (would crash when opened)", "Manifest lists a screen that has no class",
         "Old words still shown to the user", "English or Russian text is empty", "Russian text is the same as English",
         "English text contains Russian letters", "Russian text has no Russian letters",
         "Visible text that is not translated (not inside tr)", "Tool icons that are drawn exactly the same",
         "Code that nothing seems to use", "Errors swallowed without a note", "Very large files (hard to check and fix)",
         "Notes left in the code (TODO, FIXME)", "Strings in strings.xml that nothing uses"]
out = ["# Source scan", "", "Checked %d Kotlin files and %d translated texts." % (len(SRC), n_tr), ""]
out.append("| What was looked for | Found |")
out.append("|---|---|")
for s in order:
    out.append("| %s | %d |" % (s, len(F.get(s, []))))
out.append("")
for s in order:
    if F.get(s):
        out.append("## " + s)
        out.append("")
        for x in F[s][:60]:
            out.append("- " + x)
        if len(F[s]) > 60:
            out.append("- ... and %d more" % (len(F[s]) - 60))
        out.append("")
pathlib.Path("qa-static.md").write_text("\n".join(out), encoding="utf-8")
print("\n".join(out[:20]))
