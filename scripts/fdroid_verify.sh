#!/usr/bin/env bash
# Local F-Droid metadata, scanner, and build verification helper for YaIME.
#
# Usage:
#   ./scripts/fdroid_verify.sh --check     # Check local container/fdroidserver dependencies
#   ./scripts/fdroid_verify.sh --install   # Install podman (or print distro install command)
#   ./scripts/fdroid_verify.sh --lint      # Run fdroid readmeta + lint + scanner in official container (default)
#   ./scripts/fdroid_verify.sh --build     # Run full fdroid build -v -l inside official container
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RECIPE_SRC="$ROOT_DIR/docs/release/fdroid/info.genzj.yaime.yml"
FDROID_IMAGE="${FDROID_SERVER_IMAGE:-registry.gitlab.com/fdroid/docker-executable-fdroidserver:master}"
APP_ID="info.genzj.yaime"

MODE="lint"
case "${1:-}" in
    ""|--lint)   MODE="lint" ;;
    --check)     MODE="check" ;;
    --install)   MODE="install" ;;
    --build)     MODE="build" ;;
    -h|--help)
        sed -n '2,9p' "$0" | sed 's/^# \{0,1\}//'
        exit 0
        ;;
    *)
        echo "Error: Unknown option '$1'. Use --check, --install, --lint, or --build." >&2
        exit 2
        ;;
esac

detect_runtime() {
    if command -v docker >/dev/null 2>&1; then
        echo "docker"
    elif command -v podman >/dev/null 2>&1; then
        echo "podman"
    elif command -v fdroid >/dev/null 2>&1; then
        echo "fdroid"
    else
        echo ""
    fi
}

print_install_hint() {
    echo "Neither docker, podman, nor fdroid CLI was found on PATH." >&2
    if command -v pacman >/dev/null 2>&1; then
        echo "Install on Arch/CachyOS: sudo pacman -S --needed podman" >&2
    elif command -v apt-get >/dev/null 2>&1; then
        echo "Install on Ubuntu/Debian: sudo apt-get update && sudo apt-get install -y podman" >&2
    elif command -v dnf >/dev/null 2>&1; then
        echo "Install on Fedora: sudo dnf install -y podman" >&2
    else
        echo "Install Docker or Podman, or install fdroidserver via pipx: pipx install fdroidserver" >&2
    fi
}

if [ "$MODE" = "install" ]; then
    RUNTIME="$(detect_runtime)"
    if [ -n "$RUNTIME" ]; then
        echo "F-Droid verification runtime already available: $RUNTIME"
        exit 0
    fi
    if command -v pacman >/dev/null 2>&1; then
        sudo pacman -S --needed podman
    elif command -v apt-get >/dev/null 2>&1; then
        sudo apt-get update
        sudo apt-get install -y podman
    elif command -v dnf >/dev/null 2>&1; then
        sudo dnf install -y podman
    else
        print_install_hint
        exit 1
    fi
    exit 0
fi

RUNTIME="$(detect_runtime)"
if [ "$MODE" = "check" ]; then
    if [ -n "$RUNTIME" ]; then
        echo "OK: F-Droid verification runtime found: $RUNTIME"
        if [ "$RUNTIME" = "docker" ] || [ "$RUNTIME" = "podman" ]; then
            echo "Container image: $FDROID_IMAGE"
        fi
        exit 0
    else
        print_install_hint
        exit 1
    fi
fi

if [ -z "$RUNTIME" ]; then
    print_install_hint
    exit 1
fi

if [ ! -f "$RECIPE_SRC" ]; then
    echo "Error: Missing F-Droid recipe at $RECIPE_SRC" >&2
    exit 1
fi

WORK_DIR="$(mktemp -d "${TMPDIR:-/tmp}/yaime-fdroid.XXXXXX")"
cleanup() {
    if [ ! -d "$WORK_DIR" ]; then
        return 0
    fi
    if ! rm -rf "$WORK_DIR" 2>/dev/null; then
        if [ "$RUNTIME" = "docker" ] || [ "$RUNTIME" = "podman" ]; then
            "$RUNTIME" run --rm \
                --entrypoint /bin/sh \
                -v "$WORK_DIR:/repo:Z" \
                "$FDROID_IMAGE" \
                -c 'rm -rf /repo/* /repo/.[!.]* /repo/..?*' 2>/dev/null || true
        fi
        rm -rf "$WORK_DIR" 2>/dev/null || true
    fi
}
trap cleanup EXIT

mkdir -p "$WORK_DIR/metadata" "$WORK_DIR/srclibs" "$WORK_DIR/config" "$WORK_DIR/stats" "$WORK_DIR/build/$APP_ID"
cp "$RECIPE_SRC" "$WORK_DIR/metadata/${APP_ID}.yml"

cat <<'EOF' > "$WORK_DIR/config/categories.yml"
Connectivity:
  name: Connectivity
Development:
  name: Development
Games:
  name: Games
