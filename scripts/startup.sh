#!/usr/bin/env bash
# Measure launches on this project's verification emulator only.
set -euo pipefail
cd "$(dirname "$0")/.."
package="${1:?usage: scripts/startup.sh package [tries]}"
tries="${2:-7}"
[[ "$tries" =~ ^[1-9][0-9]*$ ]] || exit 2
device() { scripts/phone.sh adb shell "$@"; }
launch() {
  device am start -W -n "$package/com.wedledger.app.MainActivity" | tr -d '\r' |
    awk '/^TotalTime: [0-9]+$/ {print $2; found=1} END {if (!found) exit 1}'
}
measure() {
  local mode="$1" i
  for ((i=0; i<tries; i++)); do
    if [[ "$mode" == cold ]]; then
      device am force-stop "$package" >/dev/null
      sleep 2
    else
      device input keyevent HOME >/dev/null
      sleep 1
    fi
    launch || return 1
    sleep 1
  done | sort -n | awk -v n="$tries" -v mode="$mode" '
    {a[NR]=$1}
    END {
      if (NR != n) {print mode, "launch timing incomplete" > "/dev/stderr"; exit 1}
      print mode, "median", (a[int((n+1)/2)]+a[int((n+2)/2)])/2, "ms, slowest", a[n], "ms, of", n
    }'
}
launch >/dev/null
sleep 3
measure cold
measure warm
