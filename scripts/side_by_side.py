#!/usr/bin/env python3
"""Lays the V2 design and the app's own drawing side by side, for looking at them: design left, app right.
Usage: python3 -I scripts/side_by_side.py <repo root> <out.png> 061,091,… [--from verification/native] [--look en_light] [--width 190] [--per 6] [--third hi_dark]"""
import os
import re
import sys

from PIL import Image, ImageDraw

root, out, ids = sys.argv[1].rstrip("/"), sys.argv[2], sys.argv[3].split(",")


def option(name, default):
    return sys.argv[sys.argv.index(name) + 1] if name in sys.argv else default


shots, look = root + "/" + option("--from", "verification/native"), option("--look", "en_light")
width, per = int(option("--width", "190")), int(option("--per", "6"))
design = root + "/design/v2/stitch_wedledger_universal_os_extension/"
folders = {re.match(r"(\d{3}|[a-z]{1,2}\d{2}|sup_t01)", d)[1].upper().replace("SUP_T01", "SUP-T01"): d for d in os.listdir(design) if re.match(r"(\d{3}|[a-z]{1,2}\d{2}|sup_t01)_", d)}


def picture(paths):
    for p in paths:
        if os.path.exists(p):
            i = Image.open(p).convert("RGB")
            return i.resize((width, int(i.height * width / i.width)), Image.LANCZOS)
    return Image.new("RGB", (width, width), (60, 60, 60))


third = option("--third", "")
high, pair = int(width * 2.27), width * (3 if third else 2) + 4
rows = -(-len(ids) // per)
sheet = Image.new("RGB", (per * (pair + 12), rows * (high + 18)), (105, 105, 115))
pen = ImageDraw.Draw(sheet)
for n, i in enumerate(ids):
    x, y = (n % per) * (pair + 12), (n // per) * (high + 18)
    pen.text((x + 2, y + 2), i, fill="white")
    drawn = [picture([f"{shots}/{i}_{l}.{e}" for e in ("png", "webp")]) for l in (look, third) if l]
    for k, p in enumerate([picture([design + folders.get(i, "?") + "/screen.png"]), *drawn]):
        sheet.paste(p.crop((0, 0, width, high)), (x + k * (width + 4), y + 15))
sheet.save(out)
print(out, sheet.size)
