#!/usr/bin/env bash
# Draws screens with the rendering harness: scripts/draw.sh [--full] [--accept] [S021,S041…]. --accept keeps the new pictures as the ones later drawings are compared with (only from a full run: a few screens show what others before them have done). MORE="-Psize=360x760 -Pletters=1.5" tries another width or larger letters. Pictures and findings go to verification/native. Without names: all registered screens.
cd "$(dirname "$0")/.."; python3 -I scripts/strings.py "$PWD" > /tmp/wl_strings.log 2>&1 || { tail -12 /tmp/wl_strings.log; exit 1; }; full=""; [ "${1:-}" = --full ] && { full="-Pfull"; shift; }; accept=""; [ "${1:-}" = --accept ] && { accept="-Paccept"; shift; }
rm -f verification/native/problems_*.txt verification/native/looks_*.tsv verification/native/changes_*.txt
(time timeout 580 scripts/gw -q ${ALSO:-} :app:testOfflineVerifyUnitTest --tests '*DrawScreens*' $full $accept ${MORE:-} ${1:+-Pshots=$1} --continue) > /tmp/wl_draw.log 2>&1; grep -E '^e: |real|went wrong' /tmp/wl_draw.log | sed "s#file://$PWD/##" | cut -c1-280 | sort -u | head -30
echo "pictures: $(ls verification/native/*.png 2>/dev/null | wc -l)"; cat verification/native/problems_*.txt 2>/dev/null | grep . | sort | uniq > /tmp/wl_problems.txt; echo "findings: $(wc -l < /tmp/wl_problems.txt)"; head -${LINES_SHOWN:-40} /tmp/wl_problems.txt
echo "changed since they were accepted: $(cat verification/native/changes_*.txt 2>/dev/null | grep -c .)"
[ -n "$accept" ] && python3 -I - "$PWD" <<'PY'
import glob, os, sys
p = sys.argv[1] + "/app/src/test/resources/looks.tsv"; old = open(p, encoding="utf-8").read().split("\n") if os.path.exists(p) else []
d = {l.split("\t")[0]: l for l in old if l}; new = [l for f in glob.glob(sys.argv[1] + "/verification/native/looks_*.tsv") for l in open(f, encoding="utf-8").read().split("\n") if l]
d.update({l.split("\t")[0]: l for l in new}); open(p, "w", encoding="utf-8").write("\n".join(d[k] for k in sorted(d)) + "\n"); print("accepted", len(new), "of", len(d), "pictures")
PY
true
