"""Low-level ADB transport, APK installation, window/surface inspection, and system toggles."""
from __future__ import annotations

import re
import subprocess
import time
from pathlib import Path
from typing import List, Optional

from yaime_e2e.driver.models import ADB_BIN, IME_ID, PKG, ROOT_DIR


def parse_ime_surface_top(sf_out: str) -> Optional[float]:
    """Parse SurfaceFlinger's displayed Y translation (ty) for the active InputMethod layer."""
    lines = sf_out.splitlines()
    for i, line in enumerate(lines):
        if re.search(r"^\s*(?:Layer\s+\[\d+\]\s+)?InputMethod#\d+\b", line):
            snippet = "\n".join(lines[i : i + 8])
            m_ty = re.search(r"\btoDisplayTransform=\{[^}]*\bty=([-\d.]+)", snippet)
            if m_ty:
                return float(m_ty.group(1))
    for i, line in enumerate(lines):
        if "InputMethod#" in line:
            snippet = "\n".join(lines[i : i + 6])
            m_ty = re.search(r"\btoDisplayTransform=\{[^}]*\bty=([-\d.]+)", snippet)
            if m_ty:
                return float(m_ty.group(1))
    return None


class AdbClient:
    """Thin wrapper over Android Debug Bridge (`adb -s <serial>`)."""

    def __init__(self, serial: str = "emulator-5554", adb_bin: str = ADB_BIN):
        self.serial = serial
        self.adb_bin = adb_bin
        self.ime_offset_warnings: List[str] = []
        self._night_mode: Optional[bool] = None
        self.surface_epoch: int = 0

    def adb(self, *args: str, check: bool = True, timeout: int = 60) -> subprocess.CompletedProcess:
        cmd = [self.adb_bin, "-s", self.serial, *args]
        return subprocess.run(cmd, capture_output=True, text=True, check=check, timeout=timeout)

    def shell(self, *args: str, check: bool = True, timeout: int = 60) -> str:
        res = self.adb("shell", *args, check=check, timeout=timeout)
        return res.stdout

    def screencap_png(self, timeout: int = 30) -> bytes:
        cmd = [self.adb_bin, "-s", self.serial, "exec-out", "screencap", "-p"]
        res = subprocess.run(cmd, capture_output=True, check=True, timeout=timeout)
        return res.stdout

    def clear_logcat(self) -> None:
        self.adb("logcat", "-c", check=False)

    def read_logcat(self, *filters: str) -> str:
        return self.adb("logcat", "-d", "-s", *filters, check=False).stdout

    def install_and_activate_yaime(self, apk_path: Optional[Path] = None) -> None:
        apk = apk_path or (ROOT_DIR / "app/build/outputs/apk/debug/app-debug.apk")
        if not apk.exists():
            raise FileNotFoundError(f"APK not found at {apk}. Run ./gradlew assembleDebug first.")
        # Reset IME before reinstall so Android 15 IMMS cleanly rebinds YaImeService afterwards
        self.shell("ime", "reset", check=False)
        self.shell("am", "force-stop", PKG, check=False)
        self.adb("install", "-r", "-t", str(apk), timeout=120)
        time.sleep(0.5)
        self.adb("logcat", "-c")
        self.shell("ime", "enable", IME_ID)
        self.shell("ime", "set", IME_ID)
        self.surface_epoch += 1
        time.sleep(0.6)

    def set_night_mode(self, dark: bool, force: bool = False) -> None:
        if not force and self._night_mode is dark:
            return
        self.shell("cmd", "uimode", "night", "yes" if dark else "no")
        self._night_mode = dark
        time.sleep(0.6)

    def set_rotation(self, rotation: int, auto_rotate: bool = False, pause_s: float = 1.2) -> None:
        self.shell("settings", "put", "system", "accelerometer_rotation", "1" if auto_rotate else "0")
        self.shell("settings", "put", "system", "user_rotation", str(rotation))
        self.surface_epoch += 1
        if pause_s > 0:
            time.sleep(pause_s)

    def press_back(self, pause_s: float = 0.75) -> None:
        self.shell("input", "keyevent", "KEYCODE_BACK")
        if pause_s > 0:
            time.sleep(pause_s)

    def press_home(self, pause_s: float = 0.5) -> None:
        self.shell("input", "keyevent", "KEYCODE_HOME")
        if pause_s > 0:
            time.sleep(pause_s)

    def top_resumed_activity(self) -> str:
        out = self.shell("dumpsys", "activity", "activities", check=False)
        for line in out.splitlines():
            s = line.strip()
            if s.startswith("topResumedActivity="):
                m = re.search(r"u\d+\s+([^\s}]+)", s)
                return m.group(1) if m else s
        return ""

    def task_activity_count(self, affinity_substr: str) -> int:
        out = self.shell("dumpsys", "activity", "activities", check=False)
        for line in out.splitlines():
            s = line.strip()
            if s.startswith("* Task{") and affinity_substr in s:
                m = re.search(r"\bsz=(\d+)", s)
                if m:
                    return int(m.group(1))
        return 0

    def ime_input_shown(self) -> bool:
        out = self.shell("dumpsys", "input_method", check=False)
        return "mInputShown=true" in out

    def ime_surface_top(self) -> Optional[float]:
        """Returns SurfaceFlinger's displayed Y translation (ty) for the active InputMethod layer."""
        sf_out = self.shell("dumpsys SurfaceFlinger --layers | grep -A 8 'InputMethod#'", check=False)
        return parse_ime_surface_top(sf_out)

    def ime_frame_top(self, fallback_top: int = 1419) -> int:
        out = self.shell("dumpsys", "window", "windows", check=False)
        in_ime = False
        for line in out.splitlines():
            if "Window{" in line and "InputMethod}" in line:
                in_ime = True
            elif in_ime and "Window{" in line:
                break
            if in_ime:
                m = re.search(r"frame=\[0,(\d+)\]\[\d+,\d+\]", line)
                if m:
                    return int(m.group(1))
        return fallback_top