Graphics:
  name: Graphics
Internet:
  name: Internet
Money:
  name: Money
Multimedia:
  name: Multimedia
Navigation:
  name: Navigation
Phone & SMS:
  name: Phone & SMS
Reading:
  name: Reading
Science & Education:
  name: Science & Education
Security:
  name: Security
Sports & Health:
  name: Sports & Health
System:
  name: System
Theming:
  name: Theming
Time:
  name: Time
Writing:
  name: Writing
EOF

cat <<'EOF' > "$WORK_DIR/categories.txt"
Connectivity
Development
Games
Graphics
Internet
Money
Multimedia
Navigation
Phone & SMS
Reading
Science & Education
Security
Sports & Health
System
Theming
Time
Writing
EOF
cp "$WORK_DIR/categories.txt" "$WORK_DIR/stats/categories.txt"

cat <<'EOF' > "$WORK_DIR/srclibs/fcitx5-android-prebuilder.yml"
RepoType: git
Repo: https://github.com/fcitx5-android/prebuilder.git
EOF

ANDROID_SDK_HOST="${ANDROID_HOME:-$HOME/Android/Sdk}"

cat <<'EOF' > "$WORK_DIR/.gitconfig"
[safe]
    directory = *
EOF

cat <<'EOF' > "$WORK_DIR/config.yml"
sdk_path: /opt/android-sdk
ndk_paths:
  "28.0.13004108": /opt/android-sdk/ndk/28.0.13004108
EOF

run_fdroid_cmd() {
    if [ "$RUNTIME" = "fdroid" ]; then
        (cd "$WORK_DIR" && fdroid "$@")
    else
        local sdk_mount=()
        if [ -d "$ANDROID_SDK_HOST" ]; then
            sdk_mount=(-v "$ANDROID_SDK_HOST:/opt/android-sdk:ro")
        fi
        "$RUNTIME" run --rm \
            -v "$WORK_DIR:/repo:Z" \
            -v "$WORK_DIR/.gitconfig:/root/.gitconfig:ro,Z" \
            -v "$WORK_DIR/.gitconfig:/home/vagrant/.gitconfig:ro,Z" \
            -v "$ROOT_DIR:/src:ro" \
            "${sdk_mount[@]}" \
            -w /repo \
            "$FDROID_IMAGE" \
            "$@"
    fi
}

echo "==> Running fdroid readmeta & lint on ${APP_ID}.yml (runtime: $RUNTIME)"
run_fdroid_cmd readmeta
run_fdroid_cmd lint "$APP_ID"

echo "==> Pointing temporary recipe copy at local HEAD for scanner/build"
HEAD_SHA="$(git -C "$ROOT_DIR" rev-parse HEAD)"
sed -i -E \
    -e "s|^Repo:.*|Repo: /src|" \
    -e "s|^    commit:.*|    commit: ${HEAD_SHA}|" \
    "$WORK_DIR/metadata/${APP_ID}.yml"

echo "==> Running fdroid scanner on local HEAD (${HEAD_SHA:0:12})"
run_fdroid_cmd scanner --verbose --exit-code "$APP_ID"

if [ "$MODE" = "build" ]; then
    if [ ! -d "$ANDROID_SDK_HOST/ndk/28.0.13004108" ]; then
        echo "Error: Android NDK 28.0.13004108 not found under $ANDROID_SDK_HOST/ndk/" >&2
        exit 1
    fi
    if ! git -C "$ROOT_DIR" diff --quiet -- app/build.gradle.kts; then
        echo "Warning: app/build.gradle.kts has uncommitted changes; fdroid build clones committed HEAD (${HEAD_SHA:0:12})." >&2
        echo "         Commit your changes first to test the updated Gradle flags in --build mode." >&2
    fi
    echo "==> Running full fdroid build -v -l $APP_ID (local HEAD ${HEAD_SHA:0:12})"
    if [ "$RUNTIME" = "fdroid" ]; then
        (cd "$WORK_DIR" && fdroid build -v -l --stop "$APP_ID")
    else
        "$RUNTIME" run --rm \
            --entrypoint /bin/bash \
            -v "$WORK_DIR:/repo:Z" \
            -v "$WORK_DIR/.gitconfig:/root/.gitconfig:ro,Z" \
            -v "$WORK_DIR/.gitconfig:/home/vagrant/.gitconfig:ro,Z" \
            -v "$ROOT_DIR:/src:ro" \
            -v "$ANDROID_SDK_HOST:/opt/android-sdk:ro" \
            -w /repo \
            "$FDROID_IMAGE" \
            -c "apt-get update && apt-get install -y --no-install-recommends ghc cabal-install cmake ninja-build autoconf automake libtool pkg-config && FDROID_BIN=\"\$(command -v fdroid || echo /home/vagrant/fdroidserver/fdroid)\" && \"\$FDROID_BIN\" build -v -l --stop '$APP_ID'"
    fi
fi

echo "F-Droid verification ($MODE) succeeded."
