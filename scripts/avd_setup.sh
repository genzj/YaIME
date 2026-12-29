#!/usr/bin/env bash
set -euo pipefail

# Provision a KVM-accelerated Android API 35 x86_64 AVD ("yaime_api35") with a clean-base snapshot
# and sync the uv-managed Python E2E toolchain (.venv + pytest + editable yaime-e2e package).
# Idempotent: skips steps that are already completed.

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
AVD_NAME="${YAIME_AVD_NAME:-yaime_api35}"
SYS_IMG="system-images;android-35;default;x86_64"
CMDLINE_URL="${ANDROID_CMDLINE_TOOLS_URL:-https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip}"

if [ ! -r /dev/kvm ] || [ ! -w /dev/kvm ]; then
    echo "ERROR: /dev/kvm is not readable/writable. Hardware KVM acceleration is required." >&2
    exit 1
fi

export ANDROID_HOME="$SDK_ROOT"
export ANDROID_SDK_ROOT="$SDK_ROOT"

SDKMANAGER="$SDK_ROOT/cmdline-tools/latest/bin/sdkmanager"
AVDMANAGER="$SDK_ROOT/cmdline-tools/latest/bin/avdmanager"
ADB="$SDK_ROOT/platform-tools/adb"
EMULATOR="$SDK_ROOT/emulator/emulator"

# 1. Install Android cmdline-tools if missing
if [ ! -x "$SDKMANAGER" ]; then
    echo "[1/5] Downloading Android cmdline-tools into $SDK_ROOT/cmdline-tools/latest ..."
    TMP_ZIP="$(mktemp /tmp/cmdline-tools-XXXXXX.zip)"
    TMP_DIR="$(mktemp -d /tmp/cmdline-tools-unpack-XXXXXX)"
    python3 -c "import urllib.request, sys; urllib.request.urlretrieve(sys.argv[1], sys.argv[2])" "$CMDLINE_URL" "$TMP_ZIP"
    python3 -c "import zipfile, sys; zipfile.ZipFile(sys.argv[1]).extractall(sys.argv[2])" "$TMP_ZIP" "$TMP_DIR"
    mkdir -p "$SDK_ROOT/cmdline-tools"
    rm -rf "$SDK_ROOT/cmdline-tools/latest"
    mv "$TMP_DIR/cmdline-tools" "$SDK_ROOT/cmdline-tools/latest"
    chmod +x "$SDK_ROOT/cmdline-tools/latest/bin/"*
    rm -rf "$TMP_ZIP" "$TMP_DIR"
else
    echo "[1/5] cmdline-tools already installed."
fi

# 2. Install API 35 x86_64 AOSP system image
if [ ! -d "$SDK_ROOT/system-images/android-35/default/x86_64" ]; then
    echo "[2/5] Installing $SYS_IMG ..."
    yes | "$SDKMANAGER" --sdk_root="$SDK_ROOT" --licenses >/dev/null 2>&1 || true
    "$SDKMANAGER" --sdk_root="$SDK_ROOT" "$SYS_IMG"
else
    echo "[2/5] System image $SYS_IMG already installed."
fi

# 3. Create AVD yaime_api35 if missing
AVD_DIR="$HOME/.android/avd/${AVD_NAME}.avd"
if [ ! -d "$AVD_DIR" ]; then
    echo "[3/5] Creating AVD $AVD_NAME (pixel_7, API 35 x86_64) ..."
    echo "no" | "$AVDMANAGER" create avd \
        --name "$AVD_NAME" \
        --package "$SYS_IMG" \
        --device "pixel_7" \
        --force

    CFG="$AVD_DIR/config.ini"
    # Ensure soft keyboard always appears even when host has a physical keyboard
    sed -i 's/^hw.keyboard=.*/hw.keyboard=no/' "$CFG" || true
    grep -q '^hw.keyboard=' "$CFG" || echo 'hw.keyboard=no' >> "$CFG"
    sed -i 's/^hw.ramSize=.*/hw.ramSize=4096/' "$CFG" || true
    grep -q '^hw.ramSize=' "$CFG" || echo 'hw.ramSize=4096' >> "$CFG"
    grep -q '^disk.dataPartition.size=' "$CFG" || echo 'disk.dataPartition.size=4G' >> "$CFG"
    grep -q '^hw.gpu.enabled=' "$CFG" || echo 'hw.gpu.enabled=yes' >> "$CFG"
    grep -q '^hw.gpu.mode=' "$CFG" || echo 'hw.gpu.mode=swiftshader_indirect' >> "$CFG"
