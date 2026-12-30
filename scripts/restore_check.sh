#!/usr/bin/env bash
# Backup and restore between two installations on this project's emulator: saves, wipes the app, restores into the empty one, compares, takes it back.
set -eu; cd "$(dirname "$0")/.."; P=com.wedledger.app.verify; A="scripts/phone.sh adb"; T=$(mktemp -d /tmp/wl_restore.XXXXXXXX); echo "Results in $T"
[ -n "${BUILT:-}" ] || scripts/gw -q :app:assembleOfflineVerify :app:assembleOfflineVerifyAndroidTest || exit 1; for f in app/build/outputs/apk/offline/verify/app-offline-verify.apk app/build/outputs/apk/androidTest/offline/verify/app-offline-verify-androidTest.apk; do $A install -r -t -g $f > /dev/null || exit 1; done
run() {
  local output="$T/$1.txt"
  $A shell am instrument -w -r -e class "com.wedledger.app.RestoreTest#$1" "$P.test/com.wedledger.app.TestRunner" > "$output" 2>&1
  if grep -q "^OK (1 test)" "$output"; then
    echo "$1 ok"
  elif [ -n "${2:-}" ] && grep -q 'shortMsg=Process crashed' "$output" && ! grep -q AssertionError "$output" &&
       [ "$($A exec-out run-as "$P" cat "files/check/$2")" = ok ]; then
    echo "$1 reached $2 before process exit"
  else
    echo "$1 FAILED"
    tail -20 "$output"
    exit 1
  fi
}
$A shell pm clear $P > /dev/null; $A shell pm grant $P android.permission.POST_NOTIFICATIONS > /dev/null 2>&1 || true; run one_save
for f in test.wlbackup print.txt; do $A exec-out run-as $P cat files/check/$f > $T/$f; done; ls -la $T/test.wlbackup $T/print.txt | awk '{print $5, $9}'
$A shell pm clear $P; $A shell pm grant $P android.permission.POST_NOTIFICATIONS > /dev/null 2>&1 || true; $A shell run-as $P mkdir -p files/check; for f in test.wlbackup print.txt; do $A push $T/$f /data/local/tmp/$f > /dev/null; $A shell "cat /data/local/tmp/$f | run-as $P sh -c 'cat > files/check/$f'"; $A shell rm /data/local/tmp/$f; done
run two_refused; run three_accept ready-to-restore; sleep 3; run four_same restored-and-compared; sleep 3; run five_undone; run six_picker; sed 's/^/  /' $T/print.txt | grep -E "expenses|payments|documents|stock|sound|true|false" | head -12
