#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Downloads TinyASR at a fixed commit, builds its static library for Android and unpacks the voice models.
# Needs git, gzip and rustup. The NDK is not needed here: a static library is not linked.
#
#   scripts/prepare-voice.sh                 everything
#   scripts/prepare-voice.sh models          only the models
#   scripts/prepare-voice.sh arm64-v8a ...   only the library for these ABIs
set -euo pipefail

REPO="https://github.com/dkaraush/tinyasr.git"
COMMIT="39021c5372df3d311c9968583c60331e03ab097b"
MODEL="en-ru-uk"

root="$(cd "$(dirname "$0")/.." && pwd)"
src="$root/third_party/tinyasr-src"
out="$root/third_party/tinyasr"
assets="$root/app/src/main/assets/voice"

if [ "$(git -C "$src" rev-parse -q --verify HEAD 2>/dev/null || true)" != "$COMMIT" ]; then
    mkdir -p "$src"
    git -C "$src" init -q
    git -C "$src" remote get-url origin >/dev/null 2>&1 || git -C "$src" remote add origin "$REPO"
    git -C "$src" fetch -q --depth 1 origin "$COMMIT"
    git -C "$src" checkout -q --detach FETCH_HEAD
fi
mkdir -p "$out/include"
cp "$src/include/tinyasr.h" "$out/include/"

models() {
    mkdir -p "$assets"
    gzip -dc "$src/models/$MODEL.tzf.gz" > "$assets/$MODEL.tzf"
    gzip -dc "$src/models/silero_vad.onnx.gz" > "$assets/silero_vad.onnx"
}

library() {
    local target flags=""
    case "$1" in
        arm64-v8a) target=aarch64-linux-android ;;
        armeabi-v7a) target=armv7-linux-androideabi; flags="-C target-feature=+neon" ;; # all kernels need NEON
        x86_64) target=x86_64-linux-android ;;
        *) echo "Unknown ABI: $1" >&2; exit 1 ;;
    esac
    rustup target add "$target"
    RUSTFLAGS="$flags" cargo build --manifest-path "$src/Cargo.toml" --release --features c-api --target "$target"
    mkdir -p "$out/$1"
    cp "$src/target/$target/release/libtinyasr.a" "$out/$1/"
}

[ $# -gt 0 ] || set -- models arm64-v8a armeabi-v7a x86_64
for part in "$@"; do
    if [ "$part" = models ]; then models; else library "$part"; fi
done
