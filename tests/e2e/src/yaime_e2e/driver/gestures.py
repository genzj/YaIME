"""Keyboard screen-coordinate geometry and touch/flick/long-press/drag injection."""
from __future__ import annotations

import time
from typing import Callable, List, Optional, Tuple

from yaime_e2e.driver.adb import AdbClient
from yaime_e2e.driver.harness import HarnessClient
from yaime_e2e.driver.layouts import LAYOUT_MAPS
from yaime_e2e.driver.models import HarnessState


class GestureController:
    """Computes live keyboard bounds and injects touch gestures via Android `input`."""

    def __init__(self, adb: AdbClient, harness: HarnessClient):
        self._adb = adb
        self._harness = harness

    def keyboard_deck_bounds(
        self,
        state: Optional[HarnessState] = None,
        resize_bar_visible: bool = False,
    ) -> Tuple[int, int, int, int]:
        """Returns (left, top, right, bottom) of KeyboardView in screen pixels."""
        s = state or self._harness.query_state()
        ime_top = s.screen_h - s.ime_inset_px
        cand_h = int(58 * s.density)
        deck_h = int(s.height_portrait_dp * s.density)
        if resize_bar_visible:
            deck_bottom = s.screen_h - s.nav_bar_inset_px
            deck_top = deck_bottom - deck_h
        else:
            deck_top = ime_top + cand_h
            deck_bottom = deck_top + deck_h
        return (0, deck_top, s.screen_w, deck_bottom)

    def candidate_bar_bounds(self, state: Optional[HarnessState] = None) -> Tuple[int, int, int, int]:
        s = state or self._harness.query_state()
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
        s = state or self._harness.query_state()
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
        self._adb.shell("input", "tap", str(x), str(y))
        if pause_s > 0:
            time.sleep(pause_s)

    def tap_rect_center(self, rect: Optional[Tuple[int, int, int, int]], pause_s: float = 0.25) -> None:
        if rect is None:
            raise RuntimeError("Target rect is None (view not visible or not laid out)")
        cx = (rect[0] + rect[2]) // 2
        cy = (rect[1] + rect[3]) // 2
        self.tap(cx, cy, pause_s=pause_s)

    def tap_key(
        self,
        layout_name: str,
        key_name: str,
        state: Optional[HarnessState] = None,
        pause_s: float = 0.16,
    ) -> None:
        x, y = self.key_center(layout_name, key_name, state)
        self.tap(x, y, pause_s=pause_s)

    def tap_keys(
        self,
        layout_name: str,
        key_names: List[str],
        state: Optional[HarnessState] = None,
        pause_s: float = 0.16,
    ) -> None:
        s = state or self._harness.query_state()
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
        s = state or self._harness.query_state()
        x, y = self.key_center(layout_name, key_name, s)
        dy = int(round(distance_dp * s.density)) * (-1 if direction == "up" else 1)
        self._adb.shell("input", "swipe", str(x), str(y), str(x), str(y + dy), str(duration_ms))
        time.sleep(0.22)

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
            top = self._adb.ime_frame_top()
            cand_h = int(58 * density)
            deck_top = top + cand_h
            deck_bottom = deck_top + int(height_dp * density)
            pad_h = 4.0 * density
            pad_v = 4.0 * density
            kl, kt, kr, kb = LAYOUT_MAPS[layout_name]["lang"]
            x = int(round(pad_h + ((kl + kr) * 0.5) * (1080 - 2 * pad_h)))
            y = int(round(deck_top + pad_v + ((kt + kb) * 0.5) * (deck_bottom - deck_top - 2 * pad_v)))
        dy = -int(round(48.0 * density))
        self._adb.shell("input", "swipe", str(x), str(y), str(x), str(y + dy), "110")
        if pause_s > 0:
            time.sleep(pause_s)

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
        s = state or self._harness.query_state()
        x1, y1 = self.key_center(layout_name, key_name, s, resize_bar_visible=resize_bar_visible)
        x2 = int(round(x1 + slide_dx_dp * s.density))
        y2 = int(round(y1 + slide_dy_dp * s.density))

        self._adb.shell("input", "motionevent", "DOWN", str(x1), str(y1))
        time.sleep(hold_ms / 1000.0)
        if on_popup_open:
            on_popup_open()

        steps = 4
        for step in range(1, steps + 1):
            ix = int(round(x1 + (x2 - x1) * (step / steps)))
            iy = int(round(y1 + (y2 - y1) * (step / steps)))
            self._adb.shell("input", "motionevent", "MOVE", str(ix), str(iy))
            time.sleep(0.05)

        if on_popup_slide:
            on_popup_slide()

        self._adb.shell("input", "motionevent", "UP", str(x2), str(y2))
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
        s = state or self._harness.query_state()
        x, y = self.key_center(layout_name, key_name, s)
        self._adb.shell("input", "motionevent", "DOWN", str(x), str(y))
        time.sleep(hold_ms / 1000.0)
        if on_hold:
            on_hold()
        self._adb.shell("input", "motionevent", "UP", str(x), str(y))
        time.sleep(0.25)

    def long_press_point(
        self,
        x: int,
        y: int,
        hold_ms: int = 650,
        pause_after_up_s: float = 0.35,
    ) -> None:
        self._adb.shell("input", "motionevent", "DOWN", str(x), str(y))
        time.sleep(hold_ms / 1000.0)
        self._adb.shell("input", "motionevent", "UP", str(x), str(y))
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
        self._adb.shell("input", "motionevent", "DOWN", str(x1), str(y1))
        if hold_before_move_ms > 0:
            time.sleep(hold_before_move_ms / 1000.0)
        if on_after_hold:
            on_after_hold()
        mid_step = max(1, steps // 2)
        for step in range(1, steps + 1):
            ix = int(round(x1 + (x2 - x1) * (step / steps)))
            iy = int(round(y1 + (y2 - y1) * (step / steps)))
            self._adb.shell("input", "motionevent", "MOVE", str(ix), str(iy))
            time.sleep(0.05)
            if step == mid_step and on_mid_drag:
                on_mid_drag()
        if on_before_up:
            on_before_up()
        self._adb.shell("input", "motionevent", "UP", str(x2), str(y2))
        if pause_after_up_s > 0:
            time.sleep(pause_after_up_s)
