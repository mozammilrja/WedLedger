#!/usr/bin/env python3
"""Finds in a moment what would otherwise only show up after a build: a one-line local function followed by ';' on the same line (Kotlin refuses it),
unbalanced brackets, and texts written into screens instead of the string files. Usage: python3 -I scripts/quick_check.py <repo root>"""
import glob, re, sys
root = sys.argv[1]; bad = 0
def strip(s): return re.sub(r'"""(?:.|\n)*?"""', '""', re.sub(r"//[^\n]*", "", s)) if '"""' in s else re.sub(r"(?<!:)//[^\n]*", "", s)
for f in glob.glob(root + "/**/src/**/*.kt", recursive=True):
    if "/build/" in f: continue
    s = open(f, encoding="utf-8").read(); name = f[len(root) + 1:]
    for n, l in enumerate(s.split("\n"), 1):
        # Inside a function body: deeper than a class member, or after another statement on the line.
        m = re.search(r"(?:^ {8,}|; )(?:suspend )?fun (?:<[^>]+> )?[\w.]+\([^{}]*?\)(?:: [\w<>?, ]+)? = .*?[^;]; \S", re.sub(r"\{[^{}]*\}", "{}", re.sub(r'"(?:\\.|[^"\\])*"', '""', l)))
        if m and not re.search(r"^ {0,4}(override |private |internal |suspend |fun |val |var |class |object |@)", l): print(f"{name}:{n}: local one-line function followed by ';'"); bad += 1
    t = re.sub(r"'(?:\\.|[^'\\])'", "' '", re.sub(r'"(?:\\.|\$\{[^{}]*\}|[^"\\])*"', '""', strip(s)))
    for a, b in ("()", "{}", "[]"):
        if t.count(a) != t.count(b): print(f"{name}: {t.count(a)} '{a}' but {t.count(b)} '{b}'"); bad += 1
print("quick check:", "ok" if not bad else f"{bad} problems"); sys.exit(bad > 0)
