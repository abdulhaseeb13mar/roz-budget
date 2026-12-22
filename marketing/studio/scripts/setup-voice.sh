#!/usr/bin/env bash
# Only needed to change what is said or heard; rendering the videos works without it. Linux only.
# Downloads the voice engine, its models and the measuring tools into studio/.cache (git-ignored, about 6 GB).
# With --mix-only it sets up Python alone, which is all it takes to move or change a sound effect.
# Every file is pinned to a version and checked by SHA-256. Safe to re-run: finished files are skipped.
# Licences: audio.cpp, VoxCPM2, Qwen3 and WeSpeaker are Apache-2.0, DNSMOS is MIT. All allow commercial use.
set -euo pipefail
cd "$(dirname "$0")/.."
CACHE="$PWD/.cache"
mkdir -p "$CACHE/bin" "$CACHE/models" "$CACHE/metrics"

if [[ ! -x "$CACHE/venv/bin/python" ]]; then
  python3 -m venv "$CACHE/venv"
  "$CACHE/venv/bin/pip" install --quiet -r scripts/audio/requirements.txt
fi
if [[ "${1:-}" == "--mix-only" ]]; then echo "Ready to mix."; exit 0; fi

fetch() { # url, destination, sha256
  local url=$1 dest=$2 sum=$3
  if [[ -f "$dest" && -f "$dest.ok" ]]; then echo "have  $(basename "$dest")"; return; fi
  echo "fetch $(basename "$dest")"
  curl -fL --http1.1 --retry 20 --retry-all-errors --retry-delay 3 -C - -sS -o "$dest" "$url"
  echo "$sum  $dest" | sha256sum -c --quiet - || { echo "checksum mismatch: $dest" >&2; rm -f "$dest"; exit 1; }
  touch "$dest.ok"
  echo "ok    $(basename "$dest")"
}

ACPP=v0.9.9
fetch "https://github.com/0xShug0/audio.cpp/releases/download/$ACPP/audio-$ACPP-bin-ubuntu-x64-cpu-portable.tar.gz" \
  "$CACHE/bin/audiocpp-cpu.tar.gz" a5bd44b4b24f59fd2ad04f9ae9910c53ed6212cfda90ccdf045bad4fc2ad388f
if [[ ! -d "$CACHE/bin/audiocpp" ]]; then
  mkdir -p "$CACHE/bin/audiocpp" && tar -xzf "$CACHE/bin/audiocpp-cpu.tar.gz" -C "$CACHE/bin/audiocpp"
fi

HF="https://huggingface.co/audio-cpp/audio.cpp-gguf/resolve/3992b70f14da9eea86d85097c0105619177096c2"
M="$CACHE/models"
# Speaks, tells when each word is heard, and writes down what a listener would hear.
fetch "$HF/VoxCPM2-GGUF/voxcpm2-q8_0.gguf" "$M/voxcpm2-q8_0.gguf" \
  8df1faf274e1bdeedef1fd9ddd6aba6632536f66f2e080991d2352af35ceef72
fetch "$HF/Qwen3-ForcedAligner-0.6B-GGUF/qwen3-forced-aligner-0.6b-q8_0.gguf" "$M/qwen3-forced-aligner-0.6b-q8_0.gguf" \
  d37d7be5f34ee71a495fe7f391267f1cab88e91b7b7b257df07061eecdea936e
fetch "$HF/Qwen3-ASR-0.6B-GGUF/qwen3-asr-0.6b-q8_0.gguf" "$M/qwen3-asr-0.6b-q8_0.gguf" \
  5c53bbb9a6b2ade85c16c290c560658ca18b78a23c323378528f1f945683fcbe
# Judge takes: how clean the speech is, and whether it is still the same narrator.
fetch "https://github.com/microsoft/DNS-Challenge/raw/master/DNSMOS/DNSMOS/sig_bak_ovr.onnx" "$CACHE/metrics/sig_bak_ovr.onnx" \
  269fbebdb513aa23cddfbb593542ecc540284a91849ac50516870e1ac78f6edd
fetch "https://github.com/k2-fsa/sherpa-onnx/releases/download/speaker-recongition-models/wespeaker_en_voxceleb_resnet34_LM.onnx" "$CACHE/metrics/speaker.onnx" \
  ce2c5db3fb2c438f1d58de35577c951bc27ea0d41ef74968de4a480a1a59e39b

echo "All set."
