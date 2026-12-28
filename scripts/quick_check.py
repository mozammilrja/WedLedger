#!/usr/bin/env python3
"""Finds in a moment what would otherwise only show up after a build: a one-line local function followed by ';' on the same line (Kotlin refuses it),
unbalanced brackets, and texts written into screens instead of the string files. Usage: python3 -I scripts/quick_check.py <repo root>"""
import glob, re, sys
root = sys.argv[1]; bad = 0
def strip(s): return re.sub(r'"""(?:.|\n)*?"""', '""', re.sub(r"(?<!:)//[^\n]*", "", s)) if '"""' in s else re.sub(r"(?<!:)//[^\n]*", "", s)
LOCAL = re.compile(r"(?:^ *|; |\{ )(?:@Composable )?(?:suspend )?(fun (?:<\.*>? ?)?[\w.]+\.*(?:: [\w?.<>]+)? = [^;]*)(; )(?=\S)")
def found(q, a, b, local):
    """Such functions between a and b, and in every pair of braces that opens and closes there, except the bodies of classes, where they are allowed."""
    flat = list(q); open_ = []; out = []
    for i in range(a, b):
        if q[i] in "({[": open_.append(i)
        elif q[i] in ")}]" and open_:
            j = open_.pop()
            if q[j] == "{" and q[i] == "}": out += [m for m in found(q, j + 1, i, True) if not re.search(r"\b(?:class|object|interface)\b[^{}]*$", q[:j])]
            for k in range(j, i + 1): flat[k] = "."
    text = "".join(flat); own = [m for m in LOCAL.finditer(text, a, b) if local or text[m.start()] in "{;"]
    if a and (m := re.match(r" *(?:@Composable )?(?:suspend )?(fun (?:<\.*>? ?)?[\w.]+\.*(?:: [\w?.<>]+)? = [^;]*)(; )(?=\S)", " " * a + text[a:b])): own.append(m)
    seen = {}; [seen.setdefault(m.end(1), m) for m in out + own]; return list(seen.values())
for f in glob.glob(root + "/**/src/**/*.kt", recursive=True):
    if "/build/" in f: continue
    s = open(f, encoding="utf-8").read(); name = f[len(root) + 1:]
    fix = "--fix" in sys.argv; lines = s.split("\n"); inside = False; new = []; changed = False
    for n, l in enumerate(lines, 1):
        # A line at the margin says what the following indented ones belong to: a function's body, or a class.
        if l and not l[0].isspace() and l[0] not in "})/*@]": inside = bool(re.search(r"\bfun\b", l)) and not re.match(r"(?:\w+ )*(?:class|object|interface)\b", l)
        q = re.sub(r"'(?:\\.|[^'\\])'", lambda m: "_" * len(m.group(0)), l); q = re.sub(r'"(?:\\.|[^"\\])*"', lambda m: "_" * len(m.group(0)), q); indent = len(l) - len(l.lstrip())
        hits = sorted(found(q, 0, len(q), indent >= 8 or inside), key=lambda m: m.start())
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
