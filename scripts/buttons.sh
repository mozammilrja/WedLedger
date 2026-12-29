#!/usr/bin/env bash
# Presses every button of every screen on this computer and lists the ones that do nothing or fail: scripts/buttons.sh [S021,S041…]
cd "$(dirname "$0")/.."; rm -f verification/native/buttons_*.txt; (time timeout 1500 scripts/gw -q :app:testOfflineVerifyUnitTest --tests '*.Buttons*' ${1:+-Pshots=$1} --continue) > /tmp/wl_buttons.log 2>&1; grep -E '^e: |^real' /tmp/wl_buttons.log | cut -c1-240 | sort -u | head
grep -h '^pressed' verification/native/buttons_*.txt | awk '{p+=$2; s+=$4} END {print p, "buttons pressed on", s, "screens"}'; grep -hv '^pressed' verification/native/buttons_*.txt | grep . | sort -u > /tmp/wl_buttons.txt; echo "findings: $(wc -l < /tmp/wl_buttons.txt)"; head -${LINES_SHOWN:-60} /tmp/wl_buttons.txt
