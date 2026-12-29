#!/usr/bin/env bash
# Pictures of the screens from this project's emulator: scripts/shots.sh [S021,S041…]. Without names all of them, in both languages and themes (about 15 minutes). They land in verification/phone.
set -u; cd "$(dirname "$0")/.."; P=com.wedledger.app.verify; A="scripts/phone.sh adb"; D=verification/phone; mkdir -p $D
scripts/gw -q :app:assembleOfflineVerify :app:assembleOfflineVerifyAndroidTest || exit 1; for f in app/build/outputs/apk/offline/verify/app-offline-verify.apk app/build/outputs/apk/androidTest/offline/verify/app-offline-verify-androidTest.apk; do $A install -r -t -g $f > /dev/null || exit 1; done
$A shell run-as $P rm -rf files/native; : > /tmp/wl_shots.txt
for c in A B C D E F; do $A shell am instrument -w -r -e class com.wedledger.app.Shots$c -e full true ${1:+-e shots $1} ${SIZE:+-e size $SIZE} $P.test/com.wedledger.app.TestRunner >> /tmp/wl_shots.txt 2>&1; done
grep -E "^OK|^FAILURES|shortMsg|crashed" /tmp/wl_shots.txt | sort | uniq -c; $A exec-out run-as $P tar -C files/native -cf - . | tar -C $D -xf -
cat $D/problems_*.txt | grep . | sort -u > /tmp/wl_phone_problems.txt; echo "pictures $(ls $D/*.webp | wc -l), findings $(grep -vc 'not translated' /tmp/wl_phone_problems.txt)"; grep -v "not translated" /tmp/wl_phone_problems.txt | head -30
