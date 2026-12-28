#!/usr/bin/env python3
"""Puts the design and the app's own render of screens side by side, several to a page.
Usage: python3 -I scripts/design/sheet.py <repo root> <out.png> [--lang en|hi] [--dark] [--only-native] 021 022 …"""
import os, re, sys
from PIL import Image, ImageDraw
a = sys.argv[1:]; root, out = a[0], a[1]; lang = a[a.index("--lang") + 1] if "--lang" in a else "en"; dark = "dark" if "--dark" in a else "light"; alone = "--only-native" in a
ids = [x for x in a[2:] if not x.startswith("--") and x not in ("en", "hi")]; d = root + "/design/stitch_wedledger_universal_os_extension"; folders = {re.match(r"(sup_t01|\w{3})", f).group(1).upper().replace("SUP_T01", "SUP-T01"): f for f in os.listdir(d)}
w = 300; tiles = []
for i in ids:
    pair = []
    if not alone:
        p = f"{d}/{folders[i]}/screen.png"; pair.append(Image.open(p).convert("RGB") if os.path.exists(p) else Image.new("RGB", (390, 844), (200, 200, 200)))
    p = f"{root}/verification/native/{i}_{lang}_{dark}.png"; pair.append(Image.open(p).convert("RGB") if os.path.exists(p) else Image.new("RGB", (390, 844), (255, 200, 200)))
    pair = [x.resize((w, round(x.height * w / x.width)), Image.LANCZOS) for x in pair]; h = max(x.height for x in pair); t = Image.new("RGB", (w * len(pair) + 4 * (len(pair) - 1), h), (90, 90, 90))
    for n, x in enumerate(pair): t.paste(x, (n * (w + 4), 0))
    tiles.append(t)
per = 3 if not alone else 6; rows = [tiles[i:i + per] for i in range(0, len(tiles), per)]; W = max(sum(t.width + 16 for t in r) for r in rows); H = sum(max(t.height for t in r) + 16 for r in rows)
page = Image.new("RGB", (W, H), (90, 90, 90)); y = 0
for r in rows:
    x = 0
    for t in r: page.paste(t, (x, y)); x += t.width + 16
    y += max(t.height for t in r) + 16
page.save(out); print(out, page.size)
