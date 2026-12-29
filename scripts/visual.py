#!/usr/bin/env python3
"""Draws all screens in batches and remembers what is done, so that an interrupted run goes on where it stopped.

  python3 -I scripts/visual.py <repo root> draw [most batches]   draws the batches that are missing or whose code has changed since
  python3 -I scripts/visual.py <repo root> sheets <out dir>      pictures nobody has compared yet, 12 screens on each: design | English light | Hindi dark
  python3 -I scripts/visual.py <repo root> seen 001,002,…        notes that these were compared with the design as they look now
  python3 -I scripts/visual.py <repo root> status

The memory is docs/VISUAL_CHECKPOINT.tsv, one line for each picture: name, exact fingerprint, how it looks (200 fields), findings of the automatic checks, the code it was
drawn from, and how it looked when somebody compared it. A comparison stays valid only as long as none of the 200 fields changes."""
import glob
import hashlib
import os
import re
import subprocess
import sys
import time

root, what, rest = sys.argv[1].rstrip("/"), sys.argv[2], sys.argv[3:]
FILE, SIZE = root + "/docs/VISUAL_CHECKPOINT.tsv", 76
HEAD = "picture\tfingerprint\tlook\tfindings\tcode\tdrawn\tcompared"


def read(p):
    return open(p, encoding="utf-8").read() if os.path.exists(p) else ""


def load():
    return {l.split("\t")[0]: l.split("\t")[1:] for l in read(FILE).split("\n")[1:] if l}


def store(d):
    with open(FILE + ".new", "w", encoding="utf-8") as f:
        f.write(HEAD + "\n" + "".join("\t".join([k, *d[k]]) + "\n" for k in sorted(d)))
    os.replace(FILE + ".new", FILE)


def screens():
    s = read(root + "/core/ui/src/main/kotlin/com/wedledger/core/ui/Scr.kt")
    return [(m[1], m[2]) for m in re.finditer(r'^    (\w+)\(\s*"([^"]+)",\s*"[a-z0-9]', s, re.M) if not re.match(r"A\d|SY|CO", m[2])]


def code():
    """A fingerprint of everything a picture depends on."""
    h = hashlib.sha256()
    for p in sorted(f for k in ("core/*/src/main", "feature/*/src/main", "app/src/main", "app/src/offline", "app/src/sharedTest") for d in glob.glob(f"{root}/{k}") for f in glob.glob(d + "/**/*", recursive=True) if os.path.isfile(f)):
        h.update(p[len(root):].encode() + hashlib.sha256(open(p, "rb").read()).digest())
    return h.hexdigest()[:12]


def owner(picture):
    return re.split(r"_(?:en|hi)_(?:light|dark)$", picture)[0]


def of(i, d):
    return [k for k in d if owner(k) == i or owner(k).startswith(i + "-")]


if what == "draw":
    most, now, l = int(rest[0]) if rest else 99, code(), screens()
    batches = [l[i:i + SIZE] for i in range(0, len(l), SIZE)]
    for n, b in enumerate(batches, 1):
        d = load()
        if all(d.get(f"{i}_en_light", [""] * 6)[3] == now for _, i in b):
            print(f"batch {n} of {len(batches)}: done before")
            continue
        if most <= 0:
            print(f"batch {n} of {len(batches)}: open")
            continue
        most -= 1
        t = time.time()
        r = subprocess.run([root + "/scripts/draw.sh", "--full", ",".join(s for s, _ in b)], capture_output=True, text=True, env={**os.environ, "LINES_SHOWN": "0"})
        looks = [x.split("\t") for f in glob.glob(root + "/verification/native/looks_*.tsv") for x in read(f).split("\n") if x]
        found = [x for f in glob.glob(root + "/verification/native/problems_*.txt") for x in read(f).split("\n") if x and "not translated" not in x and "looks different" not in x]
        if len(looks) < len(b) * 4:
            print(r.stdout[-1500:])
            sys.exit(f"batch {n}: only {len(looks)} pictures; nothing noted")
        d = load()  # somebody may have noted a comparison meanwhile
        for name, sha, look in looks:
            old = d.get(name, [""] * 6)
            d[name] = [sha, look, " / ".join(x.split(": ", 1)[1] for x in found if x.startswith(name + ":")), now, time.strftime("%Y-%m-%d %H:%M"), old[5]]
        store(d)
        print(f"batch {n} of {len(batches)}: {len(looks)} pictures in {time.time() - t:.0f} s, findings {len(found)}")
        for x in found[:12]:
            print("   ", x)
elif what == "seen":
    d = load()
    for i in rest[0].split(","):
        for k in of(i, d):
            d[k][5] = d[k][1]
    store(d)
if what in ("sheets", "status", "seen", "draw"):
    d = load()
    todo = [i for _, i in screens() if not of(i, d) or any(d[k][5] != d[k][1] for k in of(i, d))]
    print(f"{len(d)} pictures of {len({owner(k).split('-')[0] if not k.startswith('SUP') else 'SUP-T01' for k in d})} screens, with findings: {sum(bool(v[2]) for v in d.values())}; still to be compared with the design: {len(todo)} screens")
    if what == "sheets":
        todo = [i for i in todo if of(i, d)]
        os.makedirs(rest[0], exist_ok=True)
        for f in glob.glob(rest[0] + "/sheet_*.png"):
            os.remove(f)
        for n in range(0, len(todo), 12):
            subprocess.run([sys.executable, "-I", root + "/scripts/side_by_side.py", root, f"{rest[0]}/sheet_{n // 12 + 1:02d}.png", ",".join(todo[n:n + 12]), "--third", "hi_dark", "--per", "4", "--width", "158"], stdout=subprocess.DEVNULL)
        print(-(-len(todo) // 12), "sheets")
