#!/usr/bin/env bash
# Runs macrobenchmarks on the test emulator only (never a phone) and prints medians.
set -euo pipefail
cd "$(dirname "$0")/.."
source scripts/env.sh
export ANDROID_SERIAL="${ANDROID_SERIAL:-emulator-5554}"
[[ "$ANDROID_SERIAL" == emulator-* ]] || { echo "Refusing to run on a non-emulator device: $ANDROID_SERIAL" >&2; exit 1; }
./gradlew :benchmark:connectedBenchmarkReleaseAndroidTest --console=plain "$@"
python3 -I scripts/benchmark-summary.py benchmark/build/outputs/connected_android_test_additional_output
