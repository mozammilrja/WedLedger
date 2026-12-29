#!/usr/bin/env bash
# Builds everything that is handed over, looks into the finished files, and writes their checksums: scripts/release.sh
# The files land in release/ (not in git). Without release-keystore.properties (docs/INSTALL.md) the release stays unsigned; no key is ever made here.
set -eu
export JAVA_HOME="${JAVA_HOME:-$HOME/Android/jdk}"
export PATH="$JAVA_HOME/bin:$PATH"
cd "$(dirname "$0")/.."
sdk="${ANDROID_HOME:-$(sed -n 's/^sdk.dir=//p' local.properties 2>/dev/null || true)}"
sdk="${sdk:-$HOME/Android/sdk}"
tools="$(ls -d "$sdk"/build-tools/* | sort -V | tail -1)"
version="$(sed -n 's/^ *versionName = "\(.*\)"/\1/p' app/build.gradle.kts | head -1)"
out=release
name="WedLedger-$version"

echo "== building $version"
scripts/gw -q :app:assembleOfflineDebug :app:assembleOfflineVerify :app:assembleOfflineRelease :app:bundleOfflineRelease

apk="$(ls app/build/outputs/apk/offline/release/*.apk)"
case "$apk" in *unsigned*) suffix=-unsigned ;; *) suffix="" ;; esac
rm -rf "$out"
mkdir -p "$out"
cp app/build/outputs/apk/offline/debug/app-offline-debug.apk "$out/$name-debug.apk"
cp app/build/outputs/apk/offline/verify/app-offline-verify.apk "$out/$name-verify.apk"
cp "$apk" "$out/$name-release$suffix.apk"
cp app/build/outputs/bundle/offlineRelease/app-offline-release.aab "$out/$name-release$suffix.aab"
cp app/build/outputs/mapping/offlineRelease/mapping.txt "$out/$name-mapping.txt"

echo "== dependencies and licences"
scripts/gw -q :app:dependencies --configuration offlineReleaseRuntimeClasspath > "$out/dependencies.txt"
cp docs/SBOM.cyclonedx.json "$out/"
cp docs/RELEASE_NOTES.md docs/INSTALL.md docs/BACKUP_AND_RECOVERY.md "$out/"
(cd docs/licenses && for f in *; do printf '\n==== %s ====\n\n' "$f"; cat "$f"; done) > "$out/THIRD_PARTY_LICENSES.txt"

echo "== looking into the finished files"
python3 -I scripts/manifest_check.py "$tools/aapt2" "$out/$name-release$suffix.apk"
python3 -I scripts/release_check.py "$out/$name-release$suffix.apk" "$out/$name-mapping.txt"
python3 -I scripts/release_check.py "$out/$name-release$suffix.aab" "$out/$name-mapping.txt"
"$tools/zipalign" -c -P 16 4 "$out/$name-release$suffix.apk"
echo "aligned for 16 KB pages"
if [ -n "$suffix" ]; then echo "not signed: docs/INSTALL.md says how the owner signs it"; else "$tools/apksigner" verify --print-certs "$out/$name-release.apk"; fi

(cd "$out" && find . -type f ! -name SHA256SUMS -printf '%P\n' | sort | xargs sha256sum > SHA256SUMS && sha256sum --quiet -c SHA256SUMS && echo "== checksums written")
ls -l "$out" | awk 'NR > 1 {printf "%12s  %s\n", $5, $9}'
