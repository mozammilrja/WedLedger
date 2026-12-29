#!/usr/bin/env bash
# Runs all tests of all modules on this computer (not the drawing of screens, that is draw.sh) and adds them up. Usage: scripts/test.sh [module like core:data …]
cd "$(dirname "$0")/.." || exit 1
tasks=(); for d in app core/* feature/*; do [ -d "$d/src/test" ] || continue; m=":${d//\//:}"; [ $# -gt 0 ] && [[ " $* " != *" ${m#:} "* ]] && continue
  if [ "$d" = app ]; then tasks+=("$m:testOfflineVerifyUnitTest" --tests '*Test'); elif grep -q android "$d/build.gradle.kts"; then tasks+=("$m:testDebugUnitTest"); else tasks+=("$m:test"); fi; done
(time timeout 590 scripts/gw -q "${tasks[@]}" --continue) > /tmp/wl_test.log 2>&1; grep -E '^e: |^real' /tmp/wl_test.log | sort -u | cut -c1-260 | head -20
python3 -I scripts/test_report.py "$PWD"
