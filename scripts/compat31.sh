#!/usr/bin/env bash
# Android 12, the oldest version the app supports: scripts/compat31.sh start | stop. Everything else goes through scripts/phone.sh adb.
# It borrows the emulator "buildledger31" of another project and starts it read-only: whatever happens there is thrown away when it stops.
set -u; cd "$(dirname "$0")/.."; export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/sdk}" ANDROID_AVD_HOME="$HOME/.android/avd" ANDROID_ADB_SERVER_PORT=5039; ADB="$ANDROID_HOME/platform-tools/adb"
case "${1:-}" in
  start)
    pgrep -f "qemu-system.*-avd" > /dev/null && { echo "another emulator is running"; exit 1; }
    [ "$(awk '/MemAvailable/ {print int($2/1024)}' /proc/meminfo)" -lt 4400 ] && { echo "too little memory"; exit 1; }
    "$ADB" --one-device no-phone-here start-server > /dev/null 2>&1
    nohup "$ANDROID_HOME/emulator/emulator" -avd buildledger31 -read-only -port 5640 -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 2048 -cores "${CORES:-3}" > /tmp/wl_emulator31.log 2>&1 &
    for i in $(seq 120); do [ "$("$ADB" -s emulator-5640 shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && { "$ADB" -s emulator-5640 shell 'getprop ro.build.version.sdk; settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put global animator_duration_scale 0'; echo "ready after about $((i*2)) s"; exit 0; }; sleep 2; done
    tail -5 /tmp/wl_emulator31.log; exit 1;;
  stop) scripts/phone.sh stop;;
  *) sed -n 2,3p "$0";;
esac
