#!/usr/bin/env python3
"""Lists the texts that code uses but nobody has written yet, with the values they are given. Usage: python3 -I scripts/missing_texts.py <repo root>"""
import glob, re, subprocess, sys
root = sys.argv[1]; out = subprocess.run([sys.executable, "-I", root + "/scripts/strings.py", root], capture_output=True, text=True).stdout
print("\n".join(l for l in out.split("\n") if l and not l.startswith("  ")))
names = re.findall(r"^  (\w+)$", out, re.M); src = "".join(open(f, encoding="utf-8").read() for f in glob.glob(root + "/**/src/main/**/*.kt", recursive=True) if "/build/" not in f)
def values(n):
    best = ""
    for m in re.finditer(r"R\.string\." + n + r"\b,\s*", src):
        depth = 0; j = m.end()
        while j < len(src):
            if src[j] in "([{": depth += 1
            elif src[j] in ")]}":
                if depth == 0: break
                depth -= 1
            j += 1
        a = " ".join(src[m.end():j].split()).rstrip(",")
        if len(a) < 140 and not re.match(r"Tone|true|Scr|R\.string|Modifier|field\(|listOf", a): best = a
    return f"({best})" if best else ""
print(len(names)); print("; ".join(n + values(n) for n in names))
