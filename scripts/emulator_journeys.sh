#!/usr/bin/env bash
# Run from the root after building the offline verification pair. Only synthetic data belongs in the isolated AVD.
set -euo pipefail
cd "$(dirname "$0")/.."
P=com.wedledger.app.verify
D=verification/v2
mkdir -p "$D"
adb36() { scripts/phone.sh adb "$@"; }
[[ "$(adb36 shell getprop ro.kernel.qemu | tr -d '\r')" == 1 && "$(adb36 shell getprop ro.build.version.sdk | tr -d '\r')" == 36 ]]
install_pair() {
  adb36 install -r -g -t app/build/outputs/apk/offline/verify/app-offline-verify.apk
  adb36 install -r -g -t app/build/outputs/apk/androidTest/offline/verify/app-offline-verify-androidTest.apk
}
screen_check() {
    local dir="$D/recheck"
    mkdir -p "$dir"
    adb36 shell run-as "$P" rm -rf files/native
    for part in A B C D E F; do
        adb36 shell am instrument -w -r -e class com.wedledger.app.Shots"$part" -e full true -e shots S013,S014,S055,S056,S109,S287,S321 "$P.test/com.wedledger.app.TestRunner" > "$dir/$part.txt"
    done
    adb36 exec-out run-as "$P" tar -C files/native -cf - . | tar -C "$dir" -xf -
    (cd "$dir" && sha256sum *.webp problems_*.txt >checksums)
    [[ $(grep -l '^OK (1 test)' "$dir"/?.txt |wc -l) == 6 && $(find "$dir" -name '*.webp'|wc -l) -ge 28 ]]
}
test_class() {
    local name=$1
    echo "$(date -Iseconds) $name"
    adb36 shell am instrument -w -r -e class "com.wedledger.app.$name" "$P.test/com.wedledger.app.TestRunner" > "$D/$name.txt"
    grep -E '^(OK|Time:|FAILURES|Tests run:|INSTRUMENTATION_RESULT: shortMsg)' "$D/$name.txt" || true
    if ! grep -Eq '^OK \([1-9][0-9]* tests?\)' "$D/$name.txt"; then failed=1; fi
}
failed=0
install_pair
if (($#)); then
  for name in "$@"; do test_class "$name"; done
else
  screen_check
  ime=$(adb36 shell settings get secure show_ime_with_hard_keyboard |tr -d '\r')
  restore_ime() {
    if [[ "$ime" == null ]]; then adb36 shell settings delete secure show_ime_with_hard_keyboard; else adb36 shell settings put secure show_ime_with_hard_keyboard "$ime"; fi
  }
  trap restore_ime EXIT
  adb36 shell settings put secure show_ime_with_hard_keyboard 1
  test_class SystemTest#backDismissesKeyboardAndPreservesTheForm
  restore_ime
  trap - EXIT
  test_class FirstStartTest
  test_class ScenarioTest
  # The IME check needs its own Android setting and runs separately.
  for name in everythingOnTheDiskIsEncrypted theLockHidesTheAppAndKeepsWhatWasTyped reminderArrives oneWeddingNeverSeesTheOther aBackupWhoseSumsDisagreeComesWithAWarning; do
    test_class "SystemTest#$name"
  done
  test_class EveryScreenTest
  for name in opened-empty opened-filled; do adb36 exec-out run-as "$P" cat "files/check/$name.txt" > "$D/$name.txt"; done
  test_class BigDataTest
  adb36 exec-out run-as "$P" cat files/check/measured.txt > "$D/measured.txt"
fi
exit "$failed"
