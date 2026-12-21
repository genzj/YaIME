#!/usr/bin/env bash
set -euo pipefail

# Lifecycle manager for YaIME's headless/GUI Android Virtual Device (yaime_api35).
# Usage:
#   ./scripts/avd_session.sh start [--gui] [--cold]
#   ./scripts/avd_session.sh stop
#   ./scripts/avd_session.sh restart [--gui] [--cold]
#   ./scripts/avd_session.sh status
#   ./scripts/avd_session.sh screenshot <output.png>
#   ./scripts/avd_session.sh logcat <output.txt>

SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
AVD_NAME="${YAIME_AVD_NAME:-yaime_api35}"
PORT="${YAIME_AVD_PORT:-5554}"
SERIAL="emulator-${PORT}"
ADB="$SDK_ROOT/platform-tools/adb"
EMULATOR="$SDK_ROOT/emulator/emulator"
PID_FILE="/tmp/yaime_avd_${PORT}.pid"
LOG_FILE="/tmp/yaime_avd_${PORT}.log"

export ANDROID_HOME="$SDK_ROOT"
export ANDROID_SDK_ROOT="$SDK_ROOT"

is_running() {
    "$ADB" devices 2>/dev/null | awk '{print $1, $2}' | grep -q "^${SERIAL} device$"
}

wait_ready() {
    "$ADB" -s "$SERIAL" wait-for-device
    for _ in $(seq 1 90); do
        BOOT="$("$ADB" -s "$SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')"
        if [ "$BOOT" = "1" ]; then
            break
        fi
        sleep 1
    done
    "$ADB" -s "$SERIAL" shell wm dismiss-keyguard >/dev/null 2>&1 || true
    "$ADB" -s "$SERIAL" shell settings put secure show_ime_with_hard_keyboard 1 >/dev/null 2>&1 || true
}

cmd_start() {
    local gui=0
    local cold=0
    for arg in "$@"; do
        case "$arg" in
            --gui) gui=1 ;;
            --cold) cold=1 ;;
        esac
    done

    "$ADB" start-server >/dev/null 2>&1 || true
    if is_running; then
        echo "$SERIAL"
        return 0
    fi

    local args=(-avd "$AVD_NAME" -port "$PORT" -no-audio -no-boot-anim -no-snapshot-save)
    if [ "$gui" -eq 0 ]; then
        args+=(-no-window -gpu swiftshader_indirect)
    else
        args+=(-gpu auto)
    fi

    if [ "$cold" -eq 1 ] || [ ! -d "$HOME/.android/avd/${AVD_NAME}.avd/snapshots/clean-base" ]; then
        args+=(-no-snapshot-load)
    else
        args+=(-snapshot clean-base)
    fi

    nohup "$EMULATOR" "${args[@]}" >"$LOG_FILE" 2>&1 </dev/null &
    echo $! >"$PID_FILE"

    wait_ready
    echo "$SERIAL"
}

cmd_stop() {
    "$ADB" -s "$SERIAL" emu kill >/dev/null 2>&1 || true
    if [ -f "$PID_FILE" ]; then
        local pid
        pid="$(cat "$PID_FILE" 2>/dev/null || true)"
        if [ -n "$pid" ] && kill -0 "$pid" 2>/dev/null; then
            for _ in $(seq 1 15); do
                kill -0 "$pid" 2>/dev/null || break
                sleep 0.5
            done
            kill -9 "$pid" 2>/dev/null || true
        fi
        rm -f "$PID_FILE"
    fi
    echo "Stopped $SERIAL"
}

cmd_status() {
    "$ADB" devices
    if is_running; then
        local ime
        ime="$("$ADB" -s "$SERIAL" shell settings get secure default_input_method 2>/dev/null | tr -d '\r')"
        echo "AVD=$SERIAL running=true default_ime=$ime"
    else
        echo "AVD=$SERIAL running=false"
    fi
}

cmd_screenshot() {
    local out="${1:?Usage: avd_session.sh screenshot <output.png>}"
    mkdir -p "$(dirname "$out")"
    "$ADB" -s "$SERIAL" exec-out screencap -p >"$out"
    echo "Saved screenshot: $out"
}

cmd_logcat() {
    local out="${1:?Usage: avd_session.sh logcat <output.txt>}"
    mkdir -p "$(dirname "$out")"
    {
        echo "=== LOGCAT (YaIME + AndroidRuntime + DEBUG) ==="
        "$ADB" -s "$SERIAL" logcat -d -v time YaIME-RimeJNI:V YaIME-RimeEngine:V YAIME_HARNESS:V AndroidRuntime:E DEBUG:F "*:S"
        echo ""
        echo "=== DUMPSYS INPUT_METHOD ==="
        "$ADB" -s "$SERIAL" shell dumpsys input_method | grep -E "mCurMethodId|mInputShown|mIsInputViewShown|info.genzj.yaime" || true
    } >"$out"
    echo "Saved diagnostics: $out"
}

CMD="${1:-status}"
shift || true

case "$CMD" in
    start) cmd_start "$@" ;;
    stop) cmd_stop ;;
    restart) cmd_stop; cmd_start "$@" ;;
    status) cmd_status ;;
    screenshot) cmd_screenshot "$@" ;;
    logcat) cmd_logcat "$@" ;;
    *)
        echo "Usage: $0 {start [--gui] [--cold]|stop|restart [--gui] [--cold]|status|screenshot <out.png>|logcat <out.txt>}" >&2
        exit 2
        ;;
esac
