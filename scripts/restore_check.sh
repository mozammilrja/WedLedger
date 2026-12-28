#!/usr/bin/env bash
# Backup and restore between two installations on this project's emulator: saves, wipes the app, restores into the empty one, compares, takes it back.
set -u; cd "$(dirname "$0")/.."; P=com.wedledger.app.verify; A="scripts/phone.sh adb"; T=/tmp/wl_restore; mkdir -p $T
scripts/gw -q :app:assembleVerify :app:assembleVerifyAndroidTest || exit 1; for f in app/build/outputs/apk/verify/app-verify.apk app/build/outputs/apk/androidTest/verify/app-verify-androidTest.apk; do $A install -r -t -g $f > /dev/null || exit 1; done
run() { $A shell am instrument -w -r -e class com.wedledger.app.RestoreTest#$1 $P.test/com.wedledger.app.TestRunner > $T/$1.txt 2>&1; if grep -q "^OK" $T/$1.txt; then echo "$1 ok"; elif [ "${2:-}" = closes ] && grep -q "Process crashed\|crashed" $T/$1.txt && ! grep -q "AssertionError" $T/$1.txt; then echo "$1 ok (the app closed itself)"; else echo "$1 FAILED"; grep -A3 "stack=" $T/$1.txt | cut -c1-900 | head -6; fi; }
$A shell pm clear $P > /dev/null; $A shell pm grant $P android.permission.POST_NOTIFICATIONS; run one_save
for f in test.wlbackup print.txt; do $A exec-out run-as $P cat files/check/$f > $T/$f; done; ls -la $T/test.wlbackup $T/print.txt | awk '{print $5, $9}'
$A shell pm clear $P; $A shell pm grant $P android.permission.POST_NOTIFICATIONS; $A shell run-as $P mkdir -p files/check; for f in test.wlbackup print.txt; do $A push $T/$f /data/local/tmp/$f > /dev/null; $A shell "cat /data/local/tmp/$f | run-as $P sh -c 'cat > files/check/$f'"; $A shell rm /data/local/tmp/$f; done
run two_refused; run three_accept closes; sleep 3; run four_same closes; sleep 3; run five_undone; run six_picker; sed 's/^/  /' $T/print.txt | grep -E "expenses|payments|documents|stock|sound|true|false" | head -12
