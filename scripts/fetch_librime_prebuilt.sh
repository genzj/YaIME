#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
LOCK_FILE="$ROOT_DIR/third_party/fcitx5-prebuilt.lock"
PREBUILT_DIR="$ROOT_DIR/third_party/fcitx5-prebuilt"

if [ ! -f "$LOCK_FILE" ]; then
    echo "Error: Missing lockfile at $LOCK_FILE" >&2
    exit 1
fi

read_lock_value() {
    local key="$1"
    awk -F= -v k="$key" '
        /^[[:space:]]*#/ || /^[[:space:]]*$/ { next }
        $1 == k {
            sub(/^[^=]*=/, "", $0)
            gsub(/^[[:space:]]+|[[:space:]]+$/, "", $0)
            print $0
            exit
        }
    ' "$LOCK_FILE"
}

LOCKED_REPO="$(read_lock_value repo)"
LOCKED_REF="$(read_lock_value ref)"

REPO_URL="${FCITX5_PREBUILT_REPO:-$LOCKED_REPO}"
PINNED_REF="${FCITX5_PREBUILT_REF:-$LOCKED_REF}"

if [ -z "$REPO_URL" ] || [ -z "$PINNED_REF" ]; then
    echo "Error: $LOCK_FILE must define both 'repo=' and 'ref='" >&2
    exit 1
fi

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

if ! git -C "$PREBUILT_DIR" cat-file -e "${PINNED_REF}^{commit}" 2>/dev/null; then
    git -C "$PREBUILT_DIR" fetch --depth 1 origin "$PINNED_REF"
fi

git -C "$PREBUILT_DIR" checkout --detach "$PINNED_REF"

ACTUAL_REF="$(git -C "$PREBUILT_DIR" rev-parse HEAD)"
if [ "$ACTUAL_REF" != "$PINNED_REF" ]; then
    echo "Error: Expected fcitx5-prebuilt commit $PINNED_REF, got $ACTUAL_REF" >&2
    exit 1
fi

LOCKED_PREBUILDER_REF="$(read_lock_value prebuilder_ref)"
TOOLCHAIN_JSON="$PREBUILT_DIR/toolchain-versions.json"
if [ -n "$LOCKED_PREBUILDER_REF" ] && [ -f "$TOOLCHAIN_JSON" ]; then
    ACTUAL_PREBUILDER_REF="$(awk -F'"' '/"prebuilder"/ { print $4; exit }' "$TOOLCHAIN_JSON")"
    if [ "$ACTUAL_PREBUILDER_REF" != "$LOCKED_PREBUILDER_REF" ]; then
        echo "Error: toolchain-versions.json prebuilder ($ACTUAL_PREBUILDER_REF) != $LOCK_FILE prebuilder_ref ($LOCKED_PREBUILDER_REF)" >&2
        exit 1
    fi
fi

echo "Prebuilt librime ready at $PREBUILT_DIR ($ACTUAL_REF)"
