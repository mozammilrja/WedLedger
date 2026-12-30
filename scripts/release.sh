#!/usr/bin/env bash
# Builds what is handed over, both editions, looks into the finished files, and writes their checksums: scripts/release.sh [--package]   (--package: use what is built already)
# The files land in release/ (not in git). Without release-keystore.properties (docs/SIGNING_GUIDE.md) they stay unsigned and say so in their names; no key is ever made here.
set -euo pipefail
export JAVA_HOME="${JAVA_HOME:-$HOME/Android/jdk}"; export PATH="$JAVA_HOME/bin:$PATH"
cd "$(dirname "$0")/.."
sdk="${ANDROID_HOME:-$HOME/Android/sdk}"; tools="$(ls -d "$sdk"/build-tools/* | sort -V | tail -1)"
version="$(sed -n 's/^ *versionName = "\(.*\)"/\1/p' app/build.gradle.kts | head -1)"
code="$(sed -n 's/^ *versionCode = \([0-9]*\).*/\1/p' app/build.gradle.kts | head -1)"
if [ "${1:-}" != --package ]; then
  echo "== building $version ($code)"
  # Bundles go to Google Play and may carry a key of their own (docs/SIGNING_GUIDE.md). It is only asked for when its file is there.
  upload=(); [ -f upload-keystore.properties ] && upload=(-Psigning=upload-keystore)
  scripts/gw -q :app:assembleOfflineRelease :app:assembleOfflineDebug
  scripts/gw -q :app:assembleFirebaseRelease
  scripts/gw -q :app:bundleOfflineRelease :app:bundleFirebaseRelease "${upload[@]}"
fi
out="$(mktemp -d "$PWD/.release.XXXXXX")"; trap 'rm -rf "$out"' EXIT; chmod 755 "$out"; mkdir -p "$out/tools"
for e in offline firebase; do
  E="${e^}"; apk="$(ls app/build/outputs/apk/$e/release/*.apk)"; mark=""; case "$apk" in *unsigned*) mark=-UNSIGNED ;; esac
  n="WedLedger-$version-$e-release$mark"; map="app/build/outputs/mapping/${e}Release/mapping.txt"
  cp "$apk" "$out/$n.apk"; aab="app/build/outputs/bundle/${e}Release/app-$e-release.aab"; b="WedLedger-$version-$e-release-UNSIGNED"; if unzip -l "$aab" | grep -E "META-INF/.*\.(RSA|EC|DSA)$" > /dev/null; then b="WedLedger-$version-$e-release"; fi; cp "$aab" "$out/$b.aab"; gzip -9c "$map" > "$out/tools/$e-mapping.txt.gz"
  echo "== $e"
  "$tools/aapt2" dump badging "$out/$n.apk" | grep -E "^package|^minSdk|^sdkVersion|^targetSdk"
  "$tools/aapt2" dump badging "$out/$n.apk" | grep -F "package: name='com.wedledger.app' versionCode='$code' versionName='$version'" > /dev/null
  python3 -I scripts/manifest_check.py "$tools/aapt2" "$out/$n.apk" "$e"
  python3 -I scripts/release_check.py "$out/$n.apk" "$map"; python3 -I scripts/release_check.py "$out/$b.aab" "$map"
  "$tools/zipalign" -c -P 16 4 "$out/$n.apk"; echo "aligned for 16 KB pages"
  if [ -n "$mark" ]; then
    if "$tools/apksigner" verify "$out/$n.apk" > /dev/null 2>&1; then echo "called unsigned, but it is signed"; exit 1; fi; echo "UNSIGNED"
  else "$tools/apksigner" verify --print-certs "$out/$n.apk"; fi
  case "$b" in *UNSIGNED) echo "AAB: UNSIGNED" ;; *) jarsigner -verify "$out/$b.aab" | grep -F "jar verified" ;; esac
done
cp app/build/outputs/apk/offline/debug/app-offline-debug.apk "$out/tools/WedLedger-$version-offline-TRY-OUT-debug.apk"
cp docs/SBOM*.cyclonedx.json "$out/tools/"
(cd docs/licenses && for f in *; do printf '\n==== %s ====\n\n' "$f"; cat "$f"; done) > "$out/THIRD_PARTY_LICENSES.txt"
for f in RELEASE_NOTES SIGNING_GUIDE FIREBASE_SETUP GOOGLE_DRIVE_SETUP LIVE_CLOUD_VERIFICATION DEVICE_COMPATIBILITY_REPORT FINAL_ACCEPTANCE_REPORT OWNER_CHECKLIST PRIVACY_POLICY PLAY_DATA_SAFETY KNOWN_LIMITATIONS PHYSICAL_DEVICE_CHECKLIST OWNER_INFORMATION LICENCE_AUDIT OCR_BENCHMARK PERFORMANCE_REPORT INSTALL BACKUP_AND_RECOVERY; do cp "docs/$f.md" "$out/"; done
mkdir "$out/privacy-website"; cp hosting/public/* "$out/privacy-website/"
[ -d verification/handover/gallery ] && cp -r verification/handover/gallery "$out/visual-gallery"
(cd "$out" && find . -type f ! -name SHA256SUMS.txt -printf '%P\n' | sort | tr '\n' '\0' | xargs -0 sha256sum > SHA256SUMS.txt && sha256sum --quiet -c SHA256SUMS.txt && echo "== checksums written")
# The folder before stays until the new one is complete. Only this script writes there.
rm -rf release.old; [ -d release ] && mv release release.old; mv "$out" release; trap - EXIT; rm -rf release.old
(cd release && find . -maxdepth 2 -type f \( -name '*.apk' -o -name '*.aab' \) -printf '%12s  %P\n' | sort -k2)
