#!/usr/bin/env bash
# Installs what Play would deliver to the test emulator (never a phone): the APKs bundletool builds
# from the release bundle for that device, signed with the debug key so no secret is needed.
#   scripts/bundle-smoke.sh [bundle.aab]      # default: the last :app:bundleRelease output
set -euo pipefail
cd "$(dirname "$0")/.."
source scripts/env.sh >/dev/null
export ANDROID_SERIAL="${ANDROID_SERIAL:-emulator-5554}"
[[ "$ANDROID_SERIAL" == emulator-* ]] || { echo "Refusing to run on a non-emulator device: $ANDROID_SERIAL" >&2; exit 1; }
[[ "$(adb -s "$ANDROID_SERIAL" get-serialno 2>/dev/null)" == "$ANDROID_SERIAL" ]] || { echo "Emulator $ANDROID_SERIAL is not running" >&2; exit 1; }
AAB="${1:-app/build/outputs/bundle/release/app-release.aab}"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
scripts/bundletool.sh build-apks --bundle="$AAB" --output="$WORK/app.apks" --connected-device \
  --device-id="$ANDROID_SERIAL" --adb="$(command -v adb)"
adb -s "$ANDROID_SERIAL" uninstall app.rozbudget >/dev/null 2>&1 || true   # emulator only: a fresh install
scripts/bundletool.sh install-apks --apks="$WORK/app.apks" --device-id="$ANDROID_SERIAL" --adb="$(command -v adb)"
echo "Installed app.rozbudget on $ANDROID_SERIAL from $AAB"
