"""Host-only unit tests for batched ADB touch/drag/long-press gesture commands."""
from __future__ import annotations

from yaime_e2e.driver.gestures import (
    GestureController,
    build_batched_hold_script,
    build_batched_move_script,
    build_batched_tap_script,
)
from yaime_e2e.driver.models import HarnessState


class _FakeAdb:
    def __init__(self) -> None:
        self.calls: list[tuple[str, ...]] = []

    def shell(self, *args: str, check: bool = True, timeout: int = 60) -> str:
        self.calls.append(args)
        return ""


class _FakeHarness:
    def __init__(self, state: HarnessState) -> None:
        self.state = state

    def query_state(self) -> HarnessState:
        return self.state


def _sample_state() -> HarnessState:
    return HarnessState.from_json(
        {
            "screenW": 1080,
            "screenH": 2400,
            "density": 2.625,
            "imeInsetPx": 980,
            "navBarInsetPx": 126,
            "heightPortraitDp": 268,
            "imeVisible": True,
        }
    )


def test_build_batched_helpers() -> None:
    tap_script = build_batched_tap_script([(10, 20), (30, 40), (50, 60)], inter_tap_s=0.04)
    assert tap_script == "input tap 10 20; sleep 0.040; input tap 30 40; sleep 0.040; input tap 50 60"

    move_script = build_batched_move_script(0, 0, 100, 200, 1, 2, 2, step_pause_s=0.04)
    assert move_script == "input motionevent MOVE 50 100; sleep 0.040; input motionevent MOVE 100 200; sleep 0.040"

    hold_script = build_batched_hold_script(120, 340, 420)
    assert hold_script == "input motionevent DOWN 120 340; sleep 0.420; input motionevent UP 120 340"


def test_tap_keys_batches_multiple_keys_into_one_shell_call(monkeypatch) -> None:
    monkeypatch.setattr("yaime_e2e.driver.gestures.time.sleep", lambda _s: None)
    adb = _FakeAdb()
    st = _sample_state()
    ctrl = GestureController(adb, _FakeHarness(st))  # type: ignore[arg-type]

    ctrl.tap_keys("en_qwerty26", ["h", "e", "l", "l", "o"], state=st)
    assert len(adb.calls) == 1
    assert adb.calls[0][0].count("input tap ") == 5


def test_drag_batches_without_and_with_callbacks(monkeypatch) -> None:
    monkeypatch.setattr("yaime_e2e.driver.gestures.time.sleep", lambda _s: None)
    adb = _FakeAdb()
    st = _sample_state()
    ctrl = GestureController(adb, _FakeHarness(st))  # type: ignore[arg-type]

    # Without callbacks -> 1 single shell call
    ctrl.drag(100, 500, 100, 200, steps=6, hold_before_move_ms=60)
    assert len(adb.calls) == 1
    cmd = adb.calls[0][0]
    assert cmd.startswith("input motionevent DOWN 100 500; sleep 0.060; ")
    assert cmd.count("input motionevent MOVE ") == 6
    assert cmd.endswith("; input motionevent UP 100 200")

    # With on_after_hold and on_before_up -> 3 shell calls (DOWN+hold, all MOVEs, UP) + ordered callbacks
    adb.calls.clear()
    events: list[str] = []
    ctrl.drag(
        100,
        500,
        100,
        200,
        steps=4,
        hold_before_move_ms=360,
        on_after_hold=lambda: events.append("after_hold"),
        on_before_up=lambda: events.append("before_up"),
    )
    assert events == ["after_hold", "before_up"]
    assert len(adb.calls) == 3
    assert "DOWN 100 500" in adb.calls[0][0]
    assert adb.calls[1][0].count("MOVE ") == 4
    assert adb.calls[2] == ("input", "motionevent", "UP", "100", "200")


def test_long_press_slide_and_hold_batching(monkeypatch) -> None:
    monkeypatch.setattr("yaime_e2e.driver.gestures.time.sleep", lambda _s: None)
    adb = _FakeAdb()
    st = _sample_state()
    ctrl = GestureController(adb, _FakeHarness(st))  # type: ignore[arg-type]

    # long_press_slide_key without callbacks -> 1 call
    ctrl.long_press_slide_key("luanxu17_uniform", "w", slide_dx_dp=50.0, hold_ms=420, state=st)
    assert len(adb.calls) == 1
    assert adb.calls[0][0].count("MOVE ") == 4

    # long_press_slide_key with both callbacks -> 3 calls
    adb.calls.clear()
    seen: list[str] = []
    ctrl.long_press_slide_key(
        "luanxu17_uniform",
        "w",
        slide_dx_dp=50.0,
        hold_ms=420,
        on_popup_open=lambda: seen.append("open"),
        on_popup_slide=lambda: seen.append("slide"),
        state=st,
    )
    assert seen == ["open", "slide"]
    assert len(adb.calls) == 3

    # long_press_key without callback -> 1 call
    adb.calls.clear()
    ctrl.long_press_key("en_qwerty26", "space", hold_ms=720, state=st)
    assert len(adb.calls) == 1
    assert "sleep 0.720" in adb.calls[0][0]
