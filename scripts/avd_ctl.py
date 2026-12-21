#!/usr/bin/env python3
"""
Python CLI lifecycle controller for YaIME's Android Virtual Device (yaime_api35).

Usage:
  python3 scripts/avd_ctl.py init-snapshot
  python3 scripts/avd_ctl.py start [--gui] [--cold]
  python3 scripts/avd_ctl.py stop
  python3 scripts/avd_ctl.py restart [--gui] [--cold]
  python3 scripts/avd_ctl.py status
  python3 scripts/avd_ctl.py screenshot <out.png>
  python3 scripts/avd_ctl.py logcat <out.txt>
"""
from __future__ import annotations

import argparse
import os
import pathlib
import subprocess
import sys
import time

SDK_ROOT = pathlib.Path(os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or (pathlib.Path.home() / "Android/Sdk"))
AVD_NAME = os.environ.get("YAIME_AVD_NAME", "yaime_api35")
PORT = int(os.environ.get("YAIME_AVD_PORT", "5554"))
SERIAL = f"emulator-{PORT}"
ADB = str(SDK_ROOT / "platform-tools/adb")
EMULATOR = str(SDK_ROOT / "emulator/emulator")
PID_FILE = pathlib.Path(f"/tmp/yaime_avd_{PORT}.pid")
LOG_FILE = pathlib.Path(f"/tmp/yaime_avd_{PORT}.log")
SNAPSHOT_DIR = pathlib.Path.home() / f".android/avd/{AVD_NAME}.avd/snapshots/clean-base"


def _env() -> dict:
    return {**os.environ, "ANDROID_HOME": str(SDK_ROOT), "ANDROID_SDK_ROOT": str(SDK_ROOT)}


def _adb(*args: str, check: bool = True, timeout: int = 60) -> subprocess.CompletedProcess:
    return subprocess.run([ADB, "-s", SERIAL, *args], capture_output=True, text=True, check=check, timeout=timeout, env=_env())


def is_running() -> bool:
    res = subprocess.run([ADB, "devices"], capture_output=True, text=True, check=False, env=_env())
    for line in res.stdout.splitlines():
        parts = line.split()
        if len(parts) >= 2 and parts[0] == SERIAL and parts[1] == "device":
            return True
    return False


def wait_ready(timeout_s: int = 120) -> None:
    subprocess.run([ADB, "-s", SERIAL, "wait-for-device"], check=True, timeout=timeout_s, env=_env())
    deadline = time.time() + timeout_s
    while time.time() < deadline:
        res = _adb("shell", "getprop", "sys.boot_completed", check=False)
        if res.stdout.strip() == "1":
            break
        time.sleep(1.0)
    else:
        raise TimeoutError(f"AVD {SERIAL} did not finish booting within {timeout_s}s")
    time.sleep(2.0)
    _adb("shell", "wm", "dismiss-keyguard", check=False)
    _adb("shell", "settings", "put", "secure", "show_ime_with_hard_keyboard", "1", check=False)


def start_avd(gui: bool = False, cold: bool = False) -> str:
    subprocess.run([ADB, "start-server"], capture_output=True, check=False, env=_env())
    if is_running():
        print(SERIAL)
        return SERIAL

    args = [EMULATOR, "-avd", AVD_NAME, "-port", str(PORT), "-no-audio", "-no-boot-anim", "-no-snapshot-save"]
    if gui:
        args += ["-gpu", "auto"]
    else:
        args += ["-no-window", "-gpu", "swiftshader_indirect"]

    if cold or not SNAPSHOT_DIR.exists():
        args += ["-no-snapshot-load"]
    else:
        args += ["-snapshot", "clean-base"]

    log_f = open(LOG_FILE, "wb")
    proc = subprocess.Popen(args, stdout=log_f, stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL, start_new_session=True, env=_env())
    PID_FILE.write_text(str(proc.pid), encoding="utf-8")

    wait_ready(timeout_s=150)
    print(SERIAL)
    return SERIAL


def stop_avd() -> None:
    _adb("emu", "kill", check=False, timeout=20)
    if PID_FILE.exists():
        try:
            pid = int(PID_FILE.read_text().strip())
            for _ in range(20):
                try:
                    os.kill(pid, 0)
                    time.sleep(0.5)
                except OSError:
                    break
            else:
                os.kill(pid, 9)
        except Exception:
            pass
        PID_FILE.unlink(missing_ok=True)
    # Wait until adb devices no longer shows SERIAL
    for _ in range(15):
        if not is_running():
            break
        time.sleep(0.5)
    print(f"Stopped {SERIAL}")


