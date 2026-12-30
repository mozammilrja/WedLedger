#!/usr/bin/env bash
# Starts the shrunk release on the running emulator and goes through its first pages by hand: scripts/release_try.sh offline|firebase [--build]
# Build first with --build, without an emulator: both together need more memory than this computer has.
# It is built with the emulator's processor added and signed with Android's public debug key, only for this try. Rebuild with scripts/release.sh afterwards.
set -euo pipefail; cd "$(dirname "$0")/.."; e="${1:?offline or firebase}"; E="${e^}"; A="scripts/phone.sh adb"; P=com.wedledger.app; D="verification/handover/release-try/$e"; mkdir -p "$D"
export PATH="${JAVA_HOME:-$HOME/Android/jdk}/bin:$PATH"; T="$(ls -d "${ANDROID_HOME:-$HOME/Android/sdk}"/build-tools/* | sort -V | tail -1)"; export JAVA_HOME="${JAVA_HOME:-$HOME/Android/jdk}"
if [ "${2:-}" = --build ]; then
  scripts/gw -q ":app:assemble${E}Release" -PemulatorAbi
  "$T/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --out "$D/try.apk" "$(ls app/build/outputs/apk/$e/release/*.apk)"; ls -la "$D/try.apk"; exit
fi
[ "$($A shell getprop ro.kernel.qemu | tr -d '\r')" = 1 ] || { echo "not an emulator"; exit 1; }
$A uninstall $P > /dev/null 2>&1 || true; $A install -g "$D/try.apk" | tail -1; $A logcat -c
page() { $A shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1; $A shell cat /sdcard/u.xml; }
# Taps the last thing with this text or description, since a field comes after its label; waits up to 15 s for it.
tap() { local at; for _ in $(seq 10); do at="$(page | python3 -I -c '
import html,re,sys
at=()
for n in map(html.unescape, re.findall(r"<node [^>]*>", sys.stdin.read())):
    if re.search(r"(text|content-desc)=\"" + re.escape(sys.argv[1]) + r"\"", n, re.I):
        a,b,c,d=map(int,re.search(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n).groups()); at=((a+c)//2,(b+d)//2)
print(*at)' "$1")"; [ -n "$at" ] && { $A shell input tap $at; sleep 1; return; }; sleep 1; done; echo "never came: $1"; shot missing; exit 1; }
shot() { $A exec-out screencap -p > "$D/$1.png"; }
$A shell am start -W -n $P/com.wedledger.app.MainActivity | grep TotalTime; sleep 2; shot 1-start
tap "Begin your wedding ledger"; shot 2-next
tap "Skip introduction"
for b in "Continue to theme" "Continue" "Set up offline mode" "Continue to permissions" "Allow camera access" "Allow microphone access" "Enable local reminders" "Continue to PIN security" "Continue without a PIN" "Create your first wedding"; do tap "$b"; done
shot 3-form; tap "Partner 1"; $A shell input text Aarav; tap "Partner 2"; $A shell input text Meera; sleep 1
for b in "Set wedding dates" "The date isn't fixed yet" "Create wedding" "Open home dashboard"; do tap "$b"; done
sleep 1; shot 4-home; page | grep -q "Aarav" && echo "wedding made"
for t in 1 2 3; do $A shell am force-stop $P; sleep 1; $A shell am start -W -n $P/com.wedledger.app.MainActivity | grep TotalTime; done
sleep 2; shot 5-after-restart; page | grep -q "Aarav" && echo "still there after the app was killed"
$A logcat -d > "$D/logcat.txt"; echo "crashes and ANRs: $(grep -cE "FATAL EXCEPTION|ANR in $P" "$D/logcat.txt" || true)"
$A uninstall $P > /dev/null
