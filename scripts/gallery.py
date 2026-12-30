#!/usr/bin/env python3
"""The gallery for the owner's visual acceptance, from the pictures the app drew of itself on an emulator: scripts/gallery.py
Writes verification/handover/gallery/index.html with its pictures. Newer captures in verification/handover/shots replace those in verification/v2."""
import html
import json
import shutil
from pathlib import Path
from PIL import Image, ImageDraw

root = Path(__file__).resolve().parents[1]
out = root / "verification/handover/gallery"
shutil.rmtree(out, ignore_errors=True)
(out / "img").mkdir(parents=True)
names = {x["screen_id"].replace("SCR-", ""): x["name"] for x in json.loads((root / "docs/SCREEN_IMPLEMENTATION_MATRIX.json").read_text())["screens"]}
names |= {"A01": "Sign in", "A02": "Create an account", "A03": "Forgotten password", "A04": "Account & security", "SY01": "Family cloud sync", "SY02": "Conflicts", "SY03": "Waiting changes", "CO01": "Invite family", "CO02": "Family members"}
shots = {}
for d in [*(root / "verification/v2" / b for b in ("A", "B", "C", "D", "E", "F", "cloud", "recheck")), root / "verification/handover/shots"]:
    for f in sorted(d.glob("*.webp")):
        shots[f.stem] = f
SECTIONS = [
    ("Splash", ["001"]), ("Onboarding", ["002", "003", "004", "005", "006", "013", "017", "018", "019", "020"]), ("Home dashboard", ["021", "023"]),
    ("Choosing a wedding tradition", ["341", "342", "343", "347"]), ("Muslim wedding", ["351", "357", "362"]),
    ("Other traditions", ["363", "371", "379", "387", "393"]), ("Budget and expenses", ["061", "081", "091", "092", "272"]),
    ("Guests", ["141", "142", "149", "160"]), ("Catering", ["186", "188", "201"]), ("Groceries", ["G01", "G08", "G14", "G21"]),
    ("Bill scanning", ["301", "309", "318"]), ("Universal Settlement Ledger", ["400"]), ("Signing in (Firebase edition)", ["A01", "A02", "A03", "A04"]),
    ("Cloud sync (Firebase edition)", ["SY01", "SY02", "SY03"]), ("Family collaboration (Firebase edition)", ["CO01", "CO02"]), ("Settings", ["286", "287", "289", "291", "294", "296"]),
]
LOOKS = [("en_light", "English · Light"), ("en_dark", "English · Dark"), ("hi_light", "हिन्दी · Light"), ("hi_dark", "हिन्दी · Dark")]
body, count, sheet = [], 0, []
for title, ids in SECTIONS:
    key = title.split(" (")[0].lower().replace(" ", "-")
    body.append(f'<section id="{key}"><h2>{html.escape(title)}</h2>')
    for i in ids:
        body.append(f'<h3>{html.escape(names[i])} <small>{i}</small></h3><div class="row">')
        for look, label in LOOKS:
            f = shots[f"{i}_{look}"]
            shutil.copyfile(f, out / "img" / f.name)
            count += 1
            body.append(f'<figure><a href="img/{f.name}"><img loading="lazy" width="270" height="600" src="img/{f.name}" alt="{html.escape(names[i])}, {label}"></a><figcaption>{label}</figcaption></figure>')
        body.append("</div>")
    body.append("</section>")
    sheet.append((title, ids[0]))
nav = "".join(f'<a href="#{t.split(" (")[0].lower().replace(" ", "-")}">{html.escape(t.split(" (")[0])}</a>' for t, _ in SECTIONS)
(out / "index.html").write_text(f"""<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>WedLedger 1.0.0 · Visual acceptance</title><style>
:root{{--p:#fbf7f0;--i:#241a20;--l:#e2d6d2;--a:#561930;--s:#6b5a62;font:16px/1.55 system-ui,sans-serif}}@media(prefers-color-scheme:dark){{:root{{--p:#17111b;--i:#f7efe4;--l:#40354a;--a:#e4c28c;--s:#bfb0b8}}}}
body{{margin:0;background:var(--p);color:var(--i)}}main,header{{max-width:1240px;margin:auto;padding:24px 16px}}h1,h2{{font-family:Georgia,serif;margin:0}}h2{{border-top:1px solid var(--l);padding-top:28px;margin-top:36px;color:var(--a)}}h3{{font-size:1rem;margin:22px 0 8px}}small,figcaption,p{{color:var(--s)}}
nav{{display:flex;flex-wrap:wrap;gap:6px 16px}}a{{color:var(--a)}}.row{{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:14px}}figure{{margin:0}}img{{width:100%;height:auto;border:1px solid var(--l);border-radius:14px}}figcaption{{font-size:.82rem;text-align:center}}@media(max-width:700px){{.row{{grid-template-columns:repeat(2,minmax(0,1fr))}}}}</style></head><body>
<header><h1>WedLedger 1.0.0 · Visual acceptance</h1><p>{count} native screenshots from Android emulators, with an invented wedding. Click a picture for full size. In the app the figures come from the ledger, so they differ from the examples in the design.</p><nav>{nav}</nav></header><main>{''.join(body)}</main></body></html>""", encoding="utf-8")
w, h = 216, 480
im = Image.new("RGB", (8 * (w + 12) + 12, 2 * (h + 40) + 12), "#fbf7f0")
d = ImageDraw.Draw(im)
for k, (t, i) in enumerate(sheet):
    look = LOOKS[k % 4][0]
    x, y = 12 + k % 8 * (w + 12), 12 + k // 8 * (h + 40)
    im.paste(Image.open(shots[f"{i}_{look}"]).convert("RGB").resize((w, h), Image.Resampling.LANCZOS), (x, y + 22))
    d.text((x, y + 4), t.split(" (")[0], fill="#561930", font_size=13)
im.save(out / "overview.png")
print(count, "pictures,", len(SECTIONS), "sections")
