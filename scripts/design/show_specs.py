#!/usr/bin/env python3
"""Prints the outlines of a range of screens compactly: English only, without the header every screen has.
Usage: python3 -I scripts/design/show_specs.py <specs dir> 061 090   (or G01 G30; --hi keeps the Hindi)"""
import os, re, sys
hi = "--hi" in sys.argv; args = [a for a in sys.argv[1:] if a != "--hi"]
d, a, b = args[0], args[1].lower(), args[2].lower()
for f in sorted(os.listdir(d)):
    if not (a <= f.split("_")[0].lower() <= b and len(f.split("_")[0]) == len(a)): continue
    lines = open(os.path.join(d, f), encoding="utf-8").read().split("\n")
    print("##", lines[0][2:], "[" + lines[1][5:] + "]")
    noise = re.compile(r"^\s*(\(arrow_back\)|\(contrast\)|.*EN / हिन्दी|<button[^>]*> aria='Toggle theme'|<pinned.*>|<link>[^>]*> aria='Back.*|<button label-md>|.*(SCR-)?\w{3,7} · OFFLINE)$")
    for l in lines[3:]:
        if not l.strip() or noise.match(l): continue
        print(l if hi else l.split(" ⟂ ")[0])
