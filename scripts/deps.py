#!/usr/bin/env python3
"""Dependency record tools.
  deps.py list    print the declared libraries
  deps.py check   fail when a declared library or bundled file is not recorded in docs/DEPENDENCIES.md
  deps.py sbom-resolved F T  write a CycloneDX SBOM with every resolved library (direct and transitive) from a Gradle dependency tree T
  deps.py sbom F  write a CycloneDX software bill of materials (direct libraries only) to F
"""
import hashlib, json, os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
GRADLE = ["app/build.gradle.kts", "core/build.gradle.kts"]
DOC = os.path.join(ROOT, "docs", "DEPENDENCIES.md")


def declared():
    out = []
    for g in GRADLE:
        text = open(os.path.join(ROOT, g)).read()
        for m in re.finditer(r'"((?:[\w.\-]+):(?:[\w.\-]+)(?::[\w.\-]+)?)"', text):
            c = m.group(1)
            if c.count(":") >= 1 and not c.startswith(("org.jetbrains.kotlin", "com.android")) and "." in c.split(":")[0]:
                out.append((g, c))
    return out


def aars():
    d = os.path.join(ROOT, "app", "libs")
    res = []
    if os.path.isdir(d):
        for f in sorted(os.listdir(d)):
            if f.endswith(".aar"):
                h = hashlib.sha256(open(os.path.join(d, f), "rb").read()).hexdigest()
                res.append((f, h))
    return res


def check():
    doc = open(DOC).read()
    bad = []
    for g, c in declared():
        if c not in doc:
            bad.append("library not recorded in docs/DEPENDENCIES.md: %s (declared in %s)" % (c, g))
    for f, h in aars():
        if h not in doc:
            bad.append("bundled file changed or not recorded (sha256 %s): app/libs/%s" % (h, f))
    if bad:
        print("\n".join(bad))
        print("\nUpdate docs/DEPENDENCIES.md with the version, source and checksum, then run again.")
        sys.exit(1)
    print("Dependency record is complete: %d libraries, %d bundled files." % (len(declared()), len(aars())))


def sbom_resolved(path, tree):
    import re
    found = {}
    for line in open(tree, encoding="utf-8", errors="replace"):
        m = re.search(r"([\w.\-]+):([\w.\-]+):([^\s:]+?)(?: -> ([^\s:]+))?(?: \(\*\)| \(c\)| \(n\))?\s*$", line.rstrip())
        if not m or not re.match(r"^[|+\\ -]", line):
            continue
        g, n, v, r = m.group(1), m.group(2), m.group(3), m.group(4)
        found[(g, n)] = r or v
    comps = [{"type": "library", "group": g, "name": n, "version": v, "purl": "pkg:maven/%s/%s@%s" % (g, n, v)} for (g, n), v in sorted(found.items())]
    for f, h in aars():
        comps.append({"type": "library", "name": f, "hashes": [{"alg": "SHA-256", "content": h}], "description": "Bundled in app/libs"})
    doc = {"bomFormat": "CycloneDX", "specVersion": "1.5", "version": 1,
           "metadata": {"component": {"type": "application", "name": "InkWave", "group": "com.inkwave.app"}},
           "components": comps}
    with open(path, "w") as fh:
        json.dump(doc, fh, indent=2)
    print("SBOM with %d resolved libraries written to %s" % (len(found), path))


def sbom(path):
    comps = []
    seen = set()
    for g, c in declared():
        parts = c.split(":")
        if c in seen:
            continue
        seen.add(c)
        grp, name = parts[0], parts[1]
        ver = parts[2] if len(parts) > 2 else ""
        comp = {"type": "library", "group": grp, "name": name, "version": ver, "purl": "pkg:maven/%s/%s%s" % (grp, name, "@" + ver if ver else "")}
        comps.append(comp)
    for f, h in aars():
        comps.append({"type": "library", "name": f, "hashes": [{"alg": "SHA-256", "content": h}], "description": "Bundled in app/libs"})
    doc = {
        "bomFormat": "CycloneDX",
        "specVersion": "1.5",
        "version": 1,
        "metadata": {"component": {"type": "application", "name": "InkWave", "group": "com.inkwave.app"},
                     "properties": [{"name": "scope", "value": "direct libraries only, transitive libraries are not listed"}]},
        "components": comps,
    }
    json.dump(doc, open(path, "w"), indent=2)
    print("Wrote %s with %d components" % (path, len(comps)))


if __name__ == "__main__":
    cmd = sys.argv[1] if len(sys.argv) > 1 else "check"
    if cmd == "list":
        for g, c in declared():
            print(g, c)
        for f, h in aars():
            print(f, h)
    elif cmd == "check":
        check()
    elif cmd == "sbom-resolved":
        sbom_resolved(sys.argv[2], sys.argv[3])
    elif cmd == "sbom":
        sbom(sys.argv[2])
    else:
        sys.exit("unknown command")
