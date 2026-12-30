#!/usr/bin/env bash
# Explicit maintainer script to bump the rime-data/upstream-rime-ice Git submodule
# to the latest upstream commit on its tracked branch and validate YaIME schemas.
#
# For reproducible developer / CI setup, do NOT run this script — run:
#   git submodule update --init --depth 1
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SUBMODULE_PATH="rime-data/upstream-rime-ice"
UPSTREAM_DIR="$ROOT_DIR/$SUBMODULE_PATH"

if [ ! -e "$UPSTREAM_DIR/.git" ]; then
    echo "Initializing $SUBMODULE_PATH submodule..."
    git -C "$ROOT_DIR" submodule update --init --depth 1 "$SUBMODULE_PATH"
fi

OLD_SHA="$(git -C "$UPSTREAM_DIR" rev-parse HEAD)"
echo "Bumping $SUBMODULE_PATH from $OLD_SHA to latest upstream..."
git -C "$ROOT_DIR" submodule update --remote --depth 1 "$SUBMODULE_PATH"
NEW_SHA="$(git -C "$UPSTREAM_DIR" rev-parse HEAD)"

if [ "$OLD_SHA" = "$NEW_SHA" ]; then
    echo "Already at latest rime-ice commit: $NEW_SHA"
else
    echo "Updated rime-ice submodule: $OLD_SHA -> $NEW_SHA"
fi

if command -v rime_deployer >/dev/null 2>&1 && command -v python3 >/dev/null 2>&1 \
    && command -v meson >/dev/null 2>&1 && command -v ninja >/dev/null 2>&1; then
    echo "Validating merged Rime-ICE + YaIME schemas on host..."
    python3 "$ROOT_DIR/scripts/verify_rime_schemas.py"
else
    echo "WARNING: Skipping host schema verification (missing rime_deployer, python3, meson, or ninja)." >&2
    echo "         Run './scripts/rime_verifier_setup.sh' to check required dependencies." >&2
fi

if [ "$OLD_SHA" != "$NEW_SHA" ]; then
    echo "Next: review changes and commit the submodule bump:"
    echo "  git add $SUBMODULE_PATH && git commit -m \"Bump rime-ice to ${NEW_SHA:0:12}\""
fi
