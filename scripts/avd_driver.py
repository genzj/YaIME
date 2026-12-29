#!/usr/bin/env python3
"""
Reusable Python 3 driver (stdlib only) for automated AVD E2E & visual-loopback testing of YaIME.

Import AvdImeDriver from tests/e2e/ scripts or targeted bug-reproduction scripts to:
- Install/enable/activate YaIME and wait for RIME deployment
- Launch the debug ImeTestHarnessActivity in text/number/password/uri modes
- Query exact committed text, cursor selection, and live IME window geometry
- Drive taps, up/down flicks, and long-press + slide gestures (via `input motionevent`)
- Capture numbered PNG screenshot checkpoints and collect logcat + dumpsys diagnostics
"""
from __future__ import annotations

import json
import os
import re
import subprocess
import time
from dataclasses import dataclass, field
from datetime import datetime
from pathlib import Path
from typing import Callable, Dict, List, Optional, Tuple

ROOT_DIR = Path(__file__).resolve().parent.parent
DEFAULT_SDK = Path(os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or (Path.home() / "Android/Sdk"))
ADB_BIN = str(DEFAULT_SDK / "platform-tools/adb")
IME_ID = "info.genzj.yaime/.ime.YaImeService"
PKG = "info.genzj.yaime"
HARNESS_COMPONENT = f"{PKG}/{PKG}.debug.ImeTestHarnessActivity"
SETTINGS_COMPONENT = f"{PKG}/{PKG}.settings.SettingsActivity"
HEIGHT_PREVIEW_COMPONENT = f"{PKG}/{PKG}.settings.HeightPreviewActivity"

# Normalized [0..1] key rectangles mirroring Kotlin layout definitions
Rect = Tuple[float, float, float, float]


def _build_luanxu17_uniform_map() -> Dict[str, Rect]:
    row_h = 0.25
    col_w = 1.0 / 6.0
    m: Dict[str, Rect] = {}
    r1 = ["h", "s", "z", "b", "x", "m"]
    r2 = ["l", "d", "y", "w", "j", "n"]
    r3 = ["c", "q", "g", "f", "t", "backspace"]
    for c, k in enumerate(r1):
        m[k] = (c * col_w, 0.0, (c + 1) * col_w, row_h)
    for c, k in enumerate(r2):
        m[k] = (c * col_w, row_h, (c + 1) * col_w, 2 * row_h)
    for c, k in enumerate(r3):
        m[k] = (c * col_w, 2 * row_h, (c + 1) * col_w, 3 * row_h)
    widths = [("123", 0.14), ("sym", 0.12), ("comma", 0.12), ("space", 0.34), ("lang", 0.13), ("enter", 0.15)]
    x = 0.0
    for k, w in widths:
        m[k] = (x, 0.75, min(1.0, x + w), 1.0)
        x += w
    return m


def _build_luanxu17_split_map() -> Dict[str, Rect]:
    row_h = 0.25
    center_w = 0.11
    side_w = (1.0 - center_w) / 6.0
    right_start = 3 * side_w + center_w

    def col_bounds(col_idx: int) -> Tuple[float, float]:
        if col_idx < 3:
            return col_idx * side_w, (col_idx + 1) * side_w
        rc = col_idx - 3
        return right_start + rc * side_w, right_start + (rc + 1) * side_w

    m: Dict[str, Rect] = {}
    rows = [
        ["h", "s", "z", "b", "x", "m"],
        ["l", "d", "y", "w", "j", "n"],
        ["c", "q", "g", "f", "t", "backspace"],
    ]
    for r, keys in enumerate(rows):
        for c, k in enumerate(keys):
            l, ri = col_bounds(c)
            m[k] = (l, r * row_h, ri, (r + 1) * row_h)

    center_l = 3 * side_w
    center_r = center_l + center_w
    ph = 0.75 / 4.0
    for idx, name in enumerate(["p0", "p1", "p2", "p3"]):
        m[name] = (center_l, idx * ph, center_r, (idx + 1) * ph)

    widths = [("123", 0.15), ("sym", 0.13), ("space", 0.42), ("lang", 0.14), ("enter", 0.16)]
    x = 0.0
    for k, w in widths:
        m[k] = (x, 0.75, min(1.0, x + w), 1.0)
        x += w
    return m


