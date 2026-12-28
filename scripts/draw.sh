#!/usr/bin/env bash
# Draws screens with the rendering harness: scripts/draw.sh [--full] [S021,S041…]. MORE="-Psize=360x760 -Pletters=1.5" tries another width or larger letters. Pictures and findings go to verification/native. Without names: all registered screens.
cd "$(dirname "$0")/.."; python3 -I scripts/quick_check.py "$PWD" --fix && python3 -I scripts/quick_check.py "$PWD" > /dev/null || exit 1; python3 -I scripts/strings.py "$PWD" > /tmp/wl_strings.log 2>&1 || { tail -12 /tmp/wl_strings.log; exit 1; }; full=""; [ "${1:-}" = --full ] && { full="-Pfull"; shift; }
rm -f verification/native/problems_*.txt
(time timeout 580 scripts/gw -q ${ALSO:-} :app:testVerifyUnitTest --tests '*DrawScreens*' $full ${MORE:-} ${1:+-Pshots=$1} --continue) > /tmp/wl_draw.log 2>&1; grep -E '^e: |real|went wrong' /tmp/wl_draw.log | sed "s#file://$PWD/##" | cut -c1-280 | sort -u | head -30
echo "pictures: $(ls verification/native/*.png 2>/dev/null | wc -l)"; cat verification/native/problems_*.txt 2>/dev/null | grep . | sort | uniq > /tmp/wl_problems.txt; echo "findings: $(wc -l < /tmp/wl_problems.txt)"; head -${LINES_SHOWN:-40} /tmp/wl_problems.txt
