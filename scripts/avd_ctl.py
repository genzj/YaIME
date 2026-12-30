#!/usr/bin/env python3
"""
Python CLI lifecycle controller for YaIME's Android Virtual Device (yaime_api35).

Usage:
  python3 scripts/avd_ctl.py init-snapshot
  python3 scripts/avd_ctl.py start [--gui] [--cold] [--gpu MODE]
  python3 scripts/avd_ctl.py stop
  python3 scripts/avd_ctl.py restart [--gui] [--cold] [--gpu MODE]
  python3 scripts/avd_ctl.py status
  python3 scripts/avd_ctl.py screenshot <out.png>
  python3 scripts/avd_ctl.py logcat <out.txt>
"""
from __future__ import annotations

import argparse
from collections.abc import Mapping
import os
import pathlib
import subprocess
import sys
import time


def _resolve_avd_paths(
    env: Mapping[str, str] | None = None,
    home: pathlib.Path | None = None,
) -> tuple[pathlib.Path, pathlib.Path]:
    source = os.environ if env is None else env
    home_dir = pathlib.Path.home() if home is None else home
    user_home_raw = source.get("ANDROID_USER_HOME", "").strip()
    user_home = pathlib.Path(user_home_raw) if user_home_raw else (home_dir / ".android")
    avd_home_raw = source.get("ANDROID_AVD_HOME", "").strip()
    avd_home = pathlib.Path(avd_home_raw) if avd_home_raw else (user_home / "avd")
    return user_home, avd_home


SDK_ROOT = pathlib.Path(os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or (pathlib.Path.home() / "Android/Sdk"))
ANDROID_USER_HOME, AVD_HOME = _resolve_avd_paths()
AVD_NAME = os.environ.get("YAIME_AVD_NAME", "yaime_api35")
PORT = int(os.environ.get("YAIME_AVD_PORT", "5554"))
BOOT_TIMEOUT_S = int(os.environ.get("YAIME_AVD_BOOT_TIMEOUT", "150"))
SERIAL = f"emulator-{PORT}"
ADB = str(SDK_ROOT / "platform-tools/adb")
EMULATOR = str(SDK_ROOT / "emulator/emulator")
PID_FILE = pathlib.Path(f"/tmp/yaime_avd_{PORT}.pid")
LOG_FILE = pathlib.Path(f"/tmp/yaime_avd_{PORT}.log")
SNAPSHOT_DIR = AVD_HOME / f"{AVD_NAME}.avd/snapshots/clean-base"
DEFAULT_LINUX_QT_PLATFORMS = frozenset({"xcb", "vnc", "offscreen", "linuxfb", "minimal"})


def _env() -> dict[str, str]:
    return {
        **os.environ,
        "ANDROID_HOME": str(SDK_ROOT),
        "ANDROID_SDK_ROOT": str(SDK_ROOT),
        "ANDROID_USER_HOME": str(ANDROID_USER_HOME),
        "ANDROID_AVD_HOME": str(AVD_HOME),
    }


def _bundled_qt_platforms(sdk_root: pathlib.Path | None = None) -> frozenset[str]:
    root = SDK_ROOT if sdk_root is None else sdk_root
    platforms_dir = root / "emulator" / "lib64" / "qt" / "plugins" / "platforms"
    if not platforms_dir.is_dir():
        return DEFAULT_LINUX_QT_PLATFORMS
    plugins: set[str] = set()
    for entry in platforms_dir.iterdir():
        name = entry.name
        if not (name.startswith("libq") and name.endswith(".so")):
            continue
        stem = name[len("libq") : -len(".so")]
        if stem.endswith("AndroidEmu"):
            stem = stem[: -len("AndroidEmu")]
        if stem:
            plugins.add(stem)
    return frozenset(plugins) if plugins else DEFAULT_LINUX_QT_PLATFORMS


