#!/usr/bin/env bash
# An emulator of this project's own: scripts/phone.sh start [36|31|37] | stop | adb … (WINDOW=" " shows it on the desktop) It uses its own adb server and a port others don't look at, so neither a real phone
# on the USB port nor somebody else's emulator is ever touched. It refuses to start when memory is short or another emulator is running.
set -u; cd "$(dirname "$0")/.."; export ANDROID_HOME="${ANDROID_HOME:-/home/l041/Android/sdk}" ANDROID_SDK_ROOT="${ANDROID_HOME:-/home/l041/Android/sdk}" JAVA_HOME="${JAVA_HOME:-/home/l041/Android/jdk}"
export ANDROID_AVD_HOME="$PWD/verification/avd" ANDROID_ADB_SERVER_PORT=5039; PORT=5640; SERIAL="emulator-$PORT"; ADB="$ANDROID_HOME/platform-tools/adb"
case "${1:-}" in
  adb) shift; exec "$ADB" -s "$SERIAL" "$@";;
  start)
    api="${2:-36}"; name="wedledger$api"; case "$api" in 31) image="system-images;android-31;default;x86_64";; 37) image="system-images;android-37.0;google_apis;x86_64";; *) image="system-images;android-$api;google_apis;x86_64";; esac
    "$ADB" -s "$SERIAL" get-state > /dev/null 2>&1 && { echo "running already"; exit 0; }
    pgrep -f "qemu-system.*-avd|emulator.*-avd" > /dev/null && { echo "another emulator is running; not starting a second one"; exit 1; }
    free=$(awk '/MemAvailable/ {print int($2/1024)}' /proc/meminfo); [ "$free" -lt 4400 ] && { echo "only $free MB free"; exit 1; }
    mkdir -p "$ANDROID_AVD_HOME"; if [ ! -d "$ANDROID_AVD_HOME/$name.avd" ]; then echo no | "$(ls -d "$ANDROID_HOME"/cmdline-tools/*/bin/avdmanager | head -1)" create avd -n "$name" -k "$image" -d medium_phone > /dev/null || exit 1
      printf 'hw.ramSize=2048\nhw.cpu.ncore=3\nvm.heapSize=256\ndisk.dataPartition.size=4G\nhw.keyboard=yes\nhw.camera.back=virtualscene\nhw.audioInput=no\nhw.audioOutput=no\nfastboot.forceColdBoot=yes\n' >> "$ANDROID_AVD_HOME/$name.avd/config.ini"; fi
    "$ADB" --one-device no-phone-here start-server > /dev/null 2>&1
    nohup "$ANDROID_HOME/emulator/emulator" -avd "$name" -port "$PORT" ${WINDOW:--no-window} -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 2048 -cores "${CORES:-3}" > verification/avd/log.txt 2>&1 &
    for i in $(seq 120); do [ "$("$ADB" -s "$SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && { "$ADB" -s "$SERIAL" shell 'settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put global animator_duration_scale 0' ; echo "ready after about $((i * 2)) s"; exit 0; }; sleep 2; done; echo "didn't start"; tail -5 verification/avd/log.txt; exit 1;;
  stop) "$ADB" -s "$SERIAL" emu kill 2>/dev/null; "$ADB" kill-server 2>/dev/null; echo stopped;;
  *) sed -n 2,3p "$0";;
esac
