#!/usr/bin/env bash
# Install local build dependencies only. No device writes or key generation.
set -euo pipefail
cd "$(dirname "$0")"
cache="$HOME/.cache/bit-scale"
mkdir -p "$cache"
for tool in git make arm-none-eabi-gcc arm-none-eabi-objcopy uv; do
  command -v "$tool" >/dev/null || { echo "Missing $tool" >&2; exit 1; }
done
fetch_source() {
  local dir="$cache/$1" repo="$2" commit="$3"
  if [[ ! -d "$dir/.git" ]]; then
    git init -q "$dir"
    git -C "$dir" fetch --depth 1 "$repo" "$commit"
    git -C "$dir" checkout -q --detach FETCH_HEAD
  fi
  [[ "$(git -C "$dir" rev-parse HEAD)" == "$commit" ]] || {
    echo "$dir is not at $commit" >&2; exit 1;
  }
}
fetch_source sdk https://github.com/DiUS/nRF5-SDK-15.3.0-reduced.git 7f912dc8bea84e1204341ecff546aeb3baf869dd
fetch_source ecc https://github.com/kmackay/micro-ecc.git 13d27b5c093ff99246b87bad0b4e496afcd5fa41
if ! echo '#include <string.h>' | arm-none-eabi-gcc -isystem "$cache/usr/arm-none-eabi/include" -E - >/dev/null 2>&1; then
  echo 'Install arm-none-eabi-newlib (or libnewlib-arm-none-eabi) for the C headers.' >&2
  exit 1
fi
uv venv --allow-existing --python 3.12 .venv
uv pip install --python .venv/bin/python -r requirements.txt
make -C nrf scale.bin
