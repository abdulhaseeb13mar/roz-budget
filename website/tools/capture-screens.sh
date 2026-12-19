#!/usr/bin/env bash
# Captures the website's app screenshots on the test emulator (never a phone) and writes them as
# WebP to website/public/assets/screens/ (720 px) and screens/thumbs/ (360 px).
#
#   website/tools/capture-screens.sh [package]        # default app.rozbudget.bench
#
# Needs an installed build with data, ideally the benchmark build with made-up data:
#   ./gradlew :app:assembleBenchmarkRelease && adb -s emulator-5554 install -r app/build/outputs/apk/benchmarkRelease/app-benchmarkRelease.apk
#   FRESH=1 website/tools/capture-screens.sh           # clears the app, shoots Welcome, seeds made-up data
#
# Never point it at real data. SET_CLOCK=0 leaves the emulator's clock alone; RAW_DIR keeps the PNGs.
# backup-dark (Drive connected) is composed from the Roborazzi golden
# feature/settings/src/test/screenshots/backup_connected_dark.png, so re-record goldens first when
# the app's wording changes. Screens are found by their labels: see tools/capture_screens.py.
set -euo pipefail
cd "$(dirname "$0")/../.."
source scripts/env.sh >/dev/null
export ANDROID_SERIAL="${ANDROID_SERIAL:-emulator-5554}"
[[ "$ANDROID_SERIAL" == emulator-* ]] || { echo "Refusing to run on a non-emulator device: $ANDROID_SERIAL" >&2; exit 1; }
[[ "$(adb -s "$ANDROID_SERIAL" get-serialno 2>/dev/null)" == "$ANDROID_SERIAL" ]] || { echo "Emulator $ANDROID_SERIAL is not running" >&2; exit 1; }

PKG="${1:-app.rozbudget.bench}"
RAW="${RAW_DIR:-$(mktemp -d)}"
OUT=website/public/assets/screens
GOLDEN="${BACKUP_GOLDEN:-feature/settings/src/test/screenshots/backup_connected_dark.png}"

python3 -I website/tools/capture_screens.py "$PKG" "$RAW"
if [[ -f "$GOLDEN" && -f "$RAW/backup-off-dark.png" ]]; then
  node website/tools/composite-backup.mjs "$GOLDEN" "$RAW/backup-off-dark.png" "$RAW/backup-dark.png"
fi
# Large screens shown in phone frames, and small ones for the scrolling screen wall.
LARGE="home-dark explore-filters-dark explore-list-dark explore-totals-dark insights-overview-dark
  insights-overview-light insights-pace-dark insights-categories-dark insights-trend-dark insights-patterns-dark
  category-detail-dark compare-dark months-by-year-dark backup-dark"
WALL="add-dark add-light backup-dark categories-dark category-detail-dark compare-dark explore-list-dark
  explore-totals-dark home-dark home-light insights-categories-dark insights-overview-dark insights-overview-light
  insights-patterns-dark insights-trend-dark months-by-year-dark settings-dark welcome-dark"
# shellcheck disable=SC2086
node website/tools/webp.mjs "$RAW" "$OUT" 720 82 $LARGE
# shellcheck disable=SC2086
node website/tools/webp.mjs "$RAW" "$OUT/thumbs" 360 74 $WALL
echo "PNGs kept in $RAW"
