#!/usr/bin/env bash
# The Firebase edition on this project's Android emulator against the Firebase emulators on this computer: scripts/cloud_check.sh [method]
# BUILT=1 uses the APKs that are there. A build beside a running emulator can exhaust the memory.
# Everything stays on this computer: the project "demo-wedledger" exists nowhere else, and no Google account takes part.
set -eu -o pipefail; cd "$(dirname "$0")/.."; P=com.wedledger.app.verify; A="scripts/phone.sh adb"; export PATH="${JAVA_HOME:-/home/l041/Android/jdk}/bin:$PATH"
[ -n "${BUILT:-}" ] || scripts/gw -q :app:assembleFirebaseVerify :app:assembleFirebaseVerifyAndroidTest -PuseFirebaseEmulators=true > /tmp/wl_cloud_build.log 2>&1 || { grep -E "^e: |went wrong" -A3 /tmp/wl_cloud_build.log | sed "s#file://$PWD/##" | cut -c1-260 | head -30; exit 1; }
scripts/phone.sh start 36 | tail -1
for f in app/build/outputs/apk/firebase/verify/app-firebase-verify.apk app/build/outputs/apk/androidTest/firebase/verify/app-firebase-verify-androidTest.apk; do timeout 240 $A install -r -t -g $f > /dev/null || exit 1; done
cat > /tmp/wl_cloud_run.sh <<RUN
timeout 540 $A shell am instrument -w -r -e class com.wedledger.app.cloud.CloudTest${1:+#$1} $P.test/com.wedledger.app.TestRunner > /tmp/wl_instrument.txt 2>&1
RUN
firebase-tests/node_modules/.bin/firebase emulators:exec --only auth,firestore --project demo-wedledger "bash /tmp/wl_cloud_run.sh" > /tmp/wl_emulators.log 2>&1
grep -E "^OK|^FAILURES|^Tests run|^Time|shortMsg" /tmp/wl_instrument.txt || true
grep -A7 "^INSTRUMENTATION_STATUS: stack=" /tmp/wl_instrument.txt | cut -c1-900 | head -40 || true
grep -Eq "^OK \([1-9][0-9]* tests?\)" /tmp/wl_instrument.txt
