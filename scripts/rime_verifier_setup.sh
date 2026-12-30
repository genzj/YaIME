#!/usr/bin/env bash
# Check (and optionally install) host dependencies for YaIME Tier 1 RIME schema
# verification (tests/rime_schema/ built with Meson + Ninja + C++17 + tomlplusplus).
#
# Usage:
#   ./scripts/rime_verifier_setup.sh           # read-only check (default)
#   ./scripts/rime_verifier_setup.sh --check   # same as default
#   ./scripts/rime_verifier_setup.sh --install # run detected OS package manager
set -euo pipefail

MODE="check"
case "${1:-}" in
    ""|--check)
        MODE="check"
        ;;
    --install)
        MODE="install"
        ;;
    -h|--help)
        echo "Usage: $0 [--check | --install]"
        exit 0
        ;;
    *)
        echo "Unknown option: $1 (expected --check or --install)" >&2
        exit 2
        ;;
esac

detect_distro() {
    local os_name
    os_name="$(uname -s)"
    if [ "$os_name" = "Darwin" ]; then
        echo "macos"
        return
    fi
    if [ -r /etc/os-release ]; then
        # shellcheck disable=SC1091
        . /etc/os-release
        case "${ID:-} ${ID_LIKE:-}" in
            *arch*|*cachyos*)
                echo "arch"
                return
                ;;
            *ubuntu*|*debian*)
                echo "debian"
                return
                ;;
            *fedora*|*rhel*)
                echo "fedora"
                return
                ;;
        esac
    fi
    echo "unknown"
}

install_cmd_for_distro() {
    case "$1" in
        arch)
            echo "sudo pacman -S --needed meson ninja pkgconf gcc librime tomlplusplus"
            ;;
        debian)
            echo "sudo apt-get update && sudo apt-get install -y --no-install-recommends librime-dev librime-bin librime-plugin-lua g++ meson ninja-build pkg-config libtomlplusplus-dev"
            ;;
        fedora)
            echo "sudo dnf install -y librime-devel librime-lua gcc-c++ meson ninja-build pkgconf-pkg-config tomlplusplus-devel"
            ;;
        macos)
            echo "brew install meson ninja pkg-config tomlplusplus librime"
            ;;
        *)
            echo ""
            ;;
    esac
}

DISTRO="$(detect_distro)"
INSTALL_CMD="$(install_cmd_for_distro "$DISTRO")"

missing=()
check_bin() {
    local bin="$1"
    if command -v "$bin" >/dev/null 2>&1; then
        echo "[ok]   command: $bin"
    else
        echo "[miss] command: $bin"
        missing+=("$bin")
    fi
}

check_pkg() {
    local pkg="$1"
    if command -v pkg-config >/dev/null 2>&1 && pkg-config --exists "$pkg"; then
        echo "[ok]   pkg-config: $pkg ($(pkg-config --modversion "$pkg"))"
    else
        echo "[miss] pkg-config: $pkg"
        missing+=("pkg-config:$pkg")
    fi
}

check_bin python3
check_bin rime_deployer
check_bin meson
check_bin ninja
check_bin pkg-config
if command -v g++ >/dev/null 2>&1 || command -v clang++ >/dev/null 2>&1; then
    echo "[ok]   C++ compiler found"
else
    echo "[miss] C++ compiler (g++ or clang++)"
    missing+=("c++-compiler")
fi
check_pkg rime
check_pkg tomlplusplus

# Optional lint/format tools
for opt_tool in clang-format clang-tidy; do
    if command -v "$opt_tool" >/dev/null 2>&1; then
        echo "[ok]   optional: $opt_tool"
    else
        echo "[info] optional tool not installed: $opt_tool (needed only for C++ formatting/linting)"
    fi
done

if [ "${#missing[@]}" -eq 0 ]; then
    echo "All Tier 1 RIME verifier dependencies are ready."
    exit 0
fi

echo ""
echo "Missing Tier 1 RIME verifier dependencies: ${missing[*]}"
if [ -n "$INSTALL_CMD" ]; then
    echo "Suggested install command ($DISTRO):"
    echo "  $INSTALL_CMD"
    if [ "$MODE" = "install" ]; then
        echo ""
        echo "Running install command..."
        eval "$INSTALL_CMD"
        echo "Done. Re-run '$0 --check' to confirm."
        exit 0
    fi
else
    echo "Install meson, ninja, pkg-config, a C++17 compiler, librime (+lua), and tomlplusplus using your OS package manager."
fi

exit 1
