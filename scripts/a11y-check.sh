#!/usr/bin/env bash
# Accessibility walk (Google's Accessibility Test Framework) on the test emulator only, never a phone:
# installing the test would replace the dev app there. The dev app and its data stay installed.
set -euo pipefail
cd "$(dirname "$0")/.."
source scripts/env.sh
export ANDROID_SERIAL="${ANDROID_SERIAL:-emulator-5554}"
[[ "$ANDROID_SERIAL" == emulator-* ]] || { echo "Refusing to run on a non-emulator device: $ANDROID_SERIAL" >&2; exit 1; }
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]] || { echo "Refusing: $ANDROID_SERIAL is not an emulator" >&2; exit 1; }
./gradlew :app:connectedDebugAndroidTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true --console=plain "$@"
