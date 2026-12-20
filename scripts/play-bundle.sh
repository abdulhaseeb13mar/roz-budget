#!/usr/bin/env bash
# Builds the Google Play bundle, signed with the upload key (T80), checks it, and copies it to
# play/release/ (git-ignored) under a name that says its version. Upload that file in Play Console.
set -euo pipefail
cd "$(dirname "$0")/.."
source scripts/env.sh >/dev/null
./gradlew :app:bundleRelease --console=plain -q
AAB=app/build/outputs/bundle/release/app-release.aab
export BUNDLETOOL="$(scripts/bundletool.sh --ensure)"
read -r _ NAME CODE < <(python3 -I scripts/bundle-check.py "$AAB" | grep '^BUNDLE ')
keytool -printcert -jarfile "$AAB" | grep -q SHA256 || { echo "The bundle is unsigned: the upload key isn't set up here" >&2; exit 1; }
mkdir -p play/release
OUT="play/release/rozbudget-$NAME-$CODE.aab"
cp "$AAB" "$OUT"
echo "$PWD/$OUT"
shasum -a 256 "$OUT" | awk '{print "SHA-256 " $1}'
