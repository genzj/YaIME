"""Debug ImeTestHarnessActivity broadcast RPC client and SurfaceFlinger offset verifier."""
from __future__ import annotations

import json
import re
import time
from typing import Optional, Tuple

from yaime_e2e.driver.adb import AdbClient
from yaime_e2e.driver.models import (
    HARNESS_COMPONENT,
    PKG,
    SETTINGS_COMPONENT,
    HarnessState,
)


class HarnessClient:
    """Communicates with YaIME's debug-only ImeTestHarnessActivity over `am broadcast`."""

    def __init__(self, adb: AdbClient):
        self._adb = adb
        self._verified_surface_epoch: int = -1

    def open_harness(
        self,
        mode: str = "text",
        clear: bool = True,
        wait_ime_s: float = 12.0,
        auto_recover_offset: bool = True,
        verify_surface: Optional[bool] = None,
    ) -> HarnessState:
        args = [
            "am", "start",
            "-W",
            "--activity-clear-top",
            "-n", HARNESS_COMPONENT,
            "--es", "mode", mode,
            "--ez", "clear", "true" if clear else "false",
        ]
        self._adb.shell(*args)
        time.sleep(0.5)
        self._adb.shell("am", "broadcast", "-a", f"{PKG}.debug.ACTION_SHOW_IME", "-p", PKG)
        deadline = time.time() + wait_ime_s
        last_state: Optional[HarnessState] = None
        last_error: Optional[Exception] = None
        need_show_ime = False
        should_verify = (
            verify_surface
            if verify_surface is not None
            else (self._verified_surface_epoch != self._adb.surface_epoch)
        )
        while time.time() < deadline:
            try:
                last_state = self.query_state()
            except RuntimeError as exc:
                last_error = exc
                need_show_ime = True
                time.sleep(0.35)
                continue
            if last_state.ime_visible and last_state.ime_inset_px > 200:
                if should_verify:
                    return self.verify_or_recover_ime_surface(last_state, auto_recover=auto_recover_offset)
                return last_state
            if need_show_ime:
                self._adb.shell("am", "broadcast", "-a", f"{PKG}.debug.ACTION_SHOW_IME", "-p", PKG, check=False)
                need_show_ime = False
            time.sleep(0.35)
        if last_state is None:
            if last_error is not None:
                raise RuntimeError(f"Failed to query harness state before timeout: {last_error}") from last_error
            raise RuntimeError("Failed to query harness state")
        return last_state

    def wait_for_rime_ready(self, timeout_s: float = 60.0) -> None:
        """Waits until RimeEngine logs 'RIME initialized' (handles first-time dictionary deployment)."""
        deadline = time.time() + timeout_s
        while time.time() < deadline:
            logs = self._adb.read_logcat("YaIME-RimeEngine:I", "YaIME-RimeJNI:I")
            if "RIME initialized" in logs:
                time.sleep(0.3)
                return
            time.sleep(0.5)
        raise TimeoutError(f"Timed out waiting {timeout_s}s for RIME initialization")

    def ime_surface_offset_px(self, state: Optional[HarnessState] = None) -> Optional[float]:
        """Returns (sf_ty - (screen_h - ime_inset_px)), or None if layer transform is unavailable."""
        s = state or self.query_state()
        sf_ty = self._adb.ime_surface_top()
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
            self._verified_surface_epoch = self._adb.surface_epoch
            return state

        time.sleep(0.25)
        state = self.query_state()
        sf_ty = self._adb.ime_surface_top()
        if sf_ty is None:
            self._verified_surface_epoch = self._adb.surface_epoch
            return state
        expected_top = state.screen_h - state.ime_inset_px
        offset = sf_ty - expected_top
        if abs(offset) <= tolerance_px:
            self._verified_surface_epoch = self._adb.surface_epoch
            return state

        msg = (
            f"Stuck InputMethod surface offset detected: expectedTop={expected_top} "
            f"sf_ty={sf_ty:.1f} offset={offset:+.1f}px navBarInsetPx={state.nav_bar_inset_px}"
        )
        print(f"    [WARN] {msg}")
        self._adb.ime_offset_warnings.append(msg)

        if not auto_recover:
            return state

        if self._adb.ime_input_shown():
            self._adb.shell("input", "keyevent", "KEYCODE_BACK", check=False)
            time.sleep(0.35)
        self._adb.shell("am", "broadcast", "-a", f"{PKG}.debug.ACTION_SHOW_IME", "-p", PKG, check=False)
        deadline = time.time() + 6.0
        while time.time() < deadline:
            time.sleep(0.3)
            state = self.query_state()
            if state.ime_visible and state.ime_inset_px > 200:
                new_offset = self.ime_surface_offset_px(state)
                if new_offset is not None and abs(new_offset) <= tolerance_px:
                    print(f"    [INFO] Recovered InputMethod surface offset (offset={new_offset:+.1f}px)")
                    self._verified_surface_epoch = self._adb.surface_epoch
                    return state
        return state

    def open_settings(self) -> None:
        self._adb.shell("am", "start", "-n", SETTINGS_COMPONENT)
        time.sleep(0.7)

    def open_settings_from_launcher(self, clear_task: bool = False) -> None:
        # 0x10200000 = NEW_TASK | RESET_TASK_IF_NEEDED; 0x10208000 adds CLEAR_TASK
        flags = "0x10208000" if clear_task else "0x10200000"
        self._adb.shell(
            "am", "start",
            "-a", "android.intent.action.MAIN",
            "-c", "android.intent.category.LAUNCHER",
            "-n", SETTINGS_COMPONENT,
            "-f", flags,
        )
        time.sleep(0.8)

    def open_height_preview(self) -> None:
        self._adb.shell("am", "broadcast", "-a", f"{PKG}.debug.ACTION_OPEN_HEIGHT_PREVIEW", "-p", PKG)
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
        self._adb.shell(*args)
        time.sleep(0.8)

    def open_haptic_settings(self) -> None:
        self._adb.shell("am", "broadcast", "-a", f"{PKG}.debug.ACTION_OPEN_HAPTIC_SETTINGS", "-p", PKG)
        time.sleep(0.8)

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
        out = self._adb.shell(*args)
        time.sleep(0.25)
        return self._parse_broadcast_state(out)

    def query_char_pos(self, offset: int) -> Tuple[int, int]:
        out = self._adb.shell(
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

    def query_state(self) -> HarnessState:
        return self._broadcast_json(f"{PKG}.debug.ACTION_QUERY_STATE")

    def set_pref(
        self,
        chinese_mode: Optional[str] = None,
        setup_wizard_completed: Optional[bool] = None,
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
        clear_all_prefs: Optional[bool] = None,
    ) -> HarnessState:
        args = ["am", "broadcast", "-a", f"{PKG}.debug.ACTION_SET_PREF", "-p", PKG]
        if clear_all_prefs is not None:
            args += ["--ez", "clear_all_prefs", "true" if clear_all_prefs else "false"]
        if chinese_mode is not None:
            args += ["--es", "chinese_mode", chinese_mode]
        if setup_wizard_completed is not None:
            args += ["--ez", "setup_wizard_completed", "true" if setup_wizard_completed else "false"]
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
        out = self._adb.shell(*args)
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
        self._adb.shell(*args)
        if pause_s > 0:
            time.sleep(pause_s)
        return self.query_state()

    def _broadcast_json(self, action: str) -> HarnessState:
        out = self._adb.shell("am", "broadcast", "-a", action, "-p", PKG)
        return self._parse_broadcast_state(out)

    @staticmethod
    def _parse_broadcast_state(stdout: str) -> HarnessState:
        m = re.search(r'data="(\{.*\})"', stdout)
        if not m:
            raise RuntimeError(f"Could not parse harness broadcast JSON from: {stdout!r}")
        raw = m.group(1)
        return HarnessState.from_json(json.loads(raw))
