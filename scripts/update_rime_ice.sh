#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
UPSTREAM_DIR="$ROOT_DIR/rime-data/upstream-rime-ice"
REPO_URL="${RIME_ICE_REPO:-https://github.com/iDvel/rime-ice.git}"

if [ -d "$UPSTREAM_DIR/.git" ]; then
    echo "Updating upstream rime-ice in $UPSTREAM_DIR ..."
    git -C "$UPSTREAM_DIR" fetch --depth 1 origin main
    git -C "$UPSTREAM_DIR" reset --hard origin/main
else
    echo "Cloning upstream rime-ice into $UPSTREAM_DIR ..."
    mkdir -p "$(dirname "$UPSTREAM_DIR")"
    git clone --depth 1 "$REPO_URL" "$UPSTREAM_DIR"
fi

SHA="$(git -C "$UPSTREAM_DIR" rev-parse HEAD)"
echo "Pinned rime-ice commit: $SHA"
echo "$SHA" > "$ROOT_DIR/rime-data/rime-ice.lock"

if command -v rime_deployer >/dev/null 2>&1 && command -v python3 >/dev/null 2>&1; then
    echo "Validating merged Rime-ICE + YaIME schemas on host..."
    python3 "$ROOT_DIR/scripts/verify_rime_schemas.py"
fi
