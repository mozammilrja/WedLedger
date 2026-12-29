#!/usr/bin/env python3
"""Collects every text the app uses, in English and Hindi, and writes the Android string files.

Code refers to texts as R.string.some_name. The name is the English text in small letters with underscores. Texts that are in the designs are taken from there in both
languages; everything else has to be in strings/*.tsv (name, English, Hindi). Unknown names, missing Hindi and placeholders that differ stop the script.
Usage: python3 -I scripts/strings.py <repo root>"""
import collections, glob, html, json, os, re, sys
root = sys.argv[1]
def slug(s, most=56):
    s = re.sub(r"['’]", "", html.unescape(s).lower().replace("&", " and ").replace("%", " pct ")); s = re.sub(r"[^a-z0-9]+", "_", s).strip("_")
    if len(s) > most: s = s[:most + 1].rsplit("_", 1)[0]
    return "n" + s if s[:1].isdigit() else s
design = collections.defaultdict(collections.Counter); whole = collections.defaultdict(collections.Counter)
for screen, keys in json.load(open(root + "/docs/design/strings.json", encoding="utf-8")).items():
    for en, hi in keys.values():
        en, hi = (" ".join(re.sub(r"<[^>]+>", " ", html.unescape(x)).split()) for x in (en, hi))
        if en and hi: design[slug(en)][(en, hi)] += 1; whole[slug(en, 999)][(en, hi)] += 1
own = {}
for f in sorted(glob.glob(root + "/strings/*.tsv")):
    for n, l in enumerate(open(f, encoding="utf-8"), 1):
        l = l.rstrip("\n")
        if not l or l.startswith("#"): continue
        p = l.split("\t")
        if len(p) != 3 or not all(x.strip() for x in p): sys.exit(f"{f}:{n}: name, English and Hindi, separated by tabs: {l[:90]!r}")
        if p[0] in own and own[p[0]] != (p[1], p[2]): sys.exit(f"{f}:{n}: {p[0]} is there twice with different texts")
        own[p[0]] = (p[1], p[2])
used = set()
for f in [f for s in ("main", "offline", "firebase") for f in glob.glob(root + f"/**/src/{s}/**/*.kt", recursive=True)]:
    if "/build/" not in f: used |= set(re.findall(r"\bR\.string\.(\w+)", open(f, encoding="utf-8").read()))
used -= {'app_name'}; used |= set(re.findall(r"@string/(?!app_name)(\w+)", " ".join(open(f, encoding="utf-8").read() for f in glob.glob(root + "/app/src/main/**/*.xml", recursive=True) if "/values" not in f)))
out, missing, wrong, begun = {}, [], [], []
# Texts that get values in code: t(R.string.name, …). They need a place for them, or the value would silently be left out.
filled = set()
for f in [f for s in ("main", "offline", "firebase") for f in glob.glob(root + f"/**/src/{s}/**/*.kt", recursive=True)]:
    if "/build/" not in f: filled |= set(re.findall(r"\b(?:t|say)\(\s*R\.string\.(\w+),\s*(?=[^\s)])", open(f, encoding="utf-8").read()))
# The other way round: t(R.string.name) without values. The gap itself would be shown on the screen.
bare = set()
for f in [f for s in ("main", "offline", "firebase") for f in glob.glob(root + f"/**/src/{s}/**/*.kt", recursive=True)]:
    if "/build/" not in f: bare |= set(re.findall(r"\b(?:t|say|words|w|s)\(\s*R\.string\.(\w+),?\s*\)", open(f, encoding="utf-8").read()))
# The designs are full of example figures and people. None of them may get into the app as if it were real.
SAMPLE = re.compile(r"[₹%]|\d|Rohan|Meera|Aarav|Kavita|Saffron|Royal|Noor|Heritage|Lucknow|Gulmohar|Lenscraft|Siddiqui|Prism|Awaiting Side", re.I)
OK = set(open(root + "/strings/checked.txt", encoding="utf-8").read().split()) if os.path.exists(root + "/strings/checked.txt") else set()
for n in sorted(used):
    if n in own: out[n] = own[n]
    # Labels shown in capitals are written normally here; the app sets the capitals itself.
    elif n in design: out[n] = max(design[n].items(), key=lambda x: (not x[0][0].isupper(), x[1]))[0]
    else:
        # The beginning of a long sentence is enough, as long as only one text of the designs begins like that.
        c = {t for k, v in whole.items() if len(n) >= 12 and k.startswith(n) for t in [v.most_common(1)[0][0]]}
        if len(c) != 1: missing.append(n + (" (%d texts begin like this)" % len(c) if c else "")); continue
        out[n] = c.pop(); begun.append((n, out[n][0]))
    if n in filled and '%1$' not in out[n][0]: wrong.append(n + ': gets a value in code but has no place for it: ' + out[n][0][:80])
    if n in bare and '%1$' in out[n][0]: wrong.append(n + ': has a place for a value, but code gives it none: ' + out[n][0][:80])
    if n not in own and n not in OK and SAMPLE.search(out[n][0]): wrong.append(n + ': example data from the design? ' + out[n][0][:110])
    a, b = (sorted(set(re.findall(r"%\d+\$[sd]", x))) for x in out[n])
    if "|" in "".join(out[n]) and any("|" in x and len(x.split("|")) != 2 for x in out[n]): wrong.append(n + ": one form for 1 and one for the rest")
    if a != b: wrong.append(f"{n}: {a} / {b}")
def esc(s): return re.sub(r"^([@?])", r"\\\1", s.replace("\\", "\\\\").replace("&", "&amp;").replace("<", "&lt;").replace("'", "\\'").replace('"', '\\"').replace("\\\\n", "\\n"))
for folder, i in (("values", 0), ("values-hi", 1)):
    os.makedirs(f"{root}/core/localization/src/main/res/{folder}", exist_ok=True)
    with open(f"{root}/core/localization/src/main/res/{folder}/strings.xml", "w", encoding="utf-8") as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n<!-- Generated by scripts/strings.py. Change strings/*.tsv, not this file. -->\n<resources>\n')
        for n, t in out.items(): f.write('    <string name="%s"%s>%s</string>\n' % (n, "" if re.search(r"%\d+\$", t[i]) or "%" not in t[i] else ' formatted="false"', esc(t[i])))
        f.write("</resources>\n")
print("%d texts, %d of them from the designs; %d in strings/*.tsv unused" % (len(out), sum(n not in own for n in out), len(set(own) - used)))
for w in wrong: print("CHECK", w)
if "--begun" in sys.argv: [print("BEGINS", n, "->", t) for n, t in begun]
if missing: print("NOT FOUND (%d):" % len(missing)); [print("  " + m) for m in missing]
sys.exit(bool(missing or wrong))