def init_snapshot() -> None:
    stop_avd()
    print(f"Cold booting {AVD_NAME} to configure deterministic settings and save 'clean-base' snapshot...")
    start_avd(gui=False, cold=True)
    time.sleep(3.0)
    settings_cmds = [
        ("settings", "put", "global", "window_animation_scale", "0"),
        ("settings", "put", "global", "transition_animation_scale", "0"),
        ("settings", "put", "global", "animator_duration_scale", "0"),
        ("settings", "put", "secure", "show_ime_with_hard_keyboard", "1"),
        ("settings", "put", "system", "screen_off_timeout", "1800000"),
        ("svc", "power", "stayon", "true"),
        ("wm", "dismiss-keyguard",),
        ("input", "keyevent", "82"),
    ]
    for cmd in settings_cmds:
        _adb("shell", *cmd, check=False)
    time.sleep(2.0)
    print("Saving Quick Boot snapshot 'clean-base'...")
    res = _adb("emu", "avd", "snapshot", "save", "clean-base", check=True, timeout=60)
    print(res.stdout.strip())
    time.sleep(1.5)
    stop_avd()
    print("Snapshot 'clean-base' saved successfully.")


def cmd_status() -> None:
    res = subprocess.run([ADB, "devices"], capture_output=True, text=True, check=False, env=_env())
    print(res.stdout.strip())
    if is_running():
        ime = _adb("shell", "settings", "get", "secure", "default_input_method", check=False).stdout.strip()
        print(f"AVD={SERIAL} running=true default_ime={ime}")
    else:
        print(f"AVD={SERIAL} running=false")


def cmd_screenshot(out_path: str) -> None:
    p = pathlib.Path(out_path)
    p.parent.mkdir(parents=True, exist_ok=True)
    res = subprocess.run([ADB, "-s", SERIAL, "exec-out", "screencap", "-p"], capture_output=True, check=True, timeout=30, env=_env())
    p.write_bytes(res.stdout)
    print(f"Saved screenshot: {p}")


def cmd_logcat(out_path: str) -> None:
    p = pathlib.Path(out_path)
    p.parent.mkdir(parents=True, exist_ok=True)
    logs = _adb("logcat", "-d", "-v", "time", "YaIME-RimeJNI:V", "YaIME-RimeEngine:V", "YAIME_HARNESS:V", "AndroidRuntime:E", "DEBUG:F", "*:S", check=False).stdout
    ime_dump = _adb("shell", "dumpsys", "input_method", check=False).stdout
    p.write_text(logs + "\n\n=== DUMPSYS INPUT_METHOD ===\n" + ime_dump, encoding="utf-8")
    print(f"Saved diagnostics: {p}")


def main() -> int:
    parser = argparse.ArgumentParser(description="YaIME AVD lifecycle controller")
    sub = parser.add_subparsers(dest="cmd", required=True)
    sub.add_parser("init-snapshot")
    p_start = sub.add_parser("start")
    p_start.add_argument("--gui", action="store_true")
    p_start.add_argument("--cold", action="store_true")
    sub.add_parser("stop")
    p_restart = sub.add_parser("restart")
    p_restart.add_argument("--gui", action="store_true")
    p_restart.add_argument("--cold", action="store_true")
    sub.add_parser("status")
    p_shot = sub.add_parser("screenshot")
    p_shot.add_argument("out_path")
    p_log = sub.add_parser("logcat")
    p_log.add_argument("out_path")

    args = parser.parse_args()
    if args.cmd == "init-snapshot":
        init_snapshot()
    elif args.cmd == "start":
        start_avd(gui=args.gui, cold=args.cold)
    elif args.cmd == "stop":
        stop_avd()
    elif args.cmd == "restart":
        stop_avd()
        start_avd(gui=args.gui, cold=args.cold)
    elif args.cmd == "status":
        cmd_status()
    elif args.cmd == "screenshot":
        cmd_screenshot(args.out_path)
    elif args.cmd == "logcat":
        cmd_logcat(args.out_path)
    return 0


if __name__ == "__main__":
    sys.exit(main())
