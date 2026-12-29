"""Unified AvdImeDriver facade composing ADB, Harness RPC, Gestures, UI XML, and Artifacts."""
from __future__ import annotations

from pathlib import Path
from typing import Callable, List, Optional, Sequence, Tuple

from yaime_e2e.driver.adb import AdbClient
from yaime_e2e.driver.artifacts import ArtifactRecorder
from yaime_e2e.driver.gestures import GestureController
from yaime_e2e.driver.harness import HarnessClient
from yaime_e2e.driver.models import HarnessState, ScenarioResult
from yaime_e2e.driver.ui_xml import UiHierarchy


class AvdImeDriver:
    """High-level facade for driving YaIME on an Android Virtual Device."""

    def __init__(self, serial: str = "emulator-5554", out_dir: Optional[Path] = None):
        self.adb_client = AdbClient(serial=serial)
        self.harness = HarnessClient(self.adb_client)
        self.gestures = GestureController(self.adb_client, self.harness)
        self.ui = UiHierarchy(self.adb_client)
        self.artifacts = ArtifactRecorder(self.adb_client, out_dir=out_dir)

    @property
    def serial(self) -> str:
        return self.adb_client.serial

    @property
    def out_dir(self) -> Path:
        return self.artifacts.out_dir

    @property
    def current_scenario_shots(self) -> List[str]:
        return self.artifacts.current_scenario_shots

    @current_scenario_shots.setter
    def current_scenario_shots(self, value: List[str]) -> None:
        self.artifacts.current_scenario_shots = value

    @property
    def ime_offset_warnings(self) -> List[str]:
        return self.adb_client.ime_offset_warnings

    # --- Low-level ADB ---

    def adb(self, *args: str, check: bool = True, timeout: int = 60):
        return self.adb_client.adb(*args, check=check, timeout=timeout)

    def shell(self, *args: str, check: bool = True, timeout: int = 60) -> str:
        return self.adb_client.shell(*args, check=check, timeout=timeout)

    # --- Lifecycle & System ---

    def install_and_activate_yaime(self, apk_path: Optional[Path] = None) -> None:
        self.adb_client.install_and_activate_yaime(apk_path=apk_path)

    def open_harness(
        self,
        mode: str = "text",
        clear: bool = True,
        wait_ime_s: float = 12.0,
        auto_recover_offset: bool = True,
        verify_surface: Optional[bool] = None,
    ) -> HarnessState:
        return self.harness.open_harness(
            mode=mode,
            clear=clear,
            wait_ime_s=wait_ime_s,
            auto_recover_offset=auto_recover_offset,
            verify_surface=verify_surface,
        )

    def wait_for_rime_ready(self, timeout_s: float = 60.0) -> None:
        self.harness.wait_for_rime_ready(timeout_s=timeout_s)

    def open_settings(self) -> None:
        self.harness.open_settings()

    def open_settings_from_launcher(self, clear_task: bool = False) -> None:
        self.harness.open_settings_from_launcher(clear_task=clear_task)

    def open_height_preview(self) -> None:
        self.harness.open_height_preview()

    def open_theme_settings(
        self,
        preview_dark: Optional[bool] = None,
        preview_scene: Optional[int] = None,
    ) -> None:
        self.harness.open_theme_settings(preview_dark=preview_dark, preview_scene=preview_scene)

    def open_haptic_settings(self) -> None:
        self.harness.open_haptic_settings()

    def press_back(self, pause_s: float = 0.75) -> None:
        self.adb_client.press_back(pause_s=pause_s)

    def press_home(self, pause_s: float = 0.5) -> None:
        self.adb_client.press_home(pause_s=pause_s)

    def set_night_mode(self, dark: bool, force: bool = False) -> None:
        self.adb_client.set_night_mode(dark, force=force)

    def set_rotation(self, rotation: int, auto_rotate: bool = False, pause_s: float = 1.2) -> None:
        self.adb_client.set_rotation(rotation, auto_rotate=auto_rotate, pause_s=pause_s)

    def top_resumed_activity(self) -> str:
        return self.adb_client.top_resumed_activity()

    def task_activity_count(self, affinity_substr: str) -> int:
        return self.adb_client.task_activity_count(affinity_substr)

    def ime_input_shown(self) -> bool:
        return self.adb_client.ime_input_shown()

    def ime_surface_top(self) -> Optional[float]:
        return self.adb_client.ime_surface_top()

    def ime_surface_offset_px(self, state: Optional[HarnessState] = None) -> Optional[float]:
        return self.harness.ime_surface_offset_px(state=state)

    def verify_or_recover_ime_surface(
        self,
        state: HarnessState,
        auto_recover: bool = True,
        tolerance_px: float = 4.0,
    ) -> HarnessState:
        return self.harness.verify_or_recover_ime_surface(
            state,
            auto_recover=auto_recover,
            tolerance_px=tolerance_px,
        )

    def ime_frame_top(self, fallback_top: int = 1419) -> int:
        return self.adb_client.ime_frame_top(fallback_top=fallback_top)

    # --- Harness RPC ---

    def clear_text(self) -> HarnessState:
        return self.harness.clear_text()

    def set_text(self, text: str, cursor: Optional[int] = None, clear_secondary: bool = True) -> HarnessState:
        return self.harness.set_text(text, cursor=cursor, clear_secondary=clear_secondary)

    def query_char_pos(self, offset: int) -> Tuple[int, int]:
        return self.harness.query_char_pos(offset)

    def query_state(self) -> HarnessState:
        return self.harness.query_state()

    def set_pref(self, **kwargs) -> HarnessState:
        return self.harness.set_pref(**kwargs)

    def set_clipboard(self, text: str, sensitive: bool = False, pause_s: float = 0.35) -> HarnessState:
        return self.harness.set_clipboard(text, sensitive=sensitive, pause_s=pause_s)

    # --- UI Hierarchy ---

    def tap_ui_text(self, label: str, pause_s: float = 0.8) -> bool:
        return self.ui.tap_text(label, pause_s=pause_s)

    # --- Geometry & Gestures ---

    def keyboard_deck_bounds(
        self,
        state: Optional[HarnessState] = None,
        resize_bar_visible: bool = False,
    ) -> Tuple[int, int, int, int]:
        return self.gestures.keyboard_deck_bounds(state=state, resize_bar_visible=resize_bar_visible)

    def candidate_bar_bounds(self, state: Optional[HarnessState] = None) -> Tuple[int, int, int, int]:
        return self.gestures.candidate_bar_bounds(state=state)

    def key_center(
        self,
        layout_name: str,
        key_name: str,
        state: Optional[HarnessState] = None,
        resize_bar_visible: bool = False,
    ) -> Tuple[int, int]:
        return self.gestures.key_center(layout_name, key_name, state=state, resize_bar_visible=resize_bar_visible)

    def tap(self, x: int, y: int, pause_s: float = 0.14) -> None:
        self.gestures.tap(x, y, pause_s=pause_s)

    def tap_rect_center(self, rect: Optional[Tuple[int, int, int, int]], pause_s: float = 0.25) -> None:
        self.gestures.tap_rect_center(rect, pause_s=pause_s)

    def tap_key(
        self,
        layout_name: str,
        key_name: str,
        state: Optional[HarnessState] = None,
        pause_s: float = 0.16,
    ) -> None:
        self.gestures.tap_key(layout_name, key_name, state=state, pause_s=pause_s)

    def tap_keys(
        self,
        layout_name: str,
        key_names: List[str],
        state: Optional[HarnessState] = None,
        pause_s: float = 0.16,
    ) -> None:
        self.gestures.tap_keys(layout_name, key_names, state=state, pause_s=pause_s)

    def flick_key(
        self,
        layout_name: str,
        key_name: str,
        direction: str,
        distance_dp: float = 48.0,
        duration_ms: int = 110,
        state: Optional[HarnessState] = None,
    ) -> None:
        self.gestures.flick_key(
            layout_name,
            key_name,
            direction,
            distance_dp=distance_dp,
            duration_ms=duration_ms,
            state=state,
        )

    def flick_lang_to_settings(
        self,
        layout_name: str = "luanxu17_uniform",
        state: Optional[HarnessState] = None,
        height_dp: int = 268,
        pause_s: float = 0.9,
    ) -> None:
        self.gestures.flick_lang_to_settings(
            layout_name=layout_name,
            state=state,
            height_dp=height_dp,
            pause_s=pause_s,
        )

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
        self.gestures.long_press_slide_key(
            layout_name,
            key_name,
            slide_dx_dp,
            hold_ms=hold_ms,
            on_popup_open=on_popup_open,
            on_popup_slide=on_popup_slide,
            state=state,
            resize_bar_visible=resize_bar_visible,
            slide_dy_dp=slide_dy_dp,
        )

    def long_press_key(
        self,
        layout_name: str,
        key_name: str,
        hold_ms: int = 420,
        on_hold: Optional[Callable[[], None]] = None,
        state: Optional[HarnessState] = None,
    ) -> None:
        self.gestures.long_press_key(
            layout_name,
            key_name,
            hold_ms=hold_ms,
            on_hold=on_hold,
            state=state,
        )

    def long_press_point(
        self,
        x: int,
        y: int,
        hold_ms: int = 650,
        pause_after_up_s: float = 0.35,
    ) -> None:
        self.gestures.long_press_point(x, y, hold_ms=hold_ms, pause_after_up_s=pause_after_up_s)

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
        self.gestures.drag(
            x1,
            y1,
            x2,
            y2,
            steps=steps,
            hold_before_move_ms=hold_before_move_ms,
            on_after_hold=on_after_hold,
            on_mid_drag=on_mid_drag,
            on_before_up=on_before_up,
            pause_after_up_s=pause_after_up_s,
        )

    # --- Visual Checkpoints & Diagnostics ---

    def checkpoint(self, name: str) -> Path:
        return self.artifacts.checkpoint(name)

    def collect_diagnostics(self) -> Tuple[Path, List[str]]:
        return self.artifacts.collect_diagnostics()

    def write_report(
        self,
        results: Sequence[ScenarioResult],
        crash_markers: Sequence[str],
    ) -> Path:
        return self.artifacts.write_report(results, crash_markers)
