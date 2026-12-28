#!/usr/bin/env python3
"""Turns "name ~ English ~ Hindi" lines into strings/<feature>.tsv. Usage: python3 -I scripts/texts.py <repo root> <feature> <file> [--add]"""
import sys
root, feature, source = sys.argv[1:4]; out = []
for n, l in enumerate(open(source, encoding="utf-8"), 1):
    if not l.strip(): continue
    p = [x.strip() for x in l.rstrip("\n").split(" ~ ")]
    if len(p) != 3 or not all(p): sys.exit(f"line {n}: name ~ English ~ Hindi expected: {l[:80]!r}")
    out.append("\t".join(p))
open(f"{root}/strings/{feature}.tsv", "a" if "--add" in sys.argv else "w", encoding="utf-8").write("\n".join(out) + "\n"); print(len(out), "texts")
