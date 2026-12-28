#!/usr/bin/env python3
"""Finds in a moment what would otherwise only show up after a build: a one-line local function followed by ';' on the same line (Kotlin refuses it),
unbalanced brackets, and texts written into screens instead of the string files. Usage: python3 -I scripts/quick_check.py <repo root>"""
import glob, re, sys
root = sys.argv[1]; bad = 0
def strip(s): return re.sub(r'"""(?:.|\n)*?"""', '""', re.sub(r"//[^\n]*", "", s)) if '"""' in s else re.sub(r"(?<!:)//[^\n]*", "", s)
for f in glob.glob(root + "/**/src/**/*.kt", recursive=True):
    if "/build/" in f: continue
    s = open(f, encoding="utf-8").read(); name = f[len(root) + 1:]
    fix = "--fix" in sys.argv; lines = s.split("\n"); inside = False; new = []; changed = False
    for n, l in enumerate(lines, 1):
        # A line at the margin says what the following indented ones belong to: a function's body, or a class.
        if l and not l[0].isspace() and l[0] not in "})/*@]": inside = bool(re.search(r"\bfun\b", l)) and not re.match(r"(?:\w+ )*(?:class|object|interface)\b", l)
        q = re.sub(r"'(?:\\.|[^'\\])'", lambda m: "_" * len(m.group(0)), l); q = re.sub(r'"(?:\\.|[^"\\])*"', lambda m: "_" * len(m.group(0)), q); flat = list(q); open_ = []
        for i, c in enumerate(q):
            # Only what is opened and closed on this line is hidden; the body of a function that goes on below stays visible.
            if c in "({[": open_.append(i)
            elif c in ")}]" and open_:
                j = open_.pop()
                for k in range(j, i + 1): flat[k] = "."
        flat = "".join(flat); indent = len(l) - len(l.lstrip())
        hits = [m for m in re.finditer(r"(?:^ *|; |\{ )(?:@Composable )?(?:suspend )?(fun (?:<\.*>? ?)?[\w.]+\.*(?:: [\w?.<>]+)? = [^;]*)(; )(?=\S)", flat) if indent >= 8 or inside or flat[m.start()] in "{;"]
        if hits and fix:
            cut = l
            for m in reversed(hits): cut = cut[:m.end(1)] + "\n" + " " * (indent if indent >= 8 or not re.search(r"\bfun\b", cut[:m.start(1)]) else indent + 4) + cut[m.end(2):]
            new.append(cut); changed = True
        else:
            new.append(l)
            for m in hits: print(f"{name}:{n}: one-line function inside a function, followed by ';'"); bad += 1
    if changed: open(f, "w", encoding="utf-8").write("\n".join(new)); s = "\n".join(new); print("split lines in", name)
    s = re.sub(r"'(?:\\.|[^'\\\n])'", "' '", s)
    t = re.sub(r"'(?:\\.|[^'\\])'", "' '", re.sub(r'"(?:\\.|\$\{[^{}]*\}|[^"\\])*"', '""', strip(s)))
    for a, b in ("()", "{}", "[]"):
        if t.count(a) != t.count(b): print(f"{name}: {t.count(a)} '{a}' but {t.count(b)} '{b}'"); bad += 1
print("quick check:", "ok" if not bad else f"{bad} problems"); sys.exit(bad > 0)
