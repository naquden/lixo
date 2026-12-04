#!/usr/bin/env bash
# Runs the instrumented ScreenshotTest on a connected device/emulator and pulls the PNGs.
# Usage: tools/screenshots/capture_screenshots.sh [output_dir]
# Requires: adb on PATH, a running emulator/device, and the Gradle wrapper (or `gradle`).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
OUT="${1:-$ROOT/screenshots}"
REMOTE="/sdcard/Download/lixo_screenshots"

cd "$ROOT"
GRADLE=./gradlew
[ -x "$GRADLE" ] || GRADLE=gradle

# Ensure adb is on PATH
if ! command -v adb >/dev/null 2>&1; then
  for candidate in \
    "$HOME/android/sdk/platform-tools/adb" \
    "$HOME/Library/Android/sdk/platform-tools/adb" \
    "${ANDROID_HOME:-}/platform-tools/adb"; do
    if [ -x "$candidate" ]; then
      export PATH="$(dirname "$candidate"):$PATH"
      break
    fi
  done
fi

adb get-state >/dev/null 2>&1 || { echo "No device/emulator connected (adb get-state failed)." >&2; exit 1; }

# Clear remote screenshot output directory before test
adb shell "mkdir -p '$REMOTE' && rm -f '$REMOTE'/*"

# Test run clears and rewrites the screenshots dir on the device.
"$GRADLE" :androidApp:connectedDebugAndroidTest \
  --no-configuration-cache --no-daemon \
  -Pandroid.testInstrumentationRunnerArguments.class=se.lixo.app.screenshots.ScreenshotTest

rm -rf "$OUT" && mkdir -p "$OUT"
adb pull "$REMOTE/." "$OUT"
echo "Screenshots saved to $OUT:"
ls -1 "$OUT"
