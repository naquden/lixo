#!/usr/bin/env bash
# Runs the instrumented PlayStoreScreenshotTest on the Pixel 10 emulator and pulls the PNGs.
# Usage: tools/screenshots/capture_play_store.sh [output_dir]
# Requires: adb on PATH, the Pixel 10 emulator (emulator-5554) running and unlocked, and the
# Gradle wrapper (or `gradle`).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
OUT="${1:-$ROOT/screenshots/play-store}"
REMOTE="/sdcard/Download/lixo_screenshots/play_store"
SERIAL="emulator-5554"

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

export ANDROID_SERIAL="$SERIAL"

adb -s "$SERIAL" get-state >/dev/null 2>&1 || {
  echo "Device $SERIAL not connected (adb get-state failed). Start it with: emulator -avd Pixel_10" >&2
  exit 1
}

# Unlock the emulator (PIN 111111) in case the screen is locked.
adb -s "$SERIAL" shell input keyevent KEYCODE_WAKEUP
adb -s "$SERIAL" shell wm dismiss-keyguard
adb -s "$SERIAL" shell input text 111111
adb -s "$SERIAL" shell input keyevent KEYCODE_ENTER

# Clear remote screenshot output directory before test
adb -s "$SERIAL" shell "mkdir -p '$REMOTE' && rm -f '$REMOTE'/*"

"$GRADLE" :androidApp:connectedDebugAndroidTest \
  --no-configuration-cache --no-daemon \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true \
  -Pandroid.testInstrumentationRunnerArguments.class=se.lixo.app.verify.PlayStoreScreenshotTest

rm -rf "$OUT" && mkdir -p "$OUT"
adb -s "$SERIAL" pull "$REMOTE/." "$OUT"
echo "Play Store screenshots saved to $OUT:"
ls -1 "$OUT"
