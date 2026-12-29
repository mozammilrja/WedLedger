#!/usr/bin/env python3
"""Shows what can be filled in and tapped on a screen, in English: python3 -I scripts/ui_map.py <repo root> S081 S092 …  For writing walk-throughs."""
import html, re, runpy, sys, io, contextlib
root = sys.argv[1]; want = sys.argv[2:]; sys.argv = ["routes.py", root]
with contextlib.redirect_stdout(io.StringIO()): g = runpy.run_path(root + "/scripts/routes.py")
en = {m[0]: html.unescape(m[1]).replace("\\'", "'").replace('\\"', '"') for m in re.findall(r'<string name="(\w+)"[^>]*>(.*?)</string>', open(root + "/core/localization/src/main/res/values/strings.xml", encoding="utf-8").read(), re.S)}
for s in want:
    module, rel, line, code = g["screens"][s]; seen = {}; text = "\n".join(t for t in g["follow"](code, module, seen)); r = g["result"][s]; print(f"== {s} {r['name']} · {r['file'].split('/')[-1]}:{r['line']} {r['function']}")
    names = {n for n, f in seen if f.startswith(module)}; own = "\n".join(t for n in names for m, f, l, t in g["parts"].get(n, []) if m == module)
    for m in re.finditer(r'(\w+)\(\s*"(\w+)",\s*t\(\s*(?:if \([^()]*(?:\([^()]*\))*[^()]*\)\s+)?R\.string\.(\w+)(?:\s+else\s+R\.string\.(\w+))?', own): print("  field %-9s %-10s %s" % (m[1], m[2], " / ".join(f"{en.get(x, x)} [{x}]" for x in m.groups()[2:] if x)))
    for m in re.finditer(r'(MainButton|SmallButton|LinkText|SwitchLine|CheckLine|DashedAction|RoundButton|SectionTitle)\(\s*(?:Sym\.\w+,\s*)?t\(\s*(?:if \([^()]*(?:\([^()]*\))*[^()]*\)\s+)?R\.string\.(\w+)(?:\s+else\s+R\.string\.(\w+))?', own): print("  %-11s %s" % (m[1], " / ".join(f"{en.get(x, x)} [{x}]" for x in m.groups()[1:] if x)))
