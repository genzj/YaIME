#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PREBUILT_DIR="$ROOT_DIR/third_party/fcitx5-prebuilt"
REPO_URL="${FCITX5_PREBUILT_REPO:-https://github.com/fcitx5-android/prebuilt.git}"
PINNED_REF="${FCITX5_PREBUILT_REF:-3f987c60ae1485a7b2a2cf7db301726af4700f29}"

if [ ! -d "$PREBUILT_DIR/.git" ]; then
    mkdir -p "$(dirname "$PREBUILT_DIR")"
    git clone --depth 1 --filter=blob:none --no-checkout "$REPO_URL" "$PREBUILT_DIR"
fi

git -C "$PREBUILT_DIR" sparse-checkout set --no-cone \
    /toolchain-versions.json \
    /librime/ \
    /lua/ \
    /opencc/ \
    /marisa/ \
    /yaml-cpp/ \
    /leveldb/ \
    /glog/ \
    /boost/

git -C "$PREBUILT_DIR" fetch --depth 1 origin "$PINNED_REF" || true
git -C "$PREBUILT_DIR" checkout "$PINNED_REF" || git -C "$PREBUILT_DIR" checkout HEAD
echo "Prebuilt librime ready at $PREBUILT_DIR ($(git -C "$PREBUILT_DIR" rev-parse HEAD))"
