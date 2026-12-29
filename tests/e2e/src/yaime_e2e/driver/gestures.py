"""Keyboard screen-coordinate geometry and touch/flick/long-press/drag injection."""
from __future__ import annotations

import time
from typing import Callable, List, Optional, Sequence, Tuple

from yaime_e2e.driver.adb import AdbClient
from yaime_e2e.driver.harness import HarnessClient
from yaime_e2e.driver.layouts import LAYOUT_MAPS
from yaime_e2e.driver.models import HarnessState


def build_batched_tap_script(points: Sequence[Tuple[int, int]], inter_tap_s: float = 0.04) -> str:
    """Build a single shell script that injects multiple `input tap` events with short pauses."""
    cmds: List[str] = []
    for idx, (x, y) in enumerate(points):
        if idx > 0 and inter_tap_s > 0:
            cmds.append(f"sleep {inter_tap_s:.3f}")
        cmds.append(f"input tap {x} {y}")
    return "; ".join(cmds)


def build_batched_move_script(
    x1: int,
    y1: int,
    x2: int,
    y2: int,
    start_step: int,
    end_step: int,
    total_steps: int,
    step_pause_s: float = 0.04,
) -> str:
    """Build a single shell script for contiguous `input motionevent MOVE` interpolation steps."""
    cmds: List[str] = []
    for step in range(start_step, end_step + 1):
        ix = int(round(x1 + (x2 - x1) * (step / total_steps)))
        iy = int(round(y1 + (y2 - y1) * (step / total_steps)))
        cmds.append(f"input motionevent MOVE {ix} {iy}")
        if step_pause_s > 0:
            cmds.append(f"sleep {step_pause_s:.3f}")
    return "; ".join(cmds)


def build_batched_hold_script(x: int, y: int, hold_ms: int) -> str:
    """Build a single shell script for `DOWN -> sleep -> UP` in place."""
    cmds = [f"input motionevent DOWN {x} {y}"]
    if hold_ms > 0:
        cmds.append(f"sleep {hold_ms / 1000.0:.3f}")
    cmds.append(f"input motionevent UP {x} {y}")
    return "; ".join(cmds)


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
        inter_tap_s: float = 0.04,
    ) -> None:
        if not key_names:
            return
        s = state or self._harness.query_state()
        points = [self.key_center(layout_name, k, s) for k in key_names]
        if len(points) == 1:
            self.tap(points[0][0], points[0][1], pause_s=pause_s)
            return
        script = build_batched_tap_script(points, inter_tap_s=inter_tap_s)
        self._adb.shell(script)
        if pause_s > 0:
            time.sleep(pause_s)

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
        Batches contiguous steps into single `adb shell` calls to minimize subprocess overhead.
        """
        s = state or self._harness.query_state()
        x1, y1 = self.key_center(layout_name, key_name, s, resize_bar_visible=resize_bar_visible)
        x2 = int(round(x1 + slide_dx_dp * s.density))
        y2 = int(round(y1 + slide_dy_dp * s.density))
        steps = 4
        moves = build_batched_move_script(x1, y1, x2, y2, 1, steps, steps, step_pause_s=0.04)

        if on_popup_open is None and on_popup_slide is None:
            script = (
                f"input motionevent DOWN {x1} {y1}; "
                f"sleep {hold_ms / 1000.0:.3f}; "
                f"{moves}; "
                f"input motionevent UP {x2} {y2}"
            )
            self._adb.shell(script)
            time.sleep(0.22)
            return

        if on_popup_open is not None:
            self._adb.shell(f"input motionevent DOWN {x1} {y1}; sleep {hold_ms / 1000.0:.3f}")
            on_popup_open()
            if on_popup_slide is not None:
                self._adb.shell(moves)
                on_popup_slide()
                self._adb.shell("input", "motionevent", "UP", str(x2), str(y2))
            else:
                self._adb.shell(f"{moves}; input motionevent UP {x2} {y2}")
        else:
            # on_popup_slide is set, on_popup_open is None
            self._adb.shell(
                f"input motionevent DOWN {x1} {y1}; sleep {hold_ms / 1000.0:.3f}; {moves}"
            )
            assert on_popup_slide is not None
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
        if on_hold is None:
            self._adb.shell(build_batched_hold_script(x, y, hold_ms))
        else:
            self._adb.shell(f"input motionevent DOWN {x} {y}; sleep {hold_ms / 1000.0:.3f}")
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
        self._adb.shell(build_batched_hold_script(x, y, hold_ms))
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
        hold_part = f"sleep {hold_before_move_ms / 1000.0:.3f}" if hold_before_move_ms > 0 else ""
        down_cmd = f"input motionevent DOWN {x1} {y1}" + (f"; {hold_part}" if hold_part else "")

        if on_after_hold is None and on_mid_drag is None and on_before_up is None:
            moves = build_batched_move_script(x1, y1, x2, y2, 1, steps, steps, step_pause_s=0.04)
            self._adb.shell(f"{down_cmd}; {moves}; input motionevent UP {x2} {y2}")
            if pause_after_up_s > 0:
                time.sleep(pause_after_up_s)
            return

        if on_after_hold is not None:
            self._adb.shell(down_cmd)
            on_after_hold()
            prefix = ""
        else:
            prefix = f"{down_cmd}; "

        mid_step = max(1, steps // 2)
        if on_mid_drag is not None:
            first_half = build_batched_move_script(x1, y1, x2, y2, 1, mid_step, steps, step_pause_s=0.04)
            self._adb.shell(f"{prefix}{first_half}")
            on_mid_drag()
            second_half = (
                build_batched_move_script(x1, y1, x2, y2, mid_step + 1, steps, steps, step_pause_s=0.04)
                if mid_step < steps
                else ""
            )
            if on_before_up is not None:
                if second_half:
                    self._adb.shell(second_half)
                on_before_up()
                self._adb.shell("input", "motionevent", "UP", str(x2), str(y2))
            else:
                tail = f"{second_half}; " if second_half else ""
                self._adb.shell(f"{tail}input motionevent UP {x2} {y2}")
        else:
            moves = build_batched_move_script(x1, y1, x2, y2, 1, steps, steps, step_pause_s=0.04)
            if on_before_up is not None:
                self._adb.shell(f"{prefix}{moves}")
                on_before_up()
                self._adb.shell("input", "motionevent", "UP", str(x2), str(y2))
            else:
                self._adb.shell(f"{prefix}{moves}; input motionevent UP {x2} {y2}")

        if pause_after_up_s > 0:
            time.sleep(pause_after_up_s)
