#!/usr/bin/env python3
"""Adds up JUnit results of all modules and lists failures. Usage: python3 -I scripts/test_report.py [repo root]"""
import glob, os, sys, xml.etree.ElementTree as E
root = sys.argv[1] if len(sys.argv) > 1 else os.getcwd(); total = bad = skip = 0
directories = [os.path.join(root, d) for d in sys.argv[2:]] or glob.glob(root + "/**/build/test-results/*", recursive=True)
files = {}
for directory in directories:
    reports = glob.glob(directory + "/*.xml")
    if not reports and len(sys.argv) > 2:
        print("No test reports in", directory)
        bad += 1
    files.setdefault(directory.split("/build/")[0], []).extend(reports)
for mod in sorted(files):
    t = f = k = 0; s = 0.0
    for p in files[mod]:
        r = E.parse(p).getroot(); t += int(r.get("tests")); f += int(r.get("failures")) + int(r.get("errors")); k += int(r.get("skipped")); s += float(r.get("time"))
        for c in r.iter("testcase"):
            for x in list(c.findall("failure")) + list(c.findall("error")):
                at = next((l.strip() for l in (x.text or "").split("\n") if "com.wedledger" in l and "Test" in l), "")
                print("FAILED", c.get("classname").split(".")[-1], "|", c.get("name"), "|", (x.get("message") or "")[:220], "|", at)
        for l in ((r.findtext("system-out") or "").split("\n")):
            if l.startswith("MEASURED"): print(l)
    print("%-28s tests %4d  failed %d  skipped %d  %.1f s" % (os.path.relpath(mod, root), t, f, k, s)); total += t; bad += f; skip += k
print("TOTAL %d, failed %d, skipped %d" % (total, bad, skip)); sys.exit(bad > 0)