def _emulator_env(
    gui: bool,
    base_env: dict[str, str] | None = None,
    platform: str | None = None,
    sdk_root: pathlib.Path | None = None,
) -> dict[str, str]:
    env = dict(_env() if base_env is None else base_env)
    plat = sys.platform if platform is None else platform
    if not gui or not plat.startswith("linux"):
        return env

    available = _bundled_qt_platforms(sdk_root)
    raw_qpa = env.get("QT_QPA_PLATFORM", "").strip()
    if raw_qpa:
        candidates = [tok.strip() for tok in raw_qpa.split(";") if tok.strip()]
        chosen = next((tok for tok in candidates if tok in available), None)
        if chosen is None:
            chosen = "xcb" if "xcb" in available else next(iter(sorted(available)))
        if chosen != raw_qpa:
            print(
                f"Note: QT_QPA_PLATFORM={raw_qpa!r} is not supported by Android Emulator's "
                f"bundled Qt ({', '.join(sorted(available))}); using QT_QPA_PLATFORM={chosen!r}.",
                file=sys.stderr,
            )
            env["QT_QPA_PLATFORM"] = chosen
    else:
        chosen = "xcb" if "xcb" in available else ""
        if chosen == "xcb" and env.get("WAYLAND_DISPLAY") and "wayland" not in available:
            env["QT_QPA_PLATFORM"] = "xcb"

    if chosen == "xcb" and not env.get("DISPLAY"):
        raise RuntimeError(
            "Cannot start AVD with --gui: DISPLAY is not set. "
            "Android Emulator's bundled Qt uses X11/XWayland (xcb); ensure DISPLAY is exported "
            "(for example via XWayland) or omit --gui to run headlessly."
        )
    return env


def _build_emulator_args(
    gui: bool = False,
    cold: bool = False,
    gpu: str | None = None,
    has_snapshot: bool | None = None,
) -> list[str]:
    use_snapshot = (not cold) and (SNAPSHOT_DIR.exists() if has_snapshot is None else has_snapshot)
    if gpu is not None:
        gpu_mode = gpu
    elif use_snapshot or not gui:
        # clean-base is recorded with swiftshader; matching its renderer avoids
        # "Change of GLES renderer detected -> Failed to load snapshot" cold-boot fallbacks.
        gpu_mode = "swiftshader"
    else:
        gpu_mode = "auto"

    args = [EMULATOR, "-avd", AVD_NAME, "-port", str(PORT), "-no-audio", "-no-boot-anim", "-no-snapshot-save"]
    if not gui:
        args += ["-no-window"]
    args += ["-gpu", gpu_mode]
    if use_snapshot:
        args += ["-snapshot", "clean-base"]
    else:
        args += ["-no-snapshot-load"]
    return args


def _read_log_tail(max_lines: int = 40) -> str:
    if not LOG_FILE.exists():
        return "(no emulator log available)"
    try:
        lines = LOG_FILE.read_text(encoding="utf-8", errors="replace").splitlines()
    except OSError as exc:
        return f"(failed to read {LOG_FILE}: {exc})"
    if not lines:
        return "(emulator log is empty)"
    return "\n".join(lines[-max_lines:])


def _cleanup_pid_file(expected_pid: int | None = None) -> None:
    if not PID_FILE.exists():
        return
    if expected_pid is not None:
        try:
            if int(PID_FILE.read_text(encoding="utf-8").strip()) != expected_pid:
                return
        except (OSError, ValueError):
            pass
    PID_FILE.unlink(missing_ok=True)


def _ensure_proc_alive(proc: subprocess.Popen | None) -> None:
    if proc is None:
        return
    rc = proc.poll()
    if rc is not None:
        _cleanup_pid_file(expected_pid=proc.pid)
        raise RuntimeError(
            f"Emulator process (pid={proc.pid}) exited prematurely with code {rc}.\n"
            f"Recent log ({LOG_FILE}):\n{_read_log_tail()}"
        )


def _adb(*args: str, check: bool = True, timeout: int = 60) -> subprocess.CompletedProcess:
    return subprocess.run([ADB, "-s", SERIAL, *args], capture_output=True, text=True, check=check, timeout=timeout, env=_env())