def _build_en26_map() -> Dict[str, Rect]:
    row_h = 0.25
    m: Dict[str, Rect] = {}
    for i, ch in enumerate("qwertyuiop"):
        m[ch] = (i * 0.10, 0.0, (i + 1) * 0.10, row_h)
    for i, ch in enumerate("asdfghjkl"):
        m[ch] = (0.05 + i * 0.10, row_h, 0.05 + (i + 1) * 0.10, 2 * row_h)
    m["shift"] = (0.0, 2 * row_h, 0.15, 3 * row_h)
    for i, ch in enumerate("zxcvbnm"):
        m[ch] = (0.15 + i * 0.10, 2 * row_h, 0.15 + (i + 1) * 0.10, 3 * row_h)
    m["backspace"] = (0.85, 2 * row_h, 1.0, 3 * row_h)
    widths = [("123", 0.13), ("sym", 0.10), ("comma", 0.09), ("space", 0.32), ("period", 0.09), ("lang", 0.12), ("enter", 0.15)]
    x = 0.0
    for k, w in widths:
        m[k] = (x, 0.75, min(1.0, x + w), 1.0)
        x += w
    return m


def _build_en_t9_map() -> Dict[str, Rect]:
    row_h = 0.25
    left_w = 0.16
    right_w = 0.18
    mid_w = (1.0 - left_w - right_w) / 3.0
    m: Dict[str, Rect] = {}
    ph = 0.75 / 4.0
    for i in range(4):
        m[f"p{i}"] = (0.0, i * ph, left_w, (i + 1) * ph)
    digits = ["1", "2", "3", "4", "5", "6", "7", "8", "9"]
    for idx, d in enumerate(digits):
        r, c = divmod(idx, 3)
        l = left_w + c * mid_w
        m[d] = (l, r * row_h, l + mid_w, (r + 1) * row_h)
    right_l = 1.0 - right_w
    m["backspace"] = (right_l, 0.0, 1.0, row_h)
    m["shift"] = (right_l, row_h, 1.0, 2 * row_h)
    m["sym"] = (right_l, 2 * row_h, 1.0, 3 * row_h)
    m["123"] = (0.0, 0.75, 0.16, 1.0)
    m["lang"] = (0.16, 0.75, 0.32, 1.0)
    m["space"] = (0.32, 0.75, 0.82, 1.0)
    m["enter"] = (0.82, 0.75, 1.0, 1.0)
    return m


def _build_numpad9_map() -> Dict[str, Rect]:
    row_h = 0.25
    left_w = 0.18
    right_w = 0.20
    col_w = (1.0 - left_w - right_w) / 3.0
    m: Dict[str, Rect] = {}
    for i, op in enumerate(["+", "-", "*", "/"]):
        m[op] = (0.0, i * row_h, left_w, (i + 1) * row_h)
    for idx, d in enumerate("123456789"):
        r, c = divmod(idx, 3)
        l = left_w + c * col_w
        m[d] = (l, r * row_h, l + col_w, (r + 1) * row_h)
    m["."] = (left_w, 0.75, left_w + col_w, 1.0)
    m["0"] = (left_w + col_w, 0.75, left_w + 2 * col_w, 1.0)
    m["space"] = (left_w + 2 * col_w, 0.75, 1.0 - right_w, 1.0)
    rl = 1.0 - right_w
    m["backspace"] = (rl, 0.0, 1.0, row_h)
    m["sym"] = (rl, row_h, 1.0, 2 * row_h)
    m["return"] = (rl, 2 * row_h, 1.0, 3 * row_h)
    m["enter"] = (rl, 3 * row_h, 1.0, 1.0)
    return m


LAYOUT_MAPS: Dict[str, Dict[str, Rect]] = {
    "luanxu17_uniform": _build_luanxu17_uniform_map(),
    "luanxu17_split": _build_luanxu17_split_map(),
    "en_qwerty26": _build_en26_map(),
    "en_t9": _build_en_t9_map(),
    "numpad9": _build_numpad9_map(),
}


