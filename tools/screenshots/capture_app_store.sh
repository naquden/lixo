#!/usr/bin/env bash
# Runs the iOS AppStoreScreenshotTest on the iOS simulator and writes App Store PNGs:
#   - iphone/: 1206x2622 (iPhone 6.3" Dynamic Island medium display)
#   - ipad/:   2064x2752 (iPad 13" display)
# Usage: tools/screenshots/capture_app_store.sh [output_dir]
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
OUT="${1:-$ROOT/screenshots/app-store}"

cd "$ROOT"
GRADLE=./gradlew
[ -x "$GRADLE" ] || GRADLE=gradle

rm -rf "$OUT" && mkdir -p "$OUT"

SIMCTL_CHILD_LIXO_APP_STORE_SCREENSHOT_DIR="$OUT" \
  "$GRADLE" :composeApp:iosSimulatorArm64Test --rerun \
  --no-configuration-cache --no-daemon \
  --tests "se.lixo.app.ios.AppStoreScreenshotTest"

# App Store Connect rejects PNGs with an alpha channel; flatten to opaque RGB PNGs.
python3 - "$OUT" <<'PY'
import glob, os, sys
from PIL import Image

out_dir = sys.argv[1]
for path in sorted(glob.glob(os.path.join(out_dir, "**", "*.png"), recursive=True)):
    with Image.open(path) as img:
        if img.mode != "RGB":
            bg = Image.new("RGB", img.size, (255, 255, 255))
            bg.paste(img, mask=img.split()[-1] if "A" in img.mode else None)
            bg.save(path, format="PNG")
PY

echo "App Store screenshots saved to $OUT:"
for sub in iphone ipad; do
  if [ -d "$OUT/$sub" ]; then
    echo "  $sub/:"
    ls -1 "$OUT/$sub" | sed 's/^/    /'
  fi
done
