#!/usr/bin/env python3
"""Reads out of the code how the screens hang together: where each one is written, which records it needs, what it changes, and where it leads.
Usage: python3 -I scripts/routes.py <repo root> [--json file]. Prints screens that can't be reached from the first screen or from the tabs."""
import glob, json, re, sys
root = sys.argv[1].rstrip("/"); parts = {}; screens = {}; names = {}
for f in sorted(glob.glob(root + "/**/src/main/**/*.kt", recursive=True)):
    if "/build/" in f: continue
    rel = f[len(root) + 1:]; module = rel.split("/src/")[0]; text = open(f, encoding="utf-8").read().split("\n")
    for n, l in enumerate(text, 1):
        for m in re.finditer(r'^    (\w+)\("([^"]+)", "([^"]+)", "((?:[^"\\]|\\.)*)"', l): names[m[1]] = (m[2], m[3], m[4])
    # A part begins at the start of a line and lasts until the next one that does.
    at = None; buf = []; start = 0
    def close():
        if at: parts.setdefault(at, []).append((module, rel, start, "\n".join(buf)))
    for n, l in enumerate(text, 1):
        if l and not l[0].isspace() and l[0] not in "})@/*":
            close(); m = re.search(r"\b(?:fun|val|class|object)\s+(?:<[^>]*>\s*)?(?:[A-Z]\w*(?:<[^>]*>)?\??\.)?`?(\w+)", l); at = m[1] if m else None; buf = [l]; start = n
        elif l.startswith("@Composable ") and re.search(r"\bfun\b", l): close(); m = re.search(r"\bfun\s+(?:<[^>]*>\s*)?(?:[A-Z]\w*\.)?(\w+)", l); at = m[1]; buf = [l]; start = n
        else: buf.append(l)
    close()
def braces(s, i):
    d = 0
    for j in range(i, len(s)):
        if s[j] == "{": d += 1
        elif s[j] == "}":
            d -= 1
            if d == 0: return s[i:j + 1]
    return s[i:]
for name, l in parts.items():
    for module, rel, start, text in l:
        for m in re.finditer(r"\bscreen\(Scr\.(\w+)\)\s*\{", text): screens[m[1]] = (module, rel, start + text[:m.start()].count("\n"), braces(text, m.end() - 1))
FRAMES = r"(?:Page|Loading|Frame|Opened|Planner|PaperList|People|Giving|Dashboard|Blessings|Settled|Guarded|PermissionPage|PinPage|RegisterPage|Attire)\(\s*(?:scr = )?Scr\.(\w+)"
def follow(code, module, seen):
    """The code of a screen with everything it calls in its own module or in core/ui."""
    out = [code]
    for n in set(re.findall(r"\b([A-Za-z]\w+)\s*(?=[({]|\.entries)|(?:::|\b(?=[A-Z][A-Z_]{2,}\b))(\w+)", code)):
        n = n[0] or n[1]
        for mod, rel, start, text in parts.get(n, []):
            if (mod == module or mod == "core/ui") and (n, rel) not in seen and "screen(Scr." not in text: seen[(n, rel)] = start; out += follow(text, module, seen)
    return out
result = {}
for s, (module, rel, line, code) in screens.items():
    seen = {}; text = "\n".join(follow(code, module, seen)); own = set(re.findall(FRAMES, code)) | {s}
    first = next((n for n in re.findall(r"\b((?!With[A-Z])[A-Z]\w+)\(", code) if any(p[0] == module for p in parts.get(n, []))), None); at = next(((p[1], p[2]) for p in parts.get(first, []) if p[0] == module), (rel, line)) if first else (rel, line)
    result[s] = dict(id=names[s][0], slug=names[s][1], name=names[s][2], module=module, file=at[0], line=at[1], function=first, reads=sorted(set(re.findall(r"\b(books|kitchen|guests|plans|things|papers|prefs|weddings|scanner|backupDesk)\(\)", text))), changes=sorted(set(re.findall(r"\bm\s*\.\s*(?:ledger|pantry|registry|setup|hub)\s*\.\s*(\w+)\(", text))), to=sorted((set(re.findall(r"\bScr\.(\w+)", text)) & set(screens)) - own))
todo = ["S001"]; ok = set()
while todo:
    s = todo.pop()
    if s in ok or s not in result: continue
    ok.add(s); todo += result[s]["to"] + (["S021", "S041", "S091", "S301", "S027"] if s == "S001" else [])
print(len(result), "screens,", len(ok), "can be reached"); print("not reached:", " ".join(sorted(set(result) - ok)) or "none")
if "--json" in sys.argv: json.dump(result, open(sys.argv[sys.argv.index("--json") + 1], "w"), indent=1)
