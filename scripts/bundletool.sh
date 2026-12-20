#!/usr/bin/env bash
# Runs Google's bundletool, pinned and checksum-verified, from ~/.cache/rozbudget/bundletool/.
#   scripts/bundletool.sh --ensure      # download if missing, print the jar's path
#   scripts/bundletool.sh <args...>     # run it
set -euo pipefail
VERSION=1.18.3
SHA256=a099cfa1543f55593bc2ed16a70a7c67fe54b1747bb7301f37fdfd6d91028e29
DIR="$HOME/.cache/rozbudget/bundletool"
JAR="$DIR/bundletool-all-$VERSION.jar"
if [[ ! -f "$JAR" ]]; then
  mkdir -p "$DIR"
  curl -sSL -o "$JAR.part" "https://github.com/google/bundletool/releases/download/$VERSION/bundletool-all-$VERSION.jar"
  if [[ "$(shasum -a 256 "$JAR.part" | awk '{print $1}')" != "$SHA256" ]]; then
    rm -f "$JAR.part"; echo "bundletool $VERSION: checksum mismatch" >&2; exit 1
  fi
  mv "$JAR.part" "$JAR"
fi
if [[ "${1:-}" == "--ensure" ]]; then echo "$JAR"; exit 0; fi
exec java -jar "$JAR" "$@"
