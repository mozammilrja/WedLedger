#!/usr/bin/env python3
"""All screens as pages GitHub shows by itself: scripts/screens_page.py
Takes the pictures the app took of itself on an emulator (the ones scripts/gallery.py uses), makes them small, and writes docs/screenshots and the fold-out lists in README.md."""
import json
import re
import shutil
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from PIL import Image

root = Path(__file__).resolve().parents[1]
out = root / "docs/screenshots"
shutil.rmtree(out, ignore_errors=True)
(out / "img").mkdir(parents=True)
shots = {}
for d in [*(root / "verification/v2" / b for b in ("A", "B", "C", "D", "E", "F", "cloud", "recheck")), root / "verification/handover/shots"]:
    for f in sorted(d.glob("*.webp")):
        shots[f.stem] = f
source = (root / "core/ui/src/main/kotlin/com/wedledger/core/ui/Scr.kt").read_text(encoding="utf-8")
screens = re.findall(r'^    \w+\("([A-Z0-9-]+)", "[^"]*", "([^"]+)", (null|Tab\.\w+)\)', source, re.M)
LOOKS = [("en_light", "English · light"), ("en_dark", "English · dark"), ("hi_light", "हिन्दी · light"), ("hi_dark", "हिन्दी · dark")]
missing = [f"{i}_{k}" for i, _, _ in screens for k, _ in LOOKS if f"{i}_{k}" not in shots]
if len(screens) != 456 or missing:
    raise SystemExit(f"{len(screens)} screens, {len(missing)} pictures missing: {missing[:12]}")


def small(name):
    im = Image.open(shots[name]).convert("RGB")
    im.resize((360, round(im.height * 360 / im.width)), Image.LANCZOS).save(out / "img" / f"{name}.webp", quality=72, method=6)


with ThreadPoolExecutor(6) as pool:
    list(pool.map(small, [f"{i}_{k}" for i, _, _ in screens for k, _ in LOOKS]))
numbers = [s for s in screens if s[0].isdigit()]
groups = [(f"{a[0][0]}–{a[-1][0]}", a) for a in (numbers[n:n + 40] for n in range(0, len(numbers), 40))]
cloud = [s for s in screens if re.match(r"(A|SY|CO)\d", s[0])]
rest = [s for s in screens if not s[0].isdigit() and s not in cloud]
groups += [("Groceries, kitchen and states", rest), ("Account, sync and family (Firebase edition)", cloud)]
index = ["# All 456 screens", "", "Each one in English and Hindi, light and dark. The app took these pictures of itself on an Android emulator. Names and amounts are invented.", "", "[Back to the project](../../README.md)", "", "| Page | From | To |", "|---|---|---|"]
for n, (title, part) in enumerate(groups, 1):
    page = f"screens-{n:02}.md"
    nav = " · ".join([f"[‹ Previous](screens-{n - 1:02}.md)"] * (n > 1) + ["[All pages](README.md)"] + [f"[Next ›](screens-{n + 1:02}.md)"] * (n < len(groups)))
    lines = [f"# Screens: {title}", "", nav, ""]
    for i, name, _ in part:
        lines += [f"## {i} · {name}", "", "| " + " | ".join(l for _, l in LOOKS) + " |", "|:---:|:---:|:---:|:---:|",
                  "| " + " | ".join(f'<img src="img/{i}_{k}.webp" width="200" loading="lazy" alt="{name}, {l}">' for k, l in LOOKS) + " |", ""]
    (out / page).write_text("\n".join([*lines, nav, ""]), encoding="utf-8")
    index.append(f"| [{title}]({page}) | {part[0][1]} | {part[-1][1]} |")
(out / "README.md").write_text("\n".join([*index, ""]), encoding="utf-8")
fold = ["<!-- all screens: made by scripts/screens_page.py -->"]
for n, (title, part) in enumerate(groups, 1):
    fold += ["<details>", f"<summary><b>{title}</b> · {len(part)} screens, {part[0][1]} to {part[-1][1]}</summary>", "<br>", "", "<table>"]
    for r in range(0, len(part), 4):
        fold.append("<tr>" + "".join(f'<td align="center" valign="top"><img src="docs/screenshots/img/{i}_en_light.webp" width="180" loading="lazy" alt="{name}"><br><sub>{i} · {name}</sub></td>' for i, name, _ in part[r:r + 4]) + "</tr>")
    fold += ["</table>", "", f"[These screens in Hindi and dark](docs/screenshots/screens-{n:02}.md)", "", "</details>", ""]
fold.append("<!-- end of all screens -->")
readme = root / "README.md"
text = readme.read_text(encoding="utf-8")
text, hits = re.subn(r"<!-- all screens.*?<!-- end of all screens -->", lambda _: "\n".join(fold), text, flags=re.S)
if hits != 1:
    raise SystemExit("README.md has no place for the screens")
readme.write_text(text, encoding="utf-8")
print(len(screens), "screens,", len(list((out / "img").iterdir())), "pictures,", len(groups), "pages,", sum(len(p) for _, p in groups), "listed")
