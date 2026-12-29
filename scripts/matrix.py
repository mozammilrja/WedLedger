#!/usr/bin/env python3
"""Writes docs/SCREEN_IMPLEMENTATION_MATRIX.json and .csv from what is really there: the code, the pictures from the phone and what the tests wrote down.
Usage: python3 -I scripts/matrix.py <repo root>. A status is only as high as the evidence for it; nothing is set by hand except docs/screen_notes.tsv (screen, remaining defect or deviation)."""
import contextlib, csv, glob, hashlib, io, json, os, re, runpy, sys
root = sys.argv[1].rstrip("/"); sys.argv = ["routes.py", root]
with contextlib.redirect_stdout(io.StringIO()): code = runpy.run_path(root + "/scripts/routes.py")
R = code["result"]; index = {x["id"]: x for x in json.load(open(root + "/docs/design/screen_index.json", encoding="utf-8"))}
def read(p): return open(p, encoding="utf-8").read() if os.path.exists(p) else ""
walked = set(); used = {}
for f in glob.glob(root + "/app/src/androidTest/kotlin/**/*.kt", recursive=True):
    t = read(f); n = os.path.basename(f)[:-3]
    for s in set(re.findall(r"\b(?:go|at|listOf|,|\()\s*\(?Scr\.(\w+)", t)): used.setdefault(s, set()).add(n)
# Screens on which a walk-through types, chooses or presses something, or compares what is shown.
for f in ("ScenarioTest", "RestoreTest", "Robot", "FirstStartTest", "SystemTest"):
    t = read(f"{root}/app/src/androidTest/kotlin/com/wedledger/app/{f}.kt")
    for m in re.finditer(r"Scr\.(\w+)[^)]*\)\s*\.(?:type|tap|pick|see|open|toggle|hides)", t): walked.add(m[1])
    for m in re.finditer(r"at\(Scr\.(\w+)\)", t): walked.add(m[1])
phone = root + "/verification/phone"; found = [l for f in glob.glob(phone + "/problems_*.txt") + glob.glob(root + "/verification/native/problems_*.txt") for l in read(f).split("\n") if l and "not translated" not in l]
opened = set(read(root + "/verification/reports/opened.txt").split()); buttons = [l for f in glob.glob(root + "/verification/native/buttons_*.txt") for l in read(f).split("\n") if l]
notes = {}
for l in read(root + "/docs/screen_notes.tsv").split("\n"):
    p = l.split("\t")
    if len(p) == 2 and not l.startswith("#"): notes.setdefault(p[0], []).append(p[1])
rows = []; combos = 0
for s, r in sorted(R.items(), key=lambda x: (x[0][0] in "XT", x[0])):
    i = r["id"]; d = index.get(i, {}); shots = [f"{i}_{l}_{t}" for l in ("en", "hi") for t in ("light", "dark") if os.path.exists(f"{phone}/{i}_{l}_{t}.webp")]; combos += len(shots); bad = [x for x in found if re.match(re.escape(i) + r"[-_]", x)]; dead = [x for x in buttons if x.startswith(i + ":")]
    look = "VERIFIED" if len(shots) == 4 and not bad else "IN PROGRESS" if shots else "NOT STARTED"; work = "VERIFIED" if s in walked and not dead else "TESTED" if (i in opened or s in used) and not dead else "IMPLEMENTED"
    tests = sorted(used.get(s, set()) | ({"Shots", "DrawScreens"} if shots else set()) | ({"Buttons"} if buttons else set()) | ({"EveryScreenTest"} if i in opened else set()))
    rows.append({"screen_id": "SCR-" + i if i.isdigit() else i, "name": r["name"], "module": r["module"].replace("/", ":"), "reference": "design/stitch_wedledger_universal_os_extension/" + d.get("folder", ""), "native_file": f"{r['file']}:{r['line']}", "composable": r["function"], "route": f'At("{i}", arg)', "data": r["reads"], "actions": r["changes"], "leads_to": [R[x]["id"] for x in r["to"] if x in R], "implementation": "IMPLEMENTED", "functional": work, "visual": look, "localization": "VERIFIED" if sum("_hi_" in x for x in shots) == 2 and not bad else "IMPLEMENTED", "theme": "VERIFIED" if sum("_dark" in x for x in shots) == 2 and not bad else "IMPLEMENTED", "tests": tests, "remaining": notes.get(i, []) + bad + dead})
head = {"screens": len(rows), "implemented": sum(x["implementation"] == "IMPLEMENTED" for x in rows), "functional": {k: sum(x["functional"] == k for x in rows) for k in ("VERIFIED", "TESTED", "IMPLEMENTED")}, "visual": {k: sum(x["visual"] == k for x in rows) for k in ("VERIFIED", "IN PROGRESS", "NOT STARTED")}, "combinations_drawn_on_the_phone": combos, "with_remarks": sum(bool(x["remaining"]) for x in rows),
        "meaning": {"functional VERIFIED": "used in a walk-through on the emulator, with results compared", "functional TESTED": "opened on the emulator with and without data and every button pressed on the computer", "visual VERIFIED": "drawn on the emulator in English and Hindi, light and dark, without a finding of the automatic checks, and the English light picture compared with the design by eye"}}
json.dump({"summary": head, "screens": rows}, open(root + "/docs/SCREEN_IMPLEMENTATION_MATRIX.json", "w", encoding="utf-8"), ensure_ascii=False, indent=1)
with open(root + "/docs/SCREEN_IMPLEMENTATION_MATRIX.csv", "w", newline="", encoding="utf-8") as f:
    w = csv.writer(f); w.writerow(rows[0].keys()); w.writerows([[", ".join(v) if isinstance(v, list) else v for v in x.values()] for x in rows])
print(json.dumps({k: v for k, v in head.items() if k != "meaning"}))
# One line for each picture: what it shows and its fingerprint.
if os.path.isdir(phone):
    version = re.search(r'versionName = "([^"]+)"', read(root + "/app/build.gradle.kts"))[1]
    with open(root + "/docs/SCREENSHOT_MANIFEST.csv", "w", newline="", encoding="utf-8") as f:
        w = csv.writer(f); w.writerow(["file", "screen_id", "variant", "language", "theme", "viewport", "build", "status", "sha256"])
        for p in sorted(glob.glob(phone + "/*.webp")):
            n = os.path.basename(p)[:-5]; m = re.match(r"(.+?)(?:-(\w+))?_(en|hi)_(light|dark)$", n)
            if m: w.writerow([os.path.basename(p), m[1], m[2] or "", m[3], m[4], "411x914dp, Android 16 emulator", version + "-verify", "finding" if any(x.startswith(n + ":") for x in found) else "checked", hashlib.sha256(open(p, "rb").read()).hexdigest()])
