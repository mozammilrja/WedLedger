#!/usr/bin/env bash
# Shows the app in a window on the desktop, filled with the made-up wedding of the tests, for looking around by hand: scripts/show.sh
# It is the "verify" build, a separate app. Nothing of the made-up wedding is in the app that is released.
set -u; cd "$(dirname "$0")/.."; P=com.wedledger.app.verify; A="scripts/phone.sh adb"
scripts/gw -q :app:assembleOfflineVerify :app:assembleOfflineVerifyAndroidTest || exit 1
pgrep -f "qemu-system.*-port 5640.*-no-window" > /dev/null && { scripts/phone.sh stop; sleep 4; }
WINDOW=" " scripts/phone.sh start 36 || exit 1
for f in app/build/outputs/apk/offline/verify/app-offline-verify.apk app/build/outputs/apk/androidTest/offline/verify/app-offline-verify-androidTest.apk; do $A install -r -t -g $f > /dev/null || exit 1; done
$A shell am instrument -w -e class com.wedledger.app.ShowWedding $P.test/com.wedledger.app.TestRunner | grep -E "^OK|FAIL|Error"
$A shell 'settings put global window_animation_scale 1; settings put global transition_animation_scale 1; settings put global animator_duration_scale 1'
$A shell am start -n $P/com.wedledger.app.MainActivity > /dev/null && echo "WedLedger is open in the emulator window"
