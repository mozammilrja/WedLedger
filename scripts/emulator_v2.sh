#!/usr/bin/env bash
# Checkpoint complete Android screenshot batches. Install the matching verify and test APKs first.
set -euo pipefail
cd "$(dirname "$0")/.."
adb36() { scripts/phone.sh adb "$@"; }
[[ "$(adb36 shell getprop ro.kernel.qemu | tr -d '\r')" == 1 && "$(adb36 shell getprop ro.build.version.sdk | tr -d '\r')" == 36 ]] || exit 2
P=com.wedledger.app.verify
D=verification/v2
mkdir -p "$D"
for batch in "${@:-A B C D E F}"; do
  for c in $batch; do
    case "$c" in
      A|B|C|D|E|F) class="Shots$c"; mark=$(($(printf '%d' "'$c") - 65));;
      cloud) class=cloud.DrawCloud; mark=90;;
      *) exit 2;;
    esac
    dir="$D/$c"
    mkdir -p "$dir"
    key=$(adb36 shell "pm path $P; pm path $P.test")
    if [[ -f "$dir/complete" && "$(cat "$dir/complete")" == "$key" ]] && (cd "$dir" && sha256sum -c --quiet checksums); then continue; fi
    echo "$(date -Iseconds) starting $c"
    adb36 shell run-as "$P" rm -rf files/native
    adb36 shell am instrument -w -r -e class "com.wedledger.app.$class" -e full true "$P.test/com.wedledger.app.TestRunner" > "$dir/run.txt"
    adb36 exec-out run-as "$P" tar -C files/native -cf - . | tar -C "$dir" -xf -
    (cd "$dir" && sha256sum *.webp "problems_$mark.txt" >checksums)
    echo "$(date -Iseconds) $c $(find "$dir" -name '*.webp' |wc -l) images"
    if grep -q '^OK (1 test)' "$dir/run.txt"; then printf '%s\n' "$key" > "$dir/complete"; else echo "Inspect $dir/run.txt"; fi
  done
done
