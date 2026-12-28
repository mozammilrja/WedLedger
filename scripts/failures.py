#!/usr/bin/env python3
"""Shows only the failed tests of the last run, with their messages. Usage: python3 -I scripts/failures.py <repo root> [part of a module path]"""
import glob, sys, xml.etree.ElementTree as ET
root = sys.argv[1]; part = sys.argv[2] if len(sys.argv) > 2 else ""; n = 0
for f in sorted(glob.glob(f"{root}/**/build/test-results/**/TEST-*.xml", recursive=True)):
    if part not in f: continue
    for c in ET.parse(f).getroot().iter("testcase"):
        for x in list(c.findall("failure")) + list(c.findall("error")):
            n += 1; lines = (x.text or "").split("\n"); at = next((l.strip() for l in lines if "com.wedledger" in l and "(" in l and l.strip().startswith("at ")), "")
            print(f"✗ {c.get('classname').split('.')[-1]} · {c.get('name')}\n   {(x.get('message') or lines[0])[:int(sys.argv[3]) if len(sys.argv) > 3 else 600]}\n   {at[:160]}")
print(n, "failed")
