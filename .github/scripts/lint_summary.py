import os, re, sys
import xml.etree.ElementTree as ET
from collections import OrderedDict

SRC = "app/build/reports/lint-results-fullDebug.xml"
OUT = "lint-summary.txt"
QUIET = {"GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable", "OldTargetApi", "UnusedResources", "IconLauncherShape", "MonochromeLauncherIcon", "ObsoleteLintCustomCheck"}
RANK = {"Fatal": 0, "Error": 1, "Warning": 2, "Informational": 3}

def short(p):
    p = p or ""
    i = p.find("com/inkwave/app/")
    if i >= 0:
        return p[i + len("com/inkwave/app/"):]
    return p.split("/")[-1] if "/" in p else p

lines = []
if not os.path.exists(SRC):
    lines.append("No lint result was made. Open the GitHub run log and send me the last 40 lines.")
    open(OUT, "w", encoding="utf-8").write("\n".join(lines) + "\n")
    sys.exit(0)

root = ET.parse(SRC).getroot()
issues = []
for it in root.findall("issue"):
    loc = it.find("location")
    issues.append({
        "id": it.get("id", "?"),
        "sev": it.get("severity", "Warning"),
        "cat": it.get("category", ""),
        "msg": (it.get("message", "") or "").replace("\n", " ")[:170],
        "file": short(loc.get("file") if loc is not None else ""),
        "line": loc.get("line") if loc is not None else "",
    })

count = {}
for i in issues:
    count[i["sev"]] = count.get(i["sev"], 0) + 1
lines.append("INKWAVE PROBLEM REPORT (Android Lint)")
lines.append("Total: " + str(len(issues)) + "  " + "  ".join(k + " " + str(v) for k, v in sorted(count.items(), key=lambda kv: RANK.get(kv[0], 9))))
lines.append("")

serious = [i for i in issues if i["sev"] in ("Fatal", "Error")]
lines.append("== SERIOUS (errors, may crash or break) ==")
if not serious:
    lines.append("None found.")
for i in serious[:80]:
    lines.append("[" + i["id"] + "] " + i["file"] + ":" + str(i["line"]) + "  " + i["msg"])
if len(serious) > 80:
    lines.append("... and " + str(len(serious) - 80) + " more")
lines.append("")

groups = OrderedDict()
for i in issues:
    if i["sev"] in ("Fatal", "Error") or i["id"] in QUIET:
        continue
    groups.setdefault(i["id"], []).append(i)
order = sorted(groups.items(), key=lambda kv: (-len(kv[1]), kv[0]))
lines.append("== WARNINGS grouped by kind (most frequent first) ==")
for gid, items in order[:45]:
    lines.append("")
    lines.append("# " + gid + " (" + str(len(items)) + ")  " + items[0]["cat"])
    lines.append("  " + items[0]["msg"])
    for it in items[:3]:
        lines.append("  at " + it["file"] + ":" + str(it["line"]))
lines.append("")
quiet = {}
for i in issues:
    if i["id"] in QUIET:
        quiet[i["id"]] = quiet.get(i["id"], 0) + 1
if quiet:
    lines.append("== Quiet notes (counts only) ==")
    for k, v in sorted(quiet.items()):
        lines.append(k + ": " + str(v))
text = "\n".join(lines) + "\n"
open(OUT, "w", encoding="utf-8").write(text)
print(text[:6000])