@dataclass
class HarnessState:
    mode: str
    text: str
    sel_start: int
    sel_end: int
    ime_visible: bool
    ime_inset_px: int
    nav_bar_inset_px: int
    status_bar_inset_px: int
    screen_w: int
    screen_h: int
    density: float
    grid_style: str
    finals_hint: bool
    english_mode: str
    height_portrait_dp: int
    english_auto_cap: bool = True
    ui_label_language: str = "FOLLOW_INPUT_LAYOUT"
    theme_id: str = "default"
    theme_appearance_mode: str = "FOLLOW_SYSTEM"
    haptic_enabled: bool = True
    haptic_strength: str = "MEDIUM"
    haptic_theme: str = "CRISP"
    haptic_classic_duration: str = "MEDIUM"
    clipboard_ttl_days: int = 7
    clipboard_active_count: int = 0
    clipboard_pinned_count: int = 0
    clipboard_active_top: str = ""
    clipboard_pinned_top: str = ""
    secondary_text: str = ""
    secondary_sel_start: int = 0
    secondary_sel_end: int = 0
    focused_field: str = "primary"
    last_submitted_text: str = ""
    primary_rect: Optional[Tuple[int, int, int, int]] = None
    secondary_rect: Optional[Tuple[int, int, int, int]] = None
    submit_rect: Optional[Tuple[int, int, int, int]] = None
    submit_clear_rect: Optional[Tuple[int, int, int, int]] = None

    @classmethod
    def from_json(cls, data: dict) -> "HarnessState":
        def _rect(key: str) -> Optional[Tuple[int, int, int, int]]:
            raw = data.get(key)
            if isinstance(raw, list) and len(raw) == 4:
                return (int(raw[0]), int(raw[1]), int(raw[2]), int(raw[3]))
            return None

        return cls(
            mode=data.get("mode", "text"),
            text=data.get("text", ""),
            sel_start=int(data.get("selStart", 0)),
            sel_end=int(data.get("selEnd", 0)),
            ime_visible=bool(data.get("imeVisible", False)),
            ime_inset_px=int(data.get("imeInsetPx", 0)),
            nav_bar_inset_px=int(data.get("navBarInsetPx", 0)),
            status_bar_inset_px=int(data.get("statusBarInsetPx", 0)),
            screen_w=int(data.get("screenW", 1080)),
            screen_h=int(data.get("screenH", 2400)),
            density=float(data.get("density", 2.625)),
            grid_style=data.get("gridStyle", "UNIFORM_6COL"),
            finals_hint=bool(data.get("finalsHint", True)),
            english_mode=data.get("englishMode", "QWERTY_26"),
            english_auto_cap=bool(data.get("englishAutoCap", True)),
            ui_label_language=data.get("uiLabelLanguage", "FOLLOW_INPUT_LAYOUT"),
            height_portrait_dp=int(data.get("heightPortraitDp", 268)),
            theme_id=data.get("themeId", "default"),
            theme_appearance_mode=data.get("themeAppearanceMode", "FOLLOW_SYSTEM"),
            haptic_enabled=bool(data.get("hapticEnabled", True)),
            haptic_strength=data.get("hapticStrength", "MEDIUM"),
            haptic_theme=data.get("hapticTheme", "CRISP"),
            haptic_classic_duration=data.get("hapticClassicDuration", "MEDIUM"),
            clipboard_ttl_days=int(data.get("clipboardTtlDays", 7)),
            clipboard_active_count=int(data.get("clipboardActiveCount", 0)),
            clipboard_pinned_count=int(data.get("clipboardPinnedCount", 0)),
            clipboard_active_top=data.get("clipboardActiveTop", ""),
            clipboard_pinned_top=data.get("clipboardPinnedTop", ""),
            secondary_text=data.get("secondaryText", ""),
            secondary_sel_start=int(data.get("secondarySelStart", 0)),
            secondary_sel_end=int(data.get("secondarySelEnd", 0)),
            focused_field=data.get("focusedField", "primary"),
            last_submitted_text=data.get("lastSubmittedText", ""),
            primary_rect=_rect("primaryRect"),
            secondary_rect=_rect("secondaryRect"),
            submit_rect=_rect("submitRect"),
            submit_clear_rect=_rect("submitClearRect"),
        )


@dataclass
class ScenarioResult:
    name: str
    passed: bool
    duration_s: float
    error: Optional[str] = None
    screenshots: List[str] = field(default_factory=list)