else
    echo "[3/5] AVD $AVD_NAME already exists."
fi

# 4. Boot once headlessly, configure deterministic settings, and save clean-base snapshot
SNAPSHOT_DIR="$AVD_DIR/snapshots/clean-base"
if [ ! -d "$SNAPSHOT_DIR" ]; then
    echo "[4/5] First headless boot to configure AVD and save 'clean-base' snapshot ..."
    "$ADB" start-server >/dev/null 2>&1 || true
    EMU_LOG="/tmp/yaime_avd_setup.log"
    "$EMULATOR" -avd "$AVD_NAME" \
        -no-window -no-audio -no-boot-anim \
        -gpu swiftshader_indirect \
        -no-snapshot-load -no-snapshot-save \
        -port 5554 >"$EMU_LOG" 2>&1 &
    EMU_PID=$!

    cleanup_emu() {
        "$ADB" -s emulator-5554 emu kill >/dev/null 2>&1 || true
        wait "$EMU_PID" 2>/dev/null || true
    }
    trap cleanup_emu EXIT

    echo "Waiting for emulator-5554 to finish booting..."
    "$ADB" -s emulator-5554 wait-for-device
    for _ in $(seq 1 120); do
        BOOT="$("$ADB" -s emulator-5554 shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')"
        if [ "$BOOT" = "1" ]; then
            break
        fi
        sleep 1
    done
    sleep 3

    # Deterministic test settings: disable animations, stay awake, show IME with hard keyboard
    "$ADB" -s emulator-5554 shell settings put global window_animation_scale 0
    "$ADB" -s emulator-5554 shell settings put global transition_animation_scale 0
    "$ADB" -s emulator-5554 shell settings put global animator_duration_scale 0
    "$ADB" -s emulator-5554 shell settings put secure show_ime_with_hard_keyboard 1
    "$ADB" -s emulator-5554 shell settings put system screen_off_timeout 1800000
    "$ADB" -s emulator-5554 shell svc power stayon true
    "$ADB" -s emulator-5554 shell wm dismiss-keyguard || true
    "$ADB" -s emulator-5554 shell input keyevent 82 || true
    sleep 2

    echo "Saving Quick Boot snapshot 'clean-base' ..."
    "$ADB" -s emulator-5554 emu avd snapshot save clean-base
    sleep 2
    cleanup_emu
    trap - EXIT
    echo "[4/5] Snapshot 'clean-base' saved."
else
    echo "[4/5] Snapshot 'clean-base' already exists."
fi

# 5. Provision uv-managed Python E2E toolchain (.venv + pytest + editable yaime-e2e)
if command -v uv >/dev/null 2>&1; then
    echo "[5/5] Syncing uv Python environment in $REPO_ROOT ..."
    (cd "$REPO_ROOT" && uv sync)
else
    echo "[5/5] WARNING: 'uv' is not installed; skipping Python E2E venv sync." >&2
    echo "      Install uv (https://docs.astral.sh/uv/getting-started/installation/):" >&2
    echo "        Arch/CachyOS: sudo pacman -S uv" >&2
    echo "        macOS/Linux:  curl -LsSf https://astral.sh/uv/install.sh | sh" >&2
    echo "      Then run: uv sync" >&2
fi

echo "AVD setup complete: $AVD_NAME"
