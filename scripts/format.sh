#!/usr/bin/env bash
# Brings all Kotlin files into the same shape: scripts/format.sh <ktfmt-with-dependencies.jar>. Made with ktfmt 0.64 from Maven Central
# (com.facebook:ktfmt, classifier "with-dependencies"), its "kotlinlang" style and the 120 columns of .editorconfig.
set -eu; cd "$(dirname "$0")/.."; [ -f "${1:-}" ] || { echo "scripts/format.sh <ktfmt jar>"; exit 2; }
find app core feature build.gradle.kts settings.gradle.kts \( -name "*.kt" -o -name "*.kts" \) -not -path "*/build/*" -print0 \
  | xargs -0 "${JAVA_HOME:-/home/l041/Android/jdk}/bin/java" -Xmx1200m -jar "$1" --kotlinlang-style --enable-editorconfig --quiet
