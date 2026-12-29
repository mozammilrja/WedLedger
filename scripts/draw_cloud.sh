#!/usr/bin/env bash
# Draws the nine pages of the Firebase edition in all their states, both languages and themes: scripts/draw_cloud.sh [--accept] [A01,SY02…]
cd "$(dirname "$0")/.."; accept=""; [ "${1:-}" = --accept ] && { accept="-Paccept"; shift; }; rm -f verification/native/{problems,looks,changes}_90.*
timeout 560 scripts/gw -q :app:testFirebaseVerifyUnitTest --tests '*DrawCloud' -Pfull $accept ${1:+-Pshots=$1} --continue > /tmp/wl_cloud.log 2>&1; grep -E '^e: ' /tmp/wl_cloud.log | sed "s#file://$PWD/##" | cut -c1-240 | sort -u | head -20
echo "pictures: $(grep -c . verification/native/looks_90.tsv)"; grep . verification/native/problems_90.txt | head -60
[ -n "$accept" ] && python3 -I - "$PWD" <<'PY'
import sys
r = sys.argv[1]; p = r + "/app/src/test/resources/looks.tsv"
d = {l.split("\t")[0]: l for f in (p, r + "/verification/native/looks_90.tsv") for l in open(f, encoding="utf-8").read().split("\n") if l}
open(p, "w", encoding="utf-8").write("\n".join(d[k] for k in sorted(d)) + "\n"); print("accepted", len(d))
PY
true
