#!/usr/bin/env bash
# Start-up times on this project's emulator: scripts/startup.sh <package> [tries]. Cold means the process was stopped before; warm means it was only in the background.
set -u; cd "$(dirname "$0")/.."; P="$1"; N="${2:-7}"; A="scripts/phone.sh adb"; C="$P/com.wedledger.app.MainActivity"
t() { $A shell am start -W -n "$C" | tr -d '\r' | awk -F': ' '/TotalTime/ {print $2}'; }
mid() { sort -n | awk '{a[NR]=$1} END {print "middle " a[int((NR+1)/2)] " ms, slowest " a[NR] " ms, of " NR}'; }
t > /dev/null; sleep 3; echo "cold: $(for i in $(seq $N); do $A shell am force-stop "$P"; sleep 2; t; sleep 1; done | mid)"
echo "warm: $(for i in $(seq $N); do $A shell input keyevent HOME; sleep 1; t; sleep 1; done | mid)"