class AvdImeDriver:
    def __init__(self, serial: str = "emulator-5554", out_dir: Optional[Path] = None):
        self.serial = serial
        if out_dir is None:
            stamp = datetime.now().strftime("%Y%m%d-%H%M%S")
            out_dir = ROOT_DIR / "test-artifacts" / f"avd-run-{stamp}"
        self.out_dir = Path(out_dir)
        self.out_dir.mkdir(parents=True, exist_ok=True)
        self._shot_counter = 0
        self.current_scenario_shots: List[str] = []
        self.ime_offset_warnings: List[str] = []

    # --- Low-level ADB helpers ---

    def adb(self, *args: str, check: bool = True, timeout: int = 60) -> subprocess.CompletedProcess:
        cmd = [ADB_BIN, "-s", self.serial, *args]
        return subprocess.run(cmd, capture_output=True, text=True, check=check, timeout=timeout)

    def shell(self, *args: str, check: bool = True, timeout: int = 60) -> str:
        res = self.adb("shell", *args, check=check, timeout=timeout)
        return res.stdout

    # --- Setup / Lifecycle ---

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
        time.sleep(0.6)

    def open_harness(
        self,
        mode: str = "text",
        clear: bool = True,
        wait_ime_s: float = 12.0,
        auto_recover_offset: bool = True,
    ) -> HarnessState:
        args = [
            "am", "start",
            "--activity-clear-top",
            "-n", HARNESS_COMPONENT,
            "--es", "mode", mode,
            "--ez", "clear", "true" if clear else "false",
        ]
        self.shell(*args)
        time.sleep(0.5)
        self.shell("am", "broadcast", "-a", f"{PKG}.debug.ACTION_SHOW_IME", "-p", PKG)
        deadline = time.time() + wait_ime_s
        last_state: Optional[HarnessState] = None
        while time.time() < deadline:
            last_state = self.query_state()
            if last_state.ime_visible and last_state.ime_inset_px > 200:
                return self.verify_or_recover_ime_surface(last_state, auto_recover=auto_recover_offset)
            time.sleep(0.35)
        if last_state is None:
            raise RuntimeError("Failed to query harness state")
        return last_state

    def wait_for_rime_ready(self, timeout_s: float = 60.0) -> None:
        """Waits until RimeEngine logs 'RIME initialized' (handles first-time dictionary deployment)."""
        deadline = time.time() + timeout_s
        while time.time() < deadline:
            logs = self.adb("logcat", "-d", "-s", "YaIME-RimeEngine:I", "YaIME-RimeJNI:I", check=False).stdout
            if "RIME initialized" in logs:
                time.sleep(0.3)
                return
            time.sleep(0.5)
        raise TimeoutError(f"Timed out waiting {timeout_s}s for RIME initialization")

    def open_settings(self) -> None:
        self.shell("am", "start", "-n", SETTINGS_COMPONENT)
        time.sleep(0.7)

    def open_settings_from_launcher(self) -> None:
        self.shell(
            "am", "start",
            "-a", "android.intent.action.MAIN",
            "-c", "android.intent.category.LAUNCHER",
            "-n", SETTINGS_COMPONENT,
            "-f", "0x10200000",
        )
        time.sleep(0.8)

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
        sf_out = self.shell("dumpsys", "SurfaceFlinger", check=False)
        lines = sf_out.splitlines()
        for i, line in enumerate(lines):
            if re.search(r"^\s*(?:Layer\s+\[\d+\]\s+)?InputMethod#\d+\b", line):
                snippet = "\n".join(lines[i:i + 8])
                m_ty = re.search(r"\btoDisplayTransform=\{[^}]*\bty=([-\d.]+)", snippet)
                if m_ty:
                    return float(m_ty.group(1))
        for i, line in enumerate(lines):
            if "InputMethod#" in line:
                snippet = "\n".join(lines[i:i + 6])
                m_ty = re.search(r"\btoDisplayTransform=\{[^}]*\bty=([-\d.]+)", snippet)
                if m_ty:
                    return float(m_ty.group(1))
        return None

    def ime_surface_offset_px(self, state: Optional[HarnessState] = None) -> Optional[float]:
        """Returns (sf_ty - (screen_h - ime_inset_px)), or None if layer transform is unavailable."""
        s = state or self.query_state()
        sf_ty = self.ime_surface_top()
        if sf_ty is None:
            return None
        expected_top = s.screen_h - s.ime_inset_px
        return sf_ty - expected_top

    def verify_or_recover_ime_surface(
        self,
        state: HarnessState,
        auto_recover: bool = True,
        tolerance_px: float = 4.0,
    ) -> HarnessState:
        """
        Checks whether SurfaceFlinger's InputMethod layer matches expected top (screen_h - ime_inset_px).
        If a stuck insets_animation leash offset is detected (issue #47), logs a clear diagnostic and
        optionally recovers via hide/re-show instead of letting later taps land shifted.
        """
        offset = self.ime_surface_offset_px(state)
        if offset is None or abs(offset) <= tolerance_px:
            return state

        # Allow one brief settle period in case a show animation is still finishing.
        time.sleep(0.25)
        state = self.query_state()
        sf_ty = self.ime_surface_top()
        if sf_ty is None:
            return state
        expected_top = state.screen_h - state.ime_inset_px
        offset = sf_ty - expected_top
        if abs(offset) <= tolerance_px:
            return state

        msg = (
            f"Stuck InputMethod surface offset detected: expectedTop={expected_top} "
            f"sf_ty={sf_ty:.1f} offset={offset:+.1f}px navBarInsetPx={state.nav_bar_inset_px}"
        )
        print(f"    [WARN] {msg}")
        self.ime_offset_warnings.append(msg)

        if not auto_recover:
            return state

        # Attempt clean hide + re-show to release the stuck insets_animation leash.
        if self.ime_input_shown():
            self.shell("input", "keyevent", "KEYCODE_BACK", check=False)
            time.sleep(0.35)
        self.shell("am", "broadcast", "-a", f"{PKG}.debug.ACTION_SHOW_IME", "-p", PKG, check=False)
        deadline = time.time() + 6.0
        while time.time() < deadline:
            time.sleep(0.3)
            state = self.query_state()
            if state.ime_visible and state.ime_inset_px > 200:
                new_offset = self.ime_surface_offset_px(state)
                if new_offset is not None and abs(new_offset) <= tolerance_px:
                    print(f"    [INFO] Recovered InputMethod surface offset (offset={new_offset:+.1f}px)")
                    return state
        return state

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

    def flick_lang_to_settings(
        self,
        layout_name: str = "luanxu17_uniform",
        state: Optional[HarnessState] = None,
        height_dp: int = 268,
        pause_s: float = 0.9,
    ) -> None:
        """Flicks UP on the 中/En language key to launch SettingsActivity directly."""
        if state is not None:
            x, y = self.key_center(layout_name, "lang", state)
            density = state.density
        else:
            density = 2.625
            top = self.ime_frame_top()
            cand_h = int(58 * density)
            deck_top = top + cand_h
            deck_bottom = deck_top + int(height_dp * density)
            pad_h = 4.0 * density
            pad_v = 4.0 * density
            kl, kt, kr, kb = LAYOUT_MAPS[layout_name]["lang"]
            x = int(round(pad_h + ((kl + kr) * 0.5) * (1080 - 2 * pad_h)))
            y = int(round(deck_top + pad_v + ((kt + kb) * 0.5) * (deck_bottom - deck_top - 2 * pad_v)))
        dy = -int(round(48.0 * density))
        self.shell("input", "swipe", str(x), str(y), str(x), str(y + dy), "110")
        if pause_s > 0:
            time.sleep(pause_s)

    def tap_ui_text(self, label: str, pause_s: float = 0.8) -> bool:
        """Finds a node with exact text=label via uiautomator dump and taps its center."""
        self.shell("uiautomator", "dump", "/sdcard/yaime_ui.xml", check=False)
        xml = self.shell("cat", "/sdcard/yaime_ui.xml", check=False)
        m = re.search(
            r'text="' + re.escape(label) + r'"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',
            xml,
        )
        if not m:
            return False
        x = (int(m.group(1)) + int(m.group(3))) // 2
        y = (int(m.group(2)) + int(m.group(4))) // 2
        self.tap(x, y, pause_s=pause_s)
        return True

    def open_height_preview(self) -> None:
        self.shell("am", "broadcast", "-a", f"{PKG}.debug.ACTION_OPEN_HEIGHT_PREVIEW", "-p", PKG)
        time.sleep(0.8)

    def open_theme_settings(
        self,
        preview_dark: Optional[bool] = None,
        preview_scene: Optional[int] = None,
    ) -> None:
        args = ["am", "broadcast", "-a", f"{PKG}.debug.ACTION_OPEN_THEME_SETTINGS", "-p", PKG]
        if preview_dark is not None:
            args += ["--ez", "preview_dark", "true" if preview_dark else "false"]
        if preview_scene is not None:
            args += ["--ei", "preview_scene", str(preview_scene)]
        self.shell(*args)
        time.sleep(0.8)

    def open_haptic_settings(self) -> None:
        self.shell("am", "broadcast", "-a", f"{PKG}.debug.ACTION_OPEN_HAPTIC_SETTINGS", "-p", PKG)
        time.sleep(0.8)

    def set_night_mode(self, dark: bool) -> None:
        self.shell("cmd", "uimode", "night", "yes" if dark else "no")
        time.sleep(0.6)

    def clear_text(self) -> HarnessState:
        st = self._broadcast_json(f"{PKG}.debug.ACTION_CLEAR")
        time.sleep(0.2)
        return st

    def set_text(self, text: str, cursor: Optional[int] = None, clear_secondary: bool = True) -> HarnessState:
        args = [
            "am", "broadcast",
            "-a", f"{PKG}.debug.ACTION_SET_TEXT",
            "-p", PKG,
            "--es", "text", text,
            "--ez", "clear_secondary", "true" if clear_secondary else "false",
        ]
        if cursor is not None:
            args += ["--ei", "cursor", str(cursor)]
        out = self.shell(*args)
        time.sleep(0.25)
        return self._parse_broadcast_state(out)

    def query_char_pos(self, offset: int) -> Tuple[int, int]:
        out = self.shell(
            "am", "broadcast",
            "-a", f"{PKG}.debug.ACTION_QUERY_CHAR_POS",
            "-p", PKG,
            "--ei", "offset", str(offset),
        )
        m = re.search(r'data="(\{.*\})"', out)
        if not m:
            raise RuntimeError(f"Could not parse char pos JSON from: {out!r}")
        data = json.loads(m.group(1))
        return int(data["x"]), int(data["y"])

    def tap_rect_center(self, rect: Optional[Tuple[int, int, int, int]], pause_s: float = 0.25) -> None:
        if rect is None:
            raise RuntimeError("Target rect is None (view not visible or not laid out)")
        cx = (rect[0] + rect[2]) // 2
        cy = (rect[1] + rect[3]) // 2
        self.tap(cx, cy, pause_s=pause_s)

    def query_state(self) -> HarnessState:
        return self._broadcast_json(f"{PKG}.debug.ACTION_QUERY_STATE")

    def set_pref(
        self,
        grid_style: Optional[str] = None,
        finals_hint: Optional[bool] = None,
        english_mode: Optional[str] = None,
        english_auto_cap: Optional[bool] = None,
        ui_label_language: Optional[str] = None,
        height_portrait_dp: Optional[int] = None,
        haptic_enabled: Optional[bool] = None,
        haptic_strength: Optional[str] = None,
        haptic_theme: Optional[str] = None,
        haptic_classic_duration: Optional[str] = None,
        reset_emoji_freq: Optional[bool] = None,
        theme_id: Optional[str] = None,
        theme_appearance_mode: Optional[str] = None,
        clipboard_ttl_days: Optional[int] = None,
        reset_clipboard: Optional[bool] = None,
        seed_clipboard_active: Optional[str] = None,
        seed_clipboard_pinned: Optional[str] = None,
        seed_clipboard_age_days: Optional[int] = None,
    ) -> HarnessState:
        args = ["am", "broadcast", "-a", f"{PKG}.debug.ACTION_SET_PREF", "-p", PKG]
        if grid_style is not None:
            args += ["--es", "grid_style", grid_style]
        if finals_hint is not None:
            args += ["--ez", "finals_hint", "true" if finals_hint else "false"]
        if english_mode is not None:
            args += ["--es", "english_mode", english_mode]
        if english_auto_cap is not None:
            args += ["--ez", "english_auto_cap", "true" if english_auto_cap else "false"]
        if ui_label_language is not None:
            args += ["--es", "ui_label_language", ui_label_language]
        if height_portrait_dp is not None:
            args += ["--ei", "height_portrait_dp", str(height_portrait_dp)]
        if haptic_enabled is not None:
            args += ["--ez", "haptic_enabled", "true" if haptic_enabled else "false"]
        if haptic_strength is not None:
            args += ["--es", "haptic_strength", haptic_strength]
        if haptic_theme is not None:
            args += ["--es", "haptic_theme", haptic_theme]
        if haptic_classic_duration is not None:
            args += ["--es", "haptic_classic_duration", haptic_classic_duration]
        if reset_emoji_freq is not None:
            args += ["--ez", "reset_emoji_freq", "true" if reset_emoji_freq else "false"]
        if theme_id is not None:
            args += ["--es", "theme_id", theme_id]
        if theme_appearance_mode is not None:
            args += ["--es", "theme_appearance_mode", theme_appearance_mode]
        if clipboard_ttl_days is not None:
            args += ["--ei", "clipboard_ttl_days", str(clipboard_ttl_days)]
        if reset_clipboard is not None:
            args += ["--ez", "reset_clipboard", "true" if reset_clipboard else "false"]
        if seed_clipboard_age_days is not None:
            args += ["--ei", "seed_clipboard_age_days", str(seed_clipboard_age_days)]
        if seed_clipboard_active is not None:
            args += ["--es", "seed_clipboard_active", seed_clipboard_active]
        if seed_clipboard_pinned is not None:
            args += ["--es", "seed_clipboard_pinned", seed_clipboard_pinned]
        out = self.shell(*args)
        time.sleep(0.35)
        return self._parse_broadcast_state(out)

    def set_clipboard(self, text: str, sensitive: bool = False, pause_s: float = 0.35) -> HarnessState:
        args = [
            "am", "broadcast",
            "-a", f"{PKG}.debug.ACTION_SET_CLIPBOARD",
            "-p", PKG,
            "--es", "text", text,
            "--ez", "sensitive", "true" if sensitive else "false",
        ]
        self.shell(*args)
        if pause_s > 0:
            time.sleep(pause_s)
        return self.query_state()

    def _broadcast_json(self, action: str) -> HarnessState:
        out = self.shell("am", "broadcast", "-a", action, "-p", PKG)
        return self._parse_broadcast_state(out)

    def _parse_broadcast_state(self, stdout: str) -> HarnessState:
        m = re.search(r'data="(\{.*\})"', stdout)
        if not m:
            raise RuntimeError(f"Could not parse harness broadcast JSON from: {stdout!r}")
        raw = m.group(1)
        # am broadcast doesn't double-escape quotes inside JSON on API 35, parse directly
        return HarnessState.from_json(json.loads(raw))

    # --- Geometry & Touch Primitives ---

    def keyboard_deck_bounds(self, state: Optional[HarnessState] = None, resize_bar_visible: bool = False) -> Tuple[int, int, int, int]:
        """
        Returns (left, top, right, bottom) of KeyboardView in screen pixels.
        Uses exact WindowInsets imeInsetPx so it works regardless of nav-bar style.
        """
        s = state or self.query_state()
        ime_top = s.screen_h - s.ime_inset_px
        cand_h = int(58 * s.density)
        deck_h = int(s.height_portrait_dp * s.density)
        if resize_bar_visible:
            # When resize bar is shown above candidate bar, deck stays at the bottom above nav bar
            deck_bottom = s.screen_h - s.nav_bar_inset_px
            deck_top = deck_bottom - deck_h
        else:
            deck_top = ime_top + cand_h
            deck_bottom = deck_top + deck_h
        return (0, deck_top, s.screen_w, deck_bottom)

    def candidate_bar_bounds(self, state: Optional[HarnessState] = None) -> Tuple[int, int, int, int]:
        s = state or self.query_state()
        ime_top = s.screen_h - s.ime_inset_px
        cand_h = int(58 * s.density)
        return (0, ime_top, s.screen_w, ime_top + cand_h)

    def key_center(
        self,
        layout_name: str,
        key_name: str,
        state: Optional[HarnessState] = None,
        resize_bar_visible: bool = False,
    ) -> Tuple[int, int]:
        s = state or self.query_state()
        l_px, t_px, r_px, b_px = self.keyboard_deck_bounds(s, resize_bar_visible=resize_bar_visible)
        pad_h = 4.0 * s.density
        pad_v = 4.0 * s.density
        avail_w = (r_px - l_px) - 2 * pad_h
        avail_h = (b_px - t_px) - 2 * pad_v
        kl, kt, kr, kb = LAYOUT_MAPS[layout_name][key_name]
        cx = l_px + pad_h + ((kl + kr) * 0.5) * avail_w
        cy = t_px + pad_v + ((kt + kb) * 0.5) * avail_h
        return int(round(cx)), int(round(cy))

    def tap(self, x: int, y: int, pause_s: float = 0.14) -> None:
        self.shell("input", "tap", str(x), str(y))
        if pause_s > 0:
            time.sleep(pause_s)

    def tap_key(self, layout_name: str, key_name: str, state: Optional[HarnessState] = None, pause_s: float = 0.16) -> None:
        x, y = self.key_center(layout_name, key_name, state)
        self.tap(x, y, pause_s=pause_s)

    def tap_keys(self, layout_name: str, key_names: List[str], state: Optional[HarnessState] = None, pause_s: float = 0.16) -> None:
        s = state or self.query_state()
        for k in key_names:
            self.tap_key(layout_name, k, state=s, pause_s=pause_s)

    def flick_key(
        self,
        layout_name: str,
        key_name: str,
        direction: str,
        distance_dp: float = 48.0,
        duration_ms: int = 110,
        state: Optional[HarnessState] = None,
    ) -> None:
        s = state or self.query_state()
        x, y = self.key_center(layout_name, key_name, s)
        dy = int(round(distance_dp * s.density)) * (-1 if direction == "up" else 1)
        self.shell("input", "swipe", str(x), str(y), str(x), str(y + dy), str(duration_ms))
        time.sleep(0.22)

    def long_press_slide_key(
        self,
        layout_name: str,
        key_name: str,
        slide_dx_dp: float,
        hold_ms: int = 420,
        on_popup_open: Optional[Callable[[], None]] = None,
        on_popup_slide: Optional[Callable[[], None]] = None,
        state: Optional[HarnessState] = None,
        resize_bar_visible: bool = False,
        slide_dy_dp: float = -4.0,
    ) -> None:
        """
        Uses Android API 30+ `input motionevent DOWN|MOVE|UP` so screenshots can be captured
        while the long-press popup is actively open and during 2D finger sliding.
        """
        s = state or self.query_state()
        x1, y1 = self.key_center(layout_name, key_name, s, resize_bar_visible=resize_bar_visible)
        x2 = int(round(x1 + slide_dx_dp * s.density))
        y2 = int(round(y1 + slide_dy_dp * s.density))

        self.shell("input", "motionevent", "DOWN", str(x1), str(y1))
        time.sleep(hold_ms / 1000.0)
        if on_popup_open:
            on_popup_open()

        # Smooth intermediate steps so gesture detector tracks slide naturally
        steps = 4
        for step in range(1, steps + 1):
            ix = int(round(x1 + (x2 - x1) * (step / steps)))
            iy = int(round(y1 + (y2 - y1) * (step / steps)))
            self.shell("input", "motionevent", "MOVE", str(ix), str(iy))
            time.sleep(0.05)

        if on_popup_slide:
            on_popup_slide()

        self.shell("input", "motionevent", "UP", str(x2), str(y2))
        time.sleep(0.22)

    def long_press_key(
        self,
        layout_name: str,
        key_name: str,
        hold_ms: int = 420,
        on_hold: Optional[Callable[[], None]] = None,
        state: Optional[HarnessState] = None,
    ) -> None:
        """Holds a key in place for hold_ms (for direct long-press actions like Shift/Space)."""
        s = state or self.query_state()
        x, y = self.key_center(layout_name, key_name, s)
        self.shell("input", "motionevent", "DOWN", str(x), str(y))
        time.sleep(hold_ms / 1000.0)
        if on_hold:
            on_hold()
        self.shell("input", "motionevent", "UP", str(x), str(y))
        time.sleep(0.25)

    def long_press_point(
        self,
        x: int,
        y: int,
        hold_ms: int = 650,
        pause_after_up_s: float = 0.35,
    ) -> None:
        self.shell("input", "motionevent", "DOWN", str(x), str(y))
        time.sleep(hold_ms / 1000.0)
        self.shell("input", "motionevent", "UP", str(x), str(y))
        if pause_after_up_s > 0:
            time.sleep(pause_after_up_s)

    def drag(
        self,
        x1: int,
        y1: int,
        x2: int,
        y2: int,
        steps: int = 6,
        hold_before_move_ms: int = 60,
        on_after_hold: Optional[Callable[[], None]] = None,
        on_mid_drag: Optional[Callable[[], None]] = None,
        on_before_up: Optional[Callable[[], None]] = None,
        pause_after_up_s: float = 0.35,
    ) -> None:
        self.shell("input", "motionevent", "DOWN", str(x1), str(y1))
        if hold_before_move_ms > 0:
            time.sleep(hold_before_move_ms / 1000.0)
        if on_after_hold:
            on_after_hold()
        mid_step = max(1, steps // 2)
        for step in range(1, steps + 1):
            ix = int(round(x1 + (x2 - x1) * (step / steps)))
            iy = int(round(y1 + (y2 - y1) * (step / steps)))
            self.shell("input", "motionevent", "MOVE", str(ix), str(iy))
            time.sleep(0.05)
            if step == mid_step and on_mid_drag:
                on_mid_drag()
        if on_before_up:
            on_before_up()
        self.shell("input", "motionevent", "UP", str(x2), str(y2))
        if pause_after_up_s > 0:
            time.sleep(pause_after_up_s)

    # --- Visual Checkpoints & Diagnostics ---

    def checkpoint(self, name: str) -> Path:
        self._shot_counter += 1
        safe = re.sub(r"[^a-zA-Z0-9_-]+", "_", name).strip("_")
        filename = f"{self._shot_counter:02d}_{safe}.png"
        out_path = self.out_dir / filename
        cmd = [ADB_BIN, "-s", self.serial, "exec-out", "screencap", "-p"]
        res = subprocess.run(cmd, capture_output=True, check=True, timeout=30)
        out_path.write_bytes(res.stdout)
        self.current_scenario_shots.append(filename)
        return out_path

    def collect_diagnostics(self) -> Tuple[Path, List[str]]:
        log_path = self.out_dir / "logcat.txt"
        log_out = self.adb(
            "logcat", "-d", "-v", "time",
            "YaIME-RimeJNI:V", "YaIME-RimeEngine:V", "YAIME_HARNESS:V",
            "AndroidRuntime:E", "DEBUG:F", "*:S",
            check=False,
        ).stdout
        ime_dump = self.shell("dumpsys", "input_method", check=False)
        log_path.write_text(log_out + "\n\n=== DUMPSYS INPUT_METHOD ===\n" + ime_dump, encoding="utf-8")

        crash_markers = []
        for pattern in ("FATAL EXCEPTION", "SIGSEGV", "SIGABRT", "ANR in info.genzj.yaime", "RIME initialization error"):
            if pattern in log_out:
                crash_markers.append(pattern)
        return log_path, crash_markers

    def write_report(self, results: List[ScenarioResult], crash_markers: List[str]) -> Path:
        report_path = self.out_dir / "report.md"
        passed_count = sum(1 for r in results if r.passed)
        lines = [
            f"# YaIME AVD E2E Report ({self.out_dir.name})",
            "",
            f"- **Serial**: `{self.serial}`",
            f"- **Passed**: `{passed_count}/{len(results)}`",
            f"- **Crash Markers**: `{', '.join(crash_markers) if crash_markers else 'None'}`",
            f"- **IME Surface Offset Warnings**: `{len(self.ime_offset_warnings)}`",
            "",
            "## Scenarios",
            "",
            "| Scenario | Status | Time | Checkpoints | Details |",
            "|---|---|---|---|---|",
        ]
        for r in results:
            status = "PASS" if r.passed else "FAIL"
            shots = ", ".join(f"`{s}`" for s in r.screenshots) if r.screenshots else "-"
            detail = (r.error or "OK").replace("\n", " ")
            lines.append(f"| `{r.name}` | **{status}** | {r.duration_s:.1f}s | {shots} | {detail} |")
        report_path.write_text("\n".join(lines) + "\n", encoding="utf-8")
        return report_path
