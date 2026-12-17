#!/usr/bin/env bash
# Regenerates the Baseline + Startup profiles on the test emulator only (never a phone).
set -euo pipefail
cd "$(dirname "$0")/.."
source scripts/env.sh
export ANDROID_SERIAL="${ANDROID_SERIAL:-emulator-5554}"
[[ "$ANDROID_SERIAL" == emulator-* ]] || { echo "Refusing to run on a non-emulator device: $ANDROID_SERIAL" >&2; exit 1; }
./gradlew :app:generateBaselineProfile --console=plain "$@"
wc -l app/src/main/generated/baselineProfiles/*.txt
