"""Guaranteed baseline setup and teardown for isolated E2E test scenarios."""
from __future__ import annotations

import time
from typing import Any, Dict, Optional, Tuple

from yaime_e2e.driver.client import AvdImeDriver
from yaime_e2e.driver.models import HarnessState

# TODO(backlog): Rename existing Luanxu-17-specific E2E test suites/cases once multi-layout
# Chinese E2E coverage expands; keep LUANXU_17 here so all 39 legacy scenarios stay deterministic.
BASELINE_PREFS: Dict[str, Any] = {
    "chinese_mode": "LUANXU_17",
    "setup_wizard_completed": True,
    "grid_style": "UNIFORM_6COL",
    "finals_hint": True,
    "english_mode": "QWERTY_26",
    "english_auto_cap": True,
    "ui_label_language": "FOLLOW_INPUT_LAYOUT",
    "height_portrait_dp": 268,
    "theme_id": "default",
    "theme_appearance_mode": "FOLLOW_SYSTEM",
    "haptic_enabled": True,
    "haptic_strength": "MEDIUM",
    "haptic_theme": "CRISP",
    "haptic_classic_duration": "MEDIUM",
    "clipboard_ttl_days": 7,
}


class ImeSession:
    """
    Manages deterministic preconditions and guaranteed teardown for a single E2E test.

    Tracks emulator-global mutations (night mode, display rotation, temporary English mode,
    non-baseline preferences) and restores clean defaults in cleanup(), even if a test fails.
    """

    def __init__(self, driver: AvdImeDriver):
        self.driver = driver
        self._night_mode_dirty = False
        self._rotation_dirty = False
        self._prefs_dirty = False
        self._english_layout_active: Optional[str] = None

    def start(
        self,
        mode: str = "text",
        clear: bool = True,
        night_mode: bool = False,
        open_harness: bool = True,
        **pref_overrides: Any,
    ) -> Tuple[AvdImeDriver, Optional[HarnessState]]:
        """Apply baseline preferences (+ overrides), set night mode, and optionally open harness."""
        self.set_night_mode(night_mode)
        prefs = dict(BASELINE_PREFS)
        prefs.update(pref_overrides)
        self.driver.set_pref(**prefs)
        if pref_overrides:
            self._prefs_dirty = True
        state = self.driver.open_harness(mode=mode, clear=clear) if open_harness else None
        return self.driver, state

    def set_pref(self, **kwargs: Any) -> HarnessState:
        self._prefs_dirty = True
        return self.driver.set_pref(**kwargs)

    def set_night_mode(self, dark: bool) -> None:
        self.driver.set_night_mode(dark)
        self._night_mode_dirty = dark

    def set_landscape(self, pause_s: float = 1.2) -> None:
        self._rotation_dirty = True
        self.driver.press_back(pause_s=0.4)
        self.driver.set_rotation(1, auto_rotate=False, pause_s=pause_s)

    def restore_portrait(self, pause_s: float = 1.5) -> None:
        self.driver.press_back(pause_s=0.4)
        self.driver.set_rotation(0, auto_rotate=False, pause_s=pause_s)
        self._rotation_dirty = False

    def switch_to_english(
        self,
        state: HarnessState,
        from_layout: str = "luanxu17_uniform",
        english_layout: str = "en_qwerty26",
        pause_s: float = 0.35,
    ) -> None:
        self.driver.tap_key(from_layout, "lang", state=state, pause_s=pause_s)
        self._english_layout_active = english_layout

    def switch_to_chinese(
        self,
        state: HarnessState,
        from_layout: Optional[str] = None,
        pause_s: float = 0.3,
    ) -> None:
        layout = from_layout or self._english_layout_active or "en_qwerty26"
        self.driver.tap_key(layout, "lang", state=state, pause_s=pause_s)
        self._english_layout_active = None

    def mark_english_active(self, english_layout: Optional[str]) -> None:
        self._english_layout_active = english_layout

    def cleanup(self) -> None:
        """Best-effort restoration of emulator state after a test finishes or fails."""
        if self._rotation_dirty:
            try:
                self.restore_portrait(pause_s=1.5)
            except Exception:
                pass

        if self._night_mode_dirty:
            try:
                self.driver.set_night_mode(False)
                self._night_mode_dirty = False
            except Exception:
                pass

        prefs_were_reset = False
        if self._prefs_dirty:
            try:
                self.driver.set_pref(**BASELINE_PREFS)
                self._prefs_dirty = False
                prefs_were_reset = True
            except Exception:
                pass

        if self._english_layout_active is not None:
            # If BASELINE_PREFS was just restored, english_mode is now QWERTY_26 regardless of prior T9 state.
            layout = "en_qwerty26" if prefs_were_reset else self._english_layout_active
            self._english_layout_active = None
            try:
                state = self.driver.open_harness(mode="text", clear=True)
                time.sleep(0.15)
                self.driver.tap_key(layout, "lang", state=state, pause_s=0.25)
            except Exception:
                pass