def is_running() -> bool:
    res = subprocess.run([ADB, "devices"], capture_output=True, text=True, check=False, env=_env())
    for line in res.stdout.splitlines():
        parts = line.split()
        if len(parts) >= 2 and parts[0] == SERIAL and parts[1] == "device":
            return True
    return False


def wait_ready(timeout_s: int = 120, proc: subprocess.Popen | None = None) -> None:
    deadline = time.monotonic() + timeout_s
    while time.monotonic() < deadline:
        _ensure_proc_alive(proc)
        if is_running():
            break
        time.sleep(0.5)
    else:
        _ensure_proc_alive(proc)
        raise TimeoutError(
            f"AVD {SERIAL} did not appear in `adb devices` within {timeout_s}s.\n"
            f"Recent log ({LOG_FILE}):\n{_read_log_tail()}"
        )

    while time.monotonic() < deadline:
        _ensure_proc_alive(proc)
        remaining = max(1, int(deadline - time.monotonic()))
        try:
            res = _adb("shell", "getprop", "sys.boot_completed", check=False, timeout=min(15, remaining))
        except subprocess.TimeoutExpired:
            res = None
        if res is not None and res.stdout.strip() == "1":
            break
        time.sleep(1.0)
    else:
        _ensure_proc_alive(proc)
        raise TimeoutError(
            f"AVD {SERIAL} did not finish booting within {timeout_s}s.\n"
            f"Recent log ({LOG_FILE}):\n{_read_log_tail()}"
        )

    time.sleep(2.0)
    _ensure_proc_alive(proc)
    _adb("shell", "wm", "dismiss-keyguard", check=False)
    _adb("shell", "settings", "put", "secure", "show_ime_with_hard_keyboard", "1", check=False)


def start_avd(gui: bool = False, cold: bool = False, gpu: str | None = None) -> str:
    subprocess.run([ADB, "start-server"], capture_output=True, check=False, env=_env())
    if is_running():
        if gui:
            print(
                f"Note: {SERIAL} is already running. Use `restart --gui` to relaunch with a GUI window.",
                file=sys.stderr,
            )
        print(SERIAL)
        return SERIAL

    emu_env = _emulator_env(gui=gui)
    args = _build_emulator_args(gui=gui, cold=cold, gpu=gpu)

    with open(LOG_FILE, "wb") as log_f:
        proc = subprocess.Popen(
            args,
            stdout=log_f,
            stderr=subprocess.STDOUT,
            stdin=subprocess.DEVNULL,
            start_new_session=True,
            env=emu_env,
        )
    PID_FILE.write_text(str(proc.pid), encoding="utf-8")

    wait_ready(timeout_s=BOOT_TIMEOUT_S, proc=proc)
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
    try:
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
    finally:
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
    p_start.add_argument("--gpu", default=None, help="Override emulator -gpu mode (e.g. swiftshader, auto, host)")
    sub.add_parser("stop")
    p_restart = sub.add_parser("restart")
    p_restart.add_argument("--gui", action="store_true")
    p_restart.add_argument("--cold", action="store_true")
    p_restart.add_argument("--gpu", default=None, help="Override emulator -gpu mode (e.g. swiftshader, auto, host)")
    sub.add_parser("status")
    p_shot = sub.add_parser("screenshot")
    p_shot.add_argument("out_path")
    p_log = sub.add_parser("logcat")
    p_log.add_argument("out_path")

    args = parser.parse_args()
    try:
        if args.cmd == "init-snapshot":
            init_snapshot()
        elif args.cmd == "start":
            start_avd(gui=args.gui, cold=args.cold, gpu=args.gpu)
        elif args.cmd == "stop":
            stop_avd()
        elif args.cmd == "restart":
            stop_avd()
            start_avd(gui=args.gui, cold=args.cold, gpu=args.gpu)
        elif args.cmd == "status":
            cmd_status()
        elif args.cmd == "screenshot":
            cmd_screenshot(args.out_path)
        elif args.cmd == "logcat":
            cmd_logcat(args.out_path)
    except (RuntimeError, TimeoutError) as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
