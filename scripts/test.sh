#!/usr/bin/env bash
# Runs all tests of all modules on this computer (not the drawing of screens, that is draw.sh) and adds them up. Usage: scripts/test.sh [module like core:data …]
cd "$(dirname "$0")/.." || exit 1
results=(); tasks=(); for d in app core/* feature/*; do [ -d "$d/src/test" ] && find "$d/src/test" -name "*.kt" -print -quit | grep -q . || continue; m=":${d//\//:}"; [ $# -gt 0 ] && [[ " $* " != *" ${m#:} "* ]] && continue
  if [ "$d" = app ]; then task=testOfflineVerifyUnitTest
  elif grep -q android "$d/build.gradle.kts"; then task=testDebugUnitTest
  else task=test; fi
  tasks+=("$m:$task")
  if [ "$d" = app ]; then tasks+=(--tests '*Test'); fi
  results+=("$d/build/test-results/$task")
done
(( ${#tasks[@]} )) || { echo "No test modules selected" >&2; exit 2; }
(time timeout 590 scripts/gw -q "${tasks[@]}" --continue) > /tmp/wl_test.log 2>&1; status=$?; grep -E '^e: |^real' /tmp/wl_test.log | sort -u | cut -c1-260 | head -20
python3 -I scripts/test_report.py "$PWD" "${results[@]}" || exit 1
exit "$status"
